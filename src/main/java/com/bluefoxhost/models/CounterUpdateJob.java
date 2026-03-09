package com.bluefoxhost.models;

public class CounterUpdateJob {
    private final long id;
    private final String channelId;
    private final String guildId;
    private final String desiredName;
    private final int priority;
    private final int attempts;
    private final long nextAttemptAt;

    public CounterUpdateJob(
            long id,
            String channelId,
            String guildId,
            String desiredName,
            int priority,
            int attempts,
            long nextAttemptAt
    ) {
        this.id = id;
        this.channelId = channelId;
        this.guildId = guildId;
        this.desiredName = desiredName;
        this.priority = priority;
        this.attempts = attempts;
        this.nextAttemptAt = nextAttemptAt;
    }

    public long getId() {
        return id;
    }

    public String getChannelId() {
        return channelId;
    }

    public String getGuildId() {
        return guildId;
    }

    public String getDesiredName() {
        return desiredName;
    }

    public int getPriority() {
        return priority;
    }

    public int getAttempts() {
        return attempts;
    }

    public long getNextAttemptAt() {
        return nextAttemptAt;
    }
}
