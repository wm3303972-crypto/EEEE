package de.nxy.anticheat.fakebase;

import de.nxy.anticheat.NxyAnticheatPlugin;
import de.nxy.anticheat.core.CheckType;
import de.nxy.anticheat.core.Settings;
import de.nxy.anticheat.util.ApproachTracker;
import de.nxy.anticheat.util.Blocks;
import de.nxy.anticheat.util.Geometry;
import io.papermc.paper.event.packet.PlayerChunkLoadEvent;
import io.papermc.paper.math.BlockPosition;
import io.papermc.paper.math.Position;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.BoundingBox;

/**
 * Virtuelle Basen: nur per Blockänderungs-Paket an genau einen Spieler geschickt.
 * Die echte Welt wird nie verändert und nichts wird gespeichert.
 */
public final class FakeBaseManager implements Listener {

    private static final Material[] NATURAL = {Material.STONE, Material.DEEPSLATE, Material.GRANITE,
            Material.DIORITE, Material.ANDESITE, Material.TUFF, Material.DIRT, Material.GRAVEL,
            Material.SANDSTONE, Material.NETHERRACK, Material.BASALT, Material.BLACKSTONE, Material.END_STONE};

    private static final class FakeBase {
        private final World world;
        private final Map<Position, BlockData> blocks;
        private final BoundingBox bounds;
        private final ApproachTracker tracker;
        private final long expiresAt;
        private long lastInteractionLog;

        private FakeBase(World world, Map<Position, BlockData> blocks, BoundingBox bounds,
                         ApproachTracker tracker, long expiresAt) {
            this.world = world;
            this.blocks = blocks;
            this.bounds = bounds;
            this.tracker = tracker;
            this.expiresAt = expiresAt;
        }
    }

    /** Markiert das virtuelle Kisteninventar. */
    private static final class LootHolder implements InventoryHolder {
        private Inventory inventory;

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private final NxyAnticheatPlugin plugin;
    private final Map<UUID, FakeBase> bases = new HashMap<>();
    private final Map<UUID, Long> nextAttempt = new HashMap<>();

    public FakeBaseManager(NxyAnticheatPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean has(Player player) {
        return bases.containsKey(player.getUniqueId());
    }

    /** @param forced true beim Staff-Befehl: Cooldown wird ignoriert. */
    public boolean spawn(Player player, boolean forced) {
        Settings.FakeBases settings = plugin.settings().fakeBases;
        UUID uuid = player.getUniqueId();
        long now = System.currentTimeMillis();
        if (!settings.enabled() || bases.containsKey(uuid) || player.getGameMode() == GameMode.SPECTATOR
                || (!forced && now < nextAttempt.getOrDefault(uuid, 0L))) {
            return false;
        }
        // Auch bei Misserfolg warten, damit die Suche nicht bei jedem Verstoß läuft.
        nextAttempt.put(uuid, now + 30_000);
        Random random = ThreadLocalRandom.current();
        World world = player.getWorld();
        Location at = player.getLocation();
        for (int attempt = 0; attempt < 40; attempt++) {
            FakeBaseLayout.Style style = FakeBaseLayout.Style.values()[random.nextInt(4)];
            Map<FakeBaseLayout.Offset, FakeBaseLayout.Kind> layout = FakeBaseLayout.generate(style, random);
            double angle = random.nextDouble() * Math.PI * 2;
            double distance = settings.minDistance()
                    + random.nextDouble() * Math.max(1, settings.maxDistance() - settings.minDistance());
            int x = (int) Math.floor(at.getX() + Math.cos(angle) * distance);
            int z = (int) Math.floor(at.getZ() + Math.sin(angle) * distance);
            if (!Blocks.loaded(world, x, z)) {
                continue;
            }
            int top = world.getEnvironment() == World.Environment.NETHER
                    ? 115 : world.getHighestBlockYAt(x, z, HeightMap.OCEAN_FLOOR) - 8;
            int y = Math.min(top, at.getBlockY() - random.nextInt(20));
            if (y < world.getMinHeight() + 6 || y > world.getMaxHeight() - 8
                    || !hidden(player, world, layout, x, y, z)) {
                continue;
            }
            create(player, world, layout, x, y, z, now + settings.lifetimeSeconds() * 1000L);
            nextAttempt.put(uuid, now + settings.cooldownSeconds() * 1000L);
            plugin.logs().write("fakebase.log", player.getName() + " Basis " + style + " bei "
                    + world.getName() + " " + x + " " + y + " " + z);
            return true;
        }
        return false;
    }

    /** Jeder Block und seine Nachbarn müssen massives Naturgestein sein, sonst könnte man sie legal sehen. */
    private boolean hidden(Player player, World world, Map<FakeBaseLayout.Offset, FakeBaseLayout.Kind> layout,
                           int x, int y, int z) {
        for (FakeBaseLayout.Offset offset : layout.keySet()) {
            int[][] around = {{0, 0, 0}, {1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
            for (int[] step : around) {
                int bx = x + offset.x() + step[0];
                int bz = z + offset.z() + step[2];
                if (!Blocks.loaded(world, bx, bz) || !player.isChunkSent(world.getChunkAt(bx >> 4, bz >> 4))) {
                    return false;
                }
                if (!natural(world.getBlockAt(bx, y + offset.y() + step[1], bz).getType())) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean natural(Material type) {
        for (Material material : NATURAL) {
            if (material == type) {
                return true;
            }
        }
        return false;
    }

    private void create(Player player, World world, Map<FakeBaseLayout.Offset, FakeBaseLayout.Kind> layout,
                        int x, int y, int z, long expiresAt) {
        Map<Position, BlockData> blocks = new HashMap<>();
        BoundingBox bounds = null;
        for (var entry : layout.entrySet()) {
            int bx = x + entry.getKey().x();
            int by = y + entry.getKey().y();
            int bz = z + entry.getKey().z();
            blocks.put(Position.block(bx, by, bz), material(entry.getValue(), by).createBlockData());
            BoundingBox cell = new BoundingBox(bx, by, bz, bx + 1, by + 1, bz + 1);
            bounds = bounds == null ? cell : bounds.union(cell);
        }
        Location at = player.getLocation();
        ApproachTracker tracker = new ApproachTracker(bounds.getCenterX(), bounds.getCenterY(),
                bounds.getCenterZ(), at.getX(), at.getY(), at.getZ());
        bases.put(player.getUniqueId(), new FakeBase(world, blocks, bounds, tracker, expiresAt));
        player.sendMultiBlockChange(blocks);
    }

    private static Material material(FakeBaseLayout.Kind kind, int y) {
        boolean deep = y < 0;
        return switch (kind) {
            case AIR -> Material.CAVE_AIR;
            case PLANKS -> Material.SPRUCE_PLANKS;
            case CHEST -> Material.CHEST;
            case DIAMOND_BLOCK -> Material.DIAMOND_BLOCK;
            case DIAMOND_ORE -> deep ? Material.DEEPSLATE_DIAMOND_ORE : Material.DIAMOND_ORE;
            case ANCIENT_DEBRIS -> Material.ANCIENT_DEBRIS;
            case GOLD_ORE -> deep ? Material.DEEPSLATE_GOLD_ORE : Material.GOLD_ORE;
            case LANTERN -> Material.LANTERN;
        };
    }

    /** Alle 10 Ticks: Ablauf, Aufdecken und Bewegungsreaktionen. */
    public void tick() {
        long now = System.currentTimeMillis();
        int reveal = plugin.settings().fakeBases.revealDistance();
        Iterator<Map.Entry<UUID, FakeBase>> iterator = bases.entrySet().iterator();
        Map<Player, String> reactions = new HashMap<>();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            Player player = Bukkit.getPlayer(entry.getKey());
            FakeBase base = entry.getValue();
            if (player == null || !player.getWorld().equals(base.world)) {
                iterator.remove();
                continue;
            }
            Location eye = player.getEyeLocation();
            BoundingBox box = base.bounds;
            boolean close = Geometry.distanceToBox(eye.getX(), eye.getY(), eye.getZ(), box.getMinX(),
                    box.getMinY(), box.getMinZ(), box.getMaxX(), box.getMaxY(), box.getMaxZ()) <= reveal;
            if (close || now > base.expiresAt) {
                restore(player, base);
                iterator.remove();
                continue;
            }
            Location at = player.getLocation();
            switch (base.tracker.update(at.getX(), at.getY(), at.getZ())) {
                case APPROACH -> reactions.put(player, "bewegt sich gezielt zur Fake-Base");
                case ROUTE_CHANGE -> reactions.put(player, "ändert Route Richtung Fake-Base");
                default -> {
                }
            }
        }
        // Erst nach der Schleife, weil ein Verstoß selbst wieder Basen anfassen kann.
        reactions.forEach(this::react);
    }

    private void react(Player player, String reaction) {
        plugin.logs().write("fakebase.log", player.getName() + " " + reaction);
        plugin.violations().flag(player, CheckType.FAKEBASE, 1, reaction + " (kein Beweis)");
    }

    /** Vom Paket-Listener aufgerufen: Klick oder Abbauversuch auf eine Blockposition. */
    public void interaction(Player player, int x, int y, int z, boolean rightClick) {
        FakeBase base = bases.get(player.getUniqueId());
        if (base == null || !base.world.equals(player.getWorld())) {
            return;
        }
        BlockPosition position = Position.block(x, y, z);
        BlockData fake = base.blocks.get(position);
        if (fake == null) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now - base.lastInteractionLog > 1000) {
            base.lastInteractionLog = now;
            react(player, "interagiert mit virtuellem " + fake.getMaterial());
        }
        // Der Server schickt nach der Interaktion den echten Block; kurz danach wieder überdecken.
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (bases.get(player.getUniqueId()) == base) {
                player.sendBlockChange(new Location(base.world, x, y, z), fake);
                if (rightClick && fake.getMaterial() == Material.CHEST) {
                    openLoot(player);
                }
            }
        }, 2L);
    }

    private void openLoot(Player player) {
        LootHolder holder = new LootHolder();
        holder.inventory = Bukkit.createInventory(holder, 27, Component.text("Chest"));
        List<Material> loot = List.of(Material.DIAMOND, Material.NETHERITE_INGOT, Material.GOLDEN_APPLE,
                Material.EMERALD, Material.ENCHANTED_GOLDEN_APPLE, Material.IRON_INGOT);
        Random random = ThreadLocalRandom.current();
        for (int i = 0; i < 9; i++) {
            holder.inventory.setItem(random.nextInt(27),
                    new ItemStack(loot.get(random.nextInt(loot.size())), 1 + random.nextInt(12)));
        }
        player.openInventory(holder.inventory);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onLootClick(InventoryClickEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof LootHolder) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onLootDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof LootHolder) {
            event.setCancelled(true);
        }
    }

    /** Wer sich der Basis gräbt, sieht sie verschwinden. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        FakeBase base = bases.get(event.getPlayer().getUniqueId());
        Block block = event.getBlock();
        if (base != null && base.world.equals(block.getWorld())
                && base.bounds.clone().expand(3).contains(block.getX() + 0.5, block.getY() + 0.5,
                        block.getZ() + 0.5)) {
            remove(event.getPlayer());
        }
    }

    @EventHandler
    public void onChunkLoad(PlayerChunkLoadEvent event) {
        Player player = event.getPlayer();
        FakeBase base = bases.get(player.getUniqueId());
        if (base == null || !base.world.equals(event.getWorld())) {
            return;
        }
        int chunkX = event.getChunk().getX();
        int chunkZ = event.getChunk().getZ();
        Map<Position, BlockData> inChunk = new HashMap<>();
        base.blocks.forEach((position, data) -> {
            if (position.blockX() >> 4 == chunkX && position.blockZ() >> 4 == chunkZ) {
                inChunk.put(position, data);
            }
        });
        if (!inChunk.isEmpty()) {
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (bases.get(player.getUniqueId()) == base) {
                    player.sendMultiBlockChange(inChunk);
                }
            });
        }
    }

    public void remove(Player player) {
        FakeBase base = bases.remove(player.getUniqueId());
        if (base != null && base.world.equals(player.getWorld())) {
            restore(player, base);
        }
    }

    public void forget(UUID uuid) {
        bases.remove(uuid);
    }

    public void removeAll() {
        bases.forEach((uuid, base) -> {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null && base.world.equals(player.getWorld())) {
                restore(player, base);
            }
        });
        bases.clear();
    }

    private void restore(Player player, FakeBase base) {
        Map<Position, BlockData> real = new HashMap<>();
        for (Position position : base.blocks.keySet()) {
            if (Blocks.loaded(base.world, position.blockX(), position.blockZ())) {
                real.put(position, base.world.getBlockAt(position.blockX(), position.blockY(),
                        position.blockZ()).getBlockData());
            }
        }
        player.sendMultiBlockChange(real);
    }
}
