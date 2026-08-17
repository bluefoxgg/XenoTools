package com.bluefoxhost.services.db;

import com.bluefoxhost.models.Watch;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

public class WatchRepository {
    private static final Logger LOGGER = Logger.getLogger(WatchRepository.class.getName());
    private static final String CREATE_TABLE_SQL =
            "CREATE TABLE IF NOT EXISTS watches (" +
                    "id BIGINT AUTO_INCREMENT PRIMARY KEY," +
                    "guild_id VARCHAR(255) NOT NULL," +
                    "creator_user_id VARCHAR(255) NOT NULL," +
                    "type VARCHAR(16) NOT NULL," +
                    "target_config TEXT NOT NULL," +
                    "notify_method VARCHAR(16) NOT NULL," +
                    "webhook_url TEXT DEFAULT NULL," +
                    "interval_millis BIGINT NOT NULL," +
                    "next_run_at BIGINT NOT NULL," +
                    "last_status VARCHAR(16) DEFAULT NULL," +
                    "last_summary TEXT DEFAULT NULL," +
                    "enabled BOOLEAN NOT NULL DEFAULT TRUE," +
                    "created_at BIGINT NOT NULL," +
                    "updated_at BIGINT NOT NULL," +
                    "INDEX idx_watches_guild_id (guild_id)," +
                    "INDEX idx_watches_due (enabled, next_run_at)" +
                    ")";
    private static final String INSERT_SQL =
            "INSERT INTO watches (guild_id, creator_user_id, type, target_config, notify_method, webhook_url, interval_millis, next_run_at, last_status, last_summary, enabled, created_at, updated_at) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
    private static final String SELECT_GUILD_SQL =
            "SELECT * FROM watches WHERE guild_id = ? ORDER BY id DESC";
    private static final String SELECT_ID_SQL =
            "SELECT * FROM watches WHERE id = ?";
    private static final String SELECT_DUE_SQL =
            "SELECT * FROM watches WHERE enabled = TRUE AND next_run_at <= ? ORDER BY next_run_at ASC LIMIT ?";
    private static final String UPDATE_RESULT_SQL =
            "UPDATE watches SET last_status = ?, last_summary = ?, next_run_at = ?, updated_at = ? WHERE id = ?";
    private static final String SET_ENABLED_SQL =
            "UPDATE watches SET enabled = ?, updated_at = ? WHERE id = ?";
    private static final String DELETE_SQL =
            "DELETE FROM watches WHERE id = ?";

    private final Connection connection;

    public WatchRepository(Connection connection) {
        this.connection = connection;
    }

    public void createTable() {
        synchronized (connection) {
            try (Statement stmt = connection.createStatement()) {
                stmt.execute(CREATE_TABLE_SQL);
            } catch (SQLException e) {
                LOGGER.log(Level.SEVERE, "Error creating watches table", e);
            }
        }
    }

    public long insert(Watch watch) {
        synchronized (connection) {
            try (PreparedStatement stmt = connection.prepareStatement(INSERT_SQL, Statement.RETURN_GENERATED_KEYS)) {
                fillInsert(stmt, watch);
                stmt.executeUpdate();
                try (ResultSet keys = stmt.getGeneratedKeys()) {
                    return keys.next() ? keys.getLong(1) : 0L;
                }
            } catch (SQLException e) {
                LOGGER.log(Level.SEVERE, "Error creating watch", e);
                return 0L;
            }
        }
    }

    public List<Watch> findByGuild(String guildId) {
        return queryList(SELECT_GUILD_SQL, guildId);
    }

    public Watch findById(long id) {
        synchronized (connection) {
            try (PreparedStatement stmt = connection.prepareStatement(SELECT_ID_SQL)) {
                stmt.setLong(1, id);
                try (ResultSet rs = stmt.executeQuery()) {
                    return rs.next() ? map(rs) : null;
                }
            } catch (SQLException e) {
                LOGGER.log(Level.SEVERE, "Error reading watch " + id, e);
                return null;
            }
        }
    }

    public List<Watch> findDue(long now, int limit) {
        synchronized (connection) {
            List<Watch> watches = new ArrayList<>();
            try (PreparedStatement stmt = connection.prepareStatement(SELECT_DUE_SQL)) {
                stmt.setLong(1, now);
                stmt.setInt(2, limit);
                try (ResultSet rs = stmt.executeQuery()) {
                    while (rs.next()) watches.add(map(rs));
                }
            } catch (SQLException e) {
                LOGGER.log(Level.SEVERE, "Error reading due watches", e);
            }
            return watches;
        }
    }

    public void updateResult(long id, String status, String summary, long nextRunAt, long updatedAt) {
        synchronized (connection) {
            try (PreparedStatement stmt = connection.prepareStatement(UPDATE_RESULT_SQL)) {
                stmt.setString(1, status);
                stmt.setString(2, summary);
                stmt.setLong(3, nextRunAt);
                stmt.setLong(4, updatedAt);
                stmt.setLong(5, id);
                stmt.executeUpdate();
            } catch (SQLException e) {
                LOGGER.log(Level.SEVERE, "Error updating watch result " + id, e);
            }
        }
    }

    public boolean setEnabled(long id, boolean enabled, long updatedAt) {
        synchronized (connection) {
            try (PreparedStatement stmt = connection.prepareStatement(SET_ENABLED_SQL)) {
                stmt.setBoolean(1, enabled);
                stmt.setLong(2, updatedAt);
                stmt.setLong(3, id);
                return stmt.executeUpdate() > 0;
            } catch (SQLException e) {
                LOGGER.log(Level.SEVERE, "Error updating watch enabled " + id, e);
                return false;
            }
        }
    }

    public boolean delete(long id) {
        synchronized (connection) {
            try (PreparedStatement stmt = connection.prepareStatement(DELETE_SQL)) {
                stmt.setLong(1, id);
                return stmt.executeUpdate() > 0;
            } catch (SQLException e) {
                LOGGER.log(Level.SEVERE, "Error deleting watch " + id, e);
                return false;
            }
        }
    }

    private List<Watch> queryList(String sql, String value) {
        synchronized (connection) {
            List<Watch> watches = new ArrayList<>();
            try (PreparedStatement stmt = connection.prepareStatement(sql)) {
                stmt.setString(1, value);
                try (ResultSet rs = stmt.executeQuery()) {
                    while (rs.next()) watches.add(map(rs));
                }
            } catch (SQLException e) {
                LOGGER.log(Level.SEVERE, "Error reading watches", e);
            }
            return watches;
        }
    }

    private void fillInsert(PreparedStatement stmt, Watch watch) throws SQLException {
        stmt.setString(1, watch.getGuildId());
        stmt.setString(2, watch.getCreatorUserId());
        stmt.setString(3, watch.getType());
        stmt.setString(4, watch.getTargetConfig());
        stmt.setString(5, watch.getNotifyMethod());
        stmt.setString(6, watch.getWebhookUrl());
        stmt.setLong(7, watch.getIntervalMillis());
        stmt.setLong(8, watch.getNextRunAt());
        stmt.setString(9, watch.getLastStatus());
        stmt.setString(10, watch.getLastSummary());
        stmt.setBoolean(11, watch.isEnabled());
        stmt.setLong(12, watch.getCreatedAt());
        stmt.setLong(13, watch.getUpdatedAt());
    }

    private Watch map(ResultSet rs) throws SQLException {
        return new Watch(rs.getLong("id"), rs.getString("guild_id"), rs.getString("creator_user_id"),
                rs.getString("type"), rs.getString("target_config"), rs.getString("notify_method"),
                rs.getString("webhook_url"), rs.getLong("interval_millis"), rs.getLong("next_run_at"),
                rs.getString("last_status"), rs.getString("last_summary"), rs.getBoolean("enabled"),
                rs.getLong("created_at"), rs.getLong("updated_at"));
    }
}
