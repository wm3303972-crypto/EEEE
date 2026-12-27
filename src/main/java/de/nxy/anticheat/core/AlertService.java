package de.nxy.anticheat.core;

import de.nxy.anticheat.NxyAnticheatPlugin;
import de.nxy.anticheat.data.PlayerData;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/** Schickt Meldungen an Staff. LuckPerms-Rechte greifen automatisch über hasPermission. */
public final class AlertService {

    private final NxyAnticheatPlugin plugin;
    private final Set<UUID> muted = new HashSet<>();

    public AlertService(NxyAnticheatPlugin plugin) {
        this.plugin = plugin;
    }

    /** @return true, wenn Alerts jetzt eingeschaltet sind. */
    public boolean toggle(UUID uuid) {
        if (muted.remove(uuid)) {
            return true;
        }
        muted.add(uuid);
        return false;
    }

    public static boolean isStaff(Player player) {
        return player.isOp()
                || player.hasPermission("nxyanticheat.notify")
                || player.hasPermission("nxyanticheat.admin")
                || player.hasPermission("nxyanticheat.*");
    }

    public void detection(Player suspect, PlayerData data, CheckType type, double vl, String detail) {
        long now = System.currentTimeMillis();
        Long last = data.lastAlertMillis.get(type);
        if (last != null && now - last < plugin.settings().alertCooldownMillis) {
            return;
        }
        data.lastAlertMillis.put(type, now);
        Component message = line("Player: ", suspect.getName())
                .appendNewline().append(line("Detection: ", type.displayName()))
                .appendNewline().append(line("VL: ", String.valueOf(Math.round(vl))))
                .appendNewline().append(line("Confidence: ", Confidence.of(type, vl).label()))
                .appendNewline().append(line("Ping: ", suspect.getPing() + "ms"))
                .appendNewline().append(line("Info: ", detail));
        send(message);
    }

    public void broadcast(String text) {
        send(prefix().append(Component.text(text, NamedTextColor.YELLOW)));
    }

    private static Component prefix() {
        return Component.text("[NxyAC] ", NamedTextColor.RED);
    }

    private static Component line(String label, String value) {
        return prefix().append(Component.text(label, NamedTextColor.GRAY))
                .append(Component.text(value, NamedTextColor.WHITE));
    }

    private void send(Component message) {
        // Ein Durchlauf über alle Spieler: niemand bekommt eine Meldung doppelt.
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (isStaff(player) && !muted.contains(player.getUniqueId())) {
                player.sendMessage(message);
            }
        }
        if (plugin.settings().alertConsole) {
            Bukkit.getConsoleSender().sendMessage(message);
        }
    }
}
