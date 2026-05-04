package com.bluefoxhost;

import com.bluefoxhost.core.AppContext;
import com.bluefoxhost.core.AppContextHolder;
import com.bluefoxhost.commands.Command;
import com.bluefoxhost.commands.admin.Config;
import com.bluefoxhost.commands.admin.Counter;
import com.bluefoxhost.commands.admin.Embed;
import com.bluefoxhost.commands.admin.Ownership;
import com.bluefoxhost.commands.admin.Premium;
import com.bluefoxhost.commands.admin.Purge;
import com.bluefoxhost.commands.admin.Reload;
import com.bluefoxhost.commands.general.About;
import com.bluefoxhost.commands.general.Ai;
import com.bluefoxhost.commands.general.Base64;
import com.bluefoxhost.commands.general.Color;
import com.bluefoxhost.commands.general.Currency;
import com.bluefoxhost.commands.general.Hash;
import com.bluefoxhost.commands.general.Health;
import com.bluefoxhost.commands.general.Help;
import com.bluefoxhost.commands.general.Language;
import com.bluefoxhost.commands.general.MCServer;
import com.bluefoxhost.commands.general.Net;
import com.bluefoxhost.commands.general.Password;
import com.bluefoxhost.commands.general.Ping;
import com.bluefoxhost.commands.general.Remind;
import com.bluefoxhost.commands.general.Screenshot;
import com.bluefoxhost.commands.general.ServerInfo;
import com.bluefoxhost.commands.general.Snowflake;
import com.bluefoxhost.commands.general.Stats;
import com.bluefoxhost.commands.general.UserInfo;
import com.bluefoxhost.commands.general.Watch;
import com.bluefoxhost.events.ConfigInteractions;
import com.bluefoxhost.events.GuildJoin;
import com.bluefoxhost.events.GuildLeave;
import com.bluefoxhost.events.GuildMemberMessages;
import com.bluefoxhost.events.Ready;
import com.bluefoxhost.events.ReplyContextTracker;
import com.bluefoxhost.events.SlashCommand;
import com.bluefoxhost.events.VoiceChannelDelete;
import com.bluefoxhost.services.AiService;
import com.bluefoxhost.services.CommandRegistry;
import com.bluefoxhost.services.CounterService;
import com.bluefoxhost.services.DatabaseService;
import com.bluefoxhost.services.OwnerAlertService;
import com.bluefoxhost.services.PresenceService;
import com.bluefoxhost.services.PremiumService;
import com.bluefoxhost.services.WatchService;
import com.bluefoxhost.util.LogHelper;
import com.bluefoxhost.util.DatabaseLogHandler;
import com.bluefoxhost.util.OwnerAlertLogHandler;
import io.github.cdimascio.dotenv.Dotenv;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.JDABuilder;
import net.dv8tion.jda.api.requests.GatewayIntent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.interactions.commands.build.CommandData;
import net.dv8tion.jda.api.utils.ChunkingFilter;
import net.dv8tion.jda.api.utils.MemberCachePolicy;
import net.dv8tion.jda.api.utils.cache.CacheFlag;

import javax.security.auth.login.LoginException;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
    private static final String ERROR_WEBHOOK_URL_ENV = "ERROR_WEBHOOK_URL";
    private static final Command[] COMMANDS = {
            new Stats(),
            new About(),
            new Health(),
            new Ai(),
            new Base64(),
            new Hash(),
            new Color(),
            new Password(),
            new Snowflake(),
            new Currency(),
            new Language(),
            new Net(),
            new Watch(),
            new Ping(),
            new Screenshot(),
            new ServerInfo(),
            new Config(),
            new Embed(),
            new Purge(),
            new Reload(),
            new Ownership(),
            new UserInfo(),
            new Help(),
            new MCServer(),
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
        OwnerAlertService.initialize(resolveOwnerUserId(dotenv), dotenv.get(ERROR_WEBHOOK_URL_ENV, ""));
        installGlobalExceptionHandler();
        DatabaseService databaseService = initializeDatabase(dotenv);
        LogHelper.attachDatabase(new DatabaseLogHandler(databaseService));
        CommandRegistry commandRegistry = new CommandRegistry();
        PresenceService presenceService = new PresenceService(databaseService);
        CounterService counterService = new CounterService(databaseService);
        AiService aiService = new AiService();
        WatchService watchService = new WatchService(databaseService);
        PremiumService premiumService = new PremiumService(databaseService);
        AppContextHolder.initialize(new AppContext(databaseService, commandRegistry, counterService, presenceService, aiService, watchService));
        LogHelper.attachOwnerAlerts(new OwnerAlertLogHandler());

        JDABuilder builder = createBuilder(token);
        commandRegistry.register(COMMANDS);
        builder.addEventListeners(createEventListeners(databaseService, commandRegistry, presenceService, counterService));

        JDA jda = builder.build().awaitReady();
        OwnerAlertService.attachJda(jda);
        logger.info("Discord connected as " + jda.getSelfUser().getAsTag() + " (" + jda.getSelfUser().getId() + ")");
        logger.info("Guilds loaded: " + jda.getGuilds().size());
        premiumService.initialize();
        watchService.initialize(jda);
        presenceService.initialize(jda);
        counterService.initialize(jda);
        Remind.initializeScheduler(jda, databaseService);
        upsertCommands(jda, COMMANDS);
        logger.info("Commands upserted: " + COMMANDS.length);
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
        databaseService.createGuildMessageConfigsTable();
        databaseService.createCountersTable();
        databaseService.createCounterUpdateQueueTable();
        databaseService.createRemindersTable();
        databaseService.createBotLogsTable();
        databaseService.createLookupCacheTable();
        databaseService.createScreenshotTargetsTable();
        databaseService.createWatchesTable();
        databaseService.pruneExpiredLookupCacheEntries();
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
        builder.enableIntents(GatewayIntent.GUILD_MEMBERS);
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
        return builder;
    }

    private static void upsertCommands(JDA jda, Command[] commands) {
        List<CommandData> payload = new ArrayList<>();
        for (Command command : commands) {
            payload.add(command.getCommandData());
        }
        jda.updateCommands().addCommands(payload).queue();
    }

    private static ListenerAdapter[] createEventListeners(
            DatabaseService databaseService,
            CommandRegistry commandRegistry,
            PresenceService presenceService,
            CounterService counterService
    ) {
        return new ListenerAdapter[]{
                new ReplyContextTracker(),
                new Ready(databaseService, presenceService),
                new SlashCommand(commandRegistry),
                new ConfigInteractions(databaseService),
                new GuildJoin(databaseService, presenceService),
                new GuildLeave(presenceService),
                new GuildMemberMessages(databaseService, counterService),
                new VoiceChannelDelete(databaseService)
        };
    }
}
