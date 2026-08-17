package com.bluefoxhost.core;

import com.bluefoxhost.core.api.InvocationContext;
import com.bluefoxhost.core.api.ToolHandler;
import com.bluefoxhost.core.api.ToolRequest;
import com.bluefoxhost.core.api.ToolResult;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

final class PasswordTool implements ToolHandler {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String UPPER = "ABCDEFGHJKLMNPQRSTUVWXYZ";
    private static final String LOWER = "abcdefghijkmnopqrstuvwxyz";
    private static final String NUMBERS = "23456789";
    private static final String SYMBOLS = "!@#$%^&*()-_=+[]{};:,.?";

    @Override
    public String name() {
        return "password";
    }

    @Override
    public ToolResult execute(ToolRequest request, InvocationContext context) {
        int length = request.integer("length", 20);
        int count = request.integer("count", 1);
        if (length < 8 || length > 128) {
            throw new IllegalArgumentException("length must be between 8 and 128");
        }
        if (count < 1 || count > 10) {
            throw new IllegalArgumentException("count must be between 1 and 10");
        }

        List<String> groups = new ArrayList<>();
        if (request.bool("uppercase", true)) groups.add(UPPER);
        if (request.bool("lowercase", true)) groups.add(LOWER);
        if (request.bool("numbers", true)) groups.add(NUMBERS);
        if (request.bool("symbols", true)) groups.add(SYMBOLS);
        if (groups.isEmpty() || groups.size() > length) {
            throw new IllegalArgumentException("at least one character group must be enabled");
        }

        List<String> passwords = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            passwords.add(generate(length, groups));
        }
        return ToolResult.success(Map.of("passwords", passwords));
    }

    private static String generate(int length, List<String> groups) {
        String alphabet = String.join("", groups);
        List<Character> characters = new ArrayList<>();
        for (String group : groups) {
            characters.add(group.charAt(RANDOM.nextInt(group.length())));
        }
        while (characters.size() < length) {
            characters.add(alphabet.charAt(RANDOM.nextInt(alphabet.length())));
        }
        Collections.shuffle(characters, RANDOM);
        StringBuilder value = new StringBuilder(length);
        characters.forEach(value::append);
        return value.toString();
    }
}
