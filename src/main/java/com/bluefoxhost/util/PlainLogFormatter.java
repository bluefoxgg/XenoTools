package com.bluefoxhost.util;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.logging.Formatter;
import java.util.logging.LogRecord;

public class PlainLogFormatter extends Formatter {
    private static final DateTimeFormatter FORMATTER =
            DateTimeFormatter.ofPattern("HH:mm:ss")
                    .withZone(ZoneId.systemDefault());
    private static final String RESET = "\u001B[0m";

    private final boolean color;

    public PlainLogFormatter(boolean color) {
        this.color = color;
    }

    @Override
    public String format(LogRecord record) {
        String level = LogFormatters.levelLabel(record.getLevel());
        String source = LogFormatters.sourceName(record.getLoggerName());
        String line = FORMATTER.format(Instant.ofEpochMilli(record.getMillis()))
                + " "
                + String.format("%-5s", level)
                + " "
                + source
                + " - "
                + formatMessage(record)
                + "\n";
        if (color) {
            line = LogFormatters.colorForLevel(record.getLevel()) + line + RESET;
        }

        String stack = LogFormatters.stackTrace(record.getThrown());
        if (stack != null && !stack.trim().isEmpty()) {
            line += compactStack(stack);
        }
        return line;
    }

    private static String compactStack(String stack) {
        String[] lines = stack.split("\\R");
        StringBuilder builder = new StringBuilder();
        int maxLines = Math.min(lines.length, 12);
        for (int i = 0; i < maxLines; i++) {
            builder.append("    ").append(lines[i]).append("\n");
        }
        if (lines.length > maxLines) {
            builder.append("    ... ").append(lines.length - maxLines).append(" more lines\n");
        }
        return builder.toString();
    }
}
