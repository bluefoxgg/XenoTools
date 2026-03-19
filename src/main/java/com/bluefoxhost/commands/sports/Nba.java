package com.bluefoxhost.commands.sports;

import com.bluefoxhost.commands.sports.nba.NbaApiClient;
import com.bluefoxhost.commands.sports.nba.NbaGameLogHandler;
import com.bluefoxhost.commands.sports.nba.NbaGamesHandler;
import com.bluefoxhost.commands.sports.nba.NbaInjuriesHandler;
import com.bluefoxhost.commands.sports.nba.NbaLeadersHandler;
import com.bluefoxhost.commands.sports.nba.NbaLiveHandler;
import com.bluefoxhost.commands.sports.nba.NbaPlayerHandler;
import com.bluefoxhost.commands.sports.nba.NbaStandingsHandler;
import com.bluefoxhost.commands.sports.nba.NbaTeamHandler;
import com.bluefoxhost.util.CustomEmbedBuilder;
import io.github.cdimascio.dotenv.Dotenv;
import net.dv8tion.jda.api.events.interaction.command.CommandAutoCompleteInteractionEvent;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;
import net.dv8tion.jda.api.interactions.commands.build.SubcommandData;
import org.json.JSONArray;
import org.json.JSONObject;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class Nba extends com.bluefoxhost.commands.Command {
    private final NbaApiClient apiClient;
    private final NbaPlayerHandler playerHandler;
    private final NbaGamesHandler gamesHandler;
    private final NbaStandingsHandler standingsHandler;
    private final NbaLeadersHandler leadersHandler;
    private final NbaTeamHandler teamHandler;
    private final NbaInjuriesHandler injuriesHandler;
    private final NbaLiveHandler liveHandler;
    private final NbaGameLogHandler gameLogHandler;

    public Nba() {
        super(Commands.slash("nba", "NBA quick lookup")
                .addSubcommands(
                        new SubcommandData("player", "Player profile and season stats")
                                .addOptions(
                                        new OptionData(OptionType.STRING, "name", "Player name (example: luka)", true).setAutoComplete(true),
                                        new OptionData(OptionType.INTEGER, "season", "Season year (e.g. 2025 for 2025-26)", false),
                                        new OptionData(OptionType.STRING, "season_type", "Season type", false)
                                                .addChoice("regular", "regular")
                                                .addChoice("playoffs", "playoffs")
                                                .addChoice("playin", "playin")
                                                .addChoice("ist", "ist")
                                ),
                        new SubcommandData("games", "Games by date, optionally filtered by team")
                                .addOptions(
                                        new OptionData(OptionType.STRING, "date", "Date in YYYY-MM-DD (if omitted with team, shows rest-of-season games)", false),
                                        new OptionData(OptionType.STRING, "team", "Team (abbreviation or name)", false).setAutoComplete(true),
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
                                                .addChoice("threes made", "fg3m")
                                                .addChoice("turnovers", "tov")
                                                .addChoice("offensive rebounds", "oreb")
                                                .addChoice("defensive rebounds", "dreb")
                                                .addChoice("field goal %", "fg_pct")
                                                .addChoice("three point %", "fg3_pct")
                                                .addChoice("free throw %", "ft_pct"),
                                        new OptionData(OptionType.INTEGER, "season", "Season year (e.g. 2024)", false),
                                        new OptionData(OptionType.STRING, "season_type", "Season type", false)
                                                .addChoice("regular", "regular")
                                                .addChoice("playoffs", "playoffs"),
                                        new OptionData(OptionType.INTEGER, "limit", "Maximum players to show (1-15)", false)
                                ),
                        new SubcommandData("team", "Team profile, current record, and upcoming games")
                                .addOptions(
                                        new OptionData(OptionType.STRING, "team", "Team (abbreviation or name)", true).setAutoComplete(true),
                                        new OptionData(OptionType.INTEGER, "season", "Season year", false),
                                        new OptionData(OptionType.INTEGER, "limit", "Upcoming games to show (1-10)", false)
                                ),
                        new SubcommandData("injuries", "Current player injuries, optionally filtered by team")
                                .addOptions(
                                        new OptionData(OptionType.STRING, "team", "Team (abbreviation or name)", false).setAutoComplete(true),
                                        new OptionData(OptionType.INTEGER, "limit", "Injuries to show (1-20)", false)
                                ),
                        new SubcommandData("live", "Live board and finals for active games"),
                        new SubcommandData("gamelog", "Recent per-game stats for a player")
                                .addOptions(
                                        new OptionData(OptionType.STRING, "player", "Player name", true).setAutoComplete(true),
                                        new OptionData(OptionType.INTEGER, "season", "Season year", false),
                                        new OptionData(OptionType.INTEGER, "limit", "Games to show (1-10)", false)
                                )
                ));
        Dotenv dotenv = Dotenv.load();
        String apiKey = valueOrEmpty(dotenv.get("BALLDONTLIE_API_KEY"));
        this.apiClient = new NbaApiClient(apiKey);
        this.playerHandler = new NbaPlayerHandler(apiClient);
        this.gamesHandler = new NbaGamesHandler(apiClient);
        this.standingsHandler = new NbaStandingsHandler(apiClient);
        this.leadersHandler = new NbaLeadersHandler(apiClient);
        this.teamHandler = new NbaTeamHandler(apiClient);
        this.injuriesHandler = new NbaInjuriesHandler(apiClient);
        this.liveHandler = new NbaLiveHandler(apiClient);
        this.gameLogHandler = new NbaGameLogHandler(apiClient);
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
            case "team":
                teamHandler.handle(event);
                return;
            case "injuries":
                injuriesHandler.handle(event);
                return;
            case "live":
                liveHandler.handle(event);
                return;
            case "gamelog":
                gameLogHandler.handle(event);
                return;
            default:
                event.getHook().editOriginal("Unknown /nba subcommand.").queue();
        }
    }

    @Override
    public void autocomplete(CommandAutoCompleteInteractionEvent event) {
        if (!apiClient.isConfigured()) {
            event.replyChoices(Collections.emptyList()).queue(
                    success -> {},
                    failure -> {}
            );
            return;
        }

        String focusedOption = valueOrEmpty(event.getFocusedOption().getName());
        String query = valueOrEmpty(event.getFocusedOption().getValue()).trim();
        String subcommand = valueOrEmpty(event.getSubcommandName()).toLowerCase(Locale.ROOT);

        try {
            if (("player".equals(subcommand) && "name".equals(focusedOption))
                    || ("gamelog".equals(subcommand) && "player".equals(focusedOption))) {
                replyPlayerChoices(event, query);
                return;
            }
            if (("games".equals(subcommand) || "team".equals(subcommand) || "injuries".equals(subcommand))
                    && "team".equals(focusedOption)) {
                replyTeamChoices(event, query);
                return;
            }
            event.replyChoices(Collections.emptyList()).queue(
                    success -> {},
                    failure -> {}
            );
        } catch (Exception ignored) {
            event.replyChoices(Collections.emptyList()).queue(
                    success -> {},
                    failure -> {}
            );
        }
    }

    private static String valueOrEmpty(String value) {
        return value == null ? "" : value;
    }

    private void replyPlayerChoices(CommandAutoCompleteInteractionEvent event, String query) throws Exception {
        if (query.isEmpty()) {
            event.replyChoices(Collections.emptyList()).queue();
            return;
        }
        JSONArray players = apiClient.searchPlayersForAutocomplete(query);
        List<net.dv8tion.jda.api.interactions.commands.Command.Choice> choices = new ArrayList<>();
        Set<String> dedup = new LinkedHashSet<>();

        List<JSONObject> rows = new ArrayList<>();
        for (int i = 0; i < players.length(); i++) {
            JSONObject row = players.optJSONObject(i);
            if (row != null) {
                rows.add(row);
            }
        }
        rows.sort((left, right) -> {
            String lName = normalizePlayerName(left);
            String rName = normalizePlayerName(right);
            int lScore = autoCompleteScore(query, lName);
            int rScore = autoCompleteScore(query, rName);
            return Integer.compare(rScore, lScore);
        });

        for (JSONObject player : rows) {
            String fullName = normalizePlayerName(player);
            if (fullName.isEmpty() || !dedup.add(fullName.toLowerCase(Locale.ROOT))) {
                continue;
            }
            JSONObject team = player.optJSONObject("team");
            String teamAbbr = team == null ? "" : valueOrEmpty(team.optString("abbreviation", ""));
            String label = teamAbbr.isEmpty() ? fullName : fullName + " (" + teamAbbr + ")";
            choices.add(new net.dv8tion.jda.api.interactions.commands.Command.Choice(trimChoice(label), fullName));
            if (choices.size() >= 25) {
                break;
            }
        }

        event.replyChoices(choices).queue();
    }

    private void replyTeamChoices(CommandAutoCompleteInteractionEvent event, String query) throws Exception {
        JSONArray teams = apiClient.fetchTeamsCached();
        List<JSONObject> rows = new ArrayList<>();
        for (int i = 0; i < teams.length(); i++) {
            JSONObject row = teams.optJSONObject(i);
            if (row != null) {
                rows.add(row);
            }
        }
        rows.sort(Comparator.comparing(o -> valueOrEmpty(o.optString("full_name", ""))));

        List<net.dv8tion.jda.api.interactions.commands.Command.Choice> choices = new ArrayList<>();
        for (JSONObject team : rows) {
            String fullName = valueOrEmpty(team.optString("full_name", ""));
            String abbr = valueOrEmpty(team.optString("abbreviation", ""));
            String city = valueOrEmpty(team.optString("city", ""));
            String haystack = (fullName + " " + abbr + " " + city).toLowerCase(Locale.ROOT);
            if (!query.isEmpty() && !haystack.contains(query.toLowerCase(Locale.ROOT))) {
                continue;
            }
            String label = fullName + " (" + abbr + ")";
            String value = abbr.isEmpty() ? fullName : abbr;
            choices.add(new net.dv8tion.jda.api.interactions.commands.Command.Choice(trimChoice(label), value));
            if (choices.size() >= 25) {
                break;
            }
        }
        event.replyChoices(choices).queue();
    }

    private static String normalizePlayerName(JSONObject player) {
        String first = valueOrEmpty(player.optString("first_name", ""));
        String last = valueOrEmpty(player.optString("last_name", ""));
        return (first + " " + last).trim();
    }

    private static int autoCompleteScore(String query, String candidate) {
        String q = valueOrEmpty(query).toLowerCase(Locale.ROOT).trim();
        String c = valueOrEmpty(candidate).toLowerCase(Locale.ROOT).trim();
        if (q.isEmpty()) {
            return 0;
        }
        if (c.equals(q)) {
            return 100;
        }
        if (c.startsWith(q)) {
            return 80;
        }
        if (c.contains(q)) {
            return 60;
        }
        return 0;
    }

    private static String trimChoice(String value) {
        if (value.length() <= 100) {
            return value;
        }
        return value.substring(0, 97) + "...";
    }
}
