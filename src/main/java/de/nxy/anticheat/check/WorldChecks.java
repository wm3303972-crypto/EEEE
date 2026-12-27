package de.nxy.anticheat.check;

import de.nxy.anticheat.NxyAnticheatPlugin;
import de.nxy.anticheat.core.CheckType;
import de.nxy.anticheat.data.PlayerData;
import de.nxy.anticheat.util.Blocks;
import de.nxy.anticheat.util.Geometry;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

/** Nuker, Scaffold, FastBreak, FastPlace und ChestStealer. */
public final class WorldChecks implements Listener {

    private final NxyAnticheatPlugin plugin;

    public WorldChecks(NxyAnticheatPlugin plugin) {
        this.plugin = plugin;
    }

    /** Vom Paket-Listener beim Abbaubeginn aufgerufen (Main-Thread). */
    public void digStart(Player player, PlayerData data, Block block) {
        if (player.getGameMode() != GameMode.SURVIVAL) {
            return;
        }
        double angle = angleTo(player, block);
        if (angle > 100 && player.getEyeLocation().distance(block.getLocation().add(0.5, 0.5, 0.5)) > 1.6) {
            if (data.buffer(CheckType.NUKER).fail(4)) {
                plugin.violations().flag(player, CheckType.NUKER, 1, "Abbau hinter dem Blickfeld");
            }
        } else {
            data.buffer(CheckType.NUKER).pass(0.2);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        PlayerData data = plugin.players().get(player.getUniqueId());
        if (data == null || player.getGameMode() != GameMode.SURVIVAL) {
            return;
        }
        Block block = event.getBlock();
        Long start = data.packets.digStarts.remove(block.getX() + "," + block.getY() + "," + block.getZ());
        if (start == null) {
            return; // z. B. von einem Vein-Miner-Plugin abgebaut
        }
        float speed = block.getBreakSpeed(player);
        if (speed >= 1 || speed <= 0) {
            return;
        }
        double expectedMillis = Math.ceil(1 / speed) * 50;
        double elapsedMillis = (System.nanoTime() - start) / 1_000_000.0;
        var check = plugin.settings().check(CheckType.FASTBREAK);
        if (elapsedMillis < expectedMillis * check.option("min-ratio", 0.7) - 150) {
            if (data.buffer(CheckType.FASTBREAK).fail(3)) {
                plugin.violations().flag(player, CheckType.FASTBREAK, 1,
                        Math.round(elapsedMillis) + "ms statt " + Math.round(expectedMillis) + "ms");
                if (check.setback()) {
                    event.setCancelled(true);
                }
            }
        } else {
            data.buffer(CheckType.FASTBREAK).pass(0.25);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        Player player = event.getPlayer();
        PlayerData data = plugin.players().get(player.getUniqueId());
        if (data == null) {
            return;
        }
        Block block = event.getBlockPlaced();
        PlayerData.remember(data.placedBlocks, Blocks.key(block));
        if (player.getGameMode() != GameMode.SURVIVAL) {
            return;
        }
        int count = data.placeRate.hit(System.currentTimeMillis());
        if (count > plugin.settings().check(CheckType.FASTPLACE).option("max-per-second", 16)) {
            if (data.buffer(CheckType.FASTPLACE).fail(3)
                    && plugin.violations().flag(player, CheckType.FASTPLACE, 1, count + " Blöcke/s")
                    && plugin.violations().setbackEnabled(CheckType.FASTPLACE)) {
                event.setCancelled(true);
            }
        } else {
            data.buffer(CheckType.FASTPLACE).pass(0.1);
        }
        scaffold(event, player, data, block);
    }

    private void scaffold(BlockPlaceEvent event, Player player, PlayerData data, Block block) {
        Location at = player.getLocation();
        boolean underFeet = block.getY() < at.getY()
                && Math.hypot(block.getX() + 0.5 - at.getX(), block.getZ() + 0.5 - at.getZ()) < 1.8;
        if (!underFeet || horizontalSpeed(data) < 0.15) {
            return;
        }
        double angle = angleTo(player, event.getBlockAgainst());
        if (angle > plugin.settings().check(CheckType.SCAFFOLD).option("max-angle", 70)) {
            if (data.buffer(CheckType.SCAFFOLD).fail(4)
                    && plugin.violations().flag(player, CheckType.SCAFFOLD, 1,
                            "platziert ohne hinzusehen (" + Math.round(angle) + "°)")
                    && plugin.violations().setbackEnabled(CheckType.SCAFFOLD)) {
                event.setCancelled(true);
            }
        } else {
            data.buffer(CheckType.SCAFFOLD).pass(0.5);
        }
    }

    /** Durchschnittliches Tempo der letzten fünf Ticks. */
    private static double horizontalSpeed(PlayerData data) {
        BoundingBox newest = null;
        BoundingBox older = null;
        int index = 0;
        for (BoundingBox box : data.positionHistory()) {
            if (index == 0) {
                newest = box;
            }
            older = box;
            if (index++ == 5) {
                break;
            }
        }
        if (newest == null || index < 2) {
            return 0;
        }
        return Math.hypot(newest.getCenterX() - older.getCenterX(), newest.getCenterZ() - older.getCenterZ())
                / (index - 1);
    }

    private static double angleTo(Player player, Block block) {
        Location eye = player.getEyeLocation();
        Vector view = eye.getDirection();
        Vector to = block.getLocation().add(0.5, 0.5, 0.5).toVector().subtract(eye.toVector());
        return Geometry.angle(view.getX(), view.getY(), view.getZ(), to.getX(), to.getY(), to.getZ());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onChestClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player) || !event.isShiftClick()
                || event.getClick() == ClickType.DOUBLE_CLICK) {
            return;
        }
        InventoryType type = event.getView().getTopInventory().getType();
        ItemStack item = event.getCurrentItem();
        PlayerData data = plugin.players().get(player.getUniqueId());
        if (data == null || item == null || item.getType().isAir()
                || type == InventoryType.CRAFTING || type == InventoryType.WORKBENCH
                || event.getClickedInventory() != event.getView().getTopInventory()) {
            return;
        }
        long now = System.currentTimeMillis();
        long interval = now - data.lastChestClickMillis;
        boolean sameItem = item.getType() == data.lastChestItem;
        data.lastChestClickMillis = now;
        data.lastChestItem = item.getType();
        var check = plugin.settings().check(CheckType.CHESTSTEALER);
        if (interval >= check.option("min-interval-millis", 70)) {
            data.fastChestClicks = 0;
        } else if (!sameItem && ++data.fastChestClicks >= check.option("fast-clicks", 6)) {
            // Gleiche Items in Folge zählen nicht: Shift-Doppelklick verschiebt sie alle auf einmal.
            data.fastChestClicks = 0;
            if (plugin.violations().flag(player, CheckType.CHESTSTEALER, 2, "leert Container zu schnell")
                    && check.setback()) {
                event.setCancelled(true);
            }
        }
    }
}
