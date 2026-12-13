package io.github.pextiosdev.dominion.core.event;

import io.github.pextiosdev.dominion.api.DomainEvent;
import io.github.pextiosdev.dominion.api.EventBus;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Synchronous bus. A failing handler is logged and does not stop the others. */
public final class SimpleEventBus implements EventBus {
    private record Subscription<E extends DomainEvent>(Class<E> type, Consumer<? super E> handler) {
        void offer(DomainEvent event) {
            if (type.isInstance(event)) {
                handler.accept(type.cast(event));
            }
        }
    }

    private final List<Subscription<?>> subscriptions = new CopyOnWriteArrayList<>();
    private final Logger logger;

    public SimpleEventBus(Logger logger) {
        this.logger = logger;
    }

    @Override
    public <E extends DomainEvent> void subscribe(Class<E> type, Consumer<? super E> handler) {
        subscriptions.add(new Subscription<>(type, handler));
    }

    @Override
    public void publish(DomainEvent event) {
        for (Subscription<?> subscription : subscriptions) {
            try {
                subscription.offer(event);
            } catch (RuntimeException failure) {
                logger.log(Level.SEVERE, "Event handler failed for " + event.getClass().getSimpleName(), failure);
            }
        }
    }
}
