package de.nxy.anticheat.util;

import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

/** Abfragen zur Umgebung. Lädt nie Chunks nach. */
public final class Blocks {

    private Blocks() {
    }

    public static boolean loaded(World world, int x, int z) {
        return world.isChunkLoaded(x >> 4, z >> 4);
    }

    public static String key(Block block) {
        return block.getWorld().getName() + ':' + block.getX() + ',' + block.getY() + ',' + block.getZ();
    }

    /** Ob irgendeine Kollisionsform eines Blocks die Box schneidet. */
    public static boolean collides(World world, BoundingBox box) {
        for (int x = floor(box.getMinX()); x <= floor(box.getMaxX()); x++) {
            for (int z = floor(box.getMinZ()); z <= floor(box.getMaxZ()); z++) {
                if (!loaded(world, x, z)) {
                    return true;
                }
                // Ein Block tiefer, weil Zäune und Mauern 1,5 Blöcke hoch sind.
                for (int y = floor(box.getMinY()) - 1; y <= floor(box.getMaxY()); y++) {
                    Block block = world.getBlockAt(x, y, z);
                    for (BoundingBox shape : block.getCollisionShape().getBoundingBoxes()) {
                        if (shape.clone().shift(x, y, z).overlaps(box)) {
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }

    /** Serverseitige Bodenprüfung, unabhängig davon, was der Client behauptet. */
    public static boolean onGround(Player player, Location at) {
        BoundingBox feet = BoundingBox.of(at.clone().add(0, -0.25, 0), 0.35, 0.3, 0.35);
        if (collides(at.getWorld(), feet)) {
            return true;
        }
        for (Entity entity : player.getNearbyEntities(1.5, 2.5, 1.5)) {
            if (entity.getBoundingBox().overlaps(feet)) {
                return true;
            }
        }
        return false;
    }

    /** Ob in der Nähe des Körpers ein Material vorkommt, das die Prüfung erfüllt. */
    public static boolean near(Location at, double radius, java.util.function.Predicate<Material> test) {
        World world = at.getWorld();
        for (int x = floor(at.getX() - radius); x <= floor(at.getX() + radius); x++) {
            for (int z = floor(at.getZ() - radius); z <= floor(at.getZ() + radius); z++) {
                if (!loaded(world, x, z)) {
                    continue;
                }
                for (int y = floor(at.getY() - 0.6); y <= floor(at.getY() + 2); y++) {
                    if (test.test(world.getBlockAt(x, y, z).getType())) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** Umgebungen, in denen die normale Physik nicht gilt. */
    public static boolean specialMovement(Material type) {
        return type == Material.WATER || type == Material.LAVA || type == Material.BUBBLE_COLUMN
                || type == Material.COBWEB || type == Material.POWDER_SNOW || type == Material.SCAFFOLDING
                || type == Material.SWEET_BERRY_BUSH || type == Material.HONEY_BLOCK
                || type == Material.SEAGRASS || type == Material.TALL_SEAGRASS
                || type == Material.KELP || type == Material.KELP_PLANT
                || Tag.CLIMBABLE.isTagged(type);
    }

    /** Freie Sicht vom Auge zum Punkt; nur voll verdeckende Blöcke zählen als Hindernis. */
    public static boolean visible(Location eye, Vector target, Block ignore) {
        Vector direction = target.clone().subtract(eye.toVector());
        double distance = direction.length();
        if (distance < 0.01) {
            return true;
        }
        direction.normalize();
        Location cursor = eye.clone();
        double remaining = distance;
        for (int i = 0; i < 6 && remaining > 0; i++) {
            var hit = eye.getWorld().rayTraceBlocks(cursor, direction, remaining, FluidCollisionMode.NEVER, true);
            if (hit == null || hit.getHitBlock() == null || hit.getHitBlock().equals(ignore)) {
                return true;
            }
            if (hit.getHitBlock().getType().isOccluding()) {
                return false;
            }
            cursor = hit.getHitPosition().toLocation(eye.getWorld()).add(direction.clone().multiply(0.05));
            remaining = distance - cursor.toVector().distance(eye.toVector());
        }
        return true;
    }

    private static int floor(double value) {
        return (int) Math.floor(value);
    }
}
