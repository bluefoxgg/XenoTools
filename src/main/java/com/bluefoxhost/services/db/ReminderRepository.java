package com.bluefoxhost.services.db;

import com.bluefoxhost.models.Reminder;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

public class ReminderRepository {
    private static final Logger LOGGER = Logger.getLogger(ReminderRepository.class.getName());

    private static final String CREATE_TABLE_SQL =
            "CREATE TABLE IF NOT EXISTS reminders (" +
                    "id BIGINT AUTO_INCREMENT PRIMARY KEY," +
                    "user_id VARCHAR(255) NOT NULL," +
                    "guild_id VARCHAR(255) DEFAULT NULL," +
                    "channel_id VARCHAR(255) NOT NULL," +
                    "message TEXT NOT NULL," +
                    "trigger_at BIGINT NOT NULL," +
                    "language VARCHAR(10) NOT NULL DEFAULT 'en'," +
                    "status VARCHAR(32) NOT NULL DEFAULT 'pending'," +
                    "locked_by VARCHAR(100) DEFAULT NULL," +
                    "lock_until BIGINT DEFAULT NULL," +
                    "updated_at BIGINT NOT NULL DEFAULT 0" +
                    ")";
    private static final String ALTER_ADD_STATUS =
            "ALTER TABLE reminders ADD COLUMN status VARCHAR(32) NOT NULL DEFAULT 'pending'";
    private static final String ALTER_ADD_GUILD_ID =
            "ALTER TABLE reminders ADD COLUMN guild_id VARCHAR(255) DEFAULT NULL";
    private static final String ALTER_ADD_LOCKED_BY =
            "ALTER TABLE reminders ADD COLUMN locked_by VARCHAR(100) DEFAULT NULL";
    private static final String ALTER_ADD_LOCK_UNTIL =
            "ALTER TABLE reminders ADD COLUMN lock_until BIGINT DEFAULT NULL";
    private static final String ALTER_ADD_UPDATED_AT =
            "ALTER TABLE reminders ADD COLUMN updated_at BIGINT NOT NULL DEFAULT 0";
    private static final String ALTER_ADD_STATUS_INDEX =
            "CREATE INDEX idx_reminders_status_trigger ON reminders (status, trigger_at, lock_until)";
    private static final String INSERT_SQL =
            "INSERT INTO reminders (user_id, guild_id, channel_id, message, trigger_at, language, status, locked_by, lock_until, updated_at) " +
                    "VALUES (?, ?, ?, ?, ?, ?, 'pending', NULL, NULL, ?)";
    private static final String DELETE_BY_ID_SQL =
            "DELETE FROM reminders WHERE id = ?";
    private static final String DELETE_BY_ID_AND_USER_SQL =
            "DELETE FROM reminders WHERE id = ? AND user_id = ?";
    private static final String SELECT_BY_USER_SQL =
            "SELECT id, user_id, guild_id, channel_id, message, trigger_at, language FROM reminders " +
                    "WHERE user_id = ? AND status IN ('pending', 'processing') ORDER BY trigger_at ASC";
    private static final String SELECT_ALL_SQL =
            "SELECT id, user_id, guild_id, channel_id, message, trigger_at, language FROM reminders ORDER BY trigger_at ASC";
    private static final String PRUNE_STALE_CLAIMS_SQL =
            "UPDATE reminders SET status = 'pending', locked_by = NULL, lock_until = NULL, updated_at = ? " +
                    "WHERE status = 'processing' AND lock_until IS NOT NULL AND lock_until <= ?";
    private static final String RELEASE_CLAIM_SQL =
            "UPDATE reminders SET status = 'pending', locked_by = NULL, lock_until = NULL, updated_at = ? WHERE id = ?";

    private final Connection connection;

    public ReminderRepository(Connection connection) {
        this.connection = connection;
    }

    public void createTable() {
        try (Statement stmt = connection.createStatement()) {
            stmt.execute(CREATE_TABLE_SQL);
        } catch (SQLException e) {
            LOGGER.log(Level.SEVERE, "Error creating reminders table", e);
        }
        executeOptionalAlter(ALTER_ADD_STATUS);
        executeOptionalAlter(ALTER_ADD_GUILD_ID);
        executeOptionalAlter(ALTER_ADD_LOCKED_BY);
        executeOptionalAlter(ALTER_ADD_LOCK_UNTIL);
        executeOptionalAlter(ALTER_ADD_UPDATED_AT);
        executeOptionalAlter(ALTER_ADD_STATUS_INDEX);
    }

    public long insert(String userId, String guildId, String channelId, String message, long triggerAt, String language) {
        try (PreparedStatement stmt = connection.prepareStatement(INSERT_SQL, Statement.RETURN_GENERATED_KEYS)) {
            stmt.setString(1, userId);
            stmt.setString(2, guildId);
            stmt.setString(3, channelId);
            stmt.setString(4, message);
            stmt.setLong(5, triggerAt);
            stmt.setString(6, language);
            stmt.setLong(7, System.currentTimeMillis());
            stmt.executeUpdate();

            try (ResultSet keys = stmt.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getLong(1);
                }
            }
        } catch (SQLException e) {
            LOGGER.log(Level.SEVERE, "Error creating reminder", e);
        }
        return 0L;
    }

    public boolean deleteById(long id) {
        try (PreparedStatement stmt = connection.prepareStatement(DELETE_BY_ID_SQL)) {
            stmt.setLong(1, id);
            return stmt.executeUpdate() > 0;
        } catch (SQLException e) {
            LOGGER.log(Level.SEVERE, "Error deleting reminder by id: " + id, e);
            return false;
        }
    }

    public boolean deleteByIdAndUser(long id, String userId) {
        try (PreparedStatement stmt = connection.prepareStatement(DELETE_BY_ID_AND_USER_SQL)) {
            stmt.setLong(1, id);
            stmt.setString(2, userId);
            return stmt.executeUpdate() > 0;
        } catch (SQLException e) {
            LOGGER.log(Level.SEVERE, "Error deleting reminder by id/user: " + id + "/" + userId, e);
            return false;
        }
    }

    public List<Reminder> findByUser(String userId) {
        List<Reminder> reminders = new ArrayList<>();
        try (PreparedStatement stmt = connection.prepareStatement(SELECT_BY_USER_SQL)) {
            stmt.setString(1, userId);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    reminders.add(mapReminder(rs));
                }
            }
        } catch (SQLException e) {
            LOGGER.log(Level.SEVERE, "Error finding reminders for user: " + userId, e);
        }
        return reminders;
    }

    public List<Reminder> findAll() {
        List<Reminder> reminders = new ArrayList<>();
        try (PreparedStatement stmt = connection.prepareStatement(SELECT_ALL_SQL);
             ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) {
                reminders.add(mapReminder(rs));
            }
        } catch (SQLException e) {
            LOGGER.log(Level.SEVERE, "Error finding all reminders", e);
        }
        return reminders;
    }

    public List<Reminder> claimDueReminders(String workerId, long now, long lockUntil, int limit) {
        String claimSql =
                "UPDATE reminders r JOIN (" +
                        "SELECT id FROM reminders " +
                        "WHERE status = 'pending' AND trigger_at <= ? AND (lock_until IS NULL OR lock_until <= ?) " +
                        "ORDER BY trigger_at ASC LIMIT ?" +
                        ") src ON r.id = src.id " +
                        "SET r.status = 'processing', r.locked_by = ?, r.lock_until = ?, r.updated_at = ?";
        String selectSql =
                "SELECT id, user_id, guild_id, channel_id, message, trigger_at, language FROM reminders " +
                        "WHERE status = 'processing' AND locked_by = ? AND lock_until = ? ORDER BY trigger_at ASC";
        List<Reminder> reminders = new ArrayList<>();
        boolean autoCommit = true;
        try {
            autoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);

            try (PreparedStatement claimStmt = connection.prepareStatement(claimSql)) {
                claimStmt.setLong(1, now);
                claimStmt.setLong(2, now);
                claimStmt.setInt(3, limit);
                claimStmt.setString(4, workerId);
                claimStmt.setLong(5, lockUntil);
                claimStmt.setLong(6, now);
                claimStmt.executeUpdate();
            }

            try (PreparedStatement selectStmt = connection.prepareStatement(selectSql)) {
                selectStmt.setString(1, workerId);
                selectStmt.setLong(2, lockUntil);
                try (ResultSet rs = selectStmt.executeQuery()) {
                    while (rs.next()) {
                        reminders.add(mapReminder(rs));
                    }
                }
            }

            connection.commit();
        } catch (SQLException e) {
            try {
                connection.rollback();
            } catch (SQLException ignored) {
            }
            LOGGER.log(Level.SEVERE, "Error claiming due reminders", e);
        } finally {
            try {
                connection.setAutoCommit(autoCommit);
            } catch (SQLException ignored) {
            }
        }
        return reminders;
    }

    public void pruneStaleClaims(long now) {
        try (PreparedStatement stmt = connection.prepareStatement(PRUNE_STALE_CLAIMS_SQL)) {
            stmt.setLong(1, now);
            stmt.setLong(2, now);
            stmt.executeUpdate();
        } catch (SQLException e) {
            LOGGER.log(Level.SEVERE, "Error pruning stale reminder claims", e);
        }
    }

    public void releaseClaim(long reminderId) {
        try (PreparedStatement stmt = connection.prepareStatement(RELEASE_CLAIM_SQL)) {
            stmt.setLong(1, System.currentTimeMillis());
            stmt.setLong(2, reminderId);
            stmt.executeUpdate();
        } catch (SQLException e) {
            LOGGER.log(Level.SEVERE, "Error releasing reminder claim: " + reminderId, e);
        }
    }

    private static Reminder mapReminder(ResultSet rs) throws SQLException {
        return new Reminder(
                rs.getLong("id"),
                rs.getString("user_id"),
                rs.getString("guild_id"),
                rs.getString("channel_id"),
                rs.getString("message"),
                rs.getLong("trigger_at"),
                rs.getString("language")
        );
    }

    private void executeOptionalAlter(String sql) {
        try (Statement stmt = connection.createStatement()) {
            stmt.execute(sql);
        } catch (SQLException ignored) {
            // likely already exists
        }
    }
}
