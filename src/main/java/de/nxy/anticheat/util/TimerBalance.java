package de.nxy.anticheat.util;

/**
 * Timer-Erkennung: jedes Bewegungspaket "kostet" einen Tick (50 ms), vergangene Echtzeit
 * zahlt zurück. Ein dauerhaft positiver Saldo heißt: der Client läuft zu schnell.
 */
public final class TimerBalance {

    private final double tickMillis;
    private final double floorMillis;
    private double balance;
    private long lastNanos;
    private boolean started;

    public TimerBalance(double tickMillis, double floorMillis) {
        this.tickMillis = tickMillis;
        this.floorMillis = floorMillis;
    }

    public double packet(long nowNanos) {
        if (started) {
            balance += tickMillis - (nowNanos - lastNanos) / 1_000_000.0;
            balance = Math.max(floorMillis, balance);
        }
        started = true;
        lastNanos = nowNanos;
        return balance;
    }

    public void reset() {
        balance = 0;
        started = false;
    }
}
