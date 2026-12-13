package io.github.pextiosdev.dominion.core.task;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Runs tasks off the server thread. Tasks sharing a key run one after another in submission order;
 * tasks with different keys run in parallel.
 */
public final class KeyedExecutor implements AutoCloseable {
    private final ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor();
    private final ConcurrentHashMap<Object, CompletableFuture<Void>> tails = new ConcurrentHashMap<>();
    private final Logger logger;

    public KeyedExecutor(Logger logger) {
        this.logger = logger;
    }

    public CompletableFuture<Void> submit(Object key, Runnable task) {
        CompletableFuture<Void> next = tails.compute(key, (ignored, tail) -> {
            CompletableFuture<Void> previous = tail == null ? CompletableFuture.completedFuture(null) : tail;
            return previous.thenRunAsync(() -> runSafely(key, task), pool);
        });
        next.whenComplete((result, failure) -> tails.remove(key, next));
        return next;
    }

    /** Waits for every task submitted so far. Returns false on timeout. */
    public boolean awaitIdle(Duration timeout) {
        CompletableFuture<Void> all = CompletableFuture.allOf(tails.values().toArray(CompletableFuture[]::new));
        try {
            all.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
            return true;
        } catch (TimeoutException late) {
            return false;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return false;
        } catch (ExecutionException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    @Override
    public void close() {
        pool.shutdown();
    }

    private void runSafely(Object key, Runnable task) {
        try {
            task.run();
        } catch (RuntimeException failure) {
            logger.log(Level.SEVERE, "Background task failed for key " + key, failure);
        }
    }
}
