package com.bluefoxhost.commands.admin;

import com.bluefoxhost.commands.Command;
import com.bluefoxhost.services.CounterService;
import com.bluefoxhost.services.DatabaseService;
import com.bluefoxhost.services.PresenceService;
import com.bluefoxhost.util.CustomEmbedBuilder;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.build.Commands;

public class Reload extends Command {

    public Reload() {
        super(Commands.slash("reload", "Reload bot caches and background systems"));
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        if (event.getGuild() == null || event.getMember() == null) {
            CustomEmbedBuilder embedBuilder = CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, "error.guild_only"));
            event.replyEmbeds(embedBuilder.build()).setEphemeral(true).queue();
            return;
        }
        if (!event.getMember().hasPermission(Permission.ADMINISTRATOR)) {
            CustomEmbedBuilder embedBuilder = CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, "error.no_permission_admin"));
            event.replyEmbeds(embedBuilder.build()).setEphemeral(true).queue();
            return;
        }

        event.deferReply(true).queue();
        try {
            DatabaseService db = database();
            PresenceService presenceService = presence();
            CounterService counterService = counters();
            db.getBannedGuilds().clear();
            db.cacheBannedGuilds();

            presenceService.updateStatus();
            counterService.refreshNow();

            CustomEmbedBuilder embedBuilder = CustomEmbedBuilder.success(tr(event, "reload.title"), tr(event, "reload.success"));
            event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
        } catch (Exception e) {
            CustomEmbedBuilder embedBuilder = CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, "reload.failed"));
            event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
        }
    }
}
