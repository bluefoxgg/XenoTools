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

            int season = NbaApiClient.currentNbaSeason();
            JSONObject seasonAverages = apiClient.fetchSeasonAverages(playerId, season);
            if (seasonAverages == null) {
                seasonAverages = apiClient.fetchSeasonAverages(playerId, season - 1);
                if (seasonAverages != null) {
                    season = season - 1;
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
                        .setField("FG%", NbaApiClient.percentValue(stats, "fg_pct"), true)
                        .setField("3P%", NbaApiClient.percentValue(stats, "fg3_pct"), true)
                        .setField("FT%", NbaApiClient.percentValue(stats, "ft_pct"), true)
                        .setField("Season", String.valueOf(season), true);
            } else {
                embedBuilder.setField("Season", "No season stats available", true);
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
                            .setDescription("Failed to fetch NBA player data. Try again in a moment.")
                            .setColor(Color.RED)
                            .build()
            ).queue();
        }
    }
}
