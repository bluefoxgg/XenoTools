package com.bluefoxhost.commands.general;

import com.bluefoxhost.commands.Command;
import com.bluefoxhost.services.CounterService;
import com.bluefoxhost.util.CustomEmbedBuilder;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.build.CommandData;
import net.dv8tion.jda.api.interactions.commands.build.Commands;

import java.lang.management.ManagementFactory;
import java.util.concurrent.TimeUnit;

public class Health extends Command {
    public Health() {
        super(Commands.slash("health", "Show bot health status"));
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        long uptimeMs = ManagementFactory.getRuntimeMXBean().getUptime();
        long days = TimeUnit.MILLISECONDS.toDays(uptimeMs);
        long hours = TimeUnit.MILLISECONDS.toHours(uptimeMs) % 24;
        long minutes = TimeUnit.MILLISECONDS.toMinutes(uptimeMs) % 60;
        long seconds = TimeUnit.MILLISECONDS.toSeconds(uptimeMs) % 60;

        long usedMemory = Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory();
        long committedMemory = Runtime.getRuntime().totalMemory();
        long maxMemory = Runtime.getRuntime().maxMemory();

        CounterService.QueueStatus queueStatus = counters().queueStatus();

        CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                .setTitle(tr(event, "health.title"))
                .setField(tr(event, "health.uptime"), tr(event, "stats.uptime_value", days, hours, minutes, seconds), false)
                .setField(tr(event, "health.ping"), tr(event, "ping.value", event.getJDA().getGatewayPing()), true)
                .setField(tr(event, "health.guilds"), String.valueOf(event.getJDA().getGuilds().size()), true)
                .setField(tr(event, "health.counters"), String.valueOf(database().getCounters().size()), true)
                .setField(tr(event, "health.reminders"), String.valueOf(database().getReminders().size()), true)
                .setField(tr(event, "health.queue"), queueStatus.getPending() + " pending / " + queueStatus.getProcessing() + " processing", false)
                .setField(tr(event, "health.memory_used"), formatMb(usedMemory), true)
                .setField(tr(event, "health.memory_committed"), formatMb(committedMemory), true)
                .setField(tr(event, "health.memory_max"), formatMb(maxMemory), true);

        event.replyEmbeds(embedBuilder.build()).setEphemeral(true).queue();
    }

    private static String formatMb(long bytes) {
        return (bytes / 1024L / 1024L) + " MB";
    }
}
