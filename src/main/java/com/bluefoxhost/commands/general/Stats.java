package com.bluefoxhost.commands.general;

import com.bluefoxhost.commands.Command;
import com.bluefoxhost.util.CustomEmbedBuilder;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.build.CommandData;
import net.dv8tion.jda.api.interactions.commands.build.Commands;

import java.lang.management.ManagementFactory;
import java.util.concurrent.TimeUnit;

public class Stats extends Command {

    public Stats() {
        super(Commands.slash("stats", "Get the bot's stats"));
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        long uptime = ManagementFactory.getRuntimeMXBean().getUptime();
        long days = TimeUnit.MILLISECONDS.toDays(uptime);
        long hours = TimeUnit.MILLISECONDS.toHours(uptime) % 24;
        long minutes = TimeUnit.MILLISECONDS.toMinutes(uptime) % 60;
        long seconds = TimeUnit.MILLISECONDS.toSeconds(uptime) % 60;
        int guildCount = event.getJDA().getGuilds().size();
        int userCount = event.getJDA().getUsers().size();
        int counterCount = database().getCounters().size();
        int reminderCount = database().getReminders().size();
        long usedMemory = Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory();

        String uptimeString = tr(event, "stats.uptime_value", days, hours, minutes, seconds);

        CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                .setTitle(tr(event, "stats.title"))
                .setField(tr(event, "stats.uptime"), uptimeString, false)
                .setField(tr(event, "stats.guild_count"), String.valueOf(guildCount), true)
                .setField(tr(event, "stats.user_count"), String.valueOf(userCount), true)
                .setField(tr(event, "stats.counter_count"), String.valueOf(counterCount), true)
                .setField(tr(event, "stats.reminder_count"), String.valueOf(reminderCount), true)
                .setField(tr(event, "stats.memory_usage"), tr(event, "stats.memory_value", usedMemory / 1024 / 1024), true);

        event.replyEmbeds(embedBuilder.build()).queue();
    }


}
