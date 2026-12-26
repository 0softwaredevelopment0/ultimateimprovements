package com.ultimateimprovements.server;

import com.ultimateimprovements.core.Main;
import org.bukkit.Bukkit;
import org.bukkit.scheduler.BukkitTask;

/**
 * Shared overload meter — the single source of "MSPT" for the overload guard
 * (warning, emergency entity kill, redstone guard, stress-test abort and the
 * {@code server_overload} achievement).
 * <p>
 * A per-tick task records the wall-clock gap between consecutive executions
 * (raw tick duration, including GC pauses / scheduling jitter) into a ring
 * buffer of the last {@link #WINDOW_TICKS} ticks (100 ticks = 5 seconds).
 * {@link #currentMspt()} returns the 5-second average by default, or the last
 * raw tick gap when {@code server_overload_warning.metric = "raw"}.
 * <p>
 * Lifecycle: components that need the meter call {@link #acquire(Main)} on
 * init and {@link #release()} on disable (reference counted); the tick task is
 * started with the first user and cancelled with the last one, and the window
 * is cleared so a disable/enable cycle never carries stale samples.
 */
public final class OverloadMeter {

    /** Number of ticks in the averaging window (100 ticks = 5 seconds at 20 TPS). */
    public static final int WINDOW_TICKS = 100;

    private static final double[] gaps = new double[WINDOW_TICKS];
    private static int next = 0;
    private static int size = 0;
    private static double lastGapMs = 0.0D;
    private static long lastTickNanos = 0L;
    private static String metric = "average";
    private static BukkitTask task;
    private static int users = 0;

    private OverloadMeter() {}

    /** Registers a user of the meter; starts the tick task on first use. */
    public static synchronized void acquire(Main plugin) {
        users++;
        reloadMetric();
        if (task == null) {
            resetWindow();
            task = Bukkit.getScheduler().runTaskTimer(plugin, OverloadMeter::tick, 1L, 1L);
        }
    }

    /** Releases a user; stops the tick task and clears the window on last use. */
    public static synchronized void release() {
        if (users > 0) users--;
        if (users == 0) {
            if (task != null) {
                task.cancel();
                task = null;
            }
            resetWindow();
        }
    }

    /** Hard stop (plugin disable): cancels the task and resets all state. */
    public static synchronized void shutdown() {
        users = 0;
        if (task != null) {
            task.cancel();
            task = null;
        }
        resetWindow();
    }

    /** Re-reads {@code server_overload_warning.metric} ("average" or "raw"). */
    public static void reloadMetric() {
        Main main = Main.getInstance();
        if (main == null) return;
        String value = main.getConfig().getString("server_overload_warning.metric", "average");
        metric = "raw".equalsIgnoreCase(value) ? "raw" : "average";
    }

    private static void tick() {
        long now = System.nanoTime();
        if (lastTickNanos != 0L) {
            recordGapMs((now - lastTickNanos) / 1_000_000.0D);
        }
        lastTickNanos = now;
    }

    /** For tests / lifecycle reset: clears the window and the last tick stamp. */
    static synchronized void resetWindow() {
        next = 0;
        size = 0;
        lastGapMs = 0.0D;
        lastTickNanos = 0L;
    }

    /** Adds one raw tick gap (ms) to the ring buffer. */
    static synchronized void recordGapMs(double gapMs) {
        if (gapMs < 0.0D || Double.isNaN(gapMs)) return;
        gaps[next] = gapMs;
        next = (next + 1) % WINDOW_TICKS;
        if (size < WINDOW_TICKS) size++;
        lastGapMs = gapMs;
    }

    /** For tests: sets the metric ("average" or "raw"). */
    static synchronized void setMetricForTests(String value) {
        metric = "raw".equalsIgnoreCase(value) ? "raw" : "average";
    }

    /** Average of the recorded tick gaps over the window (0 when empty). */
    public static synchronized double averageMspt() {
        if (size == 0) return 0.0D;
        double sum = 0.0D;
        for (int i = 0; i < size; i++) sum += gaps[i];
        return sum / size;
    }

    /** Largest tick gap in the window (0 when empty). */
    public static synchronized double peakMspt() {
        double peak = 0.0D;
        for (int i = 0; i < size; i++) {
            if (gaps[i] > peak) peak = gaps[i];
        }
        return peak;
    }

    /** The most recent raw tick gap (0 when empty). */
    public static synchronized double lastGapMs() {
        return lastGapMs;
    }

    /** Number of samples currently in the window. */
    public static synchronized int sampleCount() {
        return size;
    }

    /**
     * Current MSPT as configured by {@code server_overload_warning.metric}:
     * the 5-second average (default) or the last raw tick gap.
     */
    public static synchronized double currentMspt() {
        if (size == 0) return 0.0D;
        return "raw".equals(metric) ? lastGapMs : averageMspt();
    }
}
