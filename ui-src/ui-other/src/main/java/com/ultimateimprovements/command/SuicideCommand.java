package com.ultimateimprovements.command;

import com.ultimateimprovements.core.Main;
import com.ultimateimprovements.core.hooks.CoreHooks;
import com.ultimateimprovements.config.MessagesManager;
import com.ultimateimprovements.util.MessageUtil;
import com.ultimateimprovements.util.SoundUtil;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Handles the /ui suicide command — two-stage confirmation with a timer.
 */
public class SuicideCommand {

    // Players who confirmed suicide (waiting for the timer)
    private static final HashMap<UUID, Boolean> suicideConfirmed = new HashMap<>();
    private static final HashMap<UUID, BukkitRunnable> suicideTasks = new HashMap<>();
    private static final HashMap<UUID, Long> suicideCooldowns = new HashMap<>();

    // Players about to die from a suicide countdown (to override the death message)
    private static final Set<UUID> suicideDeaths = new HashSet<>();

    // Active bossbars, so a countdown cancelled on quit can be torn down cleanly
    private static final HashMap<UUID, BossBar> suicideBossBars = new HashMap<>();

    // Countdowns started by the player themselves (forced ones are not notified on quit)
    private static final Set<UUID> suicideSelfInitiated = new HashSet<>();

    // Players whose countdown was cancelled by leaving; notified on the next join
    private static final Set<UUID> pendingQuitCancelNotices = new HashSet<>();

    public static boolean execute(Player player) {
        UUID uuid = player.getUniqueId();
        FileConfiguration cfg = Main.getInstance().getConfig();

        // =========================
        // CONFIG SETTINGS
        // =========================
        int countdownDuration = cfg.getInt("suicide.countdown_duration", 10);
        int cooldownSeconds = cfg.getInt("suicide.cooldown_seconds", 10);
        int confirmTimeout = cfg.getInt("suicide.confirm_timeout", 30);

        // =========================
        // COOLDOWN
        // =========================
        if (suicideCooldowns.containsKey(uuid)) {
            long remaining = (suicideCooldowns.get(uuid) - System.currentTimeMillis()) / 1000;
            if (remaining > 0) {
            String msg = MessagesManager.getString("suicide.messages.cooldown_message",
                    "<dark_red>❌</dark_red> <red>Please wait</red> <yellow>%seconds%</yellow> <red>seconds before using this again!</red>");
                player.sendMessage(MessageUtil.parse(msg.replace("%seconds%", String.valueOf(remaining))));
                return true;
            } else {
                suicideCooldowns.remove(uuid);
            }
        }

        // =========================
        // CHECK: an active timer already exists
        // =========================
        if (suicideTasks.containsKey(uuid)) {
            String msg = MessagesManager.getString("suicide.messages.already_running",
                    "<dark_red>❌</dark_red> <red>You already have a countdown running!</red>");
            player.sendMessage(MessageUtil.parse(msg));
            return true;
        }

        // =========================
        // STAGE 1: CONFIRMATION
        // =========================
        if (!suicideConfirmed.getOrDefault(uuid, false)) {
            suicideConfirmed.put(uuid, true);

            String warningTitle = MessagesManager.getString("suicide.messages.warning_title", "<dark_red>☠</dark_red> <red>WARNING!</red>");
            String warningText = MessagesManager.getString("suicide.messages.warning_text", "<white>You are about to commit suicide!</white>");
            String warningNoCancel = MessagesManager.getString("suicide.messages.warning_no_cancel", "<red>⚠ This cannot be undone after confirmation!</red>");
            String warningConfirmHint = MessagesManager.getString("suicide.messages.warning_confirm_hint", "<yellow>Type</yellow> <white>/ui suicide</white> <yellow>again to confirm and start the countdown.</yellow>");
            String warningCancelHint = MessagesManager.getString("suicide.messages.warning_cancel_hint", "<gray>If you change your mind — just wait</gray> <yellow>%timeout%</yellow><gray> seconds and the request will expire.</gray>")
                    .replace("%timeout%", String.valueOf(confirmTimeout));

            player.sendMessage("");
            player.sendMessage(MessageUtil.parse("<dark_gray>┏━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━┓"));
            player.sendMessage(MessageUtil.parse("<dark_gray>┃ " + warningTitle));
            player.sendMessage(MessageUtil.parse("<dark_gray>┃"));
            player.sendMessage(MessageUtil.parse("<dark_gray>┃ " + warningText));
            player.sendMessage(MessageUtil.parse("<dark_gray>┃"));
            player.sendMessage(MessageUtil.parse("<dark_gray>┃ " + warningNoCancel));
            player.sendMessage(MessageUtil.parse("<dark_gray>┃"));

            net.kyori.adventure.text.Component confirmButton = net.kyori.adventure.text.Component.text("[✔ Confirm suicide]")
                    .color(net.kyori.adventure.text.format.NamedTextColor.GREEN)
                    .clickEvent(net.kyori.adventure.text.event.ClickEvent.runCommand("/ui suicide"))
                    .hoverEvent(net.kyori.adventure.text.event.HoverEvent.showText(
                            MessageUtil.parse("<green>Press to confirm a suicide\n<red>⚠ Cancelling after confirming impossible!")));
            player.sendMessage(MessageUtil.parse("<dark_gray>┃     <dark_green>[").append(confirmButton).append(MessageUtil.parse("<dark_green>]")));

            player.sendMessage(MessageUtil.parse("<dark_gray>┃   <gray>or enter <white>/ui suicide<gray> again"));
            player.sendMessage(MessageUtil.parse("<dark_gray>┃"));
            player.sendMessage(MessageUtil.parse("<dark_gray>┃ " + warningCancelHint));
            player.sendMessage(MessageUtil.parse("<dark_gray>┗━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━┛"));
            player.sendMessage("");

            String warningSound = cfg.getString("suicide.sounds.warning", "BLOCK_NOTE_BLOCK_PLING");
            Sound warningSnd = SoundUtil.getSound(warningSound);
            if (warningSnd != null) {
                player.playSound(player.getLocation(), warningSnd, 1.0f, 0.5f);
            }

            // Auto-reset of the confirmation
            long confirmTimeoutTicks = confirmTimeout * 20L;
            new BukkitRunnable() {
                @Override
                public void run() {
                    if (suicideConfirmed.remove(uuid) != null) {
                        String timeoutMsg = MessagesManager.getString("suicide.messages.timeout_message",
                                "<yellow>ℹ</yellow> <white>Suicide request cancelled (timed out).</white>");
                        player.sendMessage(MessageUtil.parse(timeoutMsg));
                    }
                }
            }.runTaskLater(Main.getInstance(), confirmTimeoutTicks);

            return true;
        }

        // =========================
        // STAGE 2: START THE TIMER (confirmed, no cancellation)
        // =========================
        suicideConfirmed.remove(uuid);
        grantSuicideAdvancement(player);
        startCountdown(player, countdownDuration, cooldownSeconds, true);
        return true;
    }

    /**
     * Grants the {@code ui:datapack/suicide} achievement when the player
     * confirms the suicide (second {@code /ui suicide}).
     */
    private static void grantSuicideAdvancement(Player player) {
        try {
            var adv = Bukkit.getAdvancement(new org.bukkit.NamespacedKey("ui", "datapack/suicide"));
            if (adv != null) {
                var progress = player.getAdvancementProgress(adv);
                if (!progress.isDone()) {
                    progress.awardCriteria("1");
                }
            }
        } catch (Exception ignored) {}
    }

    // =========================
    // FORCE SUICIDE (by another player)
    // =========================
    public static void forceExecute(Player target, Player sender) {
        forceExecute(target, sender.getName());
    }

    /** Same as {@link #forceExecute(Player, Player)} for the server console / RCON. */
    public static void forceExecute(Player target, String senderName) {
        FileConfiguration cfg = Main.getInstance().getConfig();
        int countdownDuration = cfg.getInt("suicide.countdown_duration", 10);
        int cooldownSeconds = cfg.getInt("suicide.cooldown_seconds", 10);

        // Cancel any active suicide countdown on the target
        cleanup(target.getUniqueId());

        // Send forced-suicide message to the target
        target.sendMessage("");
        target.sendMessage(MessageUtil.parse("<dark_gray>┏━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━┓"));
        target.sendMessage(MessageUtil.parse("<dark_gray>┃   " + MessagesManager.getString("suicide.messages.forced_title", "<dark_red>☠</dark_red> <red>FORCE SUICIDE!</red>")));
        target.sendMessage(MessageUtil.parse("<dark_gray>┃"));
        target.sendMessage(MessageUtil.parse("<dark_gray>┃   " + MessagesManager.getString("suicide.messages.forced_body", "<gray>Player </gray><white>%sender%</white><gray> is force-suiciding you.</gray>").replace("%sender%", senderName)));
        target.sendMessage(MessageUtil.parse("<dark_gray>┃   " + MessagesManager.getString("suicide.messages.forced_nocancel", "<red>Cannot be cancelled!</red>")));
        target.sendMessage(MessageUtil.parse("<dark_gray>┗━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━┛"));
        target.sendMessage("");

        startCountdown(target, countdownDuration, cooldownSeconds, false);
    }

    // =========================
    // START COUNTDOWN (shared by self-suicide and forced suicide)
    // =========================
    private static void startCountdown(Player player, int countdownDuration, int cooldownSeconds,
                                       boolean selfInitiated) {
        UUID uuid = player.getUniqueId();
        FileConfiguration cfg = Main.getInstance().getConfig();

        // =========================
        // BOSSBAR
        // =========================
        String bossColorStr = cfg.getString("suicide.bossbar.color", "RED");
        String bossStyleStr = cfg.getString("suicide.bossbar.style", "SOLID");
        String bossTitle = MessagesManager.getString("suicide.bossbar.title", "<dark_red>☠</dark_red> <red>Suicide in</red> <yellow>%seconds%</yellow> <red>seconds</red>");

        BarColor bossColor;
        try {
            bossColor = BarColor.valueOf(bossColorStr.toUpperCase());
        } catch (IllegalArgumentException e) {
            bossColor = BarColor.RED;
        }
        BarStyle bossStyle;
        try {
            bossStyle = BarStyle.valueOf(bossStyleStr.toUpperCase());
        } catch (IllegalArgumentException e) {
            bossStyle = BarStyle.SOLID;
        }

        BossBar bossBar = Bukkit.createBossBar(
                MessageUtil.legacy(bossTitle.replace("%seconds%", String.valueOf(countdownDuration))),
                bossColor,
                bossStyle
        );
        bossBar.addPlayer(player);
        bossBar.setProgress(1.0);
        suicideBossBars.put(uuid, bossBar);
        if (selfInitiated) {
            suicideSelfInitiated.add(uuid);
        } else {
            suicideSelfInitiated.remove(uuid);
        }

        // =========================
        // CHAT: initial message
        // =========================
        String confirmedTitle = MessagesManager.getString("suicide.messages.confirmed_title", "<dark_red>☠</dark_red> <red>Countdown started!</red>");
        String confirmedNoCancel = MessagesManager.getString("suicide.messages.confirmed_no_cancel", "<red>Cannot be cancelled!</red>");

        player.sendMessage("");
        player.sendMessage(MessageUtil.parse("<dark_gray>┏━━━━━━━━━━━━━━━━━━━━━━━━━━━━┓"));
        player.sendMessage(MessageUtil.parse("<dark_gray>┃ " + confirmedTitle));
        player.sendMessage(MessageUtil.parse("<dark_gray>┃"));
        player.sendMessage(MessageUtil.parse("<dark_gray>┃ " + confirmedNoCancel));
        player.sendMessage(MessageUtil.parse("<dark_gray>┗━━━━━━━━━━━━━━━━━━━━━━━━━━━━┛"));
        player.sendMessage("");

        playSuicideBeep(player, 1.2f);

        // =========================
        // COUNTDOWN TIMER (every tick)
        // =========================
        int duration = countdownDuration;
        int totalTicks = duration * 20;
        String tickSoundName = cfg.getString("suicide.sounds.tick", "BLOCK_NOTE_BLOCK_PLING");
        String finishSoundName = cfg.getString("suicide.sounds.finish", "ENTITY_LIGHTNING_BOLT_THUNDER");
        String timerActionbar = MessagesManager.getString("suicide.messages.timer_actionbar", "<red><bold>☠</bold></red> <white>Suicide in</white> <yellow><bold>%seconds%</bold></yellow> <white>seconds</white>");
        String timerChat = MessagesManager.getString("suicide.messages.timer_chat", "<dark_gray>[<dark_red>☠</dark_red>]</dark_gray> <red>Suicide in</red> <yellow>%seconds%</yellow> <red>seconds...</red>");
        String deathMsg = MessagesManager.getString("suicide.messages.death_message", "<dark_gray>[<dark_red>☠</dark_red>]</dark_gray> <red>You have committed suicide...</red>");

        final Sound tickSound = parseSound(tickSoundName, Sound.BLOCK_NOTE_BLOCK_PLING);
        final Sound finishSound = parseSound(finishSoundName, Sound.ENTITY_LIGHTNING_BOLT_THUNDER);

        BukkitRunnable task = new BukkitRunnable() {
            int tick = 0;
            int beepCounter = 0;
            int lastDisplaySecond = -1;

            @Override
            public void run() {
                // Safety net: never touch a player who already left the server
                if (!player.isOnline()) {
                    bossBar.removeAll();
                    suicideTasks.remove(uuid);
                    suicideBossBars.remove(uuid);
                    suicideSelfInitiated.remove(uuid);
                    cancel();
                    return;
                }

                int currentSecond = duration - (tick / 20);

                if (currentSecond < 0) {
                    bossBar.removeAll();
                    suicideTasks.remove(uuid);
                    suicideBossBars.remove(uuid);
                    suicideSelfInitiated.remove(uuid);
                    suicideCooldowns.put(uuid, System.currentTimeMillis() + cooldownSeconds * 1000L);

                    player.sendMessage(MessageUtil.parse(deathMsg));
                    player.playSound(player.getLocation(), finishSound, 1.0f, 1.0f);
                    suicideDeaths.add(uuid);
                    if (selfInitiated) {
                        CoreHooks.onSuicide(player);
                    }
                    player.setHealth(0);
                    cancel();
                    return;
                }

                if (currentSecond != lastDisplaySecond) {
                    lastDisplaySecond = currentSecond;

                    if (currentSecond <= 5 && currentSecond > 0) {
                        player.sendMessage(MessageUtil.parse(timerChat.replace("%seconds%", String.valueOf(currentSecond))));
                    }

                    player.sendActionBar(MessageUtil.parse(timerActionbar.replace("%seconds%", String.valueOf(currentSecond))));

                    bossBar.setTitle(MessageUtil.legacy(bossTitle.replace("%seconds%", String.valueOf(currentSecond))));
                }

                double progress = (double) (totalTicks - tick) / totalTicks;
                bossBar.setProgress(Math.max(0.0, Math.min(1.0, progress)));

                int interval = Math.max(4, 20 - (tick * 16 / totalTicks));
                if (beepCounter >= interval) {
                    double p = (double) tick / totalTicks;
                    float pitch = (float) (1.2 + 1.3 * Math.min(1.0, p));
                    player.playSound(player.getLocation(), tickSound, 1.0f, pitch);
                    beepCounter = 0;
                }
                beepCounter++;

                tick++;
            }
        };

        task.runTaskTimer(Main.getInstance(), 0L, 1L);
        suicideTasks.put(uuid, task);
    }

    /**
     * Consumes (and clears) the "died from suicide" marker for a player,
     * so the death listener can override the death message exactly once.
     *
     * @return true if the death was caused by a suicide countdown
     */
    public static boolean consumeSuicideDeath(UUID uuid) {
        return suicideDeaths.remove(uuid);
    }

    public static void cleanup(UUID uuid) {
        suicideConfirmed.remove(uuid);
        suicideDeaths.remove(uuid);
        BossBar bossBar = suicideBossBars.remove(uuid);
        if (bossBar != null) {
            bossBar.removeAll();
        }
        suicideSelfInitiated.remove(uuid);
        BukkitRunnable task = suicideTasks.remove(uuid);
        if (task != null) {
            task.cancel();
        }
    }

    /**
     * Cancels an active countdown because the player left the server, so the
     * pending {@code setHealth(0)} never runs and the death is not recorded
     * as a suicide.
     * <p>
     * For self-initiated countdowns the cancellation notice is queued and
     * delivered on the next join (see {@link #consumeQuitCancelNotice(UUID)});
     * forced countdowns are cancelled silently.
     *
     * @return true if a countdown was actually running and got cancelled
     */
    public static boolean cancelOnQuit(UUID uuid) {
        boolean wasSelfInitiated = suicideSelfInitiated.contains(uuid);
        boolean running = suicideTasks.containsKey(uuid);

        cleanup(uuid);

        if (running) {
            if (wasSelfInitiated) {
                pendingQuitCancelNotices.add(uuid);
            }
            return true;
        }
        return false;
    }

    /**
     * Consumes the "countdown cancelled because you left" notice that was
     * queued by {@link #cancelOnQuit(UUID)}.
     *
     * @return true if the player should be told their countdown was cancelled
     */
    public static boolean consumeQuitCancelNotice(UUID uuid) {
        return pendingQuitCancelNotices.remove(uuid);
    }

    private static void playSuicideBeep(Player player, float pitch) {
        try {
            String soundName = Main.getInstance().getConfig().getString("suicide.sounds.tick", "BLOCK_NOTE_BLOCK_PLING");
            Sound sound = SoundUtil.getSound(soundName);
            if (sound != null) {
                player.playSound(player.getLocation(), sound, 1.0f, pitch);
            }
        } catch (Exception ignored) {}
    }

    private static Sound parseSound(String name, Sound fallback) {
        Sound sound = SoundUtil.getSound(name);
        return sound != null ? sound : fallback;
    }
}
