package com.ultimateimprovements.punish;

import com.ultimateimprovements.core.Main;
import com.ultimateimprovements.core.hooks.CoreHooks;
import com.ultimateimprovements.database.LoggerStateStore;
import com.ultimateimprovements.logs.LoggerMode;
import com.ultimateimprovements.util.ConsoleLogger;
import com.ultimateimprovements.util.MessageUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Punishment logger — live {@code /ui logs punish} output with the same
 * runtime controls as the other loggers: on/off switch, delivery target
 * (console, admins or both), watch-list mode (whitelist/blacklist) and a
 * persisted player list. Unlike the other loggers, the defaults are enabled,
 * target {@code both} and mode {@code blacklist} with an empty list, so every
 * punishment is logged out of the box.
 *
 * <p>State is persisted in the shared {@code ui_state} table through
 * {@link LoggerStateStore} under the {@code logger_punish} namespace.</p>
 */
public final class PunishLogger {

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

    private static final String STATE_NAMESPACE = "logger_punish";

    private static Main plugin;
    private static PunishLogger instance;

    /** Config: master switch (on by default). */
    private static boolean moduleEnabled = true;
    private static Target configTarget = Target.BOTH;
    private static String receivePermission = "ui.punishlog.receive";

    // ── runtime state (persisted through LoggerStateStore) ──
    private volatile boolean enabled = true;
    private Target target = Target.BOTH;
    private boolean targetInitialized = false;
    private LoggerMode mode = LoggerMode.BLACKLIST;
    private final Map<UUID, String> watched = new LinkedHashMap<>();

    // ── statistics ──
    private long totalEvents = 0;
    private long lastEventAt = 0;
    private String lastEventPlayer = null;

    private PunishLogger() {}

    // =========================
    // LIFECYCLE
    // =========================

    public static PunishLogger init(Main plugin) {
        PunishLogger.plugin = plugin;
        instance = new PunishLogger();
        reloadConfig();
        instance.loadFromDb();
        CoreHooks.setPunishLogSink(new CoreHooks.PunishLogSink() {
            @Override
            public void emit(String playerUuid, String playerName, String miniMessage) {
                PunishLogger.emit(playerUuid, playerName, miniMessage);
            }

            @Override
            public void record(String action, String type, String playerUuid, String playerName,
                               String actor, String reason, String miniMessage) {
                PunishLogger.record(action, type, playerUuid, playerName, actor, reason, miniMessage);
            }
        });
        ConsoleLogger.info("[PunishLogger] Initialized. moduleEnabled=" + moduleEnabled
                + " target=" + instance.target.id() + " mode=" + instance.mode.id()
                + " enabled=" + instance.enabled);
        return instance;
    }

    public static void shutdown() {
        CoreHooks.setPunishLogSink(null);
        instance = null;
    }

    public static void reloadConfig() {
        if (plugin == null) return;
        var cfg = plugin.getConfig().getConfigurationSection("punish_logger");
        if (cfg == null) {
            moduleEnabled = true;
            configTarget = Target.BOTH;
            receivePermission = "ui.punishlog.receive";
            ConsoleLogger.warn("[PunishLogger] No config section 'punish_logger' found, using defaults");
            return;
        }
        moduleEnabled = cfg.getBoolean("enabled", true);
        Target parsed = Target.parse(cfg.getString("target", "both"));
        configTarget = parsed == null ? Target.BOTH : parsed;
        receivePermission = cfg.getString("receive_permission", "ui.punishlog.receive");

        PunishLogger mgr = instance;
        if (mgr != null && !mgr.targetInitialized) {
            mgr.target = configTarget;
        }
        ConsoleLogger.info("[PunishLogger] Config reloaded: enabled=" + moduleEnabled
                + " target=" + configTarget.id()
                + " receivePermission=" + receivePermission);
    }

    public static PunishLogger getInstance() {
        return instance;
    }

    public static boolean isModuleEnabled() {
        return moduleEnabled;
    }

    public static String getReceivePermission() {
        return receivePermission;
    }

    public boolean isLoggingOn() {
        return enabled && moduleEnabled;
    }

    public void setLoggingOn(boolean on) {
        this.enabled = on;
        persistState();
    }

    public Target getTarget() {
        return target;
    }

    public void setTarget(Target target) {
        this.target = target == null ? Target.BOTH : target;
        this.targetInitialized = true;
        persistState();
    }

    public LoggerMode getMode() {
        return mode;
    }

    public void setMode(LoggerMode mode) {
        this.mode = mode == null ? LoggerMode.BLACKLIST : mode;
        persistState();
    }

    // =========================
    // WATCH LIST
    // =========================

    public int watchedCount() {
        return watched.size();
    }

    public List<String> watchedNames() {
        List<String> names = new ArrayList<>(watched.values());
        names.sort(String.CASE_INSENSITIVE_ORDER);
        return names;
    }

    public ChangeResult addPlayer(String name) {
        OfflinePlayer offline = resolvePlayer(name);
        if (offline == null) return ChangeResult.NOT_FOUND;

        UUID id = offline.getUniqueId();
        if (watched.containsKey(id)) return ChangeResult.ALREADY;
        watched.put(id, displayName(offline, name));
        persistState();
        return ChangeResult.OK;
    }

    public ChangeResult removePlayer(String name) {
        OfflinePlayer offline = resolvePlayer(name);
        if (offline == null) return ChangeResult.NOT_FOUND;

        UUID id = offline.getUniqueId();
        if (watched.remove(id) == null) return ChangeResult.NOT_LISTED;
        persistState();
        return ChangeResult.OK;
    }

    public void addAll() {
        watched.clear();
        for (Player player : Bukkit.getOnlinePlayers()) {
            watched.put(player.getUniqueId(), player.getName());
        }
        persistState();
    }

    public void removeAll() {
        watched.clear();
        persistState();
    }

    private boolean isListed(String playerUuid, String playerName) {
        if (playerUuid != null) {
            try {
                if (watched.containsKey(UUID.fromString(playerUuid))) return true;
            } catch (IllegalArgumentException ignored) {
                // legacy offline:<name> uuid — fall back to the name match
            }
        }
        if (playerName != null) {
            for (String listed : watched.values()) {
                if (playerName.equalsIgnoreCase(listed)) return true;
            }
        }
        return false;
    }

    private boolean isWatched(String playerUuid, String playerName) {
        return mode.includes(isListed(playerUuid, playerName));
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

    public long getTotalEvents() {
        return totalEvents;
    }

    public long getLastEventAt() {
        return lastEventAt;
    }

    public String getLastEventPlayer() {
        return lastEventPlayer;
    }

    // =========================
    // DB PERSISTENCE
    // =========================

    private void loadFromDb() {
        LoggerStateStore.Snapshot state = LoggerStateStore.load(
                STATE_NAMESPACE, true, configTarget.id(), LoggerMode.BLACKLIST);
        enabled = state.persisted() ? state.enabled() : true;
        target = state.targetOverridden() ? Target.parse(state.target()) : configTarget;
        if (target == null) target = configTarget;
        targetInitialized = state.targetOverridden();
        mode = state.mode() == null ? LoggerMode.BLACKLIST : state.mode();
        watched.putAll(state.watched());
        // Persist the normalized state (also writes the default blacklist mode
        // on a fresh install, or migrates a legacy snapshot).
        persistState();
    }

    private void persistState() {
        LoggerStateStore.save(STATE_NAMESPACE, new LoggerStateStore.Snapshot(
                enabled, target.id(), targetInitialized, false,
                watched, Set.of(), true, mode));
    }

    // =========================
    // OUTPUT
    // =========================

    /**
     * True when the punishment event for this player should be recorded and
     * emitted: the logger is on and the player matches the current list mode.
     * Returns true before initialization so DB history is never lost.
     */
    public static boolean shouldLogPlayer(String playerUuid, String playerName) {
        PunishLogger logger = instance;
        if (logger == null) return true;
        return logger.isLoggingOn() && logger.isWatched(playerUuid, playerName);
    }

    /** Emits one punishment log line to the configured target(s). */
    public static void emit(String playerUuid, String playerName, String miniMessage) {
        PunishLogger logger = instance;
        if (logger == null || miniMessage == null) return;
        logger.emitInternal(playerUuid, playerName, miniMessage);
    }

    /**
     * Appends one persistent punishment log event and emits its live line.
     * Used by CoreHooks.recordPunishLog for events owned by other addons
     * (such as AI usage blocks from UI-AI).
     */
    public static void record(String actionRaw, String typeRaw, String playerUuid,
                              String playerName, String actor, String reason,
                              String miniMessage) {
        PunishLogger logger = instance;
        if (logger == null) return;
        PunishmentManager.LogAction action = PunishmentManager.LogAction.parse(actionRaw);
        PunishmentManager.PunishType type = parsePunishType(typeRaw);
        if (action != null && type != null) {
            PunishmentManager.appendLogEvent(action, type, playerUuid, playerName, actor, reason);
        }
        if (miniMessage != null) {
            logger.emitInternal(playerUuid, playerName, miniMessage);
        }
    }

    private static PunishmentManager.PunishType parsePunishType(String raw) {
        if (raw == null) return null;
        try {
            return PunishmentManager.PunishType.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private void emitInternal(String playerUuid, String playerName, String miniMessage) {
        if (!isLoggingOn()) return;
        if (!isWatched(playerUuid, playerName)) return;

        totalEvents++;
        lastEventAt = System.currentTimeMillis();
        lastEventPlayer = playerName == null ? "?" : playerName;

        Component message = Component.text("[PUNISH] ", NamedTextColor.DARK_RED)
                .append(MessageUtil.parse(miniMessage));
        sendToTargets(message);
    }

    private void sendToTargets(Component message) {
        Target current = target == null ? Target.BOTH : target;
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
}
