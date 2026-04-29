package com.bluefoxhost.events;

import com.bluefoxhost.services.DatabaseService;
import com.bluefoxhost.services.GuildMessageService;
import net.dv8tion.jda.api.events.guild.member.GuildMemberJoinEvent;
import net.dv8tion.jda.api.events.guild.member.GuildMemberRemoveEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;

public class GuildMemberMessages extends ListenerAdapter {
    private final DatabaseService databaseService;

    public GuildMemberMessages(DatabaseService databaseService) {
        this.databaseService = databaseService;
    }

    @Override
    public void onGuildMemberJoin(GuildMemberJoinEvent event) {
        GuildMessageService.sendConfiguredMessage(
                databaseService,
                event.getGuild(),
                event.getUser(),
                GuildMessageService.TYPE_WELCOME
        );
    }

    @Override
    public void onGuildMemberRemove(GuildMemberRemoveEvent event) {
        GuildMessageService.sendConfiguredMessage(
                databaseService,
                event.getGuild(),
                event.getUser(),
                GuildMessageService.TYPE_LEAVE
        );
    }
}
