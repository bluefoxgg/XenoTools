package com.bluefoxhost.events;

import com.bluefoxhost.services.DatabaseService;
import com.bluefoxhost.services.PresenceService;
import net.dv8tion.jda.api.entities.Activity;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.events.ReadyEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;

import java.sql.SQLException;

public class Ready extends ListenerAdapter {
    private final DatabaseService databaseService;
    private final PresenceService presenceService;

    public Ready(DatabaseService databaseService, PresenceService presenceService) {
        this.databaseService = databaseService;
        this.presenceService = presenceService;
    }

    @Override
    public void onReady(ReadyEvent event) {
        event.getJDA().getPresence().setActivity(Activity.watching(event.getGuildTotalCount() + " guilds"));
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
                System.err.println("Failed to ensure guild with ID " + guild.getId() + " is in database");
                e.printStackTrace();
            }
        }
    }
}
