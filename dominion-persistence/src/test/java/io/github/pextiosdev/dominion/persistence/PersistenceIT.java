package io.github.pextiosdev.dominion.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Runs against a real PostgreSQL. Skipped on a machine without one, never skipped in CI. */
class PersistenceIT {
    private static Database database;
    private static JdbcSessionRepository sessions;

    @BeforeAll
    static void connect() {
        String password = System.getenv("DOMINION_DB_PASSWORD");
        if (System.getenv("CI") == null) {
            assumeTrue(password != null, "DOMINION_DB_PASSWORD not set");
        }
        database = Database.open("jdbc:postgresql://localhost:5432/dominion", "dominion", password, 10);
        database.migrate();
        sessions = new JdbcSessionRepository(database.dataSource());
    }

    @AfterAll
    static void disconnect() {
        if (database != null) {
            database.close();
        }
    }

    private static long query(String sql, UUID player) throws SQLException {
        try (Connection connection = database.dataSource().getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, player);
            try (ResultSet result = statement.executeQuery()) {
                result.next();
                return result.getLong(1);
            }
        }
    }

    private static long playtime(UUID player) throws SQLException {
        return query("select playtime_seconds from player where uuid = ?", player);
    }

    private static long openSessions(UUID player) throws SQLException {
        return query("select count(*) from player_session where player_uuid = ? and ended_at is null", player);
    }

    @Test
    void migratingTwiceAppliesNothing() {
        assertEquals(0, database.migrate());
    }

    @Test
    void closingTwiceCreditsPlayTimeOnce() throws SQLException {
        UUID player = UUID.randomUUID();
        UUID session = UUID.randomUUID();
        Instant start = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        sessions.open(player, "Ada", session, start);
        sessions.close(session, start.plusSeconds(90));
        sessions.close(session, start.plusSeconds(500));
        assertEquals(90, playtime(player));
        assertEquals(0, openSessions(player));
    }

    @Test
    void crashRecoveryCreditsUpToTheLastHeartbeat() throws SQLException {
        UUID player = UUID.randomUUID();
        UUID session = UUID.randomUUID();
        Instant start = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        sessions.open(player, "Bob", session, start);
        sessions.heartbeat(List.of(session), start.plusSeconds(60));
        sessions.closeAbandoned();
        assertEquals(60, playtime(player));
        assertEquals(0, openSessions(player));
    }

    @Test
    void concurrentOpensLeaveExactlyOneOpenSession() throws Exception {
        UUID player = UUID.randomUUID();
        try (var pool = Executors.newFixedThreadPool(10)) {
            var futures = IntStream.range(0, 30)
                    .mapToObj(i -> pool.submit(() -> sessions.open(player, "Eve", UUID.randomUUID(), Instant.now())))
                    .toList();
            for (var future : futures) {
                future.get();
            }
        }
        assertEquals(1, openSessions(player));
    }

    @Test
    void auditLogCannotBeRewritten() throws SQLException {
        new JdbcAuditLog(database.dataSource()).record("console", "test", "'; drop table audit_log; --");
        try (Connection connection = database.dataSource().getConnection();
             Statement statement = connection.createStatement()) {
            assertThrows(SQLException.class, () -> statement.executeUpdate("delete from audit_log"));
            assertThrows(SQLException.class, () -> statement.executeUpdate("update audit_log set actor = 'x'"));
            assertThrows(SQLException.class, () -> statement.execute("truncate audit_log"));
        }
    }
}
