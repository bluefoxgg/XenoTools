package com.bluefoxhost.events;

import com.bluefoxhost.commands.general.Copilot;
import net.dv8tion.jda.api.events.interaction.component.ButtonInteractionEvent;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;

public class CopilotInteraction extends ListenerAdapter {
    @Override
    public void onButtonInteraction(ButtonInteractionEvent event) {
        Copilot.handleButtonInteraction(event);
    }

    @Override
    public void onMessageReceived(MessageReceivedEvent event) {
        Copilot.handleEditMessage(event);
    }
}
