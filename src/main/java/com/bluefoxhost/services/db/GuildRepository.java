package com.bluefoxhost.services.db;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashSet;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;

public class GuildRepository {
    private static final Logger LOGGER = Logger.getLogger(GuildRepository.class.getName());

    private static final String CREATE_TABLE_SQL =
            "CREATE TABLE IF NOT EXISTS guilds (" +
                    "guild_id VARCHAR(255) NOT NULL PRIMARY KEY," +
                    "premium BOOLEAN DEFAULT FALSE," +
                    "premium_expires_at BIGINT DEFAULT NULL," +
                    "disabled_commands TEXT," +
                    "banned BOOLEAN DEFAULT FALSE," +
                    "language VARCHAR(10) DEFAULT 'en'" +
                    ")";

    private static final String ALTER_ADD_LANGUAGE =
            "ALTER TABLE guilds ADD COLUMN language VARCHAR(10) DEFAULT 'en'";
    private static final String ALTER_ADD_PREMIUM_EXPIRES =
            "ALTER TABLE guilds ADD COLUMN premium_expires_at BIGINT DEFAULT NULL";

    private static final String SELECT_EXISTS_SQL =
            "SELECT 1 FROM guilds WHERE guild_id = ?";
    private static final String INSERT_GUILD_SQL =
            "INSERT IGNORE INTO guilds (guild_id) VALUES (?)";
    private static final String DELETE_GUILD_SQL =
            "DELETE FROM guilds WHERE guild_id = ?";

    private static final String SELECT_BANNED_SQL =
            "SELECT guild_id FROM guilds WHERE banned = TRUE";
    private static final String UPDATE_BANNED_SQL =
            "UPDATE guilds SET banned = TRUE WHERE guild_id = ?";

    private static final String SELECT_LANGUAGE_SQL =
            "SELECT language FROM guilds WHERE guild_id = ?";
    private static final String UPDATE_LANGUAGE_SQL =
            "UPDATE guilds SET language = ? WHERE guild_id = ?";

    private static final String SELECT_PREMIUM_SQL =
            "SELECT premium, premium_expires_at FROM guilds WHERE guild_id = ?";
    private static final String SELECT_PREMIUM_EXPIRES_SQL =
            "SELECT premium_expires_at FROM guilds WHERE guild_id = ?";
    private static final String UPDATE_PREMIUM_SQL =
            "UPDATE guilds SET premium = ?, premium_expires_at = NULL WHERE guild_id = ?";
    private static final String START_TRIAL_SQL =
            "UPDATE guilds SET premium = TRUE, premium_expires_at = ? WHERE guild_id = ?";
    private static final String EXPIRE_TRIALS_SQL =
            "UPDATE guilds SET premium = FALSE, premium_expires_at = NULL " +
                    "WHERE premium = TRUE AND premium_expires_at IS NOT NULL AND premium_expires_at > 0 AND premium_expires_at <= ?";

    private final Connection connection;

    public GuildRepository(Connection connection) {
        this.connection = connection;
    }

    public void createTable() {
        try (Statement stmt = connection.createStatement()) {
            stmt.execute(CREATE_TABLE_SQL);
        } catch (SQLException e) {
            LOGGER.log(Level.SEVERE, "Error creating guilds table", e);
        }
        executeOptionalAlter(ALTER_ADD_LANGUAGE);
        executeOptionalAlter(ALTER_ADD_PREMIUM_EXPIRES);
    }

    public boolean exists(String guildId) {
        try (PreparedStatement stmt = connection.prepareStatement(SELECT_EXISTS_SQL)) {
            stmt.setString(1, guildId);
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            LOGGER.log(Level.SEVERE, "Error checking if guild exists: " + guildId, e);
            return false;
        }
    }

    public void insert(String guildId) throws SQLException {
        try (PreparedStatement stmt = connection.prepareStatement(INSERT_GUILD_SQL)) {
            stmt.setString(1, guildId);
            stmt.executeUpdate();
        } catch (SQLException e) {
            LOGGER.log(Level.SEVERE, "Error adding guild: " + guildId, e);
            throw e;
        }
    }

    public void delete(String guildId) {
        try (PreparedStatement stmt = connection.prepareStatement(DELETE_GUILD_SQL)) {
            stmt.setString(1, guildId);
            stmt.executeUpdate();
        } catch (SQLException e) {
            LOGGER.log(Level.SEVERE, "Error removing guild: " + guildId, e);
        }
    }

    public Set<String> findBannedGuildIds() {
        Set<String> ids = new HashSet<>();
        try (PreparedStatement stmt = connection.prepareStatement(SELECT_BANNED_SQL);
             ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) {
                ids.add(rs.getString("guild_id"));
            }
        } catch (SQLException e) {
            LOGGER.log(Level.SEVERE, "Error querying banned guilds", e);
        }
        return ids;
    }

    public void setBanned(String guildId, boolean banned) {
        if (!banned) {
            return;
        }
        try (PreparedStatement stmt = connection.prepareStatement(UPDATE_BANNED_SQL)) {
            stmt.setString(1, guildId);
            stmt.executeUpdate();
        } catch (SQLException e) {
            LOGGER.log(Level.SEVERE, "Error banning guild: " + guildId, e);
        }
    }

    public String findLanguage(String guildId) {
        try (PreparedStatement stmt = connection.prepareStatement(SELECT_LANGUAGE_SQL)) {
            stmt.setString(1, guildId);
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    return rs.getString("language");
                }
            }
        } catch (SQLException e) {
            LOGGER.log(Level.SEVERE, "Error getting guild language for guild: " + guildId, e);
        }
        return null;
    }

    public void updateLanguage(String guildId, String language) {
        try (PreparedStatement stmt = connection.prepareStatement(UPDATE_LANGUAGE_SQL)) {
            stmt.setString(1, language);
            stmt.setString(2, guildId);
            stmt.executeUpdate();
        } catch (SQLException e) {
            LOGGER.log(Level.SEVERE, "Error updating guild language for guild: " + guildId, e);
        }
    }

    public PremiumRecord findPremium(String guildId) {
        try (PreparedStatement stmt = connection.prepareStatement(SELECT_PREMIUM_SQL)) {
            stmt.setString(1, guildId);
            try (ResultSet rs = stmt.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                boolean premium = rs.getBoolean("premium");
                long expiresAt = rs.getLong("premium_expires_at");
                boolean hasExpiry = !rs.wasNull();
                return new PremiumRecord(premium, hasExpiry ? expiresAt : null);
            }
        } catch (SQLException e) {
            LOGGER.log(Level.SEVERE, "Error checking premium status for guild: " + guildId, e);
            return null;
        }
    }

    public Long findPremiumExpiry(String guildId) {
        try (PreparedStatement stmt = connection.prepareStatement(SELECT_PREMIUM_EXPIRES_SQL)) {
            stmt.setString(1, guildId);
            try (ResultSet rs = stmt.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                long value = rs.getLong("premium_expires_at");
                if (!rs.wasNull() && value > 0) {
                    return value;
                }
                return null;
            }
        } catch (SQLException e) {
            LOGGER.log(Level.SEVERE, "Error reading premium expiry for guild: " + guildId, e);
            return null;
        }
    }

    public void updatePremium(String guildId, boolean premium) {
        try (PreparedStatement stmt = connection.prepareStatement(UPDATE_PREMIUM_SQL)) {
            stmt.setBoolean(1, premium);
            stmt.setString(2, guildId);
            stmt.executeUpdate();
        } catch (SQLException e) {
            LOGGER.log(Level.SEVERE, "Error updating premium for guild: " + guildId, e);
        }
    }

    public void startTrial(String guildId, long expiresAt) {
        try (PreparedStatement stmt = connection.prepareStatement(START_TRIAL_SQL)) {
            stmt.setLong(1, expiresAt);
            stmt.setString(2, guildId);
            stmt.executeUpdate();
        } catch (SQLException e) {
            LOGGER.log(Level.SEVERE, "Error starting premium trial for guild: " + guildId, e);
        }
    }

    public int expireTrials(long nowEpochMillis) {
        try (PreparedStatement stmt = connection.prepareStatement(EXPIRE_TRIALS_SQL)) {
            stmt.setLong(1, nowEpochMillis);
            return stmt.executeUpdate();
        } catch (SQLException e) {
            LOGGER.log(Level.SEVERE, "Error expiring premium trials", e);
            return 0;
        }
    }

    public void updateGuildField(String guildId, String columnName, String value) {
        String sql = "UPDATE guilds SET " + columnName + " = ? WHERE guild_id = ?";
        try (PreparedStatement stmt = connection.prepareStatement(sql)) {
            stmt.setString(1, value);
            stmt.setString(2, guildId);
            stmt.executeUpdate();
        } catch (SQLException e) {
            LOGGER.log(Level.SEVERE, "Error updating guild: " + guildId, e);
        }
    }

    private void executeOptionalAlter(String sql) {
        try (Statement stmt = connection.createStatement()) {
            stmt.execute(sql);
        } catch (SQLException ignored) {
            // likely exists
        }
    }

    public static final class PremiumRecord {
        private final boolean premium;
        private final Long expiresAt;

        public PremiumRecord(boolean premium, Long expiresAt) {
            this.premium = premium;
            this.expiresAt = expiresAt;
        }

        public boolean premium() {
            return premium;
        }

        public Long expiresAt() {
            return expiresAt;
        }
    }
}
