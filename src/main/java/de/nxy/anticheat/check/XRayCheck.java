package de.nxy.anticheat.check;

import de.nxy.anticheat.NxyAnticheatPlugin;
import de.nxy.anticheat.core.CheckType;
import de.nxy.anticheat.data.PlayerData;
import de.nxy.anticheat.util.Blocks;
import de.nxy.anticheat.util.DigPathAnalyzer;
import java.util.Set;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;

/** XRay: Erzquote und Grabweg-Analyse. Liefert nur Verdachtsmomente, keine Beweise. */
public final class XRayCheck implements Listener {

    private static final Set<Material> VALUABLE = Set.of(Material.DIAMOND_ORE, Material.DEEPSLATE_DIAMOND_ORE,
            Material.EMERALD_ORE, Material.DEEPSLATE_EMERALD_ORE, Material.ANCIENT_DEBRIS);
    private static final BlockFace[] FACES = {BlockFace.UP, BlockFace.DOWN, BlockFace.NORTH,
            BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST};

    private final NxyAnticheatPlugin plugin;

    public XRayCheck(NxyAnticheatPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        PlayerData data = plugin.players().get(player.getUniqueId());
        if (data == null || player.getGameMode() != GameMode.SURVIVAL
                || !plugin.violations().active(player, CheckType.XRAY)) {
            return;
        }
        Block block = event.getBlock();
        String key = Blocks.key(block);
        boolean placed = data.placedBlocks.remove(key);
        PlayerData.remember(data.brokenBlocks, key);
        if (placed) {
            return;
        }
        Material type = block.getType();
        if (Tag.BASE_STONE_OVERWORLD.isTagged(type) || Tag.BASE_STONE_NETHER.isTagged(type)) {
            data.digPath.stone(block.getX(), block.getY(), block.getZ());
        } else if (VALUABLE.contains(type)) {
            ore(player, data, block);
        }
    }

    private void ore(Player player, PlayerData data, Block block) {
        var check = plugin.settings().check(CheckType.XRAY);
        int recent = data.oreRate.hit(System.currentTimeMillis());
        if (recent > check.option("max-ores-per-10-minutes", 40)) {
            plugin.violations().flag(player, CheckType.XRAY, 0.5, recent + " wertvolle Erze in 10 Minuten");
        }
        data.digPath.ore(block.getX(), block.getY(), block.getZ(), !naturallyExposed(data, block));
        DigPathAnalyzer.Report report = data.digPath.report();
        if (report.veins() < check.option("min-veins", 6)) {
            return;
        }
        boolean highRate = report.veinsPer100Stone() >= check.option("veins-per-100-stone", 2.5);
        boolean targeted = report.targetedTurns() >= check.option("targeted-turns", 3);
        if (highRate || targeted) {
            plugin.violations().flag(player, CheckType.XRAY, highRate && targeted ? 4 : 2,
                    report.veins() + " verdeckte Adern, " + report.stone() + " Gestein, "
                            + report.targetedTurns() + " gezielte Abbiegungen");
        }
        data.digPath.reset();
    }

    /** Grenzt die Ader an Luft oder Flüssigkeit, die der Spieler nicht selbst freigelegt hat? */
    private boolean naturallyExposed(PlayerData data, Block block) {
        for (BlockFace face : FACES) {
            Block neighbour = block.getRelative(face);
            Material type = neighbour.getType();
            if ((type.isAir() || type == Material.WATER || type == Material.LAVA)
                    && !data.brokenBlocks.contains(Blocks.key(neighbour))) {
                return true;
            }
        }
        return false;
    }
}
