package com.bluefoxhost.events;

import com.bluefoxhost.handlers.DatabaseHandler;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.events.channel.voice.VoiceChannelDeleteEvent

public class VoiceChannelDelete extends ListenerAdapter {
    @Override
    public void onVoiceChannelDelete(VoiceChannelDeleteEvent event) {
        DatabaseHandler instance = DatabaseHandler.getInstance();

        // TODO: remove counter from database upon voice channel delete event
    }
}
