package com.ultimateimprovements.listener;

import com.ultimateimprovements.core.Main;
import com.ultimateimprovements.database.LoggerStateStore;
import com.ultimateimprovements.util.ConsoleLogger;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * XrayLogger — records burst ore mining sessions of watched players
 * ({@code /ui log xray …}).
 *
 * <p>Mirrors the control surface of the other loggers
 * ({@code /ui log ctp}, {@code /ui log cmd}, {@code /ui log death}): runtime
 * on/off switch, watch list, delivery target (console, permission holders or
 * both) and statistics.</p>
 *
 * <p>When a watched player in an allowed gamemode (survival by default) breaks
 * any ore, a countdown window starts ({@code duration_seconds}, 5 seconds by
 * default). Every additional ore broken by that player during the window is
 * counted by type. When the window ends, the total and per-type counts are
 * delivered to the configured target as a {@code [XRAY]} line (and appended to
 * {@code xray.log} when {@code log_to_file} is on).</p>
 *
 * <p>The config-side master switch and defaults live in {@code UI-Other.toml}
 * under {@code [xray_logger]}. Runtime state, delivery target and watch-list
 * rules are persisted in the shared SQLite {@code ui_state} table.</p>
 */
public class XrayLogger implements Listener {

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

    /** All vanilla ore blocks (including ancient debris). */
    private static final Set<Material> ORES = EnumSet.of(
            Material.COAL_ORE, Material.DEEPSLATE_COAL_ORE,
            Material.IRON_ORE, Material.DEEPSLATE_IRON_ORE,
            Material.GOLD_ORE, Material.DEEPSLATE_GOLD_ORE,
            Material.DIAMOND_ORE, Material.DEEPSLATE_DIAMOND_ORE,
            Material.EMERALD_ORE, Material.DEEPSLATE_EMERALD_ORE,
            Material.LAPIS_ORE, Material.DEEPSLATE_LAPIS_ORE,
            Material.REDSTONE_ORE, Material.DEEPSLATE_REDSTONE_ORE,
            Material.NETHER_GOLD_ORE, Material.NETHER_QUARTZ_ORE,
            Material.ANCIENT_DEBRIS,
            Material.COPPER_ORE, Material.DEEPSLATE_COPPER_ORE
    );

    private static final SimpleDateFormat TS = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
    private static final int DEFAULT_DURATION_SECONDS = 5;
    private static final int MIN_DURATION_SECONDS = 1;
    private static final int MAX_DURATION_SECONDS = 3600;

    private static Main plugin;
    private static File logFile;
    private static XrayLogger instance;

    /** Config: master switch. */
    private static boolean moduleEnabled = false;
    private static Target configTarget = Target.CONSOLE;
    private static String receivePermission = "ui.xraylog.receive";
    private static boolean logToFile = true;
    private static int durationSeconds = DEFAULT_DURATION_SECONDS;
    private static Set<GameMode> allowedGamemodes = Set.of(GameMode.SURVIVAL);

    // ── runtime state (not persisted; off + empty on startup) ──
    private boolean loggingOn = false;
    private Target target = Target.CONSOLE;
    private boolean targetInitialized = false;
    private boolean allPlayers = false;
    private final Map<UUID, String> watched = new LinkedHashMap<>();
    private final Set<UUID> excluded = new LinkedHashSet<>();
    private final Map<UUID, MiningSession> sessions = new ConcurrentHashMap<>();

    // ── statistics ──
    private long totalSessions = 0;
    private long lastSessionAt = 0;
    private String lastSessionPlayer = null;

    private XrayLogger() {}

    // =========================
    // LIFECYCLE
    // =========================

    public static XrayLogger init(Main plugin) {
        if (instance != null) {
            instance.cancelSessions();
            HandlerList.unregisterAll(instance);
        }
        XrayLogger.plugin = plugin;
        instance = new XrayLogger();
        reloadConfig();
        instance.loadPersistentState();
        plugin.getServer().getPluginManager().registerEvents(instance, plugin);
        ensureLogFile();
        ConsoleLogger.info("[XrayLogger] Initialized. moduleEnabled=" + moduleEnabled
                + " target=" + configTarget.id()
                + " durationSeconds=" + durationSeconds
                + " gamemodes=" + allowedGamemodes);
        return instance;
    }

    public static void shutdown() {
        if (instance != null) {
            instance.cancelSessions();
            HandlerList.unregisterAll(instance);
            instance = null;
        }
    }

    /** Re-reads {@code [xray_logger]} from the config (also called on /ui reload). */
    public static void reloadConfig() {
        if (plugin == null) return;

        var cfg = plugin.getConfig().getConfigurationSection("xray_logger");
        if (cfg == null) {
            moduleEnabled = false;
            configTarget = Target.CONSOLE;
            receivePermission = "ui.xraylog.receive";
            logToFile = true;
            durationSeconds = DEFAULT_DURATION_SECONDS;
            allowedGamemodes = Set.of(GameMode.SURVIVAL);
            ConsoleLogger.warn("[XrayLogger] No config section 'xray_logger' found, using defaults");
            return;
        }

        moduleEnabled = cfg.getBoolean("enabled", false);
        Target parsed = Target.parse(cfg.getString("target", "console"));
        configTarget = parsed == null ? Target.CONSOLE : parsed;
        receivePermission = cfg.getString("receive_permission", "ui.xraylog.receive");
        logToFile = cfg.getBoolean("log_to_file", true);
        durationSeconds = clampDuration(cfg.getInt("duration_seconds", DEFAULT_DURATION_SECONDS));
        allowedGamemodes = parseGamemodes(cfg.getStringList("allowed_gamemodes"));

        XrayLogger mgr = instance;
        if (mgr != null && !mgr.targetInitialized) {
            mgr.target = configTarget;
        }
        if (moduleEnabled) ensureLogFile();

        ConsoleLogger.info("[XrayLogger] Config reloaded: enabled=" + moduleEnabled
                + " target=" + configTarget.id()
                + " receivePermission=" + receivePermission
                + " logToFile=" + logToFile
                + " durationSeconds=" + durationSeconds
                + " gamemodes=" + allowedGamemodes);
    }

    static int clampDuration(int configured) {
        return Math.min(MAX_DURATION_SECONDS, Math.max(MIN_DURATION_SECONDS, configured));
    }

    /** Parses configured gamemode names; falls back to survival when none are valid. */
    static Set<GameMode> parseGamemodes(List<String> raw) {
        EnumSet<GameMode> result = EnumSet.noneOf(GameMode.class);
        if (raw != null) {
            for (String value : raw) {
                if (value == null) continue;
                try {
                    result.add(GameMode.valueOf(value.trim().toUpperCase(Locale.ROOT)));
                } catch (IllegalArgumentException ignored) {
                    // Unknown gamemode name — skipped.
                }
            }
        }
        if (result.isEmpty()) result.add(GameMode.SURVIVAL);
        return Set.copyOf(result);
    }

    private static void ensureLogFile() {
        if (!logToFile || logFile != null) return;
        File file = new File(com.ultimateimprovements.core.UltimateDirs.base(), "xray.log");
        try {
            if (file.getParentFile() != null) file.getParentFile().mkdirs();
            if (!file.exists()) file.createNewFile();
            logFile = file;
        } catch (IOException e) {
            ConsoleLogger.warn("[XrayLogger] Cannot create xray.log: " + e.getMessage());
            logFile = null;
        }
    }

    public static XrayLogger getInstance() {
        return instance;
    }

    public static boolean isModuleEnabled() {
        return moduleEnabled;
    }

    public static String getReceivePermission() {
        return receivePermission;
    }

    public static int getDurationSeconds() {
        return durationSeconds;
    }

    public static Set<GameMode> getAllowedGamemodes() {
        return allowedGamemodes;
    }

    public boolean isLoggingOn() {
        return loggingOn && moduleEnabled;
    }

    public void setLoggingOn(boolean on) {
        this.loggingOn = on;
        if (!on) cancelSessions();
        persistState();
    }

    private void cancelSessions() {
        for (MiningSession session : sessions.values()) {
            BukkitTask task = session.task;
            if (task != null) task.cancel();
        }
        sessions.clear();
    }

    public Target getTarget() {
        return target;
    }

    public void setTarget(Target target) {
        this.target = target == null ? Target.CONSOLE : target;
        this.targetInitialized = true;
        persistState();
    }

    private static final String STATE_NAMESPACE = "logger_xray";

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

    public long getTotalSessions() {
        return totalSessions;
    }

    public long getLastSessionAt() {
        return lastSessionAt;
    }

    public String getLastSessionPlayer() {
        return lastSessionPlayer;
    }

    // =========================
    // ORE MINING DETECTION
    // =========================

    public static boolean isOre(Material material) {
        return material != null && ORES.contains(material);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        if (!isLoggingOn()) return;

        Player player = event.getPlayer();
        if (!isWatched(player)) return;

        Material material = event.getBlock().getType();
        if (!isOre(material)) return;
        if (!allowedGamemodes.contains(player.getGameMode())) return;

        UUID playerId = player.getUniqueId();
        MiningSession session = sessions.get(playerId);
        if (session == null) {
            Location location = player.getLocation().clone();
            session = new MiningSession(playerId, player.getName(), location, durationSeconds);
            sessions.put(playerId, session);
            long ticks = Math.max(1L, session.windowSeconds * 20L);
            session.task = plugin.getServer().getScheduler().runTaskLater(plugin,
                    () -> finishSession(playerId), ticks);
        }
        session.counts.merge(material, 1, Integer::sum);
    }

    private void finishSession(UUID playerId) {
        MiningSession session = sessions.remove(playerId);
        if (session == null || session.counts.isEmpty()) return;

        try {
            int total = 0;
            for (int count : session.counts.values()) total += count;
            String breakdown = formatOreCounts(session.counts);
            Location loc = session.location;
            String world = loc == null || loc.getWorld() == null ? "?" : loc.getWorld().getName();
            double x = loc == null ? 0 : loc.getX();
            double y = loc == null ? 0 : loc.getY();
            double z = loc == null ? 0 : loc.getZ();

            totalSessions++;
            lastSessionAt = System.currentTimeMillis();
            lastSessionPlayer = session.playerName;

            String line = String.format(
                    "[%s] %s | total=%d | ores=%s | window=%ds | world=%s | x=%.1f y=%.1f z=%.1f",
                    TS.format(new Date()), session.playerName, total, breakdown,
                    session.windowSeconds, world, x, y, z);

            if (logToFile) {
                ensureLogFile();
                append(line);
            }
            emit(session, total, breakdown, world, loc);
        } catch (Exception e) {
            ConsoleLogger.warn("[XrayLogger] Failed to log mining session of "
                    + session.playerName + ": " + e.getMessage());
        }
    }

    /** Sorts ore counts by material name and formats them as {@code name xN, ...}. */
    static String formatOreCounts(Map<Material, Integer> counts) {
        List<String> parts = new ArrayList<>();
        counts.entrySet().stream()
                .sorted((a, b) -> a.getKey().name().compareTo(b.getKey().name()))
                .forEach(entry -> parts.add(
                        entry.getKey().name().toLowerCase(Locale.ROOT) + " x" + entry.getValue()));
        return String.join(", ", parts);
    }

    private void emit(MiningSession session, int total, String breakdown,
                      String world, Location loc) {
        int x = loc == null ? 0 : (int) Math.floor(loc.getX());
        int y = loc == null ? 0 : (int) Math.floor(loc.getY());
        int z = loc == null ? 0 : (int) Math.floor(loc.getZ());
        String dimension = "minecraft:overworld";
        if (loc != null && loc.getWorld() != null) {
            dimension = loc.getWorld().getKey().asString();
        }
        String tpCommand = "/execute in " + dimension + " run tp @s " + x + " " + y + " " + z;
        String details = String.format(" (world=%s, x=%d y=%d z=%d)", world, x, y, z);

        Component message = Component.text("[XRAY] ", NamedTextColor.DARK_AQUA)
                .append(Component.text(session.playerName, NamedTextColor.YELLOW))
                .append(Component.text(" mined " + total + " ore(s) in "
                        + session.windowSeconds + "s: ", NamedTextColor.WHITE))
                .append(Component.text(breakdown, NamedTextColor.GRAY))
                .append(Component.text(details, NamedTextColor.DARK_GRAY))
                .clickEvent(ClickEvent.runCommand(tpCommand))
                .hoverEvent(HoverEvent.showText(Component.text("Click to teleport", NamedTextColor.GREEN)));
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
            ConsoleLogger.warn("[XrayLogger] Write failed: " + e.getMessage());
        }
    }

    private static final class MiningSession {
        private final UUID playerId;
        private final String playerName;
        private final Location location;
        private final int windowSeconds;
        private final Map<Material, Integer> counts = new EnumMap<>(Material.class);
        private BukkitTask task;

        private MiningSession(UUID playerId, String playerName, Location location, int windowSeconds) {
            this.playerId = playerId;
            this.playerName = playerName;
            this.location = location;
            this.windowSeconds = windowSeconds;
        }
    }
}
