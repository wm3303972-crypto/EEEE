package de.nxy.anticheat.core;

import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

/** Unveränderlicher Schnappschuss der config.yml; wird auch von Netty-Threads gelesen. */
public final class Settings {

    public record Check(boolean enabled, double alertVl, double punishVl, double decayPerSecond,
                        boolean setback, List<String> punishCommands, Map<String, Double> options) {
        public double option(String key, double fallback) {
            return options.getOrDefault(key, fallback);
        }
    }

    public record FakeBases(boolean enabled, boolean automatic, double triggerSuspicion, int minDistance,
                            int maxDistance, int revealDistance, int lifetimeSeconds, int cooldownSeconds) {
    }

    private final Map<CheckType, Check> checks;
    public final FakeBases fakeBases;
    public final boolean punishmentsEnabled;
    public final long alertCooldownMillis;
    public final boolean alertConsole;
    public final boolean joinCheckEnabled;
    public final boolean joinShowToPlayer;
    public final int joinObservationSeconds;
    public final boolean clientIntegration;
    public final List<String> flaggedMods;

    private Settings(FileConfiguration config, Map<CheckType, Check> checks) {
        this.checks = checks;
        this.fakeBases = new FakeBases(
                config.getBoolean("fake-bases.enabled", true),
                config.getBoolean("fake-bases.automatic", true),
                config.getDouble("fake-bases.trigger-suspicion", 8),
                Math.max(8, config.getInt("fake-bases.min-distance", 16)),
                Math.max(12, config.getInt("fake-bases.max-distance", 40)),
                Math.max(3, config.getInt("fake-bases.reveal-distance", 6)),
                config.getInt("fake-bases.lifetime-seconds", 600),
                config.getInt("fake-bases.cooldown-seconds", 300));
        this.punishmentsEnabled = config.getBoolean("punishments.enabled", true);
        this.alertCooldownMillis = config.getLong("alerts.cooldown-millis", 2000);
        this.alertConsole = config.getBoolean("alerts.console", true);
        this.joinCheckEnabled = config.getBoolean("join-check.enabled", true);
        this.joinShowToPlayer = config.getBoolean("join-check.show-to-player", true);
        this.joinObservationSeconds = Math.max(8, config.getInt("join-check.observation-seconds", 30));
        this.clientIntegration = config.getBoolean("client-integration.enabled", true);
        this.flaggedMods = List.copyOf(config.getStringList("client-integration.flagged-mods"));
    }

    public static Settings load(FileConfiguration config, Logger logger) {
        Map<CheckType, Check> checks = new EnumMap<>(CheckType.class);
        for (CheckType type : CheckType.values()) {
            ConfigurationSection section = config.getConfigurationSection("checks." + type.key());
            if (section == null) {
                logger.warning("config.yml: checks." + type.key() + " fehlt, Check ist deaktiviert.");
                checks.put(type, new Check(false, 1, 0, 0.1, false, List.of(), Map.of()));
                continue;
            }
            Map<String, Double> options = new java.util.HashMap<>();
            for (String key : section.getKeys(false)) {
                if (section.isInt(key) || section.isDouble(key) || section.isLong(key)) {
                    options.put(key, section.getDouble(key));
                }
            }
            checks.put(type, new Check(
                    section.getBoolean("enabled", true),
                    section.getDouble("alert-vl", 3),
                    // Fake-Basen-Reaktionen sind nie ein Beweis und bestrafen deshalb nie.
                    type == CheckType.FAKEBASE ? 0 : section.getDouble("punish-vl", 0),
                    section.getDouble("decay-per-second", 0.05),
                    section.getBoolean("setback", false),
                    List.copyOf(section.getStringList("punish-commands")),
                    Collections.unmodifiableMap(options)));
        }
        return new Settings(config, checks);
    }

    public Check check(CheckType type) {
        return checks.get(type);
    }
}
