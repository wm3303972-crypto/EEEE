package de.nxy.anticheat.listener;

import de.nxy.anticheat.NxyAnticheatPlugin;
import de.nxy.anticheat.data.PlayerData;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;

public final class ConnectionListener implements Listener {

    private final NxyAnticheatPlugin plugin;

    public ConnectionListener(NxyAnticheatPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent event) {
        plugin.players().create(event.getPlayer());
        plugin.joinChecks().start(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        plugin.fakeBases().forget(event.getPlayer().getUniqueId());
        plugin.players().remove(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        plugin.fakeBases().forget(event.getPlayer().getUniqueId());
        exempt(event.getPlayer(), 60);
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        exempt(event.getPlayer(), 60);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onGameMode(PlayerGameModeChangeEvent event) {
        exempt(event.getPlayer(), 60);
    }

    private void exempt(Player player, int ticks) {
        PlayerData data = plugin.players().get(player.getUniqueId());
        if (data != null) {
            data.exempt(Bukkit.getCurrentTick(), ticks);
            data.safeLocation = player.getLocation();
            data.packets.timerExemptUntilNanos = System.nanoTime() + 3_000_000_000L;
        }
    }
}
