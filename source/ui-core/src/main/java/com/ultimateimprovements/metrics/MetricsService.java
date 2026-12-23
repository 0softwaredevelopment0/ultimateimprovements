package com.ultimateimprovements.metrics;

import com.ultimateimprovements.core.Main;
import com.ultimateimprovements.util.ConsoleLogger;
import org.bstats.bukkit.Metrics;

/**
 * bStats metrics service for the UltimateImprovements plugin family.
 * <p>
 * Only UI-Core reports metrics: it is the mandatory host plugin every addon
 * depends on, so one submission represents the whole installation. The plugin
 * ID belongs to the shared bStats page for the family
 * ({@code https://bstats.org/plugin/bukkit/UltimateImprovements}).
 * <p>
 * Reporting can be disabled with {@code bstats.enabled = false} in
 * {@code configs/UI-Core.toml} or globally via {@code plugins/bStats/config.yml}.
 */
public final class MetricsService {

    /** bStats plugin ID for UltimateImprovements. */
    public static final int PLUGIN_ID = 36139;

    private static volatile Metrics metrics;

    private MetricsService() {}

    /**
     * Starts metrics reporting when {@code bstats.enabled} is true.
     * Idempotent: an already-running instance is shut down before a new one is
     * created (e.g. during {@code /ui reload}).
     */
    public static synchronized void start(Main plugin) {
        shutdown();
        if (plugin == null) return;

        boolean enabled;
        try {
            enabled = plugin.getConfig().getBoolean("bstats.enabled", true);
        } catch (Throwable t) {
            enabled = true;
        }
        if (!enabled) {
            ConsoleLogger.info("[Metrics] bStats reporting disabled in config.");
            return;
        }

        try {
            metrics = new Metrics(plugin, PLUGIN_ID);
            ConsoleLogger.info("[Metrics] bStats reporting enabled.");
        } catch (Throwable t) {
            // bStats failures (network, shaded class issues, ...) must never
            // affect plugin startup.
            ConsoleLogger.warn("[Metrics] bStats failed to start: " + t.getMessage());
        }
    }

    /** Stops the bStats scheduler so its thread does not outlive a disable. */
    public static synchronized void shutdown() {
        Metrics current = metrics;
        metrics = null;
        if (current == null) return;
        try {
            current.shutdown();
        } catch (Throwable t) {
            ConsoleLogger.warn("[Metrics] bStats shutdown: " + t.getMessage());
        }
    }
}
