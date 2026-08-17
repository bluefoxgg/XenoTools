package com.bluefoxhost.services;

import com.bluefoxhost.models.Counter;
import com.bluefoxhost.models.CounterUpdateJob;
import com.bluefoxhost.models.GuildMessageConfig;
import com.bluefoxhost.models.LookupCacheEntry;
import com.bluefoxhost.models.BotLog;
import com.bluefoxhost.models.Reminder;
import com.bluefoxhost.models.ScreenshotTarget;
import com.bluefoxhost.models.Watch;
import com.bluefoxhost.services.db.BotLogRepository;
import com.bluefoxhost.services.db.CounterRepository;
import com.bluefoxhost.services.db.CounterUpdateQueueRepository;
import com.bluefoxhost.services.db.GuildMessageConfigRepository;
import com.bluefoxhost.services.db.GuildRepository;
import com.bluefoxhost.services.db.LookupCacheRepository;
import com.bluefoxhost.services.db.ReminderRepository;
import com.bluefoxhost.services.db.ScreenshotTargetRepository;
import com.bluefoxhost.services.db.WatchRepository;
import com.bluefoxhost.util.I18n;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.channel.middleman.GuildChannel;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;

public class DatabaseService {
    private static final Logger LOGGER = Logger.getLogger(DatabaseService.class.getName());

    private final Connection connection;
    private final Connection counterConnection;
    private final GuildRepository guildRepository;
    private final GuildMessageConfigRepository guildMessageConfigRepository;
    private final BotLogRepository botLogRepository;
    private final CounterRepository counterRepository;
    private final CounterUpdateQueueRepository counterUpdateQueueRepository;
    private final ReminderRepository reminderRepository;
    private final LookupCacheRepository lookupCacheRepository;
    private final ScreenshotTargetRepository screenshotTargetRepository;
    private final WatchRepository watchRepository;
    private final Map<String, Boolean> bannedGuilds = new ConcurrentHashMap<>();

    public DatabaseService(String url, String username, String password) throws SQLException, ClassNotFoundException {
        Class.forName("com.mysql.cj.jdbc.Driver");
        this.connection = DriverManager.getConnection(url, username, password);
        this.counterConnection = openCounterConnection(connection);
        this.guildRepository = new GuildRepository(connection);
        this.guildMessageConfigRepository = new GuildMessageConfigRepository(connection);
        this.botLogRepository = new BotLogRepository(connection);
        this.counterRepository = new CounterRepository(counterConnection);
        this.counterUpdateQueueRepository = new CounterUpdateQueueRepository(counterConnection);
        this.reminderRepository = new ReminderRepository(connection);
        this.lookupCacheRepository = new LookupCacheRepository(connection);
        this.screenshotTargetRepository = new ScreenshotTargetRepository(connection);
        this.watchRepository = new WatchRepository(connection);
        LOGGER.info("Connected to MySQL database");
    }

    private static Connection openCounterConnection(Connection fallback) throws SQLException {
        String sqlitePath = System.getProperty("xenotools.sqlite.path", "");
        if (sqlitePath == null || sqlitePath.isBlank()) {
            return fallback;
        }
        Connection sqlite = DriverManager.getConnection("jdbc:sqlite:" + sqlitePath);
        try (java.sql.Statement statement = sqlite.createStatement()) {
            statement.execute("PRAGMA journal_mode = WAL");
            statement.execute("PRAGMA busy_timeout = 5000");
        }
        LOGGER.info("Counter storage connected to SQLite: " + sqlitePath);
        return sqlite;
    }

    public void createGuildsTable() {
        guildRepository.createTable();
    }

    public void createGuildMessageConfigsTable() {
        guildMessageConfigRepository.createTable();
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

    public void createBotLogsTable() {
        botLogRepository.createTable();
    }

    public void createLookupCacheTable() {
        lookupCacheRepository.createTable();
    }

    public void createScreenshotTargetsTable() {
        screenshotTargetRepository.createTable();
    }

    public void createWatchesTable() {
        watchRepository.createTable();
    }

    public LookupCacheEntry getLookupCacheEntry(String cacheType, String cacheKey) {
        if (cacheType == null || cacheKey == null) {
            return null;
        }
        return lookupCacheRepository.findValid(cacheType, cacheKey, System.currentTimeMillis());
    }

    public void setLookupCacheEntry(String cacheType, String cacheKey, String value, long cachedAt, long expiresAt) {
        if (cacheType == null || cacheKey == null || value == null || cachedAt <= 0L || expiresAt <= cachedAt) {
            return;
        }
        lookupCacheRepository.upsert(cacheType, cacheKey, value, cachedAt, expiresAt);
    }

    public int pruneExpiredLookupCacheEntries() {
        return lookupCacheRepository.deleteExpired(System.currentTimeMillis());
    }

    public ScreenshotTarget getScreenshotTarget(String userId, String name) {
        if (userId == null || name == null) {
            return null;
        }
        return screenshotTargetRepository.find(userId, name);
    }

    public List<ScreenshotTarget> getScreenshotTargets(String userId) {
        if (userId == null) {
            return java.util.Collections.emptyList();
        }
        return screenshotTargetRepository.findByUser(userId);
    }

    public int getScreenshotTargetCount(String userId) {
        if (userId == null) {
            return 0;
        }
        return screenshotTargetRepository.countByUser(userId);
    }

    public void setScreenshotTarget(ScreenshotTarget target) {
        if (target == null || target.getUserId() == null || target.getName() == null || target.getUrl() == null) {
            return;
        }
        screenshotTargetRepository.upsert(target);
    }

    public boolean deleteScreenshotTarget(String userId, String name) {
        if (userId == null || name == null) {
            return false;
        }
        return screenshotTargetRepository.delete(userId, name);
    }

    public long createWatch(Watch watch) {
        if (watch == null) {
            return 0L;
        }
        return watchRepository.insert(watch);
    }

    public List<Watch> getGuildWatches(String guildId) {
        if (guildId == null) {
            return java.util.Collections.emptyList();
        }
        return watchRepository.findByGuild(guildId);
    }

    public Watch getWatch(long id) {
        if (id <= 0L) {
            return null;
        }
        return watchRepository.findById(id);
    }

    public List<Watch> getDueWatches(long now, int limit) {
        return watchRepository.findDue(now, Math.max(1, Math.min(50, limit)));
    }

    public void updateWatchResult(long id, String status, String summary, long nextRunAt) {
        if (id <= 0L) {
            return;
        }
        watchRepository.updateResult(id, status, summary, nextRunAt, System.currentTimeMillis());
    }

    public boolean setWatchEnabled(long id, boolean enabled) {
        if (id <= 0L) {
            return false;
        }
        return watchRepository.setEnabled(id, enabled, System.currentTimeMillis());
    }

    public boolean deleteWatch(long id) {
        if (id <= 0L) {
            return false;
        }
        return watchRepository.delete(id);
    }

    public long createBotLog(long createdAt, String level, String logger, String message, String thrown, String context) {
        return botLogRepository.insert(createdAt, level, logger, message, thrown, context);
    }

    public List<BotLog> getRecentBotLogs(List<String> levels, int limit) {
        int normalizedLimit = Math.max(1, Math.min(25, limit));
        return botLogRepository.findRecent(levels, normalizedLimit);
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

    public GuildMessageConfig getGuildMessageConfig(Guild guild, String type) {
        if (guild == null || type == null) {
            return null;
        }
        return guildMessageConfigRepository.find(guild.getId(), type);
    }

    public GuildMessageConfig getGuildMessageConfig(String guildId, String type) {
        if (guildId == null || type == null) {
            return null;
        }
        return guildMessageConfigRepository.find(guildId, type);
    }

    public void setGuildMessageConfig(GuildMessageConfig config) {
        if (config == null || config.getGuildId() == null || config.getType() == null) {
            return;
        }
        guildMessageConfigRepository.upsert(config);
    }

    public void disableGuildMessageConfig(Guild guild, String type) {
        if (guild == null || type == null) {
            return;
        }
        guildMessageConfigRepository.disable(guild.getId(), type);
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

    public int readyCounterUpdateJobCount(long now) {
        return counterUpdateQueueRepository.readyCount(now);
    }

    public Long oldestPendingCounterUpdateNextAttemptAt() {
        return counterUpdateQueueRepository.oldestPendingNextAttemptAt();
    }

    public long createReminder(String userId, String channelId, String message, long triggerAt, String language) {
        if (userId == null || channelId == null || message == null || language == null || triggerAt <= 0L) {
            return 0L;
        }
        return reminderRepository.insert(userId, channelId, message, triggerAt, language);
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
