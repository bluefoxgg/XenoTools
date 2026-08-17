package com.bluefoxhost.util;

public final class DiscordTimestamps {
    private DiscordTimestamps() {
    }

    public static String relative(long epochMillis) {
        return "<t:" + toEpochSeconds(epochMillis) + ":R>";
    }

    public static String shortDateTime(long epochMillis) {
        return "<t:" + toEpochSeconds(epochMillis) + ":f>";
    }

    public static String localAndRelative(long epochMillis) {
        return shortDateTime(epochMillis) + " (" + relative(epochMillis) + ")";
    }

    private static long toEpochSeconds(long epochMillis) {
        return Math.max(0L, epochMillis / 1000L);
    }
}
