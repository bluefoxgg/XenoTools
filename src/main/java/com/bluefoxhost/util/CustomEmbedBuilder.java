package com.bluefoxhost.util;

import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.entities.MessageEmbed;

import java.awt.Color;
import java.time.Instant;
import java.time.temporal.TemporalAccessor;
import java.util.List;

public class CustomEmbedBuilder extends EmbedBuilder {
    public static final Color COLOR_PRIMARY = new Color(88, 101, 242);
    public static final Color COLOR_SUCCESS = new Color(35, 165, 90);
    public static final Color COLOR_WARNING = new Color(240, 178, 50);
    public static final Color COLOR_ERROR = new Color(237, 66, 69);

    public CustomEmbedBuilder() {
        super();
        setFooter(AppInfo.footerText());
        setColor(COLOR_PRIMARY);
        super.setTimestamp(Instant.now());
    }

    public static CustomEmbedBuilder info(String title, String description) {
        return styled(COLOR_PRIMARY, title, description);
    }

    public static CustomEmbedBuilder success(String title, String description) {
        return styled(COLOR_SUCCESS, title, description);
    }

    public static CustomEmbedBuilder warning(String title, String description) {
        return styled(COLOR_WARNING, title, description);
    }

    public static CustomEmbedBuilder error(String title, String description) {
        return styled(COLOR_ERROR, title, description);
    }

    private static CustomEmbedBuilder styled(Color color, String title, String description) {
        return new CustomEmbedBuilder()
                .setColor(color)
                .setTitleIfPresent(title)
                .setDescriptionIfPresent(description);
    }

    public CustomEmbedBuilder setTitle(String title) {
        super.setTitle(title);
        return this;
    }

    public CustomEmbedBuilder setTitle(String title, String url) {
        super.setTitle(title, url);
        return this;
    }

    public CustomEmbedBuilder setTitleIfPresent(String title, String url) {
        if (!isBlank(title)) {
            if (isBlank(url)) {
                super.setTitle(title);
            } else {
                super.setTitle(title, url);
            }
        }
        return this;
    }

    public CustomEmbedBuilder setTitleIfPresent(String title) {
        if (!isBlank(title)) {
            super.setTitle(title);
        }
        return this;
    }

    public CustomEmbedBuilder setDescription(String content) {
        super.setDescription(content);
        return this;
    }

    public CustomEmbedBuilder setDescriptionIfPresent(String content) {
        if (!isBlank(content)) {
            super.setDescription(content);
        }
        return this;
    }

    public CustomEmbedBuilder setField(String name, String value, boolean inline) {
        super.addField(name, value, inline);
        return this;
    }

    public CustomEmbedBuilder setFieldIfPresent(String name, String value, boolean inline) {
        if (!isBlank(name) && !isBlank(value)) {
            super.addField(name, value, inline);
        }
        return this;
    }

    public CustomEmbedBuilder setFields(List<MessageEmbed.Field> fields) {
        for (MessageEmbed.Field field : fields) {
            addField(field);
        }
        return this;
    }

    public CustomEmbedBuilder setThumbnail(String url) {
        super.setThumbnail(url);
        return this;
    }

    public CustomEmbedBuilder setThumbnailIfPresent(String url) {
        if (!isBlank(url)) {
            super.setThumbnail(url);
        }
        return this;
    }

    public CustomEmbedBuilder setImage(String url) {
        super.setImage(url);
        return this;
    }

    public CustomEmbedBuilder setImageIfPresent(String url) {
        if (!isBlank(url)) {
            super.setImage(url);
        }
        return this;
    }

    public CustomEmbedBuilder setColor(Color color) {
        super.setColor(color);
        return this;
    }

    public CustomEmbedBuilder setFooter(String text) {
        super.setFooter(text);
        return this;
    }

    public CustomEmbedBuilder setFooterIfPresent(String text) {
        if (!isBlank(text)) {
            super.setFooter(text);
        }
        return this;
    }

    public CustomEmbedBuilder setTimestamp(TemporalAccessor temporal) {
        super.setTimestamp(temporal);
        return this;
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
