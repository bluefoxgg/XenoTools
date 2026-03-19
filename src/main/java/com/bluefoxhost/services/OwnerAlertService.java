package com.bluefoxhost.services;

import com.bluefoxhost.util.CustomEmbedBuilder;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import com.bluefoxhost.services.discord.DiscordClient;

import java.awt.Color;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.LinkedHashMap;
import java.util.Map;

public final class OwnerAlertService {
    private static volatile String ownerUserId;
    private static volatile DiscordClient discordClient;

    private OwnerAlertService() {
    }

    public static void initialize(String ownerId) {
        ownerUserId = ownerId;
    }

    public static void attachDiscordClient(DiscordClient client) {
        discordClient = client;
    }

    public static void reportSlashError(SlashCommandInteractionEvent event, Throwable error) {
        Map<String, String> details = new LinkedHashMap<>();
        details.put("command", safe(event.getCommandString()));
        details.put("guild_id", event.getGuild() == null ? "N/A" : event.getGuild().getId());
        details.put("user_id", event.getUser() == null ? "N/A" : event.getUser().getId());
        details.put("channel_id", event.getChannel() == null ? "N/A" : event.getChannel().getId());
        details.put("shard", event.getJDA() != null && event.getJDA().getShardInfo() != null
                ? event.getJDA().getShardInfo().getShardId() + "/" + event.getJDA().getShardInfo().getShardTotal()
                : "0/1");
        report("slash_command", error, details);
    }

    public static void report(String source, Throwable error, Map<String, String> details) {
        try {
            if (ownerUserId == null || ownerUserId.trim().isEmpty() || discordClient == null) {
                return;
            }

            User owner = discordClient.getUserById(ownerUserId);
            if (owner == null) {
                return;
            }

            CustomEmbedBuilder embed = new CustomEmbedBuilder()
                    .setTitle("Bot Error")
                    .setColor(Color.RED)
                    .setField("Source", safe(source), false)
                    .setField("Error", trim(safe(error == null ? "Unknown error" : error.toString()), 1024), false)
                    .setField("Stack", "```" + trim(stackSnippet(error), 900) + "```", false);

            if (details != null && !details.isEmpty()) {
                StringBuilder contextBody = new StringBuilder();
                for (Map.Entry<String, String> entry : details.entrySet()) {
                    contextBody.append(entry.getKey()).append(": ").append(trim(safe(entry.getValue()), 160)).append("\n");
                }
                embed.setField("Context", trim(contextBody.toString().trim(), 1024), false);
            }

            owner.openPrivateChannel().queue(
                    privateChannel -> privateChannel.sendMessageEmbeds(embed.build()).queue(
                            success -> {},
                            failure -> {}
                    ),
                    failure -> {}
            );
        } catch (Exception ignored) {
            // avoid recursive failure loops
        }
    }

    private static String stackSnippet(Throwable error) {
        if (error == null) {
            return "No stack trace";
        }
        StringWriter sw = new StringWriter();
        PrintWriter pw = new PrintWriter(sw);
        error.printStackTrace(pw);
        return sw.toString();
    }

    private static String safe(String value) {
        return value == null ? "N/A" : value;
    }

    private static String trim(String value, int maxLength) {
        if (value == null) {
            return "";
        }
        if (value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, Math.max(0, maxLength - 3)) + "...";
    }
}
