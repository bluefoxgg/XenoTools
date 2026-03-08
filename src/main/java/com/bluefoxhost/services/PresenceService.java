package com.bluefoxhost.services;

import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.entities.Activity;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public class PresenceService {
    private final AtomicInteger guildCountChange = new AtomicInteger(0);
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
    private final Object lock = new Object();
    private JDA jda;

    public void initialize(JDA jdaInstance) {
        this.jda = jdaInstance;
        scheduler.scheduleAtFixedRate(this::updateStatus, 0, 5, TimeUnit.MINUTES);
    }

    public void increase() {
        synchronized (lock) {
            guildCountChange.incrementAndGet();
        }
    }

    public void decrease() {
        synchronized (lock) {
            guildCountChange.decrementAndGet();
        }
    }

    public void updateStatus() {
        synchronized (lock) {
            if (jda == null) {
                return;
            }
            if (guildCountChange.get() != 0) {
                int currentGuildCount = jda.getGuilds().size();
                jda.getPresence().setActivity(Activity.watching(currentGuildCount + " guilds"));
                guildCountChange.set(0);
            }
        }
    }
}
