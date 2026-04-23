package com.bluefoxhost.commands.admin;

import com.bluefoxhost.commands.Command;
import com.bluefoxhost.util.AppInfo;
import com.bluefoxhost.util.CustomEmbedBuilder;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;

import java.awt.Color;

public class Embed extends Command {
    private static final int MAX_TITLE_LENGTH = 256;
    private static final int MAX_DESCRIPTION_LENGTH = 4096;
    private static final int MAX_FIELD_NAME_LENGTH = 256;
    private static final int MAX_FIELD_VALUE_LENGTH = 1024;
    private static final int MAX_FOOTER_LENGTH = 2048;
    private static final int MAX_EMBED_LENGTH = 6000;

    public Embed() {
        super(Commands.slash("embed", "Post a custom embed (admin only)")
                .addOptions(
                        new OptionData(OptionType.STRING, "title", "Embed title", false),
                        new OptionData(OptionType.STRING, "title_url", "URL for clickable title", false),
                        new OptionData(OptionType.STRING, "description", "Embed description", false),
                        new OptionData(OptionType.STRING, "footer", "Embed footer text", false),
                        new OptionData(OptionType.STRING, "color", "Hex color, e.g. #00AEEF", false),
                        new OptionData(OptionType.STRING, "thumbnail_url", "Thumbnail image URL", false),
                        new OptionData(OptionType.STRING, "image_url", "Main image URL", false),
                        new OptionData(OptionType.STRING, "field_name", "Optional field name", false),
                        new OptionData(OptionType.STRING, "field_value", "Optional field value", false),
                        new OptionData(OptionType.BOOLEAN, "field_inline", "Whether the optional field is inline", false)
                ));
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        if (event.getGuild() == null || event.getMember() == null) {
            CustomEmbedBuilder embedBuilder = CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, "error.guild_only"));
            event.replyEmbeds(embedBuilder.build()).setEphemeral(true).queue();
            return;
        }

        if (!event.getMember().hasPermission(Permission.ADMINISTRATOR)) {
            CustomEmbedBuilder embedBuilder = CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, "error.no_permission_admin"));
            event.replyEmbeds(embedBuilder.build()).setEphemeral(true).queue();
            return;
        }

        String title = option(event, "title");
        String titleUrl = option(event, "title_url");
        String description = option(event, "description");
        String footer = option(event, "footer");
        String colorRaw = option(event, "color");
        String thumbnailUrl = option(event, "thumbnail_url");
        String imageUrl = option(event, "image_url");
        String fieldName = option(event, "field_name");
        String fieldValue = option(event, "field_value");
        boolean fieldInline = event.getOption("field_inline") != null && event.getOption("field_inline").getAsBoolean();

        if (isBlank(title) && isBlank(description) && isBlank(footer) && isBlank(thumbnailUrl) && isBlank(imageUrl) && isBlank(fieldName) && isBlank(fieldValue)) {
            replyError(event, "Provide at least one embed value (title, description, footer, image, thumbnail, or field).");
            return;
        }

        if (isBlank(fieldName) ^ isBlank(fieldValue)) {
            replyError(event, "Provide both `field_name` and `field_value` together.");
            return;
        }

        if (!isBlank(titleUrl) && !isValidHttpUrl(titleUrl)) {
            replyError(event, "Invalid `title_url`. Use a full `http://` or `https://` URL.");
            return;
        }
        if (!isBlank(thumbnailUrl) && !isValidHttpUrl(thumbnailUrl)) {
            replyError(event, "Invalid `thumbnail_url`. Use a full `http://` or `https://` URL.");
            return;
        }
        if (!isBlank(imageUrl) && !isValidHttpUrl(imageUrl)) {
            replyError(event, "Invalid `image_url`. Use a full `http://` or `https://` URL.");
            return;
        }

        Color parsedColor = parseColor(colorRaw);
        if (!isBlank(colorRaw) && parsedColor == null) {
            replyError(event, "Invalid `color`. Use hex format like `#00AEEF`.");
            return;
        }

        String validationError = validateEmbedSize(title, description, footer, fieldName, fieldValue);
        if (validationError != null) {
            replyError(event, validationError);
            return;
        }

        CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder();
        embedBuilder
                .setTitleIfPresent(title, titleUrl)
                .setDescriptionIfPresent(description)
                .setFooterIfPresent(footer);
        if (parsedColor != null) {
            embedBuilder.setColor(parsedColor);
        }
        embedBuilder
                .setThumbnailIfPresent(thumbnailUrl)
                .setImageIfPresent(imageUrl)
                .setFieldIfPresent(fieldName, fieldValue, fieldInline);

        event.deferReply(true).queue();
        event.getChannel().sendMessageEmbeds(embedBuilder.build()).queue(
                sent -> {
                    CustomEmbedBuilder success = CustomEmbedBuilder.success(tr(event, "common.success"), "Embed posted: " + sent.getJumpUrl());
                    event.getHook().editOriginalEmbeds(success.build()).queue();
                },
                failure -> {
                    CustomEmbedBuilder error = CustomEmbedBuilder.error(
                            tr(event, "common.error"),
                            "Failed to post embed. Check channel permissions and URLs."
                    );
                    event.getHook().editOriginalEmbeds(error.build()).queue();
                }
        );
    }

    private static String option(SlashCommandInteractionEvent event, String name) {
        return event.getOption(name) == null ? "" : event.getOption(name).getAsString().trim();
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private static boolean isValidHttpUrl(String value) {
        if (isBlank(value)) {
            return false;
        }
        return value.startsWith("https://") || value.startsWith("http://");
    }

    private static Color parseColor(String raw) {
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
            int rgb = Integer.parseInt(normalized, 16);
            return new Color(rgb);
        } catch (Exception ignored) {
            return null;
        }
    }

    private static String validateEmbedSize(String title, String description, String footer, String fieldName, String fieldValue) {
        if (length(title) > MAX_TITLE_LENGTH) {
            return "`title` must be " + MAX_TITLE_LENGTH + " characters or fewer.";
        }
        if (length(description) > MAX_DESCRIPTION_LENGTH) {
            return "`description` must be " + MAX_DESCRIPTION_LENGTH + " characters or fewer.";
        }
        String effectiveFooter = isBlank(footer) ? AppInfo.footerText() : footer;
        if (length(effectiveFooter) > MAX_FOOTER_LENGTH) {
            return "`footer` must be " + MAX_FOOTER_LENGTH + " characters or fewer.";
        }
        if (length(fieldName) > MAX_FIELD_NAME_LENGTH) {
            return "`field_name` must be " + MAX_FIELD_NAME_LENGTH + " characters or fewer.";
        }
        if (length(fieldValue) > MAX_FIELD_VALUE_LENGTH) {
            return "`field_value` must be " + MAX_FIELD_VALUE_LENGTH + " characters or fewer.";
        }

        int totalLength = length(title) + length(description) + length(effectiveFooter) + length(fieldName) + length(fieldValue);
        if (totalLength > MAX_EMBED_LENGTH) {
            return "Embed content must be " + MAX_EMBED_LENGTH + " characters or fewer.";
        }
        return null;
    }

    private static int length(String value) {
        return value == null ? 0 : value.length();
    }

    private void replyError(SlashCommandInteractionEvent event, String message) {
        CustomEmbedBuilder error = CustomEmbedBuilder.error(tr(event, "common.error"), message);
        event.replyEmbeds(error.build()).setEphemeral(true).queue();
    }
}
