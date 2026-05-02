package com.bluefoxhost.events;

import com.bluefoxhost.services.DatabaseService;
import com.bluefoxhost.services.CounterService;
import com.bluefoxhost.services.GuildMessageService;
import net.dv8tion.jda.api.events.guild.member.GuildMemberJoinEvent;
import net.dv8tion.jda.api.events.guild.member.GuildMemberRemoveEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;

public class GuildMemberMessages extends ListenerAdapter {
    private final DatabaseService databaseService;
    private final CounterService counterService;

    public GuildMemberMessages(DatabaseService databaseService, CounterService counterService) {
        this.databaseService = databaseService;
        this.counterService = counterService;
    }

    @Override
    public void onGuildMemberJoin(GuildMemberJoinEvent event) {
        counterService.refreshMemberCounters(event.getGuild());
        GuildMessageService.sendConfiguredMessage(
                databaseService,
                event.getGuild(),
                event.getUser(),
                GuildMessageService.TYPE_WELCOME
        );
    }

    @Override
    public void onGuildMemberRemove(GuildMemberRemoveEvent event) {
        counterService.refreshMemberCounters(event.getGuild());
        GuildMessageService.sendConfiguredMessage(
                databaseService,
                event.getGuild(),
                event.getUser(),
                GuildMessageService.TYPE_LEAVE
        );
    }
}
