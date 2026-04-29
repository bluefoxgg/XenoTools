package com.bluefoxhost.commands.general;

import com.bluefoxhost.commands.Command;
import com.bluefoxhost.util.CustomEmbedBuilder;
import com.bluefoxhost.util.DiscordTimestamps;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.CommandData;
import net.dv8tion.jda.api.interactions.commands.build.Commands;

public class UserInfo extends Command {

    public UserInfo() {
        super(Commands.slash("userinfo", "Get the user's information")
                .addOption(OptionType.USER, "user", "The user to get the information of", false)
        );
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        User user;
        OptionMapping userOption = event.getOption("user");

        if (userOption == null) {
            user = event.getUser();
        } else {
            user = userOption.getAsUser();
        }

        CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                .setTitle(tr(event, "user_info.title"))
                .setDescription(tr(
                        event,
                        "user_info.desc",
                        user.getId(),
                        user.getAsTag(),
                        DiscordTimestamps.localAndRelative(user.getTimeCreated().toInstant().toEpochMilli()),
                        user.isBot() ? tr(event, "user_info.yes") : tr(event, "user_info.no")
                ))
                .setThumbnail(user.getEffectiveAvatarUrl());

        event.replyEmbeds(embedBuilder.build()).queue();
    }
}
