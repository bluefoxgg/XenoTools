package com.bluefoxhost.runtime;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

public final class SqliteStore implements AutoCloseable {
    private final Connection connection;

    public SqliteStore(Path databasePath) throws SQLException, IOException {
        Path normalized = databasePath.toAbsolutePath().normalize();
        if (normalized.getParent() != null) {
            Files.createDirectories(normalized.getParent());
        }
        connection = DriverManager.getConnection("jdbc:sqlite:" + normalized);
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA foreign_keys = ON");
            statement.execute("PRAGMA journal_mode = WAL");
            statement.execute("PRAGMA busy_timeout = 5000");
        }
        migrate();
    }

    public Connection connection() {
        return connection;
    }

    private void migrate() throws SQLException {
        synchronized (connection) {
            boolean autoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            try (Statement statement = connection.createStatement()) {
                statement.execute("""
                        CREATE TABLE IF NOT EXISTS schema_version (
                            version INTEGER PRIMARY KEY,
                            applied_at INTEGER NOT NULL
                        )
                        """);
                statement.execute("""
                        CREATE TABLE IF NOT EXISTS screenshot_targets (
                            principal TEXT NOT NULL,
                            name TEXT NOT NULL,
                            url TEXT NOT NULL,
                            viewport TEXT NOT NULL,
                            wait_mode TEXT NOT NULL,
                            delay_seconds INTEGER NOT NULL DEFAULT 0,
                            full_page INTEGER NOT NULL DEFAULT 0,
                            created_at INTEGER NOT NULL,
                            updated_at INTEGER NOT NULL,
                            PRIMARY KEY (principal, name)
                        )
                        """);
                statement.execute("""
                        CREATE TABLE IF NOT EXISTS watches (
                            id INTEGER PRIMARY KEY AUTOINCREMENT,
                            principal TEXT NOT NULL,
                            guild_id TEXT,
                            type TEXT NOT NULL,
                            target_config TEXT NOT NULL,
                            notification_type TEXT NOT NULL,
                            notification_config TEXT,
                            interval_millis INTEGER NOT NULL,
                            next_run_at INTEGER NOT NULL,
                            last_status TEXT,
                            last_summary TEXT,
                            enabled INTEGER NOT NULL DEFAULT 1,
                            created_at INTEGER NOT NULL,
                            updated_at INTEGER NOT NULL
                        )
                        """);
                statement.execute("CREATE INDEX IF NOT EXISTS idx_watches_due ON watches(enabled, next_run_at)");
                statement.execute("""
                        CREATE TABLE IF NOT EXISTS lookup_cache (
                            cache_type TEXT NOT NULL,
                            cache_key TEXT NOT NULL,
                            value TEXT NOT NULL,
                            cached_at INTEGER NOT NULL,
                            expires_at INTEGER NOT NULL,
                            PRIMARY KEY (cache_type, cache_key)
                        )
                        """);
                statement.execute("""
                        CREATE TABLE IF NOT EXISTS counters (
                            id INTEGER PRIMARY KEY AUTOINCREMENT,
                            guild_id TEXT NOT NULL,
                            channel_id TEXT NOT NULL,
                            type TEXT NOT NULL,
                            channel_kind TEXT NOT NULL DEFAULT 'voice',
                            created_at INTEGER NOT NULL,
                            UNIQUE (guild_id, channel_id)
                        )
                        """);
                statement.execute("""
                        CREATE TABLE IF NOT EXISTS counter_goals (
                            guild_id TEXT NOT NULL,
                            type TEXT NOT NULL,
                            target INTEGER NOT NULL,
                            PRIMARY KEY (guild_id, type)
                        )
                        """);
                statement.execute("""
                        CREATE TABLE IF NOT EXISTS counter_update_jobs (
                            id INTEGER PRIMARY KEY AUTOINCREMENT,
                            channel_id TEXT NOT NULL UNIQUE,
                            guild_id TEXT NOT NULL,
                            desired_name TEXT NOT NULL,
                            priority INTEGER NOT NULL DEFAULT 1,
                            attempts INTEGER NOT NULL DEFAULT 0,
                            next_attempt_at INTEGER NOT NULL,
                            status TEXT NOT NULL DEFAULT 'pending',
                            last_error TEXT,
                            locked_by TEXT,
                            lock_until INTEGER,
                            updated_at INTEGER NOT NULL
                        )
                        """);
                statement.execute("""
                        INSERT OR IGNORE INTO schema_version(version, applied_at)
                        VALUES (1, unixepoch('now') * 1000)
                        """);
                connection.commit();
            } catch (SQLException exception) {
                connection.rollback();
                throw exception;
            } finally {
                connection.setAutoCommit(autoCommit);
            }
        }
    }

    @Override
    public void close() throws SQLException {
        connection.close();
    }
}
