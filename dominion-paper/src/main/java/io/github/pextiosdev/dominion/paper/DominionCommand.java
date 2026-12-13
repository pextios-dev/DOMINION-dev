package io.github.pextiosdev.dominion.paper;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;

final class DominionCommand implements TabExecutor {
    private static final List<String> SUBCOMMANDS = List.of("version", "status", "reload");

    private final DominionPlugin plugin;

    DominionCommand(DominionPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String sub = args.length == 0 ? "version" : args[0].toLowerCase(Locale.ROOT);
        if (!SUBCOMMANDS.contains(sub)) {
            return false;
        }
        if (!sender.hasPermission("dominion.command." + sub)) {
            plugin.send(sender, "no-permission", Map.of());
            return true;
        }
        switch (sub) {
            case "version" -> plugin.send(sender, "version",
                    Map.of("version", plugin.getPluginMeta().getVersion()));
            case "status" -> plugin.status(sender);
            default -> plugin.reload(sender);
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (args.length != 1) {
            return List.of();
        }
        return SUBCOMMANDS.stream()
                .filter(sub -> sub.startsWith(args[0].toLowerCase(Locale.ROOT)))
                .filter(sub -> sender.hasPermission("dominion.command." + sub))
                .toList();
    }
}
