package com.bluefoxhost.core;

import com.bluefoxhost.core.api.InvocationContext;
import com.bluefoxhost.core.api.ToolHandler;
import com.bluefoxhost.core.api.ToolRequest;
import com.bluefoxhost.core.api.ToolResult;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;

final class HashTool implements ToolHandler {
    @Override
    public String name() {
        return "hash";
    }

    @Override
    public ToolResult execute(ToolRequest request, InvocationContext context) {
        String text = request.string("text");
        if (text == null) {
            throw new IllegalArgumentException("text is required");
        }
        String algorithm = normalize(request.string("algorithm"));
        try {
            byte[] digest = MessageDigest.getInstance(algorithm)
                    .digest(text.getBytes(StandardCharsets.UTF_8));
            return ToolResult.success(Map.of(
                    "algorithm", algorithm,
                    "output", HexFormat.of().formatHex(digest)
            ));
        } catch (Exception exception) {
            throw new IllegalArgumentException("unsupported hash algorithm");
        }
    }

    private static String normalize(String value) {
        if (value == null || value.isBlank() || "sha256".equalsIgnoreCase(value)) {
            return "SHA-256";
        }
        return switch (value.toLowerCase()) {
            case "sha512", "sha-512" -> "SHA-512";
            case "sha1", "sha-1" -> "SHA-1";
            case "md5" -> "MD5";
            default -> value;
        };
    }
}
