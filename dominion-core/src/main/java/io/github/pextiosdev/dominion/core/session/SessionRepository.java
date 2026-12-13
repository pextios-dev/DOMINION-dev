package io.github.pextiosdev.dominion.core.session;

import java.time.Instant;
import java.util.Collection;
import java.util.UUID;

public interface SessionRepository {
    /** Creates or updates the player and opens a session, closing any session left open for this player. */
    void open(UUID playerId, String name, UUID sessionId, Instant at);

    /** Closes a session and credits play time. Closing twice credits once. */
    void close(UUID sessionId, Instant at);

    void heartbeat(Collection<UUID> sessionIds, Instant at);

    /** Closes sessions left open by a crash, at their last heartbeat. Returns how many. */
    int closeAbandoned();
}
