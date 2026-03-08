package com.bluefoxhost.events;

import com.bluefoxhost.services.DatabaseService;
import com.bluefoxhost.services.PresenceService;
import net.dv8tion.jda.api.events.guild.GuildJoinEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;

import java.sql.SQLException;

public class GuildJoin extends ListenerAdapter {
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
            System.err.println("Error ensuring guild " + event.getGuild().getId() + " is in database");
            e.printStackTrace();
        }

        // Check if guild is banned
        if (databaseService.isGuildBanned(event.getGuild())) {
            event.getGuild().leave().queue();
        }
    }
}
