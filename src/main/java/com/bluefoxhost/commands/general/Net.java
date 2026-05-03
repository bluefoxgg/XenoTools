package com.bluefoxhost.commands.general;

import com.bluefoxhost.commands.Command;
import com.bluefoxhost.models.LookupCacheEntry;
import com.bluefoxhost.util.CustomEmbedBuilder;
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
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Hashtable;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

public class Net extends Command {
    private static final Pattern IP_LITERAL_PATTERN = Pattern.compile("[0-9A-Fa-f:.]+");
    private static final Pattern DOMAIN_PATTERN = Pattern.compile("(?=.{1,253}$)(?:[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?\\.)+[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?");
    private static final String DNS_CACHE_TYPE = "ip_dns";
    private static final long DNS_CACHE_MILLIS = TimeUnit.MINUTES.toMillis(10);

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
                                )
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
