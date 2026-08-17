package com.bluefoxhost.core.api;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record ToolResult(
        boolean ok,
        Map<String, Object> data,
        List<String> warnings,
        ToolError error
) {
    public ToolResult {
        data = Map.copyOf(data == null ? Map.of() : new LinkedHashMap<>(data));
        warnings = List.copyOf(warnings == null ? List.of() : warnings);
    }

    public static ToolResult success(Map<String, Object> data) {
        return new ToolResult(true, data, List.of(), null);
    }

    public static ToolResult failure(String code, String message) {
        return new ToolResult(false, Map.of(), List.of(), new ToolError(code, message));
    }

    public record ToolError(String code, String message) {
    }
}
