package com.bluefoxhost.services.db;

import com.bluefoxhost.models.BotLog;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

public class BotLogRepository {
    private static final String CREATE_TABLE_SQL =
            "CREATE TABLE IF NOT EXISTS bot_logs (" +
                    "id BIGINT AUTO_INCREMENT PRIMARY KEY," +
                    "created_at BIGINT NOT NULL," +
                    "level VARCHAR(16) NOT NULL," +
                    "logger VARCHAR(255) NOT NULL," +
                    "message TEXT NOT NULL," +
                    "thrown MEDIUMTEXT," +
                    "context TEXT," +
                    "INDEX idx_bot_logs_created_at (created_at)," +
                    "INDEX idx_bot_logs_level_created_at (level, created_at)" +
                    ")";
    private static final String INSERT_SQL =
            "INSERT INTO bot_logs (created_at, level, logger, message, thrown, context) VALUES (?, ?, ?, ?, ?, ?)";
    private static final String SELECT_RECENT_SQL =
            "SELECT id, created_at, level, logger, message, thrown, context " +
                    "FROM bot_logs ORDER BY id DESC LIMIT ?";
    private static final String SELECT_RECENT_BY_LEVEL_SQL =
            "SELECT id, created_at, level, logger, message, thrown, context " +
                    "FROM bot_logs WHERE level IN (";
    private static final String SELECT_RECENT_BY_LEVEL_SUFFIX_SQL =
            ") ORDER BY id DESC LIMIT ?";

    private final Connection connection;

    public BotLogRepository(Connection connection) {
        this.connection = connection;
    }

    public void createTable() {
        try (Statement stmt = connection.createStatement()) {
            stmt.execute(CREATE_TABLE_SQL);
        } catch (SQLException e) {
            System.err.println("Failed to create bot_logs table: " + e.getMessage());
        }
    }

    public long insert(long createdAt, String level, String logger, String message, String thrown, String context) {
        try (PreparedStatement stmt = connection.prepareStatement(INSERT_SQL, Statement.RETURN_GENERATED_KEYS)) {
            stmt.setLong(1, createdAt);
            stmt.setString(2, level);
            stmt.setString(3, logger);
            stmt.setString(4, message);
            stmt.setString(5, thrown);
            stmt.setString(6, context);
            stmt.executeUpdate();
            try (ResultSet keys = stmt.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getLong(1);
                }
            }
        } catch (SQLException e) {
            System.err.println("Failed to write bot log row: " + e.getMessage());
        }
        return 0L;
    }

    public List<BotLog> findRecent(List<String> levels, int limit) {
        if (levels == null || levels.isEmpty()) {
            return queryRecent(SELECT_RECENT_SQL, limit);
        }

        StringBuilder sql = new StringBuilder(SELECT_RECENT_BY_LEVEL_SQL);
        for (int i = 0; i < levels.size(); i++) {
            if (i > 0) {
                sql.append(", ");
            }
            sql.append("?");
        }
        sql.append(SELECT_RECENT_BY_LEVEL_SUFFIX_SQL);

        List<BotLog> logs = new ArrayList<>();
        try (PreparedStatement stmt = connection.prepareStatement(sql.toString())) {
            for (int i = 0; i < levels.size(); i++) {
                stmt.setString(i + 1, levels.get(i));
            }
            stmt.setInt(levels.size() + 1, limit);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    logs.add(mapLog(rs));
                }
            }
        } catch (SQLException e) {
            System.err.println("Failed to read recent bot logs: " + e.getMessage());
        }
        return logs;
    }

    private List<BotLog> queryRecent(String sql, int limit) {
        List<BotLog> logs = new ArrayList<>();
        try (PreparedStatement stmt = connection.prepareStatement(sql)) {
            stmt.setInt(1, limit);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    logs.add(mapLog(rs));
                }
            }
        } catch (SQLException e) {
            System.err.println("Failed to read recent bot logs: " + e.getMessage());
        }
        return logs;
    }

    private static BotLog mapLog(ResultSet rs) throws SQLException {
        return new BotLog(
                rs.getLong("id"),
                rs.getLong("created_at"),
                rs.getString("level"),
                rs.getString("logger"),
                rs.getString("message"),
                rs.getString("thrown"),
                rs.getString("context")
        );
    }
}
