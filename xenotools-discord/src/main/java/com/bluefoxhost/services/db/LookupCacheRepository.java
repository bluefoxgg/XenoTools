package com.bluefoxhost.services.db;

import com.bluefoxhost.models.LookupCacheEntry;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.logging.Level;
import java.util.logging.Logger;

public class LookupCacheRepository {
    private static final Logger LOGGER = Logger.getLogger(LookupCacheRepository.class.getName());

    private static final String CREATE_TABLE_SQL =
            "CREATE TABLE IF NOT EXISTS lookup_cache (" +
                    "cache_type VARCHAR(64) NOT NULL," +
                    "cache_key VARCHAR(512) NOT NULL," +
                    "cache_value MEDIUMTEXT NOT NULL," +
                    "cached_at BIGINT NOT NULL," +
                    "expires_at BIGINT NOT NULL," +
                    "PRIMARY KEY (cache_type, cache_key)," +
                    "INDEX idx_lookup_cache_expires_at (expires_at)" +
                    ")";

    private static final String SELECT_VALID_SQL =
            "SELECT cache_type, cache_key, cache_value, cached_at, expires_at " +
                    "FROM lookup_cache WHERE cache_type = ? AND cache_key = ? AND expires_at > ?";

    private static final String UPSERT_SQL =
            "INSERT INTO lookup_cache (cache_type, cache_key, cache_value, cached_at, expires_at) " +
                    "VALUES (?, ?, ?, ?, ?) " +
                    "ON DUPLICATE KEY UPDATE " +
                    "cache_value = VALUES(cache_value), " +
                    "cached_at = VALUES(cached_at), " +
                    "expires_at = VALUES(expires_at)";

    private static final String DELETE_EXPIRED_SQL =
            "DELETE FROM lookup_cache WHERE expires_at <= ?";

    private final Connection connection;

    public LookupCacheRepository(Connection connection) {
        this.connection = connection;
    }

    public void createTable() {
        try (Statement stmt = connection.createStatement()) {
            stmt.execute(CREATE_TABLE_SQL);
        } catch (SQLException e) {
            LOGGER.log(Level.SEVERE, "Error creating lookup_cache table", e);
        }
    }

    public LookupCacheEntry findValid(String cacheType, String cacheKey, long now) {
        synchronized (connection) {
            try (PreparedStatement stmt = connection.prepareStatement(SELECT_VALID_SQL)) {
                stmt.setString(1, cacheType);
                stmt.setString(2, cacheKey);
                stmt.setLong(3, now);
                try (ResultSet rs = stmt.executeQuery()) {
                    if (rs.next()) {
                        return new LookupCacheEntry(
                                rs.getString("cache_type"),
                                rs.getString("cache_key"),
                                rs.getString("cache_value"),
                                rs.getLong("cached_at"),
                                rs.getLong("expires_at")
                        );
                    }
                }
            } catch (SQLException e) {
                LOGGER.log(Level.SEVERE, "Error reading lookup cache entry: " + cacheType + "/" + cacheKey, e);
            }
        }
        return null;
    }

    public void upsert(String cacheType, String cacheKey, String value, long cachedAt, long expiresAt) {
        synchronized (connection) {
            try (PreparedStatement stmt = connection.prepareStatement(UPSERT_SQL)) {
                stmt.setString(1, cacheType);
                stmt.setString(2, cacheKey);
                stmt.setString(3, value);
                stmt.setLong(4, cachedAt);
                stmt.setLong(5, expiresAt);
                stmt.executeUpdate();
            } catch (SQLException e) {
                LOGGER.log(Level.SEVERE, "Error writing lookup cache entry: " + cacheType + "/" + cacheKey, e);
            }
        }
    }

    public int deleteExpired(long now) {
        synchronized (connection) {
            try (PreparedStatement stmt = connection.prepareStatement(DELETE_EXPIRED_SQL)) {
                stmt.setLong(1, now);
                return stmt.executeUpdate();
            } catch (SQLException e) {
                LOGGER.log(Level.SEVERE, "Error deleting expired lookup cache entries", e);
                return 0;
            }
        }
    }
}
