package de.nxy.anticheat.util;

import java.util.ArrayDeque;

/** Bewertet Klickintervalle: sehr hohe CPS oder unmenschlich gleichmäßige Abstände. */
public final class ClickAnalyzer {

    public record Result(double cps, double deviationMillis) {
    }

    private final int samples;
    private final ArrayDeque<Long> intervals = new ArrayDeque<>();
    private long last = -1;

    public ClickAnalyzer(int samples) {
        this.samples = samples;
    }

    /** @return Auswertung, sobald genug Klicks ohne Pause vorliegen, sonst null. */
    public Result click(long nowMillis) {
        if (last >= 0) {
            long interval = nowMillis - last;
            if (interval > 500) {
                intervals.clear();
            } else {
                intervals.addLast(interval);
            }
        }
        last = nowMillis;
        if (intervals.size() < samples) {
            return null;
        }
        double mean = intervals.stream().mapToLong(Long::longValue).average().orElse(0);
        double variance = intervals.stream()
                .mapToDouble(value -> (value - mean) * (value - mean))
                .average().orElse(0);
        intervals.clear();
        return new Result(mean <= 0 ? 1000 : 1000 / mean, Math.sqrt(variance));
    }
}
