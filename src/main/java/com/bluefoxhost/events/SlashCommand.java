package com.bluefoxhost.events;

import com.bluefoxhost.services.CommandRegistry;
import com.bluefoxhost.services.OwnerAlertService;
import com.bluefoxhost.util.CustomEmbedBuilder;
import com.bluefoxhost.util.LogHelper;
import net.dv8tion.jda.api.events.interaction.SlashCommandEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;

import java.io.IOException;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.logging.Logger;

public class SlashCommand extends ListenerAdapter {
    private final CommandRegistry commandRegistry;
    private final Logger logger;

    public SlashCommand(CommandRegistry commandRegistry) {
        this.commandRegistry = commandRegistry;
        Logger commandLogger = null;
        try {
            commandLogger = LogHelper.setupLogger("CommandLog", "command.log");
        } catch (IOException e) {
            e.printStackTrace();
        }
        this.logger = commandLogger;
    }

    @Override
    public void onSlashCommand(SlashCommandEvent event) {
        try {
            commandRegistry.handle(event);
        } catch (Exception e) {
            OwnerAlertService.reportSlashError(event, e);
            try {
                CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                        .setTitle("Error")
                        .setDescription("An unexpected error occurred while running this command.");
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

        if (logger == null) {
            System.out.println("Logger is null.");
            return;
        }

        String user = event.getUser().getName();
        String command = event.getCommandString();
        String guild = (event.getGuild() != null) ? event.getGuild().getName() : "Direct Message";

        ZoneId cst = ZoneId.of("America/Chicago");
        ZonedDateTime now = ZonedDateTime.now(cst);
        String timestamp = now.format(DateTimeFormatter.ofPattern("M/d/yyyy h:mm a 'CST'"));

        logger.info(String.format("[%s] [%s] (%s): %s", timestamp, guild, user, command));
    }
}
