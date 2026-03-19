package com.bluefoxhost.commands.sports.nba;

import com.bluefoxhost.util.CustomEmbedBuilder;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import org.json.JSONArray;
import org.json.JSONObject;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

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
            for (int i = 0; i < standings.length(); i++) {
                JSONObject row = standings.optJSONObject(i);
                if (row == null) {
                    continue;
                }
                JSONObject team = row.optJSONObject("team");
                String abbr = team == null ? "TEAM" : team.optString("abbreviation", "TEAM");
                String conf = team == null ? row.optString("conference", "") : team.optString("conference", row.optString("conference", ""));
                int wins = readInt(row, "wins", "win", "w");
                int losses = readInt(row, "losses", "loss", "l");
                int rank = readInt(row, "conference_rank", "rank", "conference_position");
                String line = (rank > 0 ? rank + ". " : "") + abbr + " " + wins + "-" + losses;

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
                            .setDescription("Failed to fetch NBA standings.")
                            .setColor(Color.RED)
                            .build()
            ).queue();
        }
    }

    private static int readInt(JSONObject obj, String... keys) {
        for (String key : keys) {
            if (obj.has(key)) {
                try {
                    return obj.getInt(key);
                } catch (Exception ignored) {
                }
            }
        }
        return 0;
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
}
