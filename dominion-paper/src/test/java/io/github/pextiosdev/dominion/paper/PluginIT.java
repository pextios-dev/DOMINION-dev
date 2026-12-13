package io.github.pextiosdev.dominion.paper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

/** Loads the plugin on a simulated server with a real PostgreSQL. */
class PluginIT {
    private ServerMock server;
    private DominionPlugin plugin;

    @BeforeEach
    void start() {
        if (System.getenv("CI") == null) {
            assumeTrue(System.getenv("DOMINION_DB_PASSWORD") != null, "DOMINION_DB_PASSWORD not set");
        }
        server = MockBukkit.mock();
        plugin = MockBukkit.load(DominionPlugin.class);
    }

    @AfterEach
    void stop() {
        if (server != null) {
            MockBukkit.unmock();
        }
    }

    private static long count(String sql, PlayerMock player) throws SQLException {
        try (Connection connection = DriverManager.getConnection("jdbc:postgresql://localhost:5432/dominion",
                     "dominion", System.getenv("DOMINION_DB_PASSWORD"));
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, player.getUniqueId());
            try (ResultSet result = statement.executeQuery()) {
                result.next();
                return result.getLong(1);
            }
        }
    }

    @Test
    void joinAndQuitArePersisted() throws SQLException {
        assertTrue(plugin.isReady());
        String open = "select count(*) from player_session where player_uuid = ? and ended_at is null";
        PlayerMock player = server.addPlayer();
        assertTrue(plugin.awaitIdle());
        assertEquals(1, count(open, player));
        player.disconnect();
        assertTrue(plugin.awaitIdle());
        assertEquals(0, count(open, player));
    }

    @Test
    void stoppingTheServerClosesOpenSessions() throws SQLException {
        PlayerMock player = server.addPlayer();
        assertTrue(plugin.awaitIdle());
        server.getPluginManager().disablePlugin(plugin);
        assertEquals(0, count(
                "select count(*) from player_session where player_uuid = ? and ended_at is null", player));
    }
}
