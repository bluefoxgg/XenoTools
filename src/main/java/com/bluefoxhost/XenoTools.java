package com.bluefoxhost;

import com.bluefoxhost.commands.admin.Counter;
import com.bluefoxhost.commands.admin.Premium;
import com.bluefoxhost.commands.admin.Purge;
import com.bluefoxhost.commands.general.Help;
import com.bluefoxhost.commands.general.IPLookup;
import com.bluefoxhost.commands.general.MCServer;
import com.bluefoxhost.commands.general.Ping;
import com.bluefoxhost.commands.general.ServerInfo;
import com.bluefoxhost.commands.general.Stats;
import com.bluefoxhost.commands.general.UserInfo;
import com.bluefoxhost.commands.Command;
import com.bluefoxhost.events.GuildJoin;
import com.bluefoxhost.events.GuildLeave;
import com.bluefoxhost.events.Ready;
import com.bluefoxhost.events.SlashCommand;
import com.bluefoxhost.events.VoiceChannelDelete;
import com.bluefoxhost.handlers.CommandHandler;
import com.bluefoxhost.handlers.CounterHandler;
import com.bluefoxhost.handlers.StatusHandler;
import com.bluefoxhost.handlers.DatabaseHandler;
import io.github.cdimascio.dotenv.Dotenv;
import net.dv8tion.jda.api.JDABuilder;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.utils.cache.CacheFlag;

import javax.security.auth.login.LoginException;
import java.sql.SQLException;

public class XenoTools {
    public static void main(String[] args) throws LoginException, InterruptedException, SQLException, ClassNotFoundException {
        Dotenv dotenv = Dotenv.load();
        String token = dotenv.get("DISCORD_TOKEN");
        if (token == null) {
            throw new RuntimeException("Missing DISCORD_TOKEN environment variable");
        }

        // Initialize MySQL connection
        DatabaseHandler.initialize(
                dotenv.get("MYSQL_URL"),
                dotenv.get("MYSQL_USERNAME"),
                dotenv.get("MYSQL_PASSWORD")
        );

        // Create tables
        DatabaseHandler.getInstance().createGuildsTable();
        DatabaseHandler.getInstance().createCountersTable();

        // Cache banned guilds
        DatabaseHandler.getInstance().cacheBannedGuilds();

        JDABuilder builder = JDABuilder.createDefault(token);
        builder.disableCache(CacheFlag.MEMBER_OVERRIDES, CacheFlag.VOICE_STATE);
        builder.setBulkDeleteSplittingEnabled(false);

        Command[] commands = {
                new Stats(),
                new IPLookup(),
                new Ping(),
                new ServerInfo(),
                new Purge(),
                new UserInfo(),
                new Help(),
                new MCServer(),
                new Premium(),
                new Counter()
        };
        ListenerAdapter[] eventListeners = {
                new Ready(),
                new SlashCommand(),
                new GuildJoin(),
                new GuildLeave(),
                new VoiceChannelDelete()
        };

        // Register commands
        CommandHandler.register(commands);

        // Register events
        builder.addEventListeners(eventListeners);

        // Build JDA instance
        JDA jda = builder.build().awaitReady();

        // Initialize status handler
        StatusHandler.initialize(jda);

        // Initialize counter handler
        CounterHandler.initialize(jda);

        // Update list of slash commands
        for (Command command : commands) {
            jda.upsertCommand(command.getCommandData()).queue();
        }
    }
}
