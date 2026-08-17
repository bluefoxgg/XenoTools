package com.bluefoxhost.commands.general;

import com.bluefoxhost.commands.Command;
import com.bluefoxhost.models.LookupCacheEntry;
import com.bluefoxhost.util.CustomEmbedBuilder;
import io.github.cdimascio.dotenv.Dotenv;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;
import net.dv8tion.jda.api.interactions.commands.build.SubcommandData;

import javax.naming.NamingEnumeration;
import javax.naming.directory.Attribute;
import javax.naming.directory.Attributes;
import javax.naming.directory.DirContext;
import javax.naming.directory.InitialDirContext;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.IDN;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Hashtable;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import javax.net.ssl.SSLSession;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

public class Net extends Command {
    private static final Pattern IP_LITERAL_PATTERN = Pattern.compile("[0-9A-Fa-f:.]+");
    private static final Pattern DOMAIN_PATTERN = Pattern.compile("(?=.{1,253}$)(?:[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?\\.)+[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?");
    private static final String DNS_CACHE_TYPE = "ip_dns";
    private static final long DNS_CACHE_MILLIS = TimeUnit.MINUTES.toMillis(10);
    private static final int HTTP_TIMEOUT_SECONDS = 8;
    private static final int MAX_REDIRECTS = 10;
    private static final Dotenv DOTENV = Dotenv.configure().ignoreIfMissing().load();
    private static final HttpClient HTTP_CLIENT = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NEVER)
            .connectTimeout(java.time.Duration.ofSeconds(HTTP_TIMEOUT_SECONDS))
            .build();

    private final IP ip = new IP();
    private final Whois whois = new Whois();

    public Net() {
        super(Commands.slash("net", "Premium network diagnostics")
                .addSubcommands(
                        new SubcommandData("ping", "Ping a public IP address, domain, or subdomain")
                                .addOption(OptionType.STRING, "target", "IP address, domain, or subdomain", true),
                        new SubcommandData("ip", "Lookup IP intelligence")
                                .addOption(OptionType.STRING, "target", "IP address, domain, or subdomain", true),
                        new SubcommandData("dns", "Lookup DNS records")
                                .addOptions(
                                        new OptionData(OptionType.STRING, "target", "Domain or subdomain", true),
                                        new OptionData(OptionType.STRING, "type", "DNS record type", true)
                                                .addChoice("A", "A")
                                                .addChoice("AAAA", "AAAA")
                                                .addChoice("CNAME", "CNAME")
                                                .addChoice("MX", "MX")
                                                .addChoice("TXT", "TXT")
                                                .addChoice("NS", "NS")
                                ),
                        new SubcommandData("whois", "Lookup domain WHOIS information")
                                .addOption(OptionType.STRING, "domain", "Domain or subdomain", true),
                        new SubcommandData("port", "Check a TCP port")
                                .addOptions(
                                        new OptionData(OptionType.STRING, "target", "IP address, domain, or subdomain", true),
                                        new OptionData(OptionType.INTEGER, "port", "TCP port from 1 to 65535", true)
                                ),
                        new SubcommandData("http", "Inspect HTTP status, redirects, headers, and TLS")
                                .addOption(OptionType.STRING, "url", "Public http or https URL", true),
                        new SubcommandData("ssl", "Inspect an SSL/TLS certificate")
                                .addOptions(
                                        new OptionData(OptionType.STRING, "domain", "Public domain", true),
                                        new OptionData(OptionType.INTEGER, "port", "TLS port, default 443", false)
                                ),
                        new SubcommandData("blacklist", "Check DNSBL blacklist zones")
                                .addOption(OptionType.STRING, "target", "Public IP address, domain, or subdomain", true)
                ));
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        if (!requirePremiumNetwork(event)) {
            return;
        }

        String subcommand = event.getSubcommandName();
        if ("ip".equals(subcommand)) {
            ip.execute(event);
            return;
        }
        if ("whois".equals(subcommand)) {
            whois.execute(event);
            return;
        }
        if ("ping".equals(subcommand)) {
            executePing(event);
            return;
        }
        if ("dns".equals(subcommand)) {
            executeDns(event);
            return;
        }
        if ("port".equals(subcommand)) {
            executePort(event);
            return;
        }
        if ("http".equals(subcommand)) {
            executeHttp(event);
            return;
        }
        if ("ssl".equals(subcommand)) {
            executeSsl(event);
            return;
        }
        if ("blacklist".equals(subcommand)) {
            executeBlacklist(event);
            return;
        }

        event.replyEmbeds(CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, "net.unknown_subcommand")).build()).setEphemeral(true).queue();
    }

    private void executePing(SlashCommandInteractionEvent event) {
        String target = event.getOption("target").getAsString().trim();
        ResolvedTarget resolved = resolveTarget(target, isOwnerUser(event));
        if (resolved.errorKey != null) {
            event.replyEmbeds(CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, resolved.errorKey, target)).build()).setEphemeral(true).queue();
            return;
        }
        if (!isOwnerUser(event) && !isPublicAddress(resolved.address)) {
            event.replyEmbeds(CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, "ping.private_target")).build()).setEphemeral(true).queue();
            return;
        }

        event.deferReply().queue();
        PingResult result = runPing(resolved.address.getHostAddress());
        if (!result.success) {
            event.getHook().editOriginalEmbeds(CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, "ping.target_failed", resolved.displayTarget(), result.output)).build()).queue();
            return;
        }
        event.getHook().editOriginalEmbeds(new CustomEmbedBuilder()
                .setTitle(tr(event, "ping.target_title"))
                .setDescription(tr(event, "ping.target_desc", resolved.displayTarget(), result.output))
                .build()).queue();
    }

    private void executeDns(SlashCommandInteractionEvent event) {
        String target = event.getOption("target").getAsString().trim();
        String type = event.getOption("type").getAsString().trim().toUpperCase(Locale.ROOT);
        String host = normalizeHost(target);
        if (host == null || !DOMAIN_PATTERN.matcher(host).matches()) {
            event.replyEmbeds(CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, "net.invalid_target", target)).build()).setEphemeral(true).queue();
            return;
        }
        if (!isOwnerUser(event) && !isPublicDnsName(host)) {
            event.replyEmbeds(CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, "net.private_target")).build()).setEphemeral(true).queue();
            return;
        }

        event.deferReply().queue();
        List<String> records = lookupDns(host, type);
        String value = records.isEmpty() ? tr(event, "common.none") : truncate(String.join("\n", records), 1800);
        event.getHook().editOriginalEmbeds(new CustomEmbedBuilder()
                .setTitle(tr(event, "net.dns_title"))
                .setDescription(tr(event, "net.dns_desc", host, type, value))
                .build()).queue();
    }

    private void executePort(SlashCommandInteractionEvent event) {
        String target = event.getOption("target").getAsString().trim();
        OptionMapping portOption = event.getOption("port");
        int port = portOption == null ? 0 : portOption.getAsInt();
        if (port < 1 || port > 65535) {
            event.replyEmbeds(CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, "net.invalid_port")).build()).setEphemeral(true).queue();
            return;
        }

        ResolvedTarget resolved = resolveTarget(target, isOwnerUser(event));
        if (resolved.errorKey != null) {
            event.replyEmbeds(CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, resolved.errorKey, target)).build()).setEphemeral(true).queue();
            return;
        }
        if (!isOwnerUser(event) && !isPublicAddress(resolved.address)) {
            event.replyEmbeds(CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, "net.private_target")).build()).setEphemeral(true).queue();
            return;
        }

        event.deferReply().queue();
        long started = System.currentTimeMillis();
        boolean open = canConnect(resolved.address.getHostAddress(), port);
        long elapsed = System.currentTimeMillis() - started;
        event.getHook().editOriginalEmbeds(new CustomEmbedBuilder()
                .setTitle(tr(event, "net.port_title"))
                .setDescription(tr(event, "net.port_desc", resolved.displayTarget(), port, open ? tr(event, "net.open") : tr(event, "net.closed"), elapsed))
                .build()).queue();
    }

    private void executeHttp(SlashCommandInteractionEvent event) {
        String input = event.getOption("url").getAsString().trim();
        URI uri = normalizeHttpUri(input);
        if (uri == null) {
            event.replyEmbeds(CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, "net.invalid_url", input)).build()).setEphemeral(true).queue();
            return;
        }
        if (!isOwnerUser(event) && !isPublicDnsName(uri.getHost())) {
            event.replyEmbeds(CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, "net.private_target")).build()).setEphemeral(true).queue();
            return;
        }

        event.deferReply().queue();
        long started = System.currentTimeMillis();
        try {
            List<String> chain = new ArrayList<>();
            URI current = uri;
            HttpResponse<Void> response = null;
            for (int i = 0; i <= MAX_REDIRECTS; i++) {
                if (!isOwnerUser(event) && !isPublicDnsName(current.getHost())) {
                    event.getHook().editOriginalEmbeds(CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, "net.private_target")).build()).queue();
                    return;
                }
                HttpRequest request = HttpRequest.newBuilder(current)
                        .timeout(java.time.Duration.ofSeconds(HTTP_TIMEOUT_SECONDS))
                        .method("GET", HttpRequest.BodyPublishers.noBody())
                        .header("User-Agent", "XenoTools/1.2")
                        .build();
                response = HTTP_CLIENT.send(request, HttpResponse.BodyHandlers.discarding());
                chain.add(response.statusCode() + " " + current);
                Optional<String> location = response.headers().firstValue("location");
                if (response.statusCode() < 300 || response.statusCode() >= 400 || !location.isPresent()) {
                    break;
                }
                current = current.resolve(location.get());
                if (!"http".equalsIgnoreCase(current.getScheme()) && !"https".equalsIgnoreCase(current.getScheme())) {
                    break;
                }
            }
            long elapsed = System.currentTimeMillis() - started;
            String headers = selectedHeaders(response);
            String tls = "https".equalsIgnoreCase(current.getScheme()) ? tlsSummary(current.getHost(), port(current, 443)) : tr(event, "common.none");
            event.getHook().editOriginalEmbeds(new CustomEmbedBuilder()
                    .setTitle(tr(event, "net.http_title"))
                    .setDescription(tr(event, "net.http_desc", response.statusCode(), current, elapsed, truncate(String.join("\n", chain), 900), headers, tls))
                    .build()).queue();
        } catch (Exception e) {
            event.getHook().editOriginalEmbeds(CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, "net.http_failed")).build()).queue();
        }
    }

    private void executeSsl(SlashCommandInteractionEvent event) {
        String host = normalizeHost(event.getOption("domain").getAsString().trim());
        int port = event.getOption("port") == null ? 443 : event.getOption("port").getAsInt();
        if (host == null || !DOMAIN_PATTERN.matcher(host).matches() || port < 1 || port > 65535) {
            event.replyEmbeds(CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, "net.invalid_target", event.getOption("domain").getAsString())).build()).setEphemeral(true).queue();
            return;
        }
        if (!isOwnerUser(event) && !isPublicDnsName(host)) {
            event.replyEmbeds(CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, "net.private_target")).build()).setEphemeral(true).queue();
            return;
        }
        event.deferReply().queue();
        try {
            event.getHook().editOriginalEmbeds(new CustomEmbedBuilder()
                    .setTitle(tr(event, "net.ssl_title"))
                    .setDescription(tlsSummary(host, port))
                    .build()).queue();
        } catch (Exception e) {
            event.getHook().editOriginalEmbeds(CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, "net.ssl_failed")).build()).queue();
        }
    }

    private void executeBlacklist(SlashCommandInteractionEvent event) {
        String target = event.getOption("target").getAsString().trim();
        ResolvedTarget resolved = resolveTarget(target, isOwnerUser(event));
        if (resolved.errorKey != null || resolved.address == null) {
            event.replyEmbeds(CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, "net.invalid_target", target)).build()).setEphemeral(true).queue();
            return;
        }
        if (!isOwnerUser(event) && !isPublicAddress(resolved.address)) {
            event.replyEmbeds(CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, "net.private_target")).build()).setEphemeral(true).queue();
            return;
        }
        event.deferReply().queue();
        String reversed = reversedIpv4(resolved.address);
        if (reversed == null) {
            event.getHook().editOriginalEmbeds(CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, "net.blacklist_ipv4_only")).build()).queue();
            return;
        }
        StringBuilder results = new StringBuilder();
        for (String zone : blacklistZones()) {
            String query = reversed + "." + zone;
            try {
                InetAddress.getAllByName(query);
                results.append("`").append(zone).append("`: ").append(tr(event, "net.blacklist_listed")).append("\n");
            } catch (Exception e) {
                results.append("`").append(zone).append("`: ").append(tr(event, "net.blacklist_not_listed")).append("\n");
            }
        }
        event.getHook().editOriginalEmbeds(new CustomEmbedBuilder()
                .setTitle(tr(event, "net.blacklist_title"))
                .setDescription(tr(event, "net.blacklist_desc", resolved.address.getHostAddress(), results.toString().trim()))
                .build()).queue();
    }

    private ResolvedTarget resolveTarget(String target, boolean allowPrivate) {
        if (target == null || target.trim().isEmpty()) {
            return ResolvedTarget.error("net.invalid_target");
        }
        String trimmed = target.trim();
        if (IP_LITERAL_PATTERN.matcher(trimmed).matches()) {
            InetAddress address = parseAddress(trimmed);
            return address == null ? ResolvedTarget.error("net.invalid_target") : ResolvedTarget.ip(trimmed, address);
        }

        String host = normalizeHost(trimmed);
        if (host == null || !DOMAIN_PATTERN.matcher(host).matches()) {
            return ResolvedTarget.error("net.invalid_target");
        }

        LookupCacheEntry cached = database().getLookupCacheEntry(DNS_CACHE_TYPE, host);
        if (cached != null) {
            InetAddress address = parseAddress(cached.getValue());
            if (address != null) {
                return ResolvedTarget.host(trimmed, host, address);
            }
        }

        try {
            InetAddress[] addresses = InetAddress.getAllByName(host);
            for (InetAddress address : addresses) {
                if (allowPrivate || isPublicAddress(address)) {
                    cacheResolvedHost(host, address);
                    return ResolvedTarget.host(trimmed, host, address);
                }
            }
            if (addresses.length > 0) {
                return ResolvedTarget.host(trimmed, host, addresses[0]);
            }
            return ResolvedTarget.error("net.invalid_target");
        } catch (Exception e) {
            return ResolvedTarget.error("net.invalid_target");
        }
    }

    private void cacheResolvedHost(String host, InetAddress address) {
        long now = System.currentTimeMillis();
        database().setLookupCacheEntry(DNS_CACHE_TYPE, host, address.getHostAddress(), now, now + DNS_CACHE_MILLIS);
    }

    private String normalizeHost(String target) {
        try {
            URI uri = target.contains("://") ? URI.create(target) : URI.create("http://" + target);
            String host = uri.getHost();
            if (host == null || host.trim().isEmpty()) {
                return null;
            }
            return IDN.toASCII(host.toLowerCase(Locale.ROOT));
        } catch (Exception e) {
            return null;
        }
    }

    private URI normalizeHttpUri(String input) {
        try {
            URI uri = URI.create(input.contains("://") ? input : "https://" + input);
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            if (!"http".equals(scheme) && !"https".equals(scheme)) {
                return null;
            }
            String host = uri.getHost();
            if (host == null || host.trim().isEmpty()) {
                return null;
            }
            return new URI(scheme, null, IDN.toASCII(host.toLowerCase(Locale.ROOT)), uri.getPort(), uri.getPath(), uri.getQuery(), null);
        } catch (Exception e) {
            return null;
        }
    }

    private boolean isPublicDnsName(String host) {
        if ("localhost".equals(host) || host.endsWith(".localhost") || host.endsWith(".local")) {
            return false;
        }
        try {
            InetAddress[] addresses = InetAddress.getAllByName(host);
            for (InetAddress address : addresses) {
                if (!isPublicAddress(address)) {
                    return false;
                }
            }
            return true;
        } catch (Exception e) {
            return true;
        }
    }

    private InetAddress parseAddress(String target) {
        try {
            return InetAddress.getByName(target);
        } catch (Exception e) {
            return null;
        }
    }

    private boolean isPublicAddress(InetAddress address) {
        return address != null
                && !address.isAnyLocalAddress()
                && !address.isLoopbackAddress()
                && !address.isLinkLocalAddress()
                && !address.isSiteLocalAddress()
                && !address.isMulticastAddress();
    }

    private List<String> lookupDns(String host, String type) {
        List<String> records = new ArrayList<>();
        Hashtable<String, String> env = new Hashtable<>();
        env.put("java.naming.factory.initial", "com.sun.jndi.dns.DnsContextFactory");
        try {
            DirContext context = new InitialDirContext(env);
            Attributes attributes = context.getAttributes(host, new String[]{type});
            Attribute attribute = attributes.get(type);
            if (attribute == null) {
                return records;
            }
            NamingEnumeration<?> all = attribute.getAll();
            while (all.hasMore()) {
                records.add(String.valueOf(all.next()));
            }
        } catch (Exception ignored) {
        }
        return records;
    }

    private boolean canConnect(String host, int port) {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), 3000);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private String selectedHeaders(HttpResponse<?> response) {
        if (response == null) return "";
        List<String> names = Arrays.asList("server", "content-type", "content-length", "location", "strict-transport-security", "content-security-policy", "x-frame-options");
        StringBuilder builder = new StringBuilder();
        Map<String, List<String>> map = new LinkedHashMap<>(response.headers().map());
        for (String name : names) {
            List<String> values = map.get(name);
            if (values != null && !values.isEmpty()) {
                builder.append(name).append(": ").append(truncate(String.join(", ", values), 180)).append("\n");
            }
        }
        return builder.length() == 0 ? "None" : truncate(builder.toString().trim(), 900);
    }

    private String tlsSummary(String host, int port) throws Exception {
        SSLSocketFactory factory = (SSLSocketFactory) SSLSocketFactory.getDefault();
        try (SSLSocket socket = (SSLSocket) factory.createSocket()) {
            socket.connect(new InetSocketAddress(host, port), 5000);
            socket.setSoTimeout(5000);
            socket.startHandshake();
            SSLSession session = socket.getSession();
            Certificate[] certificates = session.getPeerCertificates();
            X509Certificate cert = (X509Certificate) certificates[0];
            long days = TimeUnit.MILLISECONDS.toDays(cert.getNotAfter().getTime() - System.currentTimeMillis());
            return "**Subject**: " + truncate(cert.getSubjectX500Principal().getName(), 300) + "\n"
                    + "**Issuer**: " + truncate(cert.getIssuerX500Principal().getName(), 300) + "\n"
                    + "**Valid From**: <t:" + (cert.getNotBefore().getTime() / 1000L) + ":f>\n"
                    + "**Valid To**: <t:" + (cert.getNotAfter().getTime() / 1000L) + ":f>\n"
                    + "**Days Remaining**: " + days + "\n"
                    + "**Protocol**: `" + session.getProtocol() + "`\n"
                    + "**Cipher**: `" + session.getCipherSuite() + "`";
        }
    }

    private int port(URI uri, int fallback) {
        return uri.getPort() > 0 ? uri.getPort() : fallback;
    }

    private List<String> blacklistZones() {
        String configured = DOTENV.get("NET_BLACKLIST_ZONES", "zen.spamhaus.org,bl.spamcop.net");
        List<String> zones = new ArrayList<>();
        for (String zone : configured.split(",")) {
            String trimmed = zone.trim().toLowerCase(Locale.ROOT);
            if (!trimmed.isEmpty()) {
                zones.add(trimmed);
            }
        }
        return zones.isEmpty() ? Arrays.asList("zen.spamhaus.org", "bl.spamcop.net") : zones;
    }

    private String reversedIpv4(InetAddress address) {
        byte[] bytes = address.getAddress();
        if (bytes.length != 4) {
            return null;
        }
        return (bytes[3] & 0xff) + "." + (bytes[2] & 0xff) + "." + (bytes[1] & 0xff) + "." + (bytes[0] & 0xff);
    }

    private PingResult runPing(String target) {
        List<String> command = new ArrayList<>();
        boolean windows = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
        command.add("ping");
        if (windows) {
            command.add("-n");
            command.add("4");
            command.add("-w");
            command.add("2000");
        } else {
            command.add("-c");
            command.add("4");
        }
        command.add(target);

        Process process = null;
        try {
            process = new ProcessBuilder(command).redirectErrorStream(true).start();
            boolean finished = process.waitFor(8, TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                process.waitFor(1, TimeUnit.SECONDS);
                return new PingResult(false, "```Timed out waiting for ping response.```");
            }
            String output = readOutput(process);
            return new PingResult(process.exitValue() == 0, output.isEmpty() ? "```No ping output.```" : "```" + output + "```");
        } catch (Exception e) {
            return new PingResult(false, "```Failed to run system ping command.```");
        } finally {
            if (process != null && process.isAlive()) {
                process.destroyForcibly();
            }
        }
    }

    private String readOutput(Process process) throws Exception {
        StringBuilder builder = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (builder.length() > 0) {
                    builder.append('\n');
                }
                builder.append(line);
            }
        }
        return truncate(builder.toString().trim(), 900);
    }

    private String truncate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value == null ? "" : value;
        }
        return value.substring(0, maxLength - 3) + "...";
    }

    private static class PingResult {
        private final boolean success;
        private final String output;

        private PingResult(boolean success, String output) {
            this.success = success;
            this.output = output;
        }
    }

    private static class ResolvedTarget {
        private final String input;
        private final String host;
        private final InetAddress address;
        private final String errorKey;

        private ResolvedTarget(String input, String host, InetAddress address, String errorKey) {
            this.input = input;
            this.host = host;
            this.address = address;
            this.errorKey = errorKey;
        }

        private static ResolvedTarget ip(String input, InetAddress address) {
            return new ResolvedTarget(input, "", address, null);
        }

        private static ResolvedTarget host(String input, String host, InetAddress address) {
            return new ResolvedTarget(input, host, address, null);
        }

        private static ResolvedTarget error(String errorKey) {
            return new ResolvedTarget("", "", null, errorKey);
        }

        private String displayTarget() {
            if (host == null || host.isEmpty()) {
                return address.getHostAddress();
            }
            return input + " -> " + address.getHostAddress();
        }
    }
}
