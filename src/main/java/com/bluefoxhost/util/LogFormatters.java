package com.bluefoxhost.util;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.logging.Level;

public final class LogFormatters {
    private static final String ROOT_LOGGER_PREFIX = "xenotools.";

    private LogFormatters() {
    }

    public static String levelLabel(Level level) {
        if (level == null) {
            return "INFO";
        }
        if (level.intValue() >= Level.SEVERE.intValue()) {
            return "ERROR";
        }
        if (level.intValue() >= Level.WARNING.intValue()) {
            return "WARN";
        }
        if (level.intValue() < Level.INFO.intValue()) {
            return "DEBUG";
        }
        return "INFO";
    }

    public static String sourceName(String loggerName) {
        if (loggerName == null || loggerName.trim().isEmpty()) {
            return "unknown";
        }
        String source = loggerName;
        if (source.startsWith(ROOT_LOGGER_PREFIX)) {
            source = source.substring(ROOT_LOGGER_PREFIX.length());
        }
        int lastDot = source.lastIndexOf('.');
        if (lastDot >= 0 && lastDot < source.length() - 1) {
            source = source.substring(lastDot + 1);
        }
        return source;
    }

    public static String stackTrace(Throwable throwable) {
        if (throwable == null) {
            return null;
        }
        StringWriter sw = new StringWriter();
        PrintWriter pw = new PrintWriter(sw);
        throwable.printStackTrace(pw);
        return sw.toString();
    }

    public static String colorForLevel(Level level) {
        String label = levelLabel(level);
        if ("ERROR".equals(label)) {
            return "\u001B[31m";
        }
        if ("WARN".equals(label)) {
            return "\u001B[33m";
        }
        if ("DEBUG".equals(label)) {
            return "\u001B[36m";
        }
        return "\u001B[32m";
    }
}
