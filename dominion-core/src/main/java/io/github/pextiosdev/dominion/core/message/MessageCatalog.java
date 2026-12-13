package io.github.pextiosdev.dominion.core.message;

import java.util.Map;

/** Player-facing texts, loaded from messages.yml. Placeholders are written {name}. */
public final class MessageCatalog {
    private final Map<String, String> messages;

    public MessageCatalog(Map<String, String> messages) {
        this.messages = Map.copyOf(messages);
    }

    public String format(String key, Map<String, String> values) {
        String text = messages.getOrDefault(key, "<missing:" + key + ">");
        for (Map.Entry<String, String> value : values.entrySet()) {
            text = text.replace("{" + value.getKey() + "}", value.getValue());
        }
        return text;
    }
}
