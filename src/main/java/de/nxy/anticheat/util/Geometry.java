package de.nxy.anticheat.util;

/** Reine Rechenhilfen ohne Bukkit-Abhängigkeit. */
public final class Geometry {

    private Geometry() {
    }

    /** Abstand eines Punkts zu einer achsenparallelen Box (0, wenn er darin liegt). */
    public static double distanceToBox(double x, double y, double z, double minX, double minY, double minZ,
                                       double maxX, double maxY, double maxZ) {
        double dx = Math.max(Math.max(minX - x, 0), x - maxX);
        double dy = Math.max(Math.max(minY - y, 0), y - maxY);
        double dz = Math.max(Math.max(minZ - z, 0), z - maxZ);
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /** Winkel in Grad zwischen zwei Vektoren. */
    public static double angle(double ax, double ay, double az, double bx, double by, double bz) {
        double length = Math.sqrt(ax * ax + ay * ay + az * az) * Math.sqrt(bx * bx + by * by + bz * bz);
        if (length == 0) {
            return 0;
        }
        double cosine = (ax * bx + ay * by + az * bz) / length;
        return Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, cosine))));
    }

    /** Kleinste Drehung zwischen zwei Yaw-Werten. */
    public static double yawDifference(double a, double b) {
        double difference = Math.abs(a - b) % 360;
        return difference > 180 ? 360 - difference : difference;
    }

    /**
     * Ob man von {@code eye} aus die Blockfläche mit der Normalen (fx,fy,fz) überhaupt sehen kann.
     */
    public static boolean faceVisible(double eyeX, double eyeY, double eyeZ, int bx, int by, int bz,
                                      int fx, int fy, int fz) {
        double slack = 0.05;
        if (fx > 0 && eyeX < bx + 1 - slack) {
            return false;
        }
        if (fx < 0 && eyeX > bx + slack) {
            return false;
        }
        if (fy > 0 && eyeY < by + 1 - slack) {
            return false;
        }
        if (fy < 0 && eyeY > by + slack) {
            return false;
        }
        if (fz > 0 && eyeZ < bz + 1 - slack) {
            return false;
        }
        return !(fz < 0 && eyeZ > bz + slack);
    }
}
