package com.bluefoxhost.commands.sports.nba;

import com.bluefoxhost.util.CustomEmbedBuilder;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import org.json.JSONArray;
import org.json.JSONObject;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class NbaGameLogHandler {
    private final NbaApiClient apiClient;

    public NbaGameLogHandler(NbaApiClient apiClient) {
        this.apiClient = apiClient;
    }

    public void handle(SlashCommandInteractionEvent event) {
        String query = NbaApiClient.valueOrEmpty(event.getOption("player") == null ? null : event.getOption("player").getAsString()).trim();
        int season = event.getOption("season") == null ? NbaApiClient.currentNbaSeason() : (int) event.getOption("season").getAsLong();
        int limit = event.getOption("limit") == null ? 5 : (int) event.getOption("limit").getAsLong();
        limit = Math.max(1, Math.min(10, limit));

        if (query.isEmpty()) {
            event.getHook().editOriginalEmbeds(
                    new CustomEmbedBuilder()
                            .setTitle("NBA Game Log")
                            .setDescription("Please provide a player.")
                            .setColor(Color.ORANGE)
                            .build()
            ).queue();
            return;
        }

        try {
            JSONArray players = apiClient.searchPlayers(query);
            if (players == null || players.length() == 0) {
                event.getHook().editOriginalEmbeds(
                        new CustomEmbedBuilder()
                                .setTitle("NBA Game Log")
                                .setDescription("No player found for `" + query + "`.")
                                .setColor(Color.ORANGE)
                                .build()
                ).queue();
                return;
            }

            JSONObject player = NbaApiClient.pickBestPlayer(players, query);
            int playerId = player.optInt("id", 0);
            String playerName = (NbaApiClient.valueOrEmpty(player.optString("first_name")) + " "
                    + NbaApiClient.valueOrEmpty(player.optString("last_name"))).trim();
            if (playerName.isEmpty()) {
                playerName = "Unknown Player";
            }

            JSONArray stats = apiClient.fetchPlayerStatsForSeason(playerId, season, Math.max(limit * 4, 20));
            if (stats == null || stats.length() == 0) {
                event.getHook().editOriginalEmbeds(
                        new CustomEmbedBuilder()
                                .setTitle("NBA Game Log")
                                .setDescription("No game log stats found for " + playerName + " in season `" + season + "`.")
                                .setColor(Color.ORANGE)
                                .build()
                ).queue();
                return;
            }

            List<JSONObject> rows = new ArrayList<>();
            for (int i = 0; i < stats.length(); i++) {
                JSONObject row = stats.optJSONObject(i);
                if (row != null) {
                    rows.add(row);
                }
            }
            rows.sort(Comparator.comparing((JSONObject row) -> {
                JSONObject game = row.optJSONObject("game");
                return game == null ? "" : game.optString("date", "");
            }).reversed());

            List<String> lines = new ArrayList<>();
            for (JSONObject row : rows) {
                JSONObject game = row.optJSONObject("game");
                JSONObject team = row.optJSONObject("team");
                if (game == null || team == null) {
                    continue;
                }

                String dateRaw = game.optString("date", "");
                String day = dateRaw.length() >= 10 ? dateRaw.substring(0, 10) : dateRaw;
                JSONObject home = game.optJSONObject("home_team");
                JSONObject visitor = game.optJSONObject("visitor_team");
                int teamId = team.optInt("id", 0);
                int homeId = home == null ? 0 : home.optInt("id", 0);
                int visitorId = visitor == null ? 0 : visitor.optInt("id", 0);
                String homeAbbr = home == null ? "HOME" : home.optString("abbreviation", "HOME");
                String awayAbbr = visitor == null ? "AWAY" : visitor.optString("abbreviation", "AWAY");
                String opponent = teamId == homeId ? awayAbbr : homeAbbr;
                String location = teamId == homeId ? "vs" : "@";

                int homeScore = game.optInt("home_team_score", 0);
                int awayScore = game.optInt("visitor_team_score", 0);
                String resultChunk = "";
                if (homeScore > 0 || awayScore > 0) {
                    int teamScore = teamId == homeId ? homeScore : awayScore;
                    int oppScore = teamId == homeId ? awayScore : homeScore;
                    String result = teamScore > oppScore ? "W" : (teamScore < oppScore ? "L" : "T");
                    resultChunk = " • " + result + " " + teamScore + "-" + oppScore;
                }

                int pts = NbaApiClient.readInt(row, "pts");
                int reb = NbaApiClient.readInt(row, "reb");
                int ast = NbaApiClient.readInt(row, "ast");
                String min = NbaApiClient.valueOrEmpty(row.optString("min", "-"));
                lines.add("`" + day + "` " + location + " " + opponent + resultChunk
                        + " • " + pts + "/" + reb + "/" + ast + " P/R/A"
                        + " • " + min + " MIN");

                if (lines.size() >= limit) {
                    break;
                }
            }

            if (lines.isEmpty()) {
                event.getHook().editOriginalEmbeds(
                        new CustomEmbedBuilder()
                                .setTitle("NBA Game Log")
                                .setDescription("No readable game logs were returned for " + playerName + ".")
                                .setColor(Color.ORANGE)
                                .build()
                ).queue();
                return;
            }

            event.getHook().editOriginalEmbeds(
                    new CustomEmbedBuilder()
                            .setTitle("NBA Game Log: " + playerName)
                            .setDescription("Season `" + season + "`\n\n" + String.join("\n", lines))
                            .build()
            ).queue();
        } catch (Exception e) {
            event.getHook().editOriginalEmbeds(
                    new CustomEmbedBuilder()
                            .setTitle("Error")
                            .setDescription("Failed to fetch NBA game logs. " + NbaApiClient.apiErrorForUser(e))
                            .setColor(Color.RED)
                            .build()
            ).queue();
        }
    }
}
