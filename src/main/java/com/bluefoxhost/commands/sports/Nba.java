package com.bluefoxhost.commands.sports;

import com.bluefoxhost.commands.Command;
import com.bluefoxhost.util.CustomEmbedBuilder;
import io.github.cdimascio.dotenv.Dotenv;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.CommandData;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import org.json.JSONArray;
import org.json.JSONObject;

import java.awt.Color;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

public class Nba extends Command {
    private static final OkHttpClient HTTP_CLIENT = new OkHttpClient.Builder()
            .readTimeout(10, TimeUnit.SECONDS)
            .callTimeout(15, TimeUnit.SECONDS)
            .build();

    private final String apiKey;

    public Nba() {
        super(Commands.slash("nba", "NBA player quick lookup")
                .addOption(OptionType.STRING, "player", "Player name (example: luka)", true));
        Dotenv dotenv = Dotenv.load();
        this.apiKey = valueOrEmpty(dotenv.get("BALLDONTLIE_API_KEY"));
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        String query = event.getOption("player") == null ? "" : valueOrEmpty(event.getOption("player").getAsString()).trim();
        if (query.isEmpty()) {
            CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                    .setTitle(tr(event, "common.error"))
                    .setDescription(tr(event, "nba.player_required"))
                    .setColor(Color.RED);
            event.replyEmbeds(embedBuilder.build()).setEphemeral(true).queue();
            return;
        }
        if (apiKey.isEmpty()) {
            CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                    .setTitle(tr(event, "common.error"))
                    .setDescription(tr(event, "nba.not_configured"))
                    .setColor(Color.RED);
            event.replyEmbeds(embedBuilder.build()).setEphemeral(true).queue();
            return;
        }

        event.deferReply().queue();

        try {
            JSONArray players = searchPlayers(query);
            if (players.length() == 0) {
                CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                        .setTitle(tr(event, "nba.not_found_title"))
                        .setDescription(tr(event, "nba.not_found_desc", query))
                        .setColor(Color.ORANGE);
                event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
                return;
            }

            JSONObject bestPlayer = pickBestPlayer(players, query);
            int playerId = bestPlayer.optInt("id");
            String firstName = bestPlayer.optString("first_name", "");
            String lastName = bestPlayer.optString("last_name", "");
            String playerName = (firstName + " " + lastName).trim();
            String position = valueOrEmpty(bestPlayer.optString("position", ""));
            JSONObject team = bestPlayer.optJSONObject("team");
            String teamName = team == null ? tr(event, "common.unknown") : valueOrEmpty(team.optString("full_name", tr(event, "common.unknown")));
            String conference = team == null ? tr(event, "common.unknown") : valueOrEmpty(team.optString("conference", tr(event, "common.unknown")));
            String division = team == null ? tr(event, "common.unknown") : valueOrEmpty(team.optString("division", tr(event, "common.unknown")));

            int season = currentNbaSeason();
            JSONObject seasonAverages = fetchSeasonAverages(playerId, season);
            if (seasonAverages == null) {
                seasonAverages = fetchSeasonAverages(playerId, season - 1);
                if (seasonAverages != null) {
                    season = season - 1;
                }
            }

            CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                    .setTitle(tr(event, "nba.player_title", playerName))
                    .setDescription(tr(event, "nba.player_desc", teamName))
                    .setField(tr(event, "nba.position"), displayOrDash(position), true)
                    .setField(tr(event, "nba.conference"), displayOrDash(conference), true)
                    .setField(tr(event, "nba.division"), displayOrDash(division), true);

            if (seasonAverages != null) {
                JSONObject stats = seasonAverages.optJSONObject("stats");
                if (stats == null) {
                    stats = seasonAverages;
                }
                embedBuilder
                        .setField(tr(event, "nba.stat_pts"), statValue(stats, "pts"), true)
                        .setField(tr(event, "nba.stat_reb"), statValue(stats, "reb"), true)
                        .setField(tr(event, "nba.stat_ast"), statValue(stats, "ast"), true)
                        .setField(tr(event, "nba.stat_fg_pct"), percentValue(stats, "fg_pct"), true)
                        .setField(tr(event, "nba.stat_fg3_pct"), percentValue(stats, "fg3_pct"), true)
                        .setField(tr(event, "nba.stat_ft_pct"), percentValue(stats, "ft_pct"), true)
                        .setField(tr(event, "nba.season"), String.valueOf(season), true);
            } else {
                embedBuilder.setField(tr(event, "nba.season"), tr(event, "nba.no_season_stats"), true);
            }

            List<String> suggestions = topAlternativeNames(players, query, playerName);
            if (!suggestions.isEmpty()) {
                embedBuilder.setField(tr(event, "nba.did_you_mean"), String.join(", ", suggestions), false);
            }

            event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
        } catch (Exception e) {
            CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                    .setTitle(tr(event, "common.error"))
                    .setDescription(tr(event, "nba.lookup_failed"))
                    .setColor(Color.RED);
            event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
        }
    }

    private JSONArray searchPlayers(String query) throws Exception {
        HttpUrl url = HttpUrl.parse("https://api.balldontlie.io/v1/players")
                .newBuilder()
                .addQueryParameter("search", query)
                .addQueryParameter("per_page", "25")
                .build();
        JSONObject body = getJson(url);
        return body == null ? new JSONArray() : body.optJSONArray("data");
    }

    private JSONObject fetchSeasonAverages(int playerId, int season) throws Exception {
        HttpUrl primaryUrl = HttpUrl.parse("https://api.balldontlie.io/nba/v1/season_averages/general")
                .newBuilder()
                .addQueryParameter("season", String.valueOf(season))
                .addQueryParameter("season_type", "regular")
                .addQueryParameter("type", "base")
                .addQueryParameter("player_ids[]", String.valueOf(playerId))
                .build();
        JSONObject body = getJson(primaryUrl);
        JSONObject parsed = parseSeasonAverageResponse(body);
        if (parsed != null) {
            return parsed;
        }

        HttpUrl fallbackUrl = HttpUrl.parse("https://api.balldontlie.io/nba/v1/season_averages/general")
                .newBuilder()
                .addQueryParameter("season", String.valueOf(season))
                .addQueryParameter("season_type", "regular")
                .addQueryParameter("type", "base")
                .addQueryParameter("player_ids", String.valueOf(playerId))
                .build();
        body = getJson(fallbackUrl);
        return parseSeasonAverageResponse(body);
    }

    private static JSONObject parseSeasonAverageResponse(JSONObject body) {
        if (body == null) {
            return null;
        }
        JSONArray data = body.optJSONArray("data");
        if (data == null || data.length() == 0) {
            return null;
        }
        return data.optJSONObject(0);
    }

    private JSONObject getJson(HttpUrl url) throws Exception {
        Request.Builder requestBuilder = new Request.Builder().url(url);
        if (!apiKey.isEmpty()) {
            requestBuilder.header("Authorization", apiKey);
        }
        Request request = requestBuilder.build();
        try (Response response = HTTP_CLIENT.newCall(request).execute()) {
            if (!response.isSuccessful() || response.body() == null) {
                return null;
            }
            return new JSONObject(response.body().string());
        }
    }

    private static JSONObject pickBestPlayer(JSONArray players, String query) {
        String normalizedQuery = normalize(query);
        JSONObject best = players.optJSONObject(0);
        int bestScore = Integer.MIN_VALUE;

        for (int i = 0; i < players.length(); i++) {
            JSONObject player = players.optJSONObject(i);
            if (player == null) {
                continue;
            }
            String first = valueOrEmpty(player.optString("first_name"));
            String last = valueOrEmpty(player.optString("last_name"));
            String full = (first + " " + last).trim();
            int score = scoreCandidate(normalizedQuery, normalize(full), normalize(first), normalize(last));
            if (score > bestScore) {
                bestScore = score;
                best = player;
            }
        }

        return best == null ? new JSONObject() : best;
    }

    private static int scoreCandidate(String query, String full, String first, String last) {
        if (query.equals(full)) {
            return 1000;
        }
        if (query.equals(first) || query.equals(last)) {
            return 900;
        }
        if (full.startsWith(query)) {
            return 800;
        }
        if (first.startsWith(query) || last.startsWith(query)) {
            return 700;
        }
        if (full.contains(query)) {
            return 600;
        }
        int dist = levenshteinDistance(query, full);
        return 500 - Math.min(dist * 20, 480);
    }

    private static List<String> topAlternativeNames(JSONArray players, String query, String selectedName) {
        List<JSONObject> candidateList = new ArrayList<>();
        for (int i = 0; i < players.length(); i++) {
            JSONObject p = players.optJSONObject(i);
            if (p != null) {
                candidateList.add(p);
            }
        }
        candidateList.sort((a, b) -> {
            String aName = (valueOrEmpty(a.optString("first_name")) + " " + valueOrEmpty(a.optString("last_name"))).trim();
            String bName = (valueOrEmpty(b.optString("first_name")) + " " + valueOrEmpty(b.optString("last_name"))).trim();
            int as = scoreCandidate(normalize(query), normalize(aName), normalize(valueOrEmpty(a.optString("first_name"))), normalize(valueOrEmpty(a.optString("last_name"))));
            int bs = scoreCandidate(normalize(query), normalize(bName), normalize(valueOrEmpty(b.optString("first_name"))), normalize(valueOrEmpty(b.optString("last_name"))));
            return Integer.compare(bs, as);
        });

        List<String> names = new ArrayList<>();
        for (JSONObject player : candidateList) {
            String name = (valueOrEmpty(player.optString("first_name")) + " " + valueOrEmpty(player.optString("last_name"))).trim();
            if (name.isEmpty() || name.equalsIgnoreCase(selectedName)) {
                continue;
            }
            names.add(name);
            if (names.size() >= 3) {
                break;
            }
        }
        return names;
    }

    private static String normalize(String input) {
        return valueOrEmpty(input)
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9 ]", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    private static int levenshteinDistance(String a, String b) {
        if (a.equals(b)) {
            return 0;
        }
        if (a.isEmpty()) {
            return b.length();
        }
        if (b.isEmpty()) {
            return a.length();
        }
        int[] prev = new int[b.length() + 1];
        int[] cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) {
            prev[j] = j;
        }
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                int insert = cur[j - 1] + 1;
                int delete = prev[j] + 1;
                int replace = prev[j - 1] + cost;
                cur[j] = Math.min(insert, Math.min(delete, replace));
            }
            int[] tmp = prev;
            prev = cur;
            cur = tmp;
        }
        return prev[b.length()];
    }

    private static int currentNbaSeason() {
        LocalDate nowUtc = LocalDate.now(ZoneOffset.UTC);
        return nowUtc.getMonthValue() >= 10 ? nowUtc.getYear() : nowUtc.getYear() - 1;
    }

    private static String statValue(JSONObject stats, String key) {
        if (stats == null || !stats.has(key)) {
            return "-";
        }
        return String.format(Locale.US, "%.1f", stats.optDouble(key, 0.0d));
    }

    private static String percentValue(JSONObject stats, String key) {
        if (stats == null || !stats.has(key)) {
            return "-";
        }
        double raw = stats.optDouble(key, 0.0d);
        return String.format(Locale.US, "%.1f%%", raw * 100.0d);
    }

    private static String displayOrDash(String value) {
        return value == null || value.trim().isEmpty() ? "-" : value;
    }

    private static String valueOrEmpty(String value) {
        return value == null ? "" : value;
    }
}
