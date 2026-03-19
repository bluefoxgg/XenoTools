package com.bluefoxhost.commands.sports.nba;

import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

public class NbaApiClient {
    private static final String BASE_URL = "https://api.balldontlie.io/nba/v1";
    private static final long TEAMS_CACHE_TTL_MS = TimeUnit.HOURS.toMillis(6);
    private static final OkHttpClient HTTP_CLIENT = new OkHttpClient.Builder()
            .readTimeout(10, TimeUnit.SECONDS)
            .callTimeout(15, TimeUnit.SECONDS)
            .build();

    private final String apiKey;
    private volatile JSONArray cachedTeams;
    private volatile long cachedTeamsAtMs;

    public NbaApiClient(String apiKey) {
        this.apiKey = valueOrEmpty(apiKey);
    }

    public static class ApiException extends Exception {
        private final int statusCode;

        public ApiException(int statusCode, String message) {
            super(message);
            this.statusCode = statusCode;
        }

        public int getStatusCode() {
            return statusCode;
        }
    }

    public boolean isConfigured() {
        return !apiKey.isEmpty();
    }

    public JSONArray searchPlayers(String query) throws Exception {
        HttpUrl url = HttpUrl.parse(BASE_URL + "/players")
                .newBuilder()
                .addQueryParameter("search", query)
                .addQueryParameter("per_page", "25")
                .build();
        JSONObject body = getJson(url);
        return body == null ? new JSONArray() : body.optJSONArray("data");
    }

    public JSONArray searchPlayersForAutocomplete(String query) throws Exception {
        HttpUrl activeUrl = HttpUrl.parse(BASE_URL + "/players/active")
                .newBuilder()
                .addQueryParameter("search", query)
                .addQueryParameter("per_page", "25")
                .build();
        try {
            JSONObject body = getJson(activeUrl);
            JSONArray data = body == null ? new JSONArray() : body.optJSONArray("data");
            if (data != null && data.length() > 0) {
                return data;
            }
        } catch (ApiException e) {
            // Fallback to /players for older tiers or temporary endpoint restrictions.
            if (e.getStatusCode() != 401 && e.getStatusCode() != 403) {
                throw e;
            }
        }
        return searchPlayers(query);
    }

    public JSONObject fetchSeasonAverages(int playerId, int season) throws Exception {
        HttpUrl primaryUrl = HttpUrl.parse(BASE_URL + "/season_averages/general")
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

        HttpUrl fallbackUrl = HttpUrl.parse(BASE_URL + "/season_averages/general")
                .newBuilder()
                .addQueryParameter("season", String.valueOf(season))
                .addQueryParameter("season_type", "regular")
                .addQueryParameter("type", "base")
                .addQueryParameter("player_ids", String.valueOf(playerId))
                .build();
        body = getJson(fallbackUrl);
        return parseSeasonAverageResponse(body);
    }

    public JSONObject fetchSeasonAverages(int playerId, int season, String seasonType) throws Exception {
        String normalizedSeasonType = valueOrEmpty(seasonType).trim();
        if (normalizedSeasonType.isEmpty()) {
            normalizedSeasonType = "regular";
        }
        HttpUrl primaryUrl = HttpUrl.parse(BASE_URL + "/season_averages/general")
                .newBuilder()
                .addQueryParameter("season", String.valueOf(season))
                .addQueryParameter("season_type", normalizedSeasonType)
                .addQueryParameter("type", "base")
                .addQueryParameter("player_ids[]", String.valueOf(playerId))
                .build();
        JSONObject body = getJson(primaryUrl);
        JSONObject parsed = parseSeasonAverageResponse(body);
        if (parsed != null) {
            return parsed;
        }

        HttpUrl fallbackUrl = HttpUrl.parse(BASE_URL + "/season_averages/general")
                .newBuilder()
                .addQueryParameter("season", String.valueOf(season))
                .addQueryParameter("season_type", normalizedSeasonType)
                .addQueryParameter("type", "base")
                .addQueryParameter("player_ids", String.valueOf(playerId))
                .build();
        body = getJson(fallbackUrl);
        return parseSeasonAverageResponse(body);
    }

    public JSONArray fetchGames(String date, int limit) throws Exception {
        HttpUrl url = HttpUrl.parse(BASE_URL + "/games")
                .newBuilder()
                .addQueryParameter("dates[]", date)
                .addQueryParameter("per_page", String.valueOf(Math.max(1, Math.min(limit, 100))))
                .build();
        JSONObject body = getJson(url);
        return body == null ? new JSONArray() : body.optJSONArray("data");
    }

    public JSONArray fetchTeams() throws Exception {
        HttpUrl url = HttpUrl.parse(BASE_URL + "/teams")
                .newBuilder()
                .addQueryParameter("per_page", "100")
                .build();
        JSONObject body = getJson(url);
        return body == null ? new JSONArray() : body.optJSONArray("data");
    }

    public JSONArray fetchTeamsCached() throws Exception {
        JSONArray localCache = cachedTeams;
        long now = System.currentTimeMillis();
        if (localCache != null && (now - cachedTeamsAtMs) < TEAMS_CACHE_TTL_MS) {
            return localCache;
        }
        synchronized (this) {
            if (cachedTeams != null && (now - cachedTeamsAtMs) < TEAMS_CACHE_TTL_MS) {
                return cachedTeams;
            }
            JSONArray teams = fetchTeams();
            cachedTeams = teams == null ? new JSONArray() : teams;
            cachedTeamsAtMs = now;
            return cachedTeams;
        }
    }

    public JSONArray fetchTeamGamesInRange(int teamId, String startDate, String endDate, int limit) throws Exception {
        JSONArray out = new JSONArray();
        String cursor = null;
        int safeLimit = Math.max(1, Math.min(limit, 100));

        while (out.length() < safeLimit) {
            HttpUrl.Builder builder = HttpUrl.parse(BASE_URL + "/games")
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
        HttpUrl url = HttpUrl.parse(BASE_URL + "/standings")
                .newBuilder()
                .addQueryParameter("season", String.valueOf(season))
                .addQueryParameter("per_page", "100")
                .build();
        JSONObject body = getJson(url);
        return body == null ? new JSONArray() : body.optJSONArray("data");
    }

    public JSONArray fetchLeaders(int season, String statType, String seasonType) throws Exception {
        HttpUrl.Builder builder = HttpUrl.parse(BASE_URL + "/leaders")
                .newBuilder()
                .addQueryParameter("season", String.valueOf(season))
                .addQueryParameter("stat_type", statType);
        String normalizedSeasonType = valueOrEmpty(seasonType).trim();
        if (!normalizedSeasonType.isEmpty()) {
            builder.addQueryParameter("season_type", normalizedSeasonType);
        }
        JSONObject body = getJson(builder.build());
        return body == null ? new JSONArray() : body.optJSONArray("data");
    }

    public JSONArray fetchLiveBoxScores() throws Exception {
        HttpUrl url = HttpUrl.parse(BASE_URL + "/box_scores/live")
                .newBuilder()
                .build();
        JSONObject body = getJson(url);
        return body == null ? new JSONArray() : body.optJSONArray("data");
    }

    public JSONArray fetchPlayerInjuries(Integer teamId, int limit) throws Exception {
        JSONArray out = new JSONArray();
        int safeLimit = Math.max(1, Math.min(limit, 100));
        String cursor = null;

        while (out.length() < safeLimit) {
            HttpUrl.Builder builder = HttpUrl.parse(BASE_URL + "/player_injuries")
                    .newBuilder()
                    .addQueryParameter("per_page", "100");
            if (teamId != null && teamId > 0) {
                builder.addQueryParameter("team_ids[]", String.valueOf(teamId));
            }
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

    public JSONArray fetchPlayerStatsForSeason(int playerId, int season, int limit) throws Exception {
        JSONArray out = new JSONArray();
        int safeLimit = Math.max(1, Math.min(limit, 50));
        String cursor = null;

        while (out.length() < safeLimit) {
            HttpUrl.Builder builder = HttpUrl.parse(BASE_URL + "/stats")
                    .newBuilder()
                    .addQueryParameter("player_ids[]", String.valueOf(playerId))
                    .addQueryParameter("seasons[]", String.valueOf(season))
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

    public static JSONObject resolveTeam(JSONArray teams, String queryRaw) {
        String queryLower = normalize(queryRaw);
        if (queryLower.isEmpty()) {
            return null;
        }
        JSONObject containsCandidate = null;
        for (int i = 0; i < teams.length(); i++) {
            JSONObject team = teams.optJSONObject(i);
            if (team == null) {
                continue;
            }
            String abbr = normalize(team.optString("abbreviation", ""));
            String name = normalize(team.optString("name", ""));
            String city = normalize(team.optString("city", ""));
            String fullName = normalize(team.optString("full_name", ""));
            if (queryLower.equals(abbr) || queryLower.equals(name) || queryLower.equals(fullName)) {
                return team;
            }
            if (containsCandidate == null && (abbr.contains(queryLower) || name.contains(queryLower) || city.contains(queryLower) || fullName.contains(queryLower))) {
                containsCandidate = team;
            }
        }
        return containsCandidate;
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
            String responseBody = response.body() == null ? "" : response.body().string();
            if (!response.isSuccessful()) {
                String message = parseApiErrorMessage(responseBody);
                throw new ApiException(response.code(), message);
            }
            if (responseBody.isEmpty()) {
                return null;
            }
            return new JSONObject(responseBody);
        }
    }

    private static String parseApiErrorMessage(String responseBody) {
        if (responseBody == null || responseBody.trim().isEmpty()) {
            return "Request failed with empty response body.";
        }
        try {
            JSONObject body = new JSONObject(responseBody);
            String err = body.optString("error", "");
            if (!err.trim().isEmpty()) {
                return err;
            }
            String message = body.optString("message", "");
            if (!message.trim().isEmpty()) {
                return message;
            }
            return body.toString();
        } catch (Exception ignored) {
            return responseBody;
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

    public static int readInt(JSONObject obj, String... keys) {
        if (obj == null) {
            return 0;
        }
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

    public static double readDouble(JSONObject obj, String... keys) {
        if (obj == null) {
            return 0.0d;
        }
        for (String key : keys) {
            if (obj.has(key)) {
                try {
                    return obj.getDouble(key);
                } catch (Exception ignored) {
                }
            }
        }
        return 0.0d;
    }

    public static String statValueFlexible(JSONObject stats, String... keys) {
        double value = readDouble(stats, keys);
        if (value == 0.0d) {
            boolean foundKey = false;
            for (String key : keys) {
                if (stats != null && stats.has(key)) {
                    foundKey = true;
                    break;
                }
            }
            if (!foundKey) {
                return "-";
            }
        }
        return String.format(Locale.US, "%.1f", value);
    }

    public static String apiErrorForUser(Exception e) {
        if (e instanceof ApiException) {
            ApiException apiException = (ApiException) e;
            int code = apiException.getStatusCode();
            if (code == 401) {
                return "API key is invalid or missing permissions for this endpoint.";
            }
            if (code == 403) {
                return "Your API tier does not include this endpoint.";
            }
            if (code == 429) {
                return "Rate limit hit. Please try again in a few seconds.";
            }
            if (code >= 500) {
                return "Sports API is temporarily unavailable. Try again shortly.";
            }
            return "Sports API request failed (" + code + ").";
        }
        if (e instanceof IOException) {
            return "Network error while contacting sports API.";
        }
        return "Unexpected error while contacting sports API.";
    }
}
