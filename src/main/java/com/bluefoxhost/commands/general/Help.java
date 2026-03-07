package com.bluefoxhost.commands.general;

import com.bluefoxhost.commands.Command;
import com.bluefoxhost.handlers.CommandHandler;
import com.bluefoxhost.util.CustomEmbedBuilder;
import net.dv8tion.jda.api.events.interaction.SlashCommandEvent;
import net.dv8tion.jda.api.interactions.commands.build.CommandData;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Comparator;
import java.util.HashMap;
import java.util.stream.Collectors;

public class Help extends Command {

    private static final String TITLE = "Help";

    public Help() {
        super(new CommandData("help", "Get the bot's help"));
    }

    @Override
    public void execute(SlashCommandEvent event) {
        CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                .setTitle(TITLE);

        Map<String, List<String>> commandGroups = CommandHandler.getRegisteredCommands().stream()
                .collect(Collectors.groupingBy(
                        Help::categoryFor,
                        HashMap::new,
                        Collectors.mapping(
                                command -> "`" + command.getCommandData().getName() + "`",
                                Collectors.collectingAndThen(Collectors.toList(), Help::toSortedList)
                        )
                ));

        commandGroups.entrySet().stream()
                .sorted(
                        Comparator.comparingInt((Map.Entry<String, List<String>> entry) -> categoryOrder(entry.getKey()))
                                .thenComparing(Map.Entry::getKey, String.CASE_INSENSITIVE_ORDER)
                )
                .forEach(entry -> embedBuilder.setField(entry.getKey(), String.join(", ", entry.getValue()), false));

        event.replyEmbeds(embedBuilder.build())
                .queue();
    }

    private static String categoryFor(Command command) {
        Package commandPackage = command.getClass().getPackage();
        String packageName = commandPackage == null ? "" : commandPackage.getName();
        String[] parts = packageName.split("\\.");
        String category = parts.length == 0 ? "Other" : parts[parts.length - 1];
        if ("commands".equals(category)) {
            return "Other";
        }

        return category.substring(0, 1).toUpperCase(Locale.ROOT) + category.substring(1);
    }

    private static List<String> toSortedList(List<String> commands) {
        return commands.stream()
                .distinct()
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .collect(Collectors.toList());
    }

    private static int categoryOrder(String category) {
        if ("General".equalsIgnoreCase(category)) {
            return 0;
        }
        if ("Admin".equalsIgnoreCase(category)) {
            return 1;
        }
        return 2;
    }
}
