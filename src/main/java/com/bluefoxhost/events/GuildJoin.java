package com.bluefoxhost.events;

import com.bluefoxhost.handlers.StatusHandler;
import com.bluefoxhost.handlers.DatabaseHandler;
import net.dv8tion.jda.api.events.guild.GuildJoinEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;

import java.sql.SQLException;

public class GuildJoin extends ListenerAdapter {

    @Override
    public void onGuildJoin(GuildJoinEvent event) {
        StatusHandler.increase();

        // Ensure guild exists in database
        DatabaseHandler instance = DatabaseHandler.getInstance();
        try {
            if (!instance.guildExists(event.getGuild())) {
                instance.addGuild(event.getGuild().getId());
            }
        } catch (SQLException e) {
            System.err.println("Error ensuring guild " + event.getGuild().getId() + " is in database");
            e.printStackTrace();
        }

        // Check if guild is banned
        if (instance.isGuildBanned(event.getGuild())) {
            event.getGuild().leave().queue();
        }


    }
}
