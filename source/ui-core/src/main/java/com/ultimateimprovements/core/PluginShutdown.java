package com.ultimateimprovements.core;

import com.ultimateimprovements.addon.AddonRegistry;
import com.ultimateimprovements.command.CommandOutcomeTracker;
import com.ultimateimprovements.database.DatabaseManager;
import com.ultimateimprovements.module.ModuleManager;
import com.ultimateimprovements.util.ConsoleLogger;

/**
 * PluginShutdown — core-only shutdown.
 * Feature cleanup is handled by UI-Other.
 */
public class PluginShutdown {

    private final Main plugin;

    public PluginShutdown(Main plugin) {
        this.plugin = plugin;
    }

    public void shutdownPlugin() {
        ConsoleLogger.info("[Shutdown] UltimateImprovements core shutting down...");

        com.ultimateimprovements.metrics.MetricsService.shutdown();

        // Kill everything owned by UI-Core: feature listeners registered via
        // Main.getInstance() (SimpleModules, managers, ...) and tasks scheduled
        // with the UI-Core plugin handle. Without this, a /ui reload left the
        // old listeners alive with stale module state, and re-initialization
        // registered duplicates.
        org.bukkit.event.HandlerList.unregisterAll(plugin);
        org.bukkit.Bukkit.getScheduler().cancelTasks(plugin);

        // Shutdown all core modules (reverse order)
        ModuleManager mm = ModuleManager.getInstance();
        if (mm != null) {
            mm.shutdownAll();
        }

        // Persist any pending per-addon config edits (dirty TOML files).
        try { com.ultimateimprovements.config.AddonConfigManager.saveAll(); }
        catch (Exception e) { ConsoleLogger.warn("[Shutdown] Failed to save on shutdown: " + e.getMessage()); }

        // Close database
        try { DatabaseManager.close(); }
        catch (Exception e) { ConsoleLogger.warn("[Shutdown] Failed to close DB: " + e.getMessage()); }

        // Reset the addon registry so a /ui reload re-discovers addons cleanly.
        AddonRegistry.clear();
        // Drop the /ui outcome listener (re-registered by the command logger).
        CommandOutcomeTracker.clearListener();

        PluginStartup.resetStartupFlag();
        ConsoleLogger.success("[UI] UltimateImprovements core shutdown complete");
    }
}
