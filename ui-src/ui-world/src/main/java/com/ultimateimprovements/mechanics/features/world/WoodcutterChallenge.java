package com.ultimateimprovements.mechanics.features.world;

import com.ultimateimprovements.advancement.Advancements;
import com.ultimateimprovements.core.Main;
import com.ultimateimprovements.util.ConsoleLogger;
import com.ultimateimprovements.util.MessageUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Timed advancement challenge: <b>The Woodcutter at Full Throttle</b> —
 * break {@code goal} wood blocks (any log/stem) within {@code duration_seconds}
 * to earn the {@code ui:datapack/woodcutter_at_full_throttle} achievement.
 * <p>
 * Both values come from {@code [advancements.woodcutter_at_full_throttle]} in
 * {@code UI-Advancements.toml} and are captured when a challenge starts, so a
 * config edit never changes a run that is already in progress.
 * <p>
 * Started via {@code /ui advancement start woodcutter}. The challenge is
 * timer-based so the server is not loaded constantly: per-break work is just
 * a counter increment (a single map lookup), and a cheap 1-second sweep only
 * iterates players with an active challenge (showing progress / expiring).
 * <p>
 * Counting covers manual breaks ({@link BlockBreakEvent}) and blocks broken by
 * the TreeCapitator and AoE enchants (they use {@code breakNaturally} directly
 * without firing an event, so those listeners call {@link #countBroken}).
 */
public final class WoodcutterChallenge implements Listener {

    /** Achievement id (without the {@code datapack/} folder). */
    private static final String ACHIEVEMENT = "woodcutter_at_full_throttle";

    /** Active challenges: player UUID → state. One challenge per player at a time. */
    private static final Map<UUID, ChallengeState> ACTIVE = new ConcurrentHashMap<>();

    private WoodcutterChallenge() {}

    private static final class ChallengeState {
        final long startTime = System.currentTimeMillis();
        final int goal = Math.max(1,
                Advancements.getInt(ACHIEVEMENT, "goal", 7200));
        final long durationMs = Math.max(1,
                Advancements.getInt(ACHIEVEMENT, "duration_seconds", 3600)) * 1000L;
        int count = 0;
    }

    // =========================
    // COMMAND ENTRY
    // =========================

    /** Starts a timed challenge by its name (only "woodcutter" is handled here). */
    public static void start(Player player, String name) {
        if (!"woodcutter".equalsIgnoreCase(name)) {
            player.sendMessage(MessageUtil.parse(
                    "<red>Unknown achievement: <white>" + name + "</white>. Available: <white>woodcutter, teleport, ninelives</white>"));
            return;
        }
        UUID uuid = player.getUniqueId();
        if (!TimedChallengeLock.tryAcquire(uuid)) {
            player.sendMessage(MessageUtil.parse(
                    "<red>❌ <white>You already have an active challenge! Finish the current one first.</white>"));
            return;
        }

        ChallengeState state = new ChallengeState();
        ACTIVE.put(uuid, state);
        player.sendMessage(MessageUtil.parse(
                "<gold>⏱ <white>Challenge <yellow>The Woodcutter at Full Throttle</yellow> started!</white>\n"
                + "<gray>Break <white>" + ChallengeText.goal(state.goal) + "</white> wooden blocks in <white>"
                + ChallengeText.duration((int) (state.durationMs / 1000)) + "</white>."));
    }

    /** Cancels the player's active challenge, if any. Returns true if one was stopped. */
    public static boolean stop(Player player) {
        ChallengeState state = ACTIVE.remove(player.getUniqueId());
        TimedChallengeLock.release(player.getUniqueId());
        if (state == null) return false;
        player.sendMessage(MessageUtil.parse(
                "<yellow>⏹ <white>The challenge has been canceled. Broken: <yellow>" + state.count
                + "</yellow>/" + state.goal + ".</white>"));
        return true;
    }

    // =========================
    // COUNTING (called from listeners + enchants)
    // =========================

    /** Counts one broken wood block toward the player's active challenge. Cheap: one map lookup. */
    public static void countBroken(Player player, Material type) {
        if (player == null || type == null) return;
        if (!isWood(type)) return;

        ChallengeState state = ACTIVE.get(player.getUniqueId());
        if (state == null) return;

        state.count++;
        if (state.count >= state.goal) {
            ACTIVE.remove(player.getUniqueId());
            TimedChallengeLock.release(player.getUniqueId());
            grant(player, state.count);
        }
    }

    /** Manual block breaks (the block the player actually clicked). */
    @EventHandler(ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        countBroken(event.getPlayer(), event.getBlock().getType());
    }

    private static boolean isWood(Material type) {
        String name = type.name();
        return name.endsWith("_LOG") || name.endsWith("_STEM"); // incl. STRIPPED_*
    }

    // =========================
    // SWEEP (20 ticks) — progress bar + expiry, only over active challenges
    // =========================

    private static void sweep() {
        long now = System.currentTimeMillis();

        ACTIVE.entrySet().removeIf(entry -> {
            ChallengeState state = entry.getValue();
            Player player = Bukkit.getPlayer(entry.getKey());
            long elapsed = now - state.startTime;

            if (elapsed >= state.durationMs) {
                TimedChallengeLock.release(entry.getKey());
                if (player != null) {
                    player.sendMessage(MessageUtil.parse(
                            "<red>❌ <white>Time's up! You broke: <yellow>" + state.count
                            + "</yellow>/" + state.goal + " wooden blocks.</white>"));
                }
                return true;
            }

            if (player != null) {
                int percent = (int) (state.count * 100.0 / state.goal);
                long leftSec = (state.durationMs - elapsed) / 1000;
                player.sendActionBar(MessageUtil.parse(
                        "<gold>🪓 <white>Wooden: <yellow>" + state.count + "</yellow>/" + state.goal + "</white> "
                        + "<gray>(" + percent + "%) · remaining " + (leftSec / 60) + "м " + (leftSec % 60) + "с</gray>"));
            }
            return false;
        });
    }

    // =========================
    // REWARD
    // =========================

    /** Awards the achievement and notifies the player. Idempotent. */
    private static void grant(Player player, int broken) {
        if (!Advancements.isEnabled(ACHIEVEMENT)) return;
        try {
            Advancements.grant(player, ACHIEVEMENT);
        } catch (Exception e) {
            ConsoleLogger.warn("[WoodcutterChallenge] Award error for " + player.getName() + ": " + e.getMessage());
        }
        player.sendMessage(MessageUtil.parse(
                "<green>✔ <white>Challenge completed! <yellow>The Woodcutter at Full Throttle</yellow> reached "
                + "(" + broken + " wooden blocks).</white>"));
    }

    // =========================
    // REGISTRATION
    // =========================

    public static void register(Main plugin) {
        plugin.getServer().getPluginManager().registerEvents(new WoodcutterChallenge(), plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, WoodcutterChallenge::sweep, 20L, 20L);
        // Expose the counter through the core hook so other addons (enchantments)
        // can report area-broken blocks without depending on this class.
        com.ultimateimprovements.core.hooks.CoreHooks.setBlockBreakCounter(WoodcutterChallenge::countBroken);
        ConsoleLogger.info("[WoodcutterChallenge] Registered (timed challenge: The Woodcutter at Full Throttle).");
    }
}
