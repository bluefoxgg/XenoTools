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
        String seasonType = NbaApiClient.valueOrEmpty(event.getOption("season_type") == null ? null : event.getOption("season_type").getAsString()).trim();
        int season = event.getOption("season") == null ? NbaApiClient.currentNbaSeason() : (int) event.getOption("season").getAsLong();
        int limit = event.getOption("limit") == null ? 10 : (int) event.getOption("limit").getAsLong();
        limit = Math.max(1, Math.min(15, limit));

        try {
            JSONArray leaders = apiClient.fetchLeaders(season, stat, seasonType);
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

                JSONObject team = row.optJSONObject("team");
                String teamAbbr = team == null ? "" : NbaApiClient.valueOrEmpty(team.optString("abbreviation", ""));
                int rank = NbaApiClient.readInt(row, "rank");
                double value = NbaApiClient.readDouble(row, stat, "value", "stat_value", "average");
                String formattedValue = value > 0 ? String.format(java.util.Locale.US, "%.1f", value) : "-";
                int rankValue = rank > 0 ? rank : (lines.size() + 1);
                int gamesPlayed = NbaApiClient.readInt(row, "games_played", "gp");
                String gamesSuffix = gamesPlayed > 0 ? " • GP " + gamesPlayed : "";
                String teamSuffix = teamAbbr.isEmpty() ? "" : " (" + teamAbbr + ")";
                lines.add(rankValue + ". " + name + teamSuffix + " • " + formattedValue + gamesSuffix);
                if (lines.size() >= limit) {
                    break;
                }
            }

            String displaySeasonType = seasonType.isEmpty() ? "regular" : seasonType;
            event.getHook().editOriginalEmbeds(
                    new CustomEmbedBuilder()
                            .setTitle("NBA Leaders • " + season + " (" + displaySeasonType + ")")
                            .setDescription("Stat: `" + stat + "`\n\n" + String.join("\n", lines))
                            .build()
            ).queue();
        } catch (Exception e) {
            event.getHook().editOriginalEmbeds(
                    new CustomEmbedBuilder()
                            .setTitle("Error")
                            .setDescription("Failed to fetch NBA leaders. " + NbaApiClient.apiErrorForUser(e))
                            .setColor(Color.RED)
                            .build()
            ).queue();
        }
    }
}
