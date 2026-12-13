package com.ultimateimprovements.mechanics.security.check;

import com.ultimateimprovements.config.MessagesManager;
import com.ultimateimprovements.core.api.CheckBridge;
import com.ultimateimprovements.core.Main;
import com.ultimateimprovements.database.DatabaseManager;
import com.ultimateimprovements.mechanics.security.consolelockdown.ConsoleLockdownManager;
import com.ultimateimprovements.util.MessageUtil;
import com.ultimateimprovements.util.ConsoleLogger;
import com.ultimateimprovements.util.PlayerState;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Anti-cheat check manager.
 * <p>
 * Stores pairs (inspector → suspect). On the inspector's quit the check is
 * ended automatically; on the suspect's quit it is paused and resumed on
 * reconnect. The checked player is frozen (cannot move/interact/etc.).
 * <p>
 * Active checks are persisted to the DB ({@code active_checks}) so they survive
 * a server restart and resume when the players log back in.
 */
public class CheckManager {

    private static final long PERSISTED_CHECK_MAX_AGE_MS = 7L * 24 * 60 * 60 * 1000; // 7 days

    /** Inspector name stored for console / RCON initiated checks. */
    public static final String CONSOLE_INSPECTOR_NAME = "Console";

    /** Default allow-list while frozen: the check chat channel only. */
    private static final List<String> DEFAULT_COMMAND_WHITELIST = List.of("ui chatchnl *");
    /** Default timeout of a console-started check. */
    private static final long DEFAULT_CONSOLE_TIMEOUT_MS = 30L * 60 * 1000; // 30 minutes

    /** How often the timeout deadlines are re-checked. */
    private static final long TIMEOUT_TICK_INTERVAL = 20L; // 1 second

    private static CheckManager instance;

    /** Commands a frozen player may still run (from {@code check.command_whitelist}). */
    private static volatile List<String> commandWhitelist = DEFAULT_COMMAND_WHITELIST;
    /** How long a console-started check may last (0 = no timeout). */
    private static volatile long consoleTimeoutMs = DEFAULT_CONSOLE_TIMEOUT_MS;

    /**
     * Synthetic inspector ids created by console / RCON. They are never online
     * players, so teleport/return logic is skipped for them. Multiple console
     * checks may run at once — each gets its own id.
     */
    private static final Set<UUID> consoleInspectors = ConcurrentHashMap.newKeySet();

    /** Identity of whoever started a check: a real player or console/RCON. */
    private record InspectorRef(UUID id, String name, Player player) {}

    private static boolean isConsoleInspector(UUID inspectorId) {
        return consoleInspectors.contains(inspectorId);
    }

    // inspector UUID → suspect UUID
    private final Map<UUID, UUID> activeChecks = new ConcurrentHashMap<>();

    // suspect UUID → inspector UUID (reverse index)
    private final Map<UUID, UUID> suspectToInspector = new ConcurrentHashMap<>();

    // inspector UUID → original location (to return to after the check)
    private final Map<UUID, Location> inspectorLocations = new ConcurrentHashMap<>();

    // suspect UUID → saved pre-freeze state (restored when the check ends)
    private final Map<UUID, PlayerState> frozenStates = new ConcurrentHashMap<>();

    // suspect UUID → inspector name (to restore the title on reconnect/restart)
    private final Map<UUID, String> suspectInspectorNames = new ConcurrentHashMap<>();

    // inspector UUID → deadline (epoch millis) of a console-started check
    private final Map<UUID, Long> checkDeadlines = new ConcurrentHashMap<>();

    // Repeating task that ends console checks whose deadline has passed
    private BukkitTask timeoutTask;

    private CheckManager() {}

    public static void init() {
        // A soft reload re-initialises this manager in place; stop the previous
        // timeout task so it does not keep scanning the abandoned maps.
        if (instance != null && instance.timeoutTask != null) {
            instance.timeoutTask.cancel();
            instance.timeoutTask = null;
        }
        instance = new CheckManager();
        reloadConfig();
        instance.loadPersistedChecks();
        instance.startTimeoutTask();
        // Bridge so the chat module (UI-Chat) can route the [C] check channel
        // to the inspector without depending on UI-Other.
        CheckBridge.register(new CheckBridge() {
            @Override
            public Player getInspector(Player suspect) {
                return CheckManager.getInspector(suspect);
            }

            @Override
            public CommandSender getInspectorSender(Player suspect) {
                return CheckManager.getInspectorSender(suspect);
            }

            @Override
            public boolean isBeingChecked(Player player) {
                return CheckManager.isBeingChecked(player);
            }
        });
        ConsoleLogger.info("[CheckManager] ✔ Initialized.");
    }

    /** Re-reads the allow-list and the console-check timeout from the config. */
    public static void reloadConfig() {
        Main plugin = Main.getInstance();
        if (plugin == null) return;

        List<String> configured = plugin.getConfig().getStringList("check.command_whitelist");
        commandWhitelist = configured == null ? DEFAULT_COMMAND_WHITELIST : List.copyOf(configured);

        String rawTimeout = plugin.getConfig().getString("check.console_timeout", "30m");
        long parsed = ConsoleLockdownManager.parseTimeToMillis(rawTimeout);
        if (parsed < 0) {
            ConsoleLogger.warn("[CheckManager] Invalid check.console_timeout '"
                    + rawTimeout + "' — expected <number><s|m|h|d>; using 30m.");
            parsed = DEFAULT_CONSOLE_TIMEOUT_MS;
        }
        consoleTimeoutMs = parsed;
    }

    /** @return true when a frozen player is allowed to run this command. */
    static boolean isCommandAllowed(String rawCommand) {
        return CheckCommandMatcher.matches(rawCommand, commandWhitelist);
    }

    private void startTimeoutTask() {
        timeoutTask = new BukkitRunnable() {
            @Override
            public void run() {
                processTimeouts();
            }
        }.runTaskTimer(Main.getInstance(), TIMEOUT_TICK_INTERVAL, TIMEOUT_TICK_INTERVAL);
    }

    /**
     * Ends every console-started check whose deadline has passed. The deadline
     * is persisted in the DB, so a restart does not reset the timer: an already
     * expired check is ended on the first tick after startup.
     */
    private void processTimeouts() {
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, UUID> entry : new ArrayList<>(activeChecks.entrySet())) {
            UUID inspectorId = entry.getKey();
            Long deadline = checkDeadlines.get(inspectorId);
            if (deadline == null || deadline <= 0 || now < deadline) continue;
            // The check may have been ended/replaced while iterating.
            if (!entry.getValue().equals(activeChecks.get(inspectorId))) continue;
            timeoutCheck(inspectorId, entry.getValue());
        }
    }

    public static CheckManager getInstance() {
        return instance;
    }

    // =========================
    // START CHECK
    // =========================
    public static boolean startCheck(Player inspector, Player suspect) {
        return startCheck(new InspectorRef(inspector.getUniqueId(), inspector.getName(), inspector),
                inspector, suspect, 0L);
    }

    /**
     * Console / RCON starts a check without a player inspector. The suspect is
     * frozen exactly like a player-run check; there is no inspector teleport or
     * return trip, and the suspect is told the inspector is "Console". Because
     * the console cannot end a check from chat, every console check gets a
     * deadline ({@code check.console_timeout}) and is ended automatically with
     * the reason "Time out" when it passes.
     */
    public static boolean startConsoleCheck(CommandSender console, Player suspect) {
        InspectorRef ref = new InspectorRef(UUID.randomUUID(), CONSOLE_INSPECTOR_NAME, null);
        consoleInspectors.add(ref.id());
        long timeoutAt = consoleTimeoutMs > 0 ? System.currentTimeMillis() + consoleTimeoutMs : 0L;
        boolean started = startCheck(ref, console, suspect, timeoutAt);
        if (!started) consoleInspectors.remove(ref.id());
        return started;
    }

    private static boolean startCheck(InspectorRef inspector, CommandSender reply, Player suspect,
                                      long timeoutAt) {
        if (instance == null) return false;
        if (inspector.player() != null && inspector.player().equals(suspect)) {
            reply.sendMessage(MessageUtil.parse(msg("start.cannot_check_self", "<red>❌ You cannot check yourself!</red>")));
            return false;
        }
        if (instance.activeChecks.containsKey(inspector.id())) {
            reply.sendMessage(MessageUtil.parse(msg("start.already_checking",
                    "<red>❌ You already have an active check!</red>")));
            return false;
        }
        if (instance.suspectToInspector.containsKey(suspect.getUniqueId())) {
            reply.sendMessage(MessageUtil.parse(msg("start.already_checked",
                    "<red>❌ This player is already being checked!</red>")));
            return false;
        }

        UUID inspectorId = inspector.id();
        UUID suspectId = suspect.getUniqueId();

        instance.activeChecks.put(inspectorId, suspectId);
        instance.suspectToInspector.put(suspectId, inspectorId);

        // Save inspector's location and teleport to suspect (players only)
        if (inspector.player() != null) {
            instance.inspectorLocations.put(inspectorId, inspector.player().getLocation());
            inspector.player().teleport(suspect.getLocation());
        }

        // Freeze suspect (saving the pre-freeze state)
        PlayerState preFreeze = PlayerState.capture(suspect);
        instance.frozenStates.put(suspectId, preFreeze);
        persistFrozenState(suspectId, preFreeze);
        PlayerState.freeze(suspect);

        // Save inspector name for rejoin/restart
        instance.suspectInspectorNames.put(suspectId, inspector.name());

        // Deadline of a console-started check (0 = no timeout)
        if (timeoutAt > 0) instance.checkDeadlines.put(inspectorId, timeoutAt);

        // Persist the check so it survives a restart
        persistCheck(inspector, suspect, timeoutAt);

        // Send the persistent title
        sendCheckTitle(suspect, inspector.name());

        // Chat instructions
        suspect.sendMessage("");
        suspect.sendMessage(MessageUtil.parse(msg("suspect.title", "<dark_red>❌ <red>Verification")));
        suspect.sendMessage(MessageUtil.parse(msg("suspect.separator", "<gray>━━━━━━━━━━━━━━━━━━━━━")));
        suspect.sendMessage(MessageUtil.parse(msg("suspect.inspector", "<white>Inspector: <yellow>%inspector%")
                .replace("%inspector%", inspector.name())));
        suspect.sendMessage("");
        suspect.sendMessage(MessageUtil.parse(msg("suspect.no_move", "<gray>You cannot move or interact with anything")));
        suspect.sendMessage(MessageUtil.parse(msg("suspect.until_done", "<gray>until the check is complete.")));
        suspect.sendMessage("");
        suspect.sendMessage(MessageUtil.parse(msg("suspect.mod_info", "<gray>If you have any prohibited modifications —")));
        suspect.sendMessage(MessageUtil.parse(msg("suspect.disable_now", "<gray>disable them now. It is in your best interest.")));
        suspect.sendMessage(MessageUtil.parse(msg("suspect.separator", "<gray>━━━━━━━━━━━━━━━━━━━━━")));
        suspect.sendMessage("");

        // Notify inspector
        reply.sendMessage(MessageUtil.parse(msg("inspector.started", "<green>✔</green> <white>Check started for</white> <yellow>%suspect%</yellow><white>.</white>")
                .replace("%suspect%", suspect.getName())));
        reply.sendMessage(MessageUtil.parse(msg("inspector.howto", "<gray>Use </gray><white>/ui uncheck %suspect%</white><gray> when finished.</gray>")
                .replace("%suspect%", suspect.getName())));
        if (inspector.player() == null && timeoutAt > 0) {
            reply.sendMessage(MessageUtil.parse(msg("inspector.timeout_info",
                            "<gray>This console check ends automatically after</gray> <yellow>%time%</yellow><gray>.</gray>")
                    .replace("%time%", formatTimeout(consoleTimeoutMs))));
        }

        ConsoleLogger.info(
                "[CheckManager] " + inspector.name() + " started checking " + suspect.getName());
        return true;
    }

    // =========================
    // END CHECK
    // =========================
    public static boolean endCheck(Player inspector, Player suspect) {
        if (instance == null) return false;
        return endCheckInternal(inspector.getUniqueId(), inspector, suspect);
    }

    /** Console / RCON ends the check of {@code suspect}, whoever started it. */
    public static boolean endCheckFromConsole(CommandSender console, Player suspect) {
        if (instance == null) return false;
        UUID inspectorId = instance.suspectToInspector.get(suspect.getUniqueId());
        if (inspectorId == null) {
            console.sendMessage(MessageUtil.parse(msg("end.not_checking",
                    "<red>❌ That player is not being checked!</red>")));
            return false;
        }
        return endCheckInternal(inspectorId, console, suspect);
    }

    private static boolean endCheckInternal(UUID inspectorId, CommandSender reply, Player suspect) {
        UUID suspectId = suspect.getUniqueId();

        UUID storedSuspect = instance.activeChecks.get(inspectorId);
        if (storedSuspect == null || !storedSuspect.equals(suspectId)) {
            reply.sendMessage(MessageUtil.parse(msg("end.not_checking", "<red>❌ You are not checking this player!</red>")));
            return false;
        }

        String inspectorName = instance.suspectInspectorNames.getOrDefault(suspectId, CONSOLE_INSPECTOR_NAME);
        Player inspector = isConsoleInspector(inspectorId) ? null : Bukkit.getPlayer(inspectorId);

        removeCheckState(inspectorId, suspectId);
        returnInspector(inspectorId, inspector);
        finishSuspect(suspect, suspectId, inspectorName, EndReason.COMPLETED);
        notifyEnd(reply, inspector, suspect.getName(), EndReason.COMPLETED);

        ConsoleLogger.info(
                "[CheckManager] " + inspectorName + " ended check for " + suspect.getName());
        return true;
    }

    /** Why a check ended — decides which messages the suspect receives. */
    private enum EndReason { COMPLETED, TIMEOUT }

    /** Removes every in-memory and DB trace of one check. */
    private static void removeCheckState(UUID inspectorId, UUID suspectId) {
        instance.activeChecks.remove(inspectorId);
        instance.suspectToInspector.remove(suspectId);
        instance.suspectInspectorNames.remove(suspectId);
        instance.checkDeadlines.remove(inspectorId);
        consoleInspectors.remove(inspectorId);
        removePersistedCheck(inspectorId);
    }

    /** Teleports a player inspector back to their pre-check location. */
    private static void returnInspector(UUID inspectorId, Player inspector) {
        Location originalLoc = instance.inspectorLocations.remove(inspectorId);
        if (originalLoc != null && inspector != null && inspector.isOnline()) {
            inspector.teleport(originalLoc);
            inspector.sendMessage(MessageUtil.parse(msg("inspector.returned", "<gray>You have been teleported back to your original location.</gray>")));
        }
    }

    /**
     * Unfreezes the suspect (when online) and sends the outcome. Timeouts show
     * the "Time out" reason so the player can tell a timeout from a normal
     * completion.
     */
    private static void finishSuspect(Player suspect, UUID suspectId, String inspectorName, EndReason reason) {
        clearCheckTitle(suspect);
        clearPersistedFrozenState(suspectId);
        if (suspect == null || !suspect.isOnline()) {
            instance.frozenStates.remove(suspectId);
            return;
        }

        PlayerState.restore(suspect, instance.frozenStates.remove(suspectId));
        suspect.sendMessage("");
        if (reason == EndReason.TIMEOUT) {
            suspect.sendMessage(MessageUtil.parse(msg("suspect.timed_out",
                    "<yellow>⚠ <white><bold>CHECK TIMED OUT!")));
            suspect.sendMessage(MessageUtil.parse(msg("suspect.separator", "<gray>━━━━━━━━━━━━━━━━━━━━━")));
            suspect.sendMessage(MessageUtil.parse(msg("suspect.timeout_reason",
                    "<gray>Reason: <white>Time out</white>")));
            suspect.sendMessage(MessageUtil.parse(msg("suspect.inspector", "<white>Inspector: <yellow>%inspector%")
                    .replace("%inspector%", inspectorName)));
        } else {
            suspect.sendMessage(MessageUtil.parse(msg("suspect.completed", "<green>✔ <white><bold>CHECK COMPLETE!")));
            suspect.sendMessage(MessageUtil.parse(msg("suspect.separator", "<gray>━━━━━━━━━━━━━━━━━━━━━")));
            suspect.sendMessage(MessageUtil.parse(msg("suspect.inspector", "<white>Inspector: <yellow>%inspector%")
                    .replace("%inspector%", inspectorName)));
        }
        suspect.sendMessage(MessageUtil.parse(msg("suspect.separator", "<gray>━━━━━━━━━━━━━━━━━━━━━")));
        suspect.sendMessage("");
    }

    /** Notifies the command source (and a separate player inspector) that the check ended. */
    private static void notifyEnd(CommandSender reply, Player inspector, String suspectName, EndReason reason) {
        String path = reason == EndReason.TIMEOUT ? "inspector.timed_out" : "inspector.ended";
        String fallback = reason == EndReason.TIMEOUT
                ? "<yellow>⏰</yellow> <white>Check for</white> <yellow>%suspect%</yellow> <white>timed out</white> <gray>(reason: Time out)</gray>"
                : "<green>✔</green> <white>Check ended for</white> <yellow>%suspect%</yellow><white>.</white>";
        reply.sendMessage(MessageUtil.parse(msg(path, fallback).replace("%suspect%", suspectName)));
        if (inspector != null && inspector.isOnline() && !inspector.equals(reply)) {
            inspector.sendMessage(MessageUtil.parse(msg(path, fallback).replace("%suspect%", suspectName)));
        }
    }

    /**
     * Ends one console-started check because its deadline has passed. Works for
     * online and offline suspects; the DB row, freeze snapshot and chat channel
     * are all cleared.
     */
    private static void timeoutCheck(UUID inspectorId, UUID suspectId) {
        String inspectorName = instance.suspectInspectorNames.getOrDefault(suspectId, CONSOLE_INSPECTOR_NAME);
        Player inspector = isConsoleInspector(inspectorId) ? null : Bukkit.getPlayer(inspectorId);
        Player suspect = Bukkit.getPlayer(suspectId);
        String suspectName = Bukkit.getOfflinePlayer(suspectId).getName();
        if (suspectName == null) suspectName = suspectId.toString();

        removeCheckState(inspectorId, suspectId);
        returnInspector(inspectorId, inspector);
        finishSuspect(suspect, suspectId, inspectorName, EndReason.TIMEOUT);
        notifyEnd(Bukkit.getConsoleSender(), inspector, suspectName, EndReason.TIMEOUT);

        ConsoleLogger.info("[CheckManager] Check for " + suspectName
                + " timed out after " + formatTimeout(consoleTimeoutMs) + " (reason: Time out)");
    }

    /** Human-readable timeout such as {@code 30m}, {@code 1h 30m} or {@code 1d 2h}. */
    private static String formatTimeout(long millis) {
        long totalSeconds = Math.max(1L, (millis + 999L) / 1000L);
        long days = totalSeconds / 86_400L;
        long hours = (totalSeconds % 86_400L) / 3_600L;
        long minutes = (totalSeconds % 3_600L) / 60L;
        long seconds = totalSeconds % 60L;
        StringBuilder out = new StringBuilder();
        appendDurationUnit(out, days, "d");
        appendDurationUnit(out, hours, "h");
        appendDurationUnit(out, minutes, "m");
        appendDurationUnit(out, seconds, "s");
        return out.length() == 0 ? "0s" : out.toString().trim();
    }

    private static void appendDurationUnit(StringBuilder out, long value, String unit) {
        if (value <= 0) return;
        if (out.length() > 0) out.append(' ');
        out.append(value).append(unit);
    }

    // =========================
    // FORCE END CHECK — end the check without the suspect object (they may be offline)
    // =========================
    public static boolean forceEndCheck(Player inspector) {
        if (instance == null) return false;

        UUID inspectorId = inspector.getUniqueId();
        UUID suspectId = instance.activeChecks.get(inspectorId);
        if (suspectId == null) {
            inspector.sendMessage(MessageUtil.parse(msg("end.no_active", "<red>❌ You don't have an active check!</red>")));
            return false;
        }
        return forceEndInternal(inspectorId, inspector, suspectId);
    }

    /** Console / RCON force-ends the check of {@code suspectName}, whoever started it. */
    public static boolean forceEndCheckFromConsole(CommandSender console, String suspectName) {
        if (instance == null) return false;

        UUID suspectId = findSuspectId(suspectName);
        if (suspectId == null) {
            console.sendMessage(MessageUtil.parse(msg("end.no_active_for",
                            "<red>❌ <white>%player%</white> is not being checked!</red>")
                    .replace("%player%", suspectName)));
            return false;
        }
        UUID inspectorId = instance.suspectToInspector.get(suspectId);
        if (inspectorId == null) {
            console.sendMessage(MessageUtil.parse(msg("end.no_active_for",
                            "<red>❌ <white>%player%</white> is not being checked!</red>")
                    .replace("%player%", suspectName)));
            return false;
        }
        return forceEndInternal(inspectorId, console, suspectId);
    }

    /** Finds an active suspect by nickname (online first, then cached names). */
    private static UUID findSuspectId(String name) {
        if (instance == null || name == null || name.isBlank()) return null;
        Player online = Bukkit.getPlayerExact(name);
        if (online != null && instance.suspectToInspector.containsKey(online.getUniqueId())) {
            return online.getUniqueId();
        }
        for (UUID suspectId : instance.suspectToInspector.keySet()) {
            String cached = Bukkit.getOfflinePlayer(suspectId).getName();
            if (cached != null && cached.equalsIgnoreCase(name)) {
                return suspectId;
            }
        }
        return null;
    }

    private static boolean forceEndInternal(UUID inspectorId, CommandSender reply, UUID suspectId) {
        String inspectorName = instance.suspectInspectorNames.getOrDefault(suspectId, CONSOLE_INSPECTOR_NAME);
        Player inspector = isConsoleInspector(inspectorId) ? null : Bukkit.getPlayer(inspectorId);

        String suspectName = Bukkit.getOfflinePlayer(suspectId).getName();
        if (suspectName == null) suspectName = suspectId.toString();

        removeCheckState(inspectorId, suspectId);
        returnInspector(inspectorId, inspector);
        finishSuspect(Bukkit.getPlayer(suspectId), suspectId, inspectorName, EndReason.COMPLETED);
        notifyEnd(reply, inspector, suspectName, EndReason.COMPLETED);

        ConsoleLogger.info(
                "[CheckManager] " + inspectorName + " force-ended check (suspect: " + suspectName + ")");
        return true;
    }

    // =========================
    // CLEANUP BY INSPECTOR QUIT — the check is ended
    // =========================
    public static void cleanupByInspector(UUID inspectorId) {
        if (instance == null) return;

        UUID suspectId = instance.activeChecks.remove(inspectorId);
        if (suspectId == null) return;

        instance.suspectToInspector.remove(suspectId);
        instance.inspectorLocations.remove(inspectorId);
        instance.suspectInspectorNames.remove(suspectId);
        instance.checkDeadlines.remove(inspectorId);
        consoleInspectors.remove(inspectorId); // fix leak
        removePersistedCheck(inspectorId);

        Player suspect = Bukkit.getPlayer(suspectId);
        clearCheckTitle(suspect);
        clearPersistedFrozenState(suspectId);
        if (suspect != null && suspect.isOnline()) {
            PlayerState.restore(suspect, instance.frozenStates.remove(suspectId));
            suspect.sendMessage("");
            suspect.sendMessage(MessageUtil.parse(msg("suspect.interrupted", "<yellow>⚠ <white><bold>CHECK INTERRUPTED!")));
            suspect.sendMessage(MessageUtil.parse(msg("suspect.separator", "<gray>━━━━━━━━━━━━━━━━━━━━━")));
            suspect.sendMessage(MessageUtil.parse(msg("suspect.inspector_left", "<white>Inspector disconnected.")));
            suspect.sendMessage(MessageUtil.parse(msg("suspect.separator", "<gray>━━━━━━━━━━━━━━━━━━━━━")));
            suspect.sendMessage("");
        }

        ConsoleLogger.info(
                "[CheckManager] Auto-cleaned check (inspector disconnected): " + suspectId);
    }

    // =========================
    // CLEANUP BY SUSPECT QUIT — pauses the check, does not delete the data
    // =========================
    public static void cleanupBySuspect(UUID suspectId) {
        if (instance == null) return;

        // If the suspect is not in a check — ignore
        UUID inspectorId = instance.suspectToInspector.get(suspectId);
        if (inspectorId == null) return;

        // Clear the title (the player is offline)
        Player suspect = Bukkit.getPlayer(suspectId);
        clearCheckTitle(suspect);

        // RESTORE the real pre-freeze state BEFORE the player data is saved to
        // disk on quit. Otherwise the frozen body (invulnerable=true, walkSpeed=0,
        // ADVENTURE) lands in player.dat and — worse — rejoinCheck captures the
        // frozen state as the "original", so after the check the player stays
        // immortal with zero speed forever. The freeze is re-applied on rejoin.
        PlayerState preFreeze = instance.frozenStates.remove(suspectId);
        if (suspect != null && suspect.isOnline()) {
            PlayerState.restore(suspect, preFreeze);
        }
        // Keep the snapshot in the DB row so the freeze can resume on rejoin.
        persistFrozenState(suspectId, preFreeze);

        // Notify the inspector
        Player inspector = Bukkit.getPlayer(inspectorId);
        if (inspector != null && inspector.isOnline()) {
            inspector.sendMessage(MessageUtil.parse(msg("inspector.suspect_left",
                    "<yellow>⚠</yellow> <white>Checked player</white> <yellow>%suspect%</yellow> <white>disconnected. Check will resume on rejoin.</white>")
                    .replace("%suspect%", Bukkit.getOfflinePlayer(suspectId).getName() != null
                            ? Bukkit.getOfflinePlayer(suspectId).getName() : suspectId.toString())));
        }

        ConsoleLogger.info(
                "[CheckManager] Suspect disconnected — check paused: " + suspectId);
    }

    // =========================
    // REJOIN CHECK — restore the check on the suspect's reconnect
    // =========================
    public static void rejoinCheck(Player suspect) {
        if (instance == null) return;

        UUID suspectId = suspect.getUniqueId();
        UUID inspectorId = instance.suspectToInspector.get(suspectId);
        if (inspectorId == null) return;

        UUID storedSuspect = instance.activeChecks.get(inspectorId);
        if (storedSuspect == null || !storedSuspect.equals(suspectId)) return;

        // Freeze the suspect (save the fresh state). The saved state MUST come
        // from the DB row (the real pre-check state captured at startCheck),
        // never from the live player — after a quit the live player was already
        // restored and re-frozen, so capturing it again would store garbage.
        PlayerState saved = loadPersistedFrozenState(suspectId);
        if (saved == null) {
            saved = PlayerState.capture(suspect); // legacy row without a snapshot
        }
        instance.frozenStates.put(suspectId, saved);
        PlayerState.freeze(suspect);

        // Restore the title
        String inspectorName = instance.suspectInspectorNames.get(suspectId);
        if (inspectorName == null) {
            Player inspector = Bukkit.getPlayer(inspectorId);
            inspectorName = inspector != null ? inspector.getName() : msg("suspect.unknown_inspector", "Unknown");
        }
        sendCheckTitle(suspect, inspectorName);

        // Send the messages
        suspect.sendMessage("");
        suspect.sendMessage(MessageUtil.parse(msg("suspect.resumed", "<dark_red>❌ <red><bold>VERIFICATION RESUMED")));
        suspect.sendMessage(MessageUtil.parse(msg("suspect.separator", "<gray>━━━━━━━━━━━━━━━━━━━━━")));
        suspect.sendMessage(MessageUtil.parse(msg("suspect.inspector", "<white>Inspector: <yellow>%inspector%")
                .replace("%inspector%", inspectorName)));
        suspect.sendMessage("");
        suspect.sendMessage(MessageUtil.parse(msg("suspect.paused_note", "<gray>Your check was paused while you were offline.")));
        suspect.sendMessage(MessageUtil.parse(msg("suspect.frozen_note", "<gray>It has now resumed. You are still frozen.")));
        suspect.sendMessage(MessageUtil.parse(msg("suspect.separator", "<gray>━━━━━━━━━━━━━━━━━━━━━")));
        suspect.sendMessage("");

        // Notify the inspector
        Player inspector = Bukkit.getPlayer(inspectorId);
        if (inspector != null && inspector.isOnline()) {
            inspector.sendMessage(MessageUtil.parse(msg("inspector.rejoined", "<green>✔</green> <white>Player</white> <yellow>%suspect%</yellow> <white>rejoined — check resumed automatically.</white>")
                    .replace("%suspect%", suspect.getName())));
            // Teleport the inspector to the suspect if they are far
            if (!inspector.getWorld().equals(suspect.getWorld())
                    || inspector.getLocation().distance(suspect.getLocation()) > 50) {
                inspector.teleport(suspect.getLocation());
                inspector.sendMessage(MessageUtil.parse(msg("inspector.teleported", "<gray>Teleported to suspect's new location.</gray>")));
            }
        }

        ConsoleLogger.info(
                "[CheckManager] Check resumed for suspect: " + suspect.getName()
                + " (inspector: " + inspectorName + ")");
    }

    // =========================
    // QUERY
    // =========================
    public static boolean isBeingChecked(Player player) {
        if (instance == null) return false;
        return instance.suspectToInspector.containsKey(player.getUniqueId());
    }

    public static boolean isInspector(Player player) {
        if (instance == null) return false;
        return instance.activeChecks.containsKey(player.getUniqueId());
    }

    public static Player getInspector(Player suspect) {
        if (instance == null) return null;
        UUID inspectorId = instance.suspectToInspector.get(suspect.getUniqueId());
        if (inspectorId == null) return null;
        return Bukkit.getPlayer(inspectorId);
    }

    /**
     * Returns whoever receives the suspect's check-channel chat: the player
     * inspector, or the console sender for a console-started check. Returns
     * {@code null} when the player is not being checked.
     */
    public static CommandSender getInspectorSender(Player suspect) {
        if (instance == null) return null;
        UUID inspectorId = instance.suspectToInspector.get(suspect.getUniqueId());
        if (inspectorId == null) return null;
        if (isConsoleInspector(inspectorId)) return Bukkit.getConsoleSender();
        return Bukkit.getPlayer(inspectorId);
    }

    public static Player getSuspect(Player inspector) {
        if (instance == null) return null;
        UUID suspectId = instance.activeChecks.get(inspector.getUniqueId());
        if (suspectId == null) return null;
        return Bukkit.getPlayer(suspectId);
    }

    // =========================
    // PERSISTENT TITLE (fade-in 0, stay MAX, fade-out 0 — no flicker, no packet spam)
    // =========================
    private static void sendCheckTitle(Player suspect, String inspectorName) {
        // Delayed by 1 tick so the client applies it after (re)join.
        new BukkitRunnable() {
            @Override
            public void run() {
                if (!suspect.isOnline()) return;
                suspect.showTitle(net.kyori.adventure.title.Title.title(
                        MessageUtil.parse(msg("title.title", "<red>Verification")),
                        MessageUtil.parse(msg("title.subtitle", "<white>All instructions are in the chat")),
                        net.kyori.adventure.title.Title.Times.times(java.time.Duration.ZERO,
                                java.time.Duration.ofMillis(50L * Integer.MAX_VALUE), java.time.Duration.ZERO)));
            }
        }.runTask(Main.getInstance());
    }

    private static void clearCheckTitle(Player suspect) {
        if (suspect == null || !suspect.isOnline()) return;
        suspect.resetTitle();
    }

    // =========================
    // CONFIG MESSAGES (English defaults)
    // =========================
    private static String msg(String path, String enDefault) {
        return MessagesManager.getString("check." + path, enDefault);
    }

    // =========================
    // DATABASE PERSISTENCE — checks survive a server restart
    // =========================
    private static void persistCheck(InspectorRef inspector, Player suspect, long timeoutAt) {
        // A console inspector has no body: store the suspect's position as a
        // harmless placeholder (the location is only used to teleport the
        // inspector back, and console inspections never do that).
        Location loc = inspector.player() != null ? inspector.player().getLocation() : suspect.getLocation();
        try (Connection con = DatabaseManager.getConnection();
             PreparedStatement st = con.prepareStatement(
                     "INSERT OR REPLACE INTO active_checks (inspector_uuid, inspector_name, suspect_uuid, suspect_name, " +
                     "inspector_world, inspector_x, inspector_y, inspector_z, inspector_yaw, inspector_pitch, started_at, timeout_at) " +
                     "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
            st.setString(1, inspector.id().toString());
            st.setString(2, inspector.name());
            st.setString(3, suspect.getUniqueId().toString());
            st.setString(4, suspect.getName());
            st.setString(5, loc.getWorld() != null ? loc.getWorld().getUID().toString() : "");
            st.setInt(6, loc.getBlockX());
            st.setInt(7, loc.getBlockY());
            st.setInt(8, loc.getBlockZ());
            st.setFloat(9, loc.getYaw());
            st.setFloat(10, loc.getPitch());
            st.setLong(11, System.currentTimeMillis());
            st.setLong(12, Math.max(0L, timeoutAt));
            st.executeUpdate();
        } catch (Exception e) {
            ConsoleLogger.warn("[CheckManager] Failed to persist check: " + e.getMessage());
        }
    }

    private static void removePersistedCheck(UUID inspectorId) {
        try (Connection con = DatabaseManager.getConnection();
             PreparedStatement st = con.prepareStatement(
                     "DELETE FROM active_checks WHERE inspector_uuid = ?")) {
            st.setString(1, inspectorId.toString());
            st.executeUpdate();
        } catch (Exception e) {
            ConsoleLogger.warn("[CheckManager] Failed to remove persisted check: " + e.getMessage());
        }
    }

    // =========================
    // FROZEN-STATE PERSISTENCE — the real pre-freeze state lives in the DB, so
    // the unfreeze survives restarts and the suspect can never relog into a
    // frozen body that later becomes their "restored" state.
    // =========================

    private static void persistFrozenState(UUID suspectId, PlayerState state) {
        String serialized = state != null ? state.serialize() : null;
        try (Connection con = DatabaseManager.getConnection();
             PreparedStatement st = con.prepareStatement(
                     "UPDATE active_checks SET suspect_state = ? WHERE suspect_uuid = ?")) {
            st.setString(1, serialized);
            st.setString(2, suspectId.toString());
            st.executeUpdate();
        } catch (Exception e) {
            ConsoleLogger.warn("[CheckManager] Failed to persist frozen state: " + e.getMessage());
        }
    }

    private static PlayerState loadPersistedFrozenState(UUID suspectId) {
        try (Connection con = DatabaseManager.getConnection();
             PreparedStatement st = con.prepareStatement(
                     "SELECT suspect_state FROM active_checks WHERE suspect_uuid = ?")) {
            st.setString(1, suspectId.toString());
            try (ResultSet rs = st.executeQuery()) {
                if (rs.next()) {
                    return PlayerState.deserialize(rs.getString("suspect_state"));
                }
            }
        } catch (Exception e) {
            ConsoleLogger.warn("[CheckManager] Failed to load frozen state: " + e.getMessage());
        }
        return null;
    }

    private static void clearPersistedFrozenState(UUID suspectId) {
        try (Connection con = DatabaseManager.getConnection();
             PreparedStatement st = con.prepareStatement(
                     "UPDATE active_checks SET suspect_state = NULL WHERE suspect_uuid = ?")) {
            st.setString(1, suspectId.toString());
            st.executeUpdate();
        } catch (Exception e) {
            ConsoleLogger.warn("[CheckManager] Failed to clear frozen state: " + e.getMessage());
        }
    }

    /** Loads persisted checks into memory at startup. Stale checks older than a week are dropped. */
    private void loadPersistedChecks() {
        long now = System.currentTimeMillis();
        try (Connection con = DatabaseManager.getConnection();
             PreparedStatement st = con.prepareStatement(
                     "SELECT inspector_uuid, inspector_name, suspect_uuid, suspect_name, started_at, timeout_at " +
                     "FROM active_checks");
             ResultSet rs = st.executeQuery()) {
            while (rs.next()) {
                long startedAt = rs.getLong("started_at");
                if (now - startedAt > PERSISTED_CHECK_MAX_AGE_MS) {
                    UUID inspectorId = UUID.fromString(rs.getString("inspector_uuid"));
                    removePersistedCheck(inspectorId);
                    continue;
                }
                UUID inspectorId = UUID.fromString(rs.getString("inspector_uuid"));
                UUID suspectId = UUID.fromString(rs.getString("suspect_uuid"));
                activeChecks.put(inspectorId, suspectId);
                suspectToInspector.put(suspectId, inspectorId);
                String inspectorName = rs.getString("inspector_name");
                if (inspectorName == null || inspectorName.isEmpty()) {
                    inspectorName = Bukkit.getOfflinePlayer(inspectorId).getName();
                    if (inspectorName == null) inspectorName = "Unknown";
                }
                if (CONSOLE_INSPECTOR_NAME.equals(inspectorName)) {
                    consoleInspectors.add(inspectorId);
                }
                long timeoutAt = rs.getLong("timeout_at");
                if (!rs.wasNull() && timeoutAt > 0) {
                    checkDeadlines.put(inspectorId, timeoutAt);
                }
                suspectInspectorNames.put(suspectId, inspectorName);
            }
        } catch (Exception e) {
            ConsoleLogger.warn("[CheckManager] Failed to load persisted checks: " + e.getMessage());
        }
    }

    // =========================
    // SHUTDOWN — unfreeze everyone, but KEEP the DB rows so checks resume after restart
    // =========================
    public static void shutdown() {
        if (instance == null) return;
        if (instance.timeoutTask != null) {
            instance.timeoutTask.cancel();
            instance.timeoutTask = null;
        }
        for (Map.Entry<UUID, UUID> entry : instance.activeChecks.entrySet()) {
            UUID suspectId = entry.getValue();
            Player suspect = Bukkit.getPlayer(suspectId);
            clearCheckTitle(suspect);
            if (suspect != null && suspect.isOnline()) {
                PlayerState.restore(suspect, instance.frozenStates.get(suspectId));
            }
        }
        instance.activeChecks.clear();
        instance.suspectToInspector.clear();
        instance.inspectorLocations.clear();
        instance.frozenStates.clear();
        instance.suspectInspectorNames.clear();
        instance.checkDeadlines.clear();
        consoleInspectors.clear();
        instance = null;
        // Cleanup stale binds for the chat bridge on the next init.
        try {
            CheckBridge.register(null);
        } catch (Throwable ignored) { }
    }
}