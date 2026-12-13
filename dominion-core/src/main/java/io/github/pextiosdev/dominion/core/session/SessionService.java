package io.github.pextiosdev.dominion.core.session;

import io.github.pextiosdev.dominion.api.EventBus;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class SessionService {
    private final SessionRepository repository;
    private final EventBus events;
    private final Clock clock;
    private final Map<UUID, UUID> openSessions = new ConcurrentHashMap<>();

    public SessionService(SessionRepository repository, EventBus events, Clock clock) {
        this.repository = repository;
        this.events = events;
        this.clock = clock;
    }

    public void join(UUID playerId, String name) {
        UUID sessionId = UUID.randomUUID();
        Instant now = clock.instant();
        repository.open(playerId, name, sessionId, now);
        openSessions.put(playerId, sessionId);
        events.publish(new PlayerJoined(playerId, name, now));
    }

    public void quit(UUID playerId) {
        UUID sessionId = openSessions.remove(playerId);
        if (sessionId != null) {
            repository.close(sessionId, clock.instant());
        }
    }

    public void heartbeat() {
        List<UUID> ids = List.copyOf(openSessions.values());
        if (!ids.isEmpty()) {
            repository.heartbeat(ids, clock.instant());
        }
    }

    public List<UUID> onlinePlayers() {
        return List.copyOf(openSessions.keySet());
    }
}
