package de.nxy.anticheat.core;

import de.nxy.anticheat.NxyAnticheatPlugin;
import de.nxy.anticheat.data.PlayerData;
import java.util.List;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/** Zentrale Stelle für Verstöße: VL, Alerts, Log, Strafen und Fake-Basen-Auslöser. */
public final class ViolationManager {

    public static final String BYPASS_PERMISSION = "nxyac.bypass";

    private final NxyAnticheatPlugin plugin;

    public ViolationManager(NxyAnticheatPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean active(Player player, CheckType type) {
        return plugin.settings().check(type).enabled() && !player.hasPermission(BYPASS_PERMISSION);
    }

    /** Aus Netty-Threads aufrufen; die Verarbeitung läuft auf dem Main-Thread. */
    public void flagAsync(UUID uuid, CheckType type, double amount, String detail) {
        if (!plugin.isEnabled()) {
            return;
        }
        Bukkit.getScheduler().runTask(plugin, () -> {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null) {
                flag(player, type, amount, detail);
            }
        });
    }

    /** @return true, wenn der Verstoß gezählt wurde. */
    public boolean flag(Player player, CheckType type, double amount, String detail) {
        PlayerData data = plugin.players().get(player.getUniqueId());
        if (data == null || !active(player, type)) {
            return false;
        }
        Settings.Check check = plugin.settings().check(type);
        long now = System.currentTimeMillis();
        double vl = data.ledger.add(type, amount, check.decayPerSecond(), now);
        plugin.logs().write("violations.log", player.getName() + " " + player.getUniqueId() + " "
                + type.displayName() + " vl=" + Math.round(vl * 10) / 10.0 + " " + detail);

        if (vl >= check.alertVl()) {
            plugin.alerts().detection(player, data, type, vl, detail);
        }
        if (type != CheckType.FAKEBASE && plugin.settings().fakeBases.automatic()
                && suspicion(data) >= plugin.settings().fakeBases.triggerSuspicion()) {
            plugin.fakeBases().spawn(player, false);
        }
        if (check.punishVl() > 0 && vl >= check.punishVl() && plugin.settings().punishmentsEnabled) {
            data.ledger.reset(type);
            punish(player, type, vl, check.punishCommands());
        }
        return true;
    }

    public boolean setbackEnabled(CheckType type) {
        return plugin.settings().check(type).setback();
    }

    /** Verdachtswert: Summe aller VL ohne Fake-Basen-Reaktionen. */
    public double suspicion(PlayerData data) {
        long now = System.currentTimeMillis();
        double sum = 0;
        for (CheckType type : CheckType.values()) {
            if (type != CheckType.FAKEBASE) {
                sum += data.ledger.get(type, plugin.settings().check(type).decayPerSecond(), now);
            }
        }
        return sum;
    }

    private void punish(Player player, CheckType type, double vl, List<String> commands) {
        String name = player.getName();
        plugin.logs().write("punishments.log", name + " " + type.displayName() + " vl=" + vl + " " + commands);
        plugin.alerts().broadcast("Strafe für " + name + " wegen " + type.displayName());
        // Einen Tick später, damit kein Kick mitten in einem Event passiert.
        Bukkit.getScheduler().runTask(plugin, () -> {
            for (String raw : commands) {
                String command = raw.replace("{player}", name).replace("{check}", type.displayName());
                if (command.startsWith("[kick]")) {
                    player.kick(Component.text(command.substring("[kick]".length()).trim()));
                } else {
                    Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command);
                }
            }
        });
    }
}
