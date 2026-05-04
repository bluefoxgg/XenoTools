package com.bluefoxhost.commands.general;

import com.bluefoxhost.commands.Command;
import com.bluefoxhost.util.CustomEmbedBuilder;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;

import java.nio.charset.StandardCharsets;

public class Base64 extends Command {
    private static final int MAX_OUTPUT = 3500;

    public Base64() {
        super(Commands.slash("base64", "Encode or decode Base64 text")
                .addOptions(
                        new OptionData(OptionType.STRING, "mode", "Encode or decode", true)
                                .addChoice("encode", "encode")
                                .addChoice("decode", "decode"),
                        new OptionData(OptionType.STRING, "text", "Text to encode or decode", true),
                        new OptionData(OptionType.BOOLEAN, "private", "Whether only you should see the response", false)
                ));
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        boolean ephemeral = bool(event.getOption("private"));
        String mode = event.getOption("mode").getAsString();
        String text = event.getOption("text").getAsString();
        try {
            String output;
            if ("encode".equals(mode)) {
                output = java.util.Base64.getEncoder().encodeToString(text.getBytes(StandardCharsets.UTF_8));
            } else {
                output = new String(java.util.Base64.getDecoder().decode(text), StandardCharsets.UTF_8);
            }
            event.replyEmbeds(new CustomEmbedBuilder()
                            .setTitle(tr(event, "base64.title"))
                            .setDescription("```text\n" + truncate(output) + "\n```")
                            .build())
                    .setEphemeral(ephemeral)
                    .queue();
        } catch (IllegalArgumentException e) {
            event.replyEmbeds(CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, "base64.invalid")).build())
                    .setEphemeral(true)
                    .queue();
        }
    }

    private boolean bool(OptionMapping option) {
        return option != null && option.getAsBoolean();
    }

    private String truncate(String value) {
        return value.length() <= MAX_OUTPUT ? value : value.substring(0, MAX_OUTPUT - 3) + "...";
    }
}
