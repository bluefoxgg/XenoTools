package com.bluefoxhost.commands.general;

import com.bluefoxhost.commands.Command;
import com.bluefoxhost.util.CustomEmbedBuilder;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class Password extends Command {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String UPPER = "ABCDEFGHJKLMNPQRSTUVWXYZ";
    private static final String LOWER = "abcdefghijkmnopqrstuvwxyz";
    private static final String NUMBERS = "23456789";
    private static final String SYMBOLS = "!@#$%^&*()-_=+[]{};:,.?";
    private static final String AMBIGUOUS = "0O1Il|`'";

    public Password() {
        super(Commands.slash("password", "Generate secure passwords")
                .addOptions(
                        new OptionData(OptionType.INTEGER, "length", "Password length from 8 to 128", false),
                        new OptionData(OptionType.INTEGER, "count", "Number of passwords from 1 to 10", false),
                        new OptionData(OptionType.BOOLEAN, "uppercase", "Include uppercase letters", false),
                        new OptionData(OptionType.BOOLEAN, "lowercase", "Include lowercase letters", false),
                        new OptionData(OptionType.BOOLEAN, "numbers", "Include numbers", false),
                        new OptionData(OptionType.BOOLEAN, "symbols", "Include symbols", false),
                        new OptionData(OptionType.BOOLEAN, "exclude_ambiguous", "Exclude ambiguous characters", false),
                        new OptionData(OptionType.BOOLEAN, "private", "Whether only you should see the response", false)
                ));
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        int length = clamp(intValue(event.getOption("length"), 20), 8, 128);
        int count = clamp(intValue(event.getOption("count"), 1), 1, 10);
        boolean anyGroupSpecified = event.getOption("uppercase") != null || event.getOption("lowercase") != null
                || event.getOption("numbers") != null || event.getOption("symbols") != null;
        boolean upper = anyGroupSpecified ? bool(event.getOption("uppercase")) : true;
        boolean lower = anyGroupSpecified ? bool(event.getOption("lowercase")) : true;
        boolean numbers = anyGroupSpecified ? bool(event.getOption("numbers")) : true;
        boolean symbols = anyGroupSpecified ? bool(event.getOption("symbols")) : true;
        boolean excludeAmbiguous = bool(event.getOption("exclude_ambiguous"));
        boolean ephemeral = event.getOption("private") == null || event.getOption("private").getAsBoolean();

        List<String> groups = new ArrayList<>();
        if (upper) groups.add(clean(UPPER, excludeAmbiguous));
        if (lower) groups.add(clean(LOWER, excludeAmbiguous));
        if (numbers) groups.add(clean(NUMBERS, excludeAmbiguous));
        if (symbols) groups.add(clean(SYMBOLS, excludeAmbiguous));
        if (groups.isEmpty() || length < groups.size()) {
            event.replyEmbeds(CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, "password.invalid_groups")).build()).setEphemeral(true).queue();
            return;
        }

        StringBuilder output = new StringBuilder();
        for (int i = 0; i < count; i++) {
            output.append("`").append(generate(length, groups)).append("`");
            if (i + 1 < count) output.append("\n");
        }
        event.replyEmbeds(new CustomEmbedBuilder()
                        .setTitle(tr(event, "password.title"))
                        .setDescription(output.toString())
                        .build())
                .setEphemeral(ephemeral)
                .queue();
    }

    private String generate(int length, List<String> groups) {
        StringBuilder all = new StringBuilder();
        List<Character> chars = new ArrayList<>();
        for (String group : groups) {
            all.append(group);
            chars.add(group.charAt(RANDOM.nextInt(group.length())));
        }
        while (chars.size() < length) {
            chars.add(all.charAt(RANDOM.nextInt(all.length())));
        }
        Collections.shuffle(chars, RANDOM);
        StringBuilder password = new StringBuilder();
        for (Character c : chars) password.append(c.charValue());
        return password.toString();
    }

    private String clean(String value, boolean excludeAmbiguous) {
        if (!excludeAmbiguous) return value;
        String result = value;
        for (char c : AMBIGUOUS.toCharArray()) {
            result = result.replace(String.valueOf(c), "");
        }
        return result;
    }

    private boolean bool(OptionMapping option) {
        return option != null && option.getAsBoolean();
    }

    private int intValue(OptionMapping option, int fallback) {
        return option == null ? fallback : option.getAsInt();
    }

    private int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
