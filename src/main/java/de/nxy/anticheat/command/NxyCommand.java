package de.nxy.anticheat.command;

import de.nxy.anticheat.NxyAnticheatPlugin;
import de.nxy.anticheat.core.CheckType;
import de.nxy.anticheat.core.Confidence;
import de.nxy.anticheat.data.PlayerData;
import java.util.List;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

/** /nxyac <reload|vl|check|fakebase|alerts|version> */
public final class NxyCommand implements TabExecutor {

    private static final List<String> SUBCOMMANDS = List.of("reload", "vl", "check", "fakebase", "alerts", "version");

    private final NxyAnticheatPlugin plugin;

    public NxyCommand(NxyAnticheatPlugin plugin) {
        this.plugin = plugin;
    }

    private static boolean admin(CommandSender sender) {
        return sender.isOp() || sender.hasPermission("nxyanticheat.admin")
                || sender.hasPermission("nxyanticheat.*");
    }

    private static boolean staff(CommandSender sender) {
        return admin(sender) || sender.hasPermission("nxyanticheat.notify");
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String sub = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        boolean allowed = switch (sub) {
            case "alerts", "vl", "version", "" -> staff(sender);
            default -> admin(sender);
        };
        if (!allowed) {
            reply(sender, "Keine Berechtigung.");
            return true;
        }
        switch (sub) {
            case "reload" -> {
                plugin.reloadSettings();
                reply(sender, "Konfiguration neu geladen.");
            }
            case "version" -> reply(sender, "NxyAnticheat " + plugin.getPluginMeta().getVersion());
            case "alerts" -> {
                if (sender instanceof Player player) {
                    reply(sender, plugin.alerts().toggle(player.getUniqueId()) ? "Alerts an." : "Alerts aus.");
                } else {
                    reply(sender, "Nur im Spiel.");
                }
            }
            case "vl" -> target(sender, args, this::showViolations);
            case "check" -> target(sender, args, (from, player) -> {
                plugin.joinChecks().start(player);
                reply(from, "Check für " + player.getName() + " gestartet.");
            });
            case "fakebase" -> target(sender, args, (from, player) -> {
                if (args.length > 2 && args[2].equalsIgnoreCase("remove")) {
                    plugin.fakeBases().remove(player);
                    reply(from, "Fake-Base entfernt.");
                } else if (plugin.fakeBases().spawn(player, true)) {
                    reply(from, "Fake-Base für " + player.getName() + " erzeugt.");
                } else {
                    reply(from, "Keine Fake-Base erzeugt (schon aktiv, deaktiviert oder kein verdeckter Platz).");
                }
            });
            default -> reply(sender, "/" + label + " <" + String.join("|", SUBCOMMANDS) + "> [Spieler]");
        }
        return true;
    }

    private interface TargetAction {
        void run(CommandSender sender, Player target);
    }

    private void target(CommandSender sender, String[] args, TargetAction action) {
        Player player = args.length > 1 ? Bukkit.getPlayerExact(args[1]) : null;
        if (player == null) {
            reply(sender, "Spieler nicht gefunden.");
        } else {
            action.run(sender, player);
        }
    }

    private void showViolations(CommandSender sender, Player player) {
        PlayerData data = plugin.players().get(player.getUniqueId());
        if (data == null) {
            return;
        }
        reply(sender, "VL von " + player.getName() + " (Ping " + player.getPing() + "ms):");
        long now = System.currentTimeMillis();
        boolean any = false;
        for (CheckType type : CheckType.values()) {
            double vl = data.ledger.get(type, plugin.settings().check(type).decayPerSecond(), now);
            if (vl >= 0.1) {
                any = true;
                reply(sender, " " + type.displayName() + ": " + Math.round(vl * 10) / 10.0
                        + " (" + Confidence.of(type, vl).label() + ")");
            }
        }
        if (!any) {
            reply(sender, " keine");
        }
    }

    private static void reply(CommandSender sender, String text) {
        sender.sendMessage(Component.text("[NxyAC] ", NamedTextColor.RED)
                .append(Component.text(text, NamedTextColor.GRAY)));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!staff(sender)) {
            return List.of();
        }
        if (args.length == 1) {
            return SUBCOMMANDS.stream().filter(s -> s.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
        }
        return null; // Bukkit schlägt dann Spielernamen vor.
    }
}
