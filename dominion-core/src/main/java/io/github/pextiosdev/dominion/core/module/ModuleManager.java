package io.github.pextiosdev.dominion.core.module;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Starts modules in dependency order and stops them in reverse order. */
public final class ModuleManager {
    private final Map<String, DominionModule> modules = new LinkedHashMap<>();
    private final List<DominionModule> started = new ArrayList<>();
    private final Logger logger;

    public ModuleManager(Logger logger) {
        this.logger = logger;
    }

    public void register(DominionModule module) {
        if (modules.putIfAbsent(module.name(), module) != null) {
            throw new IllegalStateException("Module registered twice: " + module.name());
        }
    }

    /** If a module fails to start, those already started are stopped and the failure is rethrown. */
    public void startAll() {
        for (DominionModule module : order()) {
            try {
                module.start();
                started.add(module);
            } catch (RuntimeException failure) {
                stopAll();
                throw new IllegalStateException("Module failed to start: " + module.name(), failure);
            }
        }
    }

    public void stopAll() {
        for (DominionModule module : started.reversed()) {
            try {
                module.stop();
            } catch (RuntimeException failure) {
                logger.log(Level.SEVERE, "Module failed to stop: " + module.name(), failure);
            }
        }
        started.clear();
    }

    List<DominionModule> order() {
        Set<String> done = new LinkedHashSet<>();
        for (String name : modules.keySet()) {
            visit(name, new LinkedHashSet<>(), done);
        }
        return done.stream().map(modules::get).toList();
    }

    private void visit(String name, Set<String> path, Set<String> done) {
        if (done.contains(name)) {
            return;
        }
        DominionModule module = modules.get(name);
        if (module == null) {
            throw new IllegalStateException("Missing module: " + name + " (required by " + path + ")");
        }
        if (!path.add(name)) {
            throw new IllegalStateException("Module dependency cycle: " + path + " -> " + name);
        }
        module.dependencies().stream().sorted().forEach(dependency -> visit(dependency, path, done));
        path.remove(name);
        done.add(name);
    }
}
