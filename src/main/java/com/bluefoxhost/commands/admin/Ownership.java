package com.bluefoxhost.commands.admin;

import com.bluefoxhost.commands.Command;
import com.bluefoxhost.services.CounterService;
import com.bluefoxhost.services.DatabaseService;
import com.bluefoxhost.services.discord.ShardSnapshot;
import com.bluefoxhost.util.CustomEmbedBuilder;
import io.github.cdimascio.dotenv.Dotenv;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.CommandData;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;
import net.dv8tion.jda.api.interactions.commands.build.SubcommandData;

import java.awt.Color;
import java.text.SimpleDateFormat;
import java.util.Comparator;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.stream.Collectors;

public class Ownership extends Command {
    private static final int DEFAULT_GUILD_LIST_LIMIT = 10;
    private static final int MAX_GUILD_LIST_LIMIT = 25;
    private final String ownerUserId;

    public Ownership() {
        super(Commands.slash("ownership", "Owner-only server management")
                .addSubcommands(
                        new SubcommandData("grant_premium", "Grant premium to a guild")
                                .addOptions(new OptionData(OptionType.STRING, "guild_id", "Guild ID", true)),
                        new SubcommandData("remove_premium", "Remove premium from a guild")
                                .addOptions(new OptionData(OptionType.STRING, "guild_id", "Guild ID", true)),
                        new SubcommandData("guild_info", "Show details for one guild")
                                .addOptions(new OptionData(OptionType.STRING, "guild_id", "Guild ID", true)),
                        new SubcommandData("guild_list", "List top guilds")
                                .addOptions(
                                        new OptionData(OptionType.INTEGER, "limit", "How many guilds to include (1-25)", false),
                                        new OptionData(OptionType.STRING, "sort", "Sort type", false)
                                                .addChoice("members", "members")
                                                .addChoice("counters", "counters")
                                                .addChoice("boosts", "boosts")
                                ),
                        new SubcommandData("counter_queue_status", "Show counter queue worker status"),
                        new SubcommandData("counter_worker_pause", "Pause the local counter queue worker"),
                        new SubcommandData("counter_worker_resume", "Resume the local counter queue worker"),
                        new SubcommandData("shard_status", "Show shard status summary"),
                        new SubcommandData("shard_status_detail", "Show detailed status for one shard")
                                .addOptions(new OptionData(OptionType.INTEGER, "shard_id", "Shard ID", true)),
                        new SubcommandData("shard_reconnect", "Reconnect one shard")
                                .addOptions(new OptionData(OptionType.INTEGER, "shard_id", "Shard ID", true)),
                        new SubcommandData("ban_guild", "Block a guild from using the bot")
                                .addOptions(new OptionData(OptionType.STRING, "guild_id", "Guild ID", true)),
                        new SubcommandData("unban_guild", "Remove a guild ban")
                                .addOptions(new OptionData(OptionType.STRING, "guild_id", "Guild ID", true))
                ));

        Dotenv dotenv = Dotenv.load();
        String configured = dotenv.get("OWNER_USER_ID");
        if (configured == null || configured.trim().isEmpty()) {
            configured = dotenv.get("BOT_OWNER_ID", "");
        }
        this.ownerUserId = configured;
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        if (ownerUserId == null || ownerUserId.trim().isEmpty() || !ownerUserId.equals(event.getUser().getId())) {
            CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                    .setTitle(tr(event, "common.error"))
                    .setDescription(tr(event, "ownership.denied"))
                    .setColor(Color.RED);
            event.replyEmbeds(embedBuilder.build()).setEphemeral(true).queue();
            return;
        }

        event.deferReply(true).queue();
        DatabaseService db = database();
        String subcommand = event.getSubcommandName();

        if ("grant_premium".equals(subcommand)) {
            String guildId = requiredGuildId(event);
            db.setGuildPremium(guildId, true);
            CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                    .setTitle(tr(event, "ownership.grant_title"))
                    .setDescription(tr(event, "ownership.grant_desc", guildId));
            event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
            return;
        }

        if ("remove_premium".equals(subcommand)) {
            String guildId = requiredGuildId(event);
            db.setGuildPremium(guildId, false);
            CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                    .setTitle(tr(event, "ownership.remove_title"))
                    .setDescription(tr(event, "ownership.remove_desc", guildId));
            event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
            return;
        }

        if ("ban_guild".equals(subcommand)) {
            String guildId = requiredGuildId(event);
            db.setGuildBanned(guildId, true);
            CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                    .setTitle(tr(event, "ownership.ban_title"))
                    .setDescription(tr(event, "ownership.ban_desc", guildId));
            event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
            return;
        }

        if ("unban_guild".equals(subcommand)) {
            String guildId = requiredGuildId(event);
            db.setGuildBanned(guildId, false);
            CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                    .setTitle(tr(event, "ownership.unban_title"))
                    .setDescription(tr(event, "ownership.unban_desc", guildId));
            event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
            return;
        }

        if ("guild_info".equals(subcommand)) {
            handleGuildInfo(event, db);
            return;
        }

        if ("guild_list".equals(subcommand)) {
            handleGuildList(event, db);
            return;
        }
        if ("counter_queue_status".equals(subcommand)) {
            handleCounterQueueStatus(event);
            return;
        }
        if ("counter_worker_pause".equals(subcommand)) {
            counters().setWorkerPaused(true);
            CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                    .setTitle(tr(event, "ownership.counter_worker_pause_title"))
                    .setDescription(tr(event, "ownership.counter_worker_pause_desc"));
            event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
            return;
        }
        if ("counter_worker_resume".equals(subcommand)) {
            counters().setWorkerPaused(false);
            CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                    .setTitle(tr(event, "ownership.counter_worker_resume_title"))
                    .setDescription(tr(event, "ownership.counter_worker_resume_desc"));
            event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
            return;
        }
        if ("shard_status".equals(subcommand)) {
            handleShardStatus(event);
            return;
        }
        if ("shard_status_detail".equals(subcommand)) {
            handleShardStatusDetail(event);
            return;
        }
        if ("shard_reconnect".equals(subcommand)) {
            handleShardReconnect(event);
            return;
        }

        CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                .setTitle(tr(event, "common.error"))
                .setDescription(tr(event, "ownership.unknown_subcommand"))
                .setColor(Color.RED);
        event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
    }

    private void handleShardStatus(SlashCommandInteractionEvent event) {
        Map<Integer, ShardSnapshot> snapshots = discord().shardSnapshots();
        if (snapshots == null) {
            snapshots = Collections.emptyMap();
        }
        int total = Math.max(1, discord().shardTotal());
        int local = snapshots.size();
        int unavailable = Math.max(0, total - local);
        int ready = 0;
        int guilds = 0;
        long pingTotal = 0L;
        int pingCount = 0;
        StringBuilder shardList = new StringBuilder();
        List<Integer> sortedIds = snapshots.keySet().stream().sorted().collect(Collectors.toList());
        for (int shardId : sortedIds) {
            ShardSnapshot snapshot = snapshots.get(shardId);
            if (snapshot == null) {
                continue;
            }
            if ("CONNECTED".equalsIgnoreCase(snapshot.getStatus())) {
                ready++;
            }
            guilds += snapshot.getGuildCount();
            if (snapshot.getGatewayPing() >= 0) {
                pingTotal += snapshot.getGatewayPing();
                pingCount++;
            }
            if (shardList.length() > 0) {
                shardList.append(", ");
            }
            shardList.append(shardId).append(":").append(snapshot.getStatus());
        }
        long avgPing = pingCount == 0 ? 0L : (pingTotal / pingCount);

        CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                .setTitle(tr(event, "ownership.shard_status_title"))
                .setDescription(tr(event, "ownership.shard_status_desc"))
                .setField(tr(event, "ownership.shard_status_total"), String.valueOf(total), true)
                .setField(tr(event, "ownership.shard_status_local"), String.valueOf(local), true)
                .setField(tr(event, "ownership.shard_status_unavailable"), String.valueOf(unavailable), true)
                .setField(tr(event, "ownership.shard_status_ready"), ready + "/" + local, true)
                .setField(tr(event, "ownership.shard_status_guilds"), String.valueOf(guilds), true)
                .setField(tr(event, "ownership.shard_status_avg_ping"), avgPing + " ms", true)
                .setField(tr(event, "ownership.shard_status_local_ids"), discord().localShardIds().toString(), true)
                .setField(tr(event, "ownership.shard_status_states"), shardList.length() == 0 ? tr(event, "common.none") : shardList.toString(), false);
        event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
    }

    private void handleShardStatusDetail(SlashCommandInteractionEvent event) {
        int shardId = event.getOption("shard_id") == null ? -1 : (int) event.getOption("shard_id").getAsLong();
        Map<Integer, ShardSnapshot> snapshots = discord().shardSnapshots();
        ShardSnapshot snapshot = snapshots == null ? null : snapshots.get(shardId);
        if (snapshot == null) {
            CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                    .setTitle(tr(event, "common.error"))
                    .setDescription(tr(event, "ownership.shard_status_missing", shardId))
                    .setColor(Color.RED);
            event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
            return;
        }

        long startedAt = snapshot.getStartedAtMs();
        long readyAt = snapshot.getLastReadyAtMs();
        long uptime = Math.max(0L, System.currentTimeMillis() - startedAt);
        CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                .setTitle(tr(event, "ownership.shard_status_detail_title", shardId))
                .setField(tr(event, "ownership.shard_status_total"), String.valueOf(snapshot.getShardTotal()), true)
                .setField(tr(event, "ownership.shard_status_state"), snapshot.getStatus(), true)
                .setField(tr(event, "ownership.shard_status_guilds"), String.valueOf(snapshot.getGuildCount()), true)
                .setField(tr(event, "ownership.shard_status_avg_ping"), snapshot.getGatewayPing() + " ms", true)
                .setField(tr(event, "ownership.counter_queue_started_at"), formatUtc(startedAt), true)
                .setField(tr(event, "ownership.counter_queue_uptime"), formatDuration(uptime), true)
                .setField(tr(event, "ownership.shard_status_last_ready"), readyAt <= 0 ? tr(event, "common.none") : formatUtc(readyAt), true);
        event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
    }

    private void handleShardReconnect(SlashCommandInteractionEvent event) {
        int shardId = event.getOption("shard_id") == null ? -1 : (int) event.getOption("shard_id").getAsLong();
        boolean accepted = discord().reconnectShard(shardId);
        CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                .setTitle(accepted ? tr(event, "ownership.shard_reconnect_title") : tr(event, "common.error"))
                .setDescription(accepted
                        ? tr(event, "ownership.shard_reconnect_desc", shardId)
                        : tr(event, "ownership.shard_reconnect_unsupported"))
                .setColor(accepted ? Color.GREEN : Color.RED);
        event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
    }

    private void handleCounterQueueStatus(SlashCommandInteractionEvent event) {
        CounterService.QueueStatus status = counters().queueStatus();

        CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                .setTitle(tr(event, "ownership.counter_queue_title"))
                .setDescription(
                        tr(event, "ownership.counter_queue_runtime_note")
                                + "\n\n"
                                + tr(event, "ownership.counter_queue_field_guide")
                )
                .setField(tr(event, "ownership.counter_queue_pending"), String.valueOf(status.getPending()), true)
                .setField(tr(event, "ownership.counter_queue_processing"), String.valueOf(status.getProcessing()), true)
                .setField(tr(event, "ownership.counter_queue_started_at"), formatUtc(status.getStartedAtMs()), true)
                .setField(tr(event, "ownership.counter_queue_uptime"), formatDuration(status.getUptimeMs()), true)
                .setField(tr(event, "ownership.counter_queue_tokens"), String.format("%.2f", status.getTokens()), true)
                .setField(tr(event, "ownership.counter_queue_retry_pressure"), String.format("%.2f", status.getRetryPressure()), true)
                .setField(tr(event, "ownership.counter_queue_scanned"), String.valueOf(status.getScanned()), true)
                .setField(tr(event, "ownership.counter_queue_enqueued"), String.valueOf(status.getEnqueued()), true)
                .setField(tr(event, "ownership.counter_queue_noop"), String.valueOf(status.getNoop()), true)
                .setField(tr(event, "ownership.counter_queue_applied"), String.valueOf(status.getApplied()), true)
                .setField(tr(event, "ownership.counter_queue_retried"), String.valueOf(status.getRetried()), true)
                .setField(tr(event, "ownership.counter_queue_dropped"), String.valueOf(status.getDropped()), true)
                .setField(tr(event, "ownership.counter_queue_cooldown_cache"), String.valueOf(status.getCooldownCacheSize()), true)
                .setField(tr(event, "ownership.counter_queue_ban_cache"), String.valueOf(status.getBanCacheSize()), true)
                .setField(tr(event, "ownership.counter_queue_paused"), String.valueOf(status.isWorkerPaused()), true)
                .setField(tr(event, "ownership.counter_queue_worker"), status.getWorkerId(), false);
        event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
    }

    private void handleGuildInfo(SlashCommandInteractionEvent event, DatabaseService db) {
        String guildId = requiredGuildId(event);
        Guild guild = event.getJDA().getGuildById(guildId);

        String name = guild == null ? tr(event, "common.unknown") : guild.getName();
        int memberCount = guild == null ? 0 : guild.getMemberCount();
        int boosts = guild == null ? 0 : guild.getBoostCount();
        int counters = guild == null ? 0 : db.getCounters(guild).size();
        boolean premium = db.isGuildPremium(guildId);
        Long premiumExpiresAt = db.getPremiumExpiresAt(guildId);
        boolean banned = db.isGuildBanned(guildId);
        String language = db.getGuildLanguage(guildId);
        String expiresText = premiumExpiresAt == null ? tr(event, "premium.expires_never") : formatUtc(premiumExpiresAt);

        CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                .setTitle(tr(event, "ownership.guild_info_title"))
                .setDescription(tr(event, "ownership.guild_info_desc", guildId))
                .setField(tr(event, "ownership.guild_info_name"), name, true)
                .setField(tr(event, "ownership.guild_info_members"), String.valueOf(memberCount), true)
                .setField(tr(event, "ownership.guild_info_boosts"), String.valueOf(boosts), true)
                .setField(tr(event, "ownership.guild_info_counters"), String.valueOf(counters), true)
                .setField(tr(event, "ownership.guild_info_premium"), String.valueOf(premium), true)
                .setField(tr(event, "ownership.guild_info_banned"), String.valueOf(banned), true)
                .setField(tr(event, "ownership.guild_info_language"), language, true)
                .setField(tr(event, "ownership.guild_info_expires"), premium ? expiresText : tr(event, "premium.expires_not_active"), false);
        event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
    }

    private void handleGuildList(SlashCommandInteractionEvent event, DatabaseService db) {
        int requested = event.getOption("limit") == null ? DEFAULT_GUILD_LIST_LIMIT : (int) event.getOption("limit").getAsLong();
        int limit = Math.max(1, Math.min(MAX_GUILD_LIST_LIMIT, requested));
        String sort = event.getOption("sort") == null ? "members" : event.getOption("sort").getAsString().toLowerCase(Locale.ROOT);

        List<Guild> guilds = event.getJDA().getGuilds();
        Comparator<Guild> comparator;
        if ("counters".equals(sort)) {
            comparator = Comparator.comparingInt((Guild g) -> db.getCounters(g).size()).reversed();
        } else if ("boosts".equals(sort)) {
            comparator = Comparator.comparingInt(Guild::getBoostCount).reversed();
        } else {
            comparator = Comparator.comparingInt(Guild::getMemberCount).reversed();
            sort = "members";
        }

        List<Guild> topGuilds = guilds.stream()
                .sorted(comparator.thenComparing(Guild::getName))
                .limit(limit)
                .collect(Collectors.toList());

        StringBuilder body = new StringBuilder();
        int index = 1;
        for (Guild guild : topGuilds) {
            int counters = db.getCounters(guild).size();
            boolean premium = db.isGuildPremium(guild);
            body.append(index)
                    .append(". **")
                    .append(guild.getName())
                    .append("** (`")
                    .append(guild.getId())
                    .append("`) | ")
                    .append(tr(event, "ownership.guild_list_members"))
                    .append(": ")
                    .append(guild.getMemberCount())
                    .append(" | ")
                    .append(tr(event, "ownership.guild_list_boosts"))
                    .append(": ")
                    .append(guild.getBoostCount())
                    .append(" | ")
                    .append(tr(event, "ownership.guild_list_counters"))
                    .append(": ")
                    .append(counters)
                    .append(" | ")
                    .append(tr(event, "ownership.guild_list_premium"))
                    .append(": ")
                    .append(premium)
                    .append("\n");
            index++;
        }

        if (topGuilds.isEmpty()) {
            body.append(tr(event, "ownership.guild_list_empty"));
        }

        CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                .setTitle(tr(event, "ownership.guild_list_title"))
                .setDescription(body.toString().trim())
                .setField(tr(event, "ownership.guild_list_total"), String.valueOf(guilds.size()), true)
                .setField(tr(event, "ownership.guild_list_sort"), sort, true)
                .setField(tr(event, "ownership.guild_list_limit"), String.valueOf(limit), true);
        event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
    }

    private static String requiredGuildId(SlashCommandInteractionEvent event) {
        return event.getOption("guild_id").getAsString();
    }

    private static String formatUtc(long millis) {
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd HH:mm 'UTC'");
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        return format.format(new Date(millis));
    }

    private static String formatDuration(long millis) {
        long totalSeconds = Math.max(0L, millis / 1000L);
        long days = totalSeconds / 86400L;
        long hours = (totalSeconds % 86400L) / 3600L;
        long minutes = (totalSeconds % 3600L) / 60L;
        long seconds = totalSeconds % 60L;
        return days + "d " + hours + "h " + minutes + "m " + seconds + "s";
    }
}
