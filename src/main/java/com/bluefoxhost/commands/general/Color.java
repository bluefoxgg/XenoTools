package com.bluefoxhost.commands.general;

import com.bluefoxhost.commands.Command;
import com.bluefoxhost.util.CustomEmbedBuilder;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.Commands;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class Color extends Command {
    private static final Pattern HEX = Pattern.compile("^#?([0-9a-fA-F]{6})$");
    private static final Pattern RGB = Pattern.compile("^(?:rgb\\()?\\s*(\\d{1,3})\\s*,\\s*(\\d{1,3})\\s*,\\s*(\\d{1,3})\\s*\\)?$", Pattern.CASE_INSENSITIVE);
    private static final Pattern HSL = Pattern.compile("^hsl\\(\\s*(\\d{1,3})\\s*,\\s*(\\d{1,3})%\\s*,\\s*(\\d{1,3})%\\s*\\)$", Pattern.CASE_INSENSITIVE);

    public Color() {
        super(Commands.slash("color", "Parse and preview a color")
                .addOption(OptionType.STRING, "value", "Hex, RGB, or HSL color", true));
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        Parsed parsed = parse(event.getOption("value").getAsString());
        if (parsed == null) {
            event.replyEmbeds(CustomEmbedBuilder.error(tr(event, "common.error"), tr(event, "color.invalid")).build())
                    .setEphemeral(true)
                    .queue();
            return;
        }
        float[] hsl = rgbToHsl(parsed.r, parsed.g, parsed.b);
        String hex = String.format("#%02X%02X%02X", parsed.r, parsed.g, parsed.b);
        event.replyEmbeds(new CustomEmbedBuilder()
                        .setTitle(tr(event, "color.title"))
                        .setColor(new java.awt.Color(parsed.r, parsed.g, parsed.b))
                        .setDescription("**HEX**: `" + hex + "`\n"
                                + "**RGB**: `" + parsed.r + ", " + parsed.g + ", " + parsed.b + "`\n"
                                + "**HSL**: `" + Math.round(hsl[0]) + ", " + Math.round(hsl[1]) + "%, " + Math.round(hsl[2]) + "%`\n"
                                + "**Integer**: `" + ((parsed.r << 16) + (parsed.g << 8) + parsed.b) + "`")
                        .build())
                .queue();
    }

    private Parsed parse(String input) {
        String value = input == null ? "" : input.trim();
        Matcher hex = HEX.matcher(value);
        if (hex.matches()) {
            int rgb = Integer.parseInt(hex.group(1), 16);
            return new Parsed((rgb >> 16) & 0xff, (rgb >> 8) & 0xff, rgb & 0xff);
        }
        Matcher rgb = RGB.matcher(value);
        if (rgb.matches()) {
            return parsedInt(rgb.group(1), rgb.group(2), rgb.group(3));
        }
        Matcher hsl = HSL.matcher(value.toLowerCase(Locale.ROOT));
        if (hsl.matches()) {
            int h = Integer.parseInt(hsl.group(1));
            int s = Integer.parseInt(hsl.group(2));
            int l = Integer.parseInt(hsl.group(3));
            if (h > 360 || s > 100 || l > 100) return null;
            return hslToRgb(h, s / 100.0, l / 100.0);
        }
        return null;
    }

    private Parsed parsedInt(String r, String g, String b) {
        int red = Integer.parseInt(r);
        int green = Integer.parseInt(g);
        int blue = Integer.parseInt(b);
        if (red > 255 || green > 255 || blue > 255) return null;
        return new Parsed(red, green, blue);
    }

    private Parsed hslToRgb(int h, double s, double l) {
        double c = (1 - Math.abs(2 * l - 1)) * s;
        double x = c * (1 - Math.abs((h / 60.0) % 2 - 1));
        double m = l - c / 2;
        double r = 0, g = 0, b = 0;
        if (h < 60) { r = c; g = x; }
        else if (h < 120) { r = x; g = c; }
        else if (h < 180) { g = c; b = x; }
        else if (h < 240) { g = x; b = c; }
        else if (h < 300) { r = x; b = c; }
        else { r = c; b = x; }
        return new Parsed((int)Math.round((r + m) * 255), (int)Math.round((g + m) * 255), (int)Math.round((b + m) * 255));
    }

    private float[] rgbToHsl(int r, int g, int b) {
        float red = r / 255f, green = g / 255f, blue = b / 255f;
        float max = Math.max(red, Math.max(green, blue));
        float min = Math.min(red, Math.min(green, blue));
        float h, s, l = (max + min) / 2f;
        if (max == min) {
            h = s = 0f;
        } else {
            float d = max - min;
            s = l > 0.5f ? d / (2f - max - min) : d / (max + min);
            if (max == red) h = (green - blue) / d + (green < blue ? 6f : 0f);
            else if (max == green) h = (blue - red) / d + 2f;
            else h = (red - green) / d + 4f;
            h *= 60f;
        }
        return new float[]{h, s * 100f, l * 100f};
    }

    private static class Parsed {
        private final int r;
        private final int g;
        private final int b;

        private Parsed(int r, int g, int b) {
            this.r = r;
            this.g = g;
            this.b = b;
        }
    }
}
