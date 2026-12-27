package de.nxy.anticheat.check;

import com.destroystokyo.paper.event.player.PlayerElytraBoostEvent;
import io.papermc.paper.event.entity.EntityKnockbackEvent;
import de.nxy.anticheat.NxyAnticheatPlugin;
import de.nxy.anticheat.core.CheckType;
import de.nxy.anticheat.data.PlayerData;
import de.nxy.anticheat.util.Blocks;
import io.papermc.paper.datacomponent.DataComponentTypes;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerRiptideEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerToggleFlightEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

/** Fly, Speed, Jesus, Spider, Phase, NoFall, LongJump, InvalidMovement und Elytra. */
public final class MovementChecks implements Listener {

    private final NxyAnticheatPlugin plugin;

    public MovementChecks(NxyAnticheatPlugin plugin) {
        this.plugin = plugin;
    }

    /** Messwerte einer einzelnen Bewegung. */
    private record Move(Player player, PlayerData data, Location from, Location to,
                        double dy, double horizontal, boolean ground, boolean wasGround, boolean special) {
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        if (event instanceof PlayerTeleportEvent) {
            return;
        }
        Player player = event.getPlayer();
        PlayerData data = plugin.players().get(player.getUniqueId());
        Location from = event.getFrom();
        Location to = event.getTo();
        if (data == null || !from.getWorld().equals(to.getWorld())
                || from.toVector().equals(to.toVector())) {
            return;
        }
        data.hoverTicks = 0;
        // Vor den Ausnahmen: die Velocity-Messung läuft gerade während des Rückstoßes.
        trackKnockbackTravel(data, from, to);
        int tick = Bukkit.getCurrentTick();
        if (exempt(player, data, tick)) {
            data.resetMovement();
            data.safeLocation = to.clone();
            return;
        }

        double dy = to.getY() - from.getY();
        double horizontal = Math.hypot(to.getX() - from.getX(), to.getZ() - from.getZ());
        boolean ground = Blocks.onGround(player, to);
        boolean wasGround = Blocks.onGround(player, from);
        boolean special = Blocks.near(to, 0.35, Blocks::specialMovement)
                || Blocks.near(from, 0.35, Blocks::specialMovement);
        Move move = new Move(player, data, from, to, dy, horizontal, ground, wasGround, special);

        Material below = to.clone().add(0, -0.5, 0).getBlock().getType();
        if (Tag.ICE.isTagged(below)) {
            data.iceUntilTick = tick + 40;
        }
        if (below == Material.SLIME_BLOCK || Tag.BEDS.isTagged(below)) {
            data.bounceUntilTick = tick + 60;
        }

        boolean setback = false;
        if (player.isGliding()) {
            setback = elytra(move, tick);
            data.resetMovement();
        } else {
            data.glideStartY = Double.NaN;
            setback |= invalidMovement(move, tick);
            setback |= phase(move);
            setback |= speed(move, tick);
            setback |= fly(move, tick);
            setback |= jesus(move);
            setback |= spider(move);
            setback |= noFall(move);
            setback |= longJump(move, tick);
        }

        data.lastDeltaY = dy;
        data.airTicks = ground || special ? 0 : data.airTicks + 1;

        if (setback && data.safeLocation != null && data.safeLocation.getWorld().equals(to.getWorld())) {
            Location back = data.safeLocation.clone();
            back.setYaw(to.getYaw());
            back.setPitch(to.getPitch());
            event.setTo(back);
            data.resetMovement();
        } else if (ground && !setback) {
            data.safeLocation = to.clone();
        }
    }

    /** Schweben ohne Bewegungspakete wird hier pro Tick erkannt. */
    public void tick(Player player, PlayerData data) {
        if (!plugin.violations().active(player, CheckType.FLY)
                || exempt(player, data, Bukkit.getCurrentTick()) || player.isGliding()) {
            data.hoverTicks = 0;
            return;
        }
        Location at = player.getLocation();
        if (Math.abs(at.getY() - data.lastHoverY) > 0.01 || Blocks.onGround(player, at)
                || Blocks.near(at, 0.35, Blocks::specialMovement)) {
            data.hoverTicks = 0;
            data.lastHoverY = at.getY();
            return;
        }
        if (++data.hoverTicks >= plugin.settings().check(CheckType.FLY).option("hover-ticks", 40)) {
            data.hoverTicks = 0;
            plugin.violations().flag(player, CheckType.FLY, 2, "schwebt in der Luft");
            if (plugin.violations().setbackEnabled(CheckType.FLY) && data.safeLocation != null) {
                player.teleport(data.safeLocation);
            }
        }
    }

    private boolean exempt(Player player, PlayerData data, int tick) {
        GameMode mode = player.getGameMode();
        return tick < data.exemptUntilTick
                || mode == GameMode.CREATIVE || mode == GameMode.SPECTATOR
                || player.getAllowFlight() || player.isFlying()
                || player.isInsideVehicle() || player.isDead() || player.isSleeping()
                || player.isRiptiding() || player.getPing() > 800
                || player.hasPotionEffect(PotionEffectType.LEVITATION);
    }

    private boolean report(Move move, CheckType type, double threshold, String detail) {
        if (!move.data.buffer(type).fail(threshold)) {
            return false;
        }
        return plugin.violations().flag(move.player, type, 1, detail)
                && plugin.violations().setbackEnabled(type);
    }

    private boolean fly(Move move, int tick) {
        PlayerData data = move.data;
        if (move.ground || move.special || tick < data.bounceUntilTick
                || move.player.hasPotionEffect(PotionEffectType.SLOW_FALLING)) {
            data.buffer(CheckType.FLY).pass(0.25);
            return false;
        }
        // Freier Fall folgt v' = (v - 0.08) * 0.98.
        double expected = (data.lastDeltaY - 0.08) * 0.98;
        if (data.airTicks > 8 && move.dy > expected + 0.08 && move.dy > -0.6) {
            return report(move, CheckType.FLY, 5, "dy=" + round(move.dy) + " erwartet=" + round(expected));
        }
        data.buffer(CheckType.FLY).pass(0.1);
        return false;
    }

    private boolean speed(Move move, int tick) {
        Player player = move.player;
        PlayerData data = move.data;
        if (move.special || player.hasPotionEffect(PotionEffectType.DOLPHINS_GRACE)) {
            data.speedSamples.clear();
            return false;
        }
        data.speedSamples.addLast(move.horizontal);
        if (data.speedSamples.size() < 20) {
            return false;
        }
        double average = data.speedSamples.stream().mapToDouble(Double::doubleValue).average().orElse(0);
        data.speedSamples.removeFirst();
        double limit = plugin.settings().check(CheckType.SPEED).option("max-blocks-per-tick", 0.42)
                * speedFactor(player);
        if (tick < data.iceUntilTick) {
            limit *= 2.3;
        }
        if (move.to.clone().add(0, 2.1, 0).getBlock().getType().isSolid()) {
            limit *= 1.7; // Springen unter niedriger Decke ist schneller.
        }
        if (average > limit) {
            data.speedSamples.clear();
            return report(move, CheckType.SPEED, 2, "avg=" + round(average) + " max=" + round(limit));
        }
        data.buffer(CheckType.SPEED).pass(0.02);
        return false;
    }

    private double speedFactor(Player player) {
        AttributeInstance attribute = player.getAttribute(Attribute.MOVEMENT_SPEED);
        double value = attribute == null ? 0.1 : attribute.getValue();
        return Math.max(1, value / 0.13);
    }

    private boolean jesus(Move move) {
        Block below = move.to.clone().add(0, -0.1, 0).getBlock();
        Block body = move.to.getBlock();
        boolean onSurface = below.getType() == Material.WATER && body.getType().isAir()
                && Math.abs(move.dy) < 0.12 && move.horizontal > 0.08 && !move.ground;
        boolean frostWalker = Blocks.near(move.to, 1, type -> type == Material.FROSTED_ICE
                || type == Material.LILY_PAD);
        if (onSurface && !frostWalker) {
            return report(move, CheckType.JESUS, 8, "läuft auf Wasser");
        }
        move.data.buffer(CheckType.JESUS).pass(0.5);
        return false;
    }

    private boolean spider(Move move) {
        if (move.special || move.ground || move.dy <= 0.05 || move.data.airTicks < 8) {
            move.data.buffer(CheckType.SPIDER).pass(0.3);
            return false;
        }
        Block block = move.to.getBlock();
        for (BlockFace face : new BlockFace[] {BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST}) {
            if (block.getRelative(face).getType().isSolid()) {
                return report(move, CheckType.SPIDER, 4, "klettert an Wand, dy=" + round(move.dy));
            }
        }
        return false;
    }

    private boolean phase(Move move) {
        Vector start = move.from.toVector().add(new Vector(0, 0.9, 0));
        Vector direction = move.to.toVector().add(new Vector(0, 0.9, 0)).subtract(start);
        double distance = direction.length();
        // Wer schon in einem Block steckt (Sand, gesetzter Block), darf sich befreien.
        if (distance < 0.05 || distance > 10
                || move.from.clone().add(0, 0.9, 0).getBlock().getType().isOccluding()) {
            return false;
        }
        var hit = move.from.getWorld().rayTraceBlocks(start.toLocation(move.from.getWorld()),
                direction.normalize(), distance);
        if (hit != null && hit.getHitBlock() != null && hit.getHitBlock().getType().isOccluding()) {
            return report(move, CheckType.PHASE, 1, "durch " + hit.getHitBlock().getType());
        }
        return false;
    }

    private boolean noFall(Move move) {
        if (move.ground || move.special || move.dy >= -0.5 || !move.data.packets.onGround) {
            move.data.buffer(CheckType.NOFALL).pass(0.1);
            return false;
        }
        return report(move, CheckType.NOFALL, 3, "meldet Boden in der Luft, dy=" + round(move.dy));
    }

    private boolean longJump(Move move, int tick) {
        PlayerData data = move.data;
        if (move.special || tick < data.iceUntilTick || tick < data.bounceUntilTick) {
            data.takeoff = null;
            return false;
        }
        if (!move.ground) {
            if (move.wasGround && data.takeoff == null) {
                data.takeoff = move.from.clone();
                data.takeoffTainted = false;
            }
            return false;
        }
        Location takeoff = data.takeoff;
        data.takeoff = null;
        if (takeoff == null || data.takeoffTainted || !takeoff.getWorld().equals(move.to.getWorld())
                || takeoff.getY() - move.to.getY() > 0.6) {
            return false;
        }
        double length = Math.hypot(move.to.getX() - takeoff.getX(), move.to.getZ() - takeoff.getZ());
        double limit = plugin.settings().check(CheckType.LONGJUMP).option("max-distance", 6.0)
                * speedFactor(move.player);
        return length > limit && report(move, CheckType.LONGJUMP, 1, "Sprungweite " + round(length));
    }

    private boolean invalidMovement(Move move, int tick) {
        if (!Double.isFinite(move.dy) || !Double.isFinite(move.horizontal) || move.horizontal > 10) {
            return report(move, CheckType.INVALIDMOVEMENT, 1, "unmögliche Strecke");
        }
        if (move.special || tick < move.data.bounceUntilTick) {
            return false;
        }
        AttributeInstance step = move.player.getAttribute(Attribute.STEP_HEIGHT);
        double stepHeight = step == null ? 0.6 : step.getValue();
        if (move.wasGround && move.ground && move.dy > Math.max(stepHeight, 0.6) + 0.65) {
            return report(move, CheckType.INVALIDMOVEMENT, 1, "Stufe " + round(move.dy));
        }
        PotionEffect boost = move.player.getPotionEffect(PotionEffectType.JUMP_BOOST);
        AttributeInstance jump = move.player.getAttribute(Attribute.JUMP_STRENGTH);
        double maxRise = (jump == null ? 0.42 : jump.getValue())
                + (boost == null ? 0 : 0.1 * (boost.getAmplifier() + 1));
        if (move.wasGround && !move.ground && move.dy > Math.max(maxRise, stepHeight) + 0.2) {
            return report(move, CheckType.INVALIDMOVEMENT, 2, "Sprunghöhe " + round(move.dy));
        }
        move.data.buffer(CheckType.INVALIDMOVEMENT).pass(0.02);
        return false;
    }

    private boolean elytra(Move move, int tick) {
        PlayerData data = move.data;
        if (!hasGlider(move.player)) {
            return report(move, CheckType.ELYTRA, 2, "gleitet ohne Elytra");
        }
        boolean boosted = tick - data.lastBoostTick < 120;
        if (boosted || Double.isNaN(data.glideStartY)) {
            data.glideStartY = move.to.getY();
        }
        double maxSpeed = plugin.settings().check(CheckType.ELYTRA).option("max-blocks-per-tick", 3.8);
        if (!boosted && move.horizontal > maxSpeed) {
            return report(move, CheckType.ELYTRA, 3, "Tempo " + round(move.horizontal));
        }
        // Ohne Feuerwerk kann man nicht weit über die Starthöhe steigen.
        if (!boosted && move.to.getY() - data.glideStartY > 20) {
            data.glideStartY = move.to.getY();
            return report(move, CheckType.ELYTRA, 1, "steigt ohne Antrieb");
        }
        data.buffer(CheckType.ELYTRA).pass(0.05);
        return false;
    }

    private boolean hasGlider(Player player) {
        EntityEquipment equipment = player.getEquipment();
        for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.CHEST, EquipmentSlot.HEAD,
                EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack item = equipment.getItem(slot);
            if (!item.getType().isAir() && item.hasData(DataComponentTypes.GLIDER)) {
                return true;
            }
        }
        return false;
    }

    private void trackKnockbackTravel(PlayerData data, Location from, Location to) {
        if (data.velocityExpected > 0) {
            data.velocityTravelled += (to.getX() - from.getX()) * data.velocityDirX
                    + (to.getZ() - from.getZ()) * data.velocityDirZ;
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        PlayerData data = plugin.players().get(event.getPlayer().getUniqueId());
        if (data != null) {
            data.exempt(Bukkit.getCurrentTick(), 40);
            data.safeLocation = event.getTo().clone();
            data.packets.timerExemptUntilNanos = System.nanoTime() + 1_500_000_000L;
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onKnockback(EntityKnockbackEvent event) {
        if (event.getEntity() instanceof Player player) {
            exempt(player, (int) Math.min(80, 15 + event.getKnockback().length() * 20));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onWindCharge(ProjectileHitEvent event) {
        String type = event.getEntityType().name();
        if (type.contains("WIND_CHARGE")) {
            event.getEntity().getLocation().getNearbyPlayers(5).forEach(player -> exempt(player, 80));
        }
    }

    @EventHandler
    public void onRiptide(PlayerRiptideEvent event) {
        exempt(event.getPlayer(), 80);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onToggleFlight(PlayerToggleFlightEvent event) {
        exempt(event.getPlayer(), 40);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBoost(PlayerElytraBoostEvent event) {
        PlayerData data = plugin.players().get(event.getPlayer().getUniqueId());
        if (data != null) {
            data.lastBoostTick = Bukkit.getCurrentTick();
        }
    }

    private void exempt(Player player, int ticks) {
        PlayerData data = plugin.players().get(player.getUniqueId());
        if (data != null) {
            data.exempt(Bukkit.getCurrentTick(), ticks);
        }
    }

    private static double round(double value) {
        return Math.round(value * 100) / 100.0;
    }
}
