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

        removeHandlers(root);

        ConsoleHandler consoleHandler = new ConsoleHandler();
        consoleHandler.setLevel(level);
        consoleHandler.setFormatter(new CustomFormatter());
        root.addHandler(consoleHandler);

        File logsDirectory = new File("logs");
        if (!logsDirectory.exists()) {
            logsDirectory.mkdir();
        }

        addFileHandler(root, new File(logsDirectory, appFileName).getPath(), level);
        Logger commandLogger = Logger.getLogger(ROOT_LOGGER_NAME + ".command");
        commandLogger.setUseParentHandlers(true);
        commandLogger.setLevel(level);
        addFileHandler(commandLogger, new File(logsDirectory, commandFileName).getPath(), level);

        initialized = true;
    }

    public static Logger getLogger(Class<?> type) {
        return Logger.getLogger(ROOT_LOGGER_NAME + "." + type.getSimpleName());
    }

    public static Logger getCommandLogger() {
        return Logger.getLogger(ROOT_LOGGER_NAME + ".command");
    }

    private static void addFileHandler(Logger logger, String path, Level level) {
        try {
            FileHandler fileHandler = new FileHandler(path, 1024 * 1024, 5, true);
            fileHandler.setLevel(level);
            fileHandler.setFormatter(new CustomFormatter());
            logger.addHandler(fileHandler);
        } catch (IOException e) {
            System.err.println("Failed to initialize file logger for path: " + path);
            e.printStackTrace();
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
