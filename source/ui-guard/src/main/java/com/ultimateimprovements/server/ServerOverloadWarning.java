package com.ultimateimprovements.server;

import com.ultimateimprovements.config.MessagesManager;
import com.ultimateimprovements.core.Main;
import com.ultimateimprovements.util.ConsoleLogger;
import com.ultimateimprovements.util.MessageUtil;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.scheduler.BukkitRunnable;

/**
 * Staff alerts when the server MSPT crosses the configured warning levels.
 * <p>
 * Uses the shared {@link OverloadMeter} (5-second average by default, or raw
 * tick gap when {@code server_overload_warning.metric = "raw"}). The alerts are
 * edge-triggered on the first sample that crosses the threshold, and each level
 * has recovery hysteresis: it only re-arms after MSPT stayed below
 * {@code threshold - recovery_hysteresis_mspt} for {@code recovery_seconds}.
 * Chat alerts and console lines share the per-channel cooldown
 * ({@code notify_cooldown_seconds}), so neither spams while the alert stays
 * active.
 */
public class ServerOverloadWarning extends BukkitRunnable {

    private final HysteresisAlert highAlert = new HysteresisAlert();
    private final HysteresisAlert criticalAlert = new HysteresisAlert();

    private boolean enabled = true;
    private double highMspt = 40.0;
    private double criticalMspt = 50.0;
    private double hysteresisMs = 5.0;
    private int recoverySeconds = 10;
    private boolean consoleLog = true;

    private boolean warnedThresholdOrder = false;

    private static ServerOverloadWarning instance;

    public ServerOverloadWarning() {
        instance = this;
        reloadConfig();
    }

    public static void reload() {
        if (instance != null) {
            instance.reloadConfig();
            ConsoleLogger.info("[OVERLOAD_WARNING] Config reloaded (enabled=" + instance.enabled + ")");
        }
    }

    public void reloadConfig() {
        FileConfiguration cfg = Main.getInstance().getConfig();
        enabled = cfg.getBoolean("server_overload_warning.enabled", true);
        highMspt = cfg.getDouble("server_overload_warning.high_mspt", 40.0);
        criticalMspt = cfg.getDouble("server_overload_warning.critical_mspt", 50.0);
        hysteresisMs = Math.max(0.0, cfg.getDouble("server_overload_warning.recovery_hysteresis_mspt", 5.0));
        recoverySeconds = Math.max(0, cfg.getInt("server_overload_warning.recovery_seconds", 10));
        consoleLog = cfg.getBoolean("server_overload_warning.console_log", true);

        if (highMspt > criticalMspt) {
            if (!warnedThresholdOrder) {
                warnedThresholdOrder = true;
                ConsoleLogger.warn("[OVERLOAD_WARNING] server_overload_warning.high_mspt ("
                        + highMspt + ") is greater than critical_mspt (" + criticalMspt
                        + ") — using " + criticalMspt + " for both thresholds.");
            }
            highMspt = criticalMspt;
        }
        if (hysteresisMs >= highMspt) {
            hysteresisMs = Math.max(0.0, highMspt - 1.0);
        }

        long cooldownMs = Math.max(0L, cfg.getLong("server_overload_warning.notify_cooldown_seconds", 30)) * 1000L;
        ServerOverloadNotify.setCooldown(ServerOverloadNotify.Channel.WARNING, cooldownMs);
        ServerOverloadNotify.setCooldown(ServerOverloadNotify.Channel.CRITICAL, cooldownMs);
        ServerOverloadNotify.setCooldown(ServerOverloadNotify.Channel.REDSTONE, cooldownMs);
        ServerOverloadNotify.setCooldown(ServerOverloadNotify.Channel.UNLOCK, cooldownMs);
        OverloadMeter.reloadMetric();
    }

    @Override
    public void run() {
        if (!enabled) {
            highAlert.reset();
            criticalAlert.reset();
            return;
        }

        double mspt = OverloadMeter.currentMspt();
        long now = System.nanoTime();
        long recoveryNanos = recoverySeconds * 1_000_000_000L;

        boolean criticalFired = criticalAlert.update(
                mspt >= criticalMspt,
                mspt < criticalMspt - hysteresisMs,
                now, recoveryNanos);
        boolean highFired = highAlert.update(
                mspt >= highMspt,
                mspt < highMspt - hysteresisMs,
                now, recoveryNanos);

        if (criticalFired) {
            String message = MessageUtil.PREFIX + MessagesManager.getString(
                    "server_overload_warning.critical",
                    "<white>Server MSPT is exceeding maximum operation parameters! <dark_gray>(<yellow>%mspt%<dark_gray>)")
                    .replace("%mspt%", String.format("%.1f", mspt));
            boolean sent = ServerOverloadNotify.broadcast(ServerOverloadNotify.Channel.CRITICAL, message);
            if (sent && consoleLog) {
                ConsoleLogger.log("<red>MSPT=" + String.format("%.1f", mspt)
                        + " — critical threshold!</red>");
            }
        }
        if (highFired) {
            String message = MessageUtil.PREFIX + MessagesManager.getString(
                    "server_overload_warning.high",
                    "<white>Server MSPT is exceeding safe operation parameters! <dark_gray>(<yellow>%mspt%<dark_gray>)")
                    .replace("%mspt%", String.format("%.1f", mspt));
            boolean sent = ServerOverloadNotify.broadcast(ServerOverloadNotify.Channel.WARNING, message);
            if (sent && consoleLog) {
                ConsoleLogger.log("<yellow>MSPT=" + String.format("%.1f", mspt)
                        + " — safe operation exceeded!</yellow>");
            }
        }
    }
}
