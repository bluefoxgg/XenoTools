package com.bluefoxhost.models;

public class Reminder {
    private final long id;
    private final String userId;
    private final String guildId;
    private final String channelId;
    private final String message;
    private final long triggerAt;
    private final String language;

    public Reminder(long id, String userId, String guildId, String channelId, String message, long triggerAt, String language) {
        this.id = id;
        this.userId = userId;
        this.guildId = guildId;
        this.channelId = channelId;
        this.message = message;
        this.triggerAt = triggerAt;
        this.language = language;
    }

    public long getId() {
        return id;
    }

    public String getUserId() {
        return userId;
    }

    public String getGuildId() {
        return guildId;
    }

    public String getChannelId() {
        return channelId;
    }

    public String getMessage() {
        return message;
    }

    public long getTriggerAt() {
        return triggerAt;
    }

    public String getLanguage() {
        return language;
    }
}
