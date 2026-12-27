package de.nxy.anticheat.check;

import de.nxy.anticheat.NxyAnticheatPlugin;
import de.nxy.anticheat.core.CheckType;
import de.nxy.anticheat.data.PlayerData;
import de.nxy.anticheat.util.AimAnalyzer;
import de.nxy.anticheat.util.Blocks;
import de.nxy.anticheat.util.Geometry;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerVelocityEvent;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

/** KillAura, Reach, AimAssist, Criticals, MultiAura und Velocity (AutoClicker: PacketChecks). */
public final class CombatChecks implements Listener {

    private final NxyAnticheatPlugin plugin;

    public CombatChecks(NxyAnticheatPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onAttack(EntityDamageByEntityEvent event) {
        // Nur direkte Nahkampftreffer: Sweep, Dornen und Projektile würden sonst falsch auslösen.
        if (event.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK
                || !(event.getDamager() instanceof Player player)
                || !(event.getEntity() instanceof LivingEntity victim)
                || player.getGameMode() == GameMode.CREATIVE) {
            return;
        }
        PlayerData data = plugin.players().get(player.getUniqueId());
        if (data == null) {
            return;
        }
        // Speere (1.21.11) haben eigene Reichweite und treffen mehrere Ziele.
        Material weapon = player.getInventory().getItemInMainHand().getType();
        if (weapon.name().endsWith("_SPEAR")) {
            data.exempt(Bukkit.getCurrentTick(), 30);
            return;
        }
        reach(player, data, victim);
        killAura(player, data, victim);
        multiAura(player, data, victim);
        aimAssist(player, data, victim);
        if (event.isCritical()) {
            criticals(player, data);
        }
    }

    private void reach(Player player, PlayerData data, LivingEntity victim) {
        Location eye = player.getEyeLocation();
        double best = distance(eye, victim.getBoundingBox());
        PlayerData victimData = plugin.players().get(victim.getUniqueId());
        if (victimData != null) {
            // Lag-Ausgleich: der Angreifer sah eine ältere Position des Ziels.
            int ticks = Math.min(20, 3 + player.getPing() / 50);
            int index = 0;
            for (BoundingBox box : victimData.positionHistory()) {
                if (index++ >= ticks) {
                    break;
                }
                best = Math.min(best, distance(eye, box));
            }
        }
        AttributeInstance range = player.getAttribute(Attribute.ENTITY_INTERACTION_RANGE);
        double allowed = (range == null ? 3.0 : range.getValue())
                + plugin.settings().check(CheckType.REACH).option("tolerance", 0.45)
                + (victimData == null ? 0.4 : 0); // Mobs haben keine Positionshistorie.
        if (best > allowed) {
            if (data.buffer(CheckType.REACH).fail(3)) {
                plugin.violations().flag(player, CheckType.REACH, 1, "Distanz " + round(best));
            }
        } else {
            data.buffer(CheckType.REACH).pass(0.2);
        }
    }

    private void killAura(Player player, PlayerData data, LivingEntity victim) {
        Location eye = player.getEyeLocation();
        BoundingBox box = victim.getBoundingBox();
        Vector view = eye.getDirection();
        Vector toCenter = box.getCenter().subtract(eye.toVector());
        double angle = Geometry.angle(view.getX(), view.getY(), view.getZ(),
                toCenter.getX(), toCenter.getY(), toCenter.getZ());
        boolean behind = distance(eye, box) > 1.2
                && angle > plugin.settings().check(CheckType.KILLAURA).option("max-angle", 80);
        boolean throughWall = !Blocks.visible(eye, box.getCenter(), null)
                && !Blocks.visible(eye, new Vector(box.getCenterX(), box.getMaxY() - 0.1, box.getCenterZ()), null)
                && !Blocks.visible(eye, new Vector(box.getCenterX(), box.getMinY() + 0.1, box.getCenterZ()), null);
        if (behind || throughWall) {
            if (data.buffer(CheckType.KILLAURA).fail(3)) {
                plugin.violations().flag(player, CheckType.KILLAURA, 1,
                        behind ? "Winkel " + Math.round(angle) + "°" : "Treffer durch Wand");
            }
        } else {
            data.buffer(CheckType.KILLAURA).pass(0.25);
        }
        // Ein echter Angriff schwingt den Arm; das Paket folgt direkt auf den Treffer.
        long attack = System.nanoTime();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline() && data.packets.lastSwingNanos < attack - 500_000_000L) {
                plugin.violations().flag(player, CheckType.KILLAURA, 1, "Angriff ohne Armschwung");
            }
        }, 10L);
    }

    private void multiAura(Player player, PlayerData data, LivingEntity victim) {
        int tick = Bukkit.getCurrentTick();
        if (data.attackTick != tick) {
            data.attackTick = tick;
            data.attackedThisTick.clear();
        }
        if (data.attackedThisTick.add(victim.getUniqueId()) && data.attackedThisTick.size() == 2) {
            if (data.buffer(CheckType.MULTIAURA).fail(2)) {
                plugin.violations().flag(player, CheckType.MULTIAURA, 2, "mehrere Ziele in einem Tick");
            }
        }
    }

    private void aimAssist(Player player, PlayerData data, LivingEntity victim) {
        Location eye = player.getEyeLocation();
        Vector view = eye.getDirection();
        Vector to = victim.getBoundingBox().getCenter().subtract(eye.toVector());
        // Nur der Fehler um die Hochachse; die Trefferhöhe ist frei wählbar.
        double error = Geometry.angle(view.getX(), 0, view.getZ(), to.getX(), 0, to.getZ());
        double turn = Double.isNaN(data.lastAttackYaw) ? 0
                : Geometry.yawDifference(eye.getYaw(), data.lastAttackYaw);
        data.lastAttackYaw = eye.getYaw();
        data.aimSamples.addLast(new double[] {error, turn});
        while (data.aimSamples.size() > 25) {
            data.aimSamples.removeFirst();
        }
        var check = plugin.settings().check(CheckType.AIMASSIST);
        if (AimAnalyzer.isLockedOn(data.aimSamples, 25,
                check.option("max-mean-error", 1.5), check.option("min-mean-turn", 10))) {
            data.aimSamples.clear();
            plugin.violations().flag(player, CheckType.AIMASSIST, 2, "nahezu perfektes Zielen");
        }
    }

    private void criticals(Player player, PlayerData data) {
        Location at = player.getLocation();
        // Vanilla-Krits gibt es nur im Fallen. Steht der Spieler serverseitig praktisch auf dem Boden
        // und ist kaum gefallen, stammt der Krit von manipulierten Bodenpaketen.
        boolean grounded = Blocks.collides(at.getWorld(),
                BoundingBox.of(at.clone().add(0, -0.03, 0), 0.29, 0.02, 0.29));
        if (grounded && player.getFallDistance() < 0.2f
                && !Blocks.near(at, 0.35, Blocks::specialMovement)) {
            if (data.buffer(CheckType.CRITICALS).fail(3)) {
                plugin.violations().flag(player, CheckType.CRITICALS, 1, "Krit vom Boden aus");
            }
        } else {
            data.buffer(CheckType.CRITICALS).pass(0.5);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onVelocity(PlayerVelocityEvent event) {
        Player player = event.getPlayer();
        PlayerData data = plugin.players().get(player.getUniqueId());
        if (data == null) {
            return;
        }
        Vector velocity = event.getVelocity();
        data.takeoffTainted = true;
        // Bewegungschecks für die Dauer des Rückstoßes aussetzen.
        data.exempt(Bukkit.getCurrentTick(), (int) Math.min(80, 12 + velocity.length() * 20));
        double horizontal = Math.hypot(velocity.getX(), velocity.getZ());
        if (horizontal >= 0.25) {
            data.velocityExpected = horizontal;
            data.velocityDirX = velocity.getX() / horizontal;
            data.velocityDirZ = velocity.getZ() / horizontal;
            data.velocityTravelled = 0;
            data.velocityDeadlineTick = Bukkit.getCurrentTick() + 8 + player.getPing() / 50;
            data.safeLocation = player.getLocation();
        }
    }

    /** Wertet nach dem Rückstoß-Fenster aus, ob sich der Spieler überhaupt bewegt hat. */
    public void tick(Player player, PlayerData data) {
        if (data.velocityExpected <= 0 || Bukkit.getCurrentTick() < data.velocityDeadlineTick) {
            return;
        }
        double expected = data.velocityExpected;
        data.velocityExpected = 0;
        Location at = player.getLocation();
        boolean obstructed = player.isDead() || player.isInsideVehicle() || player.isBlocking()
                || player.isFlying() || player.getPing() > 500
                || Blocks.near(at, 0.35, Blocks::specialMovement)
                || Blocks.collides(at.getWorld(), BoundingBox.of(at.clone().add(0, 1, 0), 0.45, 0.6, 0.45));
        double minimum = expected * plugin.settings().check(CheckType.VELOCITY).option("min-ratio", 0.6);
        // Selbst gegen volle Gegenbewegung kommt man in mehreren Ticks weiter als eine Startgeschwindigkeit.
        if (!obstructed && data.velocityTravelled < minimum) {
            if (data.buffer(CheckType.VELOCITY).fail(3)) {
                plugin.violations().flag(player, CheckType.VELOCITY, 1,
                        "Rückstoß ignoriert (" + round(data.velocityTravelled) + "/" + round(expected) + ")");
            }
        } else {
            data.buffer(CheckType.VELOCITY).pass(1);
        }
    }

    private static double distance(Location eye, BoundingBox box) {
        return Geometry.distanceToBox(eye.getX(), eye.getY(), eye.getZ(), box.getMinX(), box.getMinY(),
                box.getMinZ(), box.getMaxX(), box.getMaxY(), box.getMaxZ());
    }

    private static double round(double value) {
        return Math.round(value * 100) / 100.0;
    }
}
