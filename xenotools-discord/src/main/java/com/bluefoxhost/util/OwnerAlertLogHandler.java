package com.bluefoxhost.util;

import com.bluefoxhost.services.OwnerAlertService;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;

public class OwnerAlertLogHandler extends Handler {
    private static final long DEDUPE_TTL_MS = TimeUnit.SECONDS.toMillis(30);
    private static final Map<String, Long> recentAlerts = new ConcurrentHashMap<>();
    private static final ThreadLocal<Boolean> REPORTING = new ThreadLocal<>();

    public OwnerAlertLogHandler() {
        setLevel(Level.SEVERE);
    }

    @Override
    public void publish(LogRecord record) {
        if (record == null || !isLoggable(record) || REPORTING.get() == Boolean.TRUE) {
            return;
        }
        String fingerprint = fingerprint(record);
        long now = System.currentTimeMillis();
        Long lastReportedAt = recentAlerts.get(fingerprint);
        if (lastReportedAt != null && (now - lastReportedAt) < DEDUPE_TTL_MS) {
            return;
        }
        recentAlerts.put(fingerprint, now);
        pruneRecentAlerts(now);

        REPORTING.set(Boolean.TRUE);
        try {
            Map<String, String> details = new LinkedHashMap<>();
            details.put("logger", safe(record.getLoggerName()));
            details.put("level", record.getLevel() == null ? "N/A" : record.getLevel().getName());
            details.put("thread_id", String.valueOf(record.getThreadID()));
            details.put("message", trim(formatMessage(record), 500));
            OwnerAlertService.report(
                    "log:" + safe(record.getLoggerName()),
                    record.getThrown() == null ? new LoggedErrorException(formatMessage(record)) : record.getThrown(),
                    details
            );
        } catch (Exception e) {
            System.err.println("Failed to report severe log record: " + e.getMessage());
        } finally {
            REPORTING.remove();
        }
    }

    @Override
    public void flush() {
    }

    @Override
    public void close() {
    }

    private static String fingerprint(LogRecord record) {
        Throwable thrown = record.getThrown();
        String thrownKey = thrown == null
                ? "no_throwable"
                : thrown.getClass().getName() + ":" + thrown.getMessage();
        return safe(record.getLoggerName()) + "|" + formatMessage(record) + "|" + thrownKey;
    }

    private static void pruneRecentAlerts(long now) {
        for (Map.Entry<String, Long> entry : recentAlerts.entrySet()) {
            Long reportedAt = entry.getValue();
            if (reportedAt == null || (now - reportedAt) > DEDUPE_TTL_MS) {
                recentAlerts.remove(entry.getKey());
            }
        }
    }

    private static String formatMessage(LogRecord record) {
        String message = record.getMessage();
        if (message == null || message.trim().isEmpty()) {
            return "Severe log record";
        }
        return message;
    }

    private static String safe(String value) {
        return value == null ? "N/A" : value;
    }

    private static String trim(String value, int maxLength) {
        if (value == null) {
            return "";
        }
        if (value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, Math.max(0, maxLength - 3)) + "...";
    }

    private static final class LoggedErrorException extends RuntimeException {
        private LoggedErrorException(String message) {
            super(message);
        }

        @Override
        public synchronized Throwable fillInStackTrace() {
            return this;
        }
    }
}
