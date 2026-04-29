package com.bluefoxhost.events;

import com.bluefoxhost.models.GuildMessageConfig;
import com.bluefoxhost.services.DatabaseService;
import com.bluefoxhost.services.GuildMessageService;
import com.bluefoxhost.util.CustomEmbedBuilder;
import com.bluefoxhost.util.I18n;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.IMentionable;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.entities.channel.ChannelType;
import net.dv8tion.jda.api.entities.channel.middleman.GuildChannel;
import net.dv8tion.jda.api.entities.channel.middleman.MessageChannel;
import net.dv8tion.jda.api.events.interaction.ModalInteractionEvent;
import net.dv8tion.jda.api.events.interaction.component.ButtonInteractionEvent;
import net.dv8tion.jda.api.events.interaction.component.EntitySelectInteractionEvent;
import net.dv8tion.jda.api.events.interaction.component.StringSelectInteractionEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.interactions.components.ActionRow;
import net.dv8tion.jda.api.interactions.components.buttons.Button;
import net.dv8tion.jda.api.interactions.components.selections.EntitySelectMenu;
import net.dv8tion.jda.api.interactions.components.selections.SelectOption;
import net.dv8tion.jda.api.interactions.components.selections.StringSelectMenu;
import net.dv8tion.jda.api.interactions.components.text.TextInput;
import net.dv8tion.jda.api.interactions.components.text.TextInputStyle;
import net.dv8tion.jda.api.interactions.modals.Modal;
import net.dv8tion.jda.api.interactions.modals.ModalMapping;

import java.awt.Color;
import java.util.Arrays;
import java.util.List;

public class ConfigInteractions extends ListenerAdapter {
    private static final String PREFIX = "config:";
    private static final String TYPE_SELECT_ID = PREFIX + "type";
    private static final String CHANNEL_SELECT_PREFIX = PREFIX + "channel:";
    private static final String BUTTON_PREFIX = PREFIX + "button:";
    private static final String MODAL_PREFIX = PREFIX + "modal:";
    private static final String ACTION_EDIT = "edit";
    private static final String ACTION_ENABLE = "enable";
    private static final String ACTION_DISABLE = "disable";
    private static final String ACTION_PREVIEW = "preview";

    private static final int MAX_TITLE_LENGTH = 256;
    private static final int MAX_DESCRIPTION_LENGTH = 4000;
    private static final int MAX_FOOTER_LENGTH = 2048;

    private final DatabaseService databaseService;

    public ConfigInteractions(DatabaseService databaseService) {
        this.databaseService = databaseService;
    }

    @Override
    public void onStringSelectInteraction(StringSelectInteractionEvent event) {
        if (!TYPE_SELECT_ID.equals(event.getComponentId())) {
            return;
        }
        if (!canUseConfig(event.getGuild(), event.getMember())) {
            replyUnauthorized(event);
            return;
        }

        String type = event.getValues().isEmpty() ? GuildMessageService.TYPE_WELCOME : event.getValues().get(0);
        event.editMessageEmbeds(buildPanelEmbed(databaseService, event.getGuild(), type).build())
                .setComponents(panelComponents(type))
                .queue();
    }

    @Override
    public void onEntitySelectInteraction(EntitySelectInteractionEvent event) {
        if (!event.getComponentId().startsWith(CHANNEL_SELECT_PREFIX)) {
            return;
        }
        if (!canUseConfig(event.getGuild(), event.getMember())) {
            replyUnauthorized(event);
            return;
        }

        String type = event.getComponentId().substring(CHANNEL_SELECT_PREFIX.length());
        List<IMentionable> values = event.getValues();
        if (values.isEmpty()) {
            replyError(event, language(event.getGuild()), t(event.getGuild(), "config.channel_required"));
            return;
        }

        GuildChannel channel = event.getGuild().getGuildChannelById(values.get(0).getId());
        if (!(channel instanceof MessageChannel)) {
            replyError(event, language(event.getGuild()), t(event.getGuild(), "config.channel_invalid"));
            return;
        }

        GuildMessageConfig current = currentOrDefault(event.getGuild(), type);
        GuildMessageConfig updated = new GuildMessageConfig(
                event.getGuild().getId(),
                type,
                true,
                channel.getId(),
                current.getTitle(),
                current.getDescription(),
                current.getColor(),
                current.getThumbnailUrl(),
                current.getImageUrl(),
                current.getFooter()
        );
        databaseService.setGuildMessageConfig(updated);
        event.editMessageEmbeds(buildPanelEmbed(databaseService, event.getGuild(), type).build())
                .setComponents(panelComponents(type))
                .queue();
    }

    @Override
    public void onButtonInteraction(ButtonInteractionEvent event) {
        if (!event.getComponentId().startsWith(BUTTON_PREFIX)) {
            return;
        }
        if (!canUseConfig(event.getGuild(), event.getMember())) {
            replyUnauthorized(event);
            return;
        }

        String[] parts = event.getComponentId().split(":");
        if (parts.length < 4) {
            replyError(event, language(event.getGuild()), t(event.getGuild(), "config.unknown"));
            return;
        }

        String action = parts[2];
        String type = parts[3];

        if (ACTION_EDIT.equals(action)) {
            event.replyModal(buildEditModal(event.getGuild(), type)).queue();
            return;
        }

        if (ACTION_ENABLE.equals(action)) {
            GuildMessageConfig current = currentOrDefault(event.getGuild(), type);
            if (isBlank(current.getChannelId())) {
                replyError(event, language(event.getGuild()), t(event.getGuild(), "config.channel_required"));
                return;
            }
            databaseService.setGuildMessageConfig(copyWithEnabled(current, true));
            event.editMessageEmbeds(buildPanelEmbed(databaseService, event.getGuild(), type).build())
                    .setComponents(panelComponents(type))
                    .queue();
            return;
        }

        if (ACTION_DISABLE.equals(action)) {
            databaseService.disableGuildMessageConfig(event.getGuild(), type);
            event.editMessageEmbeds(buildPanelEmbed(databaseService, event.getGuild(), type).build())
                    .setComponents(panelComponents(type))
                    .queue();
            return;
        }

        if (ACTION_PREVIEW.equals(action)) {
            GuildMessageConfig config = currentOrDefault(event.getGuild(), type);
            User user = event.getUser();
            event.replyEmbeds(GuildMessageService.buildEmbed(event.getGuild(), user, config).build())
                    .setEphemeral(true)
                    .queue();
            return;
        }

        replyError(event, language(event.getGuild()), t(event.getGuild(), "config.unknown"));
    }

    @Override
    public void onModalInteraction(ModalInteractionEvent event) {
        if (!event.getModalId().startsWith(MODAL_PREFIX)) {
            return;
        }
        if (!canUseConfig(event.getGuild(), event.getMember())) {
            replyUnauthorized(event);
            return;
        }

        String type = event.getModalId().substring(MODAL_PREFIX.length());
        String title = value(event, "title");
        String description = value(event, "description");
        String color = value(event, "color");
        String imageUrl = value(event, "image_url");
        String footer = value(event, "footer");

        String validationError = validate(event.getGuild(), title, description, color, imageUrl, footer);
        if (validationError != null) {
            event.replyEmbeds(CustomEmbedBuilder.error(t(event.getGuild(), "common.error"), validationError).build())
                    .setEphemeral(true)
                    .queue();
            return;
        }

        GuildMessageConfig current = currentOrDefault(event.getGuild(), type);
        GuildMessageConfig updated = new GuildMessageConfig(
                event.getGuild().getId(),
                type,
                current.isEnabled(),
                current.getChannelId(),
                emptyToNull(title),
                emptyToNull(description),
                emptyToNull(color),
                current.getThumbnailUrl(),
                emptyToNull(imageUrl),
                emptyToNull(footer)
        );
        databaseService.setGuildMessageConfig(updated);

        event.editMessageEmbeds(buildPanelEmbed(databaseService, event.getGuild(), type).build())
                .setComponents(panelComponents(type))
                .queue();
    }

    public static CustomEmbedBuilder buildPanelEmbed(DatabaseService databaseService, Guild guild, String type) {
        GuildMessageConfig config = databaseService.getGuildMessageConfig(guild, type);
        String lang = language(guild, databaseService);
        String channel = I18n.t(lang, "common.none");
        String enabled = "false";
        String title = GuildMessageService.defaultTitle(type);
        String description = GuildMessageService.defaultDescription(type);
        String color = I18n.t(lang, "common.none");
        String image = I18n.t(lang, "common.none");
        String footer = I18n.t(lang, "common.none");

        if (config != null) {
            enabled = String.valueOf(config.isEnabled());
            if (config.getChannelId() != null) {
                GuildChannel guildChannel = guild.getGuildChannelById(config.getChannelId());
                channel = guildChannel == null ? "`" + config.getChannelId() + "`" : guildChannel.getAsMention();
            }
            title = defaultIfBlank(config.getTitle(), title);
            description = defaultIfBlank(config.getDescription(), description);
            color = defaultIfBlank(config.getColor(), color);
            image = defaultIfBlank(config.getImageUrl(), image);
            footer = defaultIfBlank(config.getFooter(), footer);
        }

        return new CustomEmbedBuilder()
                .setTitle(I18n.t(lang, "config.panel_title"))
                .setDescription(I18n.t(lang, "config.panel_desc", displayType(type)))
                .setField(I18n.t(lang, "config.status_enabled"), enabled, true)
                .setField(I18n.t(lang, "config.status_channel"), channel, true)
                .setField(I18n.t(lang, "config.status_color"), color, true)
                .setField(I18n.t(lang, "config.status_title_field"), title, false)
                .setField(I18n.t(lang, "config.status_description"), description, false)
                .setField(I18n.t(lang, "config.status_image"), image, false)
                .setField(I18n.t(lang, "config.status_footer"), footer, false)
                .setField(I18n.t(lang, "config.placeholders_title"), I18n.t(lang, "config.placeholders_value"), false);
    }

    public static List<ActionRow> panelComponents(String type) {
        StringSelectMenu typeSelect = StringSelectMenu.create(TYPE_SELECT_ID)
                .addOptions(
                        SelectOption.of("Welcome Messages", GuildMessageService.TYPE_WELCOME)
                                .withDescription("Messages sent when a member joins")
                                .withDefault(GuildMessageService.TYPE_WELCOME.equals(type)),
                        SelectOption.of("Leave Messages", GuildMessageService.TYPE_LEAVE)
                                .withDescription("Messages sent when a member leaves")
                                .withDefault(GuildMessageService.TYPE_LEAVE.equals(type))
                )
                .build();

        EntitySelectMenu channelSelect = EntitySelectMenu.create(CHANNEL_SELECT_PREFIX + type, EntitySelectMenu.SelectTarget.CHANNEL)
                .setChannelTypes(ChannelType.TEXT, ChannelType.NEWS)
                .setPlaceholder("Select message channel")
                .build();

        return Arrays.asList(
                ActionRow.of(typeSelect),
                ActionRow.of(channelSelect),
                ActionRow.of(
                        Button.primary(BUTTON_PREFIX + ACTION_EDIT + ":" + type, "Edit Embed"),
                        Button.success(BUTTON_PREFIX + ACTION_ENABLE + ":" + type, "Enable"),
                        Button.danger(BUTTON_PREFIX + ACTION_DISABLE + ":" + type, "Disable"),
                        Button.secondary(BUTTON_PREFIX + ACTION_PREVIEW + ":" + type, "Preview")
                )
        );
    }

    private Modal buildEditModal(Guild guild, String type) {
        GuildMessageConfig config = currentOrDefault(guild, type);
        return Modal.create(MODAL_PREFIX + type, "Edit " + displayType(type) + " embed")
                .addActionRow(textInput("title", "Title", TextInputStyle.SHORT, MAX_TITLE_LENGTH, defaultIfBlank(config.getTitle(), GuildMessageService.defaultTitle(type)), false))
                .addActionRow(textInput("description", "Description", TextInputStyle.PARAGRAPH, MAX_DESCRIPTION_LENGTH, defaultIfBlank(config.getDescription(), GuildMessageService.defaultDescription(type)), false))
                .addActionRow(textInput("color", "Color", TextInputStyle.SHORT, 16, defaultIfBlank(config.getColor(), ""), false))
                .addActionRow(textInput("image_url", "Image URL", TextInputStyle.SHORT, 1000, defaultIfBlank(config.getImageUrl(), ""), false))
                .addActionRow(textInput("footer", "Footer", TextInputStyle.SHORT, MAX_FOOTER_LENGTH, defaultIfBlank(config.getFooter(), ""), false))
                .build();
    }

    private static TextInput textInput(String id, String label, TextInputStyle style, int maxLength, String value, boolean required) {
        TextInput.Builder builder = TextInput.create(id, label, style)
                .setRequired(required)
                .setMaxLength(maxLength);
        if (!isBlank(value)) {
            builder.setValue(value);
        }
        return builder.build();
    }

    private GuildMessageConfig currentOrDefault(Guild guild, String type) {
        GuildMessageConfig config = databaseService.getGuildMessageConfig(guild, type);
        if (config != null) {
            return config;
        }
        return new GuildMessageConfig(
                guild.getId(),
                type,
                false,
                null,
                null,
                null,
                null,
                null,
                null,
                null
        );
    }

    private static GuildMessageConfig copyWithEnabled(GuildMessageConfig config, boolean enabled) {
        return new GuildMessageConfig(
                config.getGuildId(),
                config.getType(),
                enabled,
                config.getChannelId(),
                config.getTitle(),
                config.getDescription(),
                config.getColor(),
                config.getThumbnailUrl(),
                config.getImageUrl(),
                config.getFooter()
        );
    }

    private String validate(Guild guild, String title, String description, String color, String imageUrl, String footer) {
        String lang = language(guild);
        if (title.length() > MAX_TITLE_LENGTH) {
            return I18n.t(lang, "config.title_too_long", MAX_TITLE_LENGTH);
        }
        if (description.length() > MAX_DESCRIPTION_LENGTH) {
            return I18n.t(lang, "config.description_too_long", MAX_DESCRIPTION_LENGTH);
        }
        if (footer.length() > MAX_FOOTER_LENGTH) {
            return I18n.t(lang, "config.footer_too_long", MAX_FOOTER_LENGTH);
        }
        if (!isBlank(color) && GuildMessageService.parseColor(color) == null) {
            return I18n.t(lang, "config.color_invalid");
        }
        if (!isBlank(imageUrl) && !isValidHttpUrl(imageUrl)) {
            return I18n.t(lang, "config.image_invalid");
        }
        return null;
    }

    private static String value(ModalInteractionEvent event, String id) {
        ModalMapping mapping = event.getValue(id);
        return mapping == null ? "" : mapping.getAsString().trim();
    }

    private static boolean canUseConfig(Guild guild, Member member) {
        return guild != null && member != null && member.hasPermission(Permission.ADMINISTRATOR);
    }

    private void replyUnauthorized(net.dv8tion.jda.api.events.interaction.component.GenericComponentInteractionCreateEvent event) {
        replyError(event, language(event.getGuild()), t(event.getGuild(), "error.no_permission_admin"));
    }

    private void replyUnauthorized(ModalInteractionEvent event) {
        event.replyEmbeds(CustomEmbedBuilder.error(t(event.getGuild(), "common.error"), t(event.getGuild(), "error.no_permission_admin")).build())
                .setEphemeral(true)
                .queue();
    }

    private void replyError(net.dv8tion.jda.api.events.interaction.component.GenericComponentInteractionCreateEvent event, String lang, String description) {
        event.replyEmbeds(CustomEmbedBuilder.error(I18n.t(lang, "common.error"), description).build())
                .setEphemeral(true)
                .queue();
    }

    private static String language(Guild guild) {
        return language(guild, com.bluefoxhost.core.AppContextHolder.get().databaseService());
    }

    private static String language(Guild guild, DatabaseService databaseService) {
        if (guild == null) {
            return I18n.DEFAULT_LANGUAGE;
        }
        return databaseService.getGuildLanguage(guild);
    }

    private static String t(Guild guild, String key, Object... args) {
        return I18n.t(language(guild), key, args);
    }

    private static String displayType(String type) {
        return GuildMessageService.TYPE_LEAVE.equals(type) ? "leave" : "welcome";
    }

    private static boolean isValidHttpUrl(String value) {
        return value.startsWith("https://") || value.startsWith("http://");
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private static String emptyToNull(String value) {
        return isBlank(value) ? null : value;
    }

    private static String defaultIfBlank(String value, String fallback) {
        return isBlank(value) ? fallback : value;
    }
}
