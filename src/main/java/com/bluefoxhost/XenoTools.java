package com.bluefoxhost;

import com.bluefoxhost.core.AppContext;
import com.bluefoxhost.core.AppContextHolder;
import com.bluefoxhost.commands.Command;
import com.bluefoxhost.commands.admin.Counter;
import com.bluefoxhost.commands.admin.Ownership;
import com.bluefoxhost.commands.admin.Premium;
import com.bluefoxhost.commands.admin.Purge;
import com.bluefoxhost.commands.admin.Reload;
import com.bluefoxhost.commands.general.About;
import com.bluefoxhost.commands.general.Ai;
import com.bluefoxhost.commands.general.Copilot;
import com.bluefoxhost.commands.general.Health;
import com.bluefoxhost.commands.general.Help;
import com.bluefoxhost.commands.general.IPLookup;
import com.bluefoxhost.commands.general.Language;
import com.bluefoxhost.commands.general.MCServer;
import com.bluefoxhost.commands.general.Ping;
import com.bluefoxhost.commands.general.Remind;
import com.bluefoxhost.commands.general.ServerInfo;
import com.bluefoxhost.commands.general.Stats;
import com.bluefoxhost.commands.general.UserInfo;
import com.bluefoxhost.commands.sports.Nba;
import com.bluefoxhost.events.GuildJoin;
import com.bluefoxhost.events.GuildLeave;
import com.bluefoxhost.events.Ready;
import com.bluefoxhost.events.SlashCommand;
import com.bluefoxhost.events.CopilotInteraction;
import com.bluefoxhost.events.VoiceChannelDelete;
import com.bluefoxhost.services.AiService;
import com.bluefoxhost.services.CommandRegistry;
import com.bluefoxhost.services.CounterService;
import com.bluefoxhost.services.DatabaseService;
import com.bluefoxhost.services.OwnerAlertService;
import com.bluefoxhost.services.PresenceService;
import com.bluefoxhost.services.PremiumService;
import com.bluefoxhost.services.discord.DiscordClient;
import com.bluefoxhost.services.discord.ShardedClient;
import com.bluefoxhost.services.discord.SingleJdaClient;
import com.bluefoxhost.util.AppInfo;
import com.bluefoxhost.util.LogHelper;
import io.github.cdimascio.dotenv.Dotenv;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.JDABuilder;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.sharding.DefaultShardManagerBuilder;
import net.dv8tion.jda.api.sharding.ShardManager;
import net.dv8tion.jda.api.utils.ChunkingFilter;
import net.dv8tion.jda.api.utils.MemberCachePolicy;
import net.dv8tion.jda.api.utils.cache.CacheFlag;

import javax.security.auth.login.LoginException;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;

public class XenoTools {

    private static final String DISCORD_TOKEN_ENV = "DISCORD_TOKEN";
    private static final String MYSQL_URL_ENV = "MYSQL_URL";
    private static final String MYSQL_USERNAME_ENV = "MYSQL_USERNAME";
    private static final String MYSQL_PASSWORD_ENV = "MYSQL_PASSWORD";
    private static final String OWNER_USER_ID_ENV = "OWNER_USER_ID";
    private static final String BOT_OWNER_ID_ENV = "BOT_OWNER_ID";
    private static final String LOG_LEVEL_ENV = "LOG_LEVEL";
    private static final String LOG_APP_FILE_ENV = "LOG_APP_FILE";
    private static final String LOG_COMMAND_FILE_ENV = "LOG_COMMAND_FILE";
    private static final String SHARDING_ENABLED_ENV = "SHARDING_ENABLED";
    private static final String SHARD_TOTAL_ENV = "SHARD_TOTAL";
    private static final String SHARD_MIN_ENV = "SHARD_MIN_ID";
    private static final String SHARD_MAX_ENV = "SHARD_MAX_ID";
    private static final String CLUSTER_ID_ENV = "CLUSTER_ID";
    private static final long WORKER_HEARTBEAT_SECONDS = 30L;
    private static final Command[] COMMANDS = {
            new Stats(),
            new About(),
            new Health(),
            new Ai(),
            new Copilot(),
            new IPLookup(),
            new Language(),
            new Ping(),
            new ServerInfo(),
            new Purge(),
            new Reload(),
            new Ownership(),
            new UserInfo(),
            new Help(),
            new MCServer(),
            new Nba(),
            new Remind(),
            new Premium(),
            new Counter()
    };

    private XenoTools() {
    }

    public static void main(String[] args) throws LoginException, InterruptedException, SQLException, ClassNotFoundException {
        Dotenv dotenv = Dotenv.load();
        LogHelper.initialize(
                dotenv.get(LOG_LEVEL_ENV, "INFO"),
                dotenv.get(LOG_APP_FILE_ENV, "app.log"),
                dotenv.get(LOG_COMMAND_FILE_ENV, "command.log")
        );
        Logger logger = LogHelper.getLogger(XenoTools.class);
        logger.info("Booting XenoTools...");
        logHeapConfig(logger);
        String token = requireEnv(dotenv, DISCORD_TOKEN_ENV);
        OwnerAlertService.initialize(resolveOwnerUserId(dotenv));
        installGlobalExceptionHandler();
        DatabaseService databaseService = initializeDatabase(dotenv);
        CommandRegistry commandRegistry = new CommandRegistry();
        PresenceService presenceService = new PresenceService(databaseService);
        CounterService counterService = new CounterService(databaseService);
        AiService aiService = new AiService();
        PremiumService premiumService = new PremiumService(databaseService);
        commandRegistry.register(COMMANDS);
        boolean shardingEnabled = parseBoolean(dotenv.get(SHARDING_ENABLED_ENV, "false"), false);
        String clusterId = dotenv.get(CLUSTER_ID_ENV, "cluster-0");
        DiscordClient discordClient;
        if (shardingEnabled) {
            DefaultShardManagerBuilder builder = createShardBuilder(token);
            builder.addEventListeners(
                    (Object[]) createEventListeners(databaseService, commandRegistry, presenceService)
            );
            int shardTotal = parseInt(dotenv.get(SHARD_TOTAL_ENV, "0"), 0);
            if (shardTotal > 0) {
                trySetShardTotal(builder, shardTotal);
            }
            int shardMin = parseInt(dotenv.get(SHARD_MIN_ENV, "-1"), -1);
            int shardMax = parseInt(dotenv.get(SHARD_MAX_ENV, "-1"), -1);
            if (shardMin >= 0 && shardMax >= shardMin) {
                trySetShardRange(builder, shardMin, shardMax);
            }
            ShardManager shardManager = builder.build();
            awaitShardManagerReady(shardManager);
            List<Integer> localShardIds = new ArrayList<>();
            int resolvedShardTotal = shardTotal;
            for (JDA shard : shardManager.getShards()) {
                if (shard.getShardInfo() != null) {
                    localShardIds.add(shard.getShardInfo().getShardId());
                    resolvedShardTotal = shard.getShardInfo().getShardTotal();
                }
            }
            if (resolvedShardTotal < 1) {
                resolvedShardTotal = Math.max(1, shardManager.getShards().size());
            }
            ShardedClient shardedClient = new ShardedClient(shardManager, localShardIds, resolvedShardTotal);
            for (int shardId : localShardIds) {
                shardedClient.markReady(shardId);
            }
            discordClient = shardedClient;
            logger.info(
                    "Sharding enabled | cluster="
                            + clusterId
                            + " | localShards="
                            + localShardIds
                            + " | totalShards="
                            + resolvedShardTotal
            );
        } else {
            JDABuilder builder = createBuilder(token);
            builder.addEventListeners(
                    (Object[]) createEventListeners(databaseService, commandRegistry, presenceService)
            );
            JDA jda = builder.build().awaitReady();
            SingleJdaClient singleClient = new SingleJdaClient(jda);
            singleClient.setLastReadyAtMs(System.currentTimeMillis());
            discordClient = singleClient;
            logger.info("Discord connected as " + jda.getSelfUser().getAsTag() + " (" + jda.getSelfUser().getId() + ")");
            logger.info("Guilds loaded: " + jda.getGuilds().size());
        }

        AppContextHolder.initialize(
                new AppContext(
                        databaseService,
                        commandRegistry,
                        counterService,
                        presenceService,
                        aiService,
                        discordClient
                )
        );
        OwnerAlertService.attachDiscordClient(discordClient);
        premiumService.initialize();
        presenceService.initialize(discordClient);
        counterService.initialize(discordClient);
        Remind.initializeScheduler(discordClient, databaseService);
        startRuntimeHeartbeat(databaseService, discordClient, clusterId);
        if (databaseService.tryAcquireDistributedLock("command_upsert_lock", 2)) {
            try {
                discordClient.upsertCommands(
                        commandRegistry
                                .registeredCommands()
                                .stream()
                                .map(Command::getCommandData)
                                .collect(java.util.stream.Collectors.toList())
                );
            } finally {
                databaseService.releaseDistributedLock("command_upsert_lock");
            }
        } else {
            logger.info("Skipped command upsert; another worker holds lock.");
        }
        logger.info("Commands initialized: " + COMMANDS.length);
        logger.info("Services initialized successfully");
    }

    private static String requireEnv(Dotenv dotenv, String key) {
        String value = dotenv.get(key);
        if (value == null || value.trim().isEmpty()) {
            throw new RuntimeException("Missing " + key + " environment variable");
        }
        return value;
    }

    private static DatabaseService initializeDatabase(Dotenv dotenv) throws SQLException, ClassNotFoundException {
        Logger logger = LogHelper.getLogger(XenoTools.class);
        logger.info("Connecting to database...");
        DatabaseService databaseService = new DatabaseService(
                dotenv.get(MYSQL_URL_ENV),
                dotenv.get(MYSQL_USERNAME_ENV),
                dotenv.get(MYSQL_PASSWORD_ENV)
        );
        databaseService.createGuildsTable();
        databaseService.createCountersTable();
        databaseService.createCounterUpdateQueueTable();
        databaseService.createRemindersTable();
        databaseService.createRuntimeWorkersTable();
        databaseService.cacheBannedGuilds();
        logger.info("Database tables ensured and caches loaded");
        return databaseService;
    }

    private static String resolveOwnerUserId(Dotenv dotenv) {
        String owner = dotenv.get(OWNER_USER_ID_ENV);
        if (owner == null || owner.trim().isEmpty()) {
            owner = dotenv.get(BOT_OWNER_ID_ENV, "");
        }
        return owner;
    }

    private static void installGlobalExceptionHandler() {
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override
            public void uncaughtException(Thread t, Throwable e) {
                Map<String, String> details = new HashMap<>();
                details.put("thread", t == null ? "N/A" : t.getName());
                OwnerAlertService.report("uncaught_exception", e, details);
            }
        });
    }

    private static void logHeapConfig(Logger logger) {
        long maxHeapMb = Runtime.getRuntime().maxMemory() / 1024L / 1024L;
        long totalHeapMb = Runtime.getRuntime().totalMemory() / 1024L / 1024L;
        logger.info("JVM heap (max/initial MB): " + maxHeapMb + "/" + totalHeapMb);
        if (maxHeapMb > 1024L || maxHeapMb == Long.MAX_VALUE / 1024L / 1024L) {
            logger.warning("Consider setting -Xms256m -Xmx768m for predictable memory usage.");
        }
    }

    private static JDABuilder createBuilder(String token) {
        JDABuilder builder = JDABuilder.createDefault(token);
        configureCommonJda(builder);
        return builder;
    }

    private static DefaultShardManagerBuilder createShardBuilder(String token) {
        DefaultShardManagerBuilder builder = DefaultShardManagerBuilder.createDefault(token);
        configureCommonJda(builder);
        return builder;
    }

    private static void configureCommonJda(JDABuilder builder) {
        builder.setMemberCachePolicy(MemberCachePolicy.NONE);
        builder.setChunkingFilter(ChunkingFilter.NONE);
        builder.disableCache(
                CacheFlag.MEMBER_OVERRIDES,
                CacheFlag.VOICE_STATE,
                CacheFlag.ACTIVITY,
                CacheFlag.CLIENT_STATUS,
                CacheFlag.EMOJI,
                CacheFlag.ONLINE_STATUS,
                CacheFlag.ROLE_TAGS
        );
        builder.setBulkDeleteSplittingEnabled(false);
        LogHelper.getLogger(XenoTools.class).info("JDA cache policy: MemberCachePolicy.NONE + ChunkingFilter.NONE");
    }

    private static void configureCommonJda(DefaultShardManagerBuilder builder) {
        builder.setMemberCachePolicy(MemberCachePolicy.NONE);
        builder.setChunkingFilter(ChunkingFilter.NONE);
        builder.disableCache(
                CacheFlag.MEMBER_OVERRIDES,
                CacheFlag.VOICE_STATE,
                CacheFlag.ACTIVITY,
                CacheFlag.CLIENT_STATUS,
                CacheFlag.EMOJI,
                CacheFlag.ONLINE_STATUS,
                CacheFlag.ROLE_TAGS
        );
        builder.setBulkDeleteSplittingEnabled(false);
        LogHelper.getLogger(XenoTools.class).info("JDA cache policy: MemberCachePolicy.NONE + ChunkingFilter.NONE");
    }

    private static ListenerAdapter[] createEventListeners(
            DatabaseService databaseService,
            CommandRegistry commandRegistry,
            PresenceService presenceService
    ) {
        return new ListenerAdapter[]{
                new Ready(databaseService, presenceService),
                new SlashCommand(commandRegistry),
                new CopilotInteraction(),
                new GuildJoin(databaseService, presenceService),
                new GuildLeave(presenceService),
                new VoiceChannelDelete(databaseService)
        };
    }

    private static int parseInt(String raw, int defaultValue) {
        try {
            return Integer.parseInt(raw);
        } catch (Exception ignored) {
            return defaultValue;
        }
    }

    private static boolean parseBoolean(String raw, boolean defaultValue) {
        if (raw == null) {
            return defaultValue;
        }
        try {
            return Boolean.parseBoolean(raw);
        } catch (Exception ignored) {
            return defaultValue;
        }
    }

    private static void trySetShardTotal(DefaultShardManagerBuilder builder, int shardTotal) {
        try {
            java.lang.reflect.Method method = builder.getClass().getMethod("setShardsTotal", int.class);
            method.invoke(builder, shardTotal);
        } catch (Exception ignored) {
            LogHelper.getLogger(XenoTools.class).warning("Unable to set shard total on this JDA version");
        }
    }

    private static void trySetShardRange(DefaultShardManagerBuilder builder, int shardMin, int shardMax) {
        try {
            java.lang.reflect.Method method = builder.getClass().getMethod("setShards", int.class, int.class);
            method.invoke(builder, shardMin, shardMax);
        } catch (Exception ignored) {
            LogHelper.getLogger(XenoTools.class).warning("Unable to set shard range on this JDA version");
        }
    }

    private static void startRuntimeHeartbeat(DatabaseService databaseService, DiscordClient discordClient, String clusterId) {
        final long startedAt = System.currentTimeMillis();
        final String workerId = "runtime-worker-" + UUID.randomUUID();
        final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
        scheduler.scheduleAtFixedRate(() -> {
            long now = System.currentTimeMillis();
            long maxHeapMb = Runtime.getRuntime().maxMemory() / 1024L / 1024L;
            long totalHeapMb = Runtime.getRuntime().totalMemory() / 1024L / 1024L;
            databaseService.heartbeatRuntimeWorker(
                    workerId,
                    clusterId == null ? "cluster-0" : clusterId,
                    discordClient.localShardIds().toString(),
                    discordClient.shardTotal(),
                    AppInfo.versionTag(),
                    startedAt,
                    now,
                    maxHeapMb,
                    totalHeapMb
            );
        }, 0L, WORKER_HEARTBEAT_SECONDS, TimeUnit.SECONDS);
    }

    private static void awaitShardManagerReady(ShardManager shardManager) throws InterruptedException {
        if (shardManager == null) {
            return;
        }
        for (JDA shard : shardManager.getShards()) {
            if (shard != null) {
                shard.awaitReady();
            }
        }
    }
}
