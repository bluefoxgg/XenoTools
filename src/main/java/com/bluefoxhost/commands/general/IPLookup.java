package com.bluefoxhost.commands.general;

import com.bluefoxhost.commands.Command;
import com.bluefoxhost.util.CustomEmbedBuilder;
import com.bluefoxhost.util.LogHelper;
import io.github.cdimascio.dotenv.Dotenv;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import org.json.JSONObject;

import java.io.IOException;
import java.util.logging.Level;
import java.util.logging.Logger;

public class IPLookup extends Command {
    private static final Logger LOGGER = LogHelper.getLogger(IPLookup.class);
    private static final OkHttpClient HTTP_CLIENT = new OkHttpClient();
    private final String ipInfoToken;

    public IPLookup() {
        super(Commands.slash("iplookup", "Lookup an IP address")
                .addOption(OptionType.STRING, "ip", "The IP address to lookup", true));
        Dotenv dotenv = Dotenv.load();
        this.ipInfoToken = dotenv.get("IPINFO_TOKEN");
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        String ip = event.getOption("ip").getAsString();

        event.deferReply().queue();

        String json = fetchIPInfo(ip);
        if (json != null) {
            JSONObject jsonObject = new JSONObject(json);
            String city = jsonObject.optString("city");
            String region = jsonObject.optString("region");
            String country = jsonObject.optString("country");
            String loc = jsonObject.optString("loc");
            String org = jsonObject.optString("org");
            String postal = jsonObject.optString("postal");
            String timezone = jsonObject.optString("timezone");
            String hostname = jsonObject.optString("hostname");
            boolean anycast = jsonObject.optBoolean("anycast");

            CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                    .setTitle(tr(event, "ip_lookup.title"))
                    .setDescription(tr(
                            event,
                            "ip_lookup.desc",
                            ip,
                            hostname,
                            anycast,
                            city,
                            region,
                            country,
                            loc,
                            org,
                            postal,
                            timezone
                    ));
            event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
        } else {
            CustomEmbedBuilder embedBuilder = CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, "ip_lookup.failed", ip));
            event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
        }
    }


    private String fetchIPInfo(String ip) {
        Request request = new Request.Builder()
                .url("https://ipinfo.io/" + ip + "?token=" + ipInfoToken)
                .build();

        try (Response response = HTTP_CLIENT.newCall(request).execute()) {
            if (!response.isSuccessful()) throw new IOException("Unexpected code " + response);

            return response.body().string();
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "Failed to fetch IP information for " + ip, e);
            return null;
        }
    }

}
