package com.bluefoxhost.events;

import com.bluefoxhost.core.AppContextHolder;
import com.bluefoxhost.services.DatabaseService;
import com.bluefoxhost.services.PresenceService;
import com.bluefoxhost.services.discord.ShardedClient;
import com.bluefoxhost.services.discord.SingleJdaClient;
import com.bluefoxhost.util.LogHelper;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.events.session.ReadyEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;

import java.sql.SQLException;
import java.util.logging.Logger;

public class Ready extends ListenerAdapter {
    private static final Logger LOGGER = LogHelper.getLogger(Ready.class);
    private final DatabaseService databaseService;
    private final PresenceService presenceService;

    public Ready(DatabaseService databaseService, PresenceService presenceService) {
        this.databaseService = databaseService;
        this.presenceService = presenceService;
    }

    @Override
    public void onReady(ReadyEvent event) {
        try {
            if (AppContextHolder.get().discordClient() instanceof ShardedClient && event.getJDA().getShardInfo() != null) {
                ((ShardedClient) AppContextHolder.get().discordClient()).markReady(event.getJDA().getShardInfo().getShardId());
            }
            if (AppContextHolder.get().discordClient() instanceof SingleJdaClient) {
                ((SingleJdaClient) AppContextHolder.get().discordClient()).setLastReadyAtMs(System.currentTimeMillis());
            }
        } catch (Exception ignored) {
            // context may not be initialized for very early events
        }
        presenceService.updateStatus();

        for (Guild guild : event.getJDA().getGuilds()) {
            // Leave guild if banned
            if (databaseService.isGuildBanned(guild)) {
                guild.leave().queue();
                continue;
            }
            // Ensure guild exists in database
            try {
                if (!databaseService.guildExists(guild)) {
                    databaseService.addGuild(guild.getId());
                }
            } catch (SQLException e) {
                LOGGER.severe("Failed to ensure guild in database: " + guild.getId() + " | " + e.getMessage());
            }
        }
    }
}
