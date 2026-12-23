package com.ultimateimprovements.chat;

import com.ultimateimprovements.command.CommandOutcomeTracker;
import com.ultimateimprovements.core.Main;
import com.ultimateimprovements.database.LoggerStateStore;
import com.ultimateimprovements.database.DatabaseManager;
import com.ultimateimprovements.logs.ActionLogStore;
import com.ultimateimprovements.logs.LogType;
import com.ultimateimprovements.util.ConsoleLogger;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * CmdLogger — records the commands of watched players ({@code /ui logs cmd …}).
 *
 * <p>Mirrors the feature set of the creative-tab packet logger
 * ({@code /ui logs ctp}): runtime on/off switch, watch list, delivery target
 * (console, permission holders or both) and statistics. The watched player,
 * the target and the module master switch are described below.</p>
 *
 * <p>Every logged command produces one line:</p>
 * <pre>
 * [CMD] &lt;player&gt; uses /command args
 * </pre>
 * <ul>
 *   <li><b>/ui commands</b> — the real outcome is delivered by Core's
 *       {@link CommandOutcomeTracker} (the /ui dispatcher never throws for
 *       usage/permission failures, so exceptions alone could not detect them).
 *       A failing dispatch adds a second line:
 *       <pre>
 *     with error: unknown subcommand: foo
 *     but don't have permission
 *       </pre></li>
 *   <li><b>other commands</b> — just the "uses" line: what the player typed,
 *       without outcome guessing.</li>
 * </ul>
 *
 * <p>The runtime on/off switch, delivery target and watch-list rules are
 * persisted in the shared SQLite {@code ui_state} table. Existing installations
 * migrate the previous {@code cmdlog_meta.enabled} value automatically. The
 * config-side master switch and defaults live in {@code UI-Other.toml} under
 * {@code [features.command_log]}.</p>
 */
public final class CmdLogger implements Listener {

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

    private static final String DB_KEY = "enabled";
    private static final String STATE_NAMESPACE = "logger_cmd";

    private static CmdLogger instance;

    /** Config: master switch (on by default). */
    private static boolean moduleEnabled = true;
    private static Target configTarget = Target.CONSOLE;
    private static String receivePermission = "ui.cmdlog.receive";

    private final Main plugin;

    // ── runtime state (watch list/target not persisted; toggle persisted) ──
    private volatile boolean enabled = false;
    private Target target = Target.CONSOLE;
    private boolean targetInitialized = false;
    private boolean allPlayers = false;
    private final Map<UUID, String> watched = new LinkedHashMap<>();
    private final Set<UUID> excluded = new LinkedHashSet<>();

    // ── statistics ──
    private long totalCommands = 0;
    private long lastCommandAt = 0;
    private String lastCommandPlayer = null;

    private CmdLogger(Main plugin) {
        this.plugin = plugin;
    }

    // =========================
    // LIFECYCLE
    // =========================

    /** Initializes the logger: loads config/state from DB and registers the listeners. */
    public static CmdLogger init(Main plugin) {
        // A re-enable (e.g. after /ui reload) must not leave the old instance's
        // listeners behind — they were registered under UI-Core's plugin handle,
        // so UIChat's own HandlerList.unregisterAll(this) does not remove them.
        if (instance != null) {
            org.bukkit.event.HandlerList.unregisterAll(instance);
        }
        instance = new CmdLogger(plugin);
        reloadConfig();
        instance.loadFromDb();
        plugin.getServer().getPluginManager().registerEvents(instance, plugin);

        // /ui commands report their real outcome through the Core-side tracker
        // (no permission, unknown subcommand, subcommand-reported errors).
        CommandOutcomeTracker.setListener(
                (sender, command, outcome, detail) -> {
                    CmdLogger logger = instance;
                    if (logger != null) logger.handleUiOutcome(sender, command, outcome, detail);
                });

        return instance;
    }

    /** Unregisters listeners and detaches the /ui outcome listener. */
    public static void shutdown() {
        if (instance != null) {
            org.bukkit.event.HandlerList.unregisterAll(instance);
            instance = null;
        }
        CommandOutcomeTracker.clearListener();
    }

    /** Re-reads {@code [features.command_log]} from the config. */
    public static void reloadConfig() {
        var cfg = Main.getInstance().getConfig()
                .getConfigurationSection("features.command_log");
        if (cfg == null) {
            moduleEnabled = true;
            configTarget = Target.CONSOLE;
            receivePermission = "ui.cmdlog.receive";
            ConsoleLogger.warn("[CmdLog] No config section "
                    + "'features.command_log' found, using defaults");
            return;
        }

        moduleEnabled = cfg.getBoolean("enabled", true);
        Target parsed = Target.parse(cfg.getString("target", "console"));
        configTarget = parsed == null ? Target.CONSOLE : parsed;
        receivePermission = cfg.getString("receive_permission", "ui.cmdlog.receive");

        CmdLogger mgr = instance;
        if (mgr != null && !mgr.targetInitialized) {
            mgr.target = configTarget;
        }

        ConsoleLogger.info("[CmdLog] Config reloaded: enabled=" + moduleEnabled
                + " target=" + configTarget.id()
                + " receivePermission=" + receivePermission);
    }

    public static CmdLogger getInstance() {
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
        this.target = target == null ? Target.CONSOLE : target;
        this.targetInitialized = true;
        persistState();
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

    public long getTotalCommands() {
        return totalCommands;
    }

    public long getLastCommandAt() {
        return lastCommandAt;
    }

    public String getLastCommandPlayer() {
        return lastCommandPlayer;
    }

    // =========================
    // 💾 DB PERSISTENCE
    // =========================

    private void loadFromDb() {
        LoggerStateStore.Snapshot state = LoggerStateStore.load(
                STATE_NAMESPACE, false, configTarget.id());

        enabled = state.persisted() ? state.enabled() : loadLegacyEnabled();
        target = state.targetOverridden() ? Target.parse(state.target()) : configTarget;
        if (target == null) target = configTarget;
        targetInitialized = state.targetOverridden();
        allPlayers = state.allPlayers();
        watched.putAll(state.watched());
        excluded.addAll(state.excluded());

        // Migrate the legacy toggle on the first startup after this upgrade.
        if (!state.persisted() && enabled) persistState();
    }

    private boolean loadLegacyEnabled() {
        try (Connection con = DatabaseManager.getConnection();
             PreparedStatement st = con.prepareStatement(
                     "SELECT value FROM cmdlog_meta WHERE key = ?")) {
            st.setString(1, DB_KEY);
            try (ResultSet rs = st.executeQuery()) {
                return rs.next() && "true".equalsIgnoreCase(rs.getString(1));
            }
        } catch (Exception e) {
            ConsoleLogger.warn("[CmdLog] Failed to load legacy state from DB: " + e.getMessage());
            return false;
        }
    }

    private void persistState() {
        LoggerStateStore.save(STATE_NAMESPACE, new LoggerStateStore.Snapshot(
                enabled, target.id(), targetInitialized, allPlayers,
                watched, excluded, true));
    }

    // =========================
    // 🔍 COMMAND LOGGING
    // =========================

    /** Logs every command of a watched player at MONITOR (after cancel checks). */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerCommand(PlayerCommandPreprocessEvent event) {
        if (!isLoggingOn()) return;

        Player player = event.getPlayer();
        if (!isWatched(player)) return;

        String command = extractCommand(event.getMessage());
        if (command == null) return;

        // Don't log our own toggle command — avoid a feedback loop
        if (isOwnToggle(command)) return;

        // /ui commands: the "uses" line here; the real outcome (error / no
        // permission) arrives via handleUiOutcome from the Core-side tracker.
        // Other commands: just the "uses" line — what the player typed.
        log(player, command);
    }

    /**
     * Receives the real outcome of a /ui dispatch from
     * {@link CommandOutcomeTracker} and adds the failure detail line.
     * For SUCCESS nothing is added — the command went through.
     */
    private void handleUiOutcome(org.bukkit.command.CommandSender sender, String command,
                                 CommandOutcomeTracker.Outcome outcome, String detail) {
        if (!isLoggingOn()) return;
        if (!(sender instanceof Player player)) return;
        if (!isWatched(player)) return;

        String line2 = switch (outcome) {
            case NO_PERMISSION -> "but don't have permission";
            case UNKNOWN_COMMAND -> "with error: unknown subcommand: " + detail;
            case FAILED, ERROR -> "with error: " + detail;
            case SUCCESS -> null;
        };
        if (line2 == null) return;

        ActionLogStore.insert(LogType.CMD, player.getName(),
                player.getName() + " " + line2);

        Component message = Component.text("[CMD] ", NamedTextColor.DARK_AQUA)
                .append(Component.text(player.getName(), NamedTextColor.YELLOW))
                .append(Component.text(" " + line2, NamedTextColor.RED));
        sendToTargets(message);
    }

    // =========================
    // 📣 OUTPUT
    // =========================

    private void log(Player player, String command) {
        totalCommands++;
        lastCommandAt = System.currentTimeMillis();
        lastCommandPlayer = player.getName();

        ActionLogStore.insert(LogType.CMD, player.getName(),
                player.getName() + " uses /" + command);

        Component message = Component.text("[CMD] ", NamedTextColor.DARK_AQUA)
                .append(Component.text(player.getName(), NamedTextColor.YELLOW))
                .append(Component.text(" uses ", NamedTextColor.GRAY))
                .append(Component.text("/" + command, NamedTextColor.WHITE));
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

    // =========================
    // 🔧 HELPERS
    // =========================

    /** "/cmd args" → "cmd args"; null if there is no command. */
    private static String extractCommand(String message) {
        if (message == null) return null;
        String cmd = message.strip();
        if (cmd.isEmpty() || cmd.charAt(0) != '/') return null;
        cmd = cmd.substring(1).strip();
        return cmd.isEmpty() ? null : cmd;
    }

    /** True for {@code /ui logs …} (plus the long root alias). */
    private static boolean isOwnToggle(String command) {
        String[] parts = command.split("\\s+");
        String root = parts[0].toLowerCase(Locale.ROOT);
        if (!root.equals("ui") && !root.equals("ultimateimprovements")) return false;
        if (parts.length < 2) return false;
        String sub = parts[1].toLowerCase(Locale.ROOT);
        return sub.equals("logs");
    }

}
