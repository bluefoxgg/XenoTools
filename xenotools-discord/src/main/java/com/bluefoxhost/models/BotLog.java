package com.bluefoxhost.models;

public class BotLog {
    private final long id;
    private final long createdAt;
    private final String level;
    private final String logger;
    private final String message;
    private final String thrown;
    private final String context;

    public BotLog(long id, long createdAt, String level, String logger, String message, String thrown, String context) {
        this.id = id;
        this.createdAt = createdAt;
        this.level = level;
        this.logger = logger;
        this.message = message;
        this.thrown = thrown;
        this.context = context;
    }

    public long getId() {
        return id;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public String getLevel() {
        return level;
    }

    public String getLogger() {
        return logger;
    }

    public String getMessage() {
        return message;
    }

    public String getThrown() {
        return thrown;
    }

    public String getContext() {
        return context;
    }
}
