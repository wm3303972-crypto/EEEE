package de.nxy.anticheat.fakebase;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;

/** Erzeugt den Grundriss einer virtuellen Basis in relativen Koordinaten. */
public final class FakeBaseLayout {

    public enum Kind { AIR, PLANKS, CHEST, DIAMOND_BLOCK, DIAMOND_ORE, ANCIENT_DEBRIS, GOLD_ORE, LANTERN }

    public enum Style { ROOM, TUNNEL, STASH, VEIN }

    public record Offset(int x, int y, int z) {
    }

    private FakeBaseLayout() {
    }

    public static Map<Offset, Kind> generate(Style style, Random random) {
        Map<Offset, Kind> blocks = new LinkedHashMap<>();
        switch (style) {
            case ROOM -> room(blocks, random);
            case TUNNEL -> tunnel(blocks);
            case STASH -> stash(blocks);
            case VEIN -> vein(blocks, random);
        }
        return blocks;
    }

    private static void fill(Map<Offset, Kind> blocks, Kind kind, int x1, int y1, int z1, int x2, int y2, int z2) {
        for (int x = x1; x <= x2; x++) {
            for (int y = y1; y <= y2; y++) {
                for (int z = z1; z <= z2; z++) {
                    blocks.put(new Offset(x, y, z), kind);
                }
            }
        }
    }

    private static void room(Map<Offset, Kind> blocks, Random random) {
        fill(blocks, Kind.PLANKS, 0, 0, 0, 4, 0, 4);
        fill(blocks, Kind.AIR, 0, 1, 0, 4, 3, 4);
        fill(blocks, Kind.CHEST, 0, 1, 0, 1 + random.nextInt(3), 1, 0);
        fill(blocks, Kind.DIAMOND_BLOCK, 4, 1, 3, 4, 1 + random.nextInt(2), 4);
        blocks.put(new Offset(2, 1, 4), Kind.LANTERN);
        // Zugangstunnel
        fill(blocks, Kind.AIR, 5, 1, 2, 10, 2, 2);
    }

    private static void tunnel(Map<Offset, Kind> blocks) {
        fill(blocks, Kind.AIR, 0, 0, 0, 12, 1, 0);
        blocks.put(new Offset(0, 0, 0), Kind.CHEST);
        blocks.put(new Offset(6, 0, 0), Kind.LANTERN);
    }

    private static void stash(Map<Offset, Kind> blocks) {
        fill(blocks, Kind.AIR, 0, 0, 0, 2, 1, 2);
        fill(blocks, Kind.CHEST, 0, 0, 0, 0, 0, 1);
        blocks.put(new Offset(2, 0, 2), Kind.DIAMOND_BLOCK);
        blocks.put(new Offset(2, 0, 0), Kind.LANTERN);
    }

    private static void vein(Map<Offset, Kind> blocks, Random random) {
        Kind[] ores = {Kind.DIAMOND_ORE, Kind.ANCIENT_DEBRIS, Kind.GOLD_ORE};
        Kind ore = ores[random.nextInt(ores.length)];
        blocks.put(new Offset(1, 1, 1), ore);
        int size = 3 + random.nextInt(6);
        for (int i = 0; i < size; i++) {
            blocks.put(new Offset(random.nextInt(3), random.nextInt(3), random.nextInt(3)), ore);
        }
    }
}
