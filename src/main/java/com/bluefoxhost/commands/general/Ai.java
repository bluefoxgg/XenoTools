package com.bluefoxhost.commands.general;

import com.bluefoxhost.commands.Command;
import com.bluefoxhost.events.ReplyContextTracker;
import com.bluefoxhost.services.AiService;
import com.bluefoxhost.services.OwnerAlertService;
import com.bluefoxhost.util.CustomEmbedBuilder;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.entities.channel.middleman.MessageChannel;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.CommandData;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.awt.Color;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class Ai extends Command {
    private static final int MAX_PROMPT_LENGTH = 1500;
    private static final int MAX_RESPONSE_LENGTH = 3500;
    private static final int MAX_CONTEXT_LENGTH = 12000;
    private static final int MAX_ATTACHMENT_DOWNLOAD_BYTES = 250_000;
    private static final int MAX_ATTACHMENT_TEXT_CHARS = 4000;
    private static final Pattern DISCORD_MESSAGE_LINK = Pattern.compile(
            "https?://(?:canary\\.|ptb\\.)?discord\\.com/channels/(?:@me|\\d+)/(\\d+)/(\\d+)"
    );
    private static final Set<String> TEXT_EXTENSIONS = new HashSet<>();

    static {
        TEXT_EXTENSIONS.add("txt");
        TEXT_EXTENSIONS.add("md");
        TEXT_EXTENSIONS.add("json");
        TEXT_EXTENSIONS.add("csv");
        TEXT_EXTENSIONS.add("xml");
        TEXT_EXTENSIONS.add("yaml");
        TEXT_EXTENSIONS.add("yml");
        TEXT_EXTENSIONS.add("log");
        TEXT_EXTENSIONS.add("java");
        TEXT_EXTENSIONS.add("js");
        TEXT_EXTENSIONS.add("ts");
        TEXT_EXTENSIONS.add("py");
        TEXT_EXTENSIONS.add("kt");
        TEXT_EXTENSIONS.add("go");
        TEXT_EXTENSIONS.add("rs");
        TEXT_EXTENSIONS.add("c");
        TEXT_EXTENSIONS.add("cpp");
        TEXT_EXTENSIONS.add("cs");
        TEXT_EXTENSIONS.add("php");
        TEXT_EXTENSIONS.add("html");
        TEXT_EXTENSIONS.add("css");
        TEXT_EXTENSIONS.add("sql");
        TEXT_EXTENSIONS.add("sh");
    }

    public Ai() {
        super(Commands.slash("ai", "Ask the bot AI a question")
                .addOptions(
                        new OptionData(OptionType.STRING, "prompt", "Prompt for AI", true),
                        new OptionData(OptionType.BOOLEAN, "private", "Whether only you should see the response", false),
                        new OptionData(OptionType.ATTACHMENT, "attachment", "Attach a file to include as context", false),
                        new OptionData(OptionType.ATTACHMENT, "attachment_2", "Optional second file context", false),
                        new OptionData(OptionType.ATTACHMENT, "attachment_3", "Optional third file context", false)
                ));
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        boolean ephemeral = event.getOption("private") != null && event.getOption("private").getAsBoolean();
        String prompt = event.getOption("prompt").getAsString();

        if (prompt == null || prompt.trim().isEmpty() || prompt.length() > MAX_PROMPT_LENGTH) {
            CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                    .setTitle(tr(event, "common.error"))
                    .setDescription(tr(event, "ai.invalid_prompt", MAX_PROMPT_LENGTH))
                    .setColor(Color.RED);
            event.replyEmbeds(embedBuilder.build()).setEphemeral(true).queue();
            return;
        }

        if (!ai().isConfigured()) {
            CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                    .setTitle(tr(event, "common.error"))
                    .setDescription(tr(event, "ai.not_configured"))
                    .setColor(Color.RED);
            event.replyEmbeds(embedBuilder.build()).setEphemeral(true).queue();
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

        event.deferReply(ephemeral).queue();
        try {
            List<Message.Attachment> attachments = collectAttachments(event);
            String finalPrompt = buildPromptWithContext(event, prompt, attachments);
            AiService.AiResponse response = ai().ask(finalPrompt);
            String text = response.getText();
            if (text == null || text.trim().isEmpty()) {
                text = tr(event, "ai.empty_response");
            }
            if (text.length() > MAX_RESPONSE_LENGTH) {
                text = text.substring(0, MAX_RESPONSE_LENGTH) + "...";
            }

            CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                    .setTitle(tr(event, "ai.title"))
                    .setDescription(text)
                    .setField(tr(event, "ai.model"), response.getModel(), true)
                    .setField(tr(event, "ai.tokens"), response.getInputTokens() + " / " + response.getOutputTokens(), true)
                    .setField("Context", "Attachments: " + attachments.size(), true);
            event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
        } catch (Exception e) {
            Map<String, String> details = new HashMap<>();
            details.put("guild_id", event.getGuild() == null ? "N/A" : event.getGuild().getId());
            details.put("user_id", event.getUser().getId());
            OwnerAlertService.report("ai_command", e, details);

            CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                    .setTitle(tr(event, "common.error"))
                    .setDescription(tr(event, "ai.failed"))
                    .setColor(Color.RED);
            event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
        }
    }

    private static List<Message.Attachment> collectAttachments(SlashCommandInteractionEvent event) {
        List<Message.Attachment> attachments = new ArrayList<>();
        addAttachmentOption(event, attachments, "attachment");
        addAttachmentOption(event, attachments, "attachment_2");
        addAttachmentOption(event, attachments, "attachment_3");
        return attachments;
    }

    private static void addAttachmentOption(
            SlashCommandInteractionEvent event,
            List<Message.Attachment> attachments,
            String optionName
    ) {
        OptionMapping option = event.getOption(optionName);
        if (option == null) {
            return;
        }
        Message.Attachment attachment = option.getAsAttachment();
        if (attachment != null) {
            attachments.add(attachment);
        }
    }

    private static String buildPromptWithContext(
            SlashCommandInteractionEvent event,
            String prompt,
            List<Message.Attachment> attachments
    ) {
        StringBuilder builder = new StringBuilder(prompt == null ? "" : prompt.trim());

        String referencedMessageContext = extractReplyContextFromTracker(event);
        if (referencedMessageContext.isEmpty()) {
            referencedMessageContext = extractReferencedMessageContextFromLink(event, prompt);
        }
        if (!referencedMessageContext.isEmpty()) {
            builder.append("\n\n[Referenced Message]\n");
            builder.append(referencedMessageContext);
        }

        if (!attachments.isEmpty()) {
            builder.append("\n\n[Attachment Context]\n");
            for (Message.Attachment attachment : attachments) {
                appendAttachmentContext(builder, attachment);
            }
        }

        if (builder.length() > MAX_CONTEXT_LENGTH) {
            return builder.substring(0, MAX_CONTEXT_LENGTH) + "\n\n[Context truncated due size]";
        }
        return builder.toString();
    }

    private static String extractReplyContextFromTracker(SlashCommandInteractionEvent event) {
        ReplyContextTracker.ReplyContext context = ReplyContextTracker.consume(event.getIdLong());
        if (context == null) {
            return "";
        }
        try {
            if (context.getChannelId() != event.getChannel().getIdLong()) {
                return "Reply message is from another channel; skipping for safety.";
            }
            Message message = event.getChannel().retrieveMessageById(context.getMessageId()).complete();
            if (message == null) {
                return "Reply message could not be loaded.";
            }
            User author = message.getAuthor();
            String authorTag = author == null ? "unknown" : author.getAsTag();
            String content = sanitizeForPrompt(trimTo(message.getContentDisplay(), MAX_ATTACHMENT_TEXT_CHARS));
            if (content.isEmpty()) {
                content = "(No text content)";
            }
            return "Author: " + authorTag + "\nContent:\n" + content;
        } catch (Exception e) {
            return "Reply message could not be loaded: " + e.getClass().getSimpleName();
        }
    }

    private static String extractReferencedMessageContextFromLink(SlashCommandInteractionEvent event, String prompt) {
        if (prompt == null || prompt.isEmpty()) {
            return "";
        }
        Matcher matcher = DISCORD_MESSAGE_LINK.matcher(prompt);
        if (!matcher.find()) {
            return "";
        }
        String channelIdRaw = matcher.group(1);
        String messageIdRaw = matcher.group(2);

        try {
            long channelId = Long.parseUnsignedLong(channelIdRaw);
            long messageId = Long.parseUnsignedLong(messageIdRaw);
            if (event.getChannel().getIdLong() != channelId) {
                return "Referenced message link is from another channel; skipping for safety.";
            }
            MessageChannel channel = event.getChannel();
            Message message = channel.retrieveMessageById(messageId).complete();
            if (message == null) {
                return "Referenced message could not be loaded.";
            }
            User author = message.getAuthor();
            String authorTag = author == null ? "unknown" : author.getAsTag();
            String content = sanitizeForPrompt(trimTo(message.getContentDisplay(), MAX_ATTACHMENT_TEXT_CHARS));
            if (content.isEmpty()) {
                content = "(No text content)";
            }
            return "Author: " + authorTag + "\nContent:\n" + content;
        } catch (Exception e) {
            return "Referenced message could not be loaded: " + e.getClass().getSimpleName();
        }
    }

    private static void appendAttachmentContext(StringBuilder builder, Message.Attachment attachment) {
        String fileName = valueOrDefault(attachment.getFileName(), "unknown");
        String contentType = valueOrDefault(attachment.getContentType(), "unknown");
        builder.append("- File: ").append(fileName)
                .append(" | Type: ").append(contentType)
                .append(" | Size: ").append(attachment.getSize()).append(" bytes\n");

        if (attachment.isImage() || attachment.isVideo()) {
            builder.append("  URL: ").append(attachment.getUrl()).append("\n");
            return;
        }

        if (!isTextLike(attachment)) {
            builder.append("  URL: ").append(attachment.getUrl()).append("\n");
            builder.append("  (Binary attachment; only URL/metadata included)\n");
            return;
        }

        if (attachment.getSize() > MAX_ATTACHMENT_DOWNLOAD_BYTES) {
            builder.append("  (Attachment too large for inline text extraction)\n");
            builder.append("  URL: ").append(attachment.getUrl()).append("\n");
            return;
        }

        String text = downloadAttachmentText(attachment);
        if (text.isEmpty()) {
            builder.append("  (Text extraction failed or empty file)\n");
            builder.append("  URL: ").append(attachment.getUrl()).append("\n");
            return;
        }

        builder.append("  Text Preview:\n");
        builder.append(sanitizeForPrompt(trimTo(text, MAX_ATTACHMENT_TEXT_CHARS))).append("\n");
    }

    private static boolean isTextLike(Message.Attachment attachment) {
        String contentType = valueOrDefault(attachment.getContentType(), "").toLowerCase(Locale.ROOT);
        if (contentType.startsWith("text/")) {
            return true;
        }
        if (contentType.contains("json")
                || contentType.contains("xml")
                || contentType.contains("yaml")
                || contentType.contains("javascript")
                || contentType.contains("typescript")
                || contentType.contains("x-www-form-urlencoded")) {
            return true;
        }
        String extension = valueOrDefault(attachment.getFileExtension(), "").toLowerCase(Locale.ROOT);
        return TEXT_EXTENSIONS.contains(extension);
    }

    private static String downloadAttachmentText(Message.Attachment attachment) {
        try (InputStream inputStream = attachment.getProxy().download().get(15, TimeUnit.SECONDS);
             ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int total = 0;
            while (true) {
                int read = inputStream.read(buffer);
                if (read < 0) {
                    break;
                }
                total += read;
                if (total > MAX_ATTACHMENT_DOWNLOAD_BYTES) {
                    outputStream.write(buffer, 0, Math.max(0, read - (total - MAX_ATTACHMENT_DOWNLOAD_BYTES)));
                    break;
                }
                outputStream.write(buffer, 0, read);
            }
            return outputStream.toString(StandardCharsets.UTF_8.name());
        } catch (Exception ignored) {
            return "";
        }
    }

    private static String trimTo(String value, int maxLength) {
        if (value == null) {
            return "";
        }
        if (value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, Math.max(0, maxLength - 3)) + "...";
    }

    private static String sanitizeForPrompt(String value) {
        if (value == null || value.trim().isEmpty()) {
            return "";
        }
        return value.replace("```", "` ` `");
    }

    private static String valueOrDefault(String value, String fallback) {
        if (value == null || value.trim().isEmpty()) {
            return fallback;
        }
        return value;
    }
}
