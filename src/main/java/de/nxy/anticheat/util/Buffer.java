package de.nxy.anticheat.util;

/** Fehlertoleranz: erst mehrere Auffälligkeiten in Folge ergeben einen Verstoß. */
public final class Buffer {

    private double value;

    public boolean fail(double threshold) {
        value = Math.min(value + 1, threshold + 1);
        return value >= threshold;
    }

    public void pass(double amount) {
        value = Math.max(0, value - amount);
    }

    public double value() {
        return value;
    }
}
