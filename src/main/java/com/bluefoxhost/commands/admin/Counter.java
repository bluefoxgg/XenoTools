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

    Dotenv dotenv = Dotenv.load();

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

        event.deferReply().queue();

        // Check limits
        if (instance.isGuildPremium(event.getGuild())) {
            if (instance.getCounters(guild).size() >= Integer.valueOf(dotenv.get("COUNTER_PREMIUM_LIMIT", String.valueOf(6)))) {
                CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                        .setTitle("Limit Reached")
                        .setDescription("You have reached the maximum amount of counters for this server.");
                event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
                return;
            }
        } else {
            if (instance.getCounters(guild).size() >= Integer.valueOf(dotenv.get("COUNTER_FREE_LIMIT", String.valueOf(3)))) {
                CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                        .setTitle("Limit Reached")
                        .setDescription("You have reached the maximum amount of counters for this server. To access more counters, you can upgrade to our premium plan, which allows for up to 6 counters.");
                event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
                return;
            }
        }

        switch (event.getSubcommandName()) {
            case "create": {
                String type = event.getOption("type").getAsString();

                switch (type) {
                    case "members": {
                        guild.createVoiceChannel("Members: " + guild.getMemberCount()).queue(newVoiceChannel -> {
                            try {
                                instance.createCounter(guild, type, newVoiceChannel);
                            } catch (Exception e) {
                                e.printStackTrace();
                            }
                        });
                        break;
                    }
                    case "roles": {
                        guild.createVoiceChannel("Roles: " + guild.getRoles().size()).queue(newVoiceChannel -> {
                            try {
                                instance.createCounter(guild, type, newVoiceChannel);
                            } catch (Exception e) {
                                e.printStackTrace();
                            }
                        });
                        break;
                    }
                    case "channels": {
                        guild.createVoiceChannel("Channels: " + guild.getChannels().size()).queue(newVoiceChannel -> {
                            try {
                                instance.createCounter(guild, type, newVoiceChannel);
                            } catch (Exception e) {
                                e.printStackTrace();
                            }
                        });
                        break;
                    }
                    case "boosts": {
                        guild.createVoiceChannel("Boosts: " + guild.getBoostCount()).queue(newVoiceChannel -> {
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
                        .setTitle("Counter Created")
                        .setDescription("A new counter has been created. This counter voice channel will update every 10 minutes approximately.");
                event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
                break;
            }

        }
    }
}
