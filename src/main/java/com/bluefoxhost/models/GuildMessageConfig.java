package com.bluefoxhost.models;

public class GuildMessageConfig {
    private final String guildId;
    private final String type;
    private final boolean enabled;
    private final String channelId;
    private final String title;
    private final String description;
    private final String color;
    private final String thumbnailUrl;
    private final String imageUrl;
    private final String footer;

    public GuildMessageConfig(
            String guildId,
            String type,
            boolean enabled,
            String channelId,
            String title,
            String description,
            String color,
            String thumbnailUrl,
            String imageUrl,
            String footer
    ) {
        this.guildId = guildId;
        this.type = type;
        this.enabled = enabled;
        this.channelId = channelId;
        this.title = title;
        this.description = description;
        this.color = color;
        this.thumbnailUrl = thumbnailUrl;
        this.imageUrl = imageUrl;
        this.footer = footer;
    }

    public String getGuildId() {
        return guildId;
    }

    public String getType() {
        return type;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public String getChannelId() {
        return channelId;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public String getColor() {
        return color;
    }

    public String getThumbnailUrl() {
        return thumbnailUrl;
    }

    public String getImageUrl() {
        return imageUrl;
    }

    public String getFooter() {
        return footer;
    }
}
