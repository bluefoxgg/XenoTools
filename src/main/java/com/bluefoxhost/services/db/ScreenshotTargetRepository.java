package com.bluefoxhost.services.db;

import com.bluefoxhost.models.ScreenshotTarget;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

public class ScreenshotTargetRepository {
    private static final Logger LOGGER = Logger.getLogger(ScreenshotTargetRepository.class.getName());

    private static final String CREATE_TABLE_SQL =
            "CREATE TABLE IF NOT EXISTS screenshot_targets (" +
                    "user_id VARCHAR(255) NOT NULL," +
                    "name VARCHAR(64) NOT NULL," +
                    "url TEXT NOT NULL," +
                    "viewport VARCHAR(16) NOT NULL," +
                    "wait_mode VARCHAR(32) NOT NULL," +
                    "delay_seconds INT NOT NULL DEFAULT 0," +
                    "full_page BOOLEAN NOT NULL DEFAULT FALSE," +
                    "created_at BIGINT NOT NULL," +
                    "updated_at BIGINT NOT NULL," +
                    "PRIMARY KEY (user_id, name)" +
                    ")";

    private static final String SELECT_SQL =
            "SELECT user_id, name, url, viewport, wait_mode, delay_seconds, full_page, created_at, updated_at " +
                    "FROM screenshot_targets WHERE user_id = ? AND name = ?";

    private static final String SELECT_BY_USER_SQL =
            "SELECT user_id, name, url, viewport, wait_mode, delay_seconds, full_page, created_at, updated_at " +
                    "FROM screenshot_targets WHERE user_id = ? ORDER BY name ASC";

    private static final String COUNT_BY_USER_SQL =
            "SELECT COUNT(*) AS target_count FROM screenshot_targets WHERE user_id = ?";

    private static final String UPSERT_SQL =
            "INSERT INTO screenshot_targets " +
                    "(user_id, name, url, viewport, wait_mode, delay_seconds, full_page, created_at, updated_at) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?) " +
                    "ON DUPLICATE KEY UPDATE " +
                    "url = VALUES(url), " +
                    "viewport = VALUES(viewport), " +
                    "wait_mode = VALUES(wait_mode), " +
                    "delay_seconds = VALUES(delay_seconds), " +
                    "full_page = VALUES(full_page), " +
                    "updated_at = VALUES(updated_at)";

    private static final String DELETE_SQL =
            "DELETE FROM screenshot_targets WHERE user_id = ? AND name = ?";

    private final Connection connection;

    public ScreenshotTargetRepository(Connection connection) {
        this.connection = connection;
    }

    public void createTable() {
        synchronized (connection) {
            try (Statement stmt = connection.createStatement()) {
                stmt.execute(CREATE_TABLE_SQL);
            } catch (SQLException e) {
                LOGGER.log(Level.SEVERE, "Error creating screenshot target table", e);
            }
        }
    }

    public ScreenshotTarget find(String userId, String name) {
        synchronized (connection) {
            try (PreparedStatement stmt = connection.prepareStatement(SELECT_SQL)) {
                stmt.setString(1, userId);
                stmt.setString(2, name);
                try (ResultSet rs = stmt.executeQuery()) {
                    if (rs.next()) {
                        return map(rs);
                    }
                }
            } catch (SQLException e) {
                LOGGER.log(Level.SEVERE, "Error loading screenshot target: " + userId + "/" + name, e);
            }
        }
        return null;
    }

    public List<ScreenshotTarget> findByUser(String userId) {
        List<ScreenshotTarget> targets = new ArrayList<>();
        synchronized (connection) {
            try (PreparedStatement stmt = connection.prepareStatement(SELECT_BY_USER_SQL)) {
                stmt.setString(1, userId);
                try (ResultSet rs = stmt.executeQuery()) {
                    while (rs.next()) {
                        targets.add(map(rs));
                    }
                }
            } catch (SQLException e) {
                LOGGER.log(Level.SEVERE, "Error loading screenshot targets for user: " + userId, e);
            }
        }
        return targets;
    }

    public int countByUser(String userId) {
        synchronized (connection) {
            try (PreparedStatement stmt = connection.prepareStatement(COUNT_BY_USER_SQL)) {
                stmt.setString(1, userId);
                try (ResultSet rs = stmt.executeQuery()) {
                    if (rs.next()) {
                        return rs.getInt("target_count");
                    }
                }
            } catch (SQLException e) {
                LOGGER.log(Level.SEVERE, "Error counting screenshot targets for user: " + userId, e);
            }
        }
        return 0;
    }

    public void upsert(ScreenshotTarget target) {
        synchronized (connection) {
            try (PreparedStatement stmt = connection.prepareStatement(UPSERT_SQL)) {
                stmt.setString(1, target.getUserId());
                stmt.setString(2, target.getName());
                stmt.setString(3, target.getUrl());
                stmt.setString(4, target.getViewport());
                stmt.setString(5, target.getWaitMode());
                stmt.setInt(6, target.getDelaySeconds());
                stmt.setBoolean(7, target.isFullPage());
                stmt.setLong(8, target.getCreatedAt());
                stmt.setLong(9, target.getUpdatedAt());
                stmt.executeUpdate();
            } catch (SQLException e) {
                LOGGER.log(Level.SEVERE, "Error saving screenshot target: " + target.getUserId() + "/" + target.getName(), e);
            }
        }
    }

    public boolean delete(String userId, String name) {
        synchronized (connection) {
            try (PreparedStatement stmt = connection.prepareStatement(DELETE_SQL)) {
                stmt.setString(1, userId);
                stmt.setString(2, name);
                return stmt.executeUpdate() > 0;
            } catch (SQLException e) {
                LOGGER.log(Level.SEVERE, "Error deleting screenshot target: " + userId + "/" + name, e);
                return false;
            }
        }
    }

    private ScreenshotTarget map(ResultSet rs) throws SQLException {
        return new ScreenshotTarget(
                rs.getString("user_id"),
                rs.getString("name"),
                rs.getString("url"),
                rs.getString("viewport"),
                rs.getString("wait_mode"),
                rs.getInt("delay_seconds"),
                rs.getBoolean("full_page"),
                rs.getLong("created_at"),
                rs.getLong("updated_at")
        );
    }
}
