package com.bluefoxhost.core;

import com.bluefoxhost.core.api.InvocationContext;
import com.bluefoxhost.core.api.ToolHandler;
import com.bluefoxhost.core.api.ToolRequest;
import com.bluefoxhost.core.api.ToolResult;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;

final class Base64Tool implements ToolHandler {
    @Override
    public String name() {
        return "base64";
    }

    @Override
    public ToolResult execute(ToolRequest request, InvocationContext context) {
        String text = required(request.string("text"), "text");
        String output = switch (request.operation()) {
            case "encode" -> Base64.getEncoder().encodeToString(text.getBytes(StandardCharsets.UTF_8));
            case "decode" -> decode(text);
            default -> throw new IllegalArgumentException("operation must be encode or decode");
        };
        return ToolResult.success(Map.of("operation", request.operation(), "output", output));
    }

    private static String decode(String text) {
        try {
            return new String(Base64.getDecoder().decode(text), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("text is not valid Base64");
        }
    }

    private static String required(String value, String label) {
        if (value == null || value.isEmpty()) {
            throw new IllegalArgumentException(label + " must not be empty");
        }
        return value;
    }
}
