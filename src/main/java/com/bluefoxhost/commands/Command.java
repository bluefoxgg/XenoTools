package com.bluefoxhost.commands;

import com.bluefoxhost.core.AppContextHolder;
import com.bluefoxhost.services.CommandRegistry;
import com.bluefoxhost.services.CounterService;
import com.bluefoxhost.services.DatabaseService;
import com.bluefoxhost.services.PresenceService;
import com.bluefoxhost.services.AiService;
import com.bluefoxhost.services.discord.DiscordClient;
import com.bluefoxhost.util.I18n;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.events.interaction.command.CommandAutoCompleteInteractionEvent;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.interactions.commands.build.CommandData;
import net.dv8tion.jda.api.interactions.commands.build.Commands;

public abstract class Command extends ListenerAdapter {

    private final CommandData commandData;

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

    protected DiscordClient discord() {
        return AppContextHolder.get().discordClient();
    }

    public abstract void execute(SlashCommandInteractionEvent event);

    public void autocomplete(CommandAutoCompleteInteractionEvent event) {
        // Optional per-command autocomplete handling.
    }
}
