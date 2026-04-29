package com.bluefoxhost.commands.general;

import com.bluefoxhost.commands.Command;
import com.bluefoxhost.util.CustomEmbedBuilder;
import com.bluefoxhost.util.LogHelper;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.json.JSONObject;

import java.io.IOException;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;

public class MCServer extends Command {

    private static final Logger LOGGER = LogHelper.getLogger(MCServer.class);
    private static final OkHttpClient httpClient = new OkHttpClient();
    private static final int DEFAULT_PORT = 25565;
    private static final Pattern HOST_PATTERN = Pattern.compile("[A-Za-z0-9._-]+");

    public MCServer() {
        super(Commands.slash("mcserver", "Check the status of a Minecraft server.")
                .addOptions(new OptionData(OptionType.STRING, "host", "The host address and optional port, e.g. 1.1.1.1:4444.").setRequired(true)));
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        ServerAddress address = parseServerAddress(event.getOption("host").getAsString());
        if (address == null) {
            event.replyEmbeds(CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, "mc.invalid_host")).build()).setEphemeral(true).queue();
            return;
        }

        String host = address.host;
        int port = address.port;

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
                            String.valueOf(jsonObject.optInt("port", port)),
                            versionName,
                            playersOnline,
                            playersMax,
                            motdText
                    ))
                    .setThumbnail("https://api.mcstatus.io/v2/icon/" + host + ":" + port);
            event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
        } else {
            CustomEmbedBuilder embedBuilder = CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, "mc.failed", host, String.valueOf(port)));
            event.getHook().editOriginalEmbeds(embedBuilder.build()).queue();
        }
    }

    private String fetchMinecraftServerInfo(String host, int port) {
        Request request = new Request.Builder()
                .url("https://api.mcstatus.io/v2/status/java/" + host + ":" + port)
                .build();

        try (Response response = httpClient.newCall(request).execute()) {
            if (!response.isSuccessful()) throw new IOException("Unexpected code " + response);

            ResponseBody body = response.body();
            if (body == null) throw new IOException("Empty response body");

            return body.string();
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "Failed to fetch Minecraft server information for " + host + ":" + port, e);
            return null;
        }
    }

    private ServerAddress parseServerAddress(String input) {
        String value = input.trim();
        if (value.isEmpty()) {
            return null;
        }

        String host = value;
        int port = DEFAULT_PORT;
        int portSeparator = value.lastIndexOf(':');
        if (portSeparator >= 0) {
            if (portSeparator == 0 || portSeparator == value.length() - 1) {
                return null;
            }

            host = value.substring(0, portSeparator).trim();
            String portValue = value.substring(portSeparator + 1).trim();
            try {
                port = Integer.parseInt(portValue);
            } catch (NumberFormatException e) {
                return null;
            }
        }

        if (!HOST_PATTERN.matcher(host).matches() || port < 1 || port > 65535) {
            return null;
        }

        return new ServerAddress(host, port);
    }

    private static class ServerAddress {
        private final String host;
        private final int port;

        private ServerAddress(String host, int port) {
            this.host = host;
            this.port = port;
        }
    }
}
