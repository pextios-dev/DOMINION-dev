package io.github.pextiosdev.dominion.api;

import java.util.function.Consumer;

public interface EventBus {
    <E extends DomainEvent> void subscribe(Class<E> type, Consumer<? super E> handler);

    void publish(DomainEvent event);
}
