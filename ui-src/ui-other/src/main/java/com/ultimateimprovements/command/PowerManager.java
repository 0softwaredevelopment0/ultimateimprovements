package com.ultimateimprovements.command;

import com.ultimateimprovements.core.Main;
import com.ultimateimprovements.core.hooks.CoreHooks;
import com.ultimateimprovements.config.MessagesManager;
import com.ultimateimprovements.util.MessageUtil;
import com.ultimateimprovements.util.SoundUtil;
import com.ultimateimprovements.util.Broadcast;
import com.ultimateimprovements.util.ConsoleLogger;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.UUID;

public class PowerManager {

    private static PowerManager instance;

    public enum RequestType {
        STOP,
        RESTART
    }

    private RequestType currentRequest;
    private UUID requesterUuid;
    private String requesterName;
    private BukkitRunnable timeoutTask;

    // Active countdown (manual confirmation or a scheduled restart)
    private BukkitRunnable countdownTask;
    private BossBar activeBossBar;
    private boolean countdownActive;
    private boolean countdownScheduled;
    private RequestType countdownType;
    private long countdownEndsAtMillis;
    private UUID countdownRequesterUuid;

    // Config: timeouts
    private int requestTimeout = 30;
    private int countdownDuration = 10;

    // Config: sound
    private boolean countdownSoundEnabled = true;
    private String countdownSoundName = "BLOCK_NOTE_BLOCK_PLING";
    private float countdownSoundVolume = 1.0f;
    private float countdownSoundPitchBase = 1.2f;
    private float countdownSoundPitchMax = 2.0f;

    // Config: beep rate acceleration
    private boolean beepSpeedupEnabled = true;
    private int beepMinPerSecond = 1;
    private int beepMaxPerSecond = 6;

    // Config: actionbar
    private boolean actionbarEnabled = true;
    private String actionbarFormat = "<red>⚡</red> <white>Сервер %action% через</white> <yellow>%seconds%</yellow> <white>сек</white>";

    // Config: bossbar
    private boolean bossbarEnabled = true;
    private String bossbarColor = "RED";
    private String bossbarStyle = "SOLID";
    private String bossbarText = "<red>⚡ Сервер %action% через</red> <yellow>%seconds%</yellow> <red>сек</red>";

    public static void init() {
        instance = new PowerManager();
        instance.loadConfig();
    }

    public static PowerManager getInstance() {
        return instance;
    }

    public static void reloadConfig() {
        if (instance != null) {
            instance.loadConfig();
        }
    }

    public void loadConfig() {
        FileConfiguration cfg = Main.getInstance().getConfig();
        requestTimeout = cfg.getInt("power.request_timeout", 30);
        countdownDuration = Math.max(3, cfg.getInt("power.countdown_duration", 10));

        // Sound
        countdownSoundEnabled = cfg.getBoolean("power.countdown_sound.enabled", true);
        countdownSoundName = cfg.getString("power.countdown_sound.name", "BLOCK_NOTE_BLOCK_PLING");
        countdownSoundVolume = (float) cfg.getDouble("power.countdown_sound.volume", 1.0);
        countdownSoundPitchBase = (float) cfg.getDouble("power.countdown_sound.pitch_base", 1.2);
        countdownSoundPitchMax = (float) cfg.getDouble("power.countdown_sound.pitch_max", 2.0);

        // Beep rate acceleration
        beepSpeedupEnabled = cfg.getBoolean("power.countdown_sound.beep_speedup.enabled", true);
        beepMinPerSecond = Math.max(1, cfg.getInt("power.countdown_sound.beep_speedup.min_per_second", 1));
        beepMaxPerSecond = Math.max(beepMinPerSecond, cfg.getInt("power.countdown_sound.beep_speedup.max_per_second", 6));

        // ActionBar
        actionbarEnabled = cfg.getBoolean("power.actionbar.enabled", true);
        actionbarFormat = cfg.getString("power.actionbar.format",
                "<red>⚡</red> <white>Server %action% in</white> <yellow>%seconds%</yellow> <white>seconds</white>");

        // BossBar
        bossbarEnabled = cfg.getBoolean("power.bossbar.enabled", true);
        bossbarColor = cfg.getString("power.bossbar.color", "RED");
        bossbarStyle = cfg.getString("power.bossbar.style", "SOLID");
        bossbarText = cfg.getString("power.bossbar.text", "<red>⚡ Server %action% in</red> <yellow>%seconds%</yellow> <red>sec</red>");
    }

    public int getRequestTimeout() {
        return requestTimeout;
    }

    public int getCountdownDuration() {
        return countdownDuration;
    }

    public boolean hasPendingRequest() {
        return currentRequest != null;
    }

    public RequestType getCurrentRequestType() {
        return currentRequest;
    }

    public String getRequesterName() {
        return requesterName;
    }

    public UUID getRequesterUuid() {
        return requesterUuid;
    }

    /** @return true when the uuid owns the pending request or the active countdown. */
    public boolean isRequester(UUID uuid) {
        if (uuid == null) return false;
        if (currentRequest != null && uuid.equals(requesterUuid)) return true;
        return countdownActive && uuid.equals(countdownRequesterUuid);
    }

    public void requestStop(String playerName, UUID playerUuid) {
        this.currentRequest = RequestType.STOP;
        this.requesterName = playerName;
        this.requesterUuid = playerUuid;
        startTimeout();
    }

    public void requestRestart(String playerName, UUID playerUuid) {
        this.currentRequest = RequestType.RESTART;
        this.requesterName = playerName;
        this.requesterUuid = playerUuid;
        startTimeout();
    }

    private void startTimeout() {
        if (timeoutTask != null) {
            timeoutTask.cancel();
        }
        timeoutTask = new BukkitRunnable() {
            @Override
            public void run() {
                cancelRequest(MessagesManager.getString("power.request_timeout_reason",
                        "confirmation window expired"));
            }
        };
        timeoutTask.runTaskLater(Main.getInstance(), 20L * requestTimeout);
    }

    /**
     * Clears a pending request without starting a countdown or notifying anyone.
     * Used when the console confirms its own request and runs the action
     * directly.
     *
     * @return true when a pending request was actually cleared
     */
    public boolean consumePendingRequest() {
        if (currentRequest == null) return false;

        if (timeoutTask != null) {
            timeoutTask.cancel();
            timeoutTask = null;
        }
        currentRequest = null;
        requesterName = null;
        requesterUuid = null;
        return true;
    }

    /**
     * Confirms the request and starts the countdown with:
     * - BossBar (decreasing bar)
     * - ActionBar (remaining seconds)
     * - Smooth beep acceleration (rate + pitch grow continuously)
     * - Chat messages
     */
    public boolean confirmRequest() {
        if (currentRequest == null) return false;

        if (timeoutTask != null) {
            timeoutTask.cancel();
            timeoutTask = null;
        }

        RequestType type = currentRequest;
        UUID requestUuid = requesterUuid;
        currentRequest = null;
        requesterName = null;
        requesterUuid = null;

        return startCountdown(type, countdownDuration, false, requestUuid);
    }

    /**
     * Starts a power action requested by the schedule (no player, no pending request).
     *
     * @return false when another power action is already running
     */
    public boolean startScheduledPowerAction(RequestType type, int durationSeconds) {
        if (currentRequest != null || countdownActive) return false;
        return startCountdown(type == null ? RequestType.RESTART : type, durationSeconds, true, null);
    }

    /**
     * Performs a schedule-triggered action with no extra countdown
     * ({@code [scheduled_restart] delay = "0s"}): announces it once and
     * restarts/stops on the next tick. The pre-warnings and the per-second
     * report already counted down to this moment.
     *
     * @return false when another power action is already running
     */
    public boolean executeScheduledNow(RequestType type) {
        if (currentRequest != null || countdownActive) return false;

        RequestType effective = type == null ? RequestType.RESTART : type;
        String actionMsg = effective == RequestType.STOP
                ? MessagesManager.getString("power.action_stop", "shutting down")
                : MessagesManager.getString("power.action_restart", "restarting");

        Broadcast.sendWithConsole(MessagesManager.getString("power.executing",
                "<dark_gray>[<dark_red>⚠</dark_red>]</dark_gray> <red>Server %action%...</red>")
                .replace("%action%", actionMsg));

        Bukkit.getScheduler().runTaskLater(Main.getInstance(), () -> {
            // "We're shutting down!" — award to everyone online before the power action
            CoreHooks.grantShutdownToAllOnline();
            if (effective == RequestType.STOP) {
                Bukkit.getServer().shutdown();
            } else {
                Bukkit.getServer().restart();
            }
        }, 1L);
        return true;
    }

    /**
     * Runs the shared countdown (BossBar/ActionBar/chat/beeps) and performs the
     * requested action when it reaches zero.
     *
     * @param scheduled true when triggered by {@code ScheduledRestartManager}
     * @param requesterUuid uuid of the player who requested the action, or null
     */
    private boolean startCountdown(RequestType type, int durationSeconds, boolean scheduled,
                                   UUID requesterUuid) {
        if (countdownActive) return false;

        int duration = Math.max(1, durationSeconds);
        countdownActive = true;
        countdownScheduled = scheduled;
        countdownType = type;
        countdownEndsAtMillis = System.currentTimeMillis() + duration * 1000L;
        countdownRequesterUuid = requesterUuid;

        String actionMsg = type == RequestType.STOP
                ? MessagesManager.getString("power.action_stop", "shutting down")
                : MessagesManager.getString("power.action_restart", "restarting");
        String action = type == RequestType.STOP
                ? MessagesManager.getString("power.action_stop_title", "Shutdown")
                : MessagesManager.getString("power.action_restart_title", "Restart");
        int totalTicks = duration * 20;

        // --- BossBar ---
        BossBar bossBar = createBossBar(actionMsg);
        if (bossBar != null) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                bossBar.addPlayer(p);
            }
        }

        // --- Initial broadcast ---
        Broadcast.sendWithConsole(MessagesManager.getString("power.countdown_broadcast",
                "<dark_gray>[<dark_red>⚠</dark_red>]</dark_gray> <red>%action% in</red> <white>%seconds%</white> <red>seconds!</red>")
                .replace("%action%", action)
                .replace("%seconds%", String.valueOf(duration)));
        playBeepToAll(calcPitch(0.0));

        // --- Repeating countdown task (every tick — smooth acceleration) ---
        countdownTask = new BukkitRunnable() {
            int tick = 0;                  // how many ticks passed (0..totalTicks)
            int beepCounter = 1;           // counter for the interval between beeps
            int lastDisplaySecond = -1;     // last second when the display was updated

            @Override
            public void run() {
                // How many seconds remain
                int currentSecond = duration - (tick / 20);

                // --- Last tick — execute ---
                if (currentSecond < 0) {
                    try {
                        Broadcast.sendWithConsole(MessagesManager.getString("power.executing",
                                "<dark_gray>[<dark_red>⚠</dark_red>]</dark_gray> <red>Server %action%...</red>")
                                .replace("%action%", actionMsg));
                        playBeepToAll(countdownSoundPitchMax);

                        // "We're shutting down!" — award to everyone online before the power action
                        CoreHooks.grantShutdownToAllOnline();

                        if (type == RequestType.STOP) {
                            Bukkit.getServer().shutdown();
                        } else {
                            Bukkit.getServer().restart();
                        }
                    } finally {
                        finishCountdown();
                        cancel();
                    }
                    return;
                }

                // --- Updates once per second (chat + actionbar + bossbar title) ---
                if (currentSecond != lastDisplaySecond) {
                    lastDisplaySecond = currentSecond;

                    // Chat (last 5 seconds)
                    if (currentSecond <= 5 && currentSecond > 0) {
                        String secWord;
                        if (currentSecond == 1) secWord = "second";
                        else secWord = "seconds";
                        Broadcast.sendWithConsole(MessagesManager.getString("power.countdown_seconds",
                                "<red>Server %action% in</red> <white>%seconds%</white> <red>%unit%...</red>")
                                .replace("%action%", actionMsg)
                                .replace("%seconds%", String.valueOf(currentSecond))
                                .replace("%unit%", secWord));
                    }

                    // ActionBar
                    if (actionbarEnabled) {
                        String barText = actionbarFormat
                                .replace("%action%", actionMsg)
                                .replace("%seconds%", String.valueOf(currentSecond));
                        for (Player p : Bukkit.getOnlinePlayers()) {
                            p.sendActionBar(MessageUtil.parse(barText));
                        }
                    }

                    // BossBar title (only on second change — no need for extra packets)
                    if (bossBar != null) {
                        String barTitle = bossbarText
                                .replace("%action%", actionMsg)
                                .replace("%seconds%", String.valueOf(Math.max(0, currentSecond)));
                        bossBar.setTitle(MessageUtil.legacy(barTitle));
                    }
                }

                // --- BossBar progress: smooth update EVERY TICK ---
                if (bossBar != null) {
                    // Smooth progress: from 1.0 to 0.0
                    double bossProgress = (double) (totalTicks - tick) / totalTicks;
                    bossBar.setProgress(Math.max(0.0, Math.min(1.0, bossProgress)));

                    // Add new players (e.g. those who joined during the countdown)
                    for (Player p : Bukkit.getOnlinePlayers()) {
                        if (!bossBar.getPlayers().contains(p)) {
                            bossBar.addPlayer(p);
                        }
                    }
                }

                // --- Smooth beep acceleration ---
                if (countdownSoundEnabled) {
                    // Progress from 0.0 to 1.0 at the tick level (continuous)
                    double progress = (double) tick / totalTicks;

                    // Current interval between beeps (smoothly from 20 to minInterval)
                    int interval;
                    if (beepSpeedupEnabled) {
                        int maxInterval = 20;
                        int minInterval = Math.max(2, 20 / Math.max(1, beepMaxPerSecond));
                        interval = (int) (maxInterval - (maxInterval - minInterval) * Math.min(1.0, progress));
                        interval = Math.max(minInterval, interval);
                    } else {
                        interval = 20;
                    }

                    // Beep when the counter reaches the interval
                    if (beepCounter >= interval) {
                        playBeepToAll(calcPitch(progress));
                        beepCounter = 0;
                    }
                    beepCounter++;
                }

                tick++;
            }
        };
        countdownTask.runTaskTimer(Main.getInstance(), 0L, 1L); // every tick!
        activeBossBar = bossBar;

        return true;
    }

    /** Clears the countdown state and removes its BossBar (idempotent). */
    private void finishCountdown() {
        countdownActive = false;
        countdownScheduled = false;
        countdownType = null;
        countdownEndsAtMillis = 0L;
        countdownRequesterUuid = null;
        countdownTask = null;
        if (activeBossBar != null) {
            activeBossBar.removeAll();
            activeBossBar = null;
        }
    }

    /** @return true while a restart/shutdown countdown (manual or scheduled) is running. */
    public boolean hasActiveCountdown() {
        return countdownActive;
    }

    /** @return true when the active countdown was started by the schedule. */
    public boolean isScheduledCountdownActive() {
        return countdownActive && countdownScheduled;
    }

    /** @return localized title of the active planned action ("Restart"/"Shutdown"). */
    public String getScheduledActionTitle() {
        if (!countdownActive) return "";
        return countdownType == RequestType.STOP
                ? MessagesManager.getString("power.action_stop_title", "Shutdown")
                : MessagesManager.getString("power.action_restart_title", "Restart");
    }

    /** @return whole seconds left on the active countdown, or 0. */
    public int getCountdownRemainingSeconds() {
        if (!countdownActive) return 0;
        long millis = countdownEndsAtMillis - System.currentTimeMillis();
        return (int) Math.max(0L, (millis + 999L) / 1000L);
    }

    /**
     * Cancels a countdown started by the schedule and tells everyone.
     *
     * @return true when a scheduled countdown was actually running
     */
    public boolean cancelScheduledCountdown(String cancelerName) {
        if (!isScheduledCountdownActive()) return false;

        RequestType cancelledType = countdownType;
        if (countdownTask != null) {
            countdownTask.cancel();
            countdownTask = null;
        }
        finishCountdown();

        String by = cancelerName == null || cancelerName.isBlank() ? "Console" : cancelerName;
        String actionTitle = cancelledType == RequestType.STOP
                ? MessagesManager.getString("power.action_stop_title", "Shutdown")
                : MessagesManager.getString("power.action_restart_title", "Restart");
        Broadcast.sendWithConsole(MessagesManager.getString("power.scheduled_cancelled",
                "<dark_gray>[<dark_red>⚠</dark_red>]</dark_gray> <red>Scheduled %action% cancelled</red> <white>%by%</white><red>.</red>")
                .replace("%action%", actionTitle)
                .replace("%by%", by));
        return true;
    }

    /**
     * Cancels any active countdown (manual or scheduled) and tells everyone.
     *
     * @return true when a countdown was actually running
     */
    public boolean cancelActiveCountdown(String cancelerName) {
        if (!countdownActive) return false;

        RequestType cancelledType = countdownType;
        boolean scheduled = countdownScheduled;
        if (countdownTask != null) {
            countdownTask.cancel();
            countdownTask = null;
        }
        finishCountdown();

        String by = cancelerName == null || cancelerName.isBlank() ? "Console" : cancelerName;
        String actionTitle = cancelledType == RequestType.STOP
                ? MessagesManager.getString("power.action_stop_title", "Shutdown")
                : MessagesManager.getString("power.action_restart_title", "Restart");
        if (scheduled) {
            Broadcast.sendWithConsole(MessagesManager.getString("power.scheduled_cancelled",
                    "<dark_gray>[<dark_red>⚠</dark_red>]</dark_gray> <red>Scheduled %action% cancelled</red> <white>%by%</white><red>.</red>")
                    .replace("%action%", actionTitle)
                    .replace("%by%", by));
        } else {
            Broadcast.sendWithConsole(MessagesManager.getString("power.cancelled_manual",
                    "<dark_gray>[<dark_red>⚠</dark_red>]</dark_gray> <red>Server %action% was cancelled</red> <white>%by%</white><red>.</red>")
                    .replace("%action%", actionTitle)
                    .replace("%by%", by));
        }
        return true;
    }

    /**
     * Computes the pitch for smooth acceleration by progress 0.0..1.0.
     */
    private float calcPitch(double progress) {
        progress = Math.max(0.0, Math.min(1.0, progress));
        return (float) (countdownSoundPitchBase
                + (countdownSoundPitchMax - countdownSoundPitchBase) * progress);
    }

    /**
     * Creates and returns the BossBar for the countdown.
     */
    private BossBar createBossBar(String actionMsg) {
        if (!bossbarEnabled) return null;

        BarColor color;
        try {
            color = BarColor.valueOf(bossbarColor);
        } catch (IllegalArgumentException e) {
            color = BarColor.RED;
        }

        BarStyle style;
        try {
            style = BarStyle.valueOf(bossbarStyle);
        } catch (IllegalArgumentException e) {
            style = BarStyle.SOLID;
        }
        String text = bossbarText.replace("%action%", actionMsg);

        return Bukkit.createBossBar(MessageUtil.legacy(text), color, style);
    }

    /**
     * Plays the "beep" sound to all players with the given pitch.
     */
    private void playBeepToAll(float pitch) {
        if (!countdownSoundEnabled) return;

        Sound sound = SoundUtil.getSound(countdownSoundName);
        if (sound == null) {
            ConsoleLogger.warn("[POWER] Unknown sound: " + countdownSoundName);
            return;
        }

        for (Player player : Bukkit.getOnlinePlayers()) {
            player.playSound(player.getLocation(), sound, countdownSoundVolume, pitch);
        }
    }

    /**
     * Cancels the active request (by a player command or the console).
     */
    public String undoRequest(String cancelerName) {
        if (currentRequest == null) {
            // A scheduled or already-counting-down action can be cancelled like
            // a pending request; the schedule slot is already consumed, so it
            // will not fire again today.
            if (countdownActive) {
                String action = countdownType == RequestType.STOP
                        ? MessagesManager.getString("power.action_stop_title", "Shutdown")
                        : MessagesManager.getString("power.action_restart_title", "Restart");
                cancelActiveCountdown(cancelerName);
                return action;
            }
            return null;
        }

        if (timeoutTask != null) {
            timeoutTask.cancel();
            timeoutTask = null;
        }

        RequestType type = currentRequest;
        String requester = requesterName;
        UUID requesterId = requesterUuid;

        currentRequest = null;
        requesterName = null;
        requesterUuid = null;

        String action = type == RequestType.STOP
                ? MessagesManager.getString("power.action_stop_title", "Shutdown")
                : MessagesManager.getString("power.action_restart_title", "Restart");

        // Notify the requesting player
        if (requesterId != null) {
            Player player = Bukkit.getPlayer(requesterId);
            if (player != null && player.isOnline()) {
                String msg = MessagesManager.getString("power.cancelled_by_player",
                        "<dark_gray>[<dark_red>⚠</dark_red>]</dark_gray> <red>Server %action% was cancelled</red> <white>%by_player%</white><red>.</red>")
                        .replace("%action%", action)
                        .replace("%by_player%", cancelerName != null && !cancelerName.equalsIgnoreCase(requester) ? cancelerName : "");
                player.sendMessage(MessageUtil.legacy(msg));
            }
        }

        // Notify console
        String consoleMsg = MessagesManager.getString("power.cancelled_console",
                "<dark_gray>[<dark_red>⚠</dark_red>]</dark_gray> <red>Server %action% cancelled%by%%from%.</red>")
                .replace("%action%", action)
                .replace("%by%", cancelerName != null ? " (" + cancelerName + ")" : "")
                .replace("%from%", requester != null ? ". Request from " + requester : "");
        Bukkit.getConsoleSender().sendMessage(MessageUtil.parse(consoleMsg));

        return action;
    }

    /**
     * Automatic request cancellation (by timeout).
     */
    public void cancelRequest(String reason) {
        if (currentRequest == null) return;

        if (timeoutTask != null) {
            timeoutTask.cancel();
            timeoutTask = null;
        }

        RequestType type = currentRequest;
        String requester = requesterName;
        UUID requesterId = requesterUuid;

        currentRequest = null;
        requesterName = null;
        requesterUuid = null;

        String action = type == RequestType.STOP
                ? MessagesManager.getString("power.action_stop_title", "Shutdown")
                : MessagesManager.getString("power.action_restart_title", "Restart");

        // Try to message the requesting player
        if (requesterId != null) {
            Player player = Bukkit.getPlayer(requesterId);
            if (player != null && player.isOnline()) {
                String msg = MessagesManager.getString("power.cancelled_auto",
                        "<dark_gray>[<dark_red>⚠</dark_red>]</dark_gray> <red>Server %action% was automatically cancelled: %reason%</red>")
                        .replace("%action%", action)
                        .replace("%reason%", reason);
                player.sendMessage(MessageUtil.legacy(msg));
            }
        }

        String consoleMsg = MessagesManager.getString("power.cancelled_console",
                "<dark_gray>[<dark_red>⚠</dark_red>]</dark_gray> <red>Server %action% cancelled%by%%from%.</red>")
                .replace("%action%", action)
                .replace("%by%", "")
                .replace("%from%", requester != null ? " (request from " + requester + ")" : "");
        Bukkit.getConsoleSender().sendMessage(MessageUtil.parse(consoleMsg));
    }

    /**
     * Immediate execution (without confirmation, for the console).
     */
    public void executeDirect(boolean isRestart) {
        if (isRestart) {
            Broadcast.sendWithConsole(MessagesManager.getString("power.direct_restart",
                    "<dark_gray>[<dark_red>⚠</dark_red>]</dark_gray> <red>Server restarting (console command)...</red>"));
            Bukkit.getScheduler().runTaskLater(Main.getInstance(), () -> {
                // "We're shutting down!" — award to everyone online before the power action
                CoreHooks.grantShutdownToAllOnline();
                Bukkit.getServer().restart();
            }, 1L);
        } else {
            Broadcast.sendWithConsole(MessagesManager.getString("power.direct_stop",
                    "<dark_gray>[<dark_red>⚠</dark_red>]</dark_gray> <red>Server shutting down (console command)...</red>"));
            Bukkit.getScheduler().runTaskLater(Main.getInstance(), () -> {
                // "We're shutting down!" — award to everyone online before the power action
                CoreHooks.grantShutdownToAllOnline();
                Bukkit.getServer().shutdown();
            }, 1L);
        }
    }
}
