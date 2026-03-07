package com.bluefoxhost.commands.admin;


import com.bluefoxhost.commands.Command;
import com.bluefoxhost.handlers.DatabaseHandler;
import com.bluefoxhost.util.CustomEmbedBuilder;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.events.interaction.SlashCommandEvent;
import net.dv8tion.jda.api.interactions.commands.build.CommandData;

import java.awt.*;

public class Premium extends Command {

    public Premium() {
        super(new CommandData("premium", "Get the server's premium information"));
    }

    @Override
    public void execute(SlashCommandEvent event) {
        Guild guild = event.getGuild();

        if (guild == null) {
            CustomEmbedBuilder errorEmbed = new CustomEmbedBuilder()
                    .setTitle(tr(event, "common.error"))
                    .setDescription(tr(event, "error.guild_only"))
                    .setColor(Color.RED);
            event.replyEmbeds(errorEmbed.build()).queue();
            return;
        }

        DatabaseHandler instance = DatabaseHandler.getInstance();
        boolean premium = instance.isGuildPremium(guild);

        CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                .setTitle(tr(event, "premium.title"))
                .setDescription(premium ? tr(event, "premium.enabled") : tr(event, "premium.disabled"));

        event.replyEmbeds(embedBuilder.build()).queue();
    }
}
