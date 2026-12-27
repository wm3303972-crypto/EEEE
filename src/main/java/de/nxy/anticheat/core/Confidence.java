package de.nxy.anticheat.core;

/** Grobe Einschätzung für Staff. Heuristische Checks erreichen nie "High". */
public enum Confidence {
    LOW("Low"),
    MEDIUM("Medium"),
    HIGH("High");

    private final String label;

    Confidence(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public static Confidence of(CheckType type, double vl) {
        Confidence result = vl < 5 ? LOW : vl < 15 ? MEDIUM : HIGH;
        boolean heuristic = switch (type) {
            case XRAY, FREECAM, FAKEBASE, AIMASSIST, AUTOCLICKER -> true;
            default -> false;
        };
        return heuristic && result == HIGH ? MEDIUM : result;
    }
}
