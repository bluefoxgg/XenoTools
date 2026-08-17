package com.bluefoxhost.runtime;

import java.nio.file.Path;
import java.util.Map;

public record XenoToolsConfig(
        Path dataDirectory,
        String httpHost,
        int httpPort,
        String apiToken,
        boolean discordEnabled
) {
    public static XenoToolsConfig load() {
        return from(System.getenv());
    }

    static XenoToolsConfig from(Map<String, String> environment) {
        String configuredData = environment.get("XENOTOOLS_DATA_DIR");
        Path dataDirectory = configuredData == null || configuredData.isBlank()
                ? Path.of(System.getProperty("user.home"), ".local", "share", "xenotools")
                : Path.of(configuredData);
        String host = value(environment, "XENOTOOLS_HTTP_HOST", "127.0.0.1");
        int port = integer(environment.get("XENOTOOLS_HTTP_PORT"), 8080);
        String token = value(environment, "XENOTOOLS_API_TOKEN", "");
        boolean discord = Boolean.parseBoolean(value(environment, "XENOTOOLS_DISCORD_ENABLED", "false"));
        return new XenoToolsConfig(dataDirectory.toAbsolutePath().normalize(), host, port, token, discord);
    }

    public Path databasePath() {
        return dataDirectory.resolve("xenotools.db");
    }

    private static String value(Map<String, String> environment, String name, String fallback) {
        String value = environment.get(name);
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private static int integer(String value, int fallback) {
        try {
            int parsed = Integer.parseInt(value);
            return parsed > 0 && parsed <= 65535 ? parsed : fallback;
        } catch (Exception ignored) {
            return fallback;
        }
    }
}
