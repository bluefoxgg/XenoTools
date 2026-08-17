package com.bluefoxhost.events;

import com.bluefoxhost.services.CommandRegistry;
import com.bluefoxhost.services.OwnerAlertService;
import com.bluefoxhost.util.CustomEmbedBuilder;
import com.bluefoxhost.util.LogHelper;
import net.dv8tion.jda.api.events.interaction.command.CommandAutoCompleteInteractionEvent;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;

import java.util.Collections;
import java.util.logging.Level;
import java.util.logging.Logger;

public class SlashCommand extends ListenerAdapter {
    private final CommandRegistry commandRegistry;
    private final Logger logger;

    public SlashCommand(CommandRegistry commandRegistry) {
        this.commandRegistry = commandRegistry;
        this.logger = LogHelper.getCommandLogger();
    }

    @Override
    public void onSlashCommandInteraction(SlashCommandInteractionEvent event) {
        try {
            commandRegistry.handle(event);
        } catch (Exception e) {
            logger.log(Level.SEVERE, "Unhandled slash command error: " + event.getCommandString(), e);
            long incidentId = OwnerAlertService.reportSlashError(event, e);
            try {
                CustomEmbedBuilder embedBuilder = CustomEmbedBuilder.error(
                        "Error",
                        incidentId > 0L
                                ? "An unexpected error occurred while running this command. Incident #" + incidentId + "."
                                : "An unexpected error occurred while running this command."
                );
                if (event.isAcknowledged()) {
                    event.getHook().editOriginalEmbeds(embedBuilder.build()).queue(
                            success -> {},
                            failure -> {}
                    );
                } else {
                    event.replyEmbeds(embedBuilder.build()).setEphemeral(true).queue(
                            success -> {},
                            failure -> {}
                    );
                }
            } catch (Exception ignored) {
                // best effort
            }
            return;
        }

        String user = event.getUser().getName() + " (" + event.getUser().getId() + ")";
        String command = event.getCommandString();
        String guild = (event.getGuild() != null) ? event.getGuild().getName() + " (" + event.getGuild().getId() + ")" : "Direct Message";
        logger.info("Slash command | guild=" + guild + " | user=" + user + " | command=" + command);
    }

    @Override
    public void onCommandAutoCompleteInteraction(CommandAutoCompleteInteractionEvent event) {
        try {
            commandRegistry.handle(event);
        } catch (Exception ignored) {
            if (!event.isAcknowledged()) {
                event.replyChoices(Collections.emptyList()).queue(
                        success -> {},
                        failure -> {}
                );
            }
        }
    }
}
