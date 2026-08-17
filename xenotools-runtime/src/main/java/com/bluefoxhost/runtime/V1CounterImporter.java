package com.bluefoxhost.runtime;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Set;

public final class V1CounterImporter {
    private static final Set<String> TYPES = Set.of(
            "members", "roles", "channels", "text_channels", "voice_channels",
            "boosts", "uptime", "bans", "server_age"
    );
    private static final Set<String> CHANNEL_KINDS = Set.of(
            "voice", "text", "category", "announcement", "stage"
    );
    private static final Set<String> GOAL_TYPES = Set.of("members", "boosts");

    private final Connection destination;

    public V1CounterImporter(Connection destination) {
        this.destination = destination;
    }

    public ImportResult importFrom(String mysqlUrl, String username, String password) throws SQLException {
        int imported = 0;
        int duplicates = 0;
        int skipped = 0;
        int goalsImported = 0;
        int goalsDuplicates = 0;

        boolean originalAutoCommit = destination.getAutoCommit();
        destination.setAutoCommit(false);
        try (Connection source = DriverManager.getConnection(mysqlUrl, username, password);
             PreparedStatement counterRead = source.prepareStatement(
                     "SELECT guild_id, channel_id, type, channel_kind FROM counters");
             PreparedStatement counterWrite = destination.prepareStatement("""
                     INSERT OR IGNORE INTO counters
                     (guild_id, channel_id, type, channel_kind, created_at)
                     VALUES (?, ?, ?, ?, ?)
                     """);
             PreparedStatement goalRead = source.prepareStatement(
                     "SELECT guild_id, type, target FROM counter_goals");
             PreparedStatement goalWrite = destination.prepareStatement("""
                     INSERT OR IGNORE INTO counter_goals(guild_id, type, target)
                     VALUES (?, ?, ?)
                     """)) {
            try (ResultSet rows = counterRead.executeQuery()) {
                while (rows.next()) {
                    String guildId = rows.getString("guild_id");
                    String channelId = rows.getString("channel_id");
                    String type = rows.getString("type");
                    String channelKind = rows.getString("channel_kind");
                    if (blank(guildId) || blank(channelId) || !TYPES.contains(type) || !CHANNEL_KINDS.contains(channelKind)) {
                        skipped++;
                        continue;
                    }
                    counterWrite.setString(1, guildId);
                    counterWrite.setString(2, channelId);
                    counterWrite.setString(3, type);
                    counterWrite.setString(4, channelKind);
                    counterWrite.setLong(5, System.currentTimeMillis());
                    if (counterWrite.executeUpdate() == 1) imported++; else duplicates++;
                }
            }

            try (ResultSet rows = goalRead.executeQuery()) {
                while (rows.next()) {
                    String guildId = rows.getString("guild_id");
                    String type = rows.getString("type");
                    int target = rows.getInt("target");
                    if (blank(guildId) || !GOAL_TYPES.contains(type) || target < 1) {
                        skipped++;
                        continue;
                    }
                    goalWrite.setString(1, guildId);
                    goalWrite.setString(2, type);
                    goalWrite.setInt(3, target);
                    if (goalWrite.executeUpdate() == 1) goalsImported++; else goalsDuplicates++;
                }
            }
            destination.commit();
            return new ImportResult(imported, duplicates, skipped, goalsImported, goalsDuplicates);
        } catch (SQLException exception) {
            destination.rollback();
            throw exception;
        } finally {
            destination.setAutoCommit(originalAutoCommit);
        }
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    public record ImportResult(
            int countersImported,
            int counterDuplicates,
            int skipped,
            int goalsImported,
            int goalDuplicates
    ) {
    }
}
