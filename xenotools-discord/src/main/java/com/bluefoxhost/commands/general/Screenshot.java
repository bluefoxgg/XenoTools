package com.bluefoxhost.commands.general;

import com.bluefoxhost.commands.Command;
import com.bluefoxhost.models.ScreenshotTarget;
import com.bluefoxhost.services.ScreenshotService;
import com.bluefoxhost.util.CustomEmbedBuilder;
import com.bluefoxhost.util.DiscordTimestamps;
import net.dv8tion.jda.api.events.interaction.command.CommandAutoCompleteInteractionEvent;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;
import net.dv8tion.jda.api.interactions.commands.build.SubcommandData;
import net.dv8tion.jda.api.utils.FileUpload;

import java.net.IDN;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public class Screenshot extends Command {
    private static final ScreenshotService SCREENSHOT_SERVICE = new ScreenshotService();
    private static final int TARGET_LIMIT = 25;
    private static final Pattern NAME_PATTERN = Pattern.compile("[a-z0-9_-]{1,32}");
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
        super(Commands.slash("screenshot", "Capture and save public website screenshots")
                .addSubcommands(
                        new SubcommandData("capture", "Capture a public website screenshot")
                                .addOptions(
                                        new OptionData(OptionType.STRING, "url", "The public website URL to screenshot", true),
                                        viewportOption(),
                                        waitOption(),
                                        new OptionData(OptionType.INTEGER, "delay_seconds", "Extra delay after load, from 0 to 5 seconds", false),
                                        new OptionData(OptionType.BOOLEAN, "full_page", "Capture the full page instead of the viewport", false)
                                ),
                        new SubcommandData("save", "Save a personal screenshot target")
                                .addOptions(
                                        new OptionData(OptionType.STRING, "name", "Personal target name, using letters, numbers, _ or -", true),
                                        new OptionData(OptionType.STRING, "url", "The public website URL to save", true),
                                        viewportOption(),
                                        waitOption(),
                                        new OptionData(OptionType.INTEGER, "delay_seconds", "Extra delay after load, from 0 to 5 seconds", false),
                                        new OptionData(OptionType.BOOLEAN, "full_page", "Capture the full page instead of the viewport", false)
                                ),
                        new SubcommandData("run", "Capture one of your saved screenshot targets")
                                .addOptions(new OptionData(OptionType.STRING, "name", "Saved target name", true).setAutoComplete(true)),
                        new SubcommandData("list", "List your saved screenshot targets"),
                        new SubcommandData("delete", "Delete one of your saved screenshot targets")
                                .addOptions(new OptionData(OptionType.STRING, "name", "Saved target name", true).setAutoComplete(true))
                ));
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        if (!requirePremiumNetwork(event)) {
            return;
        }

        String subcommand = event.getSubcommandName();
        if ("capture".equals(subcommand)) {
            executeCapture(event);
            return;
        }
        if ("save".equals(subcommand)) {
            executeSave(event);
            return;
        }
        if ("run".equals(subcommand)) {
            executeRun(event);
            return;
        }
        if ("list".equals(subcommand)) {
            executeList(event);
            return;
        }
        if ("delete".equals(subcommand)) {
            executeDelete(event);
            return;
        }

        event.replyEmbeds(CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, "screenshot.unknown_subcommand")).build())
                .setEphemeral(true)
                .queue();
    }

    @Override
    public void autocomplete(CommandAutoCompleteInteractionEvent event) {
        String subcommand = event.getSubcommandName();
        String focusedName = event.getFocusedOption().getName();
        if ((!"run".equals(subcommand) && !"delete".equals(subcommand)) || !"name".equals(focusedName)) {
            return;
        }

        String userId = event.getUser().getId();
        String query = normalizeName(event.getFocusedOption().getValue());
        List<net.dv8tion.jda.api.interactions.commands.Command.Choice> choices = database().getScreenshotTargets(userId).stream()
                .filter(target -> query.isEmpty() || target.getName().startsWith(query))
                .limit(25)
                .map(target -> new net.dv8tion.jda.api.interactions.commands.Command.Choice(target.getName(), target.getName()))
                .collect(Collectors.toList());
        event.replyChoices(choices).queue();
    }

    private void executeCapture(SlashCommandInteractionEvent event) {
        NormalizedUrl normalized = normalizeAndValidateUrl(event, event.getOption("url").getAsString().trim());
        if (normalized.errorKey != null) {
            replyUrlError(event, normalized, event.getOption("url").getAsString());
            return;
        }

        CaptureSettings settings = captureSettings(event);
        captureAndReply(event, normalized.url, null, settings);
    }

    private void executeSave(SlashCommandInteractionEvent event) {
        String rawName = event.getOption("name").getAsString();
        String name = normalizeName(rawName);
        if (!NAME_PATTERN.matcher(name).matches()) {
            event.replyEmbeds(CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, "screenshot.invalid_name", rawName)).build())
                    .setEphemeral(true)
                    .queue();
            return;
        }

        String userId = event.getUser().getId();
        ScreenshotTarget existing = database().getScreenshotTarget(userId, name);
        if (existing == null && database().getScreenshotTargetCount(userId) >= TARGET_LIMIT) {
            event.replyEmbeds(CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, "screenshot.target_limit", TARGET_LIMIT)).build())
                    .setEphemeral(true)
                    .queue();
            return;
        }

        String input = event.getOption("url").getAsString().trim();
        NormalizedUrl normalized = normalizeAndValidateUrl(event, input);
        if (normalized.errorKey != null) {
            replyUrlError(event, normalized, input);
            return;
        }

        CaptureSettings settings = captureSettings(event);
        long now = System.currentTimeMillis();
        ScreenshotTarget target = new ScreenshotTarget(
                userId,
                name,
                normalized.url,
                settings.viewport,
                settings.waitMode,
                settings.delaySeconds,
                settings.fullPage,
                existing == null ? now : existing.getCreatedAt(),
                now
        );
        database().setScreenshotTarget(target);
        event.replyEmbeds(CustomEmbedBuilder.success(
                        tr(event, "screenshot.saved_title"),
                        tr(event, "screenshot.saved_desc", name, normalized.url, settingsSummary(event, settings), DiscordTimestamps.localAndRelative(now))
                ).build())
                .setEphemeral(true)
                .queue();
    }

    private void executeRun(SlashCommandInteractionEvent event) {
        String rawName = event.getOption("name").getAsString();
        String name = normalizeName(rawName);
        ScreenshotTarget target = database().getScreenshotTarget(event.getUser().getId(), name);
        if (target == null) {
            event.replyEmbeds(CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, "screenshot.target_not_found", rawName)).build())
                    .setEphemeral(true)
                    .queue();
            return;
        }

        NormalizedUrl normalized = normalizeAndValidateUrl(event, target.getUrl());
        if (normalized.errorKey != null) {
            replyUrlError(event, normalized, target.getUrl());
            return;
        }

        CaptureSettings settings = new CaptureSettings(target.getViewport(), target.getWaitMode(), target.getDelaySeconds(), target.isFullPage());
        captureAndReply(event, normalized.url, target, settings);
    }

    private void executeList(SlashCommandInteractionEvent event) {
        List<ScreenshotTarget> targets = database().getScreenshotTargets(event.getUser().getId());
        if (targets.isEmpty()) {
            event.replyEmbeds(CustomEmbedBuilder.info(tr(event, "screenshot.list_title"), tr(event, "screenshot.list_empty")).build())
                    .setEphemeral(true)
                    .queue();
            return;
        }

        StringBuilder description = new StringBuilder();
        for (ScreenshotTarget target : targets) {
            if (description.length() > 0) {
                description.append("\n");
            }
            description
                    .append("`").append(target.getName()).append("` - ")
                    .append(target.getUrl()).append("\n")
                    .append(settingsSummary(event, new CaptureSettings(target.getViewport(), target.getWaitMode(), target.getDelaySeconds(), target.isFullPage())))
                    .append(" - ")
                    .append(DiscordTimestamps.localAndRelative(target.getUpdatedAt()));
        }

        event.replyEmbeds(new CustomEmbedBuilder()
                        .setTitle(tr(event, "screenshot.list_title"))
                        .setDescription(truncate(description.toString(), 3900))
                        .build())
                .setEphemeral(true)
                .queue();
    }

    private void executeDelete(SlashCommandInteractionEvent event) {
        String rawName = event.getOption("name").getAsString();
        String name = normalizeName(rawName);
        boolean deleted = database().deleteScreenshotTarget(event.getUser().getId(), name);
        if (!deleted) {
            event.replyEmbeds(CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, "screenshot.target_not_found", rawName)).build())
                    .setEphemeral(true)
                    .queue();
            return;
        }

        event.replyEmbeds(CustomEmbedBuilder.success(tr(event, "screenshot.deleted_title"), tr(event, "screenshot.deleted_desc", name)).build())
                .setEphemeral(true)
                .queue();
    }

    private void captureAndReply(SlashCommandInteractionEvent event, String url, ScreenshotTarget target, CaptureSettings settings) {
        event.deferReply().queue();

        ScreenshotService.CaptureResult result = SCREENSHOT_SERVICE.capture(url, isOwnerUser(event), settings.toServiceOptions());
        if (!result.success()) {
            CustomEmbedBuilder errorEmbed = CustomEmbedBuilder.error(tr(event, "common.error"), failureMessage(event, result.failure()));
            event.getHook().editOriginalEmbeds(errorEmbed.build()).queue();
            return;
        }

        long capturedAt = System.currentTimeMillis();
        String description = target == null
                ? tr(event, "screenshot.desc", url, result.finalUrl(), settingsSummary(event, settings), DiscordTimestamps.localAndRelative(capturedAt))
                : tr(event, "screenshot.saved_capture_desc", target.getName(), url, result.finalUrl(), settingsSummary(event, settings), DiscordTimestamps.localAndRelative(target.getUpdatedAt()), DiscordTimestamps.localAndRelative(capturedAt));

        CustomEmbedBuilder embedBuilder = new CustomEmbedBuilder()
                .setTitle(tr(event, "screenshot.title"))
                .setDescription(description)
                .setImage("attachment://screenshot.png");
        event.getHook()
                .editOriginalEmbeds(embedBuilder.build())
                .setFiles(FileUpload.fromData(result.bytes(), "screenshot.png"))
                .queue();
    }

    private NormalizedUrl normalizeAndValidateUrl(SlashCommandInteractionEvent event, String input) {
        NormalizedUrl normalized = normalizeUrl(input);
        if (normalized.errorKey != null) {
            return normalized;
        }

        if (isBlockedAdultHost(normalized.host)) {
            return NormalizedUrl.error("screenshot.blocked");
        }

        if (!isOwnerUser(event) && !isPublicHost(normalized.host)) {
            return NormalizedUrl.error("screenshot.private_host");
        }

        return normalized;
    }

    private void replyUrlError(SlashCommandInteractionEvent event, NormalizedUrl normalized, String input) {
        String message = "screenshot.invalid_url".equals(normalized.errorKey) || "screenshot.invalid_scheme".equals(normalized.errorKey)
                ? tr(event, normalized.errorKey, input)
                : tr(event, normalized.errorKey);
        event.replyEmbeds(CustomEmbedBuilder.error(tr(event, "common.error"), message).build())
                .setEphemeral(true)
                .queue();
    }

    private CaptureSettings captureSettings(SlashCommandInteractionEvent event) {
        String viewport = normalizeChoice(event.getOption("viewport"), "desktop", "mobile");
        String waitMode = normalizeChoice(event.getOption("wait"), "domcontent", "networkidle");
        OptionMapping delayOption = event.getOption("delay_seconds");
        int delaySeconds = delayOption == null ? 0 : Math.max(0, Math.min(5, delayOption.getAsInt()));
        OptionMapping fullPageOption = event.getOption("full_page");
        boolean fullPage = fullPageOption != null && fullPageOption.getAsBoolean();
        return new CaptureSettings(viewport, waitMode, delaySeconds, fullPage);
    }

    private String normalizeChoice(OptionMapping option, String defaultValue, String alternateValue) {
        if (option == null) {
            return defaultValue;
        }
        String value = option.getAsString().trim().toLowerCase(Locale.ROOT);
        return alternateValue.equals(value) ? alternateValue : defaultValue;
    }

    private String settingsSummary(SlashCommandInteractionEvent event, CaptureSettings settings) {
        return tr(
                event,
                "screenshot.settings",
                settings.viewport,
                settings.waitMode,
                settings.delaySeconds,
                settings.fullPage ? tr(event, "common.yes") : tr(event, "common.no")
        );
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
        if (address == null
                || address.isAnyLocalAddress()
                || address.isLoopbackAddress()
                || address.isLinkLocalAddress()
                || address.isSiteLocalAddress()
                || address.isMulticastAddress()) {
            return false;
        }
        if (address instanceof Inet4Address) {
            byte[] bytes = address.getAddress();
            int first = bytes[0] & 0xff;
            int second = bytes[1] & 0xff;
            int third = bytes[2] & 0xff;
            if (first == 0 || first == 10 || first == 127 || first >= 224) return false;
            if (first == 100 && second >= 64 && second <= 127) return false;
            if (first == 169 && second == 254) return false;
            if (first == 172 && second >= 16 && second <= 31) return false;
            if (first == 192 && second == 168) return false;
            if (first == 192 && second == 0 && (third == 0 || third == 2)) return false;
            if (first == 198 && (second == 18 || second == 19 || (second == 51 && third == 100))) return false;
            return !(first == 203 && second == 0 && third == 113);
        }
        if (address instanceof Inet6Address) {
            byte[] bytes = address.getAddress();
            int first = bytes[0] & 0xff;
            int second = bytes[1] & 0xff;
            if ((first & 0xfe) == 0xfc) return false;
            return !(first == 0x20 && second == 0x01 && (bytes[2] & 0xff) == 0x0d && (bytes[3] & 0xff) == 0xb8);
        }
        return false;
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

    private static OptionData viewportOption() {
        return new OptionData(OptionType.STRING, "viewport", "Viewport preset", false)
                .addChoice("desktop", "desktop")
                .addChoice("mobile", "mobile");
    }

    private static OptionData waitOption() {
        return new OptionData(OptionType.STRING, "wait", "Page load wait strategy", false)
                .addChoice("domcontent", "domcontent")
                .addChoice("networkidle", "networkidle");
    }

    private static String normalizeName(String input) {
        return input == null ? "" : input.trim().toLowerCase(Locale.ROOT);
    }

    private static String truncate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, Math.max(0, maxLength - 3)) + "...";
    }

    private static class CaptureSettings {
        private final String viewport;
        private final String waitMode;
        private final int delaySeconds;
        private final boolean fullPage;

        private CaptureSettings(String viewport, String waitMode, int delaySeconds, boolean fullPage) {
            this.viewport = "mobile".equalsIgnoreCase(viewport) ? "mobile" : "desktop";
            this.waitMode = "networkidle".equalsIgnoreCase(waitMode) ? "networkidle" : "domcontent";
            this.delaySeconds = Math.max(0, Math.min(5, delaySeconds));
            this.fullPage = fullPage;
        }

        private ScreenshotService.CaptureOptions toServiceOptions() {
            return new ScreenshotService.CaptureOptions(viewport, waitMode, delaySeconds, fullPage);
        }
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
