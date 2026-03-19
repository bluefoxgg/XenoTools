package com.bluefoxhost.commands.general;

import com.bluefoxhost.commands.Command;
import com.bluefoxhost.core.AppContextHolder;
import com.bluefoxhost.services.AiService;
import com.bluefoxhost.services.CounterService;
import com.bluefoxhost.services.DatabaseService;
import com.bluefoxhost.services.OwnerAlertService;
import com.bluefoxhost.util.CustomEmbedBuilder;
import com.bluefoxhost.util.I18n;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.channel.middleman.MessageChannel;
import net.dv8tion.jda.api.events.interaction.component.ButtonInteractionEvent;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.CommandData;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;
import net.dv8tion.jda.api.interactions.commands.build.SubcommandData;
import net.dv8tion.jda.api.interactions.components.ActionRow;
import net.dv8tion.jda.api.interactions.components.buttons.Button;

import java.awt.Color;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

public class Copilot extends Command {
    private static final int MAX_OUTPUT = 3600;
    private static final String ANNOUNCE_PREFIX = "copilotann";
    private static final long ANNOUNCEMENT_SESSION_TTL_MS = TimeUnit.MINUTES.toMillis(30);
    private static final long ANNOUNCEMENT_EDIT_TTL_MS = TimeUnit.MINUTES.toMillis(10);

    private static final Map<String, AnnouncementSession> ANNOUNCEMENT_SESSIONS = new ConcurrentHashMap<>();
    private static final Map<String, PendingEdit> PENDING_EDITS = new ConcurrentHashMap<>();

    public Copilot() {
        super(Commands.slash("copilot", "AI assistant with server-aware tools")
                .addSubcommands(
                        new SubcommandData("goal_strategy", "Suggest goal strategy for members and boosts"),
                        new SubcommandData("counter_names", "Generate better counter naming ideas")
                                .addOptions(
                                        new OptionData(OptionType.STRING, "type", "Counter type", true),
                                        new OptionData(OptionType.STRING, "style", "Style/tone", false)
                                ),
                        new SubcommandData("growth_plan", "Create a practical server growth plan")
                                .addOptions(new OptionData(OptionType.STRING, "objective", "Objective for the plan", false)),
                        new SubcommandData("announcement", "Draft a server announcement")
                                .addOptions(new OptionData(OptionType.STRING, "topic", "Announcement topic", true)),
                        new SubcommandData("welcome_message", "Create a better welcome message")
                                .addOptions(new OptionData(OptionType.STRING, "vibe", "Tone/style", false)),
                        new SubcommandData("command_recommend", "Recommend best bot commands for a task")
                                .addOptions(new OptionData(OptionType.STRING, "task", "What are you trying to do?", true)),
                        new SubcommandData("queue_diagnose", "Explain counter queue status and recommendations"),
                        new SubcommandData("reminder_plan", "Plan reminder workflow for an objective")
                                .addOptions(
                                        new OptionData(OptionType.STRING, "objective", "Objective", true),
                                        new OptionData(OptionType.STRING, "timeframe", "Timeframe", false)
                                ),
                        new SubcommandData("premium_advisor", "Analyze if premium is worth it for this server"),
                        new SubcommandData("onboarding_flow", "Design a member onboarding flow using your bot")
                ));
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        Guild guild = event.getGuild();
        if (guild == null) {
            CustomEmbedBuilder error = new CustomEmbedBuilder()
                    .setTitle(tr(event, "common.error"))
                    .setDescription(tr(event, "error.guild_only"))
                    .setColor(Color.RED);
            event.replyEmbeds(error.build()).setEphemeral(true).queue();
            return;
        }
        if (!ai().isConfigured()) {
            CustomEmbedBuilder error = new CustomEmbedBuilder()
                    .setTitle(tr(event, "common.error"))
                    .setDescription(tr(event, "ai.not_configured"))
                    .setColor(Color.RED);
            event.replyEmbeds(error.build()).setEphemeral(true).queue();
            return;
        }

        AiService.CooldownResult cooldown = ai().checkCooldown(event.getUser().getId());
        if (!cooldown.isAllowed()) {
            CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                    .setTitle(tr(event, "common.error"))
                    .setDescription(tr(event, "ai.cooldown", cooldown.getSecondsRemaining()))
                    .setColor(Color.RED);
            event.replyEmbeds(embedBuilder.build()).setEphemeral(true).queue();
            return;
        }

        event.deferReply(true).queue();
        String subcommand = event.getSubcommandName();
        String titleKey = "copilot.title." + subcommand;
        String context = buildServerContext(guild);
        String systemPrompt = tr(event, "copilot.system_prompt");

        try {
            if ("announcement".equals(subcommand)) {
                handleAnnouncement(event, systemPrompt, context);
                return;
            }

            String userPrompt = buildUserPrompt(event, subcommand);
            AiService.AiResponse response = ai().ask(systemPrompt, userPrompt + "\n\n" + context);
            String output = sanitizeOutput(response.getText());

            CustomEmbedBuilder embed = new CustomEmbedBuilder()
                    .setTitle(tr(event, titleKey))
                    .setDescription(output)
                    .setField(tr(event, "ai.model"), response.getModel(), true)
                    .setField(tr(event, "ai.tokens"), response.getInputTokens() + " / " + response.getOutputTokens(), true);
            event.getHook().editOriginalEmbeds(embed.build()).queue();
        } catch (Exception e) {
            Map<String, String> details = new HashMap<>();
            details.put("guild_id", guild.getId());
            details.put("user_id", event.getUser().getId());
            details.put("subcommand", subcommand == null ? "N/A" : subcommand);
            OwnerAlertService.report("copilot", e, details);

            CustomEmbedBuilder error = new CustomEmbedBuilder()
                    .setTitle(tr(event, "common.error"))
                    .setDescription(tr(event, "ai.failed"))
                    .setColor(Color.RED);
            event.getHook().editOriginalEmbeds(error.build()).queue();
        }
    }

    private void handleAnnouncement(SlashCommandInteractionEvent event, String systemPrompt, String context) throws Exception {
        String topic = event.getOption("topic").getAsString();
        Guild guild = event.getGuild();
        String language = language(event);
        String prompt = "Write a Discord announcement about: " + topic
                + ". Use a strong title, concise body, and clear call-to-action.";

        AiService.AiResponse response = ai().ask(systemPrompt, prompt + "\n\n" + context);
        String output = sanitizeOutput(response.getText());
        AnnouncementSession session = createAnnouncementSession(
                event.getUser().getId(),
                guild.getId(),
                event.getChannel().getId(),
                language,
                topic,
                output
        );

        CustomEmbedBuilder embed = new CustomEmbedBuilder()
                .setTitle(tr(event, "copilot.announcement.draft_title"))
                .setDescription(output)
                .setField(tr(event, "copilot.announcement.topic"), topic, false)
                .setField(tr(event, "ai.model"), response.getModel(), true)
                .setField(tr(event, "ai.tokens"), response.getInputTokens() + " / " + response.getOutputTokens(), true)
                .setField(tr(event, "copilot.announcement.session"), session.getId(), true);

        event.getHook()
                .editOriginalEmbeds(embed.build())
                .setComponents(buildAnnouncementButtons(session.getId(), language))
                .queue();
    }

    public static boolean handleButtonInteraction(ButtonInteractionEvent event) {
        String componentId = event.getComponentId();
        if (componentId == null || !componentId.startsWith(ANNOUNCE_PREFIX + ":")) {
            return false;
        }

        cleanupSessions();
        String[] parts = componentId.split(":");
        if (parts.length < 3) {
            return true;
        }
        String action = parts[1];
        String sessionId = parts[2];
        AnnouncementSession session = ANNOUNCEMENT_SESSIONS.get(sessionId);
        String language = session == null ? I18n.DEFAULT_LANGUAGE : session.getLanguage();

        if (session == null || session.getExpiresAt() < System.currentTimeMillis()) {
            ANNOUNCEMENT_SESSIONS.remove(sessionId);
            CustomEmbedBuilder expired = new CustomEmbedBuilder()
                    .setTitle(I18n.t(language, "common.error"))
                    .setDescription(I18n.t(language, "copilot.announcement.expired"))
                    .setColor(Color.RED);
            event.replyEmbeds(expired.build()).setEphemeral(true).queue();
            return true;
        }

        if (!session.getUserId().equals(event.getUser().getId())) {
            CustomEmbedBuilder denied = new CustomEmbedBuilder()
                    .setTitle(I18n.t(language, "common.error"))
                    .setDescription(I18n.t(language, "copilot.announcement.forbidden"))
                    .setColor(Color.RED);
            event.replyEmbeds(denied.build()).setEphemeral(true).queue();
            return true;
        }

        if ("approve".equals(action)) {
            postApprovedAnnouncement(event, session);
            closeAnnouncementSession(session.getId());
            event.getMessage().editMessageComponents(new java.util.ArrayList<>()).queue(success -> {}, failure -> {});
            CustomEmbedBuilder done = new CustomEmbedBuilder()
                    .setTitle(I18n.t(language, "common.success"))
                    .setDescription(I18n.t(language, "copilot.announcement.approved"));
            event.replyEmbeds(done.build()).setEphemeral(true).queue();
            return true;
        }

        if ("deny".equals(action)) {
            closeAnnouncementSession(session.getId());
            event.getMessage().editMessageComponents(new java.util.ArrayList<>()).queue(success -> {}, failure -> {});
            CustomEmbedBuilder done = new CustomEmbedBuilder()
                    .setTitle(I18n.t(language, "common.success"))
                    .setDescription(I18n.t(language, "copilot.announcement.denied"));
            event.replyEmbeds(done.build()).setEphemeral(true).queue();
            return true;
        }

        if ("edit".equals(action)) {
            String key = editKey(session.getUserId(), session.getChannelId());
            PENDING_EDITS.put(key, new PendingEdit(session.getId(), System.currentTimeMillis() + ANNOUNCEMENT_EDIT_TTL_MS));
            CustomEmbedBuilder prompt = new CustomEmbedBuilder()
                    .setTitle(I18n.t(language, "copilot.announcement.edit_title"))
                    .setDescription(I18n.t(language, "copilot.announcement.edit_prompt"));
            event.replyEmbeds(prompt.build()).setEphemeral(true).queue();
            return true;
        }

        return true;
    }

    public static boolean handleEditMessage(MessageReceivedEvent event) {
        if (event.getAuthor().isBot() || !event.isFromGuild()) {
            return false;
        }
        cleanupSessions();

        String pendingKey = findPendingEditKey(event.getAuthor().getId(), event.getChannel().getId());
        PendingEdit pendingEdit = pendingKey == null ? null : PENDING_EDITS.get(pendingKey);
        if (pendingEdit == null || pendingEdit.getExpiresAt() < System.currentTimeMillis()) {
            if (pendingEdit != null) {
                PENDING_EDITS.remove(pendingKey);
            }
            return false;
        }

        AnnouncementSession session = ANNOUNCEMENT_SESSIONS.get(pendingEdit.getSessionId());
        if (session == null) {
            PENDING_EDITS.remove(pendingKey);
            return false;
        }

        String language = AppContextHolder.get().databaseService().getGuildLanguage(session.getGuildId());
        String feedback = event.getMessage().getContentRaw();
        if (feedback == null || feedback.trim().isEmpty()) {
            CustomEmbedBuilder empty = new CustomEmbedBuilder()
                    .setTitle(I18n.t(language, "common.error"))
                    .setDescription(I18n.t(language, "copilot.announcement.edit_no_content"))
                    .setColor(Color.RED);
            event.getChannel().sendMessageEmbeds(empty.build()).queue();
            return true;
        }

        PENDING_EDITS.remove(pendingKey);

        AiService aiService = AppContextHolder.get().aiService();
        DatabaseService database = AppContextHolder.get().databaseService();
        CounterService counterService = AppContextHolder.get().counterService();
        AiService.CooldownResult cooldown = aiService.checkCooldown(event.getAuthor().getId());
        if (!cooldown.isAllowed()) {
            CustomEmbedBuilder cd = new CustomEmbedBuilder()
                    .setTitle(I18n.t(language, "common.error"))
                    .setDescription(I18n.t(language, "ai.cooldown", cooldown.getSecondsRemaining()))
                    .setColor(Color.RED);
            event.getChannel().sendMessageEmbeds(cd.build()).queue();
            return true;
        }

        String context = buildServerContext(event.getGuild(), database, counterService);
        String systemPrompt = I18n.t(language, "copilot.system_prompt");
        String prompt = "Revise this announcement draft using the user feedback.\n"
                + "Original topic: " + session.getTopic() + "\n"
                + "Current draft:\n" + session.getDraft() + "\n"
                + "User feedback:\n" + feedback + "\n"
                + "Return only the updated announcement text.";

        try {
            AiService.AiResponse response = aiService.ask(systemPrompt, prompt + "\n\n" + context);
            String draft = sanitizeOutput(response.getText());
            session.setDraft(draft);
            session.setExpiresAt(System.currentTimeMillis() + ANNOUNCEMENT_SESSION_TTL_MS);

            CustomEmbedBuilder embed = new CustomEmbedBuilder()
                    .setTitle(I18n.t(language, "copilot.announcement.draft_title"))
                    .setDescription(draft)
                    .setField(I18n.t(language, "copilot.announcement.topic"), session.getTopic(), false)
                    .setField(I18n.t(language, "copilot.announcement.session"), session.getId(), true)
                    .setField(I18n.t(language, "copilot.announcement.edited_by"), event.getAuthor().getAsTag(), true);

            event.getChannel()
                    .sendMessage(event.getAuthor().getAsMention())
                    .setEmbeds(embed.build())
                    .setComponents(buildAnnouncementButtons(session.getId(), language))
                    .queue();
        } catch (Exception e) {
            Map<String, String> details = new HashMap<>();
            details.put("guild_id", session.getGuildId());
            details.put("user_id", session.getUserId());
            details.put("session_id", session.getId());
            OwnerAlertService.report("copilot_announcement_edit", e, details);

            CustomEmbedBuilder error = new CustomEmbedBuilder()
                    .setTitle(I18n.t(language, "common.error"))
                    .setDescription(I18n.t(language, "ai.failed"))
                    .setColor(Color.RED);
            event.getChannel().sendMessageEmbeds(error.build()).queue();
        }

        return true;
    }

    private static void postApprovedAnnouncement(ButtonInteractionEvent event, AnnouncementSession session) {
        String language = session.getLanguage();
        CustomEmbedBuilder embed = new CustomEmbedBuilder()
                .setTitle(I18n.t(language, "copilot.announcement.post_title"))
                .setDescription(session.getDraft())
                .setField(I18n.t(language, "copilot.announcement.topic"), session.getTopic(), false);

        MessageChannel channel = event.getChannel();
        channel.sendMessageEmbeds(embed.build()).queue();
    }

    private String buildUserPrompt(SlashCommandInteractionEvent event, String subcommand) {
        if ("goal_strategy".equals(subcommand)) {
            return "Build a concrete member/boost goal strategy for this server. Include realistic weekly milestones.";
        }
        if ("counter_names".equals(subcommand)) {
            String type = event.getOption("type").getAsString();
            String style = event.getOption("style") == null ? "clean and modern" : event.getOption("style").getAsString();
            return "Generate 10 counter channel naming ideas for type `" + type + "` with style `" + style + "`.";
        }
        if ("growth_plan".equals(subcommand)) {
            String objective = event.getOption("objective") == null ? "steady community growth" : event.getOption("objective").getAsString();
            return "Create a 30-day growth plan for this Discord focused on: " + objective + ".";
        }
        if ("welcome_message".equals(subcommand)) {
            String vibe = event.getOption("vibe") == null ? "friendly" : event.getOption("vibe").getAsString();
            return "Write 5 welcome-message templates with vibe: " + vibe + ".";
        }
        if ("command_recommend".equals(subcommand)) {
            String task = event.getOption("task").getAsString();
            String commands = registry().registeredCommands().stream()
                    .map(command -> "/" + command.getCommandData().getName())
                    .sorted(String.CASE_INSENSITIVE_ORDER)
                    .collect(Collectors.joining(", "));
            return "Given this task: " + task + ", recommend exact commands from: " + commands + ".";
        }
        if ("queue_diagnose".equals(subcommand)) {
            return "Diagnose the counter queue health and suggest tuning changes only if needed.";
        }
        if ("reminder_plan".equals(subcommand)) {
            String objective = event.getOption("objective").getAsString();
            String timeframe = event.getOption("timeframe") == null ? "unspecified timeframe" : event.getOption("timeframe").getAsString();
            return "Create a reminder workflow for objective: " + objective + " within " + timeframe + ". Include example /remind commands.";
        }
        if ("premium_advisor".equals(subcommand)) {
            return "Evaluate if premium is likely worth it for this server and give clear criteria.";
        }
        if ("onboarding_flow".equals(subcommand)) {
            return "Design a practical onboarding flow using channels, counters, reminders, and automation touchpoints.";
        }
        return "Give practical Discord server operations advice.";
    }

    private String buildServerContext(Guild guild) {
        return buildServerContext(guild, database(), counters());
    }

    private static String buildServerContext(Guild guild, DatabaseService database, CounterService counterService) {
        CounterService.QueueStatus queueStatus = counterService.queueStatus();
        int totalCounters = database.getCounters(guild).size();
        int totalReminders = database.getReminders().size();
        Integer memberGoal = database.getCounterGoal(guild, "members");
        Integer boostGoal = database.getCounterGoal(guild, "boosts");

        return "Server context:\n"
                + "- guild_id: " + guild.getId() + "\n"
                + "- guild_name: " + guild.getName() + "\n"
                + "- members: " + guild.getMemberCount() + "\n"
                + "- boosts: " + guild.getBoostCount() + "\n"
                + "- counters: " + totalCounters + "\n"
                + "- reminders_total: " + totalReminders + "\n"
                + "- member_goal: " + (memberGoal == null ? "none" : memberGoal) + "\n"
                + "- boost_goal: " + (boostGoal == null ? "none" : boostGoal) + "\n"
                + "- queue_pending: " + queueStatus.getPending() + "\n"
                + "- queue_processing: " + queueStatus.getProcessing() + "\n"
                + "- queue_retry_pressure: " + String.format("%.2f", queueStatus.getRetryPressure()) + "\n"
                + "- queue_cooldown_cache: " + queueStatus.getCooldownCacheSize() + "\n"
                + "- queue_ban_cache: " + queueStatus.getBanCacheSize();
    }

    private static String sanitizeOutput(String output) {
        if (output == null || output.trim().isEmpty()) {
            return "No response generated.";
        }
        if (output.length() > MAX_OUTPUT) {
            return output.substring(0, MAX_OUTPUT) + "...";
        }
        return output;
    }

    private static ActionRow buildAnnouncementButtons(String sessionId, String language) {
        return ActionRow.of(
                Button.success(ANNOUNCE_PREFIX + ":approve:" + sessionId, I18n.t(language, "copilot.announcement.approve")),
                Button.danger(ANNOUNCE_PREFIX + ":deny:" + sessionId, I18n.t(language, "copilot.announcement.deny")),
                Button.primary(ANNOUNCE_PREFIX + ":edit:" + sessionId, I18n.t(language, "copilot.announcement.edit"))
        );
    }

    private static AnnouncementSession createAnnouncementSession(
            String userId,
            String guildId,
            String channelId,
            String language,
            String topic,
            String draft
    ) {
        cleanupSessions();
        String id = UUID.randomUUID().toString();
        AnnouncementSession session = new AnnouncementSession(
                id,
                userId,
                guildId,
                channelId,
                language,
                topic,
                draft,
                System.currentTimeMillis() + ANNOUNCEMENT_SESSION_TTL_MS
        );
        ANNOUNCEMENT_SESSIONS.put(id, session);
        return session;
    }

    private static void closeAnnouncementSession(String sessionId) {
        AnnouncementSession session = ANNOUNCEMENT_SESSIONS.remove(sessionId);
        if (session != null) {
            PENDING_EDITS.remove(editKey(session.getUserId(), session.getChannelId()));
        }
    }

    private static void cleanupSessions() {
        long now = System.currentTimeMillis();
        for (Map.Entry<String, AnnouncementSession> entry : ANNOUNCEMENT_SESSIONS.entrySet()) {
            if (entry.getValue().getExpiresAt() < now) {
                ANNOUNCEMENT_SESSIONS.remove(entry.getKey());
            }
        }
        for (Map.Entry<String, PendingEdit> entry : PENDING_EDITS.entrySet()) {
            if (entry.getValue().getExpiresAt() < now) {
                PENDING_EDITS.remove(entry.getKey());
            }
        }
    }

    private static String editKey(String userId, String channelId) {
        return userId + ":" + channelId;
    }

    private static String findPendingEditKey(String userId, String channelId) {
        String directKey = editKey(userId, channelId);
        if (PENDING_EDITS.containsKey(directKey)) {
            return directKey;
        }
        String prefix = userId + ":";
        for (String key : PENDING_EDITS.keySet()) {
            if (key.startsWith(prefix)) {
                return key;
            }
        }
        return null;
    }

    private static final class PendingEdit {
        private final String sessionId;
        private final long expiresAt;

        private PendingEdit(String sessionId, long expiresAt) {
            this.sessionId = sessionId;
            this.expiresAt = expiresAt;
        }

        private String getSessionId() {
            return sessionId;
        }

        private long getExpiresAt() {
            return expiresAt;
        }
    }

    private static final class AnnouncementSession {
        private final String id;
        private final String userId;
        private final String guildId;
        private final String channelId;
        private final String language;
        private final String topic;
        private volatile String draft;
        private volatile long expiresAt;

        private AnnouncementSession(
                String id,
                String userId,
                String guildId,
                String channelId,
                String language,
                String topic,
                String draft,
                long expiresAt
        ) {
            this.id = id;
            this.userId = userId;
            this.guildId = guildId;
            this.channelId = channelId;
            this.language = language;
            this.topic = topic;
            this.draft = draft;
            this.expiresAt = expiresAt;
        }

        private String getId() {
            return id;
        }

        private String getUserId() {
            return userId;
        }

        private String getGuildId() {
            return guildId;
        }

        private String getChannelId() {
            return channelId;
        }

        private String getLanguage() {
            return language;
        }

        private String getTopic() {
            return topic;
        }

        private String getDraft() {
            return draft;
        }

        private void setDraft(String draft) {
            this.draft = draft;
        }

        private long getExpiresAt() {
            return expiresAt;
        }

        private void setExpiresAt(long expiresAt) {
            this.expiresAt = expiresAt;
        }
    }
}
