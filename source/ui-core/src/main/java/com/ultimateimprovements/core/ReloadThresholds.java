package com.ultimateimprovements.core;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

/**
 * Resolves slow-step warning thresholds for addon reloads and module
 * init/disable operations.
 * <p>
 * Configured in {@code configs/UI-Core.toml}:
 * <ul>
 *   <li>{@code reload.slow_threshold_ms} — default threshold in milliseconds
 *       for every addon/module (default {@value #DEFAULT_MS} = 10 s);</li>
 *   <li>{@code reload.thresholds_ms.<name>} — optional per-addon or per-module
 *       override, where {@code <name>} is the addon/module name as logged
 *       (for example {@code "UI-Auth"} or {@code "Crafting"}).</li>
 * </ul>
 */
public final class ReloadThresholds {

    /** Default threshold: warn when a step takes at least 10 seconds. */
    public static final long DEFAULT_MS = 10_000L;

    private ReloadThresholds() {}

    /** @return true when {@code elapsedMs} reached the threshold for {@code name}. */
    public static boolean isSlow(String name, long elapsedMs) {
        return elapsedMs >= thresholdMs(name);
    }

    /** @return effective threshold in milliseconds for the given addon/module name. */
    public static long thresholdMs(String name) {
        Main plugin = Main.getInstance();
        if (plugin == null) return DEFAULT_MS;
        try {
            FileConfiguration cfg = plugin.getConfig();
            long fallback = cfg.getLong("reload.slow_threshold_ms", DEFAULT_MS);
            if (fallback < 0) fallback = DEFAULT_MS;

            if (name == null || name.isEmpty()) return fallback;
            ConfigurationSection overrides = cfg.getConfigurationSection("reload.thresholds_ms");
            if (overrides == null || !overrides.isSet(name)) return fallback;
            long override = overrides.getLong(name, -1L);
            return override >= 0 ? override : fallback;
        } catch (Throwable ignored) {
            return DEFAULT_MS;
        }
    }
}
