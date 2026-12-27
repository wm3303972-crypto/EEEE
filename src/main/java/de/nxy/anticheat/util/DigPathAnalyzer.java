package de.nxy.anticheat.util;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * Grabweg-Analyse: Wie oft findet ein Spieler verdeckte Erzadern, wie viel Gestein baut er
 * dazwischen ab, und biegt sein Tunnel kurz vorher gezielt zur Ader ab?
 */
public final class DigPathAnalyzer {

    public record Report(int veins, int stone, int targetedTurns, double veinsPer100Stone) {
    }

    private record Block(int x, int y, int z) {
        double distance(Block other) {
            double dx = x - other.x;
            double dy = y - other.y;
            double dz = z - other.z;
            return Math.sqrt(dx * dx + dy * dy + dz * dz);
        }
    }

    private static final int PATH_LENGTH = 24;
    private static final int LEG = 8;

    private final ArrayDeque<Block> path = new ArrayDeque<>();
    private final List<Block> recentVeins = new ArrayList<>();
    private int stone;
    private int hiddenVeins;
    private int turns;

    public void stone(int x, int y, int z) {
        stone++;
        path.addLast(new Block(x, y, z));
        while (path.size() > PATH_LENGTH) {
            path.removeFirst();
        }
    }

    /**
     * @param hidden ob die Ader vor dem Ausgraben von keiner natürlichen Höhle aus sichtbar war
     * @return true, wenn eine neue verdeckte Ader gezählt wurde
     */
    public boolean ore(int x, int y, int z, boolean hidden) {
        Block ore = new Block(x, y, z);
        boolean sameVein = recentVeins.stream().anyMatch(vein -> vein.distance(ore) <= 4);
        recentVeins.add(ore);
        if (recentVeins.size() > 64) {
            recentVeins.removeFirst();
        }
        if (sameVein || !hidden) {
            return false;
        }
        hiddenVeins++;
        if (turnedTowards(ore)) {
            turns++;
        }
        path.clear();
        return true;
    }

    /** Vorher in eine andere Richtung gegraben, dann geradlinig auf die Ader zu. */
    private boolean turnedTowards(Block ore) {
        if (path.size() < LEG * 2) {
            return false;
        }
        List<Block> blocks = new ArrayList<>(path);
        Block start = blocks.get(blocks.size() - LEG * 2);
        Block corner = blocks.get(blocks.size() - LEG);
        Block end = blocks.getLast();
        double before = cosine(start, corner, corner, ore);
        double after = cosine(corner, end, corner, ore);
        return before < 0.5 && after > 0.85;
    }

    private static double cosine(Block fromA, Block toA, Block fromB, Block toB) {
        double ax = toA.x - fromA.x;
        double ay = toA.y - fromA.y;
        double az = toA.z - fromA.z;
        double bx = toB.x - fromB.x;
        double by = toB.y - fromB.y;
        double bz = toB.z - fromB.z;
        double length = Math.sqrt(ax * ax + ay * ay + az * az) * Math.sqrt(bx * bx + by * by + bz * bz);
        return length == 0 ? 1 : (ax * bx + ay * by + az * bz) / length;
    }

    public Report report() {
        return new Report(hiddenVeins, stone, turns, stone == 0 ? 0 : hiddenVeins * 100.0 / stone);
    }

    /** Beginnt ein neues Auswertungsfenster. */
    public void reset() {
        stone = 0;
        hiddenVeins = 0;
        turns = 0;
    }
}
