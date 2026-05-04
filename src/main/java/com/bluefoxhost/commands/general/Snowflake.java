package com.bluefoxhost.commands.general;

import com.bluefoxhost.commands.Command;
import com.bluefoxhost.util.CustomEmbedBuilder;
import com.bluefoxhost.util.DiscordTimestamps;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.Commands;

public class Snowflake extends Command {
    private static final long DISCORD_EPOCH = 1420070400000L;

    public Snowflake() {
        super(Commands.slash("snowflake", "Decode a Discord snowflake")
                .addOption(OptionType.STRING, "id", "Discord snowflake ID", true));
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        String raw = event.getOption("id").getAsString().trim();
        try {
            long id = Long.parseUnsignedLong(raw);
            long timestamp = (id >> 22) + DISCORD_EPOCH;
            long worker = (id >> 17) & 0x1f;
            long process = (id >> 12) & 0x1f;
            long increment = id & 0xfff;
            event.replyEmbeds(new CustomEmbedBuilder()
                            .setTitle(tr(event, "snowflake.title"))
                            .setDescription("**ID**: `" + raw + "`\n"
                                    + "**Created**: " + DiscordTimestamps.localAndRelative(timestamp) + "\n"
                                    + "**Worker ID**: `" + worker + "`\n"
                                    + "**Process ID**: `" + process + "`\n"
                                    + "**Increment**: `" + increment + "`")
                            .build())
                    .queue();
        } catch (Exception e) {
            event.replyEmbeds(CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, "snowflake.invalid")).build())
                    .setEphemeral(true)
                    .queue();
        }
    }
}
