package com.bluefoxhost.commands.general;

import com.bluefoxhost.commands.Command;
import com.bluefoxhost.util.CustomEmbedBuilder;
import net.dv8tion.jda.api.events.interaction.SlashCommandEvent;
import net.dv8tion.jda.api.interactions.commands.build.CommandData;

import java.lang.management.ManagementFactory;
import java.util.concurrent.TimeUnit;

public class About extends Command {

    public About() {
        super(new CommandData("about", "Information about this bot"));
    }

    @Override
    public void execute(SlashCommandEvent event) {
        long uptime = ManagementFactory.getRuntimeMXBean().getUptime();
        long days = TimeUnit.MILLISECONDS.toDays(uptime);
        long hours = TimeUnit.MILLISECONDS.toHours(uptime) % 24;
        long minutes = TimeUnit.MILLISECONDS.toMinutes(uptime) % 60;
        long seconds = TimeUnit.MILLISECONDS.toSeconds(uptime) % 60;
        int guildCount = event.getJDA().getGuilds().size();
        long pingMs = event.getJDA().getGatewayPing();
        String javaVersion = System.getProperty("java.version");
        String botVersion = getClass().getPackage() == null ? null : getClass().getPackage().getImplementationVersion();
        if (botVersion == null || botVersion.trim().isEmpty()) {
            botVersion = tr(event, "common.unknown");
        }

        CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                .setTitle(tr(event, "about.title"))
                .setDescription(tr(event, "about.description"))
                .setField(tr(event, "about.version"), botVersion, true)
                .setField(tr(event, "about.java"), javaVersion, true)
                .setField(tr(event, "about.guild_count"), String.valueOf(guildCount), true)
                .setField(tr(event, "about.ping"), tr(event, "ping.value", pingMs), true)
                .setField(tr(event, "about.uptime"), tr(event, "stats.uptime_value", days, hours, minutes, seconds), false);

        event.replyEmbeds(embedBuilder.build()).queue();
    }
}
