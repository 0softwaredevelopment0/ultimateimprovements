package com.ultimateimprovements.listener;

import com.ultimateimprovements.core.Main;
import com.ultimateimprovements.database.LoggerStateStore;
import com.ultimateimprovements.util.ConsoleLogger;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * DeathLogger — records the deaths of watched players
 * ({@code /ui log death …}).
 *
 * <p>Mirrors the feature set of the creative-tab packet logger
 * ({@code /ui log ctp}) and the command logger ({@code /ui log cmd}): runtime
 * on/off switch, watch list, delivery target (console, permission holders or
 * both) and statistics. Only deaths of watched players are recorded.</p>
 *
 * <p>Each record contains everything needed to diagnose a death: death
 * message, damage cause, final damage, the player's fall distance at the
 * moment of the fatal hit, world, coordinates and the attacker (if any).
 * Watched deaths are written to {@code deaths.log} when {@code log_to_file}
 * is on and delivered to the configured target as a {@code [DEATH]} line.</p>
 *
 * <p>Fall distance is captured BEFORE the damage is applied (on
 * {@link EntityDamageEvent}, LOWEST priority) — by the time
 * {@link PlayerDeathEvent} fires, the game has already reset it to 0.</p>
 *
 * <p>The config-side master switch and defaults live in {@code UI-Other.toml}
 * under {@code [death_logger]}. Runtime state, delivery target and watch-list
 * rules are persisted in the shared SQLite {@code ui_state} table.</p>
 */
public class DeathLogger implements Listener {

    /** Sender / recipient target. */
    public enum Target {
        CONSOLE,
        ADMINS,
        BOTH;

        public static Target parse(String raw) {
            if (raw == null) return null;
            return switch (raw.toLowerCase(Locale.ROOT)) {
                case "console" -> CONSOLE;
                case "admins" -> ADMINS;
                case "both" -> BOTH;
                default -> null;
            };
        }

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** Result of an add/remove operation, translated by the command layer. */
    public enum ChangeResult {
        OK,
        ALREADY,
        NOT_FOUND,
        NOT_LISTED
    }

    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();
    private static final SimpleDateFormat TS = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");

    private static Main plugin;
    private static File logFile;
    private static DeathLogger instance;

    /** Config: master switch. */
    private static boolean moduleEnabled = false;
    private static Target configTarget = Target.CONSOLE;
    private static String receivePermission = "ui.deathlog.receive";
    private static boolean logToFile = true;

    /** Player → fall distance at the moment of the last damage event. */
    private static final Map<UUID, Float> lastFallDistance = new ConcurrentHashMap<>();

    // ── runtime state (not persisted; off + empty on startup) ──
    private boolean loggingOn = false;
    private Target target = Target.CONSOLE;
    private boolean targetInitialized = false;
    private boolean allPlayers = false;
    private final Map<UUID, String> watched = new LinkedHashMap<>();
    private final Set<UUID> excluded = new LinkedHashSet<>();

    // ── statistics ──
    private long totalDeaths = 0;
    private long lastDeathAt = 0;
    private String lastDeathPlayer = null;

    private DeathLogger() {}

    // =========================
    // LIFECYCLE
    // =========================

    public static DeathLogger init(Main plugin) {
        if (instance != null) {
            HandlerList.unregisterAll(instance);
        }
        DeathLogger.plugin = plugin;
        instance = new DeathLogger();
        reloadConfig();
        instance.loadPersistentState();
        plugin.getServer().getPluginManager().registerEvents(instance, plugin);
        ensureLogFile();
        ConsoleLogger.info("[DeathLogger] Initialized. moduleEnabled=" + moduleEnabled
                + " target=" + configTarget.id());
        return instance;
    }

    public static void shutdown() {
        if (instance != null) {
            HandlerList.unregisterAll(instance);
            instance = null;
        }
        lastFallDistance.clear();
    }

    /** Re-reads {@code [death_logger]} from the config (also called on /ui reload). */
    public static void reloadConfig() {
        if (plugin == null) return;

        var cfg = plugin.getConfig().getConfigurationSection("death_logger");
        if (cfg == null) {
            moduleEnabled = false;
            configTarget = Target.CONSOLE;
            receivePermission = "ui.deathlog.receive";
            logToFile = true;
            ConsoleLogger.warn("[DeathLogger] No config section 'death_logger' found, using defaults");
            return;
        }

        moduleEnabled = cfg.getBoolean("enabled", false);
        Target parsed = Target.parse(cfg.getString("target", "console"));
        configTarget = parsed == null ? Target.CONSOLE : parsed;
        receivePermission = cfg.getString("receive_permission", "ui.deathlog.receive");
        logToFile = cfg.getBoolean("log_to_file", true);

        DeathLogger mgr = instance;
        if (mgr != null && !mgr.targetInitialized) {
            mgr.target = configTarget;
        }
        if (moduleEnabled) ensureLogFile();

        ConsoleLogger.info("[DeathLogger] Config reloaded: enabled=" + moduleEnabled
                + " target=" + configTarget.id()
                + " receivePermission=" + receivePermission
                + " logToFile=" + logToFile);
    }

    private static void ensureLogFile() {
        if (!logToFile || logFile != null) return;
        // Shared family folder (deaths.log is migrated out of legacy plugin
        // folders by UltimateDirs on startup).
        File file = new File(com.ultimateimprovements.core.UltimateDirs.base(), "deaths.log");
        try {
            if (file.getParentFile() != null) file.getParentFile().mkdirs();
            if (!file.exists()) file.createNewFile();
            logFile = file;
        } catch (IOException e) {
            ConsoleLogger.warn("[DeathLogger] Cannot create deaths.log: " + e.getMessage());
            logFile = null;
        }
    }

    public static DeathLogger getInstance() {
        return instance;
    }

    public static boolean isModuleEnabled() {
        return moduleEnabled;
    }

    public static String getReceivePermission() {
        return receivePermission;
    }

    public boolean isLoggingOn() {
        return loggingOn && moduleEnabled;
    }

    public void setLoggingOn(boolean on) {
        this.loggingOn = on;
        persistState();
    }

    public Target getTarget() {
        return target;
    }

    public void setTarget(Target target) {
        this.target = target == null ? Target.CONSOLE : target;
        this.targetInitialized = true;
        persistState();
    }

    private static final String STATE_NAMESPACE = "logger_death";

    private void loadPersistentState() {
        LoggerStateStore.Snapshot state = LoggerStateStore.load(
                STATE_NAMESPACE, false, configTarget.id());
        if (!state.persisted()) return;

        loggingOn = state.enabled();
        target = state.targetOverridden() ? Target.parse(state.target()) : configTarget;
        if (target == null) target = configTarget;
        targetInitialized = state.targetOverridden();
        allPlayers = state.allPlayers();
        watched.putAll(state.watched());
        excluded.addAll(state.excluded());
    }

    private void persistState() {
        LoggerStateStore.save(STATE_NAMESPACE, new LoggerStateStore.Snapshot(
                loggingOn, target.id(), targetInitialized, allPlayers,
                watched, excluded, true));
    }

    // =========================
    // WATCH LIST
    // =========================

    public boolean isAllPlayers() {
        return allPlayers;
    }

    public int watchedCount() {
        if (!allPlayers) return watched.size();
        int online = 0;
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!excluded.contains(player.getUniqueId())) online++;
        }
        return online;
    }

    /** Names currently watched, in a stable order. */
    public List<String> watchedNames() {
        if (allPlayers) {
            List<String> names = new ArrayList<>();
            for (Player player : Bukkit.getOnlinePlayers()) {
                if (!excluded.contains(player.getUniqueId())) names.add(player.getName());
            }
            names.sort(String.CASE_INSENSITIVE_ORDER);
            return names;
        }
        List<String> names = new ArrayList<>(watched.values());
        names.sort(String.CASE_INSENSITIVE_ORDER);
        return names;
    }

    public ChangeResult addPlayer(String name) {
        OfflinePlayer offline = resolvePlayer(name);
        if (offline == null) return ChangeResult.NOT_FOUND;

        UUID id = offline.getUniqueId();
        if (allPlayers) {
            boolean wasExcluded = excluded.remove(id);
            if (wasExcluded) persistState();
            return wasExcluded ? ChangeResult.OK : ChangeResult.ALREADY;
        }
        if (watched.containsKey(id)) return ChangeResult.ALREADY;
        watched.put(id, displayName(offline, name));
        persistState();
        return ChangeResult.OK;
    }

    public ChangeResult removePlayer(String name) {
        OfflinePlayer offline = resolvePlayer(name);
        if (offline == null) return ChangeResult.NOT_FOUND;

        UUID id = offline.getUniqueId();
        if (allPlayers) {
            if (excluded.contains(id)) return ChangeResult.NOT_LISTED;
            excluded.add(id);
            persistState();
            return ChangeResult.OK;
        }
        if (watched.remove(id) == null) return ChangeResult.NOT_LISTED;
        persistState();
        return ChangeResult.OK;
    }

    public void addAll() {
        allPlayers = true;
        watched.clear();
        excluded.clear();
        persistState();
    }

    public void removeAll() {
        allPlayers = false;
        watched.clear();
        excluded.clear();
        persistState();
    }

    private boolean isWatched(Player player) {
        if (!allPlayers) return watched.containsKey(player.getUniqueId());
        return !excluded.contains(player.getUniqueId());
    }

    private static OfflinePlayer resolvePlayer(String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) return online;
        OfflinePlayer cached = Bukkit.getOfflinePlayerIfCached(name);
        return cached == null || (!cached.hasPlayedBefore() && !cached.isOnline()) ? null : cached;
    }

    private static String displayName(OfflinePlayer player, String fallback) {
        String name = player.getName();
        return name == null || name.isBlank() ? fallback : name;
    }

    // =========================
    // STATISTICS
    // =========================

    public long getTotalDeaths() {
        return totalDeaths;
    }

    public long getLastDeathAt() {
        return lastDeathAt;
    }

    public String getLastDeathPlayer() {
        return lastDeathPlayer;
    }

    // =========================
    // DEATH RECORDING
    // =========================

    /**
     * LOWEST priority: capture the fall distance while the damage event still
     * holds it, so we can report it in the death record.
     */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onDamage(EntityDamageEvent event) {
        if (!isLoggingOn()) return;
        if (!(event.getEntity() instanceof Player player)) return;
        if (!isWatched(player)) return;
        if (event.getCause() != EntityDamageEvent.DamageCause.FALL) return;
        lastFallDistance.put(player.getUniqueId(), player.getFallDistance());
    }

    /**
     * MONITOR priority: run after everything else so the log reflects the final state.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent event) {
        if (!isLoggingOn()) return;
        Player player = event.getEntity();
        if (!isWatched(player)) return;
        String name = player.getName();

        try {
            Location loc = player.getLocation();
            String world = loc.getWorld() == null ? "?" : loc.getWorld().getName();

            // Death message (vanilla text, e.g. "fell from a high place")
            String msg = event.deathMessage() == null ? "?" : PLAIN.serialize(event.deathMessage());

            // Last damage info
            String cause = "?";
            double finalDamage = 0.0;
            String attacker = "-";
            EntityDamageEvent lastDamage = player.getLastDamageCause();
            if (lastDamage != null) {
                cause = lastDamage.getCause().name();
                finalDamage = lastDamage.getFinalDamage();
                if (lastDamage instanceof EntityDamageByEntityEvent byEntity && byEntity.getDamager() != null) {
                    var damager = byEntity.getDamager();
                    attacker = damager.getType().name() + " (\"" + damager.getName() + "\")";
                }
            }

            Float fallDist = lastFallDistance.remove(player.getUniqueId());
            String fallStr = fallDist == null ? "0.0" : String.format("%.2f", fallDist);

            totalDeaths++;
            lastDeathAt = System.currentTimeMillis();
            lastDeathPlayer = name;

            String line = String.format(
                    "[%s] %s | msg=\"%s\" | cause=%s | dmg=%.2f | fallDist=%s | world=%s | x=%.1f y=%.1f z=%.1f | attacker=%s",
                    TS.format(new Date()), name, msg, cause, finalDamage, fallStr,
                    world, loc.getX(), loc.getY(), loc.getZ(), attacker);

            if (logToFile) {
                ensureLogFile();
                append(line);
            }
            emit(player, msg, cause, finalDamage, fallStr, world, loc, attacker);
        } catch (Exception e) {
            ConsoleLogger.warn("[DeathLogger] Failed to log death of " + name + ": " + e.getMessage());
        }
    }

    private void emit(Player player, String msg, String cause, double finalDamage,
                      String fallStr, String world, Location loc, String attacker) {
        String details = String.format(
                " (cause=%s, dmg=%.2f, fall=%s, world=%s, x=%.1f y=%.1f z=%.1f, attacker=%s)",
                cause, finalDamage, fallStr, world, loc.getX(), loc.getY(), loc.getZ(), attacker);

        Component message = Component.text("[DEATH] ", NamedTextColor.DARK_RED)
                .append(Component.text(player.getName(), NamedTextColor.YELLOW))
                .append(Component.text(" " + msg, NamedTextColor.WHITE))
                .append(Component.text(details, NamedTextColor.GRAY));
        sendToTargets(message);
    }

    private void sendToTargets(Component message) {
        Target current = target == null ? Target.CONSOLE : target;
        if (current == Target.CONSOLE || current == Target.BOTH) {
            try {
                Bukkit.getConsoleSender().sendMessage(message);
            } catch (RuntimeException ignored) {
                // Server not running (tests / early startup).
            }
        }
        if (current == Target.ADMINS || current == Target.BOTH) {
            for (Player online : Bukkit.getOnlinePlayers()) {
                if (online.hasPermission(receivePermission)) {
                    online.sendMessage(message);
                }
            }
        }
    }

    private static void append(String line) {
        if (logFile == null) return;
        try (PrintWriter pw = new PrintWriter(new FileWriter(logFile, true))) {
            pw.println(line);
        } catch (IOException e) {
            ConsoleLogger.warn("[DeathLogger] Write failed: " + e.getMessage());
        }
    }
}
