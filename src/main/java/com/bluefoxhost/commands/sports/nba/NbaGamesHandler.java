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
import java.util.Locale;

public class NbaGamesHandler {
    private final NbaApiClient apiClient;

    public NbaGamesHandler(NbaApiClient apiClient) {
        this.apiClient = apiClient;
    }

    public void handle(SlashCommandInteractionEvent event) {
        String date = NbaApiClient.valueOrEmpty(event.getOption("date") == null ? null : event.getOption("date").getAsString()).trim();
        String teamQueryRaw = NbaApiClient.valueOrEmpty(event.getOption("team") == null ? null : event.getOption("team").getAsString()).trim();
        String teamQuery = teamQueryRaw.toLowerCase(Locale.ROOT);
        int limit = event.getOption("limit") == null ? 10 : (int) event.getOption("limit").getAsLong();
        limit = Math.max(1, Math.min(25, limit));
        String today = LocalDate.now(ZoneOffset.UTC).toString();
        boolean teamSeasonMode = !teamQuery.isEmpty() && date.isEmpty();
        if (date.isEmpty()) {
            date = today;
        }

        try {
            JSONArray games;
            String title;
            if (teamSeasonMode) {
                JSONArray teams = apiClient.fetchTeams();
                JSONObject team = resolveTeam(teams, teamQuery);
                if (team == null) {
                    event.getHook().editOriginalEmbeds(
                            new CustomEmbedBuilder()
                                    .setTitle("NBA Games")
                                    .setDescription("Could not find team: `" + teamQueryRaw + "`.")
                                    .setColor(Color.ORANGE)
                                    .build()
                    ).queue();
                    return;
                }
                int teamId = team.optInt("id", 0);
                String teamName = team.optString("full_name", team.optString("name", teamQueryRaw));
                String seasonEnd = seasonEndDate(today);
                games = apiClient.fetchTeamGamesInRange(teamId, today, seasonEnd, limit);
                title = "NBA Upcoming • " + teamName;
            } else {
                games = apiClient.fetchGames(date, 100);
                title = "NBA Games • " + date;
            }

            List<JSONObject> rows = new ArrayList<>();
            for (int i = 0; i < games.length(); i++) {
                JSONObject game = games.optJSONObject(i);
                if (game == null) {
                    continue;
                }
                if (!teamQuery.isEmpty() && !teamSeasonMode) {
                    JSONObject home = game.optJSONObject("home_team");
                    JSONObject visitor = game.optJSONObject("visitor_team");
                    String homeAbbr = home == null ? "" : home.optString("abbreviation", "");
                    String visitorAbbr = visitor == null ? "" : visitor.optString("abbreviation", "");
                    String homeName = home == null ? "" : home.optString("full_name", "");
                    String visitorName = visitor == null ? "" : visitor.optString("full_name", "");
                    String haystack = (homeAbbr + " " + visitorAbbr + " " + homeName + " " + visitorName).toLowerCase(Locale.ROOT);
                    if (!haystack.contains(teamQuery)) {
                        continue;
                    }
                }
                rows.add(game);
            }
            rows.sort(Comparator.comparing(o -> o.optString("date", "")));

            List<String> lines = new ArrayList<>();
            for (JSONObject game : rows) {
                JSONObject home = game.optJSONObject("home_team");
                JSONObject visitor = game.optJSONObject("visitor_team");
                String homeAbbr = home == null ? "HOME" : home.optString("abbreviation", "HOME");
                String visitorAbbr = visitor == null ? "AWAY" : visitor.optString("abbreviation", "AWAY");
                String status = game.optString("status", "Unknown");
                int homeScore = game.optInt("home_team_score", 0);
                int visitorScore = game.optInt("visitor_team_score", 0);
                String gameDate = game.optString("date", "");
                String day = gameDate.length() >= 10 ? gameDate.substring(0, 10) : gameDate;

                String scoreChunk = ("Final".equalsIgnoreCase(status) || status.startsWith("Q") || status.startsWith("Halftime"))
                        ? (visitorScore + " - " + homeScore)
                        : "vs";
                lines.add("`" + day + "` • `" + visitorAbbr + " " + scoreChunk + " " + homeAbbr + "` • " + status);
                if (lines.size() >= limit) {
                    break;
                }
            }

            if (lines.isEmpty()) {
                event.getHook().editOriginalEmbeds(
                        new CustomEmbedBuilder()
                                .setTitle("NBA Games")
                                .setDescription("No games found for `" + date + "`" + (teamQuery.isEmpty() ? "." : " with team filter `" + teamQueryRaw + "`."))
                                .setColor(Color.ORANGE)
                                .build()
                ).queue();
                return;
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
                            .setDescription("Failed to fetch NBA games.")
                            .setColor(Color.RED)
                            .build()
            ).queue();
        }
    }

    private static JSONObject resolveTeam(JSONArray teams, String queryLower) {
        JSONObject containsCandidate = null;
        for (int i = 0; i < teams.length(); i++) {
            JSONObject team = teams.optJSONObject(i);
            if (team == null) {
                continue;
            }
            String abbr = team.optString("abbreviation", "").toLowerCase(Locale.ROOT);
            String name = team.optString("name", "").toLowerCase(Locale.ROOT);
            String fullName = team.optString("full_name", "").toLowerCase(Locale.ROOT);
            if (queryLower.equals(abbr) || queryLower.equals(name) || queryLower.equals(fullName)) {
                return team;
            }
            if (containsCandidate == null && (abbr.contains(queryLower) || name.contains(queryLower) || fullName.contains(queryLower))) {
                containsCandidate = team;
            }
        }
        return containsCandidate;
    }

    private static String seasonEndDate(String todayIso) {
        LocalDate today = LocalDate.parse(todayIso);
        int year = today.getYear();
        int month = today.getMonthValue();
        int endYear;
        if (month >= 10) {
            endYear = year + 1;
        } else if (month <= 6) {
            endYear = year;
        } else {
            endYear = year + 1;
        }
        return LocalDate.of(endYear, 6, 30).toString();
    }
}
