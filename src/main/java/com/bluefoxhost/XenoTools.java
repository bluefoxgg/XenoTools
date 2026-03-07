package com.bluefoxhost;

import com.bluefoxhost.commands.Command;
import com.bluefoxhost.commands.admin.Counter;
import com.bluefoxhost.commands.admin.Premium;
import com.bluefoxhost.commands.admin.Purge;
import com.bluefoxhost.commands.admin.Reload;
import com.bluefoxhost.commands.general.About;
import com.bluefoxhost.commands.general.Help;
import com.bluefoxhost.commands.general.IPLookup;
import com.bluefoxhost.commands.general.Language;
import com.bluefoxhost.commands.general.MCServer;
import com.bluefoxhost.commands.general.Ping;
import com.bluefoxhost.commands.general.ServerInfo;
import com.bluefoxhost.commands.general.Stats;
import com.bluefoxhost.commands.general.UserInfo;
import com.bluefoxhost.events.GuildJoin;
import com.bluefoxhost.events.GuildLeave;
import com.bluefoxhost.events.Ready;
import com.bluefoxhost.events.SlashCommand;
import com.bluefoxhost.events.VoiceChannelDelete;
import com.bluefoxhost.handlers.CommandHandler;
import com.bluefoxhost.handlers.CounterHandler;
import com.bluefoxhost.handlers.DatabaseHandler;
import com.bluefoxhost.handlers.StatusHandler;
import io.github.cdimascio.dotenv.Dotenv;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.JDABuilder;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.utils.cache.CacheFlag;

import javax.security.auth.login.LoginException;
import java.sql.SQLException;

public class XenoTools {

    private static final String DISCORD_TOKEN_ENV = "DISCORD_TOKEN";
    private static final String MYSQL_URL_ENV = "MYSQL_URL";
    private static final String MYSQL_USERNAME_ENV = "MYSQL_USERNAME";
    private static final String MYSQL_PASSWORD_ENV = "MYSQL_PASSWORD";
    private static final Command[] COMMANDS = {
            new Stats(),
            new About(),
            new IPLookup(),
            new Language(),
            new Ping(),
            new ServerInfo(),
            new Purge(),
            new Reload(),
            new UserInfo(),
            new Help(),
            new MCServer(),
            new Premium(),
            new Counter()
    };
    private static final ListenerAdapter[] EVENT_LISTENERS = {
            new Ready(),
            new SlashCommand(),
            new GuildJoin(),
            new GuildLeave(),
            new VoiceChannelDelete()
    };

    private XenoTools() {
    }

    public static void main(String[] args) throws LoginException, InterruptedException, SQLException, ClassNotFoundException {
        Dotenv dotenv = Dotenv.load();
        String token = requireEnv(dotenv, DISCORD_TOKEN_ENV);
        initializeDatabase(dotenv);

        JDABuilder builder = createBuilder(token);

        CommandHandler.register(COMMANDS);
        builder.addEventListeners(EVENT_LISTENERS);

        JDA jda = builder.build().awaitReady();
        StatusHandler.initialize(jda);
        CounterHandler.initialize(jda);
        upsertCommands(jda, COMMANDS);
    }

    private static String requireEnv(Dotenv dotenv, String key) {
        String value = dotenv.get(key);
        if (value == null || value.trim().isEmpty()) {
            throw new RuntimeException("Missing " + key + " environment variable");
        }
        return value;
    }

    private static void initializeDatabase(Dotenv dotenv) throws SQLException, ClassNotFoundException {
        DatabaseHandler.initialize(
                dotenv.get(MYSQL_URL_ENV),
                dotenv.get(MYSQL_USERNAME_ENV),
                dotenv.get(MYSQL_PASSWORD_ENV)
        );
        DatabaseHandler.getInstance().createGuildsTable();
        DatabaseHandler.getInstance().createCountersTable();
        DatabaseHandler.getInstance().cacheBannedGuilds();
    }

    private static JDABuilder createBuilder(String token) {
        JDABuilder builder = JDABuilder.createDefault(token);
        builder.disableCache(CacheFlag.MEMBER_OVERRIDES, CacheFlag.VOICE_STATE);
        builder.setBulkDeleteSplittingEnabled(false);
        return builder;
    }

    private static void upsertCommands(JDA jda, Command[] commands) {
        for (Command command : commands) {
            jda.upsertCommand(command.getCommandData()).queue();
        }
    }
}
