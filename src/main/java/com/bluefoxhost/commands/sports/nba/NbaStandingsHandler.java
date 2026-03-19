package com.bluefoxhost.commands.sports.nba;

import com.bluefoxhost.util.CustomEmbedBuilder;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import org.json.JSONArray;
import org.json.JSONObject;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

public class NbaStandingsHandler {
    private final NbaApiClient apiClient;

    public NbaStandingsHandler(NbaApiClient apiClient) {
        this.apiClient = apiClient;
    }

    public void handle(SlashCommandInteractionEvent event) {
        int season = event.getOption("season") == null ? NbaApiClient.currentNbaSeason() : (int) event.getOption("season").getAsLong();

        try {
            JSONArray standings = apiClient.fetchStandings(season);
            if (standings == null || standings.length() == 0) {
                event.getHook().editOriginalEmbeds(
                        new CustomEmbedBuilder()
                                .setTitle("NBA Standings")
                                .setDescription("No standings found for season `" + season + "`.")
                                .setColor(Color.ORANGE)
                                .build()
                ).queue();
                return;
            }

            List<String> east = new ArrayList<>();
            List<String> west = new ArrayList<>();
            List<JSONObject> rows = new ArrayList<>();
            for (int i = 0; i < standings.length(); i++) {
                JSONObject row = standings.optJSONObject(i);
                if (row == null) {
                    continue;
                }
                rows.add(row);
            }

            rows.sort((left, right) -> {
                int leftConference = conferenceSortKey(left);
                int rightConference = conferenceSortKey(right);
                if (leftConference != rightConference) {
                    return Integer.compare(leftConference, rightConference);
                }

                int leftRank = standingRankSortKey(left);
                int rightRank = standingRankSortKey(right);
                if (leftRank != rightRank) {
                    return Integer.compare(leftRank, rightRank);
                }

                int leftWins = NbaApiClient.readInt(left, "wins", "win", "w");
                int rightWins = NbaApiClient.readInt(right, "wins", "win", "w");
                return Integer.compare(rightWins, leftWins);
            });

            for (JSONObject row : rows) {
                JSONObject team = row.optJSONObject("team");
                String abbr = team == null ? "TEAM" : team.optString("abbreviation", "TEAM");
                String conf = team == null ? row.optString("conference", "") : team.optString("conference", row.optString("conference", ""));
                int wins = NbaApiClient.readInt(row, "wins", "win", "w");
                int losses = NbaApiClient.readInt(row, "losses", "loss", "l");
                int rank = NbaApiClient.readInt(row, "conference_rank", "rank", "conference_position");
                String conferenceRecord = NbaApiClient.valueOrEmpty(row.optString("conference_record", ""));
                String line = (rank > 0 ? rank + ". " : "") + abbr + " " + wins + "-" + losses;
                if (!conferenceRecord.isEmpty()) {
                    line += " (`" + conferenceRecord + "` conf)";
                }

                if ("east".equalsIgnoreCase(conf)) {
                    east.add(line);
                } else if ("west".equalsIgnoreCase(conf)) {
                    west.add(line);
                }
            }

            CustomEmbedBuilder embed = new CustomEmbedBuilder()
                    .setTitle("NBA Standings • " + season);

            if (!east.isEmpty()) {
                embed.setField("East", String.join("\n", truncate(east, 15)), true);
            }
            if (!west.isEmpty()) {
                embed.setField("West", String.join("\n", truncate(west, 15)), true);
            }
            if (east.isEmpty() && west.isEmpty()) {
                embed.setDescription("Standings data format was unexpected for season `" + season + "`.");
            }

            event.getHook().editOriginalEmbeds(embed.build()).queue();
        } catch (Exception e) {
            event.getHook().editOriginalEmbeds(
                    new CustomEmbedBuilder()
                            .setTitle("Error")
                            .setDescription("Failed to fetch NBA standings. " + NbaApiClient.apiErrorForUser(e))
                            .setColor(Color.RED)
                            .build()
            ).queue();
        }
    }

    private static List<String> truncate(List<String> input, int max) {
        List<String> out = new ArrayList<>();
        for (String value : input) {
            out.add(value);
            if (out.size() >= Math.max(1, max)) {
                break;
            }
        }
        return out;
    }

    private static int conferenceSortKey(JSONObject row) {
        JSONObject team = row.optJSONObject("team");
        String conf = team == null ? row.optString("conference", "") : team.optString("conference", row.optString("conference", ""));
        return "east".equalsIgnoreCase(conf) ? 0 : 1;
    }

    private static int standingRankSortKey(JSONObject row) {
        int rank = NbaApiClient.readInt(row, "conference_rank", "rank", "conference_position");
        return rank <= 0 ? Integer.MAX_VALUE : rank;
    }
}
