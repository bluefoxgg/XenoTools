package com.bluefoxhost.services;

import com.bluefoxhost.models.Counter;
import com.bluefoxhost.models.CounterUpdateJob;
import com.bluefoxhost.util.I18n;
import com.bluefoxhost.util.LogHelper;
import io.github.cdimascio.dotenv.Dotenv;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.channel.middleman.GuildChannel;
import net.dv8tion.jda.api.exceptions.ErrorResponseException;
import net.dv8tion.jda.api.exceptions.RateLimitedException;
import net.dv8tion.jda.api.requests.ErrorResponse;
import net.dv8tion.jda.api.requests.Response;

import java.lang.management.ManagementFactory;
import java.time.OffsetDateTime;
import java.time.Period;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;

public class CounterService {
    private static final Logger LOGGER = LogHelper.getLogger(CounterService.class);
    private final DatabaseService databaseService;
    private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(4);
    private final Map<String, Long> channelCooldownUntil = new ConcurrentHashMap<>();
    private final Map<String, Integer> banCountCache = new ConcurrentHashMap<>();
    private final Map<String, Long> banCountFetchedAt = new ConcurrentHashMap<>();
    private final Map<String, Integer> memberCountCache = new ConcurrentHashMap<>();
    private final Map<String, Long> memberCountFetchedAt = new ConcurrentHashMap<>();

    private final long scanIntervalMs;
    private final long workerTickMs;
    private final int globalRequestsPerSecond;
    private final int globalBurstCapacity;
    private final long channelCooldownMs;
    private final int maxAttempts;
    private final long baseRetryMs;
    private final long maxRetryMs;
    private final int claimBatchSize;
    private final long claimTtlMs;
    private final double minThrottleFactor;
    private final boolean verboseLogs;
    private final long cacheCleanupIntervalMs;
    private final int cooldownMaxEntries;
    private final long banCountCacheTtlMs;
    private final long memberCountCacheTtlMs;
    private final long startedAtMs = System.currentTimeMillis();

    private final String workerId = "counter-worker-" + UUID.randomUUID();

    private JDA jda;
    private double globalTokens;
    private long lastRefillAt = System.currentTimeMillis();
    private volatile double retryPressure = 0.0d;

    // metrics
    private volatile long metricScanned = 0L;
    private volatile long metricEnqueued = 0L;
    private volatile long metricClaimed = 0L;
    private volatile long metricNoop = 0L;
    private volatile long metricApplied = 0L;
    private volatile long metricRetried = 0L;
    private volatile long metricDropped = 0L;

    public CounterService(DatabaseService databaseService) {
        this.databaseService = databaseService;
        Dotenv dotenv = Dotenv.configure().ignoreIfMissing().load();
        this.scanIntervalMs = parseLong(dotenv, "COUNTER_QUEUE_SCAN_MS", TimeUnit.MINUTES.toMillis(15));
        this.workerTickMs = parseLong(dotenv, "COUNTER_QUEUE_WORKER_TICK_MS", 250L);
        this.globalRequestsPerSecond = parseInt(dotenv, "COUNTER_QUEUE_GLOBAL_RPS", 45);
        this.globalBurstCapacity = parseInt(dotenv, "COUNTER_QUEUE_BURST", 45);
        this.channelCooldownMs = parseLong(dotenv, "COUNTER_QUEUE_CHANNEL_COOLDOWN_MS", 5000L);
        this.maxAttempts = parseInt(dotenv, "COUNTER_QUEUE_MAX_ATTEMPTS", 8);
        this.baseRetryMs = parseLong(dotenv, "COUNTER_QUEUE_BASE_RETRY_MS", 2000L);
        this.maxRetryMs = parseLong(dotenv, "COUNTER_QUEUE_MAX_RETRY_MS", 60000L);
        this.claimBatchSize = parseInt(dotenv, "COUNTER_QUEUE_CLAIM_BATCH_SIZE", 25);
        this.claimTtlMs = parseLong(dotenv, "COUNTER_QUEUE_CLAIM_TTL_MS", 30000L);
        this.minThrottleFactor = parseDouble(dotenv, "COUNTER_QUEUE_MIN_THROTTLE_FACTOR", 0.2d);
        this.verboseLogs = parseBoolean(dotenv, "COUNTER_QUEUE_VERBOSE_LOGS", false);
        this.cacheCleanupIntervalMs = parseLong(dotenv, "COUNTER_QUEUE_CACHE_CLEANUP_MS", TimeUnit.MINUTES.toMillis(5));
        this.cooldownMaxEntries = parseInt(dotenv, "COUNTER_QUEUE_COOLDOWN_MAX_ENTRIES", 5000);
        this.banCountCacheTtlMs = parseLong(dotenv, "COUNTER_BAN_CACHE_TTL_MS", TimeUnit.MINUTES.toMillis(30));
        this.memberCountCacheTtlMs = parseLong(dotenv, "COUNTER_MEMBER_CACHE_TTL_MS", TimeUnit.MINUTES.toMillis(2));
        this.globalTokens = Math.max(1, globalBurstCapacity);
    }

    public void initialize(JDA jdaInstance) {
        this.jda = jdaInstance;
        info("Counter queue started"
                + " | worker=" + workerId
                + " | scanMs=" + scanIntervalMs
                + " | tickMs=" + workerTickMs
                + " | rps=" + globalRequestsPerSecond
                + " | burst=" + globalBurstCapacity
                + " | claimBatch=" + claimBatchSize);

        scanCounters(false);
        scheduler.scheduleAtFixedRate(new Runnable() {
            @Override
            public void run() {
                scanCounters(true);
            }
        }, scanIntervalMs, scanIntervalMs, TimeUnit.MILLISECONDS);
        scheduler.scheduleWithFixedDelay(new Runnable() {
            @Override
            public void run() {
                drainQueue();
            }
        }, 500L, workerTickMs, TimeUnit.MILLISECONDS);
        scheduler.scheduleAtFixedRate(new Runnable() {
            @Override
            public void run() {
                pruneStaleClaims();
            }
        }, 15L, 15L, TimeUnit.SECONDS);
        scheduler.scheduleAtFixedRate(new Runnable() {
            @Override
            public void run() {
                cleanupCaches();
            }
        }, cacheCleanupIntervalMs, cacheCleanupIntervalMs, TimeUnit.MILLISECONDS);
    }

    public void refreshNow() {
        scanCounters(false);
    }

    public void refreshGuild(Guild guild) {
        if (guild == null) {
            return;
        }
        invalidateMemberCount(guild);
        long now = System.currentTimeMillis();
        for (Counter counter : databaseService.getCounters(guild)) {
            GuildChannel channel = guild.getGuildChannelById(counter.getChannelId());
            if (channel == null) {
                databaseService.removeCounter(guild, counter.getChannelId());
                databaseService.removeCounterUpdateJobByChannel(counter.getChannelId());
                continue;
            }
            String desiredName = desiredName(guild, counter.getType());
            if (desiredName == null || desiredName.equals(channel.getName())) {
                databaseService.removeCounterUpdateJobByChannel(counter.getChannelId());
                continue;
            }
            databaseService.enqueueCounterUpdateJob(
                    counter.getChannelId(),
                    counter.getGuildId(),
                    desiredName,
                    10,
                    0,
                    now
            );
            metricEnqueued++;
        }
    }

    public void refreshMemberCounters(Guild guild) {
        if (guild == null) {
            return;
        }
        invalidateMemberCount(guild);
        scheduler.schedule(new Runnable() {
            @Override
            public void run() {
                invalidateMemberCount(guild);
                enqueueGuildCounters(guild, "members", 10, 0L);
            }
        }, 2L, TimeUnit.SECONDS);
    }

    private void invalidateMemberCount(Guild guild) {
        String guildId = guild.getId();
        memberCountFetchedAt.remove(guildId);
        memberCountCache.remove(guildId);
    }

    public QueueStatus queueStatus() {
        long now = System.currentTimeMillis();
        Long oldestPendingNextAttemptAt = databaseService.oldestPendingCounterUpdateNextAttemptAt();
        return new QueueStatus(
                databaseService.pendingCounterUpdateJobCount(),
                databaseService.processingCounterUpdateJobCount(),
                databaseService.readyCounterUpdateJobCount(now),
                oldestPendingNextAttemptAt == null ? 0L : oldestPendingNextAttemptAt,
                metricScanned,
                metricEnqueued,
                metricClaimed,
                metricNoop,
                metricApplied,
                metricRetried,
                metricDropped,
                retryPressure,
                globalTokens,
                workerId,
                channelCooldownUntil.size(),
                banCountCache.size(),
                startedAtMs,
                Math.max(0L, now - startedAtMs)
        );
    }

    private void scanCounters(boolean spreadAcrossWindow) {
        if (jda == null) {
            return;
        }
        try {
            List<Counter> counters = databaseService.getCounters();
            long now = System.currentTimeMillis();
            int scannedInRun = 0;
            int enqueuedInRun = 0;
            int noopInRun = 0;
            for (Counter counter : counters) {
                metricScanned++;
                scannedInRun++;
                Guild guild = jda.getGuildById(counter.getGuildId());
                if (guild == null) {
                    databaseService.removeCounterUpdateJobByChannel(counter.getChannelId());
                    continue;
                }
                GuildChannel guildChannel = guild.getGuildChannelById(counter.getChannelId());
                if (guildChannel == null) {
                    databaseService.removeCounter(guild, counter.getChannelId());
                    databaseService.removeCounterUpdateJobByChannel(counter.getChannelId());
                    continue;
                }

                String desiredName = desiredName(guild, counter.getType());
                if (desiredName == null || desiredName.trim().isEmpty()) {
                    continue;
                }

                String channelId = guildChannel.getId();
                if (desiredName.equals(guildChannel.getName())) {
                    metricNoop++;
                    noopInRun++;
                    databaseService.removeCounterUpdateJobByChannel(channelId);
                    continue;
                }

                long jitter = spreadAcrossWindow ? randomDelayWithinWindow() : 0L;
                databaseService.enqueueCounterUpdateJob(
                        channelId,
                        counter.getGuildId(),
                        desiredName,
                        1,
                        0,
                        now + jitter
                );
                metricEnqueued++;
                enqueuedInRun++;
            }

            if (verboseLogs) {
                info("Counter scan complete"
                        + " | scanned=" + scannedInRun
                        + " | enqueued=" + enqueuedInRun
                        + " | noop=" + noopInRun
                        + " | pending=" + databaseService.pendingCounterUpdateJobCount());
            }
        } catch (Exception e) {
            Map<String, String> details = new HashMap<>();
            details.put("worker_id", workerId);
            OwnerAlertService.report("counter_scan", e, details);
        }
    }

    private void enqueueGuildCounters(Guild guild, String type, int priority, long delayMs) {
        try {
            List<Counter> counters = databaseService.getCounters(guild);
            long now = System.currentTimeMillis();
            for (Counter counter : counters) {
                if (!type.equals(counter.getType())) {
                    continue;
                }
                GuildChannel guildChannel = guild.getGuildChannelById(counter.getChannelId());
                if (guildChannel == null) {
                    databaseService.removeCounter(guild, counter.getChannelId());
                    databaseService.removeCounterUpdateJobByChannel(counter.getChannelId());
                    continue;
                }

                String desiredName = desiredName(guild, counter.getType());
                if (desiredName == null || desiredName.trim().isEmpty()) {
                    continue;
                }
                if (desiredName.equals(guildChannel.getName())) {
                    databaseService.removeCounterUpdateJobByChannel(counter.getChannelId());
                    metricNoop++;
                    continue;
                }

                databaseService.enqueueCounterUpdateJob(
                        counter.getChannelId(),
                        counter.getGuildId(),
                        desiredName,
                        priority,
                        0,
                        now + Math.max(0L, delayMs)
                );
                metricEnqueued++;
            }
        } catch (Exception e) {
            Map<String, String> details = new HashMap<>();
            details.put("worker_id", workerId);
            details.put("guild_id", guild.getId());
            details.put("type", type);
            OwnerAlertService.report("counter_enqueue_guild", e, details);
        }
    }

    private void drainQueue() {
        try {
            if (jda == null) {
                return;
            }

            refillGlobalTokens();
            decayRetryPressure();
            int maxToClaim = Math.max(1, (int) Math.floor(globalTokens));
            maxToClaim = Math.min(maxToClaim, claimBatchSize);
            if (maxToClaim < 1) {
                return;
            }

            long now = System.currentTimeMillis();
            long lockUntil = now + claimTtlMs;
            List<CounterUpdateJob> jobs = databaseService.claimCounterUpdateJobs(workerId, now, lockUntil, maxToClaim);
            metricClaimed += jobs.size();
            for (CounterUpdateJob job : jobs) {
                try {
                    if (globalTokens < 1.0d) {
                        databaseService.requeueCounterUpdateJob(job.getId(), job.getAttempts(), now + 1000L, "local_backpressure");
                        continue;
                    }
                    globalTokens -= 1.0d;
                    processJob(job);
                } catch (Exception e) {
                    onRenameFailure(job, e);
                }
            }
        } catch (Exception e) {
            Map<String, String> details = new HashMap<>();
            details.put("worker_id", workerId);
            OwnerAlertService.report("counter_drain", e, details);
        }
    }

    private void processJob(final CounterUpdateJob job) {
        long now = System.currentTimeMillis();
        Long cooldownUntil = channelCooldownUntil.get(job.getChannelId());
        if (cooldownUntil != null && cooldownUntil > now) {
            databaseService.requeueCounterUpdateJob(job.getId(), job.getAttempts(), cooldownUntil, "channel_cooldown");
            return;
        }

        final Guild guild = jda.getGuildById(job.getGuildId());
        if (guild == null) {
            databaseService.completeCounterUpdateJob(job.getId());
            metricDropped++;
            return;
        }

        final GuildChannel guildChannel = guild.getGuildChannelById(job.getChannelId());
        if (guildChannel == null) {
            databaseService.removeCounter(guild, job.getChannelId());
            databaseService.completeCounterUpdateJob(job.getId());
            metricDropped++;
            return;
        }

        if (job.getDesiredName().equals(guildChannel.getName())) {
            databaseService.completeCounterUpdateJob(job.getId());
            metricNoop++;
            return;
        }

        channelCooldownUntil.put(job.getChannelId(), now + channelCooldownMs);
        if (channelCooldownUntil.size() > cooldownMaxEntries) {
            cleanupCaches();
        }

        guildChannel.getManager().setName(job.getDesiredName()).queue(
                success -> {
                    databaseService.completeCounterUpdateJob(job.getId());
                    metricApplied++;
                    info("Counter updated"
                            + " | guild=" + job.getGuildId()
                            + " | channel=" + job.getChannelId()
                            + " | name=\"" + trim(job.getDesiredName(), 80) + "\""
                            + " | pending=" + databaseService.pendingCounterUpdateJobCount());
                },
                failure -> onRenameFailure(job, failure)
        );
    }

    private void onRenameFailure(CounterUpdateJob job, Throwable failure) {
        FailureDecision decision = classifyFailure(job, failure);
        if (decision.drop) {
            databaseService.completeCounterUpdateJob(job.getId());
            metricDropped++;
            warn("Counter update dropped"
                    + " | guild=" + job.getGuildId()
                    + " | channel=" + job.getChannelId()
                    + " | attempts=" + job.getAttempts()
                    + " | reason=" + trim(failure == null ? "unknown" : String.valueOf(failure.getMessage()), 140));
            if (decision.notifyOwner) {
                Map<String, String> details = new HashMap<>();
                details.put("worker_id", workerId);
                details.put("guild_id", job.getGuildId());
                details.put("channel_id", job.getChannelId());
                details.put("desired_name", job.getDesiredName());
                details.put("attempts", String.valueOf(job.getAttempts()));
                OwnerAlertService.report("counter_update_drop", failure, details);
            }
            return;
        }

        retryPressure += decision.retryPressureIncrease;
        metricRetried++;
        channelCooldownUntil.put(job.getChannelId(), System.currentTimeMillis() + decision.retryDelayMs);
        warn("Counter update retry"
                + " | guild=" + job.getGuildId()
                + " | channel=" + job.getChannelId()
                + " | attempts=" + (job.getAttempts() + 1)
                + " | nextDelayMs=" + decision.retryDelayMs
                + " | reason=" + trim(failure == null ? "unknown" : String.valueOf(failure.getMessage()), 140));
        databaseService.requeueCounterUpdateJob(
                job.getId(),
                job.getAttempts() + 1,
                System.currentTimeMillis() + decision.retryDelayMs,
                trim(failure == null ? "unknown" : failure.toString(), 400)
        );
    }

    private FailureDecision classifyFailure(CounterUpdateJob job, Throwable failure) {
        int attempts = job.getAttempts();
        if (attempts >= maxAttempts) {
            return FailureDecision.drop(true);
        }

        if (failure instanceof RateLimitedException) {
            RateLimitedException rateLimitedException = (RateLimitedException) failure;
            long retryAfter = Math.max(baseRetryMs, rateLimitedException.getRetryAfter());
            return FailureDecision.retry(retryAfter, 3.0d);
        }

        if (failure instanceof ErrorResponseException) {
            ErrorResponseException e = (ErrorResponseException) failure;
            ErrorResponse errorResponse = e.getErrorResponse();
            Response response = e.getResponse();

            if (response != null && response.isRateLimit()) {
                long retryAfter = response.retryAfter > 0L ? response.retryAfter : baseRetryMs;
                return FailureDecision.retry(Math.max(baseRetryMs, retryAfter), 4.0d);
            }

            if (errorResponse == ErrorResponse.MISSING_ACCESS
                    || errorResponse == ErrorResponse.MISSING_PERMISSIONS
                    || errorResponse == ErrorResponse.UNKNOWN_CHANNEL) {
                return FailureDecision.drop(true);
            }

            if (e.isServerError()) {
                return FailureDecision.retry(backoffDelayMs(attempts), 2.0d);
            }
        }

        return FailureDecision.retry(backoffDelayMs(attempts), 1.0d);
    }

    private long backoffDelayMs(int attempts) {
        long exponent = 1L << Math.min(attempts, 6);
        long delay = baseRetryMs * exponent;
        return Math.min(maxRetryMs, Math.max(baseRetryMs, delay));
    }

    private void pruneStaleClaims() {
        try {
            databaseService.pruneStaleCounterUpdateClaims();
        } catch (Exception e) {
            Map<String, String> details = new HashMap<>();
            details.put("worker_id", workerId);
            OwnerAlertService.report("counter_prune_claims", e, details);
        }
    }

    private void cleanupCaches() {
        long now = System.currentTimeMillis();

        int cooldownBefore = channelCooldownUntil.size();
        List<String> staleCooldownKeys = new ArrayList<>();
        for (Map.Entry<String, Long> entry : channelCooldownUntil.entrySet()) {
            Long until = entry.getValue();
            if (until == null || until <= now) {
                staleCooldownKeys.add(entry.getKey());
            }
        }
        for (String key : staleCooldownKeys) {
            channelCooldownUntil.remove(key);
        }
        if (channelCooldownUntil.size() > cooldownMaxEntries) {
            channelCooldownUntil.clear();
            warn("Cooldown cache exceeded max entries; cache cleared"
                    + " | before=" + cooldownBefore
                    + " | max=" + cooldownMaxEntries);
        }

        int banBefore = banCountCache.size();
        List<String> staleBanKeys = new ArrayList<>();
        for (Map.Entry<String, Long> entry : banCountFetchedAt.entrySet()) {
            Long fetchedAt = entry.getValue();
            if (fetchedAt == null || (now - fetchedAt) > banCountCacheTtlMs) {
                staleBanKeys.add(entry.getKey());
            }
        }
        for (String key : staleBanKeys) {
            banCountFetchedAt.remove(key);
            banCountCache.remove(key);
        }

        int membersBefore = memberCountCache.size();
        List<String> staleMemberKeys = new ArrayList<>();
        for (Map.Entry<String, Long> entry : memberCountFetchedAt.entrySet()) {
            Long fetchedAt = entry.getValue();
            if (fetchedAt == null || (now - fetchedAt) > memberCountCacheTtlMs) {
                staleMemberKeys.add(entry.getKey());
            }
        }
        for (String key : staleMemberKeys) {
            memberCountFetchedAt.remove(key);
            memberCountCache.remove(key);
        }

        int removedCooldown = cooldownBefore - channelCooldownUntil.size();
        int removedBans = banBefore - banCountCache.size();
        int removedMembers = membersBefore - memberCountCache.size();
        if ((removedCooldown > 0 || removedBans > 0 || removedMembers > 0) && verboseLogs) {
            info("Cache cleanup complete | removedCooldownEntries=" + removedCooldown
                    + " | removedBanEntries=" + removedBans
                    + " | removedMemberEntries=" + removedMembers);
        }
    }

    private void refillGlobalTokens() {
        long now = System.currentTimeMillis();
        long elapsedMs = now - lastRefillAt;
        if (elapsedMs <= 0L) {
            return;
        }
        double adaptiveFactor = Math.max(minThrottleFactor, 1.0d / (1.0d + (retryPressure / 20.0d)));
        double refill = globalRequestsPerSecond * (elapsedMs / 1000.0d) * adaptiveFactor;
        globalTokens = Math.min(globalBurstCapacity, globalTokens + refill);
        lastRefillAt = now;
    }

    private void decayRetryPressure() {
        retryPressure = Math.max(0.0d, retryPressure * 0.95d);
    }

    private long randomDelayWithinWindow() {
        return (long) (Math.random() * scanIntervalMs);
    }

    private String desiredName(Guild guild, String type) {
        String language = databaseService.getGuildLanguage(guild);

        if ("members".equals(type)) {
            return formatWithGoal(guild, "members", memberCount(guild), I18n.t(language, "counter.prefix.members"), language);
        }
        if ("roles".equals(type)) {
            return I18n.t(language, "counter.prefix.roles") + ": " + guild.getRoles().size();
        }
        if ("channels".equals(type)) {
            return I18n.t(language, "counter.prefix.channels") + ": " + guild.getChannels().size();
        }
        if ("text_channels".equals(type)) {
            return I18n.t(language, "counter.prefix.text_channels") + ": " + guild.getTextChannels().size();
        }
        if ("voice_channels".equals(type)) {
            return I18n.t(language, "counter.prefix.voice_channels") + ": " + guild.getVoiceChannels().size();
        }
        if ("boosts".equals(type)) {
            return formatWithGoal(guild, "boosts", guild.getBoostCount(), I18n.t(language, "counter.prefix.boosts"), language);
        }
        if ("uptime".equals(type)) {
            return I18n.t(language, "counter.prefix.uptime") + ": " + formatUptime();
        }
        if ("bans".equals(type)) {
            return I18n.t(language, "counter.prefix.bans") + ": " + banCount(guild);
        }
        if ("server_age".equals(type)) {
            return I18n.t(language, "counter.prefix.server_age") + ": " + serverAgeDays(guild);
        }
        return null;
    }

    private String formatWithGoal(Guild guild, String type, int current, String label, String language) {
        Integer goal = databaseService.getCounterGoal(guild, type);
        if (goal == null || goal < 1) {
            return label + ": " + current;
        }
        if (current >= goal) {
            return I18n.t(language, "counter.goal_progress_complete", label, current, goal, I18n.t(language, "counter.goal_complete"));
        }
        int percent = Math.min((int) Math.round((current * 100.0d) / goal), 999);
        return I18n.t(language, "counter.goal_progress", label, current, goal, percent);
    }

    private static String formatUptime() {
        long uptime = ManagementFactory.getRuntimeMXBean().getUptime();
        long days = TimeUnit.MILLISECONDS.toDays(uptime);
        long hours = TimeUnit.MILLISECONDS.toHours(uptime) % 24;
        long minutes = TimeUnit.MILLISECONDS.toMinutes(uptime) % 60;
        return days + "d " + hours + "h " + minutes + "m";
    }

    private int banCount(Guild guild) {
        long now = System.currentTimeMillis();
        String guildId = guild.getId();
        Long fetchedAt = banCountFetchedAt.get(guildId);
        Integer cached = banCountCache.get(guildId);
        if (fetchedAt != null && cached != null && (now - fetchedAt) < banCountCacheTtlMs) {
            return cached;
        }
        try {
            int count = guild.retrieveBanList().complete().size();
            banCountCache.put(guildId, count);
            banCountFetchedAt.put(guildId, now);
            return count;
        } catch (Exception e) {
            return cached == null ? 0 : cached;
        }
    }

    private int memberCount(Guild guild) {
        long now = System.currentTimeMillis();
        String guildId = guild.getId();
        Long fetchedAt = memberCountFetchedAt.get(guildId);
        Integer cached = memberCountCache.get(guildId);
        if (fetchedAt != null && cached != null && (now - fetchedAt) < memberCountCacheTtlMs) {
            return cached;
        }
        int liveCount = guild.getMemberCount();
        if (liveCount > 0) {
            memberCountCache.put(guildId, liveCount);
            memberCountFetchedAt.put(guildId, now);
            return liveCount;
        }
        try {
            int count = guild.retrieveMetaData().complete().getApproximateMembers();
            memberCountCache.put(guildId, count);
            memberCountFetchedAt.put(guildId, now);
            return count;
        } catch (Exception ignored) {
            int fallback = guild.getMemberCount();
            if (fallback > 0) {
                memberCountCache.put(guildId, fallback);
                memberCountFetchedAt.put(guildId, now);
            }
            return cached == null ? fallback : cached;
        }
    }

    private static String serverAgeDays(Guild guild) {
        OffsetDateTime createdAt = guild.getTimeCreated().withOffsetSameInstant(ZoneOffset.UTC);
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        if (now.isBefore(createdAt)) {
            return "0d";
        }
        Period age = Period.between(createdAt.toLocalDate(), now.toLocalDate());
        int years = age.getYears();
        int months = age.getMonths();
        int days = age.getDays();
        StringBuilder value = new StringBuilder();
        if (years > 0) {
            value.append(years).append("y");
        }
        if (months > 0) {
            if (value.length() > 0) {
                value.append(' ');
            }
            value.append(months).append("m");
        }
        if (days > 0 || value.length() == 0) {
            if (value.length() > 0) {
                value.append(' ');
            }
            value.append(days).append("d");
        }
        return value.toString();
    }

    private static int parseInt(Dotenv dotenv, String key, int defaultValue) {
        try {
            return Integer.parseInt(dotenv.get(key, String.valueOf(defaultValue)));
        } catch (Exception ignored) {
            return defaultValue;
        }
    }

    private static long parseLong(Dotenv dotenv, String key, long defaultValue) {
        try {
            return Long.parseLong(dotenv.get(key, String.valueOf(defaultValue)));
        } catch (Exception ignored) {
            return defaultValue;
        }
    }

    private static double parseDouble(Dotenv dotenv, String key, double defaultValue) {
        try {
            return Double.parseDouble(dotenv.get(key, String.valueOf(defaultValue)));
        } catch (Exception ignored) {
            return defaultValue;
        }
    }

    private static boolean parseBoolean(Dotenv dotenv, String key, boolean defaultValue) {
        try {
            return Boolean.parseBoolean(dotenv.get(key, String.valueOf(defaultValue)));
        } catch (Exception ignored) {
            return defaultValue;
        }
    }

    private static String trim(String value, int max) {
        if (value == null) {
            return "";
        }
        if (value.length() <= max) {
            return value;
        }
        return value.substring(0, Math.max(0, max - 3)) + "...";
    }

    private void info(String message) {
        LOGGER.info("[CounterQueue] " + message);
    }

    private void warn(String message) {
        LOGGER.warning("[CounterQueue][WARN] " + message);
    }

    private static final class FailureDecision {
        private final boolean drop;
        private final boolean notifyOwner;
        private final long retryDelayMs;
        private final double retryPressureIncrease;

        private FailureDecision(boolean drop, boolean notifyOwner, long retryDelayMs, double retryPressureIncrease) {
            this.drop = drop;
            this.notifyOwner = notifyOwner;
            this.retryDelayMs = retryDelayMs;
            this.retryPressureIncrease = retryPressureIncrease;
        }

        private static FailureDecision drop(boolean notifyOwner) {
            return new FailureDecision(true, notifyOwner, 0L, 0.0d);
        }

        private static FailureDecision retry(long retryDelayMs, double retryPressureIncrease) {
            return new FailureDecision(false, false, retryDelayMs, retryPressureIncrease);
        }
    }

    public static final class QueueStatus {
        private final int pending;
        private final int processing;
        private final int ready;
        private final long oldestPendingNextAttemptAtMs;
        private final long scanned;
        private final long enqueued;
        private final long claimed;
        private final long noop;
        private final long applied;
        private final long retried;
        private final long dropped;
        private final double retryPressure;
        private final double tokens;
        private final String workerId;
        private final int cooldownCacheSize;
        private final int banCacheSize;
        private final long startedAtMs;
        private final long uptimeMs;

        public QueueStatus(
                int pending,
                int processing,
                int ready,
                long oldestPendingNextAttemptAtMs,
                long scanned,
                long enqueued,
                long claimed,
                long noop,
                long applied,
                long retried,
                long dropped,
                double retryPressure,
                double tokens,
                String workerId,
                int cooldownCacheSize,
                int banCacheSize,
                long startedAtMs,
                long uptimeMs
        ) {
            this.pending = pending;
            this.processing = processing;
            this.ready = ready;
            this.oldestPendingNextAttemptAtMs = oldestPendingNextAttemptAtMs;
            this.scanned = scanned;
            this.enqueued = enqueued;
            this.claimed = claimed;
            this.noop = noop;
            this.applied = applied;
            this.retried = retried;
            this.dropped = dropped;
            this.retryPressure = retryPressure;
            this.tokens = tokens;
            this.workerId = workerId;
            this.cooldownCacheSize = cooldownCacheSize;
            this.banCacheSize = banCacheSize;
            this.startedAtMs = startedAtMs;
            this.uptimeMs = uptimeMs;
        }

        public int getPending() {
            return pending;
        }

        public int getProcessing() {
            return processing;
        }

        public int getReady() {
            return ready;
        }

        public long getOldestPendingNextAttemptAtMs() {
            return oldestPendingNextAttemptAtMs;
        }

        public long getScanned() {
            return scanned;
        }

        public long getEnqueued() {
            return enqueued;
        }

        public long getClaimed() {
            return claimed;
        }

        public long getNoop() {
            return noop;
        }

        public long getApplied() {
            return applied;
        }

        public long getRetried() {
            return retried;
        }

        public long getDropped() {
            return dropped;
        }

        public double getRetryPressure() {
            return retryPressure;
        }

        public double getTokens() {
            return tokens;
        }

        public String getWorkerId() {
            return workerId;
        }

        public int getCooldownCacheSize() {
            return cooldownCacheSize;
        }

        public int getBanCacheSize() {
            return banCacheSize;
        }

        public long getStartedAtMs() {
            return startedAtMs;
        }

        public long getUptimeMs() {
            return uptimeMs;
        }
    }
}
