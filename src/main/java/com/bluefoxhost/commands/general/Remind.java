package com.bluefoxhost.commands.general;

import com.bluefoxhost.commands.Command;
import com.bluefoxhost.models.Reminder;
import com.bluefoxhost.services.DatabaseService;
import com.bluefoxhost.services.discord.DiscordClient;
import com.bluefoxhost.util.CustomEmbedBuilder;
import com.bluefoxhost.util.I18n;
import net.dv8tion.jda.api.entities.channel.middleman.MessageChannel;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.CommandData;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;
import net.dv8tion.jda.api.interactions.commands.build.SubcommandData;

import java.awt.Color;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.UUID;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class Remind extends Command {
    private static final int MIN_VALUE = 1;
    private static final long MAX_DELAY_MINUTES = 525600L;
    private static final long CLAIM_INTERVAL_SECONDS = 5L;
    private static final long CLAIM_TTL_MS = 30000L;
    private static final int CLAIM_BATCH_SIZE = 25;
    private static final ScheduledExecutorService REMINDER_SCHEDULER = Executors.newSingleThreadScheduledExecutor();
    private static final String REMINDER_WORKER_ID = "reminder-worker-" + UUID.randomUUID();
    private static volatile boolean schedulerStarted = false;
    private static final DateTimeFormatter INPUT_DATE_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final DateTimeFormatter UTC_DATE_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm 'UTC'")
            .withZone(ZoneOffset.UTC);

    public Remind() {
        super(Commands.slash("remind", "Set a reminder")
                .addSubcommands(
                        new SubcommandData("in", "Set a reminder after a duration")
                                .addOptions(
                                        new OptionData(OptionType.INTEGER, "value", "Duration value", true),
                                        new OptionData(OptionType.STRING, "unit", "Duration unit", true)
                                                .addChoice("minutes", "minutes")
                                                .addChoice("hours", "hours")
                                                .addChoice("days", "days"),
                                        new OptionData(OptionType.STRING, "message", "Reminder message", true)
                                ),
                        new SubcommandData("at", "Set a reminder at a specific date/time")
                                .addOptions(
                                        new OptionData(OptionType.STRING, "datetime", "Format: yyyy-MM-dd HH:mm", true),
                                        new OptionData(OptionType.STRING, "message", "Reminder message", true),
                                        new OptionData(OptionType.STRING, "timezone", "Timezone, e.g. UTC or America/New_York", false)
                                ),
                        new SubcommandData("list", "List your pending reminders"),
                        new SubcommandData("delete", "Delete one reminder")
                                .addOptions(
                                        new OptionData(OptionType.INTEGER, "id", "Reminder ID", true)
                                )
                ));
    }

    public static void initializeScheduler(DiscordClient discordClient, DatabaseService databaseService) {
        if (schedulerStarted) {
            return;
        }
        schedulerStarted = true;
        REMINDER_SCHEDULER.scheduleWithFixedDelay(
                () -> dispatchDueReminders(discordClient, databaseService),
                1L,
                CLAIM_INTERVAL_SECONDS,
                TimeUnit.SECONDS
        );
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        String subcommand = event.getSubcommandName();
        if ("in".equals(subcommand)) {
            scheduleRelativeReminder(event);
            return;
        }
        if ("at".equals(subcommand)) {
            scheduleAbsoluteReminder(event);
            return;
        }
        if ("list".equals(subcommand)) {
            listReminders(event);
            return;
        }
        if ("delete".equals(subcommand)) {
            deleteReminder(event);
            return;
        }

        CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                .setTitle(tr(event, "common.error"))
                .setDescription(tr(event, "remind.unknown_subcommand"))
                .setColor(Color.RED);
        event.replyEmbeds(embedBuilder.build()).setEphemeral(true).queue();
    }

    private void scheduleRelativeReminder(SlashCommandInteractionEvent event) {
        int value = (int) event.getOption("value").getAsLong();
        String unit = event.getOption("unit").getAsString();
        String message = event.getOption("message").getAsString();

        long minutes;
        if ("minutes".equals(unit)) {
            minutes = value;
        } else if ("hours".equals(unit)) {
            minutes = value * 60L;
        } else if ("days".equals(unit)) {
            minutes = value * 1440L;
        } else {
            minutes = -1L;
        }

        if (value < MIN_VALUE || minutes < MIN_VALUE || minutes > MAX_DELAY_MINUTES) {
            CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                    .setTitle(tr(event, "common.error"))
                    .setDescription(tr(event, "remind.invalid_duration", MIN_VALUE, MAX_DELAY_MINUTES))
                    .setColor(Color.RED);
            event.replyEmbeds(embedBuilder.build()).setEphemeral(true).queue();
            return;
        }

        Instant triggerAt = Instant.now().plusSeconds(minutes * 60L);
        createScheduleAndConfirm(event, message, triggerAt, tr(event, "remind.created_desc_relative", value, unit));
    }

    private void scheduleAbsoluteReminder(SlashCommandInteractionEvent event) {
        String datetime = event.getOption("datetime").getAsString();
        String message = event.getOption("message").getAsString();
        String timezoneValue = event.getOption("timezone") == null ? "UTC" : event.getOption("timezone").getAsString();

        ZoneId zoneId;
        try {
            zoneId = ZoneId.of(timezoneValue);
        } catch (Exception e) {
            CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                    .setTitle(tr(event, "common.error"))
                    .setDescription(tr(event, "remind.invalid_timezone"))
                    .setColor(Color.RED);
            event.replyEmbeds(embedBuilder.build()).setEphemeral(true).queue();
            return;
        }

        LocalDateTime parsedDateTime;
        try {
            parsedDateTime = LocalDateTime.parse(datetime, INPUT_DATE_TIME_FORMAT);
        } catch (DateTimeParseException e) {
            CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                    .setTitle(tr(event, "common.error"))
                    .setDescription(tr(event, "remind.invalid_datetime"))
                    .setColor(Color.RED);
            event.replyEmbeds(embedBuilder.build()).setEphemeral(true).queue();
            return;
        }

        Instant triggerAt = parsedDateTime.atZone(zoneId).toInstant();
        long delayMillis = triggerAt.toEpochMilli() - System.currentTimeMillis();
        if (delayMillis <= 0L) {
            CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                    .setTitle(tr(event, "common.error"))
                    .setDescription(tr(event, "remind.datetime_past"))
                    .setColor(Color.RED);
            event.replyEmbeds(embedBuilder.build()).setEphemeral(true).queue();
            return;
        }
        if (TimeUnit.MILLISECONDS.toMinutes(delayMillis) > MAX_DELAY_MINUTES) {
            CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                    .setTitle(tr(event, "common.error"))
                    .setDescription(tr(event, "remind.invalid_duration", MIN_VALUE, MAX_DELAY_MINUTES))
                    .setColor(Color.RED);
            event.replyEmbeds(embedBuilder.build()).setEphemeral(true).queue();
            return;
        }

        createScheduleAndConfirm(
                event,
                message,
                triggerAt,
                tr(event, "remind.created_desc_absolute", datetime, zoneId.getId())
        );
    }

    private void createScheduleAndConfirm(SlashCommandInteractionEvent event, String message, Instant triggerAt, String details) {
        MessageChannel channel = event.getChannel();
        String language = language(event);
        long reminderId = database().createReminder(
                event.getUser().getId(),
                event.getGuild() == null ? null : event.getGuild().getId(),
                channel.getId(),
                message,
                triggerAt.toEpochMilli(),
                language
        );
        if (reminderId <= 0L) {
            CustomEmbedBuilder errorEmbed = new CustomEmbedBuilder()
                    .setTitle(tr(event, "common.error"))
                    .setDescription(tr(event, "remind.create_failed"))
                    .setColor(Color.RED);
            event.replyEmbeds(errorEmbed.build()).setEphemeral(true).queue();
            return;
        }

        CustomEmbedBuilder createdEmbed = new CustomEmbedBuilder()
                .setTitle(tr(event, "remind.created_title"))
                .setDescription(details)
                .setField(tr(event, "remind.id_field"), String.valueOf(reminderId), true)
                .setField(tr(event, "remind.message_field"), message, false)
                .setField(tr(event, "remind.trigger_utc_field"), UTC_DATE_TIME_FORMAT.format(triggerAt), false);
        event.replyEmbeds(createdEmbed.build()).setEphemeral(true).queue();

    }

    private void listReminders(SlashCommandInteractionEvent event) {
        List<Reminder> reminders = database().getUserReminders(event.getUser().getId());
        if (reminders.isEmpty()) {
            CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                    .setTitle(tr(event, "remind.list_title"))
                    .setDescription(tr(event, "remind.list_empty"));
            event.replyEmbeds(embedBuilder.build()).setEphemeral(true).queue();
            return;
        }

        StringBuilder body = new StringBuilder();
        for (Reminder reminder : reminders) {
            body.append("`#")
                    .append(reminder.getId())
                    .append("` | ")
                    .append(UTC_DATE_TIME_FORMAT.format(Instant.ofEpochMilli(reminder.getTriggerAt())))
                    .append(" | ")
                    .append(reminder.getMessage())
                    .append("\n");
        }

        CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                .setTitle(tr(event, "remind.list_title"))
                .setDescription(body.toString().trim());
        event.replyEmbeds(embedBuilder.build()).setEphemeral(true).queue();
    }

    private void deleteReminder(SlashCommandInteractionEvent event) {
        long reminderId = event.getOption("id").getAsLong();
        if (reminderId <= 0L) {
            CustomEmbedBuilder errorEmbed = new CustomEmbedBuilder()
                    .setTitle(tr(event, "common.error"))
                    .setDescription(tr(event, "remind.delete_not_found"))
                    .setColor(Color.RED);
            event.replyEmbeds(errorEmbed.build()).setEphemeral(true).queue();
            return;
        }

        boolean removed = database().deleteReminderForUser(reminderId, event.getUser().getId());
        if (!removed) {
            CustomEmbedBuilder errorEmbed = new CustomEmbedBuilder()
                    .setTitle(tr(event, "common.error"))
                    .setDescription(tr(event, "remind.delete_not_found"))
                    .setColor(Color.RED);
            event.replyEmbeds(errorEmbed.build()).setEphemeral(true).queue();
            return;
        }

        CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                .setTitle(tr(event, "common.success"))
                .setDescription(tr(event, "remind.delete_success", reminderId));
        event.replyEmbeds(embedBuilder.build()).setEphemeral(true).queue();
    }

    private static void dispatchDueReminders(DiscordClient discordClient, DatabaseService databaseService) {
        try {
            databaseService.pruneStaleReminderClaims();
            long now = System.currentTimeMillis();
            long lockUntil = now + CLAIM_TTL_MS;
            List<Reminder> due = databaseService.claimDueReminders(REMINDER_WORKER_ID, now, lockUntil, CLAIM_BATCH_SIZE);
            for (Reminder reminder : due) {
                fireReminder(discordClient, databaseService, reminder);
            }
        } catch (Exception ignored) {
            // best effort background loop
        }
    }

    private static void fireReminder(DiscordClient discordClient, DatabaseService databaseService, Reminder reminder) {
        try {
            if (reminder.getGuildId() != null && !discordClient.ownsGuild(reminder.getGuildId())) {
                databaseService.releaseReminderClaim(reminder.getId());
                return;
            }
            Object guildChannel = discordClient.getGuildChannelById(reminder.getChannelId());
            if (!(guildChannel instanceof MessageChannel)) {
                databaseService.deleteReminder(reminder.getId());
                return;
            }

            MessageChannel channel = (MessageChannel) guildChannel;
            String userMention = "<@" + reminder.getUserId() + ">";
            CustomEmbedBuilder reminderEmbed = new CustomEmbedBuilder()
                    .setTitle(I18n.t(reminder.getLanguage(), "remind.fire_title"))
                    .setDescription(I18n.t(reminder.getLanguage(), "remind.fire_desc", reminder.getMessage()))
                    .setField(I18n.t(reminder.getLanguage(), "remind.id_field"), String.valueOf(reminder.getId()), true)
                    .setField(I18n.t(reminder.getLanguage(), "remind.trigger_utc_field"), UTC_DATE_TIME_FORMAT.format(Instant.ofEpochMilli(reminder.getTriggerAt())), false);
            channel.sendMessage(userMention).setEmbeds(reminderEmbed.build()).queue(
                    success -> {
                        sendReminderDirectMessage(discordClient, reminder, reminderEmbed);
                        databaseService.deleteReminder(reminder.getId());
                    },
                    failure -> {
                        sendReminderDirectMessage(discordClient, reminder, reminderEmbed);
                        databaseService.deleteReminder(reminder.getId());
                    }
            );
        } catch (Exception ignored) {
            databaseService.deleteReminder(reminder.getId());
        }
    }

    private static void sendReminderDirectMessage(DiscordClient discordClient, Reminder reminder, CustomEmbedBuilder embedBuilder) {
        try {
            if (discordClient.getUserById(reminder.getUserId()) == null) {
                return;
            }
            discordClient.getUserById(reminder.getUserId())
                    .openPrivateChannel()
                    .queue(
                            privateChannel -> privateChannel.sendMessageEmbeds(embedBuilder.build()).queue(
                                    success -> {},
                                    failure -> {}
                            ),
                            failure -> {}
                    );
        } catch (Exception ignored) {
            // user may not accept DMs
        }
    }
}
