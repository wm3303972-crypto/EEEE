package de.nxy.anticheat.client;

import de.nxy.anticheat.NxyAnticheatPlugin;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.bukkit.entity.Player;
import org.bukkit.plugin.messaging.PluginMessageListener;

/**
 * Freiwillige Client-Mod-Integration. Eine Mod darf auf dem Kanal {@code nxyac:client} ihre
 * Mod-IDs als UTF-8-Text (durch Komma getrennt) senden. Die Angaben sind nicht fälschungssicher
 * und führen deshalb nie zu Strafen.
 */
public final class ClientHandshake implements PluginMessageListener {

    public static final String CHANNEL = "nxyac:client";
    private static final int MAX_BYTES = 4096;

    private final NxyAnticheatPlugin plugin;

    public ClientHandshake(NxyAnticheatPlugin plugin) {
        this.plugin = plugin;
    }

    public void register() {
        plugin.getServer().getMessenger().registerIncomingPluginChannel(plugin, CHANNEL, this);
    }

    @Override
    public void onPluginMessageReceived(String channel, Player player, byte[] message) {
        if (!CHANNEL.equals(channel) || !plugin.settings().clientIntegration || message.length > MAX_BYTES) {
            return;
        }
        List<String> mods = Arrays.stream(new String(message, StandardCharsets.UTF_8).split(","))
                .map(mod -> mod.trim().toLowerCase(Locale.ROOT))
                .filter(mod -> mod.matches("[a-z0-9_.-]{1,64}"))
                .limit(200)
                .toList();
        plugin.logs().write("client.log", player.getName() + " meldet Mods: " + String.join(", ", mods));
        List<String> flagged = mods.stream()
                .filter(mod -> plugin.settings().flaggedMods.stream().anyMatch(mod::equalsIgnoreCase))
                .toList();
        if (!flagged.isEmpty()) {
            plugin.alerts().broadcast(player.getName() + " meldet selbst: " + String.join(", ", flagged));
        }
    }
}
