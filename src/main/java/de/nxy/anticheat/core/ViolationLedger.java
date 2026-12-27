package de.nxy.anticheat.core;

import java.util.EnumMap;
import java.util.Map;

/** Verstoßpunkte (VL) eines Spielers mit zeitlichem Abbau. Nur vom Main-Thread benutzen. */
public final class ViolationLedger {

    private static final class Entry {
        private double vl;
        private long updatedMillis;
    }

    private final Map<CheckType, Entry> entries = new EnumMap<>(CheckType.class);

    public double add(CheckType type, double amount, double decayPerSecond, long nowMillis) {
        Entry entry = entries.computeIfAbsent(type, key -> new Entry());
        entry.vl = decayed(entry, decayPerSecond, nowMillis) + amount;
        entry.updatedMillis = nowMillis;
        return entry.vl;
    }

    public double get(CheckType type, double decayPerSecond, long nowMillis) {
        Entry entry = entries.get(type);
        return entry == null ? 0 : decayed(entry, decayPerSecond, nowMillis);
    }

    public void reset(CheckType type) {
        entries.remove(type);
    }

    private static double decayed(Entry entry, double decayPerSecond, long nowMillis) {
        double seconds = Math.max(0, nowMillis - entry.updatedMillis) / 1000.0;
        return Math.max(0, entry.vl - seconds * decayPerSecond);
    }
}
