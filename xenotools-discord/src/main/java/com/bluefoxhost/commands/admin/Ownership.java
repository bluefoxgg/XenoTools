package com.bluefoxhost.commands.admin;

import com.bluefoxhost.commands.Command;
import com.bluefoxhost.models.BotLog;
import com.bluefoxhost.services.CounterService;
import com.bluefoxhost.services.DatabaseService;
import com.bluefoxhost.util.CustomEmbedBuilder;
import com.bluefoxhost.util.DiscordTimestamps;
import io.github.cdimascio.dotenv.Dotenv;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;
import net.dv8tion.jda.api.interactions.commands.build.SubcommandData;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

public class Ownership extends Command {
    private static final int DEFAULT_GUILD_LIST_LIMIT = 10;
    private static final int MAX_GUILD_LIST_LIMIT = 25;
    private static final int DEFAULT_LOG_LIMIT = 10;
    private static final int MAX_LOG_LIMIT = 25;
    private final String ownerUserId;

    public Ownership() {
        super(Commands.slash("owner", "Owner-only server management")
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
                        new SubcommandData("logs", "Show recent bot logs")
                                .addOptions(
                                        new OptionData(OptionType.STRING, "level", "Minimum log level", false)
                                                .addChoice("all", "all")
                                                .addChoice("info", "info")
                                                .addChoice("warn", "warn")
                                                .addChoice("error", "error"),
                                        new OptionData(OptionType.INTEGER, "count", "How many logs to show (1-25)", false)
                                ),
                        new SubcommandData("ban_guild", "Block a guild from using the bot")
                                .addOptions(new OptionData(OptionType.STRING, "guild_id", "Guild ID", true)),
                        new SubcommandData("unban_guild", "Remove a guild ban")
                                .addOptions(new OptionData(OptionType.STRING, "guild_id", "Guild ID", true))
                ));

        Dotenv dotenv = Dotenv.configure().ignoreIfMissing().load();
        String configured = dotenv.get("OWNER_USER_ID");
        if (configured == null || configured.trim().isEmpty()) {
            configured = dotenv.get("BOT_OWNER_ID", "");
        }
        this.ownerUserId = configured;
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        if (ownerUserId == null || ownerUserId.trim().isEmpty() || !ownerUserId.equals(event.getUser().getId())) {
            CustomEmbedBuilder embedBuilder = CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, "ownership.denied"));
            event.replyEmbeds(embedBuilder.build()).setEphemeral(true).queue();
            return;
        }

        event.deferReply(true).queue();
        DatabaseService db = database();
        String subcommand = event.getSubcommandName();

        if ("grant_premium".equals(subcommand)) {
            String guildId = requiredGuildId(event);
            db.setGuildPremium(guildId, true);
            CustomEmbedBuilder embedBuilder = CustomEmbedBuilder.success(
                    tr(event, "ownership.grant_title"),
                    tr(event, "ownership.grant_desc", guildId)
            );
            event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
            return;
        }

        if ("remove_premium".equals(subcommand)) {
            String guildId = requiredGuildId(event);
            db.setGuildPremium(guildId, false);
            CustomEmbedBuilder embedBuilder = CustomEmbedBuilder.success(
                    tr(event, "ownership.remove_title"),
                    tr(event, "ownership.remove_desc", guildId)
            );
            event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
            return;
        }

        if ("ban_guild".equals(subcommand)) {
            String guildId = requiredGuildId(event);
            db.setGuildBanned(guildId, true);
            CustomEmbedBuilder embedBuilder = CustomEmbedBuilder.warning(
                    tr(event, "ownership.ban_title"),
                    tr(event, "ownership.ban_desc", guildId)
            );
            event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
            return;
        }

        if ("unban_guild".equals(subcommand)) {
            String guildId = requiredGuildId(event);
            db.setGuildBanned(guildId, false);
            CustomEmbedBuilder embedBuilder = CustomEmbedBuilder.success(
                    tr(event, "ownership.unban_title"),
                    tr(event, "ownership.unban_desc", guildId)
            );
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
        if ("logs".equals(subcommand)) {
            handleLogs(event, db);
            return;
        }

        CustomEmbedBuilder embedBuilder = CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, "ownership.unknown_subcommand"));
        event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
    }

    private void handleLogs(SlashCommandInteractionEvent event, DatabaseService db) {
        String level = event.getOption("level") == null ? "all" : event.getOption("level").getAsString().toLowerCase(Locale.ROOT);
        int requested = event.getOption("count") == null ? DEFAULT_LOG_LIMIT : (int) event.getOption("count").getAsLong();
        int limit = Math.max(1, Math.min(MAX_LOG_LIMIT, requested));

        List<String> levels = levelsForFilter(level);
        if (levels == null) {
            CustomEmbedBuilder embedBuilder = CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, "ownership.logs_invalid_level"));
            event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
            return;
        }

        List<BotLog> logs = db.getRecentBotLogs(levels, limit);
        String description = formatLogs(logs, event);
        CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                .setTitle(tr(event, "ownership.logs_title"))
                .setDescription(description)
                .setField(tr(event, "ownership.logs_level"), level, true)
                .setField(tr(event, "ownership.logs_count"), String.valueOf(logs.size()), true);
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
                .setField(tr(event, "ownership.counter_queue_ready"), String.valueOf(status.getReady()), true)
                .setField(tr(event, "ownership.counter_queue_next_ready"), nextReadyText(status), true)
                .setField(tr(event, "ownership.counter_queue_started_at"), DiscordTimestamps.localAndRelative(status.getStartedAtMs()), true)
                .setField(tr(event, "ownership.counter_queue_uptime"), formatDuration(status.getUptimeMs()), true)
                .setField(tr(event, "ownership.counter_queue_tokens"), String.format("%.2f", status.getTokens()), true)
                .setField(tr(event, "ownership.counter_queue_retry_pressure"), String.format("%.2f", status.getRetryPressure()), true)
                .setField(tr(event, "ownership.counter_queue_scanned"), String.valueOf(status.getScanned()), true)
                .setField(tr(event, "ownership.counter_queue_enqueued"), String.valueOf(status.getEnqueued()), true)
                .setField(tr(event, "ownership.counter_queue_claimed"), String.valueOf(status.getClaimed()), true)
                .setField(tr(event, "ownership.counter_queue_noop"), String.valueOf(status.getNoop()), true)
                .setField(tr(event, "ownership.counter_queue_applied"), String.valueOf(status.getApplied()), true)
                .setField(tr(event, "ownership.counter_queue_retried"), String.valueOf(status.getRetried()), true)
                .setField(tr(event, "ownership.counter_queue_dropped"), String.valueOf(status.getDropped()), true)
                .setField(tr(event, "ownership.counter_queue_cooldown_cache"), String.valueOf(status.getCooldownCacheSize()), true)
                .setField(tr(event, "ownership.counter_queue_ban_cache"), String.valueOf(status.getBanCacheSize()), true)
                .setField(tr(event, "ownership.counter_queue_worker"), status.getWorkerId(), false);
        event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
    }

    private static String nextReadyText(CounterService.QueueStatus status) {
        long nextAt = status.getOldestPendingNextAttemptAtMs();
        if (nextAt <= 0L) {
            return "N/A";
        }
        long now = System.currentTimeMillis();
        if (nextAt <= now) {
            return "now";
        }
        return "in " + formatDuration(nextAt - now);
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
        String expiresText = premiumExpiresAt == null ? tr(event, "premium.expires_never") : DiscordTimestamps.localAndRelative(premiumExpiresAt);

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

    private static List<String> levelsForFilter(String level) {
        if ("all".equals(level)) {
            return java.util.Collections.emptyList();
        }
        if ("info".equals(level)) {
            return java.util.Arrays.asList("INFO", "WARN", "ERROR");
        }
        if ("warn".equals(level)) {
            return java.util.Arrays.asList("WARN", "ERROR");
        }
        if ("error".equals(level)) {
            return java.util.Collections.singletonList("ERROR");
        }
        return null;
    }

    private String formatLogs(List<BotLog> logs, SlashCommandInteractionEvent event) {
        if (logs.isEmpty()) {
            return tr(event, "ownership.logs_empty");
        }

        StringBuilder builder = new StringBuilder();
        for (BotLog log : logs) {
            String line = "`#" + log.getId() + "` "
                    + DiscordTimestamps.localAndRelative(log.getCreatedAt())
                    + " **" + log.getLevel() + "** "
                    + "`" + sanitizeInline(log.getLogger()) + "` "
                    + trim(log.getMessage(), 180);
            if (log.getThrown() != null && !log.getThrown().trim().isEmpty()) {
                line += " _(stack)_";
            }
            if (builder.length() + line.length() + 1 > 3900) {
                break;
            }
            builder.append(line).append("\n");
        }
        return builder.toString().trim();
    }

    private static String sanitizeInline(String value) {
        if (value == null || value.trim().isEmpty()) {
            return "unknown";
        }
        return value.replace("`", "'");
    }

    private static String trim(String value, int maxLength) {
        if (value == null) {
            return "";
        }
        if (value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, Math.max(0, maxLength - 3)) + "...";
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
