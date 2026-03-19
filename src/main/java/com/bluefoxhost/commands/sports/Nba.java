package com.bluefoxhost.commands.sports;

import com.bluefoxhost.commands.Command;
import com.bluefoxhost.commands.sports.nba.NbaApiClient;
import com.bluefoxhost.commands.sports.nba.NbaGamesHandler;
import com.bluefoxhost.commands.sports.nba.NbaLeadersHandler;
import com.bluefoxhost.commands.sports.nba.NbaPlayerHandler;
import com.bluefoxhost.commands.sports.nba.NbaStandingsHandler;
import com.bluefoxhost.util.CustomEmbedBuilder;
import io.github.cdimascio.dotenv.Dotenv;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.CommandData;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;
import net.dv8tion.jda.api.interactions.commands.build.SubcommandData;

import java.awt.Color;

public class Nba extends Command {
    private final NbaApiClient apiClient;
    private final NbaPlayerHandler playerHandler;
    private final NbaGamesHandler gamesHandler;
    private final NbaStandingsHandler standingsHandler;
    private final NbaLeadersHandler leadersHandler;

    public Nba() {
        super(Commands.slash("nba", "NBA quick lookup")
                .addSubcommands(
                        new SubcommandData("player", "Player profile and season stats")
                                .addOptions(new OptionData(OptionType.STRING, "name", "Player name (example: luka)", true)),
                        new SubcommandData("games", "Games by date, optionally filtered by team")
                                .addOptions(
                                        new OptionData(OptionType.STRING, "date", "Date in YYYY-MM-DD (if omitted with team, shows rest-of-season games)", false),
                                        new OptionData(OptionType.STRING, "team", "Team (abbreviation or name)", false),
                                        new OptionData(OptionType.INTEGER, "limit", "Maximum games to show (1-25)", false)
                                ),
                        new SubcommandData("standings", "Season standings")
                                .addOptions(new OptionData(OptionType.INTEGER, "season", "Season year (e.g. 2024 for 2024-25)", false)),
                        new SubcommandData("leaders", "Season leaders by stat")
                                .addOptions(
                                        new OptionData(OptionType.STRING, "stat", "Stat category", true)
                                                .addChoice("points", "pts")
                                                .addChoice("rebounds", "reb")
                                                .addChoice("assists", "ast")
                                                .addChoice("blocks", "blk")
                                                .addChoice("steals", "stl")
                                                .addChoice("threes made", "fg3m"),
                                        new OptionData(OptionType.INTEGER, "season", "Season year (e.g. 2024)", false),
                                        new OptionData(OptionType.INTEGER, "limit", "Maximum players to show (1-15)", false)
                                )
                ));
        Dotenv dotenv = Dotenv.load();
        String apiKey = valueOrEmpty(dotenv.get("BALLDONTLIE_API_KEY"));
        this.apiClient = new NbaApiClient(apiKey);
        this.playerHandler = new NbaPlayerHandler(apiClient);
        this.gamesHandler = new NbaGamesHandler(apiClient);
        this.standingsHandler = new NbaStandingsHandler(apiClient);
        this.leadersHandler = new NbaLeadersHandler(apiClient);
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        if (!apiClient.isConfigured()) {
            CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                    .setTitle(tr(event, "common.error"))
                    .setDescription(tr(event, "nba.not_configured"))
                    .setColor(Color.RED);
            event.replyEmbeds(embedBuilder.build()).setEphemeral(true).queue();
            return;
        }

        String subcommand = valueOrEmpty(event.getSubcommandName()).toLowerCase(java.util.Locale.ROOT);
        if (subcommand.isEmpty()) {
            event.reply("Unknown /nba subcommand.").setEphemeral(true).queue();
            return;
        }

        event.deferReply(false).queue();
        switch (subcommand) {
            case "player":
                playerHandler.handle(event);
                return;
            case "games":
                gamesHandler.handle(event);
                return;
            case "standings":
                standingsHandler.handle(event);
                return;
            case "leaders":
                leadersHandler.handle(event);
                return;
            default:
                event.getHook().editOriginal("Unknown /nba subcommand.").queue();
        }
    }

    private static String valueOrEmpty(String value) {
        return value == null ? "" : value;
    }
}
