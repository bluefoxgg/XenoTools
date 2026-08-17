package com.bluefoxhost.core.api;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

public record ToolRequest(String tool, String operation, Map<String, Object> arguments) {
    public ToolRequest {
        tool = normalize(tool, "tool");
        operation = operation == null ? "" : operation.trim().toLowerCase();
        arguments = Map.copyOf(arguments == null ? Map.of() : new LinkedHashMap<>(arguments));
    }

    public String string(String name) {
        Object value = arguments.get(name);
        return value == null ? null : String.valueOf(value);
    }

    public int integer(String name, int fallback) {
        Object value = arguments.get(name);
        if (value instanceof Number number) {
            return number.intValue();
        }
        try {
            return value == null ? fallback : Integer.parseInt(String.valueOf(value));
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    public boolean bool(String name, boolean fallback) {
        Object value = arguments.get(name);
        return value == null ? fallback : Boolean.parseBoolean(String.valueOf(value));
    }

    private static String normalize(String value, String label) {
        Objects.requireNonNull(value, label);
        String normalized = value.trim().toLowerCase();
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException(label + " must not be blank");
        }
        return normalized;
    }
}
