package com.bluefoxhost.runtime;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SqliteStoreTest {
    @TempDir
    Path temporaryDirectory;

    @Test
    void initializesVersionedCounterSchemaIdempotently() throws Exception {
        Path database = temporaryDirectory.resolve("xenotools.db");
        try (SqliteStore ignored = new SqliteStore(database)) {
        }
        try (SqliteStore store = new SqliteStore(database);
             Statement statement = store.connection().createStatement();
             ResultSet rows = statement.executeQuery(
                     "SELECT COUNT(*) FROM sqlite_master WHERE type = 'table' AND name IN ('counters','counter_goals','counter_update_jobs')")) {
            assertEquals(3, rows.getInt(1));
        }
    }

    @Test
    void createsEveryRuntimeTableIndexAndSchemaVersion() throws Exception {
        try (SqliteStore store = new SqliteStore(temporaryDirectory.resolve("nested/runtime.db"));
             Statement statement = store.connection().createStatement()) {
            Set<String> expectedTables = Set.of(
                    "schema_version", "screenshot_targets", "watches", "lookup_cache",
                    "counters", "counter_goals", "counter_update_jobs");
            try (ResultSet rows = statement.executeQuery(
                    "SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%'")) {
                java.util.HashSet<String> actual = new java.util.HashSet<>();
                while (rows.next()) actual.add(rows.getString(1));
                assertEquals(expectedTables, actual);
            }
            try (ResultSet rows = statement.executeQuery("SELECT version FROM schema_version")) {
                assertTrue(rows.next());
                assertEquals(1, rows.getInt(1));
                assertFalse(rows.next());
            }
            try (ResultSet rows = statement.executeQuery(
                    "SELECT COUNT(*) FROM sqlite_master WHERE type = 'index' AND name = 'idx_watches_due'")) {
                assertEquals(1, rows.getInt(1));
            }
        }
    }

    @Test
    void enablesDurabilityAndIntegrityPragmas() throws Exception {
        try (SqliteStore store = new SqliteStore(temporaryDirectory.resolve("pragmas.db"));
             Statement statement = store.connection().createStatement()) {
            try (ResultSet rows = statement.executeQuery("PRAGMA foreign_keys")) {
                assertEquals(1, rows.getInt(1));
            }
            try (ResultSet rows = statement.executeQuery("PRAGMA journal_mode")) {
                assertEquals("wal", rows.getString(1).toLowerCase());
            }
            try (ResultSet rows = statement.executeQuery("PRAGMA busy_timeout")) {
                assertEquals(5000, rows.getInt(1));
            }
        }
    }

    @Test
    void closeClosesTheUnderlyingConnection() throws Exception {
        SqliteStore store = new SqliteStore(temporaryDirectory.resolve("closed.db"));
        store.close();
        assertTrue(store.connection().isClosed());
    }
}
