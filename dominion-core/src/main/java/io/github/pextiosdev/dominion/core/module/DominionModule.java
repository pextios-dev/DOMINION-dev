package io.github.pextiosdev.dominion.core.module;

import java.util.Set;

public interface DominionModule {
    String name();

    default Set<String> dependencies() {
        return Set.of();
    }

    void start();

    default void stop() {
    }
}
