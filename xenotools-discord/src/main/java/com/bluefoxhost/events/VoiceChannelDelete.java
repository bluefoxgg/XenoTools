package com.bluefoxhost.events;

import com.bluefoxhost.models.Counter;
import com.bluefoxhost.services.DatabaseService;
import net.dv8tion.jda.api.events.channel.ChannelDeleteEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;

public class VoiceChannelDelete extends ListenerAdapter {
    private final DatabaseService databaseService;

    public VoiceChannelDelete(DatabaseService databaseService) {
        this.databaseService = databaseService;
    }

    @Override
    public void onChannelDelete(ChannelDeleteEvent event) {
        if (!event.isFromGuild()) {
            return;
        }
        Counter counter = databaseService.getCounter(event.getChannel().getId());
        if (counter != null) {
            databaseService.removeCounter(event.getGuild(), event.getChannel().getId());
        }
    }
}
