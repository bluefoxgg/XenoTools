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
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.net.IDN;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;

public class Whois extends Command {
    private static final Logger LOGGER = LogHelper.getLogger(Whois.class);
    private static final OkHttpClient HTTP_CLIENT = new OkHttpClient();
    private static final Pattern DOMAIN_PATTERN = Pattern.compile("(?=.{1,253}$)(?:[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?\\.)+[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?");
    private static final long WHOIS_CACHE_MILLIS = Duration.ofHours(24).toMillis();
    private static final int MAX_CACHE_ENTRIES = 1000;
    private static final Map<String, CacheEntry<String>> WHOIS_CACHE = new ConcurrentHashMap<>();

    private final String apiKey;

    public Whois() {
        super(Commands.slash("whois", "Lookup domain WHOIS information")
                .addOption(OptionType.STRING, "domain", "The domain or subdomain to lookup", true));
        Dotenv dotenv = Dotenv.load();
        this.apiKey = dotenv.get("WHOISXMLAPI_KEY", "");
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        String input = event.getOption("domain").getAsString().trim();
        if (apiKey.trim().isEmpty()) {
            event.replyEmbeds(CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, "whois.missing_token")).build()).setEphemeral(true).queue();
            return;
        }

        String host = normalizeHost(input);
        if (host == null || !DOMAIN_PATTERN.matcher(host).matches()) {
            event.replyEmbeds(CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, "whois.invalid_domain", input)).build()).setEphemeral(true).queue();
            return;
        }

        String lookupDomain = registrableDomain(host);
        event.deferReply().queue();

        CachedValue<String> responseBody = fetchWhois(lookupDomain);
        if (responseBody == null || responseBody.value == null) {
            CustomEmbedBuilder embedBuilder = CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, "whois.failed", lookupDomain));
            event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
            return;
        }

        JSONObject response = new JSONObject(responseBody.value);
        if (response.has("ErrorMessage")) {
            CustomEmbedBuilder embedBuilder = CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, "whois.failed", lookupDomain));
            event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
            return;
        }

        JSONObject record = response.optJSONObject("WhoisRecord");
        if (record == null) {
            CustomEmbedBuilder embedBuilder = CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, "whois.failed", lookupDomain));
            event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
            return;
        }

        JSONObject registryData = record.optJSONObject("registryData");
        JSONObject registrant = firstObject(record.optJSONObject("registrant"), registryData == null ? null : registryData.optJSONObject("registrant"));

        String unknown = tr(event, "common.unknown");
        String domainName = firstText(record, registryData, "domainName", lookupDomain);
        String registrar = firstText(record, registryData, "registrarName", unknown);
        String created = firstText(record, registryData, "createdDateNormalized", firstText(record, registryData, "createdDate", unknown));
        String updated = firstText(record, registryData, "updatedDateNormalized", firstText(record, registryData, "updatedDate", unknown));
        String expires = firstText(record, registryData, "expiresDateNormalized", firstText(record, registryData, "expiresDate", unknown));
        String organization = registrant == null ? unknown : registrant.optString("organization", unknown);
        String country = registrant == null ? unknown : registrant.optString("country", unknown);
        String statuses = truncate(statuses(record, registryData, unknown), 900, unknown);
        String nameservers = truncate(nameservers(record, registryData, unknown), 900, unknown);

        CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                .setTitle(tr(event, "whois.title"))
                .setDescription(tr(
                        event,
                        "whois.desc",
                        input,
                        domainName,
                        registrar,
                        created,
                        updated,
                        expires,
                        organization,
                        country,
                        nameservers,
                        statuses,
                        cacheLabel(event, responseBody)
                ));
        event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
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

    private String registrableDomain(String host) {
        String[] labels = host.split("\\.");
        if (labels.length <= 2) {
            return host;
        }
        String secondLevel = labels[labels.length - 2];
        String topLevel = labels[labels.length - 1];
        if (topLevel.length() == 2 && isCommonSecondLevel(secondLevel) && labels.length >= 3) {
            return labels[labels.length - 3] + "." + secondLevel + "." + topLevel;
        }
        return secondLevel + "." + topLevel;
    }

    private boolean isCommonSecondLevel(String label) {
        return "ac".equals(label)
                || "co".equals(label)
                || "com".equals(label)
                || "edu".equals(label)
                || "gov".equals(label)
                || "net".equals(label)
                || "org".equals(label);
    }

    private CachedValue<String> fetchWhois(String domain) {
        CacheEntry<String> cached = validEntry(WHOIS_CACHE.get(domain));
        if (cached != null) {
            return new CachedValue<>(cached.value, true, cached.expiresAtMillis);
        }

        synchronized (WHOIS_CACHE) {
            cached = validEntry(WHOIS_CACHE.get(domain));
            if (cached != null) {
                return new CachedValue<>(cached.value, true, cached.expiresAtMillis);
            }

            CachedValue<String> fetched = requestWhois(domain);
            if (fetched != null && !new JSONObject(fetched.value).has("ErrorMessage")) {
                putCache(WHOIS_CACHE, domain, fetched.value, fetched.expiresAtMillis);
            }
            return fetched;
        }
    }

    private CachedValue<String> requestWhois(String domain) {
        HttpUrl url = HttpUrl.parse("https://www.whoisxmlapi.com/whoisserver/WhoisService")
                .newBuilder()
                .addQueryParameter("apiKey", apiKey)
                .addQueryParameter("domainName", domain)
                .addQueryParameter("outputFormat", "JSON")
                .build();
        Request request = new Request.Builder().url(url).build();

        try (Response response = HTTP_CLIENT.newCall(request).execute()) {
            if (!response.isSuccessful()) throw new IOException("Unexpected code " + response);
            ResponseBody body = response.body();
            if (body == null) throw new IOException("Empty response body");
            return new CachedValue<>(body.string(), false, System.currentTimeMillis() + WHOIS_CACHE_MILLIS);
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "Failed to fetch WHOIS information for " + domain, e);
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

    private JSONObject firstObject(JSONObject first, JSONObject second) {
        return first != null ? first : second;
    }

    private String firstText(JSONObject record, JSONObject registryData, String key, String fallback) {
        String value = record == null ? "" : record.optString(key, "");
        if (value == null || value.trim().isEmpty()) {
            value = registryData == null ? "" : registryData.optString(key, "");
        }
        return value == null || value.trim().isEmpty() ? fallback : value;
    }

    private String nameservers(JSONObject record, JSONObject registryData, String unknown) {
        String value = nameserversFrom(record);
        if (value.trim().isEmpty()) {
            value = nameserversFrom(registryData);
        }
        return value.trim().isEmpty() ? unknown : value;
    }

    private String nameserversFrom(JSONObject source) {
        if (source == null) return "";
        JSONObject nameservers = source.optJSONObject("nameServers");
        if (nameservers == null) return "";
        JSONArray hostNames = nameservers.optJSONArray("hostNames");
        if (hostNames != null && hostNames.length() > 0) {
            StringBuilder builder = new StringBuilder();
            for (int i = 0; i < hostNames.length(); i++) {
                if (builder.length() > 0) builder.append(", ");
                builder.append(hostNames.optString(i));
            }
            return builder.toString();
        }
        return nameservers.optString("rawText", "");
    }

    private String statuses(JSONObject record, JSONObject registryData, String unknown) {
        String value = statusesFrom(record);
        if (value.trim().isEmpty()) {
            value = statusesFrom(registryData);
        }
        return value.trim().isEmpty() ? unknown : value;
    }

    private String statusesFrom(JSONObject source) {
        if (source == null) return "";
        Object value = source.opt("status");
        if (value instanceof JSONArray) {
            JSONArray array = (JSONArray) value;
            StringBuilder builder = new StringBuilder();
            for (int i = 0; i < array.length(); i++) {
                if (builder.length() > 0) builder.append(", ");
                builder.append(array.optString(i));
            }
            return builder.toString();
        }
        return value == null ? "" : String.valueOf(value);
    }

    private String truncate(String value, int maxLength, String unknown) {
        if (value == null || value.trim().isEmpty()) {
            return unknown;
        }
        if (value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength - 3) + "...";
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
}
