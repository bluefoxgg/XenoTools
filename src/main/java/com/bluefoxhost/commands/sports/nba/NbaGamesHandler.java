package com.bluefoxhost.commands.sports.nba;

import com.bluefoxhost.util.CustomEmbedBuilder;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import org.json.JSONArray;
import org.json.JSONObject;

import java.awt.Color;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class NbaGamesHandler {
    private final NbaApiClient apiClient;

    public NbaGamesHandler(NbaApiClient apiClient) {
        this.apiClient = apiClient;
    }

    public void handle(SlashCommandInteractionEvent event) {
        String date = NbaApiClient.valueOrEmpty(event.getOption("date") == null ? null : event.getOption("date").getAsString()).trim();
        if (date.isEmpty()) {
            date = LocalDate.now(ZoneOffset.UTC).toString();
        }
        String teamQuery = NbaApiClient.valueOrEmpty(event.getOption("team") == null ? null : event.getOption("team").getAsString()).trim().toLowerCase(Locale.ROOT);
        int limit = event.getOption("limit") == null ? 5 : (int) event.getOption("limit").getAsLong();
        limit = Math.max(1, Math.min(10, limit));

        try {
            JSONArray games = apiClient.fetchGames(date, 50);
            List<String> lines = new ArrayList<>();
            for (int i = 0; i < games.length(); i++) {
                JSONObject game = games.optJSONObject(i);
                if (game == null) {
                    continue;
                }
                JSONObject home = game.optJSONObject("home_team");
                JSONObject visitor = game.optJSONObject("visitor_team");
                String homeAbbr = home == null ? "HOME" : home.optString("abbreviation", "HOME");
                String visitorAbbr = visitor == null ? "AWAY" : visitor.optString("abbreviation", "AWAY");
                String homeName = home == null ? "Home" : home.optString("full_name", "Home");
                String visitorName = visitor == null ? "Away" : visitor.optString("full_name", "Away");

                if (!teamQuery.isEmpty()) {
                    String haystack = (homeAbbr + " " + visitorAbbr + " " + homeName + " " + visitorName).toLowerCase(Locale.ROOT);
                    if (!haystack.contains(teamQuery)) {
                        continue;
                    }
                }

                String status = game.optString("status", "Unknown");
                int homeScore = game.optInt("home_team_score", 0);
                int visitorScore = game.optInt("visitor_team_score", 0);
                lines.add("`" + visitorAbbr + " " + visitorScore + " - " + homeScore + " " + homeAbbr + "` • " + status);
                if (lines.size() >= limit) {
                    break;
                }
            }

            if (lines.isEmpty()) {
                event.getHook().editOriginalEmbeds(
                        new CustomEmbedBuilder()
                                .setTitle("NBA Games")
                                .setDescription("No games found for `" + date + "`" + (teamQuery.isEmpty() ? "." : " with team filter `" + teamQuery + "`."))
                                .setColor(Color.ORANGE)
                                .build()
                ).queue();
                return;
            }

            event.getHook().editOriginalEmbeds(
                    new CustomEmbedBuilder()
                            .setTitle("NBA Games • " + date)
                            .setDescription(String.join("\n", lines))
                            .build()
            ).queue();
        } catch (Exception e) {
            event.getHook().editOriginalEmbeds(
                    new CustomEmbedBuilder()
                            .setTitle("Error")
                            .setDescription("Failed to fetch NBA games.")
                            .setColor(Color.RED)
                            .build()
            ).queue();
        }
    }
}
