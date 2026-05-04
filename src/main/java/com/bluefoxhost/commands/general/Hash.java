package com.bluefoxhost.commands.general;

import com.bluefoxhost.commands.Command;
import com.bluefoxhost.util.CustomEmbedBuilder;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

public class Hash extends Command {
    public Hash() {
        super(Commands.slash("hash", "Hash text")
                .addOptions(
                        new OptionData(OptionType.STRING, "text", "Text to hash", true),
                        new OptionData(OptionType.STRING, "algorithm", "Hash algorithm", true)
                                .addChoice("sha256", "sha256")
                                .addChoice("sha512", "sha512")
                                .addChoice("sha1", "sha1")
                                .addChoice("md5", "md5"),
                        new OptionData(OptionType.BOOLEAN, "private", "Whether only you should see the response", false)
                ));
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        boolean ephemeral = event.getOption("private") != null && event.getOption("private").getAsBoolean();
        String algorithm = event.getOption("algorithm").getAsString();
        try {
            MessageDigest digest = MessageDigest.getInstance(jcaName(algorithm));
            byte[] bytes = digest.digest(event.getOption("text").getAsString().getBytes(StandardCharsets.UTF_8));
            event.replyEmbeds(new CustomEmbedBuilder()
                            .setTitle(tr(event, "hash.title"))
                            .setField(tr(event, "hash.algorithm"), algorithm, true)
                            .setDescription("```text\n" + hex(bytes) + "\n```")
                            .build())
                    .setEphemeral(ephemeral)
                    .queue();
        } catch (Exception e) {
            event.replyEmbeds(CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, "hash.failed")).build())
                    .setEphemeral(true)
                    .queue();
        }
    }

    private String jcaName(String algorithm) {
        if ("sha512".equals(algorithm)) return "SHA-512";
        if ("sha1".equals(algorithm)) return "SHA-1";
        if ("md5".equals(algorithm)) return "MD5";
        return "SHA-256";
    }

    private String hex(byte[] bytes) {
        StringBuilder builder = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            builder.append(String.format("%02x", b & 0xff));
        }
        return builder.toString();
    }
}
