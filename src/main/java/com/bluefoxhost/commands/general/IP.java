package com.bluefoxhost.commands.general;

import com.bluefoxhost.commands.Command;
import com.bluefoxhost.util.CustomEmbedBuilder;
import com.bluefoxhost.util.LogHelper;
import io.github.cdimascio.dotenv.Dotenv;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.json.JSONObject;

import java.io.IOException;
import java.net.IDN;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;

public class IP extends Command {
    private static final Logger LOGGER = LogHelper.getLogger(IP.class);
    private static final OkHttpClient HTTP_CLIENT = new OkHttpClient();
    private static final Pattern IPV4_PATTERN = Pattern.compile("\\d{1,3}(?:\\.\\d{1,3}){3}");
    private static final Pattern DOMAIN_PATTERN = Pattern.compile("(?=.{1,253}$)(?:[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?\\.)+[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?");
    private static final long DNS_CACHE_MILLIS = Duration.ofMinutes(10).toMillis();
    private static final long IPINFO_CACHE_MILLIS = Duration.ofHours(6).toMillis();
    private static final int MAX_CACHE_ENTRIES = 1000;
    private static final Map<String, CacheEntry<String>> DNS_CACHE = new ConcurrentHashMap<>();
    private static final Map<String, CacheEntry<String>> IPINFO_CACHE = new ConcurrentHashMap<>();

    private final String ipInfoToken;

    public IP() {
        super(Commands.slash("ip", "Lookup IP intelligence for an IP address or hostname")
                .addOption(OptionType.STRING, "target", "The IP address, domain, or subdomain to lookup", true));
        Dotenv dotenv = Dotenv.load();
        this.ipInfoToken = dotenv.get("IPINFO_TOKEN", "");
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        String input = event.getOption("target").getAsString().trim();
        if (ipInfoToken.trim().isEmpty()) {
            event.replyEmbeds(CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, "ip_lookup.missing_token")).build()).setEphemeral(true).queue();
            return;
        }

        Target target = resolveTarget(input);
        if (target.errorKey != null) {
            event.replyEmbeds(CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, target.errorKey, input)).build()).setEphemeral(true).queue();
            return;
        }

        event.deferReply().queue();

        CachedValue<String> json = fetchIPInfo(target.ip);
        if (json == null || json.value == null) {
            CustomEmbedBuilder embedBuilder = CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, "ip_lookup.failed", target.ip));
            event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
            return;
        }

        JSONObject jsonObject = new JSONObject(json.value);
        CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                .setTitle(tr(event, "ip_lookup.title"))
                .setDescription(tr(
                        event,
                        "ip_lookup.desc",
                        target.original,
                        target.host.isEmpty() ? tr(event, "common.none") : target.host,
                        target.ip,
                        jsonObject.optString("hostname", tr(event, "common.unknown")),
                        String.valueOf(jsonObject.optBoolean("anycast")),
                        jsonObject.optString("city", tr(event, "common.unknown")),
                        jsonObject.optString("region", tr(event, "common.unknown")),
                        jsonObject.optString("country", tr(event, "common.unknown")),
                        jsonObject.optString("loc", tr(event, "common.unknown")),
                        jsonObject.optString("org", tr(event, "common.unknown")),
                        jsonObject.optString("postal", tr(event, "common.unknown")),
                        jsonObject.optString("timezone", tr(event, "common.unknown")),
                        cacheLabel(event, json)
                ));
        event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
    }

    private Target resolveTarget(String input) {
        if (input.isEmpty()) {
            return Target.error("ip_lookup.invalid_target");
        }

        if (isIpLiteral(input)) {
            InetAddress address = parseAddress(input);
            if (address == null) {
                return Target.error("ip_lookup.invalid_target");
            }
            if (!isPublicAddress(address)) {
                return Target.error("ip_lookup.private_address");
            }
            return Target.ip(input, address.getHostAddress());
        }

        String host = normalizeHost(input);
        if (host == null || !DOMAIN_PATTERN.matcher(host).matches()) {
            return Target.error("ip_lookup.invalid_target");
        }

        CacheEntry<String> cached = validEntry(DNS_CACHE.get(host));
        if (cached != null) {
            return Target.host(input, host, cached.value);
        }

        synchronized (DNS_CACHE) {
            cached = validEntry(DNS_CACHE.get(host));
            if (cached != null) {
                return Target.host(input, host, cached.value);
            }
            try {
                InetAddress[] addresses = InetAddress.getAllByName(host);
                for (InetAddress address : addresses) {
                    if (isPublicAddress(address)) {
                        String ip = address.getHostAddress();
                        putCache(DNS_CACHE, host, ip, System.currentTimeMillis() + DNS_CACHE_MILLIS);
                        return Target.host(input, host, ip);
                    }
                }
                return Target.error("ip_lookup.no_public_dns");
            } catch (Exception e) {
                LOGGER.log(Level.WARNING, "Failed to resolve host for IP lookup: " + host, e);
                return Target.error("ip_lookup.dns_failed");
            }
        }
    }

    private String normalizeHost(String input) {
        String value = input.trim();
        try {
            URI uri = value.contains("://") ? URI.create(value) : URI.create("http://" + value);
            String host = uri.getHost();
            if (host == null || host.trim().isEmpty()) {
                return null;
            }
            return IDN.toASCII(host.toLowerCase(Locale.ROOT));
        } catch (Exception e) {
            return null;
        }
    }

    private boolean isIpLiteral(String input) {
        return IPV4_PATTERN.matcher(input).matches() || input.contains(":");
    }

    private InetAddress parseAddress(String input) {
        try {
            return InetAddress.getByName(input);
        } catch (Exception e) {
            return null;
        }
    }

    private boolean isPublicAddress(InetAddress address) {
        if (address == null
                || address.isAnyLocalAddress()
                || address.isLoopbackAddress()
                || address.isLinkLocalAddress()
                || address.isSiteLocalAddress()
                || address.isMulticastAddress()) {
            return false;
        }
        if (address instanceof Inet4Address) {
            return isPublicIpv4(address.getAddress());
        }
        if (address instanceof Inet6Address) {
            return isPublicIpv6(address.getAddress());
        }
        return false;
    }

    private boolean isPublicIpv4(byte[] bytes) {
        int first = bytes[0] & 0xff;
        int second = bytes[1] & 0xff;
        int third = bytes[2] & 0xff;
        if (first == 0 || first == 10 || first == 127 || first >= 224) return false;
        if (first == 100 && second >= 64 && second <= 127) return false;
        if (first == 169 && second == 254) return false;
        if (first == 172 && second >= 16 && second <= 31) return false;
        if (first == 192 && second == 168) return false;
        if (first == 192 && second == 0 && (third == 0 || third == 2)) return false;
        if (first == 198 && (second == 18 || second == 19 || (second == 51 && third == 100))) return false;
        return !(first == 203 && second == 0 && third == 113);
    }

    private boolean isPublicIpv6(byte[] bytes) {
        int first = bytes[0] & 0xff;
        int second = bytes[1] & 0xff;
        if ((first & 0xfe) == 0xfc) return false;
        return !(first == 0x20 && second == 0x01 && (bytes[2] & 0xff) == 0x0d && (bytes[3] & 0xff) == 0xb8);
    }

    private CachedValue<String> fetchIPInfo(String ip) {
        CacheEntry<String> cached = validEntry(IPINFO_CACHE.get(ip));
        if (cached != null) {
            return new CachedValue<>(cached.value, true, cached.expiresAtMillis);
        }

        synchronized (IPINFO_CACHE) {
            cached = validEntry(IPINFO_CACHE.get(ip));
            if (cached != null) {
                return new CachedValue<>(cached.value, true, cached.expiresAtMillis);
            }

            CachedValue<String> fetched = requestIPInfo(ip);
            if (fetched != null) {
                putCache(IPINFO_CACHE, ip, fetched.value, fetched.expiresAtMillis);
            }
            return fetched;
        }
    }

    private CachedValue<String> requestIPInfo(String ip) {
        HttpUrl url = HttpUrl.parse("https://ipinfo.io/")
                .newBuilder()
                .addPathSegment(ip)
                .addQueryParameter("token", ipInfoToken)
                .build();
        Request request = new Request.Builder().url(url).build();

        try (Response response = HTTP_CLIENT.newCall(request).execute()) {
            if (!response.isSuccessful()) throw new IOException("Unexpected code " + response);
            ResponseBody body = response.body();
            if (body == null) throw new IOException("Empty response body");
            return new CachedValue<>(body.string(), false, System.currentTimeMillis() + IPINFO_CACHE_MILLIS);
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "Failed to fetch IP information for " + ip, e);
            return null;
        }
    }

    private CacheEntry<String> validEntry(CacheEntry<String> entry) {
        if (entry == null) {
            return null;
        }
        if (entry.expiresAtMillis <= System.currentTimeMillis()) {
            return null;
        }
        return entry;
    }

    private void putCache(Map<String, CacheEntry<String>> cache, String key, String value, long expiresAtMillis) {
        if (cache.size() >= MAX_CACHE_ENTRIES) {
            long now = System.currentTimeMillis();
            cache.entrySet().removeIf(entry -> entry.getValue().expiresAtMillis <= now);
            if (cache.size() >= MAX_CACHE_ENTRIES) {
                cache.clear();
            }
        }
        cache.put(key, new CacheEntry<>(value, expiresAtMillis));
    }

    private String cacheLabel(SlashCommandInteractionEvent event, CachedValue<String> value) {
        String state = value.cached ? tr(event, "cache.hit") : tr(event, "cache.miss");
        return tr(event, "cache.label", state, Instant.ofEpochMilli(value.expiresAtMillis).toString());
    }

    private static class CacheEntry<T> {
        private final T value;
        private final long expiresAtMillis;

        private CacheEntry(T value, long expiresAtMillis) {
            this.value = value;
            this.expiresAtMillis = expiresAtMillis;
        }
    }

    private static class CachedValue<T> {
        private final T value;
        private final boolean cached;
        private final long expiresAtMillis;

        private CachedValue(T value, boolean cached, long expiresAtMillis) {
            this.value = value;
            this.cached = cached;
            this.expiresAtMillis = expiresAtMillis;
        }
    }

    private static class Target {
        private final String original;
        private final String host;
        private final String ip;
        private final String errorKey;

        private Target(String original, String host, String ip, String errorKey) {
            this.original = original;
            this.host = host;
            this.ip = ip;
            this.errorKey = errorKey;
        }

        private static Target ip(String original, String ip) {
            return new Target(original, "", ip, null);
        }

        private static Target host(String original, String host, String ip) {
            return new Target(original, host, ip, null);
        }

        private static Target error(String errorKey) {
            return new Target("", "", "", errorKey);
        }
    }
}
