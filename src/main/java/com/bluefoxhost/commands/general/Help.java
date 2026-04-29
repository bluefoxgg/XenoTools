package com.bluefoxhost.commands.general;

import com.bluefoxhost.commands.Command;
import com.bluefoxhost.util.CustomEmbedBuilder;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.build.CommandData;
import net.dv8tion.jda.api.interactions.commands.build.Commands;

import java.util.List;
import java.util.Map;
import java.util.Comparator;
import java.util.HashMap;
import java.util.stream.Collectors;

public class Help extends Command {

    public Help() {
        super(Commands.slash("help", "Get the bot's help"));
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                .setTitle(tr(event, "help.title"));

        Map<String, List<String>> commandGroups = registry().registeredCommands().stream()
                .collect(Collectors.groupingBy(
                        command -> categoryFor(event, command),
                        HashMap::new,
                        Collectors.mapping(
                                command -> "`" + command.getCommandData().getName() + "`",
                                Collectors.collectingAndThen(Collectors.toList(), Help::toSortedList)
                        )
                ));

        commandGroups.entrySet().stream()
                .sorted(
                        Comparator.comparingInt((Map.Entry<String, List<String>> entry) -> categoryOrder(event, entry.getKey()))
                                .thenComparing(Map.Entry::getKey, String.CASE_INSENSITIVE_ORDER)
                )
                .forEach(entry -> embedBuilder.setField(entry.getKey(), String.join(", ", entry.getValue()), false));

        event.replyEmbeds(embedBuilder.build())
                .queue();
    }

    private String categoryFor(SlashCommandInteractionEvent event, Command command) {
        Package commandPackage = command.getClass().getPackage();
        String packageName = commandPackage == null ? "" : commandPackage.getName();
        String[] parts = packageName.split("\\.");
        String category = parts.length == 0 ? "Other" : parts[parts.length - 1];
        if ("commands".equals(category)) {
            return tr(event, "help.category.other");
        }
        if ("general".equalsIgnoreCase(category)) {
            return tr(event, "help.category.general");
        }
        if ("admin".equalsIgnoreCase(category)) {
            return tr(event, "help.category.admin");
        }
        if ("sports".equalsIgnoreCase(category)) {
            return tr(event, "help.category.sports");
        }
        return tr(event, "help.category.other");
    }

    private static List<String> toSortedList(List<String> commands) {
        return commands.stream()
                .distinct()
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .collect(Collectors.toList());
    }

    private int categoryOrder(SlashCommandInteractionEvent event, String category) {
        if (tr(event, "help.category.general").equalsIgnoreCase(category)) {
            return 0;
        }
        if (tr(event, "help.category.admin").equalsIgnoreCase(category)) {
            return 1;
        }
        if (tr(event, "help.category.sports").equalsIgnoreCase(category)) {
            return 2;
        }
        return 3;
    }
}
