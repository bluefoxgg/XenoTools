package com.bluefoxhost.services.db;

import com.bluefoxhost.models.GuildMessageConfig;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.logging.Level;
import java.util.logging.Logger;

public class GuildMessageConfigRepository {
    private static final Logger LOGGER = Logger.getLogger(GuildMessageConfigRepository.class.getName());

    private static final String CREATE_TABLE_SQL =
            "CREATE TABLE IF NOT EXISTS guild_message_configs (" +
                    "guild_id VARCHAR(255) NOT NULL," +
                    "type VARCHAR(20) NOT NULL," +
                    "enabled BOOLEAN DEFAULT FALSE," +
                    "channel_id VARCHAR(255) DEFAULT NULL," +
                    "title VARCHAR(256) DEFAULT NULL," +
                    "description TEXT DEFAULT NULL," +
                    "color VARCHAR(16) DEFAULT NULL," +
                    "thumbnail_url TEXT DEFAULT NULL," +
                    "image_url TEXT DEFAULT NULL," +
                    "footer VARCHAR(2048) DEFAULT NULL," +
                    "PRIMARY KEY (guild_id, type)" +
                    ")";

    private static final String SELECT_SQL =
            "SELECT guild_id, type, enabled, channel_id, title, description, color, thumbnail_url, image_url, footer " +
                    "FROM guild_message_configs WHERE guild_id = ? AND type = ?";

    private static final String UPSERT_SQL =
            "INSERT INTO guild_message_configs " +
                    "(guild_id, type, enabled, channel_id, title, description, color, thumbnail_url, image_url, footer) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?) " +
                    "ON DUPLICATE KEY UPDATE " +
                    "enabled = VALUES(enabled), " +
                    "channel_id = VALUES(channel_id), " +
                    "title = VALUES(title), " +
                    "description = VALUES(description), " +
                    "color = VALUES(color), " +
                    "thumbnail_url = VALUES(thumbnail_url), " +
                    "image_url = VALUES(image_url), " +
                    "footer = VALUES(footer)";

    private static final String DISABLE_SQL =
            "INSERT INTO guild_message_configs (guild_id, type, enabled) VALUES (?, ?, FALSE) " +
                    "ON DUPLICATE KEY UPDATE enabled = FALSE";

    private final Connection connection;

    public GuildMessageConfigRepository(Connection connection) {
        this.connection = connection;
    }

    public void createTable() {
        try (Statement stmt = connection.createStatement()) {
            stmt.execute(CREATE_TABLE_SQL);
        } catch (SQLException e) {
            LOGGER.log(Level.SEVERE, "Error creating guild message config table", e);
        }
    }

    public GuildMessageConfig find(String guildId, String type) {
        try (PreparedStatement stmt = connection.prepareStatement(SELECT_SQL)) {
            stmt.setString(1, guildId);
            stmt.setString(2, type);
            try (ResultSet rs = stmt.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                return new GuildMessageConfig(
                        rs.getString("guild_id"),
                        rs.getString("type"),
                        rs.getBoolean("enabled"),
                        rs.getString("channel_id"),
                        rs.getString("title"),
                        rs.getString("description"),
                        rs.getString("color"),
                        rs.getString("thumbnail_url"),
                        rs.getString("image_url"),
                        rs.getString("footer")
                );
            }
        } catch (SQLException e) {
            LOGGER.log(Level.SEVERE, "Error loading guild message config: " + guildId + " / " + type, e);
            return null;
        }
    }

    public void upsert(GuildMessageConfig config) {
        try (PreparedStatement stmt = connection.prepareStatement(UPSERT_SQL)) {
            stmt.setString(1, config.getGuildId());
            stmt.setString(2, config.getType());
            stmt.setBoolean(3, config.isEnabled());
            stmt.setString(4, config.getChannelId());
            stmt.setString(5, config.getTitle());
            stmt.setString(6, config.getDescription());
            stmt.setString(7, config.getColor());
            stmt.setString(8, config.getThumbnailUrl());
            stmt.setString(9, config.getImageUrl());
            stmt.setString(10, config.getFooter());
            stmt.executeUpdate();
        } catch (SQLException e) {
            LOGGER.log(Level.SEVERE, "Error saving guild message config: " + config.getGuildId() + " / " + config.getType(), e);
        }
    }

    public void disable(String guildId, String type) {
        try (PreparedStatement stmt = connection.prepareStatement(DISABLE_SQL)) {
            stmt.setString(1, guildId);
            stmt.setString(2, type);
            stmt.executeUpdate();
        } catch (SQLException e) {
            LOGGER.log(Level.SEVERE, "Error disabling guild message config: " + guildId + " / " + type, e);
        }
    }
}
