package com.bluefoxhost.core;

import com.bluefoxhost.core.api.InvocationContext;
import com.bluefoxhost.core.api.ToolHandler;
import com.bluefoxhost.core.api.ToolRequest;
import com.bluefoxhost.core.api.ToolResult;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class ColorTool implements ToolHandler {
    private static final Pattern HEX = Pattern.compile("^#?([0-9a-fA-F]{6})$");
    private static final Pattern RGB = Pattern.compile("^(?:rgb\\()?\\s*(\\d{1,3})\\s*,\\s*(\\d{1,3})\\s*,\\s*(\\d{1,3})\\s*\\)?$",
            Pattern.CASE_INSENSITIVE);

    @Override
    public String name() {
        return "color";
    }

    @Override
    public ToolResult execute(ToolRequest request, InvocationContext context) {
        String value = request.string("value");
        int[] rgb = parse(value == null ? "" : value.trim());
        int packed = (rgb[0] << 16) | (rgb[1] << 8) | rgb[2];
        return ToolResult.success(Map.of(
                "hex", String.format("#%06X", packed),
                "red", rgb[0],
                "green", rgb[1],
                "blue", rgb[2],
                "integer", packed
        ));
    }

    private static int[] parse(String value) {
        Matcher hex = HEX.matcher(value);
        if (hex.matches()) {
            int packed = Integer.parseInt(hex.group(1), 16);
            return new int[]{(packed >> 16) & 255, (packed >> 8) & 255, packed & 255};
        }
        Matcher rgb = RGB.matcher(value);
        if (rgb.matches()) {
            int red = Integer.parseInt(rgb.group(1));
            int green = Integer.parseInt(rgb.group(2));
            int blue = Integer.parseInt(rgb.group(3));
            if (red <= 255 && green <= 255 && blue <= 255) {
                return new int[]{red, green, blue};
            }
        }
        throw new IllegalArgumentException("value must be a six-digit hex color or RGB triplet");
    }
}
