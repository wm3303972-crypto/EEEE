package de.nxy.anticheat.check;

import de.nxy.anticheat.NxyAnticheatPlugin;
import de.nxy.anticheat.core.CheckType;
import de.nxy.anticheat.data.PlayerData;
import de.nxy.anticheat.util.Blocks;
import de.nxy.anticheat.util.EvidenceTracker.Signal;
import de.nxy.anticheat.util.Geometry;
import java.util.EnumSet;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

/** Prüft, ob Block-Interaktionen von der tatsächlichen Spielerposition aus möglich waren. */
public final class FreecamCheck {

    private final NxyAnticheatPlugin plugin;

    public FreecamCheck(NxyAnticheatPlugin plugin) {
        this.plugin = plugin;
    }

    /** @param face angeklickte Blockseite oder null */
    public void analyze(Player player, PlayerData data, Block block, BlockFace face) {
        if (player.getGameMode() == GameMode.SPECTATOR || player.isInsideVehicle()
                || block.getType().isAir() || !plugin.violations().active(player, CheckType.FREECAM)) {
            return;
        }
        Location eye = player.getEyeLocation();
        EnumSet<Signal> signals = EnumSet.noneOf(Signal.class);

        double distance = Geometry.distanceToBox(eye.getX(), eye.getY(), eye.getZ(), block.getX(), block.getY(),
                block.getZ(), block.getX() + 1, block.getY() + 1, block.getZ() + 1);
        AttributeInstance range = player.getAttribute(Attribute.BLOCK_INTERACTION_RANGE);
        if (distance > (range == null ? 4.5 : range.getValue()) + 1.0) {
            signals.add(Signal.OUT_OF_REACH);
        }

        boolean unseen = !anySideVisible(eye, block);
        if (unseen) {
            signals.add(Signal.NO_LINE_OF_SIGHT);
        }

        Vector view = eye.getDirection();
        Vector to = block.getLocation().add(0.5, 0.5, 0.5).toVector().subtract(eye.toVector());
        boolean outOfView = distance > 1.5 && Geometry.angle(view.getX(), view.getY(), view.getZ(),
                to.getX(), to.getY(), to.getZ()) > 100;
        if (outOfView) {
            signals.add(Signal.OUT_OF_VIEW);
        }

        if (face != null && !Geometry.faceVisible(eye.getX(), eye.getY(), eye.getZ(), block.getX(), block.getY(),
                block.getZ(), face.getModX(), face.getModY(), face.getModZ())) {
            signals.add(Signal.HIDDEN_FACE);
        }

        if ((unseen || outOfView) && moving(data)) {
            signals.add(Signal.MOVING_WHILE_UNSEEN);
        }

        var check = plugin.settings().check(CheckType.FREECAM);
        if (data.freecam.add(signals, System.currentTimeMillis(),
                (int) check.option("min-interactions", 3), (int) check.option("min-signal-kinds", 2))) {
            plugin.violations().flag(player, CheckType.FREECAM, 2, "Signale zuletzt: " + signals);
        }
    }

    private static boolean anySideVisible(Location eye, Block block) {
        double x = block.getX() + 0.5;
        double y = block.getY() + 0.5;
        double z = block.getZ() + 0.5;
        double[][] points = {{0, 0, 0}, {0.45, 0, 0}, {-0.45, 0, 0}, {0, 0.45, 0},
                {0, -0.45, 0}, {0, 0, 0.45}, {0, 0, -0.45}};
        for (double[] point : points) {
            if (Blocks.visible(eye, new Vector(x + point[0], y + point[1], z + point[2]), block)) {
                return true;
            }
        }
        return false;
    }

    private static boolean moving(PlayerData data) {
        BoundingBox newest = null;
        int index = 0;
        for (BoundingBox box : data.positionHistory()) {
            if (index == 0) {
                newest = box;
            } else if (index == 3) {
                return newest.getCenter().distance(box.getCenter()) > 0.45;
            }
            index++;
        }
        return false;
    }
}
