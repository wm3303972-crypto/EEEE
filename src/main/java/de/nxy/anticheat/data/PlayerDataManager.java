package de.nxy.anticheat.data;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

public final class PlayerDataManager {

    private final Map<UUID, PlayerData> data = new ConcurrentHashMap<>();

    public PlayerData create(Player player) {
        PlayerData created = new PlayerData(player.getUniqueId());
        created.safeLocation = player.getLocation();
        created.exempt(Bukkit.getCurrentTick(), 100);
        created.packets.timerExemptUntilNanos = System.nanoTime() + 5_000_000_000L;
        data.put(player.getUniqueId(), created);
        return created;
    }

    public PlayerData get(UUID uuid) {
        return uuid == null ? null : data.get(uuid);
    }

    public void remove(UUID uuid) {
        data.remove(uuid);
    }
}
