package com.bluefoxhost.commands.admin;


import com.bluefoxhost.commands.Command;
import com.bluefoxhost.services.DatabaseService;
import com.bluefoxhost.util.CustomEmbedBuilder;
import io.github.cdimascio.dotenv.Dotenv;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.build.CommandData;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.SubcommandData;

import java.awt.*;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.TimeZone;

public class Premium extends Command {
    private final Dotenv dotenv = Dotenv.load();
    private static final int DEFAULT_TRIAL_DAYS = 7;

    public Premium() {
        super(Commands.slash("premium", "Get the server's premium information")
                .addSubcommands(
                        new SubcommandData("status", "Show premium status"),
                        new SubcommandData("trial", "Start a 7-day premium trial")
                ));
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

        DatabaseService instance = database();
        int freeLimit = Integer.valueOf(dotenv.get("COUNTER_FREE_LIMIT", String.valueOf(3)));
        int premiumLimit = Integer.valueOf(dotenv.get("COUNTER_PREMIUM_LIMIT", String.valueOf(6)));
        String subcommand = event.getSubcommandName();
        if (subcommand == null) {
            subcommand = "status";
        }

        if ("trial".equals(subcommand)) {
            if (event.getMember() == null || !event.getMember().hasPermission(Permission.ADMINISTRATOR)) {
                CustomEmbedBuilder errorEmbed = new CustomEmbedBuilder()
                        .setTitle(tr(event, "common.error"))
                        .setDescription(tr(event, "error.no_permission_admin"))
                        .setColor(Color.RED);
                event.replyEmbeds(errorEmbed.build()).setEphemeral(true).queue();
                return;
            }

            long expiresAt = instance.startPremiumTrial(guild, DEFAULT_TRIAL_DAYS);
            CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                    .setTitle(tr(event, "premium.trial_started_title"))
                    .setDescription(tr(event, "premium.trial_started_desc", DEFAULT_TRIAL_DAYS, formatUtc(expiresAt)));
            event.replyEmbeds(embedBuilder.build()).queue();
            return;
        }

        if (!"status".equals(subcommand)) {
            CustomEmbedBuilder errorEmbed = new CustomEmbedBuilder()
                    .setTitle(tr(event, "common.error"))
                    .setDescription(tr(event, "premium.unknown_subcommand"))
                    .setColor(Color.RED);
            event.replyEmbeds(errorEmbed.build()).setEphemeral(true).queue();
            return;
        }

        boolean premium = instance.isGuildPremium(guild);
        Long expiresAt = instance.getPremiumExpiresAt(guild);
        String expiresText;
        if (!premium) {
            expiresText = tr(event, "premium.expires_not_active");
        } else {
            expiresText = expiresAt == null ? tr(event, "premium.expires_never") : formatUtc(expiresAt);
        }
        CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                .setTitle(tr(event, "premium.title"))
                .setDescription(premium ? tr(event, "premium.enabled") : tr(event, "premium.disabled"))
                .setField(tr(event, "premium.counter_limits_title"), tr(event, "premium.counter_limits_value", freeLimit, premiumLimit), false)
                .setField(tr(event, "premium.expires_title"), expiresText, false)
                .setField(tr(event, "premium.exclusive_counters_title"), tr(event, "premium.exclusive_counters_value"), false);

        event.replyEmbeds(embedBuilder.build()).queue();
    }

    private static String formatUtc(long millis) {
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd HH:mm 'UTC'");
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        return format.format(new Date(millis));
    }
}
