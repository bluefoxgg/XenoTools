package com.bluefoxhost.services;

import com.bluefoxhost.commands.Command;
import net.dv8tion.jda.api.events.interaction.command.CommandAutoCompleteInteractionEvent;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

public class CommandRegistry {
    private final Map<String, Command> commands = new HashMap<>();

    public void register(Command command) {
        commands.put(command.getCommandData().getName(), command);
    }

    public void register(Command... commandList) {
        for (Command command : commandList) {
            register(command);
        }
    }

    public Collection<Command> registeredCommands() {
        return Collections.unmodifiableCollection(commands.values());
    }

    public void remove(String commandName) {
        commands.remove(commandName);
    }

    public void handle(SlashCommandInteractionEvent event) {
        Command command = commands.get(event.getName());
        if (command != null) {
            command.execute(event);
        }
    }

    public void handle(CommandAutoCompleteInteractionEvent event) {
        Command command = commands.get(event.getName());
        if (command != null) {
            command.autocomplete(event);
        }
    }
}
