package com.ultimateimprovements.mechanics.features.world;

import com.ultimateimprovements.core.Main;
import com.ultimateimprovements.database.StateStore;
import com.ultimateimprovements.util.ConsoleLogger;
import org.bukkit.Bukkit;
import org.bukkit.command.BlockCommandSender;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.server.ServerCommandEvent;
import org.bukkit.scheduler.BukkitTask;

/**
 * Master switch of the command-block breaker: while <b>ON</b>, every command
 * block execution is cancelled before the command runs, so the command returns
 * an error and is blocked.
 * <p>
 * Supports the same four timed modes as the access lists:
 * <ul>
 *   <li>{@code on}/{@code off} — apply immediately or after {@code -t};</li>
 *   <li>{@code on-temp}/{@code off-temp} — apply immediately and automatically
 *       revert after {@code -t}.</li>
 * </ul>
 * The current switch and the single pending action are persisted in the
 * {@code ui_state} table, so a restart neither forgets an active breaker nor
 * drops a scheduled turn-on/turn-off.
 */
public final class CmdBlockBreaker implements Listener {

    private static final String KEY_ENABLED = "breaker_enabled";
    private static final String KEY_PENDING = "breaker_pending";

    private static Main plugin;
    private static boolean enabled;
    private static Pending pending;
    private static BukkitTask task;

    private CmdBlockBreaker() {}

    /** One scheduled switch: the state it will apply, when, and who asked for it. */
    public record Pending(boolean enable, long executeAt, String requester) {}

    /** Snapshot for {@code /ui cmdblock status} and {@code breaker status}. */
    public record Status(boolean enabled, Pending pending) {}

    // =========================
    // LIFECYCLE
    // =========================

    /** Loads the persisted state, re-arms a pending switch and starts the guard. */
    public static void register(Main plugin) {
        shutdown();
        CmdBlockBreaker.plugin = plugin;
        load();

        plugin.getServer().getPluginManager().registerEvents(new CmdBlockBreaker(), plugin);
        if (pending != null) arm(pending);

        ConsoleLogger.info("[CmdBlockBreaker] Ready — breaker is "
                + (enabled ? "ON" : "OFF")
                + (pending != null
                        ? ", pending " + (pending.enable() ? "ON" : "OFF")
                                + " in " + CmdBlockSupport.formatDuration(
                                        Math.max(0L, pending.executeAt() - System.currentTimeMillis()))
                        : ""));
    }

    /** Cancels the runtime task only; the persisted state and pending switch stay in the DB. */
    public static void shutdown() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        plugin = null;
    }

    private static void load() {
        enabled = Boolean.parseBoolean(StateStore.get(CmdBlockSupport.STATE_NAMESPACE, KEY_ENABLED));
        pending = null;

        String raw = StateStore.get(CmdBlockSupport.STATE_NAMESPACE, KEY_PENDING);
        if (raw == null || raw.isEmpty()) return;

        String[] parts = raw.split(CmdBlockSupport.SEP, -1);
        if (parts.length < 3) return;
        try {
            boolean enable = "on".equalsIgnoreCase(parts[0]);
            long executeAt = Long.parseLong(parts[1]);
            String requester = parts[2];
            pending = new Pending(enable, executeAt, requester);
        } catch (NumberFormatException ignored) {
            // Corrupt row: drop it instead of failing every startup.
            StateStore.remove(CmdBlockSupport.STATE_NAMESPACE, KEY_PENDING);
        }
    }

    // =========================
    // GUARD
    // =========================

    /**
     * Runs late in the event chain (HIGHEST) so a command block cannot dodge
     * the lock, and cancels the command before the tracker (MONITOR) sees it.
     */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onCommandBlock(ServerCommandEvent event) {
        if (!enabled) return;
        if (!(event.getSender() instanceof BlockCommandSender)) return;
        event.setCommand("");
        event.setCancelled(true);
    }

    // =========================
    // PUBLIC SWITCHES
    // =========================

    public static boolean isEnabled() {
        return enabled;
    }

    public static Status status() {
        return new Status(enabled, pending);
    }

    /** Cancels any pending action and applies the state right now. */
    public static void setNow(boolean enable, String requester) {
        cancelPending();
        apply(enable);
        CmdBlockSupport.notifyRequester(requester,
                (enable
                        ? "<green>✔</green> <white>Command-block breaker is now </white><green>ON</green>."
                        : "<red>❌</red> <white>Command-block breaker is now </white><red>OFF</red>.")
                        + " <dark_gray>Command blocks are "
                        + (enable ? "blocked." : "allowed again.") + "</dark_gray>");
    }

    /** Schedules a state change after the delay; the current state is untouched for now. */
    public static void schedule(boolean enable, long delayMs, String requester) {
        cancelPending();
        long executeAt = System.currentTimeMillis() + delayMs;
        Pending next = new Pending(enable, executeAt, requester);
        persistPending(next);
        arm(next);

        CmdBlockSupport.notifyRequester(requester,
                "<yellow>🕒</yellow> <white>Command-block breaker will turn </white>"
                        + stateTag(enable) + " <white>in </white><yellow>"
                        + CmdBlockSupport.formatDuration(delayMs) + "</yellow>"
                        + " <dark_gray>(at " + CmdBlockSupport.formatTime(executeAt) + ")</dark_gray>.");
    }

    /** Applies the state now and automatically reverts it after the delay. */
    public static void setTemporary(boolean enable, long durationMs, String requester) {
        cancelPending();
        apply(enable);

        long executeAt = System.currentTimeMillis() + durationMs;
        Pending next = new Pending(!enable, executeAt, requester);
        persistPending(next);
        arm(next);

        CmdBlockSupport.notifyRequester(requester,
                "<green>✔</green> <white>Command-block breaker turned </white>"
                        + stateTag(enable) + " <white>for </white><yellow>"
                        + CmdBlockSupport.formatDuration(durationMs) + "</yellow>"
                        + " <dark_gray>(reverts at " + CmdBlockSupport.formatTime(executeAt)
                        + ")</dark_gray>.");
    }

    // =========================
    // INTERNALS
    // =========================

    private static void apply(boolean value) {
        enabled = value;
        StateStore.put(CmdBlockSupport.STATE_NAMESPACE, KEY_ENABLED, String.valueOf(value));
        ConsoleLogger.info("[CmdBlockBreaker] Breaker set to " + (value ? "ON" : "OFF") + ".");
    }

    private static void persistPending(Pending next) {
        pending = next;
        if (next == null) {
            StateStore.remove(CmdBlockSupport.STATE_NAMESPACE, KEY_PENDING);
            return;
        }
        StateStore.put(CmdBlockSupport.STATE_NAMESPACE, KEY_PENDING,
                (next.enable() ? "on" : "off") + CmdBlockSupport.SEP
                        + next.executeAt() + CmdBlockSupport.SEP + next.requester());
    }

    private static void cancelPending() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        pending = null;
        StateStore.remove(CmdBlockSupport.STATE_NAMESPACE, KEY_PENDING);
    }

    private static void arm(Pending next) {
        if (plugin == null) return;
        long delayMs = Math.max(50L, next.executeAt() - System.currentTimeMillis());
        task = Bukkit.getScheduler().runTaskLater(plugin, () -> executePending(next),
                Math.max(1L, delayMs / 50L));
    }

    private static void executePending(Pending expected) {
        // A newer schedule replaced this one — its task was cancelled, but guard
        // anyway so a race can never apply an outdated action.
        if (pending == null || !pending.equals(expected)) return;

        task = null;
        persistPending(null);
        apply(expected.enable());
        CmdBlockSupport.notifyRequester(expected.requester(),
                "<green>✔</green> <white>Scheduled breaker change completed: command blocks are now </white>"
                        + stateTag(expected.enable()) + ".");
    }

    private static String stateTag(boolean enable) {
        return enable ? "<green>ON</green>" : "<red>OFF</red>";
    }
}
