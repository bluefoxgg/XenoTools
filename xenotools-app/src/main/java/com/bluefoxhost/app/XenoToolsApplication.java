package com.bluefoxhost.app;

import com.bluefoxhost.XenoTools;
import com.bluefoxhost.cli.XenoToolsCli;
import com.bluefoxhost.core.DefaultXenoToolsFacade;
import com.bluefoxhost.core.api.XenoToolsFacade;
import com.bluefoxhost.http.XenoHttpServer;
import com.bluefoxhost.runtime.SqliteStore;
import com.bluefoxhost.runtime.V1CounterImporter;
import com.bluefoxhost.runtime.XenoToolsConfig;

import java.util.Arrays;
import java.util.concurrent.CountDownLatch;

public final class XenoToolsApplication {
    private XenoToolsApplication() {
    }

    public static void main(String[] arguments) throws Exception {
        XenoToolsFacade facade = DefaultXenoToolsFacade.standard();
        if (arguments.length == 0) {
            System.exit(XenoToolsCli.execute(facade, "--help"));
            return;
        }

        switch (arguments[0]) {
            case "serve" -> serve(facade);
            case "discord" -> XenoTools.main(tail(arguments));
            case "migrate-v1-counters" -> migrateCounters(arguments);
            default -> System.exit(XenoToolsCli.execute(facade, arguments));
        }
    }

    private static void serve(XenoToolsFacade facade) throws Exception {
        XenoToolsConfig config = XenoToolsConfig.load();
        SqliteStore store = new SqliteStore(config.databasePath());
        XenoHttpServer http = new XenoHttpServer(facade, config.apiToken());
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            http.close();
            try {
                store.close();
            } catch (Exception ignored) {
            }
        }, "xenotools-shutdown"));

        http.start(config.httpHost(), config.httpPort());
        System.out.println("XenoTools HTTP listening on http://" + config.httpHost() + ":" + config.httpPort());
        if (config.discordEnabled()) {
            System.setProperty("xenotools.sqlite.path", config.databasePath().toString());
            Thread discord = Thread.ofPlatform().name("xenotools-discord").start(() -> {
                try {
                    XenoTools.main(new String[0]);
                } catch (Exception exception) {
                    exception.printStackTrace(System.err);
                }
            });
            System.out.println("Discord adapter starting in " + discord.getName());
        }
        new CountDownLatch(1).await();
    }

    private static void migrateCounters(String[] arguments) throws Exception {
        String mysqlUrl = option(arguments, "--mysql-url", System.getenv("MYSQL_URL"));
        String mysqlUser = option(arguments, "--mysql-user", System.getenv("MYSQL_USERNAME"));
        String mysqlPassword = option(arguments, "--mysql-password", System.getenv("MYSQL_PASSWORD"));
        if (mysqlUrl == null || mysqlUrl.isBlank()) {
            throw new IllegalArgumentException("--mysql-url or MYSQL_URL is required");
        }

        XenoToolsConfig config = XenoToolsConfig.load();
        try (SqliteStore store = new SqliteStore(config.databasePath())) {
            V1CounterImporter.ImportResult result = new V1CounterImporter(store.connection())
                    .importFrom(mysqlUrl, mysqlUser, mysqlPassword);
            System.out.println("Counter import complete");
            System.out.println("counters_imported: " + result.countersImported());
            System.out.println("counter_duplicates: " + result.counterDuplicates());
            System.out.println("goals_imported: " + result.goalsImported());
            System.out.println("goal_duplicates: " + result.goalDuplicates());
            System.out.println("skipped: " + result.skipped());
            System.out.println("Pending queue jobs were not imported; Discord will rebuild them.");
        }
    }

    private static String option(String[] arguments, String name, String fallback) {
        for (int index = 1; index < arguments.length - 1; index++) {
            if (name.equals(arguments[index])) {
                return arguments[index + 1];
            }
        }
        return fallback;
    }

    private static String[] tail(String[] arguments) {
        return Arrays.copyOfRange(arguments, 1, arguments.length);
    }
}
