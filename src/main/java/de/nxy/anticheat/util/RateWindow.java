package de.nxy.anticheat.util;

import java.util.ArrayDeque;

/** Zählt Ereignisse in einem gleitenden Zeitfenster (100-ms-Körbe, damit Fluten billig bleiben). */
public final class RateWindow {

    private static final long BUCKET = 100;

    private final long windowMillis;
    private final ArrayDeque<long[]> buckets = new ArrayDeque<>();
    private int total;

    public RateWindow(long windowMillis) {
        this.windowMillis = windowMillis;
    }

    /** Zählt ein Ereignis und liefert die Anzahl im Fenster. */
    public int hit(long nowMillis) {
        long slot = nowMillis / BUCKET;
        long[] newest = buckets.peekLast();
        if (newest != null && newest[0] == slot) {
            newest[1]++;
        } else {
            buckets.addLast(new long[] {slot, 1});
        }
        total++;
        long oldestAllowed = (nowMillis - windowMillis) / BUCKET;
        while (!buckets.isEmpty() && buckets.peekFirst()[0] <= oldestAllowed) {
            total -= (int) buckets.removeFirst()[1];
        }
        return total;
    }
}
