package com.bluefoxhost.commands.sports.nba;

import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import org.json.JSONArray;
import org.json.JSONObject;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.concurrent.TimeUnit;

public class NbaApiClient {
    private static final OkHttpClient HTTP_CLIENT = new OkHttpClient.Builder()
            .readTimeout(10, TimeUnit.SECONDS)
            .callTimeout(15, TimeUnit.SECONDS)
            .build();

    private final String apiKey;

    public NbaApiClient(String apiKey) {
        this.apiKey = valueOrEmpty(apiKey);
    }

    public boolean isConfigured() {
        return !apiKey.isEmpty();
    }

    public JSONArray searchPlayers(String query) throws Exception {
        HttpUrl url = HttpUrl.parse("https://api.balldontlie.io/v1/players")
                .newBuilder()
                .addQueryParameter("search", query)
                .addQueryParameter("per_page", "25")
                .build();
        JSONObject body = getJson(url);
        return body == null ? new JSONArray() : body.optJSONArray("data");
    }

    public JSONObject fetchSeasonAverages(int playerId, int season) throws Exception {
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

    public JSONArray fetchGames(String date, int limit) throws Exception {
        HttpUrl url = HttpUrl.parse("https://api.balldontlie.io/v1/games")
                .newBuilder()
                .addQueryParameter("dates[]", date)
                .addQueryParameter("per_page", String.valueOf(Math.max(1, Math.min(limit, 100))))
                .build();
        JSONObject body = getJson(url);
        return body == null ? new JSONArray() : body.optJSONArray("data");
    }

    public JSONArray fetchTeams() throws Exception {
        HttpUrl url = HttpUrl.parse("https://api.balldontlie.io/v1/teams")
                .newBuilder()
                .addQueryParameter("per_page", "100")
                .build();
        JSONObject body = getJson(url);
        return body == null ? new JSONArray() : body.optJSONArray("data");
    }

    public JSONArray fetchTeamGamesInRange(int teamId, String startDate, String endDate, int limit) throws Exception {
        JSONArray out = new JSONArray();
        String cursor = null;
        int safeLimit = Math.max(1, Math.min(limit, 100));

        while (out.length() < safeLimit) {
            HttpUrl.Builder builder = HttpUrl.parse("https://api.balldontlie.io/v1/games")
                    .newBuilder()
                    .addQueryParameter("team_ids[]", String.valueOf(teamId))
                    .addQueryParameter("start_date", startDate)
                    .addQueryParameter("end_date", endDate)
                    .addQueryParameter("per_page", "100");
            if (cursor != null && !cursor.isEmpty()) {
                builder.addQueryParameter("cursor", cursor);
            }

            JSONObject body = getJson(builder.build());
            if (body == null) {
                break;
            }

            JSONArray data = body.optJSONArray("data");
            if (data == null || data.length() == 0) {
                break;
            }
            for (int i = 0; i < data.length() && out.length() < safeLimit; i++) {
                out.put(data.optJSONObject(i));
            }

            JSONObject meta = body.optJSONObject("meta");
            if (meta == null || !meta.has("next_cursor")) {
                break;
            }
            cursor = String.valueOf(meta.opt("next_cursor"));
            if ("null".equalsIgnoreCase(cursor) || cursor.trim().isEmpty()) {
                break;
            }
        }

        return out;
    }

    public JSONArray fetchStandings(int season) throws Exception {
        HttpUrl url = HttpUrl.parse("https://api.balldontlie.io/v1/standings")
                .newBuilder()
                .addQueryParameter("season", String.valueOf(season))
                .addQueryParameter("per_page", "100")
                .build();
        JSONObject body = getJson(url);
        return body == null ? new JSONArray() : body.optJSONArray("data");
    }

    public JSONArray fetchLeaders(int season, String statType) throws Exception {
        HttpUrl url = HttpUrl.parse("https://api.balldontlie.io/v1/leaders")
                .newBuilder()
                .addQueryParameter("season", String.valueOf(season))
                .addQueryParameter("stat_type", statType)
                .build();
        JSONObject body = getJson(url);
        return body == null ? new JSONArray() : body.optJSONArray("data");
    }

    public static int currentNbaSeason() {
        LocalDate nowUtc = LocalDate.now(ZoneOffset.UTC);
        return nowUtc.getMonthValue() >= 10 ? nowUtc.getYear() : nowUtc.getYear() - 1;
    }

    public static JSONObject pickBestPlayer(JSONArray players, String query) {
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

    public static java.util.List<String> topAlternativeNames(JSONArray players, String query, String selectedName) {
        java.util.List<JSONObject> candidateList = new java.util.ArrayList<>();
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

        java.util.List<String> names = new java.util.ArrayList<>();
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

    private JSONObject getJson(HttpUrl url) throws Exception {
        Request request = new Request.Builder()
                .url(url)
                .header("Authorization", apiKey)
                .build();
        try (Response response = HTTP_CLIENT.newCall(request).execute()) {
            if (!response.isSuccessful() || response.body() == null) {
                return null;
            }
            return new JSONObject(response.body().string());
        }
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

    private static String normalize(String input) {
        return valueOrEmpty(input)
                .toLowerCase(java.util.Locale.ROOT)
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

    public static String valueOrEmpty(String value) {
        return value == null ? "" : value;
    }

    public static String displayOrDash(String value) {
        return value == null || value.trim().isEmpty() ? "-" : value;
    }

    public static String statValue(JSONObject stats, String key) {
        if (stats == null || !stats.has(key)) {
            return "-";
        }
        return String.format(java.util.Locale.US, "%.1f", stats.optDouble(key, 0.0d));
    }

    public static String percentValue(JSONObject stats, String key) {
        if (stats == null || !stats.has(key)) {
            return "-";
        }
        double raw = stats.optDouble(key, 0.0d);
        return String.format(java.util.Locale.US, "%.1f%%", raw * 100.0d);
    }
}
