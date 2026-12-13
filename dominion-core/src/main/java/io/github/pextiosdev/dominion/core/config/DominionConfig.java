package io.github.pextiosdev.dominion.core.config;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/** Validated settings. Every problem is reported at once, with the key that caused it. */
public record DominionConfig(Database database, Duration heartbeat) {

    public record Database(String host, int port, String name, String user, String passwordVariable, int poolSize) {
        public String jdbcUrl() {
            return "jdbc:postgresql://" + host + ":" + port + "/" + name;
        }
    }

    public static DominionConfig from(Function<String, Object> source) {
        List<String> errors = new ArrayList<>();
        Database database = new Database(
                text(source, "database.host", "[A-Za-z0-9.\\-]+", errors),
                number(source, "database.port", 1, 65535, errors),
                text(source, "database.name", "[A-Za-z0-9_\\-]+", errors),
                text(source, "database.user", "[A-Za-z0-9_\\-]+", errors),
                text(source, "database.password-env", "[A-Z_][A-Z0-9_]*", errors),
                number(source, "database.pool-size", 1, 50, errors));
        int heartbeat = number(source, "sessions.heartbeat-seconds", 10, 300, errors);
        if (!errors.isEmpty()) {
            throw new ConfigException(errors);
        }
        return new DominionConfig(database, Duration.ofSeconds(heartbeat));
    }

    private static String text(Function<String, Object> source, String key, String pattern, List<String> errors) {
        if (source.apply(key) instanceof String value && value.matches(pattern)) {
            return value;
        }
        errors.add(key + " is missing or has forbidden characters");
        return "";
    }

    private static int number(Function<String, Object> source, String key, int min, int max, List<String> errors) {
        if (source.apply(key) instanceof Integer value && value >= min && value <= max) {
            return value;
        }
        errors.add(key + " must be a whole number between " + min + " and " + max);
        return min;
    }
}
