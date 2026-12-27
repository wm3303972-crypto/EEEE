package de.nxy.anticheat.check;

import de.nxy.anticheat.NxyAnticheatPlugin;
import de.nxy.anticheat.core.CheckType;
import de.nxy.anticheat.data.PacketState;
import de.nxy.anticheat.data.PlayerData;
import de.nxy.anticheat.util.ClickAnalyzer;
import de.nxy.anticheat.util.Geometry;
import de.nxy.anticheat.util.TimerBalance;
import java.util.UUID;
import org.bukkit.GameMode;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryType;

/**
 * PacketSpam, AbnormalPacketRate, InvalidPackets, BadPackets, Timer und AutoClicker laufen im
 * Netty-Thread; InvalidInteractions auf dem Main-Thread.
 */
public final class PacketChecks {

    private final NxyAnticheatPlugin plugin;

    public PacketChecks(NxyAnticheatPlugin plugin) {
        this.plugin = plugin;
    }

    private boolean enabled(PacketState state, CheckType type) {
        return !state.bypass && plugin.settings().check(type).enabled();
    }

    /** @return true, wenn das Paket verworfen werden soll. */
    public boolean rate(UUID uuid, PacketState state) {
        long now = System.nanoTime() / 1_000_000;
        boolean cancel = false;

        int burst = state.burst.hit(now);
        if (enabled(state, CheckType.PACKETSPAM)) {
            var check = plugin.settings().check(CheckType.PACKETSPAM);
            double limit = check.option("max-per-second", 600);
            if (burst > limit && now - state.lastSpamFlag > 1000) {
                state.lastSpamFlag = now;
                plugin.violations().flagAsync(uuid, CheckType.PACKETSPAM, 2, burst + " Pakete/s");
            }
            cancel = check.setback() && burst > limit * 2;
        }

        int sustained = state.sustained.hit(now);
        if (enabled(state, CheckType.ABNORMALPACKETRATE)) {
            double perSecond = sustained / 10.0;
            double limit = plugin.settings().check(CheckType.ABNORMALPACKETRATE).option("max-average", 220);
            if (perSecond > limit && now - state.lastRateFlag > 10_000) {
                state.lastRateFlag = now;
                plugin.violations().flagAsync(uuid, CheckType.ABNORMALPACKETRATE, 2,
                        "Schnitt " + Math.round(perSecond) + " Pakete/s über 10s");
            }
        }
        return cancel;
    }

    /** @return true, wenn das Paket verworfen werden soll. */
    public boolean invalid(UUID uuid, PacketState state, boolean isInvalid, String detail) {
        if (!isInvalid || !enabled(state, CheckType.INVALIDPACKETS)) {
            return false;
        }
        plugin.violations().flagAsync(uuid, CheckType.INVALIDPACKETS, 3, detail);
        return true;
    }

    /** @return true, wenn das Paket verworfen werden soll. */
    public boolean bad(UUID uuid, PacketState state, boolean isBad, String detail) {
        if (!isBad || !enabled(state, CheckType.BADPACKETS)) {
            return false;
        }
        plugin.violations().flagAsync(uuid, CheckType.BADPACKETS, 3, detail);
        return true;
    }

    public void timer(UUID uuid, PacketState state, TimerBalance timer) {
        long now = System.nanoTime();
        if (!enabled(state, CheckType.TIMER) || !state.normalTickRate || now < state.timerExemptUntilNanos) {
            timer.reset();
            return;
        }
        double balance = timer.packet(now);
        if (balance > plugin.settings().check(CheckType.TIMER).option("max-balance-millis", 500)) {
            timer.reset();
            plugin.violations().flagAsync(uuid, CheckType.TIMER, 2,
                    Math.round(balance) + "ms Vorsprung");
        }
    }

    public void swing(UUID uuid, PacketState state) {
        long now = System.nanoTime();
        state.lastSwingNanos = now;
        // Beim Abbauen und Benutzen schwingt der Arm automatisch.
        if (state.digging || now - state.lastUseNanos < 150_000_000L || !enabled(state, CheckType.AUTOCLICKER)) {
            return;
        }
        ClickAnalyzer.Result result = state.clicks.click(now / 1_000_000);
        if (result == null) {
            return;
        }
        var check = plugin.settings().check(CheckType.AUTOCLICKER);
        boolean tooFast = result.cps() > check.option("max-cps", 22);
        boolean tooRegular = result.cps() > 8 && result.deviationMillis() < check.option("min-deviation-millis", 6);
        if (tooFast || tooRegular) {
            plugin.violations().flagAsync(uuid, CheckType.AUTOCLICKER, tooFast ? 2 : 1,
                    Math.round(result.cps()) + " CPS, Streuung " + Math.round(result.deviationMillis()) + "ms");
        }
    }

    /** Client meldet "ich fliege", obwohl der Server es nicht erlaubt. */
    public void illegalFlight(Player player) {
        if (!player.getAllowFlight() && player.getGameMode() != GameMode.SPECTATOR) {
            plugin.violations().flag(player, CheckType.BADPACKETS, 1, "Flugmodus ohne Erlaubnis");
        }
    }

    /** @param block angeklickter Block oder null bei Angriffen auf Entities */
    public void interaction(Player player, PlayerData data, Block block) {
        String problem = null;
        if (player.isDead()) {
            problem = "Interaktion während tot";
        } else if (block != null && player.getGameMode() == GameMode.SURVIVAL) {
            AttributeInstance range = player.getAttribute(Attribute.BLOCK_INTERACTION_RANGE);
            var eye = player.getEyeLocation();
            double distance = Geometry.distanceToBox(eye.getX(), eye.getY(), eye.getZ(), block.getX(),
                    block.getY(), block.getZ(), block.getX() + 1, block.getY() + 1, block.getZ() + 1);
            if (distance > (range == null ? 4.5 : range.getValue()) + 3) {
                problem = "Block in " + Math.round(distance) + " m Entfernung";
            }
        }
        if (problem == null) {
            InventoryType open = player.getOpenInventory().getTopInventory().getType();
            if (open != InventoryType.CRAFTING && open != InventoryType.CREATIVE) {
                problem = "Interaktion bei offenem Inventar";
            }
        }
        if (problem == null) {
            data.buffer(CheckType.INVALIDINTERACTIONS).pass(0.1);
        } else if (data.buffer(CheckType.INVALIDINTERACTIONS).fail(3)) {
            plugin.violations().flag(player, CheckType.INVALIDINTERACTIONS, 1, problem);
        }
    }
}
