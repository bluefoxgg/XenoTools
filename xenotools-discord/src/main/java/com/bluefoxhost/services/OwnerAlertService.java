package com.bluefoxhost.services;

import com.bluefoxhost.core.AppContextHolder;
import com.bluefoxhost.util.CustomEmbedBuilder;
import com.bluefoxhost.util.LogFormatters;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

public final class OwnerAlertService {
    private static volatile String ownerUserId;
    private static volatile String webhookUrl;
    private static volatile JDA jda;

    private OwnerAlertService() {
    }

    public static void initialize(String ownerId, String errorWebhookUrl) {
        ownerUserId = ownerId;
        webhookUrl = errorWebhookUrl;
    }

    public static void attachJda(JDA jdaInstance) {
        jda = jdaInstance;
    }

    public static long reportSlashError(SlashCommandInteractionEvent event, Throwable error) {
        Map<String, String> details = new LinkedHashMap<>();
        details.put("command", safe(event.getCommandString()));
        details.put("guild_id", event.getGuild() == null ? "N/A" : event.getGuild().getId());
        details.put("user_id", event.getUser() == null ? "N/A" : event.getUser().getId());
        details.put("channel_id", event.getChannel() == null ? "N/A" : event.getChannel().getId());
        return report("slash_command", error, details);
    }

    public static long report(String source, Throwable error, Map<String, String> details) {
        long incidentId = persistIncident(source, error, details);
        sendWebhookAlert(incidentId, source, error, details);
        sendOwnerDm(incidentId, source, error, details);
        return incidentId;
    }

    private static long persistIncident(String source, Throwable error, Map<String, String> details) {
        try {
            return AppContextHolder.get().databaseService().createBotLog(
                    System.currentTimeMillis(),
                    "ERROR",
                    safe(source),
                    safe(error == null ? "Unknown error" : error.toString()),
                    LogFormatters.stackTrace(error),
                    detailsToText(details)
            );
        } catch (Exception e) {
            System.err.println("Failed to persist owner alert incident: " + e.getMessage());
            return 0L;
        }
    }

    private static void sendOwnerDm(long incidentId, String source, Throwable error, Map<String, String> details) {
        try {
            if (ownerUserId == null || ownerUserId.trim().isEmpty() || jda == null) {
                return;
            }

            User owner = jda.getUserById(ownerUserId);
            if (owner == null) {
                return;
            }

            CustomEmbedBuilder embed = CustomEmbedBuilder.error("Bot Error", null)
                    .setField("Incident", incidentLabel(incidentId), true)
                    .setField("Source", safe(source), true)
                    .setField("Error", trim(safe(error == null ? "Unknown error" : error.toString()), 1024), false)
                    .setField("Stack", "```" + trim(stackSnippet(error), 900) + "```", false);

            String context = detailsToText(details);
            if (!context.isEmpty()) {
                embed.setField("Context", trim(context, 1024), false);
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

    private static void sendWebhookAlert(long incidentId, String source, Throwable error, Map<String, String> details) {
        String configuredWebhook = webhookUrl;
        if (configuredWebhook == null || configuredWebhook.trim().isEmpty()) {
            return;
        }

        Thread sender = new Thread(() -> {
            try {
                JSONObject embed = new JSONObject()
                        .put("title", "Bot Error")
                        .put("color", 15548997)
                        .put("fields", new JSONArray()
                                .put(field("Incident", incidentLabel(incidentId), true))
                                .put(field("Source", safe(source), true))
                                .put(field("Error", trim(safe(error == null ? "Unknown error" : error.toString()), 1000), false))
                                .put(field("Stack", "```" + trim(stackSnippet(error), 900) + "```", false)));
                String context = detailsToText(details);
                if (!context.isEmpty()) {
                    embed.getJSONArray("fields").put(field("Context", trim(context, 1000), false));
                }

                JSONObject payload = new JSONObject()
                        .put("username", "XenoTools Alerts")
                        .put("embeds", new JSONArray().put(embed));
                byte[] body = payload.toString().getBytes(StandardCharsets.UTF_8);

                HttpURLConnection connection = (HttpURLConnection) new URL(configuredWebhook).openConnection();
                connection.setRequestMethod("POST");
                connection.setRequestProperty("Content-Type", "application/json");
                connection.setDoOutput(true);
                connection.setConnectTimeout(5000);
                connection.setReadTimeout(5000);
                try (OutputStream os = connection.getOutputStream()) {
                    os.write(body);
                }
                int code = connection.getResponseCode();
                if (code < 200 || code >= 300) {
                    System.err.println("Error webhook returned HTTP " + code);
                }
                connection.disconnect();
            } catch (Exception e) {
                System.err.println("Failed to send error webhook: " + e.getMessage());
            }
        }, "owner-alert-webhook");
        sender.setDaemon(true);
        sender.start();
    }

    private static JSONObject field(String name, String value, boolean inline) {
        return new JSONObject()
                .put("name", name)
                .put("value", value == null || value.isEmpty() ? "N/A" : value)
                .put("inline", inline);
    }

    private static String incidentLabel(long incidentId) {
        return incidentId > 0L ? "#" + incidentId : "unpersisted";
    }

    private static String stackSnippet(Throwable error) {
        String stack = LogFormatters.stackTrace(error);
        return stack == null ? "No stack trace" : stack;
    }

    private static String detailsToText(Map<String, String> details) {
        if (details == null || details.isEmpty()) {
            return "";
        }
        StringBuilder contextBody = new StringBuilder();
        for (Map.Entry<String, String> entry : details.entrySet()) {
            contextBody.append(entry.getKey()).append(": ").append(trim(safe(entry.getValue()), 160)).append("\n");
        }
        return contextBody.toString().trim();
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
