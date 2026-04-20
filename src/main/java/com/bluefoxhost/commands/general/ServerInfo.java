package com.bluefoxhost.commands.general;

import com.bluefoxhost.commands.Command;
import com.bluefoxhost.util.CustomEmbedBuilder;
import com.bluefoxhost.util.DiscordTimestamps;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.Role;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.build.CommandData;
import net.dv8tion.jda.api.interactions.commands.build.Commands;

import java.awt.*;
public class ServerInfo extends Command {

    public ServerInfo() {
        super(Commands.slash("serverinfo", "Get the server's information"));
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        Guild guild = event.getGuild();

        if (guild == null) {
            CustomEmbedBuilder errorEmbed = new CustomEmbedBuilder()
                    .setTitle(tr(event, "common.error"))
                    .setDescription(tr(event, "error.guild_only"))
                    .setColor(Color.RED);
            event.replyEmbeds(errorEmbed.build()).queue();
            return;
        }

        Member owner = guild.retrieveOwner().complete();
        String guildOwner = (owner != null) ? owner.getUser().getAsTag() : tr(event, "common.unknown");
        Role boostRole = guild.getBoostRole();
        String description = guild.getDescription() != null ? guild.getDescription() : tr(event, "common.none");
        String boostRoleText = boostRole != null ? boostRole.getAsMention() : tr(event, "common.none");

        CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                .setTitle(tr(event, "server_info.title"))
                .setDescription(tr(
                        event,
                        "server_info.desc",
                        guild.getId(),
                        guild.getName(),
                        description,
                        guildOwner,
                        guild.getMemberCount(),
                        guild.getBoostCount(),
                        boostRoleText,
                        DiscordTimestamps.localAndRelative(guild.getTimeCreated().toInstant().toEpochMilli())
                ))
                .setThumbnail(guild.getIconUrl());

        event.replyEmbeds(embedBuilder.build()).queue();
    }
}
