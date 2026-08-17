package com.bluefoxhost.services.db;

import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SqliteCounterRepositoriesTest {
    @Test
    void storesCountersGoalsAndClaimableJobs() throws Exception {
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite::memory:")) {
            CounterRepository counters = new CounterRepository(connection);
            CounterUpdateQueueRepository queue = new CounterUpdateQueueRepository(connection);
            counters.createTable();
            queue.createTable();

            counters.insert("guild", "members", "channel", "voice");
            counters.upsertGoal("guild", "members", 100);
            counters.upsertGoal("guild", "members", 200);
            queue.upsertJob("channel", "guild", "Members: 42", 1, 0, 10, 10);
            queue.upsertJob("channel", "guild", "Members: 43", 10, 0, 5, 20);

            assertEquals(1, counters.findByGuildId("guild").size());
            assertEquals(Map.of("members", 200), counters.findGoals("guild"));
            assertEquals(1, queue.pendingCount());
            assertEquals(1, queue.claimReadyJobs("worker", 20, 100, 10).size());
            assertTrue(queue.processingCount() >= 1);
        }
    }

    @Test
    void counterRepositorySupportsCompleteCrudAndDefaultsChannelKind() throws Exception {
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite::memory:")) {
            CounterRepository repository = new CounterRepository(connection);
            repository.createTable();
            repository.createTable();
            repository.insert("g1", "members", "c1", null);
            repository.insert("g1", "roles", "c2", "text");
            repository.insert("g2", "boosts", "c3", "stage");

            assertEquals("voice", repository.findByChannelId("c1").getChannelKind());
            assertEquals("roles", repository.findByChannelId("c2").getType());
            assertEquals(2, repository.findByGuildId("g1").size());
            assertEquals(3, repository.findAll().size());
            assertNull(repository.findByChannelId("missing"));

            repository.delete("g1", "c1");
            assertNull(repository.findByChannelId("c1"));
            assertEquals(1, repository.findByGuildId("g1").size());

            repository.upsertGoal("g1", "members", 100);
            repository.upsertGoal("g1", "boosts", 5);
            repository.upsertGoal("g1", "members", 200);
            assertEquals(200, repository.findGoal("g1", "members"));
            assertEquals(Map.of("members", 200, "boosts", 5), repository.findGoals("g1"));
            repository.deleteGoal("g1", "members");
            assertNull(repository.findGoal("g1", "members"));
        }
    }

    @Test
    void queueOrdersClaimsDeduplicatesAndCompletesJobs() throws Exception {
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite::memory:")) {
            CounterUpdateQueueRepository queue = new CounterUpdateQueueRepository(connection);
            queue.createTable();
            queue.upsertJob("later", "g", "Later", 1, 2, 200, 1);
            queue.upsertJob("low", "g", "Low", 1, 0, 100, 1);
            queue.upsertJob("high", "g", "High", 10, 0, 100, 1);
            queue.upsertJob("later", "g", "Sooner", 20, 1, 50, 2);

            assertEquals(3, queue.pendingCount());
            assertEquals(50L, queue.oldestPendingNextAttemptAt());
            assertEquals(0, queue.readyCount(49));
            assertEquals(3, queue.readyCount(200));

            var jobs = queue.claimReadyJobs("worker", 100, 150, 2);
            assertEquals(2, jobs.size());
            assertEquals("later", jobs.get(0).getChannelId());
            assertEquals("Sooner", jobs.get(0).getDesiredName());
            assertEquals(20, jobs.get(0).getPriority());
            assertEquals(1, jobs.get(0).getAttempts());
            assertEquals("high", jobs.get(1).getChannelId());
            assertEquals(2, queue.processingCount());
            assertEquals(1, queue.pendingCount());

            queue.markCompleted(jobs.get(0).getId());
            queue.requeue(jobs.get(1).getId(), 3, 300, "rate limited", 200);
            assertEquals(0, queue.processingCount());
            assertEquals(2, queue.pendingCount());
            assertEquals("rate limited", value(connection,
                    "SELECT last_error FROM counter_update_jobs WHERE channel_id = 'high'"));

            queue.deleteByChannel("low");
            queue.deleteById(jobs.get(1).getId());
            assertEquals(0, queue.pendingCount());
            assertNull(queue.oldestPendingNextAttemptAt());
        }
    }

    @Test
    void queueRecoversExpiredClaimsButLeavesLiveClaimsAlone() throws Exception {
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite::memory:")) {
            CounterUpdateQueueRepository queue = new CounterUpdateQueueRepository(connection);
            queue.createTable();
            queue.upsertJob("expired", "g", "Expired", 1, 0, 0, 0);
            queue.upsertJob("live", "g", "Live", 1, 0, 0, 0);
            queue.claimReadyJobs("worker", 10, 100, 10);
            try (PreparedStatement update = connection.prepareStatement(
                    "UPDATE counter_update_jobs SET lock_until = ? WHERE channel_id = ?")) {
                update.setLong(1, 5);
                update.setString(2, "expired");
                update.executeUpdate();
            }

            queue.pruneStaleClaims(10);

            assertEquals(1, queue.pendingCount());
            assertEquals(1, queue.processingCount());
            assertEquals(1, queue.claimReadyJobs("new-worker", 10, 50, 10).size());
        }
    }

    private static String value(Connection connection, String sql) throws Exception {
        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet rows = statement.executeQuery()) {
            return rows.next() ? rows.getString(1) : null;
        }
    }
}
