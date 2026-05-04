package com.bluefoxhost.models;

public class Watch {
    private final long id;
    private final String guildId;
    private final String creatorUserId;
    private final String type;
    private final String targetConfig;
    private final String notifyMethod;
    private final String webhookUrl;
    private final long intervalMillis;
    private final long nextRunAt;
    private final String lastStatus;
    private final String lastSummary;
    private final boolean enabled;
    private final long createdAt;
    private final long updatedAt;

    public Watch(long id, String guildId, String creatorUserId, String type, String targetConfig, String notifyMethod, String webhookUrl,
                 long intervalMillis, long nextRunAt, String lastStatus, String lastSummary, boolean enabled, long createdAt, long updatedAt) {
        this.id = id;
        this.guildId = guildId;
        this.creatorUserId = creatorUserId;
        this.type = type;
        this.targetConfig = targetConfig;
        this.notifyMethod = notifyMethod;
        this.webhookUrl = webhookUrl;
        this.intervalMillis = intervalMillis;
        this.nextRunAt = nextRunAt;
        this.lastStatus = lastStatus;
        this.lastSummary = lastSummary;
        this.enabled = enabled;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public long getId() { return id; }
    public String getGuildId() { return guildId; }
    public String getCreatorUserId() { return creatorUserId; }
    public String getType() { return type; }
    public String getTargetConfig() { return targetConfig; }
    public String getNotifyMethod() { return notifyMethod; }
    public String getWebhookUrl() { return webhookUrl; }
    public long getIntervalMillis() { return intervalMillis; }
    public long getNextRunAt() { return nextRunAt; }
    public String getLastStatus() { return lastStatus; }
    public String getLastSummary() { return lastSummary; }
    public boolean isEnabled() { return enabled; }
    public long getCreatedAt() { return createdAt; }
    public long getUpdatedAt() { return updatedAt; }
}
