package com.bluefoxhost.services;

import com.bluefoxhost.util.AppInfo;
import net.dv8tion.jda.api.entities.Activity;
import com.bluefoxhost.services.discord.DiscordClient;
import net.dv8tion.jda.api.entities.Guild;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public class PresenceService {
    private static final long PRESENCE_UPDATE_SECONDS = 120;

    private final DatabaseService databaseService;
    private final AtomicInteger guildCountChange = new AtomicInteger(0);
    private final AtomicInteger rotationIndex = new AtomicInteger(0);
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
    private final Object lock = new Object();
    private DiscordClient discordClient;

    public PresenceService(DatabaseService databaseService) {
        this.databaseService = databaseService;
    }

    public void initialize(DiscordClient discordClient) {
        this.discordClient = discordClient;
        scheduler.scheduleAtFixedRate(this::updateStatus, 0, PRESENCE_UPDATE_SECONDS, TimeUnit.SECONDS);
    }

    public void increase() {
        synchronized (lock) {
            guildCountChange.incrementAndGet();
            updateStatus();
        }
    }

    public void decrease() {
        synchronized (lock) {
            guildCountChange.decrementAndGet();
            updateStatus();
        }
    }

    public void updateStatus() {
        synchronized (lock) {
            if (discordClient == null) {
                return;
            }

            java.util.List<Guild> guilds = discordClient.getGuilds();
            int guildCount = guilds.size();
            int memberCount = 0;
            for (Guild guild : guilds) {
                memberCount += guild.getMemberCount();
            }
            int counterCount = databaseService.getCounters().size();
            String[] statuses = new String[]{
                    AppInfo.versionTag() + " | " + guildCount + " guilds",
                    AppInfo.versionTag() + " | " + counterCount + " counters",
                    AppInfo.versionTag() + " | " + memberCount + " members"
            };

            int index = rotationIndex.getAndIncrement();
            if (guildCountChange.getAndSet(0) != 0) {
                index = 0;
                rotationIndex.set(1);
            }

            discordClient.setActivity(Activity.watching(statuses[Math.abs(index) % statuses.length]));
        }
    }
}
