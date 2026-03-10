package com.bluefoxhost.services;

import io.github.cdimascio.dotenv.Dotenv;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

public class AiService {
    private static final String API_URL = "https://api.anthropic.com/v1/messages";
    private static final MediaType JSON = MediaType.parse("application/json");

    private final OkHttpClient httpClient = new OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build();
    private final String apiKey;
    private final String model;
    private final int maxTokens;
    private final long cooldownMs;
    private final Map<String, Long> userCooldownUntil = new ConcurrentHashMap<>();

    public AiService() {
        Dotenv dotenv = Dotenv.load();
        this.apiKey = dotenv.get("ANTHROPIC_API_KEY", "");
        this.model = dotenv.get("ANTHROPIC_MODEL", "claude-sonnet-4-20250514");
        this.maxTokens = parseInt(dotenv.get("ANTHROPIC_MAX_TOKENS", "512"), 512);
        this.cooldownMs = TimeUnit.SECONDS.toMillis(parseInt(dotenv.get("AI_COOLDOWN_SECONDS", "15"), 15));
    }

    public boolean isConfigured() {
        return apiKey != null && !apiKey.trim().isEmpty();
    }

    public CooldownResult checkCooldown(String userId) {
        if (userId == null || userId.trim().isEmpty()) {
            return new CooldownResult(true, 0);
        }
        long now = System.currentTimeMillis();
        Long until = userCooldownUntil.get(userId);
        if (until != null && until > now) {
            long remaining = Math.max(1L, TimeUnit.MILLISECONDS.toSeconds(until - now));
            return new CooldownResult(false, remaining);
        }
        userCooldownUntil.put(userId, now + cooldownMs);
        if (userCooldownUntil.size() > 50000) {
            pruneCooldowns(now);
        }
        return new CooldownResult(true, 0);
    }

    public AiResponse ask(String prompt) throws IOException {
        return ask(null, prompt);
    }

    public AiResponse ask(String systemPrompt, String prompt) throws IOException {
        if (!isConfigured()) {
            throw new IOException("AI API key is not configured");
        }

        JSONObject payload = new JSONObject()
                .put("model", model)
                .put("max_tokens", maxTokens)
                .put("messages", new JSONArray()
                        .put(new JSONObject()
                                .put("role", "user")
                                .put("content", prompt)));
        if (systemPrompt != null && !systemPrompt.trim().isEmpty()) {
            payload.put("system", systemPrompt);
        }

        Request request = new Request.Builder()
                .url(API_URL)
                .addHeader("x-api-key", apiKey)
                .addHeader("anthropic-version", "2023-06-01")
                .addHeader("content-type", "application/json")
                .post(RequestBody.create(JSON, payload.toString()))
                .build();

        try (Response response = httpClient.newCall(request).execute()) {
            String body = response.body() == null ? "" : response.body().string();
            if (!response.isSuccessful()) {
                throw new IOException("AI request failed: HTTP " + response.code() + " | " + trim(body, 500));
            }

            JSONObject json = new JSONObject(body);
            JSONArray content = json.optJSONArray("content");
            String text = "";
            if (content != null && content.length() > 0) {
                JSONObject first = content.optJSONObject(0);
                if (first != null) {
                    text = first.optString("text", "");
                }
            }

            JSONObject usage = json.optJSONObject("usage");
            int inputTokens = usage == null ? 0 : usage.optInt("input_tokens");
            int outputTokens = usage == null ? 0 : usage.optInt("output_tokens");
            return new AiResponse(text, model, inputTokens, outputTokens);
        }
    }

    private static int parseInt(String value, int defaultValue) {
        try {
            return Integer.parseInt(value);
        } catch (Exception ignored) {
            return defaultValue;
        }
    }

    private static String trim(String value, int maxLength) {
        if (value == null) {
            return "";
        }
        if (value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, Math.max(0, maxLength - 3)) + "...";
    }

    private void pruneCooldowns(long now) {
        for (Map.Entry<String, Long> entry : userCooldownUntil.entrySet()) {
            Long until = entry.getValue();
            if (until == null || until <= now) {
                userCooldownUntil.remove(entry.getKey());
            }
        }
    }

    public static final class AiResponse {
        private final String text;
        private final String model;
        private final int inputTokens;
        private final int outputTokens;

        public AiResponse(String text, String model, int inputTokens, int outputTokens) {
            this.text = text;
            this.model = model;
            this.inputTokens = inputTokens;
            this.outputTokens = outputTokens;
        }

        public String getText() {
            return text;
        }

        public String getModel() {
            return model;
        }

        public int getInputTokens() {
            return inputTokens;
        }

        public int getOutputTokens() {
            return outputTokens;
        }
    }

    public static final class CooldownResult {
        private final boolean allowed;
        private final long secondsRemaining;

        public CooldownResult(boolean allowed, long secondsRemaining) {
            this.allowed = allowed;
            this.secondsRemaining = secondsRemaining;
        }

        public boolean isAllowed() {
            return allowed;
        }

        public long getSecondsRemaining() {
            return secondsRemaining;
        }
    }
}
