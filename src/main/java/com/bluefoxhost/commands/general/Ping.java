package com.bluefoxhost.commands.general;

import com.bluefoxhost.commands.Command;
import com.bluefoxhost.util.CustomEmbedBuilder;
import net.dv8tion.jda.api.interactions.commands.build.CommandData;
import net.dv8tion.jda.api.events.interaction.SlashCommandEvent;

public class Ping extends Command {

    private static final String COMMAND_NAME = "ping";
    private static final String COMMAND_DESCRIPTION = "Checks the bot's latency";
    public Ping() {
        super(new CommandData(COMMAND_NAME, COMMAND_DESCRIPTION));
    }

    @Override
    public void execute(SlashCommandEvent event) {
        long latencyMs = event.getJDA().getGatewayPing();

        CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                .setTitle(tr(event, "ping.title"))
                .setDescription(tr(event, "ping.value", latencyMs));

        event.replyEmbeds(embedBuilder.build()).queue();
    }
}
