package com.bluefoxhost.commands.admin;

import com.bluefoxhost.commands.Command;
import com.bluefoxhost.services.DatabaseService;
import com.bluefoxhost.util.CustomEmbedBuilder;
import io.github.cdimascio.dotenv.Dotenv;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.channel.middleman.GuildChannel;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.CommandData;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;
import net.dv8tion.jda.api.interactions.commands.build.SubcommandData;
import net.dv8tion.jda.api.interactions.commands.build.SubcommandGroupData;
import net.dv8tion.jda.api.requests.restaction.ChannelAction;
import org.json.JSONArray;
import org.json.JSONObject;

import java.awt.Color;
import java.lang.management.ManagementFactory;
import java.time.OffsetDateTime;
import java.time.Period;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;

public class Counter extends Command {

    private final Dotenv dotenv = Dotenv.load();
    private static final List<String> VALID_COUNTER_TYPES = Arrays.asList(
            "members", "roles", "channels", "text_channels", "voice_channels", "boosts", "uptime", "bans", "server_age"
    );
    private static final List<String> VALID_CHANNEL_KINDS = Arrays.asList(
            "voice", "text", "category", "announcement", "stage"
    );
    private static final List<String> PREMIUM_COUNTER_TYPES = Arrays.asList("uptime", "server_age");
    private static final List<String> GOAL_TYPES = Arrays.asList("members", "boosts");

    public Counter() {
        super(Commands.slash("counter", "Manage the current server's counters")
                .addSubcommands(
                        new SubcommandData("create", "Create a new counter")
                                .addOptions(
                                        new OptionData(OptionType.STRING, "type", "Counter type", true)
                                                .addChoice("members", "members")
                                                .addChoice("roles", "roles")
                                                .addChoice("channels", "channels")
                                                .addChoice("text_channels", "text_channels")
                                                .addChoice("voice_channels", "voice_channels")
                                                .addChoice("boosts", "boosts")
                                                .addChoice("uptime", "uptime")
                                                .addChoice("bans", "bans")
                                                .addChoice("server_age", "server_age"),
                                        new OptionData(OptionType.STRING, "channel_kind", "Counter channel kind", false)
                                                .addChoice("voice (recommended)", "voice")
                                                .addChoice("text", "text")
                                                .addChoice("category", "category")
                                                .addChoice("announcement", "announcement")
                                                .addChoice("stage", "stage")
                                ),
                        new SubcommandData("list", "List existing counters"),
                        new SubcommandData("backup", "Export counters as JSON"),
                        new SubcommandData("clear", "Remove all counters for this server"),
                        new SubcommandData("import", "Import counters from JSON")
                                .addOptions(new OptionData(OptionType.STRING, "data", "Backup JSON data", true))
                )
                .addSubcommandGroups(
                        new SubcommandGroupData("goal", "Manage counter goals")
                                .addSubcommands(
                                        new SubcommandData("set", "Set counter goal")
                                                .addOptions(
                                                        new OptionData(OptionType.STRING, "type", "Counter type", true)
                                                                .addChoice("members", "members")
                                                                .addChoice("boosts", "boosts"),
                                                        new OptionData(OptionType.INTEGER, "target", "Goal target", true)
                                                ),
                                        new SubcommandData("clear", "Clear counter goal")
                                                .addOptions(
                                                        new OptionData(OptionType.STRING, "type", "Counter type", true)
                                                                .addChoice("members", "members")
                                                                .addChoice("boosts", "boosts")
                                                ),
                                        new SubcommandData("list", "List counter goals")
                                )
                )
        );
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        DatabaseService instance = database();
        Guild guild = event.getGuild();
        if (guild == null) {
            CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                    .setTitle(tr(event, "common.error"))
                    .setDescription(tr(event, "error.guild_only"));
            event.replyEmbeds(embedBuilder.build()).setEphemeral(true).queue();
            return;
        }

        event.deferReply().queue();

        String subcommandGroup = event.getSubcommandGroup();
        String subcommand = event.getSubcommandName();

        if ("goal".equals(subcommandGroup)) {
            handleGoalSubcommand(event, instance, guild, subcommand);
            return;
        }

        switch (subcommand) {
            case "create": {
                int premiumLimit = Integer.valueOf(dotenv.get("COUNTER_PREMIUM_LIMIT", String.valueOf(6)));
                int freeLimit = Integer.valueOf(dotenv.get("COUNTER_FREE_LIMIT", String.valueOf(3)));

                // Check limits
                if (instance.isGuildPremium(guild)) {
                    if (instance.getCounters(guild).size() >= premiumLimit) {
                        CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                                .setTitle(tr(event, "counter.limit_title"))
                                .setDescription(tr(event, "counter.limit_premium"));
                        event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
                        return;
                    }
                } else if (instance.getCounters(guild).size() >= freeLimit) {
                    CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                            .setTitle(tr(event, "counter.limit_title"))
                            .setDescription(tr(event, "counter.limit_free", premiumLimit));
                    event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
                    return;
                }

                String type = event.getOption("type").getAsString();
                if (!VALID_COUNTER_TYPES.contains(type)) {
                    CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                            .setTitle(tr(event, "common.error"))
                            .setDescription(tr(event, "counter.type_invalid", type))
                            .setColor(Color.RED);
                    event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
                    return;
                }
                if (!instance.isGuildPremium(guild) && PREMIUM_COUNTER_TYPES.contains(type)) {
                    CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                            .setTitle(tr(event, "common.error"))
                            .setDescription(tr(event, "counter.premium_required", type))
                            .setColor(Color.RED);
                    event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
                    return;
                }
                String channelKind = event.getOption("channel_kind") == null
                        ? "voice"
                        : event.getOption("channel_kind").getAsString();
                if (!VALID_CHANNEL_KINDS.contains(channelKind)) {
                    CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                            .setTitle(tr(event, "common.error"))
                            .setDescription(tr(event, "counter.channel_kind_invalid", channelKind))
                            .setColor(Color.RED);
                    event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
                    return;
                }
                createCounterChannel(event, instance, guild, type, channelKind);

                CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                        .setTitle(tr(event, "counter.created_title"))
                        .setDescription(tr(event, "counter.created_desc", channelKind));
                event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
                break;
            }
            case "list": {
                List<com.bluefoxhost.models.Counter> counters = instance.getCounters(guild);
                if (counters.isEmpty()) {
                    CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                            .setTitle(tr(event, "counter.list_title"))
                            .setDescription(tr(event, "counter.list_empty"));
                    event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
                    return;
                }

                StringBuilder description = new StringBuilder();
                for (com.bluefoxhost.models.Counter counter : counters) {
                    GuildChannel guildChannel = guild.getGuildChannelById(counter.getChannelId());
                    String channelLabel = guildChannel == null ? "#" + counter.getChannelId() : guildChannel.getAsMention();
                    description.append(tr(
                            event,
                            "counter.list_item",
                            counter.getType(),
                            channelLabel,
                            counter.getChannelKind()
                    )).append("\n");
                }

                CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                        .setTitle(tr(event, "counter.list_title"))
                        .setDescription(description.toString().trim());
                event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
                break;
            }
            case "backup": {
                List<com.bluefoxhost.models.Counter> counters = instance.getCounters(guild);
                JSONObject payload = new JSONObject();
                JSONArray counterArray = new JSONArray();
                for (com.bluefoxhost.models.Counter counter : counters) {
                    counterArray.put(new JSONObject()
                            .put("type", counter.getType())
                            .put("channel_kind", counter.getChannelKind()));
                }
                payload.put("version", 1);
                payload.put("counters", counterArray);

                String message = tr(event, "counter.backup_ready", counters.size()) + "\n```json\n" + payload.toString() + "\n```";
                CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                        .setTitle(tr(event, "counter.backup_title"))
                        .setDescription(message);
                event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
                break;
            }
            case "import": {
                int premiumLimit = Integer.valueOf(dotenv.get("COUNTER_PREMIUM_LIMIT", String.valueOf(6)));
                int freeLimit = Integer.valueOf(dotenv.get("COUNTER_FREE_LIMIT", String.valueOf(3)));
                int maxLimit = instance.isGuildPremium(guild) ? premiumLimit : freeLimit;
                int currentCount = instance.getCounters(guild).size();

                String data = event.getOption("data").getAsString();
                JSONArray counterArray;
                try {
                    JSONObject payload = new JSONObject(data);
                    counterArray = payload.optJSONArray("counters");
                    if (counterArray == null) {
                        CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                                .setTitle(tr(event, "common.error"))
                                .setDescription(tr(event, "counter.import_invalid_payload"))
                                .setColor(Color.RED);
                        event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
                        return;
                    }
                } catch (Exception e) {
                    CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                            .setTitle(tr(event, "common.error"))
                            .setDescription(tr(event, "counter.import_invalid_payload"))
                            .setColor(Color.RED);
                    event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
                    return;
                }

                if (counterArray.length() == 0) {
                    CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                            .setTitle(tr(event, "common.error"))
                            .setDescription(tr(event, "counter.import_empty"))
                            .setColor(Color.RED);
                    event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
                    return;
                }
                if (currentCount + counterArray.length() > maxLimit) {
                    CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                            .setTitle(tr(event, "common.error"))
                            .setDescription(tr(event, "counter.import_limit", maxLimit, currentCount, counterArray.length()))
                            .setColor(Color.RED);
                    event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
                    return;
                }

                int created = 0;
                int skipped = 0;
                int premiumSkipped = 0;
                for (int i = 0; i < counterArray.length(); i++) {
                    JSONObject item = counterArray.optJSONObject(i);
                    if (item == null) {
                        skipped++;
                        continue;
                    }
                    String type = item.optString("type", "");
                    if (!VALID_COUNTER_TYPES.contains(type)) {
                        skipped++;
                        continue;
                    }
                    String channelKind = item.optString("channel_kind", "voice");
                    if (!VALID_CHANNEL_KINDS.contains(channelKind)) {
                        skipped++;
                        continue;
                    }
                    if (!instance.isGuildPremium(guild) && PREMIUM_COUNTER_TYPES.contains(type)) {
                        premiumSkipped++;
                        continue;
                    }
                    createCounterChannel(event, instance, guild, type, channelKind);
                    created++;
                }

                CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                        .setTitle(tr(event, "common.success"))
                        .setDescription(tr(event, "counter.import_result", created, skipped, premiumSkipped));
                event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
                break;
            }
            case "clear": {
                List<com.bluefoxhost.models.Counter> counters = instance.getCounters(guild);
                if (counters.isEmpty()) {
                    CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                            .setTitle(tr(event, "counter.clear_title"))
                            .setDescription(tr(event, "counter.clear_empty"));
                    event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
                    return;
                }

                int removed = 0;
                for (com.bluefoxhost.models.Counter counter : counters) {
                    GuildChannel guildChannel = guild.getGuildChannelById(counter.getChannelId());
                    if (guildChannel != null) {
                        guildChannel.delete().queue(
                                success -> {},
                                failure -> {}
                        );
                    }
                    instance.removeCounter(guild, counter.getChannelId());
                    removed++;
                }

                CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                        .setTitle(tr(event, "counter.clear_title"))
                        .setDescription(tr(event, "counter.clear_result", removed));
                event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
                break;
            }
            default: {
                CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                        .setTitle(tr(event, "common.error"))
                        .setDescription(tr(event, "counter.unknown_subcommand"))
                        .setColor(Color.RED);
                event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
                break;
            }
        }
    }

    private void handleGoalSubcommand(SlashCommandInteractionEvent event, DatabaseService instance, Guild guild, String subcommand) {
        switch (subcommand) {
            case "set": {
                String type = event.getOption("type").getAsString();
                int target = (int) event.getOption("target").getAsLong();
                if (!GOAL_TYPES.contains(type) || target < 1) {
                    CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                            .setTitle(tr(event, "common.error"))
                            .setDescription(tr(event, "counter.goal_invalid"))
                            .setColor(Color.RED);
                    event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
                    return;
                }
                instance.setCounterGoal(guild, type, target);
                CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                        .setTitle(tr(event, "common.success"))
                        .setDescription(tr(event, "counter.goal_set", type, target));
                event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
                break;
            }
            case "clear": {
                String type = event.getOption("type").getAsString();
                if (!GOAL_TYPES.contains(type)) {
                    CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                            .setTitle(tr(event, "common.error"))
                            .setDescription(tr(event, "counter.goal_invalid"))
                            .setColor(Color.RED);
                    event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
                    return;
                }
                instance.clearCounterGoal(guild, type);
                CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                        .setTitle(tr(event, "common.success"))
                        .setDescription(tr(event, "counter.goal_cleared", type));
                event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
                break;
            }
            case "list": {
                java.util.Map<String, Integer> goals = instance.getCounterGoals(guild);
                if (goals.isEmpty()) {
                    CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                            .setTitle(tr(event, "counter.goal_list_title"))
                            .setDescription(tr(event, "counter.goal_empty"));
                    event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
                    return;
                }
                StringBuilder body = new StringBuilder();
                for (String type : GOAL_TYPES) {
                    Integer target = goals.get(type);
                    if (target != null) {
                        body.append(tr(event, "counter.goal_item", type, target)).append("\n");
                    }
                }
                CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                        .setTitle(tr(event, "counter.goal_list_title"))
                        .setDescription(body.toString().trim());
                event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
                break;
            }
            default: {
                CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                        .setTitle(tr(event, "common.error"))
                        .setDescription(tr(event, "counter.unknown_subcommand"))
                        .setColor(Color.RED);
                event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
                break;
            }
        }
    }

    private void createCounterChannel(
            SlashCommandInteractionEvent event,
            DatabaseService instance,
            Guild guild,
            String type,
            String channelKind
    ) {
        ChannelAction<? extends GuildChannel> channelAction = buildChannelAction(guild, channelName(event, instance, guild, type), channelKind);
        channelAction.queue(newChannel -> {
            try {
                instance.createCounter(guild, type, newChannel, channelKind);
            } catch (Exception e) {
                e.printStackTrace();
            }
        });
    }

    private ChannelAction<? extends GuildChannel> buildChannelAction(Guild guild, String name, String channelKind) {
        if ("text".equals(channelKind)) {
            return guild.createTextChannel(name);
        }
        if ("category".equals(channelKind)) {
            return guild.createCategory(name);
        }
        if ("announcement".equals(channelKind)) {
            return guild.createNewsChannel(name);
        }
        if ("stage".equals(channelKind)) {
            return guild.createStageChannel(name);
        }
        return guild.createVoiceChannel(name);
    }

    private String channelName(SlashCommandInteractionEvent event, DatabaseService instance, Guild guild, String type) {
        if ("members".equals(type)) {
            return formatWithGoal(event, instance, guild, "members", guild.getMemberCount(), tr(event, "counter.prefix.members"));
        }
        if ("roles".equals(type)) {
            return tr(event, "counter.prefix.roles") + ": " + guild.getRoles().size();
        }
        if ("channels".equals(type)) {
            return tr(event, "counter.prefix.channels") + ": " + guild.getChannels().size();
        }
        if ("text_channels".equals(type)) {
            return tr(event, "counter.prefix.text_channels") + ": " + guild.getTextChannels().size();
        }
        if ("voice_channels".equals(type)) {
            return tr(event, "counter.prefix.voice_channels") + ": " + guild.getVoiceChannels().size();
        }
        if ("boosts".equals(type)) {
            return formatWithGoal(event, instance, guild, "boosts", guild.getBoostCount(), tr(event, "counter.prefix.boosts"));
        }
        if ("uptime".equals(type)) {
            return tr(event, "counter.prefix.uptime") + ": " + formatUptime();
        }
        if ("bans".equals(type)) {
            return tr(event, "counter.prefix.bans") + ": " + banCount(guild);
        }
        if ("server_age".equals(type)) {
            return tr(event, "counter.prefix.server_age") + ": " + serverAgeDays(guild);
        }
        return tr(event, "counter.prefix.boosts") + ": " + guild.getBoostCount();
    }

    private static String formatUptime() {
        long uptime = ManagementFactory.getRuntimeMXBean().getUptime();
        long days = TimeUnit.MILLISECONDS.toDays(uptime);
        long hours = TimeUnit.MILLISECONDS.toHours(uptime) % 24;
        long minutes = TimeUnit.MILLISECONDS.toMinutes(uptime) % 60;
        return days + "d " + hours + "h " + minutes + "m";
    }

    private static int banCount(Guild guild) {
        try {
            return guild.retrieveBanList().complete().size();
        } catch (Exception e) {
            return 0;
        }
    }

    private static String serverAgeDays(Guild guild) {
        OffsetDateTime createdAt = guild.getTimeCreated().withOffsetSameInstant(ZoneOffset.UTC);
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        if (now.isBefore(createdAt)) {
            return "0d";
        }
        Period age = Period.between(createdAt.toLocalDate(), now.toLocalDate());
        int years = age.getYears();
        int months = age.getMonths();
        int days = age.getDays();
        StringBuilder value = new StringBuilder();
        if (years > 0) {
            value.append(years).append("y");
        }
        if (months > 0) {
            if (value.length() > 0) {
                value.append(' ');
            }
            value.append(months).append("m");
        }
        if (days > 0 || value.length() == 0) {
            if (value.length() > 0) {
                value.append(' ');
            }
            value.append(days).append("d");
        }
        return value.toString();
    }

    private String formatWithGoal(SlashCommandInteractionEvent event, DatabaseService instance, Guild guild, String type, int current, String label) {
        Integer goal = instance.getCounterGoal(guild, type);
        if (goal == null || goal < 1) {
            return label + ": " + current;
        }
        if (current >= goal) {
            return tr(event, "counter.goal_progress_complete", label, current, goal, tr(event, "counter.goal_complete"));
        }
        int percent = Math.min((int) Math.round((current * 100.0) / goal), 999);
        return tr(event, "counter.goal_progress", label, current, goal, percent);
    }

}
