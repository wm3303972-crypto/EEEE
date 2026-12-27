package de.nxy.anticheat.util;

import java.util.Collection;

/** AimAssist-Heuristik: fast perfektes Zielen trotz großer Drehungen zwischen den Treffern. */
public final class AimAnalyzer {

    private AimAnalyzer() {
    }

    /** @param samples je Eintrag {Zielfehler in Grad, Drehung seit letztem Treffer in Grad} */
    public static boolean isLockedOn(Collection<double[]> samples, int minSamples,
                                     double maxMeanError, double minMeanTurn) {
        if (samples.size() < minSamples) {
            return false;
        }
        double error = samples.stream().mapToDouble(sample -> sample[0]).average().orElse(180);
        double turn = samples.stream().mapToDouble(sample -> sample[1]).average().orElse(0);
        return error <= maxMeanError && turn >= minMeanTurn;
    }
}
