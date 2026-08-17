package com.bluefoxhost.services.db;

import com.bluefoxhost.models.CounterUpdateJob;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

public class CounterUpdateQueueRepository {
    private static final Logger LOGGER = Logger.getLogger(CounterUpdateQueueRepository.class.getName());

    private static final String CREATE_TABLE_SQL =
            "CREATE TABLE IF NOT EXISTS counter_update_jobs (" +
                    "id BIGINT AUTO_INCREMENT PRIMARY KEY," +
                    "channel_id VARCHAR(255) NOT NULL UNIQUE," +
                    "guild_id VARCHAR(255) NOT NULL," +
                    "desired_name VARCHAR(255) NOT NULL," +
                    "priority INT NOT NULL DEFAULT 1," +
                    "attempts INT NOT NULL DEFAULT 0," +
                    "next_attempt_at BIGINT NOT NULL," +
                    "status VARCHAR(32) NOT NULL DEFAULT 'pending'," +
                    "last_error TEXT," +
                    "locked_by VARCHAR(100) DEFAULT NULL," +
                    "lock_until BIGINT DEFAULT NULL," +
                    "updated_at BIGINT NOT NULL" +
                    ")";

    private static final String UPSERT_SQL =
            "INSERT INTO counter_update_jobs (" +
                    "channel_id, guild_id, desired_name, priority, attempts, next_attempt_at, status, last_error, locked_by, lock_until, updated_at" +
                    ") VALUES (?, ?, ?, ?, ?, ?, 'pending', NULL, NULL, NULL, ?) " +
                    "ON DUPLICATE KEY UPDATE " +
                    "guild_id = VALUES(guild_id), " +
                    "desired_name = VALUES(desired_name), " +
                    "priority = GREATEST(priority, VALUES(priority)), " +
                    "attempts = LEAST(attempts, VALUES(attempts)), " +
                    "next_attempt_at = LEAST(next_attempt_at, VALUES(next_attempt_at)), " +
                    "status = 'pending', " +
                    "last_error = NULL, " +
                    "locked_by = NULL, " +
                    "lock_until = NULL, " +
                    "updated_at = VALUES(updated_at)";

    private static final String DELETE_BY_CHANNEL_SQL =
            "DELETE FROM counter_update_jobs WHERE channel_id = ?";
    private static final String DELETE_BY_ID_SQL =
            "DELETE FROM counter_update_jobs WHERE id = ?";
    private static final String COMPLETE_BY_ID_SQL =
            "DELETE FROM counter_update_jobs WHERE id = ?";

    private static final String REQUEUE_BY_ID_SQL =
            "UPDATE counter_update_jobs SET " +
                    "status = 'pending', attempts = ?, next_attempt_at = ?, last_error = ?, " +
                    "locked_by = NULL, lock_until = NULL, updated_at = ? " +
                    "WHERE id = ?";

    private static final String PRUNE_STALE_CLAIMS_SQL =
            "UPDATE counter_update_jobs SET status = 'pending', locked_by = NULL, lock_until = NULL " +
                    "WHERE status = 'processing' AND lock_until IS NOT NULL AND lock_until <= ?";

    private static final String COUNT_PENDING_SQL =
            "SELECT COUNT(*) FROM counter_update_jobs WHERE status = 'pending'";
    private static final String COUNT_PROCESSING_SQL =
            "SELECT COUNT(*) FROM counter_update_jobs WHERE status = 'processing'";
    private static final String COUNT_READY_SQL =
            "SELECT COUNT(*) FROM counter_update_jobs " +
                    "WHERE status = 'pending' AND next_attempt_at <= ? AND (lock_until IS NULL OR lock_until <= ?)";
    private static final String OLDEST_PENDING_NEXT_ATTEMPT_SQL =
            "SELECT MIN(next_attempt_at) FROM counter_update_jobs WHERE status = 'pending'";

    private final Connection connection;
    private final boolean sqlite;

    public CounterUpdateQueueRepository(Connection connection) {
        this.connection = connection;
        this.sqlite = isSqlite(connection);
    }

    public void createTable() {
        try (Statement stmt = connection.createStatement()) {
            stmt.execute(sqlite
                    ? "CREATE TABLE IF NOT EXISTS counter_update_jobs ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + "channel_id TEXT NOT NULL UNIQUE,"
                    + "guild_id TEXT NOT NULL,"
                    + "desired_name TEXT NOT NULL,"
                    + "priority INTEGER NOT NULL DEFAULT 1,"
                    + "attempts INTEGER NOT NULL DEFAULT 0,"
                    + "next_attempt_at INTEGER NOT NULL,"
                    + "status TEXT NOT NULL DEFAULT 'pending',"
                    + "last_error TEXT,"
                    + "locked_by TEXT,"
                    + "lock_until INTEGER,"
                    + "updated_at INTEGER NOT NULL)"
                    : CREATE_TABLE_SQL);
        } catch (SQLException e) {
            LOGGER.log(Level.SEVERE, "Error creating counter_update_jobs table", e);
        }
    }

    public void upsertJob(
            String channelId,
            String guildId,
            String desiredName,
            int priority,
            int attempts,
            long nextAttemptAt,
            long updatedAt
    ) {
        String sql = sqlite
                ? "INSERT INTO counter_update_jobs (channel_id, guild_id, desired_name, priority, attempts, "
                + "next_attempt_at, status, last_error, locked_by, lock_until, updated_at) "
                + "VALUES (?, ?, ?, ?, ?, ?, 'pending', NULL, NULL, NULL, ?) "
                + "ON CONFLICT(channel_id) DO UPDATE SET "
                + "guild_id = excluded.guild_id, desired_name = excluded.desired_name, "
                + "priority = MAX(priority, excluded.priority), attempts = MIN(attempts, excluded.attempts), "
                + "next_attempt_at = MIN(next_attempt_at, excluded.next_attempt_at), status = 'pending', "
                + "last_error = NULL, locked_by = NULL, lock_until = NULL, updated_at = excluded.updated_at"
                : UPSERT_SQL;
        try (PreparedStatement stmt = connection.prepareStatement(sql)) {
            stmt.setString(1, channelId);
            stmt.setString(2, guildId);
            stmt.setString(3, desiredName);
            stmt.setInt(4, priority);
            stmt.setInt(5, attempts);
            stmt.setLong(6, nextAttemptAt);
            stmt.setLong(7, updatedAt);
            stmt.executeUpdate();
        } catch (SQLException e) {
            LOGGER.log(Level.SEVERE, "Error upserting counter update job for channel: " + channelId, e);
        }
    }

    public void deleteByChannel(String channelId) {
        try (PreparedStatement stmt = connection.prepareStatement(DELETE_BY_CHANNEL_SQL)) {
            stmt.setString(1, channelId);
            stmt.executeUpdate();
        } catch (SQLException e) {
            LOGGER.log(Level.SEVERE, "Error deleting counter update job by channel: " + channelId, e);
        }
    }

    public void markCompleted(long jobId) {
        try (PreparedStatement stmt = connection.prepareStatement(COMPLETE_BY_ID_SQL)) {
            stmt.setLong(1, jobId);
            stmt.executeUpdate();
        } catch (SQLException e) {
            LOGGER.log(Level.SEVERE, "Error completing counter update job: " + jobId, e);
        }
    }

    public void requeue(long jobId, int attempts, long nextAttemptAt, String lastError, long updatedAt) {
        try (PreparedStatement stmt = connection.prepareStatement(REQUEUE_BY_ID_SQL)) {
            stmt.setInt(1, attempts);
            stmt.setLong(2, nextAttemptAt);
            stmt.setString(3, lastError);
            stmt.setLong(4, updatedAt);
            stmt.setLong(5, jobId);
            stmt.executeUpdate();
        } catch (SQLException e) {
            LOGGER.log(Level.SEVERE, "Error requeueing counter update job: " + jobId, e);
        }
    }

    public void pruneStaleClaims(long now) {
        try (PreparedStatement stmt = connection.prepareStatement(PRUNE_STALE_CLAIMS_SQL)) {
            stmt.setLong(1, now);
            stmt.executeUpdate();
        } catch (SQLException e) {
            LOGGER.log(Level.SEVERE, "Error pruning stale counter update claims", e);
        }
    }

    public int pendingCount() {
        return singleCount(COUNT_PENDING_SQL);
    }

    public int processingCount() {
        return singleCount(COUNT_PROCESSING_SQL);
    }

    public int readyCount(long now) {
        try (PreparedStatement stmt = connection.prepareStatement(COUNT_READY_SQL)) {
            stmt.setLong(1, now);
            stmt.setLong(2, now);
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt(1);
                }
            }
        } catch (SQLException e) {
            LOGGER.log(Level.SEVERE, "Error counting ready counter update jobs", e);
        }
        return 0;
    }

    public Long oldestPendingNextAttemptAt() {
        try (PreparedStatement stmt = connection.prepareStatement(OLDEST_PENDING_NEXT_ATTEMPT_SQL);
             ResultSet rs = stmt.executeQuery()) {
            if (rs.next()) {
                long value = rs.getLong(1);
                if (!rs.wasNull()) {
                    return value;
                }
            }
        } catch (SQLException e) {
            LOGGER.log(Level.SEVERE, "Error reading oldest pending counter update job", e);
        }
        return null;
    }

    public List<CounterUpdateJob> claimReadyJobs(String workerId, long now, long lockUntil, int limit) {
        String selectCandidateIdsSql =
                "SELECT id FROM counter_update_jobs " +
                        "WHERE status = 'pending' AND next_attempt_at <= ? AND (lock_until IS NULL OR lock_until <= ?) " +
                        "ORDER BY next_attempt_at ASC, priority DESC LIMIT ?";
        String claimByIdSql =
                "UPDATE counter_update_jobs SET status = 'processing', locked_by = ?, lock_until = ?, updated_at = ? " +
                        "WHERE id = ? AND status = 'pending' AND next_attempt_at <= ? AND (lock_until IS NULL OR lock_until <= ?)";

        synchronized (connection) {
            List<Long> candidateIds = new ArrayList<>();
            List<Long> claimedIds = new ArrayList<>();
            boolean originalAutoCommit = true;
            boolean changedAutoCommit = false;
            try {
                originalAutoCommit = connection.getAutoCommit();
                if (originalAutoCommit) {
                    connection.setAutoCommit(false);
                    changedAutoCommit = true;
                }
                try (PreparedStatement selectStmt = connection.prepareStatement(selectCandidateIdsSql)) {
                    selectStmt.setLong(1, now);
                    selectStmt.setLong(2, now);
                    selectStmt.setInt(3, limit);
                    try (ResultSet rs = selectStmt.executeQuery()) {
                        while (rs.next()) {
                            candidateIds.add(rs.getLong("id"));
                        }
                    }
                }

                if (!candidateIds.isEmpty()) {
                    try (PreparedStatement updateStmt = connection.prepareStatement(claimByIdSql)) {
                        updateStmt.setString(1, workerId);
                        updateStmt.setLong(2, lockUntil);
                        updateStmt.setLong(3, now);
                        for (Long candidateId : candidateIds) {
                            updateStmt.setLong(4, candidateId);
                            updateStmt.setLong(5, now);
                            updateStmt.setLong(6, now);
                            int updated = updateStmt.executeUpdate();
                            if (updated > 0) {
                                claimedIds.add(candidateId);
                            }
                        }
                    }
                }

                if (!connection.getAutoCommit()) {
                    connection.commit();
                }
            } catch (SQLException e) {
                try {
                    if (!connection.getAutoCommit()) {
                        connection.rollback();
                    }
                } catch (SQLException ignored) {
                }
                LOGGER.log(Level.SEVERE, "Error claiming counter update jobs", e);
            } finally {
                if (changedAutoCommit) {
                    try {
                        connection.setAutoCommit(originalAutoCommit);
                    } catch (SQLException ignored) {
                    }
                }
            }
            return findByIds(claimedIds);
        }
    }

    private List<CounterUpdateJob> findByIds(List<Long> ids) {
        List<CounterUpdateJob> jobs = new ArrayList<>();
        if (ids == null || ids.isEmpty()) {
            return jobs;
        }
        String sql = "SELECT id, channel_id, guild_id, desired_name, priority, attempts, next_attempt_at "
                + "FROM counter_update_jobs WHERE id IN (" + placeholders(ids.size()) + ") "
                + "ORDER BY next_attempt_at ASC, priority DESC";
        try (PreparedStatement stmt = connection.prepareStatement(sql)) {
            for (int i = 0; i < ids.size(); i++) {
                stmt.setLong(i + 1, ids.get(i));
            }
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    jobs.add(new CounterUpdateJob(
                            rs.getLong("id"),
                            rs.getString("channel_id"),
                            rs.getString("guild_id"),
                            rs.getString("desired_name"),
                            rs.getInt("priority"),
                            rs.getInt("attempts"),
                            rs.getLong("next_attempt_at")
                    ));
                }
            }
        } catch (SQLException e) {
            LOGGER.log(Level.SEVERE, "Error loading claimed counter update jobs", e);
        }
        return jobs;
    }

    private static String placeholders(int count) {
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < count; i++) {
            if (i > 0) {
                builder.append(", ");
            }
            builder.append("?");
        }
        return builder.toString();
    }

    public void deleteById(long id) {
        try (PreparedStatement stmt = connection.prepareStatement(DELETE_BY_ID_SQL)) {
            stmt.setLong(1, id);
            stmt.executeUpdate();
        } catch (SQLException e) {
            LOGGER.log(Level.SEVERE, "Error deleting counter update job by id: " + id, e);
        }
    }

    private int singleCount(String sql) {
        try (PreparedStatement stmt = connection.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {
            if (rs.next()) {
                return rs.getInt(1);
            }
        } catch (SQLException e) {
            LOGGER.log(Level.SEVERE, "Error executing count query", e);
        }
        return 0;
    }

    private static boolean isSqlite(Connection connection) {
        try {
            return "SQLite".equalsIgnoreCase(connection.getMetaData().getDatabaseProductName());
        } catch (SQLException ignored) {
            return false;
        }
    }
}
