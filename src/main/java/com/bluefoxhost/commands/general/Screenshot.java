package com.bluefoxhost.commands.general;

import com.bluefoxhost.commands.Command;
import com.bluefoxhost.services.ScreenshotService;
import com.bluefoxhost.util.CustomEmbedBuilder;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.utils.FileUpload;

import java.net.IDN;
import java.net.InetAddress;
import java.net.URI;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

public class Screenshot extends Command {
    private static final ScreenshotService SCREENSHOT_SERVICE = new ScreenshotService();
    private static final Pattern DOMAIN_PATTERN = Pattern.compile("(?=.{1,253}$)(?:[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?\\.)+[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?");
    private static final Pattern IP_LITERAL_PATTERN = Pattern.compile("[0-9A-Fa-f:.]+");
    private static final Set<String> BLOCKED_HOSTS = new HashSet<>(Arrays.asList(
            "pornhub.com",
            "xvideos.com",
            "xnxx.com",
            "xhamster.com",
            "redtube.com",
            "youporn.com",
            "onlyfans.com",
            "fansly.com",
            "chaturbate.com",
            "stripchat.com",
            "livejasmin.com",
            "brazzers.com"
    ));
    private static final String[] BLOCKED_TERMS = {
            "porn",
            "porno",
            "xxx",
            "xhamster",
            "sex",
            "adult",
            "hentai",
            "erotic",
            "camgirl",
            "camgirls",
            "onlyfans",
            "nsfw"
    };

    public Screenshot() {
        super(Commands.slash("screenshot", "Capture a public website screenshot")
                .addOption(OptionType.STRING, "url", "The public website URL to screenshot", true));
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        if (!requirePremiumNetwork(event)) {
            return;
        }
        String input = event.getOption("url").getAsString().trim();
        NormalizedUrl normalized = normalizeUrl(input);
        if (normalized.errorKey != null) {
            event.replyEmbeds(CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, normalized.errorKey, input)).build()).setEphemeral(true).queue();
            return;
        }

        if (isBlockedAdultHost(normalized.host)) {
            event.replyEmbeds(CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, "screenshot.blocked")).build()).setEphemeral(true).queue();
            return;
        }

        if (!isOwnerUser(event) && !isPublicHost(normalized.host)) {
            event.replyEmbeds(CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, "screenshot.private_host")).build()).setEphemeral(true).queue();
            return;
        }

        event.deferReply().queue();

        ScreenshotService.CaptureResult result = SCREENSHOT_SERVICE.capture(normalized.url, isOwnerUser(event));
        if (!result.success()) {
            CustomEmbedBuilder errorEmbed = CustomEmbedBuilder.error(tr(event, "common.error"), failureMessage(event, result.failure()));
            event.getHook().editOriginalEmbeds(errorEmbed.build()).queue();
            return;
        }

        CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                .setTitle(tr(event, "screenshot.title"))
                .setDescription(tr(event, "screenshot.desc", normalized.url))
                .setImage("attachment://screenshot.png");
        event.getHook()
                .editOriginalEmbeds(embedBuilder.build())
                .setFiles(FileUpload.fromData(result.bytes(), "screenshot.png"))
                .queue();
    }

    private NormalizedUrl normalizeUrl(String input) {
        if (input == null || input.trim().isEmpty()) {
            return NormalizedUrl.error("screenshot.invalid_url");
        }

        try {
            String value = input.contains("://") ? input : "https://" + input;
            URI uri = URI.create(value);
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            if (!"http".equals(scheme) && !"https".equals(scheme)) {
                return NormalizedUrl.error("screenshot.invalid_scheme");
            }
            if (uri.getUserInfo() != null) {
                return NormalizedUrl.error("screenshot.invalid_url");
            }

            String host = uri.getHost();
            if (host == null || host.trim().isEmpty()) {
                return NormalizedUrl.error("screenshot.invalid_url");
            }

            String asciiHost = IDN.toASCII(host.toLowerCase(Locale.ROOT));
            if (!DOMAIN_PATTERN.matcher(asciiHost).matches()
                    && (!IP_LITERAL_PATTERN.matcher(asciiHost).matches() || parseAddress(asciiHost) == null)) {
                return NormalizedUrl.error("screenshot.invalid_url");
            }

            URI normalized = new URI(
                    scheme,
                    uri.getUserInfo(),
                    asciiHost,
                    uri.getPort(),
                    uri.getPath(),
                    uri.getQuery(),
                    null
            );
            return NormalizedUrl.ok(normalized.toString(), asciiHost);
        } catch (Exception e) {
            return NormalizedUrl.error("screenshot.invalid_url");
        }
    }

    private boolean isBlockedAdultHost(String host) {
        String normalized = host.toLowerCase(Locale.ROOT);
        for (String blockedHost : BLOCKED_HOSTS) {
            if (normalized.equals(blockedHost) || normalized.endsWith("." + blockedHost)) {
                return true;
            }
        }
        for (String term : BLOCKED_TERMS) {
            if (normalized.contains(term)) {
                return true;
            }
        }
        return false;
    }

    private boolean isPublicHost(String host) {
        if ("localhost".equals(host) || host.endsWith(".localhost") || host.endsWith(".local")) {
            return false;
        }

        InetAddress literal = parseAddress(host);
        if (literal != null) {
            return isPublicAddress(literal);
        }

        try {
            InetAddress[] addresses = InetAddress.getAllByName(host);
            if (addresses.length == 0) {
                return false;
            }
            for (InetAddress address : addresses) {
                if (!isPublicAddress(address)) {
                    return false;
                }
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private InetAddress parseAddress(String input) {
        try {
            return InetAddress.getByName(input);
        } catch (Exception e) {
            return null;
        }
    }

    private boolean isPublicAddress(InetAddress address) {
        return address != null
                && !address.isAnyLocalAddress()
                && !address.isLoopbackAddress()
                && !address.isLinkLocalAddress()
                && !address.isSiteLocalAddress()
                && !address.isMulticastAddress();
    }

    private String failureMessage(SlashCommandInteractionEvent event, ScreenshotService.Failure failure) {
        if (failure == ScreenshotService.Failure.BLOCKED_SITE) {
            return tr(event, "screenshot.blocked");
        }
        if (failure == ScreenshotService.Failure.PRIVATE_HOST) {
            return tr(event, "screenshot.private_host");
        }
        if (failure == ScreenshotService.Failure.TIMEOUT) {
            return tr(event, "screenshot.timeout");
        }
        if (failure == ScreenshotService.Failure.BROWSER_UNAVAILABLE) {
            return tr(event, "screenshot.browser_unavailable");
        }
        return tr(event, "screenshot.failed");
    }

    private static class NormalizedUrl {
        private final String url;
        private final String host;
        private final String errorKey;

        private NormalizedUrl(String url, String host, String errorKey) {
            this.url = url;
            this.host = host;
            this.errorKey = errorKey;
        }

        private static NormalizedUrl ok(String url, String host) {
            return new NormalizedUrl(url, host, null);
        }

        private static NormalizedUrl error(String errorKey) {
            return new NormalizedUrl("", "", errorKey);
        }
    }
}
