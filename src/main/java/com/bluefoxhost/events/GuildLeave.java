package com.bluefoxhost.events;

import com.bluefoxhost.handlers.StatusHandler;
import net.dv8tion.jda.api.events.guild.GuildLeaveEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;

public class GuildLeave extends ListenerAdapter {
    public void onGuildLeave(GuildLeaveEvent event) {
        StatusHandler.decrease();
    }
}
