package io.github.pextiosdev.dominion.paper;

import io.github.pextiosdev.dominion.core.config.ConfigException;
import io.github.pextiosdev.dominion.core.config.DominionConfig;
import io.github.pextiosdev.dominion.core.message.MessageCatalog;
import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

/** config.yml and messages.yml, read together so a reload is all or nothing. */
record Settings(DominionConfig config, MessageCatalog messages) {

    static Settings load(File directory) {
        YamlConfiguration config = yaml(new File(directory, "config.yml"));
        YamlConfiguration messages = yaml(new File(directory, "messages.yml"));
        Map<String, String> texts = new HashMap<>();
        for (String key : messages.getKeys(false)) {
            texts.put(key, String.valueOf(messages.get(key)));
        }
        return new Settings(DominionConfig.from(config::get), new MessageCatalog(texts));
    }

    private static YamlConfiguration yaml(File file) {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.load(file);
        } catch (IOException | InvalidConfigurationException failure) {
            throw new ConfigException(List.of(file.getName() + ": " + failure.getMessage()));
        }
        return yaml;
    }
}
