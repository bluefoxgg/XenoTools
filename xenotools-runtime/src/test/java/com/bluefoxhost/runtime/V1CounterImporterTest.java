package com.bluefoxhost.runtime;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.*;

class V1CounterImporterTest {
    @TempDir
    Path temporaryDirectory;

    @Test
    void importsAllSupportedCountersAndGoalsWhileSkippingInvalidRows() throws Exception {
        String sourceUrl = sourceDatabase("complete", true);
        try (Connection source = DriverManager.getConnection(sourceUrl);
             Statement sql = source.createStatement()) {
            sql.executeUpdate("INSERT INTO counters VALUES "
                    + "('g1','c1','members','voice'),"
                    + "('g1','c2','roles','text'),"
                    + "('g1','c3','channels','category'),"
                    + "('g1','c4','text_channels','announcement'),"
                    + "('g1','c5','voice_channels','stage'),"
                    + "('g1','c6','boosts','voice'),"
                    + "('g1','c7','uptime','voice'),"
                    + "('g1','c8','bans','voice'),"
                    + "('g1','c9','server_age','voice'),"
                    + "('g1','bad-type','unknown','voice'),"
                    + "('g1','bad-kind','members','forum'),"
                    + "('', 'blank-guild','members','voice')");
            sql.executeUpdate("INSERT INTO counter_goals VALUES "
                    + "('g1','members',100),('g1','boosts',10),"
                    + "('g1','roles',5),('g1','members',0)");
        }

        try (SqliteStore destination = new SqliteStore(temporaryDirectory.resolve("import.db"))) {
            V1CounterImporter importer = new V1CounterImporter(destination.connection());
            V1CounterImporter.ImportResult first = importer.importFrom(sourceUrl, "", "");
            V1CounterImporter.ImportResult second = importer.importFrom(sourceUrl, "", "");

            assertEquals(9, first.countersImported());
            assertEquals(0, first.counterDuplicates());
            assertEquals(2, first.goalsImported());
            assertEquals(5, first.skipped());
            assertEquals(0, second.countersImported());
            assertEquals(9, second.counterDuplicates());
            assertEquals(0, second.goalsImported());
            assertEquals(2, second.goalDuplicates());
            assertEquals(5, second.skipped());
            assertEquals(9, count(destination.connection(), "counters"));
            assertEquals(2, count(destination.connection(), "counter_goals"));
        }
    }

    @Test
    void rollsBackDestinationWhenSourceImportFails() throws Exception {
        String sourceUrl = sourceDatabase("missing_goals", false);
        try (Connection source = DriverManager.getConnection(sourceUrl);
             Statement sql = source.createStatement()) {
            sql.executeUpdate("INSERT INTO counters VALUES ('g1','c1','members','voice')");
        }

        try (SqliteStore destination = new SqliteStore(temporaryDirectory.resolve("rollback.db"))) {
            destination.connection().setAutoCommit(true);
            assertThrows(SQLException.class,
                    () -> new V1CounterImporter(destination.connection()).importFrom(sourceUrl, "", ""));
            assertEquals(0, count(destination.connection(), "counters"));
            assertTrue(destination.connection().getAutoCommit(), "original transaction mode must be restored");
        }
    }

    private static String sourceDatabase(String name, boolean includeGoals) throws Exception {
        String url = "jdbc:h2:mem:" + name + ";DB_CLOSE_DELAY=-1";
        try (Connection connection = DriverManager.getConnection(url);
             Statement sql = connection.createStatement()) {
            sql.execute("CREATE TABLE counters ("
                    + "guild_id VARCHAR(255), channel_id VARCHAR(255), type VARCHAR(255), channel_kind VARCHAR(255))");
            if (includeGoals) {
                sql.execute("CREATE TABLE counter_goals (guild_id VARCHAR(255), type VARCHAR(255), target INT)");
            }
        }
        return url;
    }

    private static int count(Connection connection, String table) throws Exception {
        try (Statement sql = connection.createStatement();
             ResultSet rows = sql.executeQuery("SELECT COUNT(*) FROM " + table)) {
            return rows.getInt(1);
        }
    }
}
