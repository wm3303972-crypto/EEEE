package de.nxy.anticheat.core;

import java.util.Locale;

/** Alle Checks. Jeder hat einen eigenen Abschnitt unter {@code checks.<key>} in der config.yml. */
public enum CheckType {
    FLY("Fly", Category.MOVEMENT),
    SPEED("Speed", Category.MOVEMENT),
    JESUS("Jesus", Category.MOVEMENT),
    SPIDER("Spider", Category.MOVEMENT),
    PHASE("Phase", Category.MOVEMENT),
    NOFALL("NoFall", Category.MOVEMENT),
    TIMER("Timer", Category.MOVEMENT),
    LONGJUMP("LongJump", Category.MOVEMENT),
    INVALIDMOVEMENT("InvalidMovement", Category.MOVEMENT),
    ELYTRA("Elytra", Category.MOVEMENT),

    KILLAURA("KillAura", Category.COMBAT),
    REACH("Reach", Category.COMBAT),
    AUTOCLICKER("AutoClicker", Category.COMBAT),
    AIMASSIST("AimAssist", Category.COMBAT),
    CRITICALS("Criticals", Category.COMBAT),
    MULTIAURA("MultiAura", Category.COMBAT),
    VELOCITY("Velocity", Category.COMBAT),

    XRAY("XRay", Category.WORLD),
    FREECAM("Freecam", Category.WORLD),
    NUKER("Nuker", Category.WORLD),
    SCAFFOLD("Scaffold", Category.WORLD),
    FASTBREAK("FastBreak", Category.WORLD),
    FASTPLACE("FastPlace", Category.WORLD),
    CHESTSTEALER("ChestStealer", Category.WORLD),
    FAKEBASE("FakeBase", Category.WORLD),

    BADPACKETS("BadPackets", Category.PACKETS),
    PACKETSPAM("PacketSpam", Category.PACKETS),
    INVALIDPACKETS("InvalidPackets", Category.PACKETS),
    INVALIDINTERACTIONS("InvalidInteractions", Category.PACKETS),
    ABNORMALPACKETRATE("AbnormalPacketRate", Category.PACKETS);

    public enum Category { MOVEMENT, COMBAT, WORLD, PACKETS }

    private final String displayName;
    private final Category category;

    CheckType(String displayName, Category category) {
        this.displayName = displayName;
        this.category = category;
    }

    public String displayName() {
        return displayName;
    }

    public Category category() {
        return category;
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }
}
