package com.bluefoxhost.commands.sports.nba;

import com.bluefoxhost.util.CustomEmbedBuilder;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import org.json.JSONArray;
import org.json.JSONObject;

import java.awt.Color;
import java.util.List;

public class NbaPlayerHandler {
    private final NbaApiClient apiClient;

    public NbaPlayerHandler(NbaApiClient apiClient) {
        this.apiClient = apiClient;
    }

    public void handle(SlashCommandInteractionEvent event) {
        String query = event.getOption("name") == null ? "" : NbaApiClient.valueOrEmpty(event.getOption("name").getAsString()).trim();
        String seasonType = NbaApiClient.valueOrEmpty(event.getOption("season_type") == null ? null : event.getOption("season_type").getAsString()).trim();
        boolean explicitSeason = event.getOption("season") != null;
        int season = explicitSeason
                ? (int) event.getOption("season").getAsLong()
                : NbaApiClient.currentNbaSeason();
        if (seasonType.isEmpty()) {
            seasonType = "regular";
        }

        if (query.isEmpty()) {
            event.getHook().editOriginalEmbeds(
                    new CustomEmbedBuilder()
                            .setTitle("Error")
                            .setDescription("Please provide a player name.")
                            .setColor(Color.RED)
                            .build()
            ).queue();
            return;
        }

        try {
            JSONArray players = apiClient.searchPlayers(query);
            if (players == null || players.length() == 0) {
                event.getHook().editOriginalEmbeds(
                        new CustomEmbedBuilder()
                                .setTitle("Player Not Found")
                                .setDescription("No NBA players matched: `" + query + "`")
                                .setColor(Color.ORANGE)
                                .build()
                ).queue();
                return;
            }

            JSONObject bestPlayer = NbaApiClient.pickBestPlayer(players, query);
            int playerId = bestPlayer.optInt("id");
            String firstName = bestPlayer.optString("first_name", "");
            String lastName = bestPlayer.optString("last_name", "");
            String playerName = (firstName + " " + lastName).trim();
            String position = NbaApiClient.valueOrEmpty(bestPlayer.optString("position", ""));
            JSONObject team = bestPlayer.optJSONObject("team");
            String teamName = team == null ? "Unknown" : NbaApiClient.valueOrEmpty(team.optString("full_name", "Unknown"));
            String conference = team == null ? "Unknown" : NbaApiClient.valueOrEmpty(team.optString("conference", "Unknown"));
            String division = team == null ? "Unknown" : NbaApiClient.valueOrEmpty(team.optString("division", "Unknown"));

            JSONObject seasonAverages = apiClient.fetchSeasonAverages(playerId, season, seasonType);
            int seasonUsed = season;
            if (seasonAverages == null && !explicitSeason && "regular".equalsIgnoreCase(seasonType)) {
                seasonAverages = apiClient.fetchSeasonAverages(playerId, season - 1);
                if (seasonAverages != null) {
                    seasonUsed = season - 1;
                }
            }

            CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                    .setTitle("NBA: " + playerName)
                    .setDescription("Team: **" + teamName + "**")
                    .setField("Position", NbaApiClient.displayOrDash(position), true)
                    .setField("Conference", NbaApiClient.displayOrDash(conference), true)
                    .setField("Division", NbaApiClient.displayOrDash(division), true);

            if (seasonAverages != null) {
                JSONObject stats = seasonAverages.optJSONObject("stats");
                if (stats == null) {
                    stats = seasonAverages;
                }
                embedBuilder
                        .setField("PTS", NbaApiClient.statValue(stats, "pts"), true)
                        .setField("REB", NbaApiClient.statValue(stats, "reb"), true)
                        .setField("AST", NbaApiClient.statValue(stats, "ast"), true)
                        .setField("STL", NbaApiClient.statValue(stats, "stl"), true)
                        .setField("BLK", NbaApiClient.statValue(stats, "blk"), true)
                        .setField("TOV", NbaApiClient.statValueFlexible(stats, "turnover", "tov"), true)
                        .setField("MIN", NbaApiClient.displayOrDash(NbaApiClient.valueOrEmpty(stats.optString("min", "-"))), true)
                        .setField("GP", String.valueOf(NbaApiClient.readInt(stats, "games_played", "gp")), true)
                        .setField("FG%", NbaApiClient.percentValue(stats, "fg_pct"), true)
                        .setField("3P%", NbaApiClient.percentValue(stats, "fg3_pct"), true)
                        .setField("FT%", NbaApiClient.percentValue(stats, "ft_pct"), true)
                        .setField("Season", seasonUsed + " (" + seasonType + ")", true);
            } else {
                embedBuilder.setField("Season", "No season stats available for " + season + " (" + seasonType + ")", false);
            }

            List<String> suggestions = NbaApiClient.topAlternativeNames(players, query, playerName);
            if (!suggestions.isEmpty()) {
                embedBuilder.setField("Other Matches", String.join(", ", suggestions), false);
            }

            event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
        } catch (Exception e) {
            event.getHook().editOriginalEmbeds(
                    new CustomEmbedBuilder()
                            .setTitle("Error")
                            .setDescription("Failed to fetch NBA player data. " + NbaApiClient.apiErrorForUser(e))
                            .setColor(Color.RED)
                            .build()
            ).queue();
        }
    }
}
