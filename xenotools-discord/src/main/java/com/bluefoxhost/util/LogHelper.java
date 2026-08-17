package com.bluefoxhost.util;

import java.io.File;
import java.io.IOException;
import java.util.logging.ConsoleHandler;
import java.util.logging.FileHandler;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class LogHelper {
    private static final String ROOT_LOGGER_NAME = "xenotools";
    private static final String APP_LOGGER_NAME = "com.bluefoxhost";
    private static volatile boolean initialized = false;

    private LogHelper() {
    }

    public static synchronized void initialize(String levelName, String appFileName, String commandFileName) {
        if (initialized) {
            return;
        }

        Level level = parseLevel(levelName);
        Logger root = Logger.getLogger(ROOT_LOGGER_NAME);
        root.setUseParentHandlers(false);
        root.setLevel(level);

        Logger appRoot = Logger.getLogger(APP_LOGGER_NAME);
        appRoot.setUseParentHandlers(false);
        appRoot.setLevel(level);

        removeHandlers(root);
        removeHandlers(appRoot);

        ConsoleHandler consoleHandler = new ConsoleHandler();
        consoleHandler.setLevel(level);
        consoleHandler.setFormatter(new PlainLogFormatter(true));
        root.addHandler(consoleHandler);
        appRoot.addHandler(consoleHandler);

        File logsDirectory = new File("logs");
        if (!logsDirectory.exists()) {
            logsDirectory.mkdir();
        }

        FileHandler appFileHandler = createFileHandler(new File(logsDirectory, appFileName).getPath(), level);
        if (appFileHandler != null) {
            root.addHandler(appFileHandler);
            appRoot.addHandler(appFileHandler);
        }
        Logger commandLogger = Logger.getLogger(ROOT_LOGGER_NAME + ".command");
        commandLogger.setUseParentHandlers(true);
        commandLogger.setLevel(level);
        addFileHandler(commandLogger, new File(logsDirectory, commandFileName).getPath(), level);

        initialized = true;
    }

    public static synchronized void attachDatabase(DatabaseLogHandler databaseLogHandler) {
        Logger root = Logger.getLogger(ROOT_LOGGER_NAME);
        databaseLogHandler.setLevel(root.getLevel() == null ? Level.INFO : root.getLevel());
        root.addHandler(databaseLogHandler);
        Logger.getLogger(APP_LOGGER_NAME).addHandler(databaseLogHandler);
    }

    public static synchronized void attachOwnerAlerts(OwnerAlertLogHandler ownerAlertLogHandler) {
        ownerAlertLogHandler.setLevel(Level.SEVERE);
        Logger.getLogger("").addHandler(ownerAlertLogHandler);
        Logger.getLogger(ROOT_LOGGER_NAME).addHandler(ownerAlertLogHandler);
        Logger.getLogger(APP_LOGGER_NAME).addHandler(ownerAlertLogHandler);
    }

    public static Logger getLogger(Class<?> type) {
        return Logger.getLogger(ROOT_LOGGER_NAME + "." + type.getSimpleName());
    }

    public static Logger getCommandLogger() {
        return Logger.getLogger(ROOT_LOGGER_NAME + ".command");
    }

    private static void addFileHandler(Logger logger, String path, Level level) {
        FileHandler fileHandler = createFileHandler(path, level);
        if (fileHandler != null) {
            logger.addHandler(fileHandler);
        }
    }

    private static FileHandler createFileHandler(String path, Level level) {
        try {
            FileHandler fileHandler = new FileHandler(path, 1024 * 1024, 5, true);
            fileHandler.setLevel(level);
            fileHandler.setFormatter(new CustomFormatter());
            return fileHandler;
        } catch (IOException e) {
            System.err.println("Failed to initialize file logger for path: " + path);
            String stack = LogFormatters.stackTrace(e);
            if (stack != null) {
                System.err.println(stack);
            }
            return null;
        }
    }

    private static void removeHandlers(Logger logger) {
        for (Handler handler : logger.getHandlers()) {
            logger.removeHandler(handler);
        }
    }

    private static Level parseLevel(String value) {
        if (value == null || value.trim().isEmpty()) {
            return Level.INFO;
        }
        try {
            return Level.parse(value.trim().toUpperCase());
        } catch (Exception ignored) {
            return Level.INFO;
        }
    }
}
