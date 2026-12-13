package io.github.pextiosdev.dominion.api;

import java.time.Instant;

/** Something that happened in the game. Modules react to events instead of reading each other's tables. */
public interface DomainEvent {
    Instant occurredAt();
}
