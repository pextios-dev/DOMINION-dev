package io.github.pextiosdev.dominion.core.audit;

/** Append-only record of sensitive actions. */
public interface AuditLog {
    void record(String actor, String action, String details);
}
