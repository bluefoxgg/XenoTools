package com.bluefoxhost.commands.general;

import com.bluefoxhost.commands.Command;
import com.bluefoxhost.services.AiService;
import com.bluefoxhost.services.OwnerAlertService;
import com.bluefoxhost.util.CustomEmbedBuilder;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.CommandData;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;

import java.awt.Color;
import java.util.HashMap;
import java.util.Map;

public class Ai extends Command {
    private static final int MAX_PROMPT_LENGTH = 1500;
    private static final int MAX_RESPONSE_LENGTH = 3500;

    public Ai() {
        super(Commands.slash("ai", "Ask the bot AI a question")
                .addOptions(
                        new OptionData(OptionType.STRING, "prompt", "Prompt for AI", true),
                        new OptionData(OptionType.BOOLEAN, "private", "Whether only you should see the response", false)
                ));
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        boolean ephemeral = event.getOption("private") != null && event.getOption("private").getAsBoolean();
        String prompt = event.getOption("prompt").getAsString();

        if (prompt == null || prompt.trim().isEmpty() || prompt.length() > MAX_PROMPT_LENGTH) {
            CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                    .setTitle(tr(event, "common.error"))
                    .setDescription(tr(event, "ai.invalid_prompt", MAX_PROMPT_LENGTH))
                    .setColor(Color.RED);
            event.replyEmbeds(embedBuilder.build()).setEphemeral(true).queue();
            return;
        }

        if (!ai().isConfigured()) {
            CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                    .setTitle(tr(event, "common.error"))
                    .setDescription(tr(event, "ai.not_configured"))
                    .setColor(Color.RED);
            event.replyEmbeds(embedBuilder.build()).setEphemeral(true).queue();
            return;
        }

        AiService.CooldownResult cooldown = ai().checkCooldown(event.getUser().getId());
        if (!cooldown.isAllowed()) {
            CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                    .setTitle(tr(event, "common.error"))
                    .setDescription(tr(event, "ai.cooldown", cooldown.getSecondsRemaining()))
                    .setColor(Color.RED);
            event.replyEmbeds(embedBuilder.build()).setEphemeral(true).queue();
            return;
        }

        event.deferReply(ephemeral).queue();
        try {
            AiService.AiResponse response = ai().ask(prompt);
            String text = response.getText();
            if (text == null || text.trim().isEmpty()) {
                text = tr(event, "ai.empty_response");
            }
            if (text.length() > MAX_RESPONSE_LENGTH) {
                text = text.substring(0, MAX_RESPONSE_LENGTH) + "...";
            }

            CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                    .setTitle(tr(event, "ai.title"))
                    .setDescription(text)
                    .setField(tr(event, "ai.model"), response.getModel(), true)
                    .setField(tr(event, "ai.tokens"), response.getInputTokens() + " / " + response.getOutputTokens(), true);
            event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
        } catch (Exception e) {
            Map<String, String> details = new HashMap<>();
            details.put("guild_id", event.getGuild() == null ? "N/A" : event.getGuild().getId());
            details.put("user_id", event.getUser().getId());
            OwnerAlertService.report("ai_command", e, details);

            CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                    .setTitle(tr(event, "common.error"))
                    .setDescription(tr(event, "ai.failed"))
                    .setColor(Color.RED);
            event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
        }
    }
}
