package de.nxy.anticheat;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerCommon;
import de.nxy.anticheat.check.CombatChecks;
import de.nxy.anticheat.check.FreecamCheck;
import de.nxy.anticheat.check.MovementChecks;
import de.nxy.anticheat.check.PacketChecks;
import de.nxy.anticheat.check.WorldChecks;
import de.nxy.anticheat.check.XRayCheck;
import de.nxy.anticheat.client.ClientHandshake;
import de.nxy.anticheat.command.NxyCommand;
import de.nxy.anticheat.core.AlertService;
import de.nxy.anticheat.core.LogService;
import de.nxy.anticheat.core.Settings;
import de.nxy.anticheat.core.ViolationManager;
import de.nxy.anticheat.data.PlayerData;
import de.nxy.anticheat.data.PlayerDataManager;
import de.nxy.anticheat.fakebase.FakeBaseManager;
import de.nxy.anticheat.join.JoinCheckService;
import de.nxy.anticheat.listener.ConnectionListener;
import de.nxy.anticheat.listener.PacketInspector;
import java.util.Objects;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;

public final class NxyAnticheatPlugin extends JavaPlugin {

    private volatile Settings settings;
    private PlayerDataManager players;
    private LogService logs;
    private AlertService alerts;
    private ViolationManager violations;
    private FakeBaseManager fakeBases;
    private JoinCheckService joinChecks;
    private PacketListenerCommon packetListener;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        settings = Settings.load(getConfig(), getLogger());

        players = new PlayerDataManager();
        logs = new LogService(getDataFolder().toPath().resolve("logs"), getLogger());
        alerts = new AlertService(this);
        violations = new ViolationManager(this);
        fakeBases = new FakeBaseManager(this);
        joinChecks = new JoinCheckService(this);

        MovementChecks movement = new MovementChecks(this);
        CombatChecks combat = new CombatChecks(this);
        WorldChecks world = new WorldChecks(this);
        XRayCheck xray = new XRayCheck(this);
        FreecamCheck freecam = new FreecamCheck(this);
        PacketChecks packets = new PacketChecks(this);
        ClientHandshake handshake = new ClientHandshake(this);

        register(new ConnectionListener(this), movement, combat, world, xray, fakeBases);
        handshake.register();

        packetListener = PacketEvents.getAPI().getEventManager()
                .registerListener(new PacketInspector(this, packets, freecam, world));

        PluginCommand command = Objects.requireNonNull(getCommand("nxyac"), "nxyac fehlt in plugin.yml");
        NxyCommand executor = new NxyCommand(this);
        command.setExecutor(executor);
        command.setTabCompleter(executor);

        // Falls das Plugin zur Laufzeit geladen wird, sind schon Spieler online.
        for (Player player : Bukkit.getOnlinePlayers()) {
            players.create(player);
        }

        Bukkit.getScheduler().runTaskTimer(this, () -> {
            boolean normalTickRate = Math.abs(Bukkit.getServerTickManager().getTickRate() - 20f) < 0.01f
                    && !Bukkit.getServerTickManager().isFrozen();
            for (Player player : Bukkit.getOnlinePlayers()) {
                PlayerData data = players.get(player.getUniqueId());
                if (data == null) {
                    continue;
                }
                data.packets.normalTickRate = normalTickRate;
                data.packets.bypass = player.hasPermission(ViolationManager.BYPASS_PERMISSION);
                data.recordPosition(player.getBoundingBox());
                movement.tick(player, data);
                combat.tick(player, data);
            }
        }, 1L, 1L);
        Bukkit.getScheduler().runTaskTimer(this, fakeBases::tick, 20L, 10L);

        getLogger().info("NxyAnticheat " + getPluginMeta().getVersion() + " aktiviert.");
    }

    private void register(Listener... listeners) {
        for (Listener listener : listeners) {
            Bukkit.getPluginManager().registerEvents(listener, this);
        }
    }

    @Override
    public void onDisable() {
        if (packetListener != null) {
            PacketEvents.getAPI().getEventManager().unregisterListener(packetListener);
        }
        if (fakeBases != null) {
            fakeBases.removeAll();
        }
        getServer().getMessenger().unregisterIncomingPluginChannel(this);
        if (logs != null) {
            logs.close();
        }
    }

    public void reloadSettings() {
        reloadConfig();
        settings = Settings.load(getConfig(), getLogger());
    }

    public Settings settings() {
        return settings;
    }

    public PlayerDataManager players() {
        return players;
    }

    public LogService logs() {
        return logs;
    }

    public AlertService alerts() {
        return alerts;
    }

    public ViolationManager violations() {
        return violations;
    }

    public FakeBaseManager fakeBases() {
        return fakeBases;
    }

    public JoinCheckService joinChecks() {
        return joinChecks;
    }
}
