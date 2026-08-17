package com.bluefoxhost.util;

import com.bluefoxhost.services.DatabaseService;

import java.util.logging.Handler;
import java.util.logging.LogRecord;

public class DatabaseLogHandler extends Handler {
    private final DatabaseService databaseService;
    private final PlainLogFormatter formatter = new PlainLogFormatter(false);
    private volatile boolean writing = false;

    public DatabaseLogHandler(DatabaseService databaseService) {
        this.databaseService = databaseService;
    }

    @Override
    public void publish(LogRecord record) {
        if (record == null || !isLoggable(record) || writing) {
            return;
        }
        writing = true;
        try {
            String thrown = LogFormatters.stackTrace(record.getThrown());
            databaseService.createBotLog(
                    record.getMillis(),
                    LogFormatters.levelLabel(record.getLevel()),
                    LogFormatters.sourceName(record.getLoggerName()),
                    formatter.formatMessage(record),
                    thrown,
                    null
            );
        } catch (Exception e) {
            System.err.println("Failed to persist bot log: " + e.getMessage());
        } finally {
            writing = false;
        }
    }

    @Override
    public void flush() {
    }

    @Override
    public void close() {
    }
}
