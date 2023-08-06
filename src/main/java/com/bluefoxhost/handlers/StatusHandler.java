package com.bluefoxhost.handlers;

import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.entities.Activity;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public class StatusHandler {
    private static AtomicInteger guildCountChange = new AtomicInteger(0);
    private static final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
    private static JDA jdaInstance = null;
    private static final Object lock = new Object();

    public static void initialize(JDA jda) {
        jdaInstance = jda;
        scheduler.scheduleAtFixedRate(() -> updateStatus(), 0, 1, TimeUnit.MINUTES);
    }

    public static void increase() {
        synchronized (lock) {
            guildCountChange.incrementAndGet();
        }
    }

    public static void decrease() {
        synchronized (lock) {
            guildCountChange.decrementAndGet();
        }
    }

    public static void updateStatus() {
        synchronized (lock) {
            if (guildCountChange.get() != 0) {
                int currentGuildCount = jdaInstance.getGuilds().size();
                jdaInstance.getPresence().setActivity(Activity.watching(currentGuildCount + " guilds"));
                guildCountChange.set(0);
            }
        }
    }
}