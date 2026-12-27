package de.nxy.anticheat.listener;

import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.player.DiggingAction;
import com.github.retrooper.packetevents.protocol.world.BlockFace;
import com.github.retrooper.packetevents.util.Vector3f;
import com.github.retrooper.packetevents.util.Vector3i;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientHeldItemChange;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientInteractEntity;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerAbilities;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerBlockPlacement;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerDigging;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerFlying;
import de.nxy.anticheat.NxyAnticheatPlugin;
import de.nxy.anticheat.check.FreecamCheck;
import de.nxy.anticheat.check.PacketChecks;
import de.nxy.anticheat.check.WorldChecks;
import de.nxy.anticheat.core.CheckType;
import de.nxy.anticheat.data.PacketState;
import de.nxy.anticheat.data.PlayerData;
import de.nxy.anticheat.util.Blocks;
import java.util.UUID;
import java.util.function.BiConsumer;
import org.bukkit.Bukkit;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

/** Liest eingehende Pakete (Netty-Thread) und verteilt sie an die Checks. */
public final class PacketInspector extends PacketListenerAbstract {

    private final NxyAnticheatPlugin plugin;
    private final PacketChecks packets;
    private final FreecamCheck freecam;
    private final WorldChecks world;

    public PacketInspector(NxyAnticheatPlugin plugin, PacketChecks packets, FreecamCheck freecam,
                           WorldChecks world) {
        super(PacketListenerPriority.NORMAL);
        this.plugin = plugin;
        this.packets = packets;
        this.freecam = freecam;
        this.world = world;
    }

    @Override
    public void onPacketReceive(PacketReceiveEvent event) {
        var type = event.getPacketType();
        if (!(type instanceof PacketType.Play.Client)) {
            return;
        }
        UUID uuid = event.getUser().getUUID();
        PlayerData data = plugin.players().get(uuid);
        if (data == null) {
            return;
        }
        PacketState state = data.packets;
        if (packets.rate(uuid, state)) {
            event.setCancelled(true);
            return;
        }

        if (type == PacketType.Play.Client.CLIENT_TICK_END) {
            packets.timer(uuid, state, state.tickTimer);
        } else if (WrapperPlayClientPlayerFlying.isFlying((PacketType.Play.Client) type)) {
            movement(event, uuid, state);
        } else if (type == PacketType.Play.Client.ANIMATION) {
            packets.swing(uuid, state);
        } else if (type == PacketType.Play.Client.PLAYER_DIGGING) {
            digging(event, state);
        } else if (type == PacketType.Play.Client.PLAYER_BLOCK_PLACEMENT) {
            placement(event, uuid, state);
        } else if (type == PacketType.Play.Client.INTERACT_ENTITY) {
            interact(event, uuid, state);
        } else if (type == PacketType.Play.Client.HELD_ITEM_CHANGE) {
            int slot = new WrapperPlayClientHeldItemChange(event).getSlot();
            if (packets.bad(uuid, state, slot < 0 || slot > 8, "Hotbar-Slot " + slot)) {
                event.setCancelled(true);
            }
        } else if (type == PacketType.Play.Client.PLAYER_ABILITIES) {
            if (new WrapperPlayClientPlayerAbilities(event).isFlying()) {
                onMain(uuid, (player, current) -> packets.illegalFlight(player));
            }
        }
    }

    private void movement(PacketReceiveEvent event, UUID uuid, PacketState state) {
        WrapperPlayClientPlayerFlying flying = new WrapperPlayClientPlayerFlying(event);
        state.onGround = flying.isOnGround();
        boolean invalid = false;
        if (flying.hasPositionChanged()) {
            var position = flying.getLocation().getPosition();
            invalid = !Double.isFinite(position.getX()) || !Double.isFinite(position.getY())
                    || !Double.isFinite(position.getZ()) || Math.abs(position.getX()) > 3.2e7
                    || Math.abs(position.getZ()) > 3.2e7;
        }
        if (flying.hasRotationChanged()) {
            float yaw = flying.getLocation().getYaw();
            float pitch = flying.getLocation().getPitch();
            invalid |= !Float.isFinite(yaw) || !Float.isFinite(pitch) || Math.abs(pitch) > 90.01f;
        }
        if (packets.invalid(uuid, state, invalid, "ungültige Position oder Blickrichtung")) {
            event.setCancelled(true);
            return;
        }
        packets.timer(uuid, state, state.timer);
    }

    private void digging(PacketReceiveEvent event, PacketState state) {
        WrapperPlayClientPlayerDigging digging = new WrapperPlayClientPlayerDigging(event);
        DiggingAction action = digging.getAction();
        if (action == DiggingAction.CANCELLED_DIGGING || action == DiggingAction.FINISHED_DIGGING) {
            state.digging = false;
            return;
        }
        if (action == DiggingAction.DROP_ITEM || action == DiggingAction.DROP_ITEM_STACK) {
            state.lastUseNanos = System.nanoTime(); // Wegwerfen schwingt den Arm, ist aber kein Klick.
            return;
        }
        if (action != DiggingAction.START_DIGGING) {
            return;
        }
        state.digging = true;
        Vector3i position = digging.getBlockPosition();
        if (state.digStarts.size() > 64) {
            state.digStarts.clear();
        }
        state.digStarts.put(position.getX() + "," + position.getY() + "," + position.getZ(), System.nanoTime());
        UUID uuid = event.getUser().getUUID();
        int perSecond = state.digRate.hit(System.nanoTime() / 1_000_000);
        if (perSecond > plugin.settings().check(CheckType.NUKER).option("max-per-second", 30)) {
            plugin.violations().flagAsync(uuid, CheckType.NUKER, 1, perSecond + " Abbau-Starts/s");
        }
        BlockFace face = digging.getBlockFace();
        onBlock(uuid, position, (player, data, block) -> {
            packets.interaction(player, data, block);
            world.digStart(player, data, block);
            freecam.analyze(player, data, block, bukkitFace(face));
            plugin.fakeBases().interaction(player, block.getX(), block.getY(), block.getZ(), false);
        });
    }

    private void placement(PacketReceiveEvent event, UUID uuid, PacketState state) {
        WrapperPlayClientPlayerBlockPlacement placement = new WrapperPlayClientPlayerBlockPlacement(event);
        state.lastUseNanos = System.nanoTime();
        state.digging = false;
        BlockFace face = placement.getFace();
        // "Item benutzen" ohne Zielblock wird mit Seite OTHER gemeldet.
        if (face == BlockFace.OTHER) {
            return;
        }
        Vector3f cursor = placement.getCursorPosition();
        boolean invalid = cursor != null && (!inCursorRange(cursor.getX()) || !inCursorRange(cursor.getY())
                || !inCursorRange(cursor.getZ()));
        if (packets.invalid(uuid, state, invalid, "ungültiger Klickpunkt")) {
            event.setCancelled(true);
            return;
        }
        onBlock(uuid, placement.getBlockPosition(), (player, data, block) -> {
            packets.interaction(player, data, block);
            freecam.analyze(player, data, block, bukkitFace(face));
            plugin.fakeBases().interaction(player, block.getX(), block.getY(), block.getZ(), true);
        });
    }

    private void interact(PacketReceiveEvent event, UUID uuid, PacketState state) {
        WrapperPlayClientInteractEntity interact = new WrapperPlayClientInteractEntity(event);
        boolean self = interact.getEntityId() == event.getUser().getEntityId();
        if (packets.bad(uuid, state, self, "Interaktion mit sich selbst")) {
            event.setCancelled(true);
            return;
        }
        if (interact.getAction() == WrapperPlayClientInteractEntity.InteractAction.ATTACK) {
            state.digging = false;
            onMain(uuid, (player, data) -> packets.interaction(player, data, null));
        }
    }

    private static boolean inCursorRange(float value) {
        return Float.isFinite(value) && value >= -1 && value <= 2;
    }

    private static org.bukkit.block.BlockFace bukkitFace(BlockFace face) {
        if (face == null) {
            return null;
        }
        return switch (face) {
            case DOWN -> org.bukkit.block.BlockFace.DOWN;
            case UP -> org.bukkit.block.BlockFace.UP;
            case NORTH -> org.bukkit.block.BlockFace.NORTH;
            case SOUTH -> org.bukkit.block.BlockFace.SOUTH;
            case WEST -> org.bukkit.block.BlockFace.WEST;
            case EAST -> org.bukkit.block.BlockFace.EAST;
            default -> null;
        };
    }

    private interface BlockAction {
        void accept(Player player, PlayerData data, Block block);
    }

    private void onBlock(UUID uuid, Vector3i position, BlockAction action) {
        onMain(uuid, (player, data) -> {
            var w = player.getWorld();
            if (position.getY() >= w.getMinHeight() && position.getY() < w.getMaxHeight()
                    && Blocks.loaded(w, position.getX(), position.getZ())) {
                action.accept(player, data, w.getBlockAt(position.getX(), position.getY(), position.getZ()));
            }
        });
    }

    private void onMain(UUID uuid, BiConsumer<Player, PlayerData> action) {
        if (!plugin.isEnabled()) {
            return;
        }
        Bukkit.getScheduler().runTask(plugin, () -> {
            Player player = Bukkit.getPlayer(uuid);
            PlayerData data = plugin.players().get(uuid);
            if (player != null && data != null) {
                action.accept(player, data);
            }
        });
    }
}
