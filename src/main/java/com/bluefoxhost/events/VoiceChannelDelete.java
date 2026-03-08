package com.bluefoxhost.events;

import com.bluefoxhost.models.Counter;
import com.bluefoxhost.services.DatabaseService;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.events.channel.voice.VoiceChannelDeleteEvent;

public class VoiceChannelDelete extends ListenerAdapter {
    private final DatabaseService databaseService;

    public VoiceChannelDelete(DatabaseService databaseService) {
        this.databaseService = databaseService;
    }

    @Override
    public void onVoiceChannelDelete(VoiceChannelDeleteEvent event) {
        Counter counter = databaseService.getCounter(event.getChannel());
        if (counter != null) {
            databaseService.removeCounter(event.getGuild(), event.getChannel());
        }
    }
}
