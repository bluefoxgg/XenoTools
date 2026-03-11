package com.bluefoxhost.events;

import com.bluefoxhost.models.Counter;
import com.bluefoxhost.services.DatabaseService;
import net.dv8tion.jda.api.events.channel.category.CategoryDeleteEvent;
import net.dv8tion.jda.api.events.channel.text.TextChannelDeleteEvent;
import net.dv8tion.jda.api.events.channel.voice.VoiceChannelDeleteEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;

public class VoiceChannelDelete extends ListenerAdapter {
    private final DatabaseService databaseService;

    public VoiceChannelDelete(DatabaseService databaseService) {
        this.databaseService = databaseService;
    }

    @Override
    public void onVoiceChannelDelete(VoiceChannelDeleteEvent event) {
        Counter counter = databaseService.getCounter(event.getChannel().getId());
        if (counter != null) {
            databaseService.removeCounter(event.getGuild(), event.getChannel());
        }
    }

    @Override
    public void onTextChannelDelete(TextChannelDeleteEvent event) {
        Counter counter = databaseService.getCounter(event.getChannel().getId());
        if (counter != null) {
            databaseService.removeCounter(event.getGuild(), event.getChannel());
        }
    }

    @Override
    public void onCategoryDelete(CategoryDeleteEvent event) {
        Counter counter = databaseService.getCounter(event.getCategory().getId());
        if (counter != null) {
            databaseService.removeCounter(event.getGuild(), event.getCategory());
        }
    }
}
