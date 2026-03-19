package com.bluefoxhost.commands.general;

import com.bluefoxhost.commands.Command;
import com.bluefoxhost.util.CustomEmbedBuilder;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.CommandData;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import org.json.JSONObject;

import java.io.IOException;
import java.awt.Color;

public class MCServer extends Command {

    private static final OkHttpClient httpClient = new OkHttpClient();

    public MCServer() {
        super(Commands.slash("mcserver", "Check the status of a Minecraft server.")
                .addOptions(new OptionData(OptionType.STRING, "host", "The host address of the Minecraft server.").setRequired(true))
                .addOptions(new OptionData(OptionType.INTEGER, "port", "The port of the Minecraft server (default is 25565).")));
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        String host = event.getOption("host").getAsString();
        int port = event.getOption("port") == null ? 25565 : (int) event.getOption("port").getAsLong();

        // Acknowledge the command immediately
        event.deferReply().queue();

        String json = fetchMinecraftServerInfo(host, port);
        if (json != null) {
            JSONObject jsonObject = new JSONObject(json);
            JSONObject version = jsonObject.optJSONObject("version");
            JSONObject players = jsonObject.optJSONObject("players");
            JSONObject motd = jsonObject.optJSONObject("motd");
            String versionName = version == null ? "" : version.optString("name_clean");
            int playersOnline = players == null ? 0 : players.optInt("online");
            int playersMax = players == null ? 0 : players.optInt("max");
            String motdText = motd == null ? "" : motd.optString("clean");

            CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                    .setTitle(tr(event, "mc.title"))
                    .setDescription(tr(
                            event,
                            "mc.desc",
                            jsonObject.optBoolean("online"),
                            jsonObject.optString("host"),
                            jsonObject.optInt("port"),
                            versionName,
                            playersOnline,
                            playersMax,
                            motdText
                    ))
                    .setThumbnail("https://api.mcstatus.io/v2/icon/" + host + ":" + port);
            event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
        } else {
            CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                    .setTitle(tr(event, "common.error"))
                    .setDescription(tr(event, "mc.failed", host, port))
                    .setColor(Color.RED);
            event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
        }
    }

    private String fetchMinecraftServerInfo(String host, int port) {
        Request request = new Request.Builder()
                .url("https://api.mcstatus.io/v2/status/java/" + host + ":" + port)
                .build();

        try (Response response = httpClient.newCall(request).execute()) {
            if (!response.isSuccessful()) throw new IOException("Unexpected code " + response);

            return response.body().string();
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }
}
