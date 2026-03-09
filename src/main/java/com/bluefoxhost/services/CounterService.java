package com.bluefoxhost.services;

import com.bluefoxhost.models.Counter;
import com.bluefoxhost.util.I18n;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.VoiceChannel;

import java.lang.management.ManagementFactory;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class CounterService {
    private final DatabaseService databaseService;
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
    private JDA jda;

    public CounterService(DatabaseService databaseService) {
        this.databaseService = databaseService;
    }

    public void initialize(JDA jdaInstance) {
        this.jda = jdaInstance;
        scheduler.scheduleAtFixedRate(this::updateCounters, 0, 10, TimeUnit.MINUTES);
    }

    public void refreshNow() {
        updateCounters();
    }

    private void updateCounters() {
        if (jda == null) {
            return;
        }
        System.out.println("Updating counters");
        try {
            List<Counter> counters = databaseService.getCounters();
            for (Counter counter : counters) {
                updateCounter(counter);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void updateCounter(Counter counter) {
        VoiceChannel voiceChannel = jda.getVoiceChannelById(counter.getChannelId());
        if (voiceChannel == null) {
            System.out.println("Voice channel is invalid, removing it from the database");
            Guild guild = jda.getGuildById(counter.getGuildId());
            if (guild != null) {
                databaseService.removeCounter(guild, counter.getChannelId());
            }
            return;
        }

        String language = databaseService.getGuildLanguage(voiceChannel.getGuild());
        switch (counter.getType()) {
            case "members":
                voiceChannel.getManager().setName(formatWithGoal(
                        voiceChannel.getGuild(),
                        "members",
                        voiceChannel.getGuild().getMemberCount(),
                        I18n.t(language, "counter.prefix.members"),
                        language
                )).queue();
                break;
            case "roles":
                voiceChannel.getManager().setName(I18n.t(language, "counter.prefix.roles") + ": " + voiceChannel.getGuild().getRoles().size()).queue();
                break;
            case "channels":
                voiceChannel.getManager().setName(I18n.t(language, "counter.prefix.channels") + ": " + voiceChannel.getGuild().getChannels().size()).queue();
                break;
            case "boosts":
                voiceChannel.getManager().setName(formatWithGoal(
                        voiceChannel.getGuild(),
                        "boosts",
                        voiceChannel.getGuild().getBoostCount(),
                        I18n.t(language, "counter.prefix.boosts"),
                        language
                )).queue();
                break;
            case "uptime":
                voiceChannel.getManager().setName(I18n.t(language, "counter.prefix.uptime") + ": " + formatUptime()).queue();
                break;
            case "bans":
                voiceChannel.getManager().setName(I18n.t(language, "counter.prefix.bans") + ": " + banCount(voiceChannel.getGuild())).queue();
                break;
            case "server_age":
                voiceChannel.getManager().setName(I18n.t(language, "counter.prefix.server_age") + ": " + serverAgeDays(voiceChannel.getGuild())).queue();
                break;
            default:
                break;
        }
    }

    private String formatWithGoal(Guild guild, String type, int current, String label, String language) {
        Integer goal = databaseService.getCounterGoal(guild, type);
        if (goal == null || goal < 1) {
            return label + ": " + current;
        }
        if (current >= goal) {
            return I18n.t(language, "counter.goal_progress_complete", label, current, goal, I18n.t(language, "counter.goal_complete"));
        }
        int percent = Math.min((int) Math.round((current * 100.0) / goal), 999);
        return I18n.t(language, "counter.goal_progress", label, current, goal, percent);
    }

    private static String formatUptime() {
        long uptime = ManagementFactory.getRuntimeMXBean().getUptime();
        long days = TimeUnit.MILLISECONDS.toDays(uptime);
        long hours = TimeUnit.MILLISECONDS.toHours(uptime) % 24;
        long minutes = TimeUnit.MILLISECONDS.toMinutes(uptime) % 60;
        return days + "d " + hours + "h " + minutes + "m";
    }

    private static int banCount(Guild guild) {
        try {
            return guild.retrieveBanList().complete().size();
        } catch (Exception e) {
            return 0;
        }
    }

    private static String serverAgeDays(Guild guild) {
        long ageMillis = System.currentTimeMillis() - guild.getTimeCreated().toInstant().toEpochMilli();
        long days = TimeUnit.MILLISECONDS.toDays(Math.max(ageMillis, 0));
        return days + "d";
    }
}
