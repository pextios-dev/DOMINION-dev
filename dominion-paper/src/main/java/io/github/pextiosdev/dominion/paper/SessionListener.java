package io.github.pextiosdev.dominion.paper;

import java.util.Map;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

final class SessionListener implements Listener {
    private final DominionPlugin plugin;

    SessionListener(DominionPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        plugin.send(player, "welcome", Map.of("name", player.getName()));
        plugin.playerJoined(player.getUniqueId(), player.getName());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        plugin.playerQuit(event.getPlayer().getUniqueId());
    }
}
