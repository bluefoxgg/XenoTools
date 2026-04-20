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
                    "channel_id VARCHAR(255) NOT NULL," +
                    "message TEXT NOT NULL," +
                    "trigger_at BIGINT NOT NULL," +
                    "language VARCHAR(10) NOT NULL DEFAULT 'en'" +
                    ")";
    private static final String INSERT_SQL =
            "INSERT INTO reminders (user_id, channel_id, message, trigger_at, language) VALUES (?, ?, ?, ?, ?)";
    private static final String DELETE_BY_ID_SQL =
            "DELETE FROM reminders WHERE id = ?";
    private static final String DELETE_BY_ID_AND_USER_SQL =
            "DELETE FROM reminders WHERE id = ? AND user_id = ?";
    private static final String SELECT_BY_USER_SQL =
            "SELECT id, user_id, channel_id, message, trigger_at, language FROM reminders WHERE user_id = ? ORDER BY trigger_at ASC";
    private static final String SELECT_ALL_SQL =
            "SELECT id, user_id, channel_id, message, trigger_at, language FROM reminders ORDER BY trigger_at ASC";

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
    }

    public long insert(String userId, String channelId, String message, long triggerAt, String language) {
        try (PreparedStatement stmt = connection.prepareStatement(INSERT_SQL, Statement.RETURN_GENERATED_KEYS)) {
            stmt.setString(1, userId);
            stmt.setString(2, channelId);
            stmt.setString(3, message);
            stmt.setLong(4, triggerAt);
            stmt.setString(5, language);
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

    private static Reminder mapReminder(ResultSet rs) throws SQLException {
        return new Reminder(
                rs.getLong("id"),
                rs.getString("user_id"),
                rs.getString("channel_id"),
                rs.getString("message"),
                rs.getLong("trigger_at"),
                rs.getString("language")
        );
    }
}
