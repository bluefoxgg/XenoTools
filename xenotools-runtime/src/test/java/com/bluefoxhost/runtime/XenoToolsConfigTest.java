package com.bluefoxhost.runtime;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class XenoToolsConfigTest {
    @Test
    void usesDocumentedDefaults() {
        XenoToolsConfig config = XenoToolsConfig.from(Map.of());

        assertEquals("127.0.0.1", config.httpHost());
        assertEquals(8080, config.httpPort());
        assertEquals("", config.apiToken());
        assertFalse(config.discordEnabled());
        assertTrue(config.dataDirectory().isAbsolute());
        assertEquals(config.dataDirectory().resolve("xenotools.db"), config.databasePath());
    }

    @Test
    void trimsAndNormalizesConfiguredValues() {
        XenoToolsConfig config = XenoToolsConfig.from(Map.of(
                "XENOTOOLS_DATA_DIR", "./build/../data",
                "XENOTOOLS_HTTP_HOST", " 0.0.0.0 ",
                "XENOTOOLS_HTTP_PORT", "9090",
                "XENOTOOLS_API_TOKEN", " secret ",
                "XENOTOOLS_DISCORD_ENABLED", "true"
        ));

        assertEquals(Path.of("./data").toAbsolutePath().normalize(), config.dataDirectory());
        assertEquals("0.0.0.0", config.httpHost());
        assertEquals(9090, config.httpPort());
        assertEquals("secret", config.apiToken());
        assertTrue(config.discordEnabled());
    }

    @Test
    void rejectsInvalidPortsByFallingBackSafely() {
        for (String port : new String[]{"0", "-1", "65536", "text", "", "  "}) {
            Map<String, String> environment = new HashMap<>();
            environment.put("XENOTOOLS_HTTP_PORT", port);
            assertEquals(8080, XenoToolsConfig.from(environment).httpPort(), port);
        }
        assertEquals(65535, XenoToolsConfig.from(Map.of("XENOTOOLS_HTTP_PORT", "65535")).httpPort());
    }

    @Test
    void blankValuesUseDefaults() {
        XenoToolsConfig config = XenoToolsConfig.from(Map.of(
                "XENOTOOLS_DATA_DIR", " ",
                "XENOTOOLS_HTTP_HOST", " ",
                "XENOTOOLS_API_TOKEN", " ",
                "XENOTOOLS_DISCORD_ENABLED", " "
        ));

        assertEquals("127.0.0.1", config.httpHost());
        assertEquals("", config.apiToken());
        assertFalse(config.discordEnabled());
    }
}
