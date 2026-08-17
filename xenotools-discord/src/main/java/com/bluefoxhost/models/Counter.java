package com.bluefoxhost.models;

public class Counter {
    private String type;
    private String channelId;
    private String guildId;
    private String channelKind;

    public Counter(String type, String channelId, String guildId) {
        this(type, channelId, guildId, "voice");
    }

    public Counter(String type, String channelId, String guildId, String channelKind) {
        this.type = type;
        this.channelId = channelId;
        this.guildId = guildId;
        this.channelKind = channelKind == null || channelKind.trim().isEmpty() ? "voice" : channelKind;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getType() {
        return this.type;
    }

    public void setChannelId(String channelId) {
        this.channelId = channelId;
    }

    public String getChannelId() {
        return this.channelId;
    }

    public void setGuildId(String guildId) {
        this.guildId = guildId;
    }

    public String getGuildId() {
        return this.guildId;
    }

    public void setChannelKind(String channelKind) {
        this.channelKind = channelKind;
    }

    public String getChannelKind() {
        return this.channelKind;
    }
}
