package io.github.pextiosdev.dominion.paper;

import net.kyori.adventure.text.Component;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;

/** Fails closed: without its data DOMINION cannot protect anything, so nobody gets in. */
final class LockdownListener implements Listener {
    private final Component reason;

    LockdownListener(Component reason) {
        this.reason = reason;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPreLogin(AsyncPlayerPreLoginEvent event) {
        event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER, reason);
    }
}
