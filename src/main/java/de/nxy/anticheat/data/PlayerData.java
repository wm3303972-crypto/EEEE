package de.nxy.anticheat.data;

import de.nxy.anticheat.core.CheckType;
import de.nxy.anticheat.core.ViolationLedger;
import de.nxy.anticheat.util.Buffer;
import de.nxy.anticheat.util.DigPathAnalyzer;
import de.nxy.anticheat.util.EvidenceTracker;
import de.nxy.anticheat.util.RateWindow;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.util.BoundingBox;

/** Zustand eines Spielers. Alles außer {@link #packets} gehört dem Main-Thread. */
public final class PlayerData {

    private static final int HISTORY = 20;
    private static final int PLACED_LIMIT = 4000;

    public final UUID uuid;
    public final PacketState packets = new PacketState();
    public final ViolationLedger ledger = new ViolationLedger();
    public final Map<CheckType, Long> lastAlertMillis = new EnumMap<>(CheckType.class);
    private final Map<CheckType, Buffer> buffers = new EnumMap<>(CheckType.class);

    // Bewegung
    public Location safeLocation;
    public int airTicks;
    public double lastDeltaY;
    public Location takeoff;
    public boolean takeoffTainted;
    public int hoverTicks;
    public double lastHoverY;
    public int exemptUntilTick;
    public int iceUntilTick;
    public int bounceUntilTick;
    public double glideStartY = Double.NaN;
    public int lastBoostTick;
    public final Deque<Double> speedSamples = new ArrayDeque<>();

    // Kampf
    private final Deque<BoundingBox> positions = new ArrayDeque<>();
    public int attackTick = -1;
    public final Set<UUID> attackedThisTick = new HashSet<>();
    public double lastAttackYaw = Double.NaN;
    public final Deque<double[]> aimSamples = new ArrayDeque<>();
    public double velocityExpected;
    public double velocityDirX;
    public double velocityDirZ;
    public double velocityTravelled;
    public int velocityDeadlineTick;

    // Welt
    public final Set<String> placedBlocks = new LinkedHashSet<>();
    public final Set<String> brokenBlocks = new LinkedHashSet<>();
    public final RateWindow oreRate = new RateWindow(600_000);
    public Material lastChestItem;
    public final DigPathAnalyzer digPath = new DigPathAnalyzer();
    public final EvidenceTracker freecam = new EvidenceTracker(30_000);
    public final RateWindow placeRate = new RateWindow(1000);
    public long lastChestClickMillis;
    public int fastChestClicks;

    public PlayerData(UUID uuid) {
        this.uuid = uuid;
    }

    public Buffer buffer(CheckType type) {
        return buffers.computeIfAbsent(type, key -> new Buffer());
    }

    public void exempt(int currentTick, int ticks) {
        exemptUntilTick = Math.max(exemptUntilTick, currentTick + ticks);
        resetMovement();
    }

    public void resetMovement() {
        airTicks = 0;
        hoverTicks = 0;
        takeoff = null;
        lastDeltaY = 0;
        speedSamples.clear();
    }

    public void recordPosition(BoundingBox box) {
        positions.addFirst(box.clone());
        while (positions.size() > HISTORY) {
            positions.removeLast();
        }
    }

    /** Die letzten Trefferboxen, neueste zuerst. */
    public Iterable<BoundingBox> positionHistory() {
        return positions;
    }

    /** Merkt sich einen Block in einer begrenzten Menge (älteste Einträge fallen heraus). */
    public static void remember(Set<String> set, String key) {
        set.add(key);
        if (set.size() > PLACED_LIMIT) {
            var iterator = set.iterator();
            iterator.next();
            iterator.remove();
        }
    }
}
