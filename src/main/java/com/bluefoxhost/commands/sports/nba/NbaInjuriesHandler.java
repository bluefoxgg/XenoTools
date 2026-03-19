package com.bluefoxhost.commands.sports.nba;

import com.bluefoxhost.util.CustomEmbedBuilder;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import org.json.JSONArray;
import org.json.JSONObject;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

public class NbaInjuriesHandler {
    private final NbaApiClient apiClient;

    public NbaInjuriesHandler(NbaApiClient apiClient) {
        this.apiClient = apiClient;
    }

    public void handle(SlashCommandInteractionEvent event) {
        String teamQuery = NbaApiClient.valueOrEmpty(event.getOption("team") == null ? null : event.getOption("team").getAsString()).trim();
        int limit = event.getOption("limit") == null ? 10 : (int) event.getOption("limit").getAsLong();
        limit = Math.max(1, Math.min(20, limit));

        try {
            Integer teamId = null;
            String title = "NBA Injuries";
            if (!teamQuery.isEmpty()) {
                JSONArray teams = apiClient.fetchTeamsCached();
                JSONObject team = NbaApiClient.resolveTeam(teams, teamQuery);
                if (team == null) {
                    event.getHook().editOriginalEmbeds(
                            new CustomEmbedBuilder()
                                    .setTitle("NBA Injuries")
                                    .setDescription("Could not find team: `" + teamQuery + "`.")
                                    .setColor(Color.ORANGE)
                                    .build()
                    ).queue();
                    return;
                }
                teamId = team.optInt("id");
                title = "NBA Injuries • " + team.optString("full_name", team.optString("name", teamQuery));
            }

            JSONArray injuries = apiClient.fetchPlayerInjuries(teamId, limit);
            if (injuries == null || injuries.length() == 0) {
                event.getHook().editOriginalEmbeds(
                        new CustomEmbedBuilder()
                                .setTitle(title)
                                .setDescription("No injuries found.")
                                .setColor(Color.ORANGE)
                                .build()
                ).queue();
                return;
            }

            List<String> lines = new ArrayList<>();
            for (int i = 0; i < injuries.length(); i++) {
                JSONObject row = injuries.optJSONObject(i);
                if (row == null) {
                    continue;
                }
                JSONObject player = row.optJSONObject("player");
                String playerName = "Unknown Player";
                String teamAbbr = "";
                if (player != null) {
                    playerName = (NbaApiClient.valueOrEmpty(player.optString("first_name", "")) + " "
                            + NbaApiClient.valueOrEmpty(player.optString("last_name", ""))).trim();
                    JSONObject team = player.optJSONObject("team");
                    teamAbbr = team == null ? "" : NbaApiClient.valueOrEmpty(team.optString("abbreviation", ""));
                }
                if (playerName.trim().isEmpty()) {
                    playerName = "Unknown Player";
                }

                String status = NbaApiClient.valueOrEmpty(row.optString("status", "Unknown"));
                String detail = compact(NbaApiClient.valueOrEmpty(row.optString("description", "")), 70);
                String returnDate = NbaApiClient.valueOrEmpty(row.optString("return_date", ""));
                String suffix = "";
                if (!detail.isEmpty()) {
                    suffix += " • " + detail;
                }
                if (!returnDate.isEmpty()) {
                    suffix += " • Return: " + returnDate;
                }
                String teamChunk = teamAbbr.isEmpty() ? "" : " (" + teamAbbr + ")";
                lines.add("`" + status + "` " + playerName + teamChunk + suffix);
                if (lines.size() >= limit) {
                    break;
                }
            }

            event.getHook().editOriginalEmbeds(
                    new CustomEmbedBuilder()
                            .setTitle(title)
                            .setDescription(String.join("\n", lines))
                            .build()
            ).queue();
        } catch (Exception e) {
            event.getHook().editOriginalEmbeds(
                    new CustomEmbedBuilder()
                            .setTitle("Error")
                            .setDescription("Failed to fetch NBA injuries. " + NbaApiClient.apiErrorForUser(e))
                            .setColor(Color.RED)
                            .build()
            ).queue();
        }
    }

    private static String compact(String value, int maxLen) {
        String clean = NbaApiClient.valueOrEmpty(value).replaceAll("\\s+", " ").trim();
        if (clean.length() <= maxLen) {
            return clean;
        }
        return clean.substring(0, Math.max(0, maxLen - 3)) + "...";
    }
}
