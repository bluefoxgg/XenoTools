package com.bluefoxhost.commands.admin;

import com.bluefoxhost.commands.Command;
import com.bluefoxhost.services.DatabaseService;
import com.bluefoxhost.util.CustomEmbedBuilder;
import io.github.cdimascio.dotenv.Dotenv;
import net.dv8tion.jda.api.events.interaction.SlashCommandEvent;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.CommandData;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;
import net.dv8tion.jda.api.interactions.commands.build.SubcommandData;

import java.awt.Color;

public class Ownership extends Command {
    private final String ownerUserId;

    public Ownership() {
        super(new CommandData("ownership", "Owner-only premium management")
                .addSubcommands(
                        new SubcommandData("grant_premium", "Grant premium to a guild")
                                .addOptions(new OptionData(OptionType.STRING, "guild_id", "Guild ID", true)),
                        new SubcommandData("remove_premium", "Remove premium from a guild")
                                .addOptions(new OptionData(OptionType.STRING, "guild_id", "Guild ID", true))
                ));

        Dotenv dotenv = Dotenv.load();
        String configured = dotenv.get("OWNER_USER_ID");
        if (configured == null || configured.trim().isEmpty()) {
            configured = dotenv.get("BOT_OWNER_ID", "");
        }
        this.ownerUserId = configured;
    }

    @Override
    public void execute(SlashCommandEvent event) {
        if (ownerUserId == null || ownerUserId.trim().isEmpty() || !ownerUserId.equals(event.getUser().getId())) {
            CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                    .setTitle(tr(event, "common.error"))
                    .setDescription(tr(event, "ownership.denied"))
                    .setColor(Color.RED);
            event.replyEmbeds(embedBuilder.build()).setEphemeral(true).queue();
            return;
        }

        String guildId = event.getOption("guild_id").getAsString();
        DatabaseService db = database();
        if (!db.guildExists(guildId)) {
            db.setGuildPremium(guildId, false);
        }

        String subcommand = event.getSubcommandName();
        if ("grant_premium".equals(subcommand)) {
            db.setGuildPremium(guildId, true);
            CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                    .setTitle(tr(event, "ownership.grant_title"))
                    .setDescription(tr(event, "ownership.grant_desc", guildId));
            event.replyEmbeds(embedBuilder.build()).setEphemeral(true).queue();
            return;
        }

        if ("remove_premium".equals(subcommand)) {
            db.setGuildPremium(guildId, false);
            CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                    .setTitle(tr(event, "ownership.remove_title"))
                    .setDescription(tr(event, "ownership.remove_desc", guildId));
            event.replyEmbeds(embedBuilder.build()).setEphemeral(true).queue();
            return;
        }

        CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                .setTitle(tr(event, "common.error"))
                .setDescription(tr(event, "common.error"))
                .setColor(Color.RED);
        event.replyEmbeds(embedBuilder.build()).setEphemeral(true).queue();
    }
}
