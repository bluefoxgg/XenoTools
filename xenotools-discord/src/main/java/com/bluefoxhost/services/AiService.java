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
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

public class AiService {
    private static final MediaType JSON = MediaType.parse("application/json");

    private final OkHttpClient httpClient = new OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build();
    private final String apiKey;
    private final String apiUrl;
    private final String model;
    private final int maxTokens;
    private final String systemPromptMode;
    private final String systemPromptField;
    private final Map<String, String> extraHeaders;
    private final long cooldownMs;
    private final Map<String, Long> userCooldownUntil = new ConcurrentHashMap<>();

    public AiService() {
        Dotenv dotenv = Dotenv.configure().ignoreIfMissing().load();
        this.apiKey = dotenv.get("AI_API_KEY", "");
        this.apiUrl = dotenv.get("AI_API_URL", "");
        this.model = dotenv.get("AI_MODEL", "");
        this.maxTokens = parseInt(dotenv.get("AI_MAX_TOKENS", "512"), 512);
        this.systemPromptMode = normalizeMode(dotenv.get("AI_SYSTEM_PROMPT_MODE", "message"));
        this.systemPromptField = normalizeField(dotenv.get("AI_SYSTEM_PROMPT_FIELD", "system"));
        this.extraHeaders = parseExtraHeaders(dotenv.get("AI_EXTRA_HEADERS", ""));
        this.cooldownMs = TimeUnit.SECONDS.toMillis(parseInt(dotenv.get("AI_COOLDOWN_SECONDS", "15"), 15));
    }

    public boolean isConfigured() {
        return apiKey != null
                && !apiKey.trim().isEmpty()
                && apiUrl != null
                && !apiUrl.trim().isEmpty();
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
            throw new IOException("AI is not configured (missing AI_API_KEY and/or AI_API_URL)");
        }

        JSONArray messages = new JSONArray();
        boolean hasSystemPrompt = systemPrompt != null && !systemPrompt.trim().isEmpty();
        if (hasSystemPrompt && "message".equals(systemPromptMode)) {
            messages.put(new JSONObject()
                    .put("role", "system")
                    .put("content", systemPrompt));
        }
        messages.put(new JSONObject()
                .put("role", "user")
                .put("content", prompt));

        JSONObject payload = new JSONObject()
                .put("messages", messages);
        if (model != null && !model.trim().isEmpty()) {
            payload.put("model", model);
        }
        if (hasSystemPrompt && "field".equals(systemPromptMode)) {
            payload.put(systemPromptField, systemPrompt);
        }
        if (maxTokens > 0) {
            payload.put("max_tokens", maxTokens);
        }

        Request.Builder requestBuilder = new Request.Builder()
                .url(apiUrl)
                .addHeader("Authorization", "Bearer " + apiKey)
                .addHeader("x-api-key", apiKey)
                .addHeader("content-type", "application/json")
                .post(RequestBody.create(JSON, payload.toString()));
        for (Map.Entry<String, String> header : extraHeaders.entrySet()) {
            requestBuilder.addHeader(header.getKey(), header.getValue());
        }
        Request request = requestBuilder.build();

        try (Response response = httpClient.newCall(request).execute()) {
            String body = response.body() == null ? "" : response.body().string();
            if (!response.isSuccessful()) {
                throw new IOException("AI request failed: HTTP " + response.code() + " | " + trim(body, 500));
            }

            JSONObject json = new JSONObject(body);
            String text = extractResponseText(json);

            JSONObject usage = json.optJSONObject("usage");
            int inputTokens = usage == null
                    ? 0
                    : Math.max(usage.optInt("prompt_tokens"), usage.optInt("input_tokens"));
            int outputTokens = usage == null
                    ? 0
                    : Math.max(usage.optInt("completion_tokens"), usage.optInt("output_tokens"));

            return new AiResponse(text, json.optString("model", model), inputTokens, outputTokens);
        }
    }

    private static String extractResponseText(JSONObject json) {
        JSONArray choices = json.optJSONArray("choices");
        if (choices != null && choices.length() > 0) {
            JSONObject first = choices.optJSONObject(0);
            if (first != null) {
                JSONObject message = first.optJSONObject("message");
                if (message != null) {
                    String content = extractContent(message.opt("content"));
                    if (!content.trim().isEmpty()) {
                        return content;
                    }
                }
                String text = first.optString("text", "");
                if (!text.trim().isEmpty()) {
                    return text;
                }
            }
        }

        JSONArray content = json.optJSONArray("content");
        if (content != null && content.length() > 0) {
            JSONObject first = content.optJSONObject(0);
            if (first != null) {
                String text = first.optString("text", "");
                if (!text.trim().isEmpty()) {
                    return text;
                }
            }
        }

        String outputText = json.optString("output_text", "");
        if (!outputText.trim().isEmpty()) {
            return outputText;
        }

        return json.optString("text", "");
    }

    private static String extractContent(Object content) {
        if (content == null) {
            return "";
        }
        if (content instanceof String) {
            return (String) content;
        }
        if (content instanceof JSONArray) {
            JSONArray array = (JSONArray) content;
            StringBuilder builder = new StringBuilder();
            for (int i = 0; i < array.length(); i++) {
                JSONObject part = array.optJSONObject(i);
                if (part == null) {
                    continue;
                }
                String text = part.optString("text", "");
                if (!text.isEmpty()) {
                    if (builder.length() > 0) {
                        builder.append("\n");
                    }
                    builder.append(text);
                }
            }
            return builder.toString();
        }
        return String.valueOf(content);
    }

    private static int parseInt(String value, int defaultValue) {
        try {
            return Integer.parseInt(value);
        } catch (Exception ignored) {
            return defaultValue;
        }
    }

    private static String normalizeMode(String value) {
        if (value == null) {
            return "message";
        }
        String normalized = value.trim().toLowerCase();
        if ("field".equals(normalized)) {
            return "field";
        }
        return "message";
    }

    private static String normalizeField(String value) {
        if (value == null || value.trim().isEmpty()) {
            return "system";
        }
        return value.trim();
    }

    private static Map<String, String> parseExtraHeaders(String rawHeaders) {
        Map<String, String> headers = new LinkedHashMap<>();
        if (rawHeaders == null || rawHeaders.trim().isEmpty()) {
            return headers;
        }
        String[] pairs = rawHeaders.split(";");
        for (String pair : pairs) {
            if (pair == null) {
                continue;
            }
            String trimmed = pair.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            int separatorIndex = trimmed.indexOf(':');
            if (separatorIndex <= 0 || separatorIndex >= trimmed.length() - 1) {
                continue;
            }
            String key = trimmed.substring(0, separatorIndex).trim();
            String value = trimmed.substring(separatorIndex + 1).trim();
            if (!key.isEmpty() && !value.isEmpty()) {
                headers.put(key, value);
            }
        }
        return headers;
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
