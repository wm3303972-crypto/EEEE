package de.nxy.anticheat.join;

import de.nxy.anticheat.NxyAnticheatPlugin;
import de.nxy.anticheat.data.PlayerData;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/**
 * Beobachtungsphase nach dem Join. Es wird nur serverseitiges Verhalten ausgewertet;
 * Dateien oder installierte Mods des Clients kann ein Server nicht lesen.
 */
public final class JoinCheckService {

    private record Stage(String console, String player) {
    }

    private static final List<Stage> STAGES = List.of(
            new Stage("Checking player...", "NxyAnticheat wird initialisiert"),
            new Stage("Movement analysis...", "Movement wird überprüft"),
            new Stage("Packet analysis...", "Packet-Verhalten wird überprüft"),
            new Stage("Client behavior analysis...", "Client-Verhalten wird analysiert"));

    private final NxyAnticheatPlugin plugin;

    public JoinCheckService(NxyAnticheatPlugin plugin) {
        this.plugin = plugin;
    }

    public void start(Player player) {
        if (!plugin.settings().joinCheckEnabled) {
            return;
        }
        PlayerData session = plugin.players().get(player.getUniqueId());
        for (int i = 0; i < STAGES.size(); i++) {
            Stage stage = STAGES.get(i);
            later(player, session, 20L + i * 30L, () -> {
                console(player, stage.console());
                show(player, stage.player());
            });
        }
        long end = plugin.settings().joinObservationSeconds * 20L;
        later(player, session, end, () -> finish(player, session));
    }

    private void later(Player player, PlayerData session, long delay, Runnable action) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            // Nach Verlassen oder erneutem Join gehört die Aufgabe zu einer alten Sitzung.
            if (player.isOnline() && plugin.players().get(player.getUniqueId()) == session) {
                action.run();
            }
        }, delay);
    }

    private void finish(Player player, PlayerData session) {
        show(player, "Auffälligkeiten werden ausgewertet");
        double suspicion = plugin.violations().suspicion(session);
        String brand = player.getClientBrandName();
        console(player, "Check completed. Verdachtswert=" + Math.round(suspicion * 10) / 10.0
                + " Client-Brand=" + (brand == null ? "unbekannt" : brand) + " (vom Client gemeldet)");
        if (suspicion >= 1) {
            plugin.alerts().broadcast("Join-Check " + player.getName() + ": auffällig (Verdachtswert "
                    + Math.round(suspicion) + ")");
        }
        show(player, "Überprüfung abgeschlossen");
    }

    private void console(Player player, String text) {
        Bukkit.getConsoleSender().sendMessage(Component.text("[NxyAC] " + text + " (" + player.getName() + ")"));
    }

    private void show(Player player, String text) {
        if (plugin.settings().joinShowToPlayer) {
            player.sendActionBar(Component.text("NxyAC » " + text, NamedTextColor.GRAY));
        }
    }
}
