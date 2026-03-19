package com.bluefoxhost.commands.general;

import com.bluefoxhost.commands.Command;
import com.bluefoxhost.util.CustomEmbedBuilder;
import net.dv8tion.jda.api.interactions.commands.build.CommandData;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;

public class Ping extends Command {

    private static final String COMMAND_NAME = "ping";
    private static final String COMMAND_DESCRIPTION = "Checks the bot's latency";
    public Ping() {
        super(Commands.slash(COMMAND_NAME, COMMAND_DESCRIPTION));
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        long latencyMs = event.getJDA().getGatewayPing();

        CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                .setTitle(tr(event, "ping.title"))
                .setDescription(tr(event, "ping.value", latencyMs));

        event.replyEmbeds(embedBuilder.build()).queue();
    }
}
