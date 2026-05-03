package com.bluefoxhost.commands.general;

import com.bluefoxhost.commands.Command;
import com.bluefoxhost.util.CustomEmbedBuilder;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.Commands;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.IDN;
import java.net.InetAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

public class Ping extends Command {

    private static final String COMMAND_NAME = "ping";
    private static final String COMMAND_DESCRIPTION = "Checks bot latency or pings a public IP address or hostname";
    private static final Pattern IP_LITERAL_PATTERN = Pattern.compile("[0-9A-Fa-f:.]+");
    private static final Pattern DOMAIN_PATTERN = Pattern.compile("(?=.{1,253}$)(?:[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?\\.)+[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?");

    public Ping() {
        super(Commands.slash(COMMAND_NAME, COMMAND_DESCRIPTION)
                .addOption(OptionType.STRING, "target", "Optional public IP address, domain, or subdomain to ping"));
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        OptionMapping targetOption = event.getOption("target");
        if (targetOption != null) {
            pingTarget(event, targetOption.getAsString().trim());
            return;
        }

        long latencyMs = event.getJDA().getGatewayPing();

        CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                .setTitle(tr(event, "ping.title"))
                .setDescription(tr(event, "ping.value", latencyMs));

        event.replyEmbeds(embedBuilder.build()).queue();
    }

    private void pingTarget(SlashCommandInteractionEvent event, String target) {
        ResolvedTarget resolved = resolveTarget(target);
        if (resolved.errorKey != null) {
            event.replyEmbeds(CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, resolved.errorKey, target)).build()).setEphemeral(true).queue();
            return;
        }
        if (!isPublicAddress(resolved.address)) {
            event.replyEmbeds(CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, "ping.private_target")).build()).setEphemeral(true).queue();
            return;
        }

        event.deferReply().queue();
        String ip = resolved.address.getHostAddress();
        PingResult result = runPing(ip);
        if (!result.success) {
            CustomEmbedBuilder embedBuilder = CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, "ping.target_failed", resolved.displayTarget(), result.output));
            event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
            return;
        }

        CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                .setTitle(tr(event, "ping.target_title"))
                .setDescription(tr(event, "ping.target_desc", resolved.displayTarget(), result.output));
        event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
    }

    private ResolvedTarget resolveTarget(String target) {
        if (target == null || target.trim().isEmpty()) {
            return ResolvedTarget.error("ping.invalid_target");
        }
        String trimmed = target.trim();
        if (IP_LITERAL_PATTERN.matcher(trimmed).matches()) {
            InetAddress address = parseAddress(trimmed);
            return address == null ? ResolvedTarget.error("ping.invalid_target") : ResolvedTarget.ip(trimmed, address);
        }

        String host = normalizeHost(trimmed);
        if (host == null || !DOMAIN_PATTERN.matcher(host).matches()) {
            return ResolvedTarget.error("ping.invalid_target");
        }

        try {
            InetAddress[] addresses = InetAddress.getAllByName(host);
            for (InetAddress address : addresses) {
                if (isPublicAddress(address)) {
                    return ResolvedTarget.host(trimmed, host, address);
                }
            }
            return ResolvedTarget.error("ping.private_target");
        } catch (Exception e) {
            return ResolvedTarget.error("ping.invalid_target");
        }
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

    private InetAddress parseAddress(String target) {
        if (target == null || target.trim().isEmpty()) {
            return null;
        }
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
                String output = readOutput(process);
                return new PingResult(false, trOutput(output, "Timed out waiting for ping response."));
            }
            String output = readOutput(process);
            return new PingResult(process.exitValue() == 0, trOutput(output, "No ping output."));
        } catch (Exception e) {
            return new PingResult(false, "Failed to run system ping command.");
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
        String output = builder.toString().trim();
        if (output.length() > 900) {
            return output.substring(output.length() - 900);
        }
        return output;
    }

    private String trOutput(String output, String fallback) {
        if (output == null || output.trim().isEmpty()) {
            return fallback;
        }
        return "```" + output + "```";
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
