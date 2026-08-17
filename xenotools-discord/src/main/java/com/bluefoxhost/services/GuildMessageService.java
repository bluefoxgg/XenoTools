package com.bluefoxhost.services;

import com.bluefoxhost.models.GuildMessageConfig;
import com.bluefoxhost.util.CustomEmbedBuilder;
import com.bluefoxhost.util.LogHelper;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.entities.channel.middleman.GuildChannel;
import net.dv8tion.jda.api.entities.channel.middleman.MessageChannel;

import java.awt.Color;
import java.util.logging.Logger;

public final class GuildMessageService {
    private static final Logger LOGGER = LogHelper.getLogger(GuildMessageService.class);
    public static final String TYPE_WELCOME = "welcome";
    public static final String TYPE_LEAVE = "leave";

    private GuildMessageService() {
    }

    public static void sendConfiguredMessage(DatabaseService databaseService, Guild guild, User user, String type) {
        GuildMessageConfig config = databaseService.getGuildMessageConfig(guild, type);
        if (config == null || !config.isEnabled() || isBlank(config.getChannelId())) {
            return;
        }

        GuildChannel guildChannel = guild.getGuildChannelById(config.getChannelId());
        if (!(guildChannel instanceof MessageChannel)) {
            return;
        }
        if (!guild.getSelfMember().hasPermission(guildChannel, Permission.MESSAGE_SEND)) {
            LOGGER.warning("Configured " + type + " message channel is not writable"
                    + " | guild=" + guild.getId()
                    + " | channel=" + guildChannel.getId()
                    + " | missing=" + Permission.MESSAGE_SEND.getName());
            return;
        }
        if (!guild.getSelfMember().hasPermission(guildChannel, Permission.MESSAGE_EMBED_LINKS)) {
            LOGGER.warning("Configured " + type + " message channel cannot receive embeds"
                    + " | guild=" + guild.getId()
                    + " | channel=" + guildChannel.getId()
                    + " | missing=" + Permission.MESSAGE_EMBED_LINKS.getName());
            return;
        }

        MessageChannel channel = (MessageChannel) guildChannel;
        channel.sendMessageEmbeds(buildEmbed(guild, user, config).build()).queue(
                success -> {},
                failure -> {}
        );
    }

    public static CustomEmbedBuilder buildEmbed(Guild guild, User user, GuildMessageConfig config) {
        CustomEmbedBuilder embed = new CustomEmbedBuilder()
                .setTitle(render(defaultIfBlank(config.getTitle(), defaultTitle(config.getType())), guild, user))
                .setDescription(render(defaultIfBlank(config.getDescription(), defaultDescription(config.getType())), guild, user))
                .setThumbnailIfPresent(render(config.getThumbnailUrl(), guild, user))
                .setImageIfPresent(render(config.getImageUrl(), guild, user))
                .setFooterIfPresent(render(config.getFooter(), guild, user));

        Color color = parseColor(config.getColor());
        if (color != null) {
            embed.setColor(color);
        }
        return embed;
    }

    public static String render(String template, Guild guild, User user) {
        if (template == null) {
            return "";
        }

        String username = user == null ? "Unknown" : user.getName();
        String tag = user == null ? "Unknown" : user.getAsTag();
        String mention = user == null ? username : user.getAsMention();
        String userId = user == null ? "Unknown" : user.getId();
        String serverName = guild == null ? "this server" : guild.getName();
        String memberCount = guild == null ? "0" : String.valueOf(guild.getMemberCount());

        return template
                .replace("{user}", mention)
                .replace("{username}", username)
                .replace("{tag}", tag)
                .replace("{id}", userId)
                .replace("{server}", serverName)
                .replace("{member_count}", memberCount);
    }

    public static Color parseColor(String raw) {
        if (isBlank(raw)) {
            return null;
        }
        String normalized = raw.trim().toUpperCase();
        if (normalized.startsWith("#")) {
            normalized = normalized.substring(1);
        } else if (normalized.startsWith("0X")) {
            normalized = normalized.substring(2);
        }
        if (normalized.length() != 6) {
            return null;
        }
        try {
            return new Color(Integer.parseInt(normalized, 16));
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    public static String defaultTitle(String type) {
        if (TYPE_LEAVE.equals(type)) {
            return "Member Left";
        }
        return "Welcome";
    }

    public static String defaultDescription(String type) {
        if (TYPE_LEAVE.equals(type)) {
            return "{username} left {server}.";
        }
        return "Welcome {user} to {server}.";
    }

    private static String defaultIfBlank(String value, String fallback) {
        return isBlank(value) ? fallback : value;
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
