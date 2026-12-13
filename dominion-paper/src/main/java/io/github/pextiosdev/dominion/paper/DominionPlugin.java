package io.github.pextiosdev.dominion.paper;

import io.github.pextiosdev.dominion.core.audit.AuditLog;
import io.github.pextiosdev.dominion.core.config.ConfigException;
import io.github.pextiosdev.dominion.core.config.DominionConfig;
import io.github.pextiosdev.dominion.core.event.SimpleEventBus;
import io.github.pextiosdev.dominion.core.module.DominionModule;
import io.github.pextiosdev.dominion.core.module.ModuleManager;
import io.github.pextiosdev.dominion.core.session.SessionService;
import io.github.pextiosdev.dominion.core.task.KeyedExecutor;
import io.github.pextiosdev.dominion.persistence.Database;
import io.github.pextiosdev.dominion.persistence.JdbcAuditLog;
import io.github.pextiosdev.dominion.persistence.JdbcSessionRepository;
import java.io.File;
import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

// Not final: MockBukkit subclasses the plugin to load it in tests.
public class DominionPlugin extends JavaPlugin {
    private static final Duration SHUTDOWN_WAIT = Duration.ofSeconds(15);

    private volatile Settings settings;
    private volatile boolean databaseReachable;
    private boolean ready;
    private ModuleManager modules;
    private KeyedExecutor executor;
    private ScheduledExecutorService scheduler;
    private Database database;
    private SessionService sessions;
    private AuditLog audit;

    @Override
    public void onEnable() {
        saveIfAbsent("config.yml");
        saveIfAbsent("messages.yml");
        DominionCommand command = new DominionCommand(this);
        PluginCommand registered = getCommand("dominion");
        registered.setExecutor(command);
        registered.setTabCompleter(command);
        try {
            start();
            ready = true;
            getLogger().info("DOMINION is ready.");
        } catch (RuntimeException failure) {
            getLogger().log(Level.SEVERE, "DOMINION failed to start. Players are refused until it is fixed.", failure);
            getServer().getPluginManager().registerEvents(new LockdownListener(render("lockdown", Map.of())), this);
        }
    }

    /** Database work here blocks the server thread on purpose: no tick runs before plugins are enabled. */
    private void start() {
        settings = Settings.load(getDataFolder());
        DominionConfig config = settings.config();
        String password = System.getenv(config.database().passwordVariable());
        if (password == null || password.isBlank()) {
            throw new ConfigException(java.util.List.of(
                    "environment variable " + config.database().passwordVariable() + " is not set"));
        }
        executor = new KeyedExecutor(getLogger());
        modules = new ModuleManager(getLogger());
        modules.register(databaseModule(config, password));
        modules.register(sessionModule(config));
        modules.startAll();
    }

    private DominionModule databaseModule(DominionConfig config, String password) {
        return new DominionModule() {
            @Override
            public String name() {
                return "database";
            }

            @Override
            public void start() {
                DominionConfig.Database settings = config.database();
                database = Database.open(settings.jdbcUrl(), settings.user(), password, settings.poolSize());
                int applied = database.migrate();
                getLogger().info("Database ready, migrations applied: " + applied);
                databaseReachable = true;
                audit = new JdbcAuditLog(database.dataSource());
            }

            @Override
            public void stop() {
                database.close();
            }
        };
    }

    private DominionModule sessionModule(DominionConfig config) {
        return new DominionModule() {
            @Override
            public String name() {
                return "sessions";
            }

            @Override
            public Set<String> dependencies() {
                return Set.of("database");
            }

            @Override
            public void start() {
                JdbcSessionRepository repository = new JdbcSessionRepository(database.dataSource());
                int recovered = repository.closeAbandoned();
                if (recovered > 0) {
                    getLogger().warning("Closed " + recovered + " session(s) left open by a previous stop.");
                }
                sessions = new SessionService(repository, new SimpleEventBus(getLogger()), Clock.systemUTC());
                getServer().getPluginManager().registerEvents(new SessionListener(DominionPlugin.this),
                        DominionPlugin.this);
                getServer().getOnlinePlayers()
                        .forEach(player -> playerJoined(player.getUniqueId(), player.getName()));
                long period = config.heartbeat().toSeconds();
                scheduler = Executors.newSingleThreadScheduledExecutor(
                        Thread.ofPlatform().name("dominion-heartbeat").daemon().factory());
                scheduler.scheduleWithFixedDelay(DominionPlugin.this::heartbeat, period, period, TimeUnit.SECONDS);
            }

            @Override
            public void stop() {
                scheduler.shutdownNow();
                sessions.onlinePlayers().forEach(DominionPlugin.this::playerQuit);
                if (!executor.awaitIdle(SHUTDOWN_WAIT)) {
                    getLogger().severe("Some sessions were not saved in time; they will be recovered at next start.");
                }
            }
        };
    }

    @Override
    public void onDisable() {
        ready = false;
        if (modules != null) {
            modules.stopAll();
        }
        if (executor != null) {
            executor.close();
        }
    }

    private void heartbeat() {
        boolean reachable = database.isReachable();
        if (reachable != databaseReachable) {
            databaseReachable = reachable;
            getLogger().warning(reachable ? "Database is back." : "Database unreachable: running degraded.");
        }
        if (reachable) {
            try {
                sessions.heartbeat();
            } catch (RuntimeException failure) {
                getLogger().log(Level.WARNING, "Heartbeat failed", failure);
            }
        }
    }

    void playerJoined(UUID playerId, String name) {
        executor.submit(playerId, () -> sessions.join(playerId, name));
    }

    void playerQuit(UUID playerId) {
        executor.submit(playerId, () -> sessions.quit(playerId));
    }

    void status(CommandSender sender) {
        if (!ready) {
            send(sender, "unavailable", Map.of());
            return;
        }
        send(sender, databaseReachable ? "status-ok" : "status-degraded",
                Map.of("online", String.valueOf(sessions.onlinePlayers().size())));
    }

    /** A rejected file leaves the previous settings in place. */
    void reload(CommandSender sender) {
        try {
            settings = Settings.load(getDataFolder());
        } catch (ConfigException invalid) {
            send(sender, "reload-failed", Map.of("error", String.join("; ", invalid.errors())));
            return;
        }
        send(sender, "reload-done", Map.of());
        if (ready) {
            String actor = sender instanceof Player player ? player.getUniqueId().toString() : "console";
            executor.submit("audit", () -> audit.record(actor, "config.reload", ""));
        }
    }

    void send(CommandSender receiver, String key, Map<String, String> values) {
        receiver.sendMessage(render(key, values));
    }

    private Component render(String key, Map<String, String> values) {
        Settings current = settings;
        if (current == null) {
            return Component.text("DOMINION : service indisponible");
        }
        // Values can contain text typed by someone, so MiniMessage tags in them are escaped.
        Map<String, String> safe = new java.util.HashMap<>();
        values.forEach((name, value) -> safe.put(name, MiniMessage.miniMessage().escapeTags(value)));
        return MiniMessage.miniMessage().deserialize(current.messages().format(key, safe));
    }

    boolean isReady() {
        return ready;
    }

    boolean awaitIdle() {
        return executor.awaitIdle(SHUTDOWN_WAIT);
    }

    private void saveIfAbsent(String resource) {
        if (!new File(getDataFolder(), resource).exists()) {
            saveResource(resource, false);
        }
    }
}
