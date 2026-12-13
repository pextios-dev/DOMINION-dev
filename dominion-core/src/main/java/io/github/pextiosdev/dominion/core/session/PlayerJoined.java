package io.github.pextiosdev.dominion.core.session;

import io.github.pextiosdev.dominion.api.DomainEvent;
import java.time.Instant;
import java.util.UUID;

public record PlayerJoined(UUID playerId, String name, Instant occurredAt) implements DomainEvent {
}
