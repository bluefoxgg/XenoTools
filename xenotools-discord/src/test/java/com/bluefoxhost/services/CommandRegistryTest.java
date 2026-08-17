package com.bluefoxhost.services;

import com.bluefoxhost.commands.Command;
import net.dv8tion.jda.api.events.interaction.command.CommandAutoCompleteInteractionEvent;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CommandRegistryTest {
    @Test
    void registersDispatchesReplacesAndRemovesCommands() {
        CommandRegistry registry = new CommandRegistry();
        RecordingCommand first = new RecordingCommand("sample");
        RecordingCommand replacement = new RecordingCommand("sample");
        SlashCommandInteractionEvent slash = mock(SlashCommandInteractionEvent.class);
        when(slash.getName()).thenReturn("sample");

        registry.register(first);
        assertEquals(1, registry.registeredCommands().size());
        registry.handle(slash);
        assertEquals(1, first.executions);

        registry.register(replacement);
        registry.handle(slash);
        assertEquals(1, first.executions);
        assertEquals(1, replacement.executions);
        assertThrows(UnsupportedOperationException.class, () -> registry.registeredCommands().clear());

        registry.remove("sample");
        registry.handle(slash);
        assertEquals(1, replacement.executions);
        assertTrue(registry.registeredCommands().isEmpty());
    }

    @Test
    void dispatchesAutocompleteAndIgnoresUnknownCommands() {
        CommandRegistry registry = new CommandRegistry();
        RecordingCommand command = new RecordingCommand("known");
        registry.register(command);
        CommandAutoCompleteInteractionEvent known = mock(CommandAutoCompleteInteractionEvent.class);
        CommandAutoCompleteInteractionEvent unknown = mock(CommandAutoCompleteInteractionEvent.class);
        when(known.getName()).thenReturn("known");
        when(unknown.getName()).thenReturn("unknown");

        registry.handle(known);
        registry.handle(unknown);

        assertEquals(1, command.autocompletions);
    }

    private static final class RecordingCommand extends Command {
        int executions;
        int autocompletions;

        RecordingCommand(String name) {
            super(Commands.slash(name, "test command"));
        }

        @Override
        public void execute(SlashCommandInteractionEvent event) {
            executions++;
        }

        @Override
        public void autocomplete(CommandAutoCompleteInteractionEvent event) {
            autocompletions++;
        }
    }
}
