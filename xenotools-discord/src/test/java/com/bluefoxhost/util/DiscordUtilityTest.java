package com.bluefoxhost.util;

import com.bluefoxhost.models.Counter;
import com.bluefoxhost.models.CounterUpdateJob;
import org.junit.jupiter.api.Test;

import java.util.logging.Level;
import java.util.logging.LogRecord;

import static org.junit.jupiter.api.Assertions.*;

class DiscordUtilityTest {
    @Test
    void counterModelDefaultsKindAndSupportsLegacyMutators() {
        Counter counter = new Counter("members", "channel", "guild", " ");
        assertEquals("voice", counter.getChannelKind());
        counter.setType("roles");
        counter.setChannelId("new-channel");
        counter.setGuildId("new-guild");
        counter.setChannelKind("text");
        assertEquals("roles", counter.getType());
        assertEquals("new-channel", counter.getChannelId());
        assertEquals("new-guild", counter.getGuildId());
        assertEquals("text", counter.getChannelKind());
        assertEquals("voice", new Counter("members", "c", "g").getChannelKind());
    }

    @Test
    void updateJobExposesPersistedFields() {
        CounterUpdateJob job = new CounterUpdateJob(1, "c", "g", "Members: 10", 5, 2, 123);
        assertEquals(1, job.getId());
        assertEquals("c", job.getChannelId());
        assertEquals("g", job.getGuildId());
        assertEquals("Members: 10", job.getDesiredName());
        assertEquals(5, job.getPriority());
        assertEquals(2, job.getAttempts());
        assertEquals(123, job.getNextAttemptAt());
    }

    @Test
    void discordTimestampsConvertMillisecondsAndClampNegativeValues() {
        assertEquals("<t:123:R>", DiscordTimestamps.relative(123_999));
        assertEquals("<t:123:f>", DiscordTimestamps.shortDateTime(123_999));
        assertEquals("<t:123:f> (<t:123:R>)", DiscordTimestamps.localAndRelative(123_999));
        assertEquals("<t:0:R>", DiscordTimestamps.relative(-1_000));
    }

    @Test
    void secretBoxRoundTripsAndFailsClosedForTampering() {
        String encrypted = SecretBox.encrypt("https://example.test/secret");
        assertTrue(encrypted.startsWith("enc:"));
        assertNotEquals("https://example.test/secret", encrypted);
        assertEquals("https://example.test/secret", SecretBox.decrypt(encrypted));
        assertEquals("", SecretBox.decrypt(encrypted.substring(0, encrypted.length() - 2) + "AA"));
        assertEquals("plain", SecretBox.decrypt("plain"));
        assertNull(SecretBox.encrypt(null));
        assertEquals(" ", SecretBox.encrypt(" "));
    }

    @Test
    void plainFormatterIncludesMessageSourceAndCompactException() {
        LogRecord record = new LogRecord(Level.WARNING, "Something {0}");
        record.setParameters(new Object[]{"happened"});
        record.setLoggerName("com.bluefoxhost.services.CounterService");
        record.setMillis(0);
        record.setThrown(new IllegalStateException("boom"));

        String formatted = new PlainLogFormatter(false).format(record);
        assertTrue(formatted.contains("WARN"));
        assertTrue(formatted.contains("CounterService"));
        assertTrue(formatted.contains("Something happened"));
        assertTrue(formatted.contains("IllegalStateException: boom"));
        assertFalse(formatted.contains("\u001B["));
    }
}
