package com.ultimateimprovements.core;

import com.ultimateimprovements.util.ConsoleLogger;
import com.ultimateimprovements.util.MessageUtil;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Executes the main-thread phases of {@code /ui reload} from the CORE plugin's classloader.
 * <p>
 * <b>Soft hot-reload with real lifecycle events:</b> every addon goes through a
 * real {@code onDisable} and a real {@code onEnable} on the SAME instance —
 * {@code PluginManager.loadPlugin()} is hard-blocked for paper-plugins on
 * Paper/Purpur 26.3 ("Cannot register paper plugins during runtime!") and
 * {@code disablePlugin} closes the classloader there, so the coordinator uses
 * the soft lifecycle of {@link HotReloadEngine} (disable without the close,
 * config re-read, enable).
 * <p>
 * UI-Core itself is never reloaded (the engine lives in its classloader and
 * every addon joins it) — its subsystems restart in place via
 * {@link PluginShutdown}/{@link PluginStartup}.
 * <p>
 * <b>Phased (tick-sliced) apply.</b> The Bukkit lifecycle must run on the main
 * thread, but running the whole family in one task blocked the server for
 * seconds (and could trip Paper's watchdog when players were online). The
 * coordinator now splits the work into small steps (core shutdown, core
 * startup, one addon disable / enable per step) and yields to the next tick
 * once the current tick's time budget is spent, so a reload never freezes the
 * main thread for a long stretch. The data save before the main phase runs on
 * an async thread (see {@code ReloadSubcommand}).
 */
public final class PluginReloadCoordinator {

    private PluginReloadCoordinator() {}

    /** Maximum main-thread work per tick before yielding to the next tick. */
    private static final long STEP_BUDGET_NANOS = 20_000_000L; // 20 ms

    /**
     * Full family reload: core restart + every addon soft-reloaded in phases.
     * Must be called on the main thread. {@code onDone} always runs on the main
     * thread once the reload finished or failed.
     *
     * @param plugin           the UI-Core plugin instance
     * @param sender           receiver of the result messages
     * @param startMillis      timestamp when the whole reload started
     * @param asyncSaveMillis  duration of the async save phase (for the report)
     * @param onDone           callback invoked when the reload is over
     */
    public static void runFullReloadPhased(Main plugin, CommandSender sender, long startMillis,
                                           long asyncSaveMillis, Runnable onDone) {
        // Family snapshot (dependency load order), core excluded.
        List<Plugin> family = new ArrayList<>();
        for (Plugin p : Bukkit.getPluginManager().getPlugins()) {
            if (p != plugin && p.getName().startsWith("UI-")) family.add(p);
        }

        Deque<Runnable> steps = new ArrayDeque<>();
        List<Plugin> fresh = new ArrayList<>();

        // 1) Core subsystems: shutdown + config reload, then startup (separate ticks).
        steps.addLast(() -> {
            ConsoleLogger.info("[Reload] Restarting core subsystems (UI-Core stays loaded)...");
            new PluginShutdown(plugin).shutdownPlugin();
            ConsoleLogger.info("[Reload] Reloading config...");
            plugin.reloadConfig();
            PluginStartup.clearJarFileCaches();
        });
        steps.addLast(() -> {
            new PluginStartup(plugin).startupPlugin();
            ConsoleLogger.info("[Reload] Hot-reloading " + family.size()
                    + " addon(s) with real onDisable/onEnable...");
        });

        // 2) Addons: soft disable one by one in reverse load order.
        for (int i = family.size() - 1; i >= 0; i--) {
            final Plugin p = family.get(i);
            steps.addLast(() -> {
                long t0 = System.nanoTime();
                try {
                    if (p instanceof JavaPlugin jp) {
                        HotReloadEngine.softDisable(jp, "reload all");
                    }
                } catch (Throwable t) {
                    ConsoleLogger.error("[HotReload] Disable failed for " + p.getName() + ": " + t.getMessage());
                    t.printStackTrace();
                }
                logSlow("disable", p.getName(), t0);
            });
        }

        // 3) Addons: config + enable one by one in load order.
        for (Plugin p : family) {
            steps.addLast(() -> {
                long t0 = System.nanoTime();
                try {
                    if (!(p instanceof JavaPlugin jp)) {
                        throw new IllegalArgumentException("Not a JavaPlugin: " + p.getName());
                    }
                    jp.reloadConfig();
                    Bukkit.getPluginManager().enablePlugin(jp);
                    fresh.add(jp);
                    ConsoleLogger.info("[HotReload] Enabled " + p.getName()
                            + " v" + p.getPluginMeta().getVersion());
                } catch (Throwable t) {
                    ConsoleLogger.error("[HotReload] " + p.getName() + " failed to reload: " + t.getMessage());
                    t.printStackTrace();
                }
                logSlow("enable", p.getName(), t0);
            });
        }

        // 4) Final report.
        steps.addLast(() -> {
            long time = System.currentTimeMillis() - startMillis;
            int failed = family.size() - fresh.size();
            String failedPart = failed > 0
                    ? MessageUtil.resolved("reload.failed_part",
                            "<gray>, failed: </gray><red>%failed% (see console)</red>",
                            "%failed%", String.valueOf(failed))
                    : "";
            String savePart = savePart(asyncSaveMillis);
            sender.sendMessage(MessageUtil.prefixed("reload.complete",
                    "<dark_green>✔ <green>Success: <gray>Reload complete."));
            sender.sendMessage(MessageUtil.prefixed("reload.summary",
                    "<dark_green>✔ <green>Success: <gray>Addons hot-reloaded: <yellow>%reloaded%/%total%</yellow>"
                            + "%failed%<gray>, </gray><yellow>%time%ms</yellow>%save%",
                    "%reloaded%", String.valueOf(fresh.size()),
                    "%total%", String.valueOf(family.size()),
                    "%failed%", failedPart,
                    "%time%", String.valueOf(time),
                    "%save%", savePart));
            ConsoleLogger.info("[ULTIMATEIMPROVEMENTS] Reload complete in " + time + "ms ("
                    + fresh.size() + "/" + family.size() + " addons hot-reloaded, async save "
                    + asyncSaveMillis + "ms)");
        });

        RecipeBatch.beginBatch();
        new PhasedRunner(plugin, sender, steps, onDone).start();
    }

    /**
     * Core-only reload for {@code /ui reload UI-Core} (or {@code core}): restarts
     * just the core subsystems (listeners/tasks unregister, module shutdown,
     * reloadConfig, startup) WITHOUT disabling the other family plugins.
     * Phased across ticks like the full reload.
     */
    public static void runCoreOnlyPhase(Main plugin, CommandSender sender, long startMillis,
                                        long asyncSaveMillis, Runnable onDone) {
        Deque<Runnable> steps = new ArrayDeque<>();
        steps.addLast(() -> {
            ConsoleLogger.info("[Reload] Restarting core subsystems (core-only reload)...");
            new PluginShutdown(plugin).shutdownPlugin();
            ConsoleLogger.info("[Reload] Reloading config...");
            plugin.reloadConfig();
            PluginStartup.clearJarFileCaches();
        });
        steps.addLast(() -> {
            new PluginStartup(plugin).startupPlugin();
            long time = System.currentTimeMillis() - startMillis;
            sender.sendMessage(MessageUtil.prefixed("reload.core_reloaded",
                    "<dark_green>✔ <green>Success: <gray>UI-Core reloaded (addons untouched)."));
            sender.sendMessage(MessageUtil.prefixed("reload.core_time",
                    "<dark_green>✔ <green>Success: <gray>Reload time: <yellow>%time%ms</yellow>%save%",
                    "%time%", String.valueOf(time),
                    "%save%", savePart(asyncSaveMillis)));
            ConsoleLogger.info("[ULTIMATEIMPROVEMENTS] Core-only reload complete in " + time + "ms");
        });

        RecipeBatch.beginBatch();
        new PhasedRunner(plugin, sender, steps, onDone).start();
    }

    /** Resolves the optional "(async save Xms)" suffix from the config. */
    private static String savePart(long asyncSaveMillis) {
        if (asyncSaveMillis <= 0) return "";
        return MessageUtil.resolved("reload.save_part",
                " <gray>(async save %save%ms)</gray>",
                "%save%", String.valueOf(asyncSaveMillis));
    }

    private static void logSlow(String what, String name, long startNanos) {
        long ms = (System.nanoTime() - startNanos) / 1_000_000L;
        if (ReloadThresholds.isSlow(name, ms)) {
            ConsoleLogger.warn("[Reload] Slow " + what + ": " + name + " took " + ms + "ms");
        }
    }

    /**
     * Runs a queue of main-thread steps with a per-tick time budget: steps keep
     * running in the same tick until the budget is exceeded, then the remainder
     * continues on the next tick. Keeps the main thread responsive during a
     * reload (no multi-second stall / watchdog dump).
     */
    private static final class PhasedRunner {

        private final Main plugin;
        private final CommandSender sender;
        private final Deque<Runnable> steps;
        private final Runnable onDone;
        private boolean finished;

        PhasedRunner(Main plugin, CommandSender sender, Deque<Runnable> steps, Runnable onDone) {
            this.plugin = plugin;
            this.sender = sender;
            this.steps = steps;
            this.onDone = onDone;
        }

        void start() {
            Bukkit.getScheduler().runTask(plugin, this::pump);
        }

        private void pump() {
            long tickStart = System.nanoTime();
            try {
                while (!steps.isEmpty()) {
                    steps.pollFirst().run();
                    if (!steps.isEmpty() && System.nanoTime() - tickStart >= STEP_BUDGET_NANOS) {
                        Bukkit.getScheduler().runTask(plugin, this::pump);
                        return;
                    }
                }
                finish();
            } catch (Throwable t) {
                sender.sendMessage(MessageUtil.prefixed("reload.error_failed",
                        "<dark_red>❌ <red>Error: <gray>Reload failed! Check console."));
                ConsoleLogger.error("[ULTIMATEIMPROVEMENTS] Reload failed: " + t.getMessage());
                t.printStackTrace();
                sender.sendMessage(MessageUtil.prefixed("reload.partial_state",
                        "<yellow>⚠ <gray>Some systems may be in a partial state — a server restart is recommended."));
                finish();
            }
        }

        private void finish() {
            if (finished) return;
            finished = true;
            // Apply all recipe changes queued by the reloaded addons in a
            // single recipe/resource refresh instead of one per recipe.
            RecipeBatch.endBatch();
            try {
                if (onDone != null) onDone.run();
            } catch (Throwable t) {
                ConsoleLogger.warn("[Reload] Completion callback failed: " + t.getMessage());
            }
        }
    }
}
