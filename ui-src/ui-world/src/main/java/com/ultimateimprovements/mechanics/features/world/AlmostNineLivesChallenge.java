package com.ultimateimprovements.mechanics.features.world;

import com.ultimateimprovements.advancement.Advancements;
import com.ultimateimprovements.core.Main;
import com.ultimateimprovements.core.hooks.CoreHooks;
import com.ultimateimprovements.util.ConsoleLogger;
import com.ultimateimprovements.util.MessageUtil;
import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Timed advancement challenge: <b>Almost 9 lives</b> — use {@code /ui suicide}
 * on yourself {@code goal} times within {@code duration_seconds} to earn the
 * {@code ui:datapack/almost_9_lives} achievement. Forced suicides do not count.
 * <p>
 * Both values come from {@code [advancements.almost_9_lives]} in
 * {@code UI-Advancements.toml} and are captured when a challenge starts, so a
 * config edit never changes a run that is already in progress. The XP reward
 * also comes from that section and is picked by the player's world difficulty
 * at completion (peaceful / easy / normal / hard).
 * <p>
 * Started via {@code /ui advancement start ninelives}. Counting is a single
 * map increment reported through {@link CoreHooks#onSuicide(Player)} by the
 * suicide command; a cheap 1-second sweep only iterates players with an active
 * challenge (showing progress / expiring). The global
 * {@link TimedChallengeLock} guarantees only one challenge per player at a time.
 */
public final class AlmostNineLivesChallenge {

    /** Achievement id (without the {@code datapack/} folder). */
    private static final String ACHIEVEMENT = "almost_9_lives";

    /** Active challenges: player UUID → state. */
    private static final Map<UUID, ChallengeState> ACTIVE = new ConcurrentHashMap<>();

    private AlmostNineLivesChallenge() {}

    private static final class ChallengeState {
        final long startTime = System.currentTimeMillis();
        final int goal = Math.max(1,
                Advancements.getInt(ACHIEVEMENT, "goal", 9));
        final long durationMs = Math.max(1,
                Advancements.getInt(ACHIEVEMENT, "duration_seconds", 120)) * 1000L;
        int count = 0;
    }

    // =========================
    // COMMAND ENTRY
    // =========================

    /** Starts the timed challenge. */
    public static void start(Player player) {
        UUID uuid = player.getUniqueId();
        if (!TimedChallengeLock.tryAcquire(uuid)) {
            player.sendMessage(MessageUtil.parse(
                    "<red>❌ <white>You already have an active challenge! Finish the current one first.</white>"));
            return;
        }

        ChallengeState state = new ChallengeState();
        ACTIVE.put(uuid, state);
        player.sendMessage(MessageUtil.parse(
                "<gold>⏱ <white>Challenge <yellow>Almost 9 lives</yellow> started!</white>\n"
                + "<gray>Use <white>/ui suicide</white> on yourself <white>" + state.goal
                + "</white> times in <white>"
                + ChallengeText.duration((int) (state.durationMs / 1000)) + "</white>."));
    }

    /** Cancels the player's active challenge, if any. Returns true if one was stopped. */
    public static boolean stop(Player player) {
        ChallengeState state = ACTIVE.remove(player.getUniqueId());
        TimedChallengeLock.release(player.getUniqueId());
        if (state == null) return false;
        player.sendMessage(MessageUtil.parse(
                "<yellow>⏹ <white>The challenge has been canceled. Self-suicides: <yellow>" + state.count
                + "</yellow>/" + state.goal + ".</white>"));
        return true;
    }

    // =========================
    // COUNTING
    // =========================

    /** Counts one completed self-suicide toward the player's active challenge. */
    private static void onSuicide(Player player) {
        ChallengeState state = ACTIVE.get(player.getUniqueId());
        if (state == null) return;

        state.count++;
        if (state.count >= state.goal) {
            ACTIVE.remove(player.getUniqueId());
            TimedChallengeLock.release(player.getUniqueId());
            // The suicide command reports just before setHealth(0); grant one
            // tick later so the death processing (XP drop, respawn data) does
            // not take the reward away.
            Bukkit.getScheduler().runTask(Main.getInstance(), () -> {
                Player online = Bukkit.getPlayer(player.getUniqueId());
                if (online != null) grant(online, state.count);
            });
        }
    }

    // =========================
    // SWEEP (20 ticks) — progress bar + expiry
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
                            "<red>❌ <white>Time's up! Self-suicides: <yellow>" + state.count
                            + "</yellow>/" + state.goal + ".</white>"));
                }
                return true;
            }

            if (player != null) {
                int percent = (int) (state.count * 100.0 / state.goal);
                long leftSec = (state.durationMs - elapsed) / 1000;
                player.sendActionBar(MessageUtil.parse(
                        "<dark_red>☠ <white>Self-suicides: <yellow>" + state.count + "</yellow>/" + state.goal
                        + "</white> <gray>(" + percent + "%) · remaining " + leftSec + "s</gray>"));
            }
            return false;
        });
    }

    // =========================
    // REWARD
    // =========================

    /** Awards the achievement and the difficulty-scaled XP, then notifies the player. */
    private static void grant(Player player, int count) {
        if (!Advancements.isEnabled(ACHIEVEMENT)) return;
        int xp = rewardXp(player.getWorld().getDifficulty());
        boolean granted;
        try {
            granted = Advancements.grant(player, ACHIEVEMENT);
        } catch (Exception e) {
            ConsoleLogger.warn("[AlmostNineLivesChallenge] Award error for " + player.getName() + ": " + e.getMessage());
            return;
        }
        if (!granted) return;
        if (xp > 0) player.giveExp(xp);
        player.sendMessage(MessageUtil.parse(
                "<green>✔ <white>Challenge completed! <yellow>Almost 9 lives</yellow> reached "
                + "(" + count + " self-suicides, <gold>+" + xp + " XP</gold>).</white>"));
    }

    /** XP reward for the world difficulty at completion. */
    private static int rewardXp(Difficulty difficulty) {
        return switch (difficulty) {
            case PEACEFUL -> Advancements.getInt(ACHIEVEMENT, "reward_xp_peaceful", 50);
            case EASY -> Advancements.getInt(ACHIEVEMENT, "reward_xp_easy", 100);
            case NORMAL -> Advancements.getInt(ACHIEVEMENT, "reward_xp_normal", 200);
            case HARD -> Advancements.getInt(ACHIEVEMENT, "reward_xp_hard", 300);
        };
    }

    // =========================
    // REGISTRATION
    // =========================

    public static void register(Main plugin) {
        CoreHooks.setSuicideCounter(AlmostNineLivesChallenge::onSuicide);
        Bukkit.getScheduler().runTaskTimer(plugin, AlmostNineLivesChallenge::sweep, 20L, 20L);
        ConsoleLogger.info("[AlmostNineLivesChallenge] Registered (timed challenge: Almost 9 lives).");
    }
}
