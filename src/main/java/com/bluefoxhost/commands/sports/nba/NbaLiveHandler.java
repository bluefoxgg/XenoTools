package com.bluefoxhost.commands.sports.nba;

import com.bluefoxhost.util.CustomEmbedBuilder;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import org.json.JSONArray;
import org.json.JSONObject;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class NbaLiveHandler {
    private final NbaApiClient apiClient;

    public NbaLiveHandler(NbaApiClient apiClient) {
        this.apiClient = apiClient;
    }

    public void handle(SlashCommandInteractionEvent event) {
        try {
            JSONArray boxScores = apiClient.fetchLiveBoxScores();
            if (boxScores == null || boxScores.length() == 0) {
                event.getHook().editOriginalEmbeds(
                        new CustomEmbedBuilder()
                                .setTitle("NBA Live Board")
                                .setDescription("No live box score games available right now.")
                                .setColor(Color.ORANGE)
                                .build()
                ).queue();
                return;
            }

            List<JSONObject> rows = new ArrayList<>();
            for (int i = 0; i < boxScores.length(); i++) {
                JSONObject game = boxScores.optJSONObject(i);
                if (game != null) {
                    rows.add(game);
                }
            }
            rows.sort(Comparator.comparing(o -> o.optString("date", "")));

            List<String> lines = new ArrayList<>();
            for (JSONObject game : rows) {
                JSONObject home = game.optJSONObject("home_team");
                JSONObject visitor = game.optJSONObject("visitor_team");
                String homeAbbr = home == null ? "HOME" : home.optString("abbreviation", "HOME");
                String awayAbbr = visitor == null ? "AWAY" : visitor.optString("abbreviation", "AWAY");
                int homeScore = game.optInt("home_team_score", 0);
                int awayScore = game.optInt("visitor_team_score", 0);
                String status = game.optString("status", "Scheduled");
                String date = game.optString("date", "");
                String day = date.length() >= 10 ? date.substring(0, 10) : date;
                lines.add("`" + day + "` " + awayAbbr + " " + awayScore + " - " + homeScore + " " + homeAbbr + " • " + status);
                if (lines.size() >= 15) {
                    break;
                }
            }

            event.getHook().editOriginalEmbeds(
                    new CustomEmbedBuilder()
                            .setTitle("NBA Live Board")
                            .setDescription(String.join("\n", lines))
                            .build()
            ).queue();
        } catch (Exception e) {
            event.getHook().editOriginalEmbeds(
                    new CustomEmbedBuilder()
                            .setTitle("Error")
                            .setDescription("Failed to fetch NBA live box scores. " + NbaApiClient.apiErrorForUser(e))
                            .setColor(Color.RED)
                            .build()
            ).queue();
        }
    }
}
