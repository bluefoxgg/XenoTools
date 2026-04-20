package com.bluefoxhost.commands.general;

import com.bluefoxhost.commands.Command;
import com.bluefoxhost.util.CustomEmbedBuilder;
import com.bluefoxhost.util.DiscordTimestamps;
import net.dv8tion.jda.api.events.interaction.command.CommandAutoCompleteInteractionEvent;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import org.json.JSONObject;

import java.awt.Color;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

public class Currency extends Command {
    private static final OkHttpClient HTTP_CLIENT = new OkHttpClient();
    private static final List<String> CURRENCY_CODES = Arrays.asList(
            "USD", "EUR", "GBP", "JPY", "CAD", "AUD", "CHF", "CNY", "HKD", "NZD",
            "SEK", "NOK", "DKK", "PLN", "CZK", "HUF", "RON", "BGN", "TRY", "AED",
            "SAR", "ILS", "INR", "KRW", "SGD", "THB", "MYR", "IDR", "PHP", "VND",
            "ZAR", "MXN", "BRL", "ARS", "CLP", "COP", "PEN"
    );

    public Currency() {
        super(Commands.slash("currency", "Convert currency amounts")
                .addOptions(
                        new OptionData(OptionType.STRING, "from", "Base currency code, e.g. USD", true).setAutoComplete(true),
                        new OptionData(OptionType.STRING, "to", "Target currency code, e.g. EUR", true).setAutoComplete(true),
                        new OptionData(OptionType.NUMBER, "amount", "Amount to convert (default: 1)", false)
                ));
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        double amount = event.getOption("amount") == null ? 1.0d : event.getOption("amount").getAsDouble();
        String from = normalizeCode(event.getOption("from").getAsString());
        String to = normalizeCode(event.getOption("to").getAsString());

        if (amount <= 0.0d) {
            CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                    .setTitle(tr(event, "common.error"))
                    .setDescription(tr(event, "currency.amount_invalid"))
                    .setColor(Color.RED);
            event.replyEmbeds(embedBuilder.build()).setEphemeral(true).queue();
            return;
        }

        if (!CURRENCY_CODES.contains(from) || !CURRENCY_CODES.contains(to)) {
            CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                    .setTitle(tr(event, "common.error"))
                    .setDescription(tr(event, "currency.code_invalid"))
                    .setColor(Color.RED);
            event.replyEmbeds(embedBuilder.build()).setEphemeral(true).queue();
            return;
        }

        if (from.equals(to)) {
            CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                    .setTitle(tr(event, "currency.title"))
                    .setDescription(tr(event, "currency.same_currency", formatAmount(amount), from))
                    .setColor(Color.GREEN);
            event.replyEmbeds(embedBuilder.build()).setEphemeral(true).queue();
            return;
        }

        event.deferReply().queue();
        try {
            Conversion conversion = convert(amount, from, to);
            CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                    .setTitle(tr(event, "currency.title"))
                    .setDescription(tr(
                            event,
                            "currency.result",
                            formatAmount(amount),
                            from,
                            formatAmount(conversion.convertedAmount),
                            to
                    ))
                    .setField(tr(event, "currency.rate"), "1 " + from + " = " + formatRate(conversion.rate) + " " + to, true)
                    .setField(tr(event, "currency.updated"), DiscordTimestamps.localAndRelative(conversion.updatedAtMs), true);
            event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
        } catch (Exception e) {
            CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                    .setTitle(tr(event, "common.error"))
                    .setDescription(tr(event, "currency.failed"))
                    .setColor(Color.RED);
            event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
        }
    }

    @Override
    public void autocomplete(CommandAutoCompleteInteractionEvent event) {
        String focusedName = event.getFocusedOption().getName();
        if (!"from".equals(focusedName) && !"to".equals(focusedName)) {
            return;
        }
        String query = normalizeCode(event.getFocusedOption().getValue());
        List<net.dv8tion.jda.api.interactions.commands.Command.Choice> choices = CURRENCY_CODES.stream()
                .filter(code -> query.isEmpty() || code.startsWith(query))
                .limit(25)
                .map(code -> new net.dv8tion.jda.api.interactions.commands.Command.Choice(code, code))
                .collect(Collectors.toList());
        event.replyChoices(choices).queue();
    }

    private static Conversion convert(double amount, String from, String to) throws Exception {
        HttpUrl url = HttpUrl.parse("https://api.frankfurter.app/latest")
                .newBuilder()
                .addQueryParameter("amount", formatRequestAmount(amount))
                .addQueryParameter("from", from)
                .addQueryParameter("to", to)
                .build();

        Request request = new Request.Builder().url(url).get().build();
        try (Response response = HTTP_CLIENT.newCall(request).execute()) {
            if (!response.isSuccessful() || response.body() == null) {
                throw new IllegalStateException("Currency API request failed");
            }
            JSONObject payload = new JSONObject(response.body().string());
            JSONObject rates = payload.optJSONObject("rates");
            if (rates == null || !rates.has(to)) {
                throw new IllegalStateException("Currency API response missing target rate");
            }

            double converted = rates.getDouble(to);
            String date = payload.optString("date", "");
            long updatedAtMs = System.currentTimeMillis();
            if (!date.isEmpty()) {
                updatedAtMs = LocalDate.parse(date).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();
            }
            return new Conversion(converted, converted / amount, updatedAtMs);
        }
    }

    private static String normalizeCode(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.trim().toUpperCase(Locale.ROOT);
    }

    private static String formatAmount(double value) {
        return String.format(Locale.US, "%,.2f", value);
    }

    private static String formatRate(double value) {
        return String.format(Locale.US, "%,.6f", value);
    }

    private static String formatRequestAmount(double value) {
        return String.format(Locale.US, "%.10f", value);
    }

    private static final class Conversion {
        private final double convertedAmount;
        private final double rate;
        private final long updatedAtMs;

        private Conversion(double convertedAmount, double rate, long updatedAtMs) {
            this.convertedAmount = convertedAmount;
            this.rate = rate;
            this.updatedAtMs = updatedAtMs;
        }
    }
}
