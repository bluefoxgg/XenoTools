package com.bluefoxhost.commands.sports.nba;

import com.bluefoxhost.util.CustomEmbedBuilder;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import org.json.JSONArray;
import org.json.JSONObject;

import java.awt.Color;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class NbaTeamHandler {
    private final NbaApiClient apiClient;

    public NbaTeamHandler(NbaApiClient apiClient) {
        this.apiClient = apiClient;
    }

    public void handle(SlashCommandInteractionEvent event) {
        String teamQuery = NbaApiClient.valueOrEmpty(event.getOption("team") == null ? null : event.getOption("team").getAsString()).trim();
        int season = event.getOption("season") == null ? NbaApiClient.currentNbaSeason() : (int) event.getOption("season").getAsLong();
        int limit = event.getOption("limit") == null ? 5 : (int) event.getOption("limit").getAsLong();
        limit = Math.max(1, Math.min(10, limit));

        if (teamQuery.isEmpty()) {
            event.getHook().editOriginalEmbeds(
                    new CustomEmbedBuilder()
                            .setTitle("NBA Team")
                            .setDescription("Please provide a team.")
                            .setColor(Color.ORANGE)
                            .build()
            ).queue();
            return;
        }

        try {
            JSONArray teams = apiClient.fetchTeamsCached();
            JSONObject team = NbaApiClient.resolveTeam(teams, teamQuery);
            if (team == null) {
                event.getHook().editOriginalEmbeds(
                        new CustomEmbedBuilder()
                                .setTitle("NBA Team")
                                .setDescription("Could not find team: `" + teamQuery + "`.")
                                .setColor(Color.ORANGE)
                                .build()
                ).queue();
                return;
            }

            int teamId = team.optInt("id", 0);
            String abbr = team.optString("abbreviation", "TEAM");
            String fullName = team.optString("full_name", team.optString("name", "Unknown Team"));
            String conference = team.optString("conference", "-");
            String division = team.optString("division", "-");

            JSONObject standing = findStanding(apiClient.fetchStandings(season), teamId);
            String record = "-";
            String rank = "-";
            if (standing != null) {
                int wins = NbaApiClient.readInt(standing, "wins", "win", "w");
                int losses = NbaApiClient.readInt(standing, "losses", "loss", "l");
                int confRank = NbaApiClient.readInt(standing, "conference_rank", "rank");
                int divRank = NbaApiClient.readInt(standing, "division_rank");
                record = wins + "-" + losses;
                rank = (confRank > 0 ? "#" + confRank + " " + conference : "-")
                        + (divRank > 0 ? " • Div #" + divRank : "");
            }

            String today = LocalDate.now(ZoneOffset.UTC).toString();
            String end = seasonEndDate(today);
            JSONArray upcoming = apiClient.fetchTeamGamesInRange(teamId, today, end, limit);
            List<String> scheduleLines = new ArrayList<>();
            List<JSONObject> rows = new ArrayList<>();
            for (int i = 0; i < upcoming.length(); i++) {
                JSONObject game = upcoming.optJSONObject(i);
                if (game != null) {
                    rows.add(game);
                }
            }
            rows.sort(Comparator.comparing(o -> o.optString("date", "")));
            for (JSONObject game : rows) {
                JSONObject home = game.optJSONObject("home_team");
                JSONObject visitor = game.optJSONObject("visitor_team");
                String homeAbbr = home == null ? "HOME" : home.optString("abbreviation", "HOME");
                String visitorAbbr = visitor == null ? "AWAY" : visitor.optString("abbreviation", "AWAY");
                int homeId = home == null ? 0 : home.optInt("id");
                int visitorId = visitor == null ? 0 : visitor.optInt("id");
                String opponent = homeId == teamId ? visitorAbbr : homeAbbr;
                String location = homeId == teamId ? "vs" : "@";
                String status = game.optString("status", "Scheduled");
                String date = game.optString("date", "");
                String day = date.length() >= 10 ? date.substring(0, 10) : date;
                if (visitorId == teamId || homeId == teamId) {
                    scheduleLines.add("`" + day + "` " + location + " " + opponent + " • " + status);
                }
                if (scheduleLines.size() >= limit) {
                    break;
                }
            }

            CustomEmbedBuilder embed = new CustomEmbedBuilder()
                    .setTitle("NBA Team: " + fullName)
                    .setDescription("`" + abbr + "` • " + conference + " • " + division)
                    .setField("Season", String.valueOf(season), true)
                    .setField("Record", record, true)
                    .setField("Rank", rank, true);

            if (scheduleLines.isEmpty()) {
                embed.setField("Upcoming Games", "No upcoming games found.", false);
            } else {
                embed.setField("Upcoming Games", String.join("\n", scheduleLines), false);
            }

            event.getHook().editOriginalEmbeds(embed.build()).queue();
        } catch (Exception e) {
            event.getHook().editOriginalEmbeds(
                    new CustomEmbedBuilder()
                            .setTitle("Error")
                            .setDescription("Failed to fetch NBA team data. " + NbaApiClient.apiErrorForUser(e))
                            .setColor(Color.RED)
                            .build()
            ).queue();
        }
    }

    private static JSONObject findStanding(JSONArray standings, int teamId) {
        for (int i = 0; i < standings.length(); i++) {
            JSONObject row = standings.optJSONObject(i);
            if (row == null) {
                continue;
            }
            JSONObject team = row.optJSONObject("team");
            if (team != null && team.optInt("id") == teamId) {
                return row;
            }
        }
        return null;
    }

    private static String seasonEndDate(String todayIso) {
        LocalDate today = LocalDate.parse(todayIso);
        int year = today.getYear();
        int month = today.getMonthValue();
        int endYear = month >= 10 ? year + 1 : (month <= 6 ? year : year + 1);
        return LocalDate.of(endYear, 6, 30).toString();
    }
}
