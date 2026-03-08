package com.bluefoxhost.events;

import com.bluefoxhost.services.PresenceService;
import net.dv8tion.jda.api.events.guild.GuildLeaveEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;

public class GuildLeave extends ListenerAdapter {
    private final PresenceService presenceService;

    public GuildLeave(PresenceService presenceService) {
        this.presenceService = presenceService;
    }

    @Override
    public void onGuildLeave(GuildLeaveEvent event) {
        presenceService.decrease();
    }
}
