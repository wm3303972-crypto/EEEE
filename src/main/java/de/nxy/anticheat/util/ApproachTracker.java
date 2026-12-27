package de.nxy.anticheat.util;

/**
 * Beobachtet, ob sich ein Spieler gezielt auf einen Punkt zubewegt oder seine Route dorthin
 * ändert. Jedes Ergebnis wird nur einmal gemeldet.
 */
public final class ApproachTracker {

    public enum Reaction { NONE, APPROACH, ROUTE_CHANGE }

    private final double targetX;
    private final double targetY;
    private final double targetZ;
    private double lastX;
    private double lastY;
    private double lastZ;
    private final double startDistance;
    private double travelled;
    private boolean headedAway;
    private int towardSteps;
    private boolean reportedApproach;
    private boolean reportedRouteChange;

    public ApproachTracker(double targetX, double targetY, double targetZ, double x, double y, double z) {
        this.targetX = targetX;
        this.targetY = targetY;
        this.targetZ = targetZ;
        this.lastX = x;
        this.lastY = y;
        this.lastZ = z;
        this.startDistance = distance(x, y, z);
    }

    public Reaction update(double x, double y, double z) {
        double dx = x - lastX;
        double dy = y - lastY;
        double dz = z - lastZ;
        double step = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (step < 1) {
            return Reaction.NONE;
        }
        double tx = targetX - lastX;
        double ty = targetY - lastY;
        double tz = targetZ - lastZ;
        double toTarget = Math.sqrt(tx * tx + ty * ty + tz * tz);
        double cosine = toTarget == 0 ? 1 : (dx * tx + dy * ty + dz * tz) / (step * toTarget);
        lastX = x;
        lastY = y;
        lastZ = z;
        travelled += step;
        if (cosine < 0.5) {
            headedAway = true;
            towardSteps = 0;
        } else if (cosine > 0.9) {
            towardSteps++;
        }
        if (!reportedRouteChange && headedAway && towardSteps >= 4) {
            reportedRouteChange = true;
            return Reaction.ROUTE_CHANGE;
        }
        double gained = startDistance - distance(x, y, z);
        if (!reportedApproach && gained >= 8 && gained / travelled > 0.8) {
            reportedApproach = true;
            return Reaction.APPROACH;
        }
        return Reaction.NONE;
    }

    private double distance(double x, double y, double z) {
        double dx = targetX - x;
        double dy = targetY - y;
        double dz = targetZ - z;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }
}
