package com.bluefoxhost.services;

import com.bluefoxhost.models.Counter;
import com.bluefoxhost.models.CounterUpdateJob;
import com.bluefoxhost.models.Reminder;
import com.bluefoxhost.services.db.CounterRepository;
import com.bluefoxhost.services.db.CounterUpdateQueueRepository;
import com.bluefoxhost.services.db.GuildRepository;
import com.bluefoxhost.services.db.ReminderRepository;
import com.bluefoxhost.util.I18n;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.channel.middleman.GuildChannel;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;

public class DatabaseService {
    private static final Logger LOGGER = Logger.getLogger(DatabaseService.class.getName());

    private final Connection connection;
    private final GuildRepository guildRepository;
    private final CounterRepository counterRepository;
    private final CounterUpdateQueueRepository counterUpdateQueueRepository;
    private final ReminderRepository reminderRepository;
    private final Map<String, Boolean> bannedGuilds = new ConcurrentHashMap<>();

    public DatabaseService(String url, String username, String password) throws SQLException, ClassNotFoundException {
        Class.forName("com.mysql.cj.jdbc.Driver");
        this.connection = DriverManager.getConnection(url, username, password);
        this.guildRepository = new GuildRepository(connection);
        this.counterRepository = new CounterRepository(connection);
        this.counterUpdateQueueRepository = new CounterUpdateQueueRepository(connection);
        this.reminderRepository = new ReminderRepository(connection);
        LOGGER.info("Connected to MySQL database");
    }

    public void createGuildsTable() {
        guildRepository.createTable();
    }

    public void createCountersTable() {
        counterRepository.createTable();
    }

    public void createCounterUpdateQueueTable() {
        counterUpdateQueueRepository.createTable();
    }

    public void createRemindersTable() {
        reminderRepository.createTable();
    }

    public void createRuntimeWorkersTable() {
        String sql = "CREATE TABLE IF NOT EXISTS bot_runtime_workers (" +
                "worker_id VARCHAR(150) NOT NULL PRIMARY KEY," +
                "cluster_id VARCHAR(100) NOT NULL," +
                "shard_ids VARCHAR(255) NOT NULL," +
                "shard_total INT NOT NULL," +
                "app_version VARCHAR(64) NOT NULL," +
                "started_at BIGINT NOT NULL," +
                "last_heartbeat_at BIGINT NOT NULL," +
                "heap_max_mb BIGINT NOT NULL DEFAULT 0," +
                "heap_total_mb BIGINT NOT NULL DEFAULT 0" +
                ")";
        try (Statement stmt = connection.createStatement()) {
            stmt.execute(sql);
        } catch (SQLException e) {
            LOGGER.severe("Error creating bot_runtime_workers table | " + e.getMessage());
        }
    }

    public void createCounter(Guild guild, String type, GuildChannel channel, String channelKind) {
        if (guild == null || channel == null || type == null) {
            return;
        }
        counterRepository.insert(guild.getId(), type, channel.getId(), channelKind);
    }

    public void removeCounter(Guild guild, GuildChannel channel) {
        if (guild == null || channel == null) {
            return;
        }
        removeCounter(guild, channel.getId());
    }

    public void removeCounter(Guild guild, String channelId) {
        if (guild == null || channelId == null) {
            return;
        }
        counterRepository.delete(guild.getId(), channelId);
    }

    public Counter getCounter(String channelId) {
        if (channelId == null) {
            return null;
        }
        return counterRepository.findByChannelId(channelId);
    }

    public List<Counter> getCounters(Guild guild) {
        if (guild == null) {
            return java.util.Collections.emptyList();
        }
        return counterRepository.findByGuildId(guild.getId());
    }

    public List<Counter> getCounters() {
        return counterRepository.findAll();
    }

    public Integer getCounterGoal(Guild guild, String type) {
        if (guild == null || type == null) {
            return null;
        }
        return counterRepository.findGoal(guild.getId(), type);
    }

    public Map<String, Integer> getCounterGoals(Guild guild) {
        if (guild == null) {
            return java.util.Collections.emptyMap();
        }
        return counterRepository.findGoals(guild.getId());
    }

    public void setCounterGoal(Guild guild, String type, int target) {
        if (guild == null || type == null || target < 1) {
            return;
        }
        counterRepository.upsertGoal(guild.getId(), type, target);
    }

    public void clearCounterGoal(Guild guild, String type) {
        if (guild == null || type == null) {
            return;
        }
        counterRepository.deleteGoal(guild.getId(), type);
    }

    public void enqueueCounterUpdateJob(
            String channelId,
            String guildId,
            String desiredName,
            int priority,
            int attempts,
            long nextAttemptAt
    ) {
        if (channelId == null || guildId == null || desiredName == null) {
            return;
        }
        counterUpdateQueueRepository.upsertJob(
                channelId,
                guildId,
                desiredName,
                priority,
                attempts,
                nextAttemptAt,
                System.currentTimeMillis()
        );
    }

    public void removeCounterUpdateJobByChannel(String channelId) {
        if (channelId == null) {
            return;
        }
        counterUpdateQueueRepository.deleteByChannel(channelId);
    }

    public java.util.List<CounterUpdateJob> claimCounterUpdateJobs(String workerId, long now, long lockUntil, int limit) {
        if (workerId == null || limit < 1) {
            return java.util.Collections.emptyList();
        }
        return counterUpdateQueueRepository.claimReadyJobs(workerId, now, lockUntil, limit);
    }

    public void completeCounterUpdateJob(long jobId) {
        if (jobId <= 0L) {
            return;
        }
        counterUpdateQueueRepository.markCompleted(jobId);
    }

    public void requeueCounterUpdateJob(long jobId, int attempts, long nextAttemptAt, String lastError) {
        if (jobId <= 0L) {
            return;
        }
        counterUpdateQueueRepository.requeue(jobId, attempts, nextAttemptAt, lastError, System.currentTimeMillis());
    }

    public void pruneStaleCounterUpdateClaims() {
        counterUpdateQueueRepository.pruneStaleClaims(System.currentTimeMillis());
    }

    public int pendingCounterUpdateJobCount() {
        return counterUpdateQueueRepository.pendingCount();
    }

    public int processingCounterUpdateJobCount() {
        return counterUpdateQueueRepository.processingCount();
    }

    public boolean tryAcquireDistributedLock(String lockName, int timeoutSeconds) {
        if (lockName == null || lockName.trim().isEmpty()) {
            return false;
        }
        int timeout = Math.max(0, timeoutSeconds);
        try (PreparedStatement stmt = connection.prepareStatement("SELECT GET_LOCK(?, ?)")) {
            stmt.setString(1, lockName);
            stmt.setInt(2, timeout);
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt(1) == 1;
                }
            }
        } catch (SQLException e) {
            LOGGER.severe("Error acquiring lock: " + lockName + " | " + e.getMessage());
        }
        return false;
    }

    public void releaseDistributedLock(String lockName) {
        if (lockName == null || lockName.trim().isEmpty()) {
            return;
        }
        try (PreparedStatement stmt = connection.prepareStatement("SELECT RELEASE_LOCK(?)")) {
            stmt.setString(1, lockName);
            stmt.executeQuery();
        } catch (SQLException e) {
            LOGGER.severe("Error releasing lock: " + lockName + " | " + e.getMessage());
        }
    }

    public void heartbeatRuntimeWorker(
            String workerId,
            String clusterId,
            String shardIds,
            int shardTotal,
            String appVersion,
            long startedAt,
            long heartbeatAt,
            long heapMaxMb,
            long heapTotalMb
    ) {
        String sql = "INSERT INTO bot_runtime_workers (" +
                "worker_id, cluster_id, shard_ids, shard_total, app_version, started_at, last_heartbeat_at, heap_max_mb, heap_total_mb" +
                ") VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?) " +
                "ON DUPLICATE KEY UPDATE " +
                "cluster_id = VALUES(cluster_id), " +
                "shard_ids = VALUES(shard_ids), " +
                "shard_total = VALUES(shard_total), " +
                "app_version = VALUES(app_version), " +
                "started_at = VALUES(started_at), " +
                "last_heartbeat_at = VALUES(last_heartbeat_at), " +
                "heap_max_mb = VALUES(heap_max_mb), " +
                "heap_total_mb = VALUES(heap_total_mb)";
        try (PreparedStatement stmt = connection.prepareStatement(sql)) {
            stmt.setString(1, workerId);
            stmt.setString(2, clusterId);
            stmt.setString(3, shardIds);
            stmt.setInt(4, Math.max(1, shardTotal));
            stmt.setString(5, appVersion == null ? "unknown" : appVersion);
            stmt.setLong(6, startedAt);
            stmt.setLong(7, heartbeatAt);
            stmt.setLong(8, Math.max(0L, heapMaxMb));
            stmt.setLong(9, Math.max(0L, heapTotalMb));
            stmt.executeUpdate();
        } catch (SQLException e) {
            LOGGER.severe("Error writing runtime heartbeat for worker " + workerId + " | " + e.getMessage());
        }
    }

    public long createReminder(String userId, String guildId, String channelId, String message, long triggerAt, String language) {
        if (userId == null || channelId == null || message == null || language == null || triggerAt <= 0L) {
            return 0L;
        }
        return reminderRepository.insert(userId, guildId, channelId, message, triggerAt, language);
    }

    public boolean deleteReminder(long reminderId) {
        if (reminderId <= 0L) {
            return false;
        }
        return reminderRepository.deleteById(reminderId);
    }

    public boolean deleteReminderForUser(long reminderId, String userId) {
        if (reminderId <= 0L || userId == null) {
            return false;
        }
        return reminderRepository.deleteByIdAndUser(reminderId, userId);
    }

    public List<Reminder> getUserReminders(String userId) {
        if (userId == null) {
            return java.util.Collections.emptyList();
        }
        return reminderRepository.findByUser(userId);
    }

    public List<Reminder> getReminders() {
        return reminderRepository.findAll();
    }

    public List<Reminder> claimDueReminders(String workerId, long now, long lockUntil, int limit) {
        if (workerId == null || workerId.trim().isEmpty() || limit < 1) {
            return java.util.Collections.emptyList();
        }
        return reminderRepository.claimDueReminders(workerId, now, lockUntil, limit);
    }

    public void pruneStaleReminderClaims() {
        reminderRepository.pruneStaleClaims(System.currentTimeMillis());
    }

    public void releaseReminderClaim(long reminderId) {
        if (reminderId <= 0L) {
            return;
        }
        reminderRepository.releaseClaim(reminderId);
    }

    public Map<String, Boolean> getBannedGuilds() {
        return bannedGuilds;
    }

    public void cacheBannedGuilds() {
        bannedGuilds.clear();
        for (String guildId : guildRepository.findBannedGuildIds()) {
            bannedGuilds.put(guildId, true);
        }
    }

    public boolean isGuildBanned(Guild guild) {
        return guild != null && bannedGuilds.containsKey(guild.getId());
    }

    public boolean isGuildBanned(String guildId) {
        return guildId != null && bannedGuilds.containsKey(guildId);
    }

    public boolean isGuildPremium(Guild guild) {
        return guild != null && isGuildPremium(guild.getId());
    }

    public boolean isGuildPremium(String guildId) {
        if (guildId == null) {
            return false;
        }

        GuildRepository.PremiumRecord premiumRecord = guildRepository.findPremium(guildId);
        if (premiumRecord == null) {
            return false;
        }

        if (premiumRecord.premium() && premiumRecord.expiresAt() != null && premiumRecord.expiresAt() <= System.currentTimeMillis()) {
            setGuildPremium(guildId, false);
            return false;
        }

        return premiumRecord.premium();
    }

    public int expirePremiumTrials() {
        return guildRepository.expireTrials(System.currentTimeMillis());
    }

    public void banGuild(Guild guild) {
        if (guild == null) {
            return;
        }

        setGuildBanned(guild.getId(), true);
    }

    public void setGuildBanned(String guildId, boolean banned) {
        if (guildId == null) {
            return;
        }

        ensureGuildRow(guildId);
        guildRepository.setBanned(guildId, banned);
        if (banned) {
            bannedGuilds.put(guildId, true);
        } else {
            bannedGuilds.remove(guildId);
        }
    }

    public boolean guildExists(Guild guild) {
        return guild != null && guildExists(guild.getId());
    }

    public boolean guildExists(String guildId) {
        if (guildId == null) {
            return false;
        }
        return guildRepository.exists(guildId);
    }

    public void addGuild(String guildId) throws SQLException {
        if (guildId == null) {
            return;
        }
        guildRepository.insert(guildId);
    }

    public void removeGuild(Guild guild) {
        if (guild == null) {
            return;
        }

        guildRepository.delete(guild.getId());
        bannedGuilds.remove(guild.getId());
    }

    public void updateGuild(Guild guild, GuildColumns column, String value) {
        if (guild == null || column == null) {
            return;
        }
        guildRepository.updateGuildField(guild.getId(), column.name().toLowerCase(), value);
    }

    public enum GuildColumns {
        GUILD_ID,
        PREMIUM,
        PREMIUM_EXPIRES_AT,
        DISABLED_COMMANDS,
        BANNED,
        LANGUAGE
    }

    public void setGuildPremium(Guild guild, boolean premium) {
        if (guild == null) {
            return;
        }
        setGuildPremium(guild.getId(), premium);
    }

    public void setGuildPremium(String guildId, boolean premium) {
        if (guildId == null) {
            return;
        }
        ensureGuildRow(guildId);
        guildRepository.updatePremium(guildId, premium);
    }

    public long startPremiumTrial(Guild guild, int days) {
        if (guild == null) {
            return 0L;
        }
        return startPremiumTrial(guild.getId(), days);
    }

    public long startPremiumTrial(String guildId, int days) {
        if (guildId == null) {
            return 0L;
        }

        int normalizedDays = Math.max(days, 1);
        long expiresAt = System.currentTimeMillis() + TimeUnit.DAYS.toMillis(normalizedDays);
        ensureGuildRow(guildId);
        guildRepository.startTrial(guildId, expiresAt);
        return expiresAt;
    }

    public Long getPremiumExpiresAt(Guild guild) {
        if (guild == null) {
            return null;
        }
        return getPremiumExpiresAt(guild.getId());
    }

    public Long getPremiumExpiresAt(String guildId) {
        if (guildId == null) {
            return null;
        }
        return guildRepository.findPremiumExpiry(guildId);
    }

    public String getGuildLanguage(Guild guild) {
        if (guild == null) {
            return I18n.DEFAULT_LANGUAGE;
        }

        String language = guildRepository.findLanguage(guild.getId());
        if (language == null) {
            return I18n.DEFAULT_LANGUAGE;
        }
        return I18n.normalizeLanguage(language);
    }

    public String getGuildLanguage(String guildId) {
        if (guildId == null) {
            return I18n.DEFAULT_LANGUAGE;
        }
        String language = guildRepository.findLanguage(guildId);
        if (language == null) {
            return I18n.DEFAULT_LANGUAGE;
        }
        return I18n.normalizeLanguage(language);
    }

    public void setGuildLanguage(Guild guild, String language) {
        if (guild == null) {
            return;
        }
        String normalizedLanguage = I18n.normalizeLanguage(language);
        guildRepository.updateLanguage(guild.getId(), normalizedLanguage);
    }

    private void ensureGuildRow(String guildId) {
        if (guildExists(guildId)) {
            return;
        }
        try {
            addGuild(guildId);
        } catch (SQLException e) {
            LOGGER.severe("Error ensuring guild row exists: " + guildId + " :: " + e.getMessage());
        }
    }
}
