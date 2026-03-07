package com.bluefoxhost.commands.admin;

import com.bluefoxhost.commands.Command;
import com.bluefoxhost.handlers.DatabaseHandler;
import com.bluefoxhost.util.CustomEmbedBuilder;
import io.github.cdimascio.dotenv.Dotenv;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.events.interaction.SlashCommandEvent;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.CommandData;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;
import net.dv8tion.jda.api.interactions.commands.build.SubcommandData;

public class Counter extends Command {

    private final Dotenv dotenv = Dotenv.load();

    public Counter() {
        super(new CommandData("counter", "Manage the current server's counters")
                .addSubcommands(
                        new SubcommandData("create", "Create a new counter")
                                .addOptions(
                                        new OptionData(OptionType.STRING, "type", "Counter type", true)
                                                .addChoice("members", "members")
                                                .addChoice("roles", "roles")
                                                .addChoice("channels", "channels")
                                                .addChoice("boosts", "boosts")
                                )
                )
        );
    }

    @Override
    public void execute(SlashCommandEvent event) {
        DatabaseHandler instance = DatabaseHandler.getInstance();
        Guild guild = event.getGuild();
        if (guild == null) {
            CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                    .setTitle(tr(event, "common.error"))
                    .setDescription(tr(event, "error.guild_only"));
            event.replyEmbeds(embedBuilder.build()).setEphemeral(true).queue();
            return;
        }

        event.deferReply().queue();

        int premiumLimit = Integer.valueOf(dotenv.get("COUNTER_PREMIUM_LIMIT", String.valueOf(6)));
        int freeLimit = Integer.valueOf(dotenv.get("COUNTER_FREE_LIMIT", String.valueOf(3)));

        // Check limits
        if (instance.isGuildPremium(event.getGuild())) {
            if (instance.getCounters(guild).size() >= premiumLimit) {
                CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                        .setTitle(tr(event, "counter.limit_title"))
                        .setDescription(tr(event, "counter.limit_premium"));
                event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
                return;
            }
        } else {
            if (instance.getCounters(guild).size() >= freeLimit) {
                CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                        .setTitle(tr(event, "counter.limit_title"))
                        .setDescription(tr(event, "counter.limit_free", premiumLimit));
                event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
                return;
            }
        }

        switch (event.getSubcommandName()) {
            case "create": {
                String type = event.getOption("type").getAsString();

                switch (type) {
                    case "members": {
                        guild.createVoiceChannel(tr(event, "counter.prefix.members") + ": " + guild.getMemberCount()).queue(newVoiceChannel -> {
                            try {
                                instance.createCounter(guild, type, newVoiceChannel);
                            } catch (Exception e) {
                                e.printStackTrace();
                            }
                        });
                        break;
                    }
                    case "roles": {
                        guild.createVoiceChannel(tr(event, "counter.prefix.roles") + ": " + guild.getRoles().size()).queue(newVoiceChannel -> {
                            try {
                                instance.createCounter(guild, type, newVoiceChannel);
                            } catch (Exception e) {
                                e.printStackTrace();
                            }
                        });
                        break;
                    }
                    case "channels": {
                        guild.createVoiceChannel(tr(event, "counter.prefix.channels") + ": " + guild.getChannels().size()).queue(newVoiceChannel -> {
                            try {
                                instance.createCounter(guild, type, newVoiceChannel);
                            } catch (Exception e) {
                                e.printStackTrace();
                            }
                        });
                        break;
                    }
                    case "boosts": {
                        guild.createVoiceChannel(tr(event, "counter.prefix.boosts") + ": " + guild.getBoostCount()).queue(newVoiceChannel -> {
                            try {
                                instance.createCounter(guild, type, newVoiceChannel);
                            } catch (Exception e) {
                                e.printStackTrace();
                            }
                        });
                        break;
                    }

                }

                CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                        .setTitle(tr(event, "counter.created_title"))
                        .setDescription(tr(event, "counter.created_desc"));
                event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
                break;
            }

        }
    }
}
