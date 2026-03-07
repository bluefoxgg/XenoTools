package com.bluefoxhost.handlers;

import com.bluefoxhost.models.Counter;
import com.bluefoxhost.util.I18n;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.VoiceChannel;

import java.sql.*;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

public class DatabaseHandler {
    private static DatabaseHandler INSTANCE;
    private final Connection connection;
    private final HashMap<String, Boolean> bannedGuilds = new HashMap<>();

    public DatabaseHandler(String url, String username, String password) throws SQLException, ClassNotFoundException {
        Class.forName("com.mysql.cj.jdbc.Driver");
        this.connection = DriverManager.getConnection(url, username, password);
        System.out.println("Connected to MySQL database");
    }

    public static DatabaseHandler getInstance() {
        return INSTANCE;
    }

    public static void initialize(String url, String username, String password) throws SQLException, ClassNotFoundException {
        INSTANCE = new DatabaseHandler(url, username, password);
    }

    public void createGuildsTable() {
        try {
            String sql = "CREATE TABLE IF NOT EXISTS guilds (" +
                    "guild_id VARCHAR(255) NOT NULL PRIMARY KEY," +
                    "premium BOOLEAN DEFAULT FALSE," +
                    "disabled_commands TEXT," +
                    "banned BOOLEAN DEFAULT FALSE," +
                    "language VARCHAR(10) DEFAULT 'en'" +
                    ")";
            Statement stmt = connection.createStatement();
            stmt.execute(sql);
            try {
                stmt.execute("ALTER TABLE guilds ADD COLUMN language VARCHAR(10) DEFAULT 'en'");
            } catch (SQLException ignored) {
                // Column likely already exists.
            }
        } catch (SQLException e) {
            System.err.println("Error creating guilds table: " + e.getMessage());
            e.printStackTrace();
        }
    }

    public void createCountersTable() {
        try {
            String sql = "CREATE TABLE IF NOT EXISTS counters (" +
                    "id BIGINT AUTO_INCREMENT PRIMARY KEY," +
                    "guild_id VARCHAR(255) NOT NULL," +
                    "type VARCHAR(255) NOT NULL," +
                    "channel_id VARCHAR(255) NOT NULL," +
                    "FOREIGN KEY (guild_id) REFERENCES guilds(guild_id)" +
                    ")";
            Statement stmt = connection.createStatement();
            stmt.execute(sql);
        } catch (SQLException e) {
            System.err.println("Error creating counters table: " + e.getMessage());
            e.printStackTrace();
        }
    }

    public void createCounter(Guild guild, String type, VoiceChannel channel) {
        try {
            PreparedStatement stmt = connection.prepareStatement("INSERT INTO counters (guild_id, type, channel_id) VALUES (?, ?, ?)");
            stmt.setString(1, guild.getId());
            stmt.setString(2, type);
            stmt.setString(3, channel.getId());
            stmt.executeUpdate();
        } catch (SQLException e) {
            System.err.println("Error creating counter: " + e.getMessage());
            e.printStackTrace();
        }
    }

    public void removeCounter(Guild guild, VoiceChannel channel) {
        try {
            PreparedStatement stmt = connection.prepareStatement("DELETE FROM counters WHERE guild_id = ? AND channel_id = ?");
            stmt.setString(1, guild.getId());
            stmt.setString(2, channel.getId());
            stmt.executeUpdate();
        } catch (SQLException e) {
            System.err.println("Error removing counter: " + e.getMessage());
            e.printStackTrace();
        }
    }

    public void removeCounter(Guild guild, String channelId) {
        try {
            PreparedStatement stmt = connection.prepareStatement("DELETE FROM counters WHERE guild_id = ? AND channel_id = ?");
            stmt.setString(1, guild.getId());
            stmt.setString(2, channelId);
            stmt.executeUpdate();
        } catch (SQLException e) {
            System.err.println("Error removing counter: " + e.getMessage());
            e.printStackTrace();
        }
    }

    public Counter getCounter(VoiceChannel channel) {
        Counter counter = null;
        try {
            PreparedStatement stmt = connection.prepareStatement("SELECT type, channel_id, guild_id FROM counters WHERE channel_id = ?");
            stmt.setString(1, channel.getId());
            ResultSet rs = stmt.executeQuery();
            if (rs.next()) {
                counter = new Counter(rs.getString("type"), rs.getString("channel_id"), rs.getString("guild_id"));
            }
        } catch (SQLException e) {
            System.err.println("Error getting counter: " + e.getMessage());
            e.printStackTrace();
        }
        return counter;
    }

    public List<Counter> getCounters(Guild guild) {
        List<Counter> counters = new ArrayList<>();
        try {
            PreparedStatement stmt = connection.prepareStatement("SELECT type, channel_id, guild_id FROM counters WHERE guild_id = ?");
            stmt.setString(1, guild.getId());
            ResultSet rs = stmt.executeQuery();
            while (rs.next()) {
                counters.add(new Counter(rs.getString("type"), rs.getString("channel_id"), rs.getString("guild_id")));
            }
        } catch (SQLException e) {
            System.err.println("Error getting counters: " + e.getMessage());
            e.printStackTrace();
        }
        return counters;
    }

    public List<Counter> getCounters() {
        List<Counter> counters = new ArrayList<>();
        try {
            PreparedStatement stmt = connection.prepareStatement("SELECT guild_id, type, channel_id FROM counters");
            ResultSet rs = stmt.executeQuery();
            while (rs.next()) {
                counters.add(new Counter(rs.getString("type"), rs.getString("channel_id"), rs.getString("guild_id")));
            }
        } catch (SQLException e) {
            System.err.println("Error getting counters: " + e.getMessage());
            e.printStackTrace();
        }
        return counters;
    }

    public HashMap<String, Boolean> getBannedGuilds() {
        return bannedGuilds;
    }

    public void cacheBannedGuilds() {
        try {
            PreparedStatement stmt = connection.prepareStatement("SELECT guild_id FROM guilds WHERE banned = TRUE");
            ResultSet rs = stmt.executeQuery();
            while (rs.next()) {
                bannedGuilds.put(rs.getString("guild_id"), true);
            }
        } catch (SQLException e) {
            System.err.println("Error caching banned guilds: " + e.getMessage());
            e.printStackTrace();
        }
    }

    public boolean isGuildBanned(Guild guild) {
        return bannedGuilds.containsKey(guild.getId());
    }

    public boolean isGuildPremium(Guild guild) {
        try {
            PreparedStatement stmt = connection.prepareStatement("SELECT premium FROM guilds WHERE guild_id = ?");
            stmt.setString(1, guild.getId());
            ResultSet rs = stmt.executeQuery();
            if (rs.next()) {
                return rs.getBoolean("premium");
            }
        } catch (SQLException e) {
            System.err.println("Error checking premium status for guild: " + guild.getId());
            e.printStackTrace();
        }
        return false;
    }


    public void banGuild(Guild guild) {
        try {
            PreparedStatement stmt = connection.prepareStatement("UPDATE guilds SET banned = TRUE WHERE guild_id = ?");
            stmt.setString(1, guild.getId());
            stmt.executeUpdate();
            bannedGuilds.put(guild.getId(), true);
        } catch (SQLException e) {
            System.err.println("Error banning guild: " + guild.getId());
            e.printStackTrace();
        }
    }

    public boolean guildExists(Guild guild) {
        try {
            PreparedStatement stmt = connection.prepareStatement("SELECT * FROM guilds WHERE guild_id = ?");
            stmt.setString(1, guild.getId());
            ResultSet rs = stmt.executeQuery();
            return rs.next();
        } catch (SQLException e) {
            System.err.println("Error checking if guild exists: " + guild.getId());
            e.printStackTrace();
        }
        return false;
    }

    public void addGuild(String guildId) throws SQLException {
        try {
            PreparedStatement stmt = connection.prepareStatement("INSERT INTO guilds (guild_id) VALUES (?)");
            stmt.setString(1, guildId);
            stmt.executeUpdate();
        } catch (SQLException e) {
            System.err.println("Error adding guild: " + guildId);
            e.printStackTrace();
        }
    }

    public void removeGuild(Guild guild) {
        try {
            PreparedStatement stmt = connection.prepareStatement("DELETE FROM guilds WHERE guild_id = ?");
            stmt.setString(1, guild.getId());
            stmt.executeUpdate();
        } catch (SQLException e) {
            System.err.println("Error removing guild: " + guild.getId());
            e.printStackTrace();
        }
    }

    public void updateGuild(Guild guild, GuildColumns column, String value) {
        try {
            PreparedStatement stmt = connection.prepareStatement("UPDATE guilds SET " + column.name().toLowerCase() + " = ? WHERE guild_id = ?");
            stmt.setString(1, value);
            stmt.setString(2, guild.getId());
            stmt.executeUpdate();
        } catch (SQLException e) {
            System.err.println("Error updating guild: " + guild.getId());
            e.printStackTrace();
        }
    }

    public enum GuildColumns {
        GUILD_ID,
        PREMIUM,
        DISABLED_COMMANDS,
        BANNED,
        LANGUAGE
    }

    public String getGuildLanguage(Guild guild) {
        try {
            PreparedStatement stmt = connection.prepareStatement("SELECT language FROM guilds WHERE guild_id = ?");
            stmt.setString(1, guild.getId());
            ResultSet rs = stmt.executeQuery();
            if (rs.next()) {
                return I18n.normalizeLanguage(rs.getString("language"));
            }
        } catch (SQLException e) {
            System.err.println("Error getting guild language for guild: " + guild.getId());
            e.printStackTrace();
        }
        return I18n.DEFAULT_LANGUAGE;
    }

    public void setGuildLanguage(Guild guild, String language) {
        String normalizedLanguage = I18n.normalizeLanguage(language);
        try {
            PreparedStatement stmt = connection.prepareStatement("UPDATE guilds SET language = ? WHERE guild_id = ?");
            stmt.setString(1, normalizedLanguage);
            stmt.setString(2, guild.getId());
            stmt.executeUpdate();
        } catch (SQLException e) {
            System.err.println("Error updating guild language for guild: " + guild.getId());
            e.printStackTrace();
        }
    }

}
