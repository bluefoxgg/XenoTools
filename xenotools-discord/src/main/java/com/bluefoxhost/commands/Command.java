package com.bluefoxhost.commands;

import com.bluefoxhost.core.AppContextHolder;
import com.bluefoxhost.services.CommandRegistry;
import com.bluefoxhost.services.CounterService;
import com.bluefoxhost.services.DatabaseService;
import com.bluefoxhost.services.PresenceService;
import com.bluefoxhost.services.AiService;
import com.bluefoxhost.services.WatchService;
import com.bluefoxhost.util.I18n;
import com.bluefoxhost.util.CustomEmbedBuilder;
import io.github.cdimascio.dotenv.Dotenv;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.events.interaction.command.CommandAutoCompleteInteractionEvent;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.interactions.commands.build.CommandData;
import net.dv8tion.jda.api.interactions.commands.build.Commands;

public abstract class Command extends ListenerAdapter {

    private final CommandData commandData;
    private static final Dotenv DOTENV = Dotenv.configure().ignoreIfMissing().load();
    private static final String OWNER_USER_ID = DOTENV.get("OWNER_USER_ID", "");
    private static final String BOT_OWNER_ID = DOTENV.get("BOT_OWNER_ID", "");
    private static final boolean NETWORK_TOOLS_ENABLED =
            Boolean.parseBoolean(DOTENV.get("DISCORD_ENABLE_NETWORK_TOOLS", "false"));
    private static final boolean AI_ENABLED =
            Boolean.parseBoolean(DOTENV.get("DISCORD_ENABLE_AI", "false"));

    protected Command(CommandData commandData) {
        this.commandData = commandData;
    }

    public CommandData getCommandData() {
        return commandData;
    }

    @Override
    public void onSlashCommandInteraction(SlashCommandInteractionEvent event) {
        if (event.getName().equals(commandData.getName())) execute(event);
    }

    protected String language(SlashCommandInteractionEvent event) {
        Guild guild = event.getGuild();
        if (guild == null) {
            return I18n.DEFAULT_LANGUAGE;
        }
        return database().getGuildLanguage(guild);
    }

    protected String tr(SlashCommandInteractionEvent event, String key, Object... args) {
        return I18n.t(language(event), key, args);
    }

    protected DatabaseService database() {
        return AppContextHolder.get().databaseService();
    }

    protected CommandRegistry registry() {
        return AppContextHolder.get().commandRegistry();
    }

    protected CounterService counters() {
        return AppContextHolder.get().counterService();
    }

    protected PresenceService presence() {
        return AppContextHolder.get().presenceService();
    }

    protected AiService ai() {
        return AppContextHolder.get().aiService();
    }

    protected WatchService watches() {
        return AppContextHolder.get().watchService();
    }

    protected boolean isOwnerUser(SlashCommandInteractionEvent event) {
        if (event == null || event.getUser() == null) {
            return false;
        }
        String userId = event.getUser().getId();
        return (!OWNER_USER_ID.trim().isEmpty() && OWNER_USER_ID.equals(userId))
                || (!BOT_OWNER_ID.trim().isEmpty() && BOT_OWNER_ID.equals(userId));
    }

    protected boolean requirePremiumNetwork(SlashCommandInteractionEvent event) {
        return requireFeature(event, NETWORK_TOOLS_ENABLED, "This network tool is disabled by the bot operator.");
    }

    protected boolean requirePremiumFeature(SlashCommandInteractionEvent event) {
        return requireFeature(event, AI_ENABLED, "AI is disabled by the bot operator.");
    }

    private boolean requireFeature(SlashCommandInteractionEvent event, boolean enabled, String disabledMessage) {
        if (isOwnerUser(event)) {
            return true;
        }
        if (enabled) {
            return true;
        }
        event.replyEmbeds(CustomEmbedBuilder.error(tr(event, "common.error"), disabledMessage).build())
                .setEphemeral(true)
                .queue();
        return false;
    }

    public abstract void execute(SlashCommandInteractionEvent event);

    public void autocomplete(CommandAutoCompleteInteractionEvent event) {
        // Optional per-command autocomplete handling.
    }
}
