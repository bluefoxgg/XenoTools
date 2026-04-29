package com.bluefoxhost.commands.admin;

import com.bluefoxhost.commands.Command;
import com.bluefoxhost.services.DatabaseService;
import com.bluefoxhost.services.GuildMessageService;
import com.bluefoxhost.util.CustomEmbedBuilder;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.build.Commands;

public class Config extends Command {
    public Config() {
        super(Commands.slash("config", "Open the server configuration panel"));
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        if (event.getGuild() == null || event.getMember() == null) {
            replyError(event, tr(event, "error.guild_only"));
            return;
        }

        if (!event.getMember().hasPermission(Permission.ADMINISTRATOR)) {
            replyError(event, tr(event, "error.no_permission_admin"));
            return;
        }

        event.replyEmbeds(ConfigPanel.buildEmbed(database(), event.getGuild(), GuildMessageService.TYPE_WELCOME).build())
                .setComponents(ConfigPanel.components(GuildMessageService.TYPE_WELCOME))
                .setEphemeral(true)
                .queue();
    }

    private void replyError(SlashCommandInteractionEvent event, String description) {
        event.replyEmbeds(CustomEmbedBuilder.error(tr(event, "common.error"), description).build()).setEphemeral(true).queue();
    }

    public static final class ConfigPanel {
        private ConfigPanel() {
        }

        public static CustomEmbedBuilder buildEmbed(DatabaseService databaseService, net.dv8tion.jda.api.entities.Guild guild, String type) {
            return com.bluefoxhost.events.ConfigInteractions.buildPanelEmbed(databaseService, guild, type);
        }

        public static java.util.List<net.dv8tion.jda.api.interactions.components.ActionRow> components(String type) {
            return com.bluefoxhost.events.ConfigInteractions.panelComponents(type);
        }
    }
}
