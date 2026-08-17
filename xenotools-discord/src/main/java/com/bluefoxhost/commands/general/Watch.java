package com.bluefoxhost.commands.general;

import com.bluefoxhost.commands.Command;
import com.bluefoxhost.services.WatchService;
import com.bluefoxhost.util.CustomEmbedBuilder;
import com.bluefoxhost.util.DiscordTimestamps;
import com.bluefoxhost.util.SecretBox;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;
import net.dv8tion.jda.api.interactions.commands.build.SubcommandData;
import org.json.JSONObject;

import java.net.IDN;
import java.net.InetAddress;
import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

public class Watch extends Command {
    private static final Pattern DOMAIN_PATTERN = Pattern.compile("(?=.{1,253}$)(?:[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?\\.)+[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?");

    public Watch() {
        super(Commands.slash("watch", "Premium recurring network watches")
                .addSubcommands(
                        new SubcommandData("http", "Watch an HTTP endpoint")
                                .addOptions(
                                        new OptionData(OptionType.STRING, "url", "Public URL", true),
                                        new OptionData(OptionType.INTEGER, "interval_minutes", "Interval from 5 to 1440 minutes", true),
                                        notifyOption(),
                                        new OptionData(OptionType.STRING, "webhook_url", "Discord webhook URL for webhook notifications", false),
                                        new OptionData(OptionType.INTEGER, "expected_status", "Expected HTTP status", false)
                                ),
                        new SubcommandData("ssl", "Watch TLS certificate expiry")
                                .addOptions(
                                        new OptionData(OptionType.STRING, "domain", "Public domain", true),
                                        new OptionData(OptionType.INTEGER, "threshold_days", "Alert threshold from 1 to 90 days", true),
                                        new OptionData(OptionType.INTEGER, "interval_hours", "Interval from 1 to 168 hours", true),
                                        notifyOption(),
                                        new OptionData(OptionType.STRING, "webhook_url", "Discord webhook URL for webhook notifications", false)
                                ),
                        new SubcommandData("port", "Watch a TCP port")
                                .addOptions(
                                        new OptionData(OptionType.STRING, "target", "Public IP address or domain", true),
                                        new OptionData(OptionType.INTEGER, "port", "TCP port from 1 to 65535", true),
                                        new OptionData(OptionType.INTEGER, "interval_minutes", "Interval from 5 to 1440 minutes", true),
                                        notifyOption(),
                                        new OptionData(OptionType.STRING, "webhook_url", "Discord webhook URL for webhook notifications", false)
                                ),
                        new SubcommandData("list", "List watches in this server"),
                        new SubcommandData("useragent", "Show the HTTP user agent used by website watches"),
                        action("pause"), action("resume"), action("delete"), action("test")
                ));
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        if (!requirePremiumNetwork(event)) return;
        if (event.getGuild() == null) {
            error(event, "error.guild_only");
            return;
        }
        String sub = event.getSubcommandName();
        if ("http".equals(sub)) createHttp(event);
        else if ("ssl".equals(sub)) createSsl(event);
        else if ("port".equals(sub)) createPort(event);
        else if ("list".equals(sub)) list(event);
        else if ("useragent".equals(sub)) userAgent(event);
        else if ("pause".equals(sub)) setEnabled(event, false);
        else if ("resume".equals(sub)) setEnabled(event, true);
        else if ("delete".equals(sub)) delete(event);
        else if ("test".equals(sub)) test(event);
        else event.replyEmbeds(CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, "watch.unknown_subcommand")).build()).setEphemeral(true).queue();
    }

    private void createHttp(SlashCommandInteractionEvent event) {
        URI uri = normalizeUrl(event.getOption("url").getAsString());
        int interval = clamp(event.getOption("interval_minutes").getAsInt(), 5, 1440);
        int expected = event.getOption("expected_status") == null ? 0 : event.getOption("expected_status").getAsInt();
        if (uri == null || (expected != 0 && (expected < 100 || expected > 599)) || !validNotify(event)) {
            error(event, "watch.invalid");
            return;
        }
        if (!isOwnerUser(event) && !publicHost(uri.getHost())) {
            error(event, "net.private_target");
            return;
        }
        JSONObject config = new JSONObject().put("url", uri.toString()).put("expected_status", expected);
        create(event, "http", config, TimeUnit.MINUTES.toMillis(interval));
    }

    private void createSsl(SlashCommandInteractionEvent event) {
        String host = normalizeHost(event.getOption("domain").getAsString());
        int threshold = clamp(event.getOption("threshold_days").getAsInt(), 1, 90);
        int hours = clamp(event.getOption("interval_hours").getAsInt(), 1, 168);
        if (host == null || !DOMAIN_PATTERN.matcher(host).matches() || !validNotify(event)) {
            error(event, "watch.invalid");
            return;
        }
        if (!isOwnerUser(event) && !publicHost(host)) {
            error(event, "net.private_target");
            return;
        }
        JSONObject config = new JSONObject().put("domain", host).put("port", 443).put("threshold_days", threshold);
        create(event, "ssl", config, TimeUnit.HOURS.toMillis(hours));
    }

    private void createPort(SlashCommandInteractionEvent event) {
        String target = normalizeHost(event.getOption("target").getAsString());
        int port = event.getOption("port").getAsInt();
        int interval = clamp(event.getOption("interval_minutes").getAsInt(), 5, 1440);
        if (target == null || port < 1 || port > 65535 || !validNotify(event)) {
            error(event, "watch.invalid");
            return;
        }
        if (!isOwnerUser(event) && !publicHost(target)) {
            error(event, "net.private_target");
            return;
        }
        JSONObject config = new JSONObject().put("target", target).put("port", port);
        create(event, "port", config, TimeUnit.MINUTES.toMillis(interval));
    }

    private void create(SlashCommandInteractionEvent event, String type, JSONObject config, long intervalMillis) {
        long now = System.currentTimeMillis();
        String notify = event.getOption("notify").getAsString();
        String webhook = event.getOption("webhook_url") == null ? null : event.getOption("webhook_url").getAsString().trim();
        if (webhook != null && !webhook.isEmpty()) {
            webhook = SecretBox.encrypt(webhook);
        }
        com.bluefoxhost.models.Watch watch = new com.bluefoxhost.models.Watch(0L, event.getGuild().getId(), event.getUser().getId(), type,
                config.toString(), notify, webhook, intervalMillis, now + intervalMillis, null, null, true, now, now);
        long id = database().createWatch(watch);
        if (id <= 0L) {
            error(event, "watch.create_failed");
            return;
        }
        event.replyEmbeds(CustomEmbedBuilder.success(tr(event, "watch.created_title"), tr(event, "watch.created_desc", id, type, DiscordTimestamps.localAndRelative(now + intervalMillis))).build())
                .setEphemeral(true).queue();
    }

    private void list(SlashCommandInteractionEvent event) {
        List<com.bluefoxhost.models.Watch> all = database().getGuildWatches(event.getGuild().getId());
        StringBuilder body = new StringBuilder();
        for (com.bluefoxhost.models.Watch watch : all) {
            if (!canManage(event, watch)) continue;
            body.append("`#").append(watch.getId()).append("` ")
                    .append(watch.isEnabled() ? "enabled" : "paused")
                    .append(" `").append(watch.getType()).append("` ")
                    .append(DiscordTimestamps.localAndRelative(watch.getNextRunAt()))
                    .append(" - ").append(watch.getLastStatus() == null ? "pending" : watch.getLastStatus())
                    .append("\n");
        }
        event.replyEmbeds(new CustomEmbedBuilder().setTitle(tr(event, "watch.list_title")).setDescription(body.length() == 0 ? tr(event, "watch.list_empty") : body.toString()).build())
                .setEphemeral(true).queue();
    }

    private void userAgent(SlashCommandInteractionEvent event) {
        event.replyEmbeds(new CustomEmbedBuilder()
                        .setTitle(tr(event, "watch.useragent_title"))
                        .setDescription(tr(event, "watch.useragent_desc", watches().userAgent()))
                        .build())
                .setEphemeral(true)
                .queue();
    }

    private void setEnabled(SlashCommandInteractionEvent event, boolean enabled) {
        com.bluefoxhost.models.Watch watch = ownedWatch(event);
        if (watch == null) return;
        database().setWatchEnabled(watch.getId(), enabled);
        event.replyEmbeds(CustomEmbedBuilder.success(tr(event, "common.success"), enabled ? tr(event, "watch.resumed") : tr(event, "watch.paused")).build()).setEphemeral(true).queue();
    }

    private void delete(SlashCommandInteractionEvent event) {
        com.bluefoxhost.models.Watch watch = ownedWatch(event);
        if (watch == null) return;
        database().deleteWatch(watch.getId());
        event.replyEmbeds(CustomEmbedBuilder.success(tr(event, "common.success"), tr(event, "watch.deleted")).build()).setEphemeral(true).queue();
    }

    private void test(SlashCommandInteractionEvent event) {
        com.bluefoxhost.models.Watch watch = ownedWatch(event);
        if (watch == null) return;
        event.deferReply(true).queue();
        WatchService.WatchResult result = watches().runCheck(watch);
        watches().sendTestNotification(watch, result);
        event.getHook().editOriginalEmbeds(new CustomEmbedBuilder()
                .setTitle(tr(event, "watch.test_title"))
                .setDescription(result.status + ": " + result.summary + "\n\n" + tr(event, "watch.useragent_hint"))
                .build()).queue();
    }

    private com.bluefoxhost.models.Watch ownedWatch(SlashCommandInteractionEvent event) {
        long id = event.getOption("id").getAsLong();
        com.bluefoxhost.models.Watch watch = database().getWatch(id);
        if (watch == null || event.getGuild() == null || !event.getGuild().getId().equals(watch.getGuildId()) || !canManage(event, watch)) {
            error(event, "watch.not_found");
            return null;
        }
        return watch;
    }

    private boolean canManage(SlashCommandInteractionEvent event, com.bluefoxhost.models.Watch watch) {
        return isOwnerUser(event)
                || event.getUser().getId().equals(watch.getCreatorUserId())
                || (event.getMember() != null && event.getMember().hasPermission(Permission.MANAGE_SERVER));
    }

    private boolean validNotify(SlashCommandInteractionEvent event) {
        String notify = event.getOption("notify").getAsString();
        String webhook = event.getOption("webhook_url") == null ? "" : event.getOption("webhook_url").getAsString().trim();
        return "dm".equals(notify) || ("webhook".equals(notify) && webhook.startsWith("https://discord.com/api/webhooks/"));
    }

    private void error(SlashCommandInteractionEvent event, String key) {
        event.replyEmbeds(CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, key)).build()).setEphemeral(true).queue();
    }

    private URI normalizeUrl(String input) {
        try {
            URI uri = URI.create(input.contains("://") ? input : "https://" + input);
            String scheme = uri.getScheme().toLowerCase(Locale.ROOT);
            if (!"http".equals(scheme) && !"https".equals(scheme) || uri.getHost() == null) return null;
            return new URI(scheme, null, IDN.toASCII(uri.getHost().toLowerCase(Locale.ROOT)), uri.getPort(), uri.getPath(), uri.getQuery(), null);
        } catch (Exception e) {
            return null;
        }
    }

    private String normalizeHost(String input) {
        try {
            URI uri = URI.create(input.contains("://") ? input : "http://" + input);
            return uri.getHost() == null ? null : IDN.toASCII(uri.getHost().toLowerCase(Locale.ROOT));
        } catch (Exception e) {
            return null;
        }
    }

    private boolean publicHost(String host) {
        if (host == null || "localhost".equals(host) || host.endsWith(".localhost") || host.endsWith(".local")) return false;
        try {
            for (InetAddress address : InetAddress.getAllByName(host)) {
                if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress() || address.isSiteLocalAddress() || address.isMulticastAddress()) return false;
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static OptionData notifyOption() {
        return new OptionData(OptionType.STRING, "notify", "Notification target", true)
                .addChoice("dm", "dm")
                .addChoice("webhook", "webhook");
    }

    private static SubcommandData action(String name) {
        return new SubcommandData(name, name + " a watch").addOption(OptionType.INTEGER, "id", "Watch ID", true);
    }
}
