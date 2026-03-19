package com.bluefoxhost.commands.sports.nba;

import com.bluefoxhost.util.CustomEmbedBuilder;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import org.json.JSONArray;
import org.json.JSONObject;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

public class NbaLeadersHandler {
    private final NbaApiClient apiClient;

    public NbaLeadersHandler(NbaApiClient apiClient) {
        this.apiClient = apiClient;
    }

    public void handle(SlashCommandInteractionEvent event) {
        String stat = NbaApiClient.valueOrEmpty(event.getOption("stat") == null ? null : event.getOption("stat").getAsString()).trim();
        int season = event.getOption("season") == null ? NbaApiClient.currentNbaSeason() : (int) event.getOption("season").getAsLong();
        int limit = event.getOption("limit") == null ? 10 : (int) event.getOption("limit").getAsLong();
        limit = Math.max(1, Math.min(15, limit));

        try {
            JSONArray leaders = apiClient.fetchLeaders(season, stat);
            if (leaders == null || leaders.length() == 0) {
                event.getHook().editOriginalEmbeds(
                        new CustomEmbedBuilder()
                                .setTitle("NBA Leaders")
                                .setDescription("No leaders found for stat `" + stat + "` in season `" + season + "`.")
                                .setColor(Color.ORANGE)
                                .build()
                ).queue();
                return;
            }

            List<String> lines = new ArrayList<>();
            for (int i = 0; i < leaders.length(); i++) {
                JSONObject row = leaders.optJSONObject(i);
                if (row == null) {
                    continue;
                }
                JSONObject player = row.optJSONObject("player");
                String name = player == null
                        ? row.optString("player_name", "Unknown Player")
                        : (player.optString("first_name", "") + " " + player.optString("last_name", "")).trim();
                if (name.trim().isEmpty()) {
                    name = "Unknown Player";
                }

                double value = readDouble(row, stat, "value", "stat_value", "average");
                String formattedValue = value > 0 ? String.format(java.util.Locale.US, "%.1f", value) : "-";
                lines.add((lines.size() + 1) + ". " + name + " • " + formattedValue);
                if (lines.size() >= limit) {
                    break;
                }
            }

            event.getHook().editOriginalEmbeds(
                    new CustomEmbedBuilder()
                            .setTitle("NBA Leaders • " + season)
                            .setDescription("Stat: `" + stat + "`\n\n" + String.join("\n", lines))
                            .build()
            ).queue();
        } catch (Exception e) {
            event.getHook().editOriginalEmbeds(
                    new CustomEmbedBuilder()
                            .setTitle("Error")
                            .setDescription("Failed to fetch NBA leaders.")
                            .setColor(Color.RED)
                            .build()
            ).queue();
        }
    }

    private static double readDouble(JSONObject obj, String... keys) {
        for (String key : keys) {
            if (obj.has(key)) {
                try {
                    return obj.getDouble(key);
                } catch (Exception ignored) {
                }
            }
        }
        return 0.0d;
    }
}
