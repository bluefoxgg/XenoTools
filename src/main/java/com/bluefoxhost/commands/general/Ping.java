package com.bluefoxhost.commands.general;

import com.bluefoxhost.commands.Command;
import com.bluefoxhost.util.CustomEmbedBuilder;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.Commands;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

public class Ping extends Command {

    private static final String COMMAND_NAME = "ping";
    private static final String COMMAND_DESCRIPTION = "Checks bot latency or pings a public IP address";

    public Ping() {
        super(Commands.slash(COMMAND_NAME, COMMAND_DESCRIPTION)
                .addOption(OptionType.STRING, "target", "Optional public IP address to ping"));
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
        InetAddress address = parseAddress(target);
        if (address == null) {
            event.replyEmbeds(CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, "ping.invalid_target", target)).build()).setEphemeral(true).queue();
            return;
        }
        if (!isPublicAddress(address)) {
            event.replyEmbeds(CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, "ping.private_target")).build()).setEphemeral(true).queue();
            return;
        }

        event.deferReply().queue();
        PingResult result = runPing(address.getHostAddress());
        if (!result.success) {
            CustomEmbedBuilder embedBuilder = CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, "ping.target_failed", address.getHostAddress(), result.output));
            event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
            return;
        }

        CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                .setTitle(tr(event, "ping.target_title"))
                .setDescription(tr(event, "ping.target_desc", address.getHostAddress(), result.output));
        event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
    }

    private InetAddress parseAddress(String target) {
        if (target == null || target.trim().isEmpty()) {
            return null;
        }
        if (!target.matches("[0-9A-Fa-f:.]+")) {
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
}
