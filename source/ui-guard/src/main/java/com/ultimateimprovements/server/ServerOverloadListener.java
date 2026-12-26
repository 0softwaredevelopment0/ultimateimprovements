package com.ultimateimprovements.server;

import com.ultimateimprovements.advancement.Advancements;
import com.ultimateimprovements.core.Main;
import com.ultimateimprovements.util.ConsoleLogger;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

/**
 * Something's not right here... — grants the {@code ui:datapack/server_overload}
 * achievement to every online player when the server runs overloaded.
 * <p>
 * Uses the shared {@link OverloadMeter} (same "MSPT" as the overload warnings):
 * the configured threshold ({@code advancements.server_overload.threshold_mspt},
 * default 50 ms) must be met continuously for
 * {@code advancements.server_overload.sustain_seconds} (default 5 s). Grants go
 * through {@link Advancements#grant(Player, String)}, so the global
 * {@code advancements.enabled} switch and the per-achievement enabled flag are
 * respected and already-granted players are skipped. The task handle is kept,
 * so disabling the module (or a reload) really stops it.
 */
public final class ServerOverloadListener {

    /** Achievement id (without the {@code datapack/} folder). */
    private static final String ACHIEVEMENT = "server_overload";

    /** Default MSPT threshold (ms) for the achievement. */
    private static final double DEFAULT_THRESHOLD_MS = 50.0;

    /** Default continuous overload duration (seconds). */
    private static final int DEFAULT_SUSTAIN_SECONDS = 5;

    private static BukkitTask task;
    private static final SustainWindow sustain = new SustainWindow();
    private static long tickCounter = 0L;

    private ServerOverloadListener() {}

    /** One tick: meter → sustain window → award everyone online once per second. */
    private static void tick() {
        tickCounter++;
        double threshold = Advancements.getDouble(ACHIEVEMENT, "threshold_mspt", DEFAULT_THRESHOLD_MS);
        int sustainSeconds = Math.max(0,
                Advancements.getInt(ACHIEVEMENT, "sustain_seconds", DEFAULT_SUSTAIN_SECONDS));
        boolean overloaded = OverloadMeter.currentMspt() >= threshold;
        boolean sustained = sustain.check(overloaded, System.nanoTime(),
                sustainSeconds * 1_000_000_000L);
        if (!sustained || tickCounter % 20L != 0L) return;
        if (!Advancements.isMasterEnabled()) return;

        for (Player player : Bukkit.getOnlinePlayers()) {
            try {
                Advancements.grant(player, ACHIEVEMENT);
            } catch (Exception e) {
                ConsoleLogger.warn("[ServerOverload] Award error for " + player.getName() + ": " + e.getMessage());
            }
        }
    }

    /**
     * Starts the overload check. Any previous task/state is cleared first, so
     * register/unregister cycles never leave duplicate tasks or stale sustain
     * timers behind.
     *
     * @return the scheduled task (stored by the module for cleanup)
     */
    public static BukkitTask register(Main plugin) {
        unregister();
        task = Bukkit.getScheduler().runTaskTimer(plugin, ServerOverloadListener::tick, 1L, 1L);
        double threshold = Advancements.getDouble(ACHIEVEMENT, "threshold_mspt", DEFAULT_THRESHOLD_MS);
        int sustainSeconds = Advancements.getInt(ACHIEVEMENT, "sustain_seconds", DEFAULT_SUSTAIN_SECONDS);
        ConsoleLogger.info("[ServerOverload] Listener registered (MSPT >= " + threshold + "ms for "
                + sustainSeconds + "s → Something's not right here...).");
        return task;
    }

    /** Cancels the task and clears the sustain state (module disable / reload). */
    public static void unregister() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        sustain.reset();
        tickCounter = 0L;
    }
}
