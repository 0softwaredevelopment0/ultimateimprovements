package com.ultimateimprovements.mechanics.environment.radiation;

import com.ultimateimprovements.config.MessagesManager;
import com.ultimateimprovements.core.Keys;
import com.ultimateimprovements.core.Main;
import com.ultimateimprovements.util.MessageUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * ☢ DosimeterTask — action bar readout for players holding a Dosimeter.
 * <p>
 * Every {@value #INTERVAL_TICKS} ticks, any player holding the dosimeter in
 * the main hand OR the off hand sees:
 * <pre>D: &lt;dose&gt; mSv   R: &lt;rate&gt; mSv/t</pre>
 * where:
 * <ul>
 *   <li><b>D</b> — the dose the player has absorbed so far (their current
 *       radiation value converted from the internal R/h units to mSv);</li>
 *   <li><b>R</b> — the current dose rate: how much radiation the player is
 *       picking up per tick right now (inventory debris, biomes, the End,
 *       space, reactors...), in mSv/tick.</li>
 * </ul>
 * Not holding the dosimeter → no action bar (the {@code /ui radiation show} toggle
 * is a separate admin-ish display and is unaffected).
 * <p>
 * The rate sample is fed by {@link RadiationManager#tick()} via
 * {@link #recordRate(UUID, double)} — the manager computes the per-tick delta
 * for every player anyway, so the dosimeter reuses it for free.
 */
public class DosimeterTask extends BukkitRunnable {

    /**
     * Time base for the R (rate) readout (config radiation.dosimeter_mode).
     * Rates are sampled per tick internally and scaled to the chosen unit.
     */
    public enum Mode {
        TICKS("ticks", "/t", 1.0),
        SECONDS("seconds", "/s", 20.0),
        MINUTES("minutes", "/m", 20.0 * 60.0),
        HOURS("hours", "/h", 20.0 * 3600.0),
        DAYS("days", "/d", 20.0 * 86400.0);

        private final String configName;
        private final String suffix;
        private final double ticksPerUnit;

        Mode(String configName, String suffix, double ticksPerUnit) {
            this.configName = configName;
            this.suffix = suffix;
            this.ticksPerUnit = ticksPerUnit;
        }

        public String configName() {
            return configName;
        }

        public String suffix() {
            return suffix;
        }

        /** Converts a per-tick rate into this mode's rate. */
        public double fromPerTick(double ratePerTick) {
            return ratePerTick * ticksPerUnit;
        }

        /** Parses a config value case-insensitively; falls back to {@link #SECONDS}. */
        public static Mode parse(String value) {
            if (value == null) return SECONDS;
            String key = value.trim().toLowerCase(Locale.ROOT);
            for (Mode mode : values()) {
                if (mode.configName.equals(key)) return mode;
            }
            return SECONDS;
        }
    }

    /** Action bar refresh interval (config radiation.dosimeter_interval_ticks, default 20 ticks). */
    private static long intervalTicks = 20L;

    /** Internal radiation units → mSv multiplier (config radiation.dosimeter_ms_per_unit). */
    private static double msPerUnit = 1.0;

    /** Rate time base (config radiation.dosimeter_mode, default seconds). */
    private static Mode mode = Mode.SECONDS;

    /** Decimal places for the D (dose) readout (config radiation.dosimeter_dose_decimals, default 2). */
    private static int doseDecimals = 2;

    /** Decimal places for the R (rate) readout (config radiation.dosimeter_rate_decimals, default 2). */
    private static int rateDecimals = 2;

    /** Last computed rate (internal units per tick) per player, sampled in RadiationManager.tick(). */
    private static final Map<UUID, Double> LAST_RATE = new ConcurrentHashMap<>();

    /** Registered flag so the manager feeds rates only when a dosimeter exists. */
    private static volatile boolean registered = false;

    /** The running task instance (kept to cancel on reload — init is idempotent). */
    private static DosimeterTask running;

    public static void init(Main plugin, double msPerUnitConfig) {
        init(plugin, msPerUnitConfig, 20L);
    }

    public static void init(Main plugin, double msPerUnitConfig, long intervalTicksConfig) {
        init(plugin, msPerUnitConfig, intervalTicksConfig, Mode.SECONDS.configName());
    }

    public static void init(Main plugin, double msPerUnitConfig, long intervalTicksConfig,
                            String modeConfig) {
        init(plugin, msPerUnitConfig, intervalTicksConfig, modeConfig, 2, 2);
    }

    public static void init(Main plugin, double msPerUnitConfig, long intervalTicksConfig,
                            String modeConfig, int doseDecimalsConfig, int rateDecimalsConfig) {
        // Idempotent init: cancel a previous instance first (module reload).
        shutdown();
        msPerUnit = msPerUnitConfig;
        mode = Mode.parse(modeConfig);
        doseDecimals = clampDecimals(doseDecimalsConfig);
        rateDecimals = clampDecimals(rateDecimalsConfig);
        intervalTicks = Math.max(1L, intervalTicksConfig);
        registered = true;
        running = new DosimeterTask();
        running.runTaskTimer(plugin, intervalTicks, intervalTicks);
    }

    public static void shutdown() {
        registered = false;
        if (running != null) {
            try { running.cancel(); } catch (Exception ignored) { }
            running = null;
        }
        LAST_RATE.clear();
    }

    /**
     * Called by {@link RadiationManager#tick()} with the net radiation delta
     * (before decay) the player gained this second, in internal units.
     * Stored as a per-tick rate for the R readout.
     */
    public static void recordRate(UUID playerId, double gainedUnits) {
        recordRate(playerId, gainedUnits, 20);
    }

    /** Records the net delta over {@code intervalTicks} as units per tick. */
    public static void recordRate(UUID playerId, double gainedUnits, int intervalTicks) {
        if (!registered) return;
        LAST_RATE.put(playerId, gainedUnits / (double) Math.max(1, intervalTicks));
    }

    /** Drops the stored rate (player quit / death reset). */
    public static void clearRate(UUID playerId) {
        LAST_RATE.remove(playerId);
    }

    /**
     * Formats the signed dosimeter rate: {@code +0.10} when radiation is
     * increasing, {@code -0.10} when decreasing, and plain {@code 0.00} at zero.
     */
    static String formatSignedRate(double rate) {
        return formatSignedRate(rate, 2);
    }

    /**
     * Formats a signed value with {@code decimals} decimal places: {@code +0.10}
     * when positive, {@code -0.10} when negative, and plain {@code 0.00} at zero.
     */
    static String formatSignedRate(double rate, int decimals) {
        int places = clampDecimals(decimals);
        java.math.BigDecimal rounded = java.math.BigDecimal.valueOf(rate)
                .setScale(places, java.math.RoundingMode.HALF_UP);
        if (rounded.signum() == 0) {
            return java.math.BigDecimal.ZERO.setScale(places).toPlainString();
        }
        String magnitude = rounded.abs().toPlainString();
        return (rounded.signum() > 0 ? "+" : "-") + magnitude;
    }

    private static int clampDecimals(int decimals) {
        return Math.max(0, Math.min(6, decimals));
    }

    @Override
    public void run() {
        if (!registered) return;

        for (Player player : Bukkit.getOnlinePlayers()) {
            try {
                // Show for dosimeter holders AND for players who enabled the admin
                // overlay (/ui radiation show on <player|all>). The overlay takes precedence: even with a
                // dosimeter in hand, the admin readout wins and is marked with a red '*'.
                boolean radView = RadiationManager.isRadViewEnabled(player);
                if (!radView && !holdsDosimeter(player)) continue;

                // D — absorbed dose: current radiation value in mSv.
                double doseMs = RadiationApi.get(player) * msPerUnit;

                // R — current rate in mSv per configured time unit.
                double rateMs = mode.fromPerTick(
                        LAST_RATE.getOrDefault(player.getUniqueId(), 0.0)) * msPerUnit;

                String star = radView ? "<red>*" : "";
                String message = MessagesManager.getString("radiation.dosimeter",
                        "<white>D: <yellow>%dose%<white> mSv R: <yellow>%rate%<white> mSv%unit%%star%");
                player.sendActionBar(MessageUtil.parse(message
                        .replace("%dose%", String.format(Locale.US,
                                "%." + doseDecimals + "f", doseMs))
                        .replace("%rate%", formatSignedRate(rateMs, rateDecimals))
                        .replace("%unit%", mode.suffix())
                        .replace("%star%", star)));
            } catch (Exception ignored) {
                // Never let a readout error kill the task.
            }
        }
    }

    /** True if the player holds a dosimeter in the main hand or the off hand. */
    static boolean holdsDosimeter(Player player) {
        return isDosimeter(player.getInventory().getItemInMainHand())
                || isDosimeter(player.getInventory().getItemInOffHand());
    }

    private static boolean isDosimeter(ItemStack item) {
        if (item == null || item.getType() != Material.CLOCK) return false;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return false;
        return meta.getPersistentDataContainer().has(Keys.DOSIMETER, PersistentDataType.BYTE);
    }
}
