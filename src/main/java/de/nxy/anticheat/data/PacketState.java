package de.nxy.anticheat.data;

import de.nxy.anticheat.util.ClickAnalyzer;
import de.nxy.anticheat.util.RateWindow;
import de.nxy.anticheat.util.TimerBalance;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Zustand, den der Netty-Thread der Verbindung schreibt. Felder, die auch der Main-Thread
 * liest oder schreibt, sind volatile oder nebenläufigkeitssicher.
 */
public final class PacketState {

    // Nur Netty-Thread
    public final RateWindow burst = new RateWindow(1000);
    public final RateWindow sustained = new RateWindow(10_000);
    public final TimerBalance timer = new TimerBalance(50, -3000);
    public final TimerBalance tickTimer = new TimerBalance(50, -3000);
    public final ClickAnalyzer clicks = new ClickAnalyzer(30);
    public final RateWindow digRate = new RateWindow(1000);
    public boolean digging;
    public long lastUseNanos;
    public long lastSpamFlag;
    public long lastRateFlag;

    // Threadübergreifend
    public volatile boolean onGround = true;
    public volatile boolean normalTickRate = true;
    public volatile boolean bypass;
    public volatile long timerExemptUntilNanos;
    public volatile long lastSwingNanos;
    /** Blockposition (als Text) -> Zeitpunkt des Abbaubeginns. */
    public final ConcurrentHashMap<String, Long> digStarts = new ConcurrentHashMap<>();
}
