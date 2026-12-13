package io.github.pextiosdev.dominion.core.config;

import java.util.List;

public final class ConfigException extends RuntimeException {
    private final transient List<String> errors;

    public ConfigException(List<String> errors) {
        super("Invalid configuration: " + String.join("; ", errors));
        this.errors = List.copyOf(errors);
    }

    public List<String> errors() {
        return errors;
    }
}
