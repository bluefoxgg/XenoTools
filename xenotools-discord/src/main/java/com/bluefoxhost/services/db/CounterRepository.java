package com.bluefoxhost.services.db;

import com.bluefoxhost.models.Counter;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

public class CounterRepository {
    private static final Logger LOGGER = Logger.getLogger(CounterRepository.class.getName());

    private static final String CREATE_TABLE_SQL =
            "CREATE TABLE IF NOT EXISTS counters (" +
                    "id BIGINT AUTO_INCREMENT PRIMARY KEY," +
                    "guild_id VARCHAR(255) NOT NULL," +
                    "type VARCHAR(255) NOT NULL," +
                    "channel_id VARCHAR(255) NOT NULL," +
                    "channel_kind VARCHAR(32) NOT NULL DEFAULT 'voice'," +
                    "FOREIGN KEY (guild_id) REFERENCES guilds(guild_id)" +
                    ")";
    private static final String ALTER_ADD_CHANNEL_KIND_SQL =
            "ALTER TABLE counters ADD COLUMN channel_kind VARCHAR(32) NOT NULL DEFAULT 'voice'";
    private static final String NORMALIZE_CHANNEL_KIND_SQL =
            "UPDATE counters SET channel_kind = 'voice' WHERE channel_kind IS NULL OR channel_kind = ''";
    private static final String CREATE_GOALS_TABLE_SQL =
            "CREATE TABLE IF NOT EXISTS counter_goals (" +
                    "guild_id VARCHAR(255) NOT NULL," +
                    "type VARCHAR(255) NOT NULL," +
                    "target INT NOT NULL," +
                    "PRIMARY KEY (guild_id, type)," +
                    "FOREIGN KEY (guild_id) REFERENCES guilds(guild_id)" +
                    ")";

    private static final String INSERT_SQL =
            "INSERT INTO counters (guild_id, type, channel_id, channel_kind) VALUES (?, ?, ?, ?)";
    private static final String DELETE_SQL =
            "DELETE FROM counters WHERE guild_id = ? AND channel_id = ?";
    private static final String SELECT_BY_CHANNEL_SQL =
            "SELECT type, channel_id, guild_id, channel_kind FROM counters WHERE channel_id = ?";
    private static final String SELECT_BY_GUILD_SQL =
            "SELECT type, channel_id, guild_id, channel_kind FROM counters WHERE guild_id = ?";
    private static final String SELECT_ALL_SQL =
            "SELECT type, channel_id, guild_id, channel_kind FROM counters";
    private static final String UPSERT_GOAL_SQL =
            "INSERT INTO counter_goals (guild_id, type, target) VALUES (?, ?, ?) " +
                    "ON DUPLICATE KEY UPDATE target = VALUES(target)";
    private static final String DELETE_GOAL_SQL =
            "DELETE FROM counter_goals WHERE guild_id = ? AND type = ?";
    private static final String SELECT_GOAL_SQL =
            "SELECT target FROM counter_goals WHERE guild_id = ? AND type = ?";
    private static final String SELECT_GOALS_SQL =
            "SELECT type, target FROM counter_goals WHERE guild_id = ?";

    private final Connection connection;
    private final boolean sqlite;

    public CounterRepository(Connection connection) {
        this.connection = connection;
        this.sqlite = isSqlite(connection);
    }

    public void createTable() {
        try (Statement stmt = connection.createStatement()) {
            stmt.execute(sqlite
                    ? "CREATE TABLE IF NOT EXISTS counters ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + "guild_id TEXT NOT NULL,"
                    + "type TEXT NOT NULL,"
                    + "channel_id TEXT NOT NULL,"
                    + "channel_kind TEXT NOT NULL DEFAULT 'voice',"
                    + "created_at INTEGER NOT NULL DEFAULT 0,"
                    + "UNIQUE(guild_id, channel_id))"
                    : CREATE_TABLE_SQL);
            try {
                stmt.execute(ALTER_ADD_CHANNEL_KIND_SQL);
            } catch (SQLException ignored) {
                // Column already exists on upgraded databases
            }
            stmt.execute(NORMALIZE_CHANNEL_KIND_SQL);
            stmt.execute(sqlite
                    ? "CREATE TABLE IF NOT EXISTS counter_goals ("
                    + "guild_id TEXT NOT NULL,type TEXT NOT NULL,target INTEGER NOT NULL,"
                    + "PRIMARY KEY (guild_id, type))"
                    : CREATE_GOALS_TABLE_SQL);
        } catch (SQLException e) {
            LOGGER.log(Level.SEVERE, "Error creating counters table", e);
        }
    }

    public void insert(String guildId, String type, String channelId, String channelKind) {
        try (PreparedStatement stmt = connection.prepareStatement(INSERT_SQL)) {
            stmt.setString(1, guildId);
            stmt.setString(2, type);
            stmt.setString(3, channelId);
            stmt.setString(4, channelKind == null || channelKind.trim().isEmpty() ? "voice" : channelKind);
            stmt.executeUpdate();
        } catch (SQLException e) {
            LOGGER.log(Level.SEVERE, "Error creating counter", e);
        }
    }

    public void delete(String guildId, String channelId) {
        try (PreparedStatement stmt = connection.prepareStatement(DELETE_SQL)) {
            stmt.setString(1, guildId);
            stmt.setString(2, channelId);
            stmt.executeUpdate();
        } catch (SQLException e) {
            LOGGER.log(Level.SEVERE, "Error removing counter", e);
        }
    }

    public Counter findByChannelId(String channelId) {
        try (PreparedStatement stmt = connection.prepareStatement(SELECT_BY_CHANNEL_SQL)) {
            stmt.setString(1, channelId);
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    return mapCounter(rs);
                }
            }
        } catch (SQLException e) {
            LOGGER.log(Level.SEVERE, "Error getting counter", e);
        }
        return null;
    }

    public List<Counter> findByGuildId(String guildId) {
        List<Counter> counters = new ArrayList<>();
        try (PreparedStatement stmt = connection.prepareStatement(SELECT_BY_GUILD_SQL)) {
            stmt.setString(1, guildId);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    counters.add(mapCounter(rs));
                }
            }
        } catch (SQLException e) {
            LOGGER.log(Level.SEVERE, "Error getting counters for guild", e);
        }
        return counters;
    }

    public List<Counter> findAll() {
        List<Counter> counters = new ArrayList<>();
        try (PreparedStatement stmt = connection.prepareStatement(SELECT_ALL_SQL);
             ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) {
                counters.add(mapCounter(rs));
            }
        } catch (SQLException e) {
            LOGGER.log(Level.SEVERE, "Error getting all counters", e);
        }
        return counters;
    }

    public void upsertGoal(String guildId, String type, int target) {
        String sql = sqlite
                ? "INSERT INTO counter_goals (guild_id, type, target) VALUES (?, ?, ?) "
                + "ON CONFLICT(guild_id, type) DO UPDATE SET target = excluded.target"
                : UPSERT_GOAL_SQL;
        try (PreparedStatement stmt = connection.prepareStatement(sql)) {
            stmt.setString(1, guildId);
            stmt.setString(2, type);
            stmt.setInt(3, target);
            stmt.executeUpdate();
        } catch (SQLException e) {
            LOGGER.log(Level.SEVERE, "Error setting counter goal", e);
        }
    }

    public void deleteGoal(String guildId, String type) {
        try (PreparedStatement stmt = connection.prepareStatement(DELETE_GOAL_SQL)) {
            stmt.setString(1, guildId);
            stmt.setString(2, type);
            stmt.executeUpdate();
        } catch (SQLException e) {
            LOGGER.log(Level.SEVERE, "Error clearing counter goal", e);
        }
    }

    public Integer findGoal(String guildId, String type) {
        try (PreparedStatement stmt = connection.prepareStatement(SELECT_GOAL_SQL)) {
            stmt.setString(1, guildId);
            stmt.setString(2, type);
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt("target");
                }
            }
        } catch (SQLException e) {
            LOGGER.log(Level.SEVERE, "Error getting counter goal", e);
        }
        return null;
    }

    public Map<String, Integer> findGoals(String guildId) {
        Map<String, Integer> goals = new HashMap<>();
        try (PreparedStatement stmt = connection.prepareStatement(SELECT_GOALS_SQL)) {
            stmt.setString(1, guildId);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    goals.put(rs.getString("type"), rs.getInt("target"));
                }
            }
        } catch (SQLException e) {
            LOGGER.log(Level.SEVERE, "Error listing counter goals", e);
        }
        return goals;
    }

    private static Counter mapCounter(ResultSet rs) throws SQLException {
        return new Counter(
                rs.getString("type"),
                rs.getString("channel_id"),
                rs.getString("guild_id"),
                rs.getString("channel_kind")
        );
    }

    private static boolean isSqlite(Connection connection) {
        try {
            return "SQLite".equalsIgnoreCase(connection.getMetaData().getDatabaseProductName());
        } catch (SQLException ignored) {
            return false;
        }
    }
}
