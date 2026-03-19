package com.bluefoxhost.commands.general;

import com.bluefoxhost.commands.Command;
import com.bluefoxhost.services.DatabaseService;
import com.bluefoxhost.util.CustomEmbedBuilder;
import com.bluefoxhost.util.I18n;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.CommandData;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class Language extends Command {

    public Language() {
        super(Commands.slash("language", "View or set this server language")
                .addOptions(
                        new OptionData(OptionType.STRING, "code", "Language code")
                                .addChoice("English", "en")
                                .addChoice("Spanish", "es")
                ));
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        Guild guild = event.getGuild();
        if (guild == null) {
            CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                    .setTitle(tr(event, "common.error"))
                    .setDescription(tr(event, "error.guild_only"))
                    .setColor(Color.RED);
            event.replyEmbeds(embedBuilder.build()).setEphemeral(true).queue();
            return;
        }

        DatabaseService db = database();
        List<String> supported = new ArrayList<>(I18n.supportedLanguages());
        Collections.sort(supported);
        String supportedText = String.join(", ", supported);

        if (event.getOption("code") == null) {
            String current = db.getGuildLanguage(guild);
            CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                    .setTitle(tr(event, "language.current_title"))
                    .setDescription(tr(event, "language.current_desc", current, supportedText));
            event.replyEmbeds(embedBuilder.build()).setEphemeral(true).queue();
            return;
        }

        if (event.getMember() == null || !event.getMember().hasPermission(Permission.ADMINISTRATOR)) {
            CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                    .setTitle(tr(event, "common.error"))
                    .setDescription(tr(event, "error.no_permission_admin"))
                    .setColor(Color.RED);
            event.replyEmbeds(embedBuilder.build()).setEphemeral(true).queue();
            return;
        }

        String code = event.getOption("code").getAsString();
        if (!I18n.isSupported(code)) {
            CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                    .setTitle(tr(event, "common.error"))
                    .setDescription(tr(event, "language.invalid", supportedText))
                    .setColor(Color.RED);
            event.replyEmbeds(embedBuilder.build()).setEphemeral(true).queue();
            return;
        }

        db.setGuildLanguage(guild, code);
        String normalized = I18n.normalizeLanguage(code);

        CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                .setTitle(I18n.t(normalized, "language.updated_title"))
                .setDescription(I18n.t(normalized, "language.updated_desc", normalized));
        event.replyEmbeds(embedBuilder.build()).setEphemeral(true).queue();
    }
}
