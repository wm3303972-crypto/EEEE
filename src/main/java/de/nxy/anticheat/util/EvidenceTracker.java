package de.nxy.anticheat.util;

import java.util.ArrayDeque;
import java.util.EnumSet;
import java.util.Set;

/**
 * Sammelt Freecam-Signale. Ein Verdacht entsteht erst, wenn in mehreren getrennten
 * Interaktionen mindestens zwei verschiedene Signale auftreten.
 */
public final class EvidenceTracker {

    public enum Signal {
        OUT_OF_REACH, NO_LINE_OF_SIGHT, OUT_OF_VIEW, HIDDEN_FACE, MOVING_WHILE_UNSEEN
    }

    private record Entry(long time, Set<Signal> signals) {
    }

    private final long windowMillis;
    private final ArrayDeque<Entry> entries = new ArrayDeque<>();

    public EvidenceTracker(long windowMillis) {
        this.windowMillis = windowMillis;
    }

    /** @return true, wenn die Schwelle erreicht ist. Der Speicher wird dann geleert. */
    public boolean add(Set<Signal> signals, long nowMillis, int minInteractions, int minSignalKinds) {
        if (signals.isEmpty()) {
            return false;
        }
        entries.addLast(new Entry(nowMillis, EnumSet.copyOf(signals)));
        while (!entries.isEmpty() && nowMillis - entries.peekFirst().time() > windowMillis) {
            entries.removeFirst();
        }
        EnumSet<Signal> kinds = EnumSet.noneOf(Signal.class);
        entries.forEach(entry -> kinds.addAll(entry.signals()));
        // Niemals nach einer einzigen Interaktion oder mit nur einer Signalart.
        if (entries.size() >= Math.max(2, minInteractions) && kinds.size() >= Math.max(2, minSignalKinds)) {
            entries.clear();
            return true;
        }
        return false;
    }
}
