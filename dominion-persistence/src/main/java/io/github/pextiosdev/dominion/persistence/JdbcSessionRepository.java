package io.github.pextiosdev.dominion.persistence;

import io.github.pextiosdev.dominion.core.session.SessionRepository;
import java.sql.Array;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Collection;
import java.util.UUID;
import javax.sql.DataSource;

public final class JdbcSessionRepository implements SessionRepository {
    /** Closes the selected open sessions and credits their duration in one statement. */
    private static final String CLOSE = """
            with closed as (
                update player_session
                   set ended_at = greatest(%s, started_at)
                 where ended_at is null and %s
             returning player_uuid, ended_at,
                       extract(epoch from (ended_at - started_at))::bigint as seconds
            )
            update player p
               set playtime_seconds = p.playtime_seconds + c.seconds,
                   last_seen = greatest(p.last_seen, c.ended_at)
              from closed c
             where p.uuid = c.player_uuid
            """;

    private final DataSource dataSource;

    public JdbcSessionRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public void open(UUID playerId, String name, UUID sessionId, Instant at) {
        Sql.transaction(dataSource, "open session", connection -> {
            // The upsert locks the player row, so concurrent opens for one player are serialised.
            Sql.update(connection, """
                    insert into player (uuid, last_name, first_seen, last_seen) values (?, ?, ?, ?)
                    on conflict (uuid) do update
                       set last_name = excluded.last_name,
                           last_seen = greatest(player.last_seen, excluded.last_seen)
                    """, playerId, name, at, at);
            Sql.update(connection, CLOSE.formatted("last_heartbeat", "player_uuid = ?"), playerId);
            Sql.update(connection, """
                    insert into player_session (id, player_uuid, started_at, last_heartbeat)
                    values (?, ?, ?, ?)
                    """, sessionId, playerId, at, at);
        });
    }

    @Override
    public void close(UUID sessionId, Instant at) {
        Sql.transaction(dataSource, "close session", connection ->
                Sql.update(connection, CLOSE.formatted("?", "id = ?"), Timestamp.from(at), sessionId));
    }

    @Override
    public void heartbeat(Collection<UUID> sessionIds, Instant at) {
        Sql.transaction(dataSource, "heartbeat", connection -> {
            Array ids = connection.createArrayOf("uuid", sessionIds.toArray());
            try (PreparedStatement statement = connection.prepareStatement(
                    "update player_session set last_heartbeat = ? where ended_at is null and id = any (?)")) {
                statement.setTimestamp(1, Timestamp.from(at));
                statement.setArray(2, ids);
                statement.executeUpdate();
            }
        });
    }

    @Override
    public int closeAbandoned() {
        int[] closed = new int[1];
        Sql.transaction(dataSource, "recover sessions", connection ->
                closed[0] = Sql.update(connection, CLOSE.formatted("last_heartbeat", "true")));
        return closed[0];
    }
}
