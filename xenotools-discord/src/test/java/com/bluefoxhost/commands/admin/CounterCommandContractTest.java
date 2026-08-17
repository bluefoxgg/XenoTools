package com.bluefoxhost.commands.admin;

import net.dv8tion.jda.api.interactions.commands.Command;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;
import net.dv8tion.jda.api.interactions.commands.build.SubcommandData;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class CounterCommandContractTest {
    @Test
    void preservesCounterCommandAndAllTopLevelOperations() {
        SlashCommandData data = (SlashCommandData) new Counter().getCommandData();
        assertEquals("counter", data.getName());
        assertEquals(Set.of("create", "list", "status", "refresh", "backup", "clear", "import"),
                data.getSubcommands().stream().map(SubcommandData::getName).collect(Collectors.toSet()));
    }

    @Test
    void preservesAllNineCounterTypesAndFiveChannelKinds() {
        SubcommandData create = ((SlashCommandData) new Counter().getCommandData()).getSubcommands().stream()
                .filter(command -> command.getName().equals("create"))
                .findFirst().orElseThrow();

        assertEquals(Set.of(
                        "members", "roles", "channels", "text_channels", "voice_channels",
                        "boosts", "uptime", "bans", "server_age"),
                choices(option(create, "type")));
        assertEquals(Set.of("voice", "text", "category", "announcement", "stage"),
                choices(option(create, "channel_kind")));
        assertFalse(option(create, "channel_kind").isRequired());
    }

    @Test
    void preservesMemberAndBoostGoalOperations() {
        var goal = ((SlashCommandData) new Counter().getCommandData()).getSubcommandGroups().stream()
                .filter(group -> group.getName().equals("goal"))
                .findFirst().orElseThrow();
        assertEquals(Set.of("set", "clear", "list"),
                goal.getSubcommands().stream().map(SubcommandData::getName).collect(Collectors.toSet()));

        for (SubcommandData subcommand : goal.getSubcommands()) {
            if (!subcommand.getName().equals("list")) {
                assertEquals(Set.of("members", "boosts"), choices(option(subcommand, "type")));
            }
        }
        OptionData target = option(goal.getSubcommands().stream()
                .filter(command -> command.getName().equals("set")).findFirst().orElseThrow(), "target");
        assertTrue(target.isRequired());
    }

    private static OptionData option(SubcommandData subcommand, String name) {
        return subcommand.getOptions().stream()
                .filter(option -> option.getName().equals(name))
                .findFirst().orElseThrow();
    }

    private static Set<String> choices(OptionData option) {
        return option.getChoices().stream().map(Command.Choice::getAsString).collect(Collectors.toSet());
    }
}
