package com.bluefoxhost.commands;

import com.bluefoxhost.handlers.DatabaseHandler;
import com.bluefoxhost.util.I18n;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.events.interaction.SlashCommandEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.interactions.commands.build.CommandData;

public abstract class Command extends ListenerAdapter {

    private final CommandData commandData;

    protected Command(CommandData commandData) {
        this.commandData = commandData;
    }

    public CommandData getCommandData() {
        return commandData;
    }

    @Override
    public void onSlashCommand(SlashCommandEvent event) {
        if (event.getName().equals(commandData.getName())) execute(event);
    }

    protected String language(SlashCommandEvent event) {
        Guild guild = event.getGuild();
        if (guild == null) {
            return I18n.DEFAULT_LANGUAGE;
        }
        DatabaseHandler instance = DatabaseHandler.getInstance();
        if (instance == null) {
            return I18n.DEFAULT_LANGUAGE;
        }
        return instance.getGuildLanguage(guild);
    }

    protected String tr(SlashCommandEvent event, String key, Object... args) {
        return I18n.t(language(event), key, args);
    }

    public abstract void execute(SlashCommandEvent event);
}
