package io.github.pextiosdev.dominion.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.pextiosdev.dominion.core.config.ConfigException;
import io.github.pextiosdev.dominion.core.config.DominionConfig;
import io.github.pextiosdev.dominion.core.event.SimpleEventBus;
import io.github.pextiosdev.dominion.core.message.MessageCatalog;
import io.github.pextiosdev.dominion.core.module.DominionModule;
import io.github.pextiosdev.dominion.core.module.ModuleManager;
import io.github.pextiosdev.dominion.core.session.PlayerJoined;
import io.github.pextiosdev.dominion.core.session.SessionRepository;
import io.github.pextiosdev.dominion.core.session.SessionService;
import io.github.pextiosdev.dominion.core.task.KeyedExecutor;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Logger;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class CoreTest {
    private static final Logger LOG = Logger.getLogger("test");

    private static DominionModule module(String name, Set<String> needs, List<String> trace, boolean fails) {
        return new DominionModule() {
            @Override public String name() { return name; }
            @Override public Set<String> dependencies() { return needs; }
            @Override public void start() {
                if (fails) {
                    throw new IllegalStateException("boom");
                }
                trace.add("start " + name);
            }
            @Override public void stop() { trace.add("stop " + name); }
        };
    }

    @Test
    void modulesStartInDependencyOrderAndStopInReverse() {
        List<String> trace = new ArrayList<>();
        ModuleManager manager = new ModuleManager(LOG);
        manager.register(module("b", Set.of("a"), trace, false));
        manager.register(module("a", Set.of(), trace, false));
        manager.startAll();
        manager.stopAll();
        assertEquals(List.of("start a", "start b", "stop b", "stop a"), trace);
    }

    @Test
    void failedStartRollsBack() {
        List<String> trace = new ArrayList<>();
        ModuleManager manager = new ModuleManager(LOG);
        manager.register(module("a", Set.of(), trace, false));
        manager.register(module("b", Set.of("a"), trace, true));
        assertThrows(IllegalStateException.class, manager::startAll);
        assertEquals(List.of("start a", "stop a"), trace);
    }

    @Test
    void cyclesAndMissingModulesAreRefused() {
        ModuleManager cycle = new ModuleManager(LOG);
        cycle.register(module("a", Set.of("b"), new ArrayList<>(), false));
        cycle.register(module("b", Set.of("a"), new ArrayList<>(), false));
        assertThrows(IllegalStateException.class, cycle::startAll);
        ModuleManager missing = new ModuleManager(LOG);
        missing.register(module("a", Set.of("ghost"), new ArrayList<>(), false));
        assertThrows(IllegalStateException.class, missing::startAll);
    }

    @Test
    void tasksWithTheSameKeyRunInOrderEvenAfterAFailure() {
        List<Integer> seen = Collections.synchronizedList(new ArrayList<>());
        try (KeyedExecutor executor = new KeyedExecutor(Logger.getAnonymousLogger())) {
            executor.submit("k", () -> {
                throw new IllegalStateException("expected by this test");
            });
            IntStream.range(0, 200).forEach(i -> executor.submit("k", () -> seen.add(i)));
            assertTrue(executor.awaitIdle(Duration.ofSeconds(5)));
        }
        assertEquals(IntStream.range(0, 200).boxed().toList(), seen);
    }

    @Test
    void invalidConfigurationReportsEveryBadKey() {
        Map<String, Object> values = new HashMap<>(Map.of(
                "database.host", "localhost", "database.port", 70000, "database.name", "dominion",
                "database.user", "dominion", "database.password-env", "DOMINION_DB_PASSWORD",
                "database.pool-size", 5));
        ConfigException failure = assertThrows(ConfigException.class, () -> DominionConfig.from(values::get));
        assertEquals(2, failure.errors().size());
        values.put("database.port", 5432);
        values.put("sessions.heartbeat-seconds", 60);
        assertEquals("jdbc:postgresql://localhost:5432/dominion", DominionConfig.from(values::get).database().jdbcUrl());
    }

    @Test
    void messagesReplacePlaceholders() {
        MessageCatalog catalog = new MessageCatalog(Map.of("hello", "Salut {name}"));
        assertEquals("Salut Ada", catalog.format("hello", Map.of("name", "Ada")));
        assertEquals("<missing:x>", catalog.format("x", Map.of()));
    }

    @Test
    void sessionIsClosedOnceAndJoinPublishesAnEvent() {
        List<String> calls = new ArrayList<>();
        SessionRepository repository = new SessionRepository() {
            @Override public void open(UUID p, String n, UUID s, Instant at) { calls.add("open"); }
            @Override public void close(UUID s, Instant at) { calls.add("close"); }
            @Override public void heartbeat(Collection<UUID> ids, Instant at) { calls.add("beat"); }
            @Override public int closeAbandoned() { return 0; }
        };
        SimpleEventBus bus = new SimpleEventBus(LOG);
        bus.subscribe(PlayerJoined.class, event -> calls.add("event " + event.name()));
        SessionService sessions = new SessionService(repository, bus, Clock.systemUTC());
        UUID player = UUID.randomUUID();
        sessions.join(player, "Ada");
        sessions.heartbeat();
        sessions.quit(player);
        sessions.quit(player);
        sessions.heartbeat();
        assertEquals(List.of("open", "event Ada", "beat", "close"), calls);
    }
}
