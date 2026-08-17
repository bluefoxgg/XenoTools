package com.bluefoxhost.events;

import com.bluefoxhost.services.DatabaseService;
import com.bluefoxhost.services.PresenceService;
import com.bluefoxhost.util.LogHelper;
import net.dv8tion.jda.api.events.guild.GuildJoinEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;

import java.sql.SQLException;
import java.util.logging.Logger;

public class GuildJoin extends ListenerAdapter {
    private static final Logger LOGGER = LogHelper.getLogger(GuildJoin.class);
    private final DatabaseService databaseService;
    private final PresenceService presenceService;

    public GuildJoin(DatabaseService databaseService, PresenceService presenceService) {
        this.databaseService = databaseService;
        this.presenceService = presenceService;
    }

    @Override
    public void onGuildJoin(GuildJoinEvent event) {
        presenceService.increase();

        // Ensure guild exists in database
        try {
            if (!databaseService.guildExists(event.getGuild())) {
                databaseService.addGuild(event.getGuild().getId());
            }
        } catch (SQLException e) {
            LOGGER.severe("Error ensuring guild in database: " + event.getGuild().getId() + " | " + e.getMessage());
        }

        // Check if guild is banned
        if (databaseService.isGuildBanned(event.getGuild())) {
            event.getGuild().leave().queue();
        }
    }
}
