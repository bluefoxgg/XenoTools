package com.bluefoxhost.events;

import com.bluefoxhost.handlers.DatabaseHandler;
import com.bluefoxhost.models.Counter;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.events.channel.voice.VoiceChannelDeleteEvent;

public class VoiceChannelDelete extends ListenerAdapter {
    @Override
    public void onVoiceChannelDelete(VoiceChannelDeleteEvent event) {
        DatabaseHandler instance = DatabaseHandler.getInstance();

        Counter counter = instance.getCounter(event.getChannel());
        if (counter != null) {
            instance.removeCounter(event.getGuild(), event.getChannel());
        }
    }
}
