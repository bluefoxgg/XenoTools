package com.bluefoxhost.commands.admin;


import com.bluefoxhost.commands.Command;
import com.bluefoxhost.services.DatabaseService;
import com.bluefoxhost.util.CustomEmbedBuilder;
import io.github.cdimascio.dotenv.Dotenv;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.events.interaction.SlashCommandEvent;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.CommandData;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;

import java.awt.*;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.TimeZone;

public class Premium extends Command {
    private final Dotenv dotenv = Dotenv.load();
    private static final int DEFAULT_TRIAL_DAYS = 7;

    public Premium() {
        super(new CommandData("premium", "Get the server's premium information")
                .addOptions(
                        new OptionData(OptionType.STRING, "action", "Action to perform")
                                .addChoice("status", "status")
                                .addChoice("trial_start", "trial_start"),
                        new OptionData(OptionType.INTEGER, "days", "Trial length in days (default 7)")
                ));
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

        DatabaseService instance = database();
        int freeLimit = Integer.valueOf(dotenv.get("COUNTER_FREE_LIMIT", String.valueOf(3)));
        int premiumLimit = Integer.valueOf(dotenv.get("COUNTER_PREMIUM_LIMIT", String.valueOf(6)));
        String action = event.getOption("action") == null ? "status" : event.getOption("action").getAsString();

        if ("trial_start".equals(action)) {
            if (event.getMember() == null || !event.getMember().hasPermission(Permission.ADMINISTRATOR)) {
                CustomEmbedBuilder errorEmbed = new CustomEmbedBuilder()
                        .setTitle(tr(event, "common.error"))
                        .setDescription(tr(event, "error.no_permission_admin"))
                        .setColor(Color.RED);
                event.replyEmbeds(errorEmbed.build()).setEphemeral(true).queue();
                return;
            }

            int days = event.getOption("days") == null ? DEFAULT_TRIAL_DAYS : (int) event.getOption("days").getAsLong();
            if (days < 1) {
                days = DEFAULT_TRIAL_DAYS;
            }
            if (days > 30) {
                days = 30;
            }

            long expiresAt = instance.startPremiumTrial(guild, days);
            CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                    .setTitle(tr(event, "premium.trial_started_title"))
                    .setDescription(tr(event, "premium.trial_started_desc", days, formatUtc(expiresAt)));
            event.replyEmbeds(embedBuilder.build()).queue();
            return;
        }

        boolean premium = instance.isGuildPremium(guild);
        Long expiresAt = instance.getPremiumExpiresAt(guild);
        String expiresText = expiresAt == null ? tr(event, "premium.expires_never") : formatUtc(expiresAt);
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
