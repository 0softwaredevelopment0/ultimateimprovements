package com.ultimateimprovements.mechanics.environment.radiation;

import com.ultimateimprovements.advancement.Advancements;
import com.ultimateimprovements.config.MessagesManager;
import com.ultimateimprovements.core.Main;
import com.ultimateimprovements.database.DatabaseManager;
import com.ultimateimprovements.database.PlayerSettingsDB;
import com.ultimateimprovements.util.ConsoleLogger;
import com.ultimateimprovements.util.MessageUtil;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.entity.Trident;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.BundleContents;
import io.papermc.paper.datacomponent.item.FoodProperties;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class RadiationManager implements Listener {

    private static RadiationManager instance;

    // =========================
    // IN-MEMORY STORAGE (UUID -> radiation)
    // =========================
    // Radiation is a smooth double value now: fractional sources accumulate
    // between whole seconds instead of being truncated away.
    private final Map<UUID, Double> radiationMap = new ConcurrentHashMap<>();
    // Per-player environment decay multipliers (1.0 = no bonus), refreshed by the
    // configurable sneak/water checks and consumed by the main radiation tick.
    private final Map<UUID, Double> sneakDecayMultipliers = new ConcurrentHashMap<>();
    private final Map<UUID, Double> waterDecayMultipliers = new ConcurrentHashMap<>();
    private final Map<UUID, SneakWindowState> sneakWindowStates = new ConcurrentHashMap<>();
    // Net radiation delta accumulated since the previous main tick, so the
    // dosimeter rate includes every API mutation (periodic sources, decay,
    // food/kills, reactor/antimatter bursts and weapon events).
    private final Map<UUID, Double> pendingRateDelta = new ConcurrentHashMap<>();

    private static final class SneakWindowState {
        long startMillis;
        boolean hasWindow;
        boolean expired;
        boolean wasSneaking;
    }

    public static boolean isRadViewEnabled(Player player) {
        if (instance == null || player == null) return false;
        return PlayerSettingsDB.isRadiationViewEnabled(player.getUniqueId());
    }

    /**
     * Admin radiation overlay: {@code /ui radiation show <on|off> <player|all>}.
     * Persisted per player in {@code player_settings.radiation_view_enabled}.
     */
    public static void setRadView(Player player, boolean enabled) {
        if (instance == null || player == null) return;
        PlayerSettingsDB.setRadiationViewEnabled(player.getUniqueId(), enabled);
    }

    public static RadiationManager getInstance() {
        return instance;
    }

    public static void init() {
        instance = new RadiationManager();
        instance.loadConfig();

        // Register events
        Main plugin = Main.getInstance();
        plugin.getServer().getPluginManager().registerEvents(instance, plugin);
    }

    // =========================
    // CONFIG
    // =========================
    private boolean enabled;
    private int naturalDecay;
    private RadiationDecayFormula decayFormula =
            RadiationDecayFormula.compile(RadiationDecayFormula.DEFAULT_SOURCE);
    private boolean effectsEnabled;
    private int ancientDebrisRad;
    private int basaltDeltasRad;
    private int endRad;
    private int killReduction;
    private boolean deathReset;
    private int maceUseRad;
    private int tridentUseRad;
    private int elytraUseRad;
    private int reactorCoreRad;
    private int reactorPressRad;
    private int reactorMeltdownCloseRad;
    private int reactorMeltdownFarRad;
    private int spaceRadiation;
    private int tickIntervalTicks = 20;
    private int effectsIntervalTicks = 20;
    private int sneakCheckIntervalTicks = 20;
    private int waterCheckIntervalTicks = 20;
    private int sneakWindowTicks = 200;
    private double sneakDecayMultiplier = 2.0;
    private double waterDecayMultiplier = 2.0;
    private double waterFullDecayMultiplier = 3.0;
    // Soft limit reduces normal incoming increases above it; hard limit clamps
    // every stored value and is enforced by the /ui radiation command.
    private double softLimit = RadiationLimits.DEFAULT_SOFT_LIMIT;
    private double hardLimit = RadiationLimits.DEFAULT_HARD_LIMIT;

    // =========================
    // RADIATION LEVELS (config: radiation.level_thresholds / level_effects_N)
    // =========================
    // 100 internal units = 1 R/h (see /ui radiation). Level N covers
    // [threshold[N - 1], threshold[N]); the last level extends to infinity.
    private static final int LEVEL_COUNT = 8;
    private static final int[] DEFAULT_LEVEL_THRESHOLDS = {
            500, 1000, 2000, 3000, 4000, 5000, 6000, 7000
    };
    private static final String[][] DEFAULT_LEVEL_EFFECTS = {
            {"hunger:0"},
            {"hunger:1", "slowness:0"},
            {"hunger:2", "slowness:1", "weakness:0"},
            {"hunger:3", "slowness:2", "weakness:1", "mining_fatigue:0"},
            {"hunger:4", "slowness:3", "weakness:2", "mining_fatigue:1", "nausea:0"},
            {"hunger:5", "slowness:4", "weakness:3", "mining_fatigue:2", "nausea:1",
                    "poison:0"},
            {"hunger:6", "slowness:5", "weakness:4", "mining_fatigue:3", "nausea:2",
                    "poison:1", "wither:0"},
            {"hunger:7", "slowness:6", "weakness:5", "mining_fatigue:4", "nausea:3",
                    "poison:2", "wither:1", "instant_damage:0"}
    };
    private int[] levelThresholds = DEFAULT_LEVEL_THRESHOLDS.clone();
    private List<List<EffectSpec>> levelEffects = List.of();
    private int effectDurationTicks = 40;
    private double foodReductionMultiplier = 1.0;

    private record EffectSpec(PotionEffectType type, int amplifier) {}

    private void loadConfig() {
        FileConfiguration cfg = Main.getInstance().getConfig();

        enabled = cfg.getBoolean("radiation.enabled", true);
        naturalDecay = cfg.getInt("radiation.natural_decay", 1);
        String decayFormulaSource = cfg.getString("radiation.natural_decay_formula",
                RadiationDecayFormula.DEFAULT_SOURCE);
        RadiationDecayFormula parsedFormula = RadiationDecayFormula.compile(decayFormulaSource);
        if (parsedFormula.isValid()) {
            decayFormula = parsedFormula;
        } else {
            decayFormula = RadiationDecayFormula.compile(RadiationDecayFormula.DEFAULT_SOURCE);
            ConsoleLogger.warn("[Radiation] invalid 'radiation.natural_decay_formula' ("
                    + parsedFormula.error() + ") — using default '"
                    + RadiationDecayFormula.DEFAULT_SOURCE + "'.");
        }
        effectsEnabled = cfg.getBoolean("radiation.effects_enabled", true);
        ancientDebrisRad = cfg.getInt("radiation.ancient_debris_radiation", 2);
        basaltDeltasRad = cfg.getInt("radiation.basalt_deltas_radiation", 2);
        endRad = cfg.getInt("radiation.end_radiation", 2);
        killReduction = cfg.getInt("radiation.kill_reduction", 100);
        deathReset = cfg.getBoolean("radiation.death_reset", true);
        maceUseRad = cfg.getInt("radiation.mace_use_radiation", 50);
        tridentUseRad = cfg.getInt("radiation.trident_use_radiation", 50);
        elytraUseRad = cfg.getInt("radiation.elytra_use_radiation", 50);
        reactorCoreRad = cfg.getInt("radiation.reactor_core_radiation", 10);
        reactorPressRad = cfg.getInt("radiation.reactor_pressure_radiation", 600);
        reactorMeltdownCloseRad = cfg.getInt("radiation.reactor_meltdown_close", 6400);
        reactorMeltdownFarRad = cfg.getInt("radiation.reactor_meltdown_far", 3200);
        spaceRadiation = cfg.getInt("radiation.space_radiation", 10);
        tickIntervalTicks = Math.max(1, cfg.getInt("radiation.tick_interval_ticks", 20));
        effectsIntervalTicks = Math.max(1, cfg.getInt("radiation.effects_interval_ticks", 20));
        sneakCheckIntervalTicks = Math.max(1, cfg.getInt("radiation.sneak_check_interval_ticks", 20));
        waterCheckIntervalTicks = Math.max(1, cfg.getInt("radiation.water_check_interval_ticks", 20));
        sneakWindowTicks = Math.max(1, cfg.getInt("radiation.sneak_window_ticks", 200));
        sneakDecayMultiplier = Math.max(1.0, cfg.getDouble("radiation.sneak_decay_multiplier", 2.0));
        waterDecayMultiplier = Math.max(1.0, cfg.getDouble("radiation.water_decay_multiplier", 2.0));
        waterFullDecayMultiplier = Math.max(1.0,
                cfg.getDouble("radiation.water_full_decay_multiplier", 3.0));
        effectDurationTicks = Math.max(1, cfg.getInt("radiation.effect_duration_ticks", 21));
        foodReductionMultiplier = Math.max(0.0,
                cfg.getDouble("radiation.food_reduction_multiplier", 1.0));
        softLimit = cfg.getDouble("radiation.soft_limit", RadiationLimits.DEFAULT_SOFT_LIMIT);
        if (!Double.isFinite(softLimit) || softLimit <= 0.0) {
            softLimit = RadiationLimits.DEFAULT_SOFT_LIMIT;
        }
        hardLimit = cfg.getDouble("radiation.hard_limit", RadiationLimits.DEFAULT_HARD_LIMIT);
        if (!Double.isFinite(hardLimit) || hardLimit <= 0.0) {
            hardLimit = RadiationLimits.DEFAULT_HARD_LIMIT;
        }
        if (hardLimit < softLimit) {
            ConsoleLogger.warn("[Radiation] 'radiation.hard_limit' (" + hardLimit
                    + ") is below 'radiation.soft_limit' (" + softLimit
                    + ") — raising hard_limit to soft_limit.");
            hardLimit = softLimit;
        }
        loadLevels(cfg);
    }

    private void loadLevels(FileConfiguration cfg) {
        List<Integer> configuredThresholds = cfg.getIntegerList("radiation.level_thresholds");
        if (isValidThresholds(configuredThresholds)) {
            levelThresholds = new int[LEVEL_COUNT];
            for (int i = 0; i < LEVEL_COUNT; i++) {
                levelThresholds[i] = configuredThresholds.get(i);
            }
        } else {
            levelThresholds = DEFAULT_LEVEL_THRESHOLDS.clone();
            ConsoleLogger.warn("[Radiation] 'radiation.level_thresholds' must contain "
                    + LEVEL_COUNT + " ascending non-negative numbers — using defaults.");
        }

        List<List<EffectSpec>> loaded = new ArrayList<>(LEVEL_COUNT);
        for (int level = 0; level < LEVEL_COUNT; level++) {
            String key = "radiation.level_effects_" + (level + 1);
            List<String> raw = cfg.isSet(key)
                    ? cfg.getStringList(key)
                    : List.of(DEFAULT_LEVEL_EFFECTS[level]);
            List<EffectSpec> specs = new ArrayList<>();
            for (String entry : raw) {
                EffectSpec spec = parseEffect(key, entry);
                if (spec != null) specs.add(spec);
            }
            loaded.add(List.copyOf(specs));
        }
        levelEffects = List.copyOf(loaded);
    }

    private static boolean isValidThresholds(List<Integer> values) {
        if (values == null || values.size() != LEVEL_COUNT) return false;
        int previous = -1;
        for (int i = 0; i < values.size(); i++) {
            Integer value = values.get(i);
            if (value == null || value < 0) return false;
            if (i == 0) {
                if (value <= 0) return false;
            } else if (value <= previous) {
                return false;
            }
            previous = value;
        }
        return true;
    }

    /** Parses an effect entry in the form {@code effect:amplifier} (e.g. {@code wither:1}). */
    private static EffectSpec parseEffect(String configKey, String entry) {
        if (entry == null || entry.isBlank()) return null;
        String text = entry.trim();
        int amplifier = 0;
        String name = text;
        int colon = text.lastIndexOf(':');
        if (colon > 0) {
            name = text.substring(0, colon).trim();
            String ampText = text.substring(colon + 1).trim();
            try {
                amplifier = Integer.parseInt(ampText);
            } catch (NumberFormatException e) {
                ConsoleLogger.warn("[Radiation] " + configKey + ": invalid amplifier in '"
                        + entry + "' — entry skipped.");
                return null;
            }
        }
        if (amplifier < 0 || amplifier > 255) {
            ConsoleLogger.warn("[Radiation] " + configKey + ": amplifier out of range (0..255) in '"
                    + entry + "' — entry skipped.");
            return null;
        }
        PotionEffectType type = resolveEffect(name);
        if (type == null) {
            ConsoleLogger.warn("[Radiation] " + configKey + ": unknown effect '" + name
                    + "' — entry skipped.");
            return null;
        }
        return new EffectSpec(type, amplifier);
    }

    /** Resolves a potion effect by registry key (accepts {@code wither} and {@code minecraft:wither}). */
    private static PotionEffectType resolveEffect(String name) {
        if (name == null || name.isBlank()) return null;
        String key = name.trim().toLowerCase(Locale.ROOT);
        if (key.startsWith("minecraft:")) key = key.substring("minecraft:".length());
        try {
            for (PotionEffectType type : Registry.POTION_EFFECT_TYPE) {
                if (type.getKey().getKey().equalsIgnoreCase(key)) return type;
            }
        } catch (Exception e) {
            ConsoleLogger.warn("[Radiation] Effect registry lookup failed: " + e.getMessage());
        }
        return null;
    }

    /** First radiation value at which level 1 (and food/kill thresholds) starts. */
    private int firstLevelThreshold() {
        return levelThresholds.length > 0 ? levelThresholds[0] : 500;
    }

    public void reloadConfig() {
        loadConfig();
    }

    // =========================
    // PUBLIC API (use {@link RadiationApi} from callers)
    // =========================

    /** Configured interval between main radiation ticks. */
    public int getTickIntervalTicks() {
        return tickIntervalTicks;
    }

    /** Configured interval between radiation effect pulses. */
    public int getEffectsIntervalTicks() {
        return effectsIntervalTicks;
    }

    /** Configured interval between sneak-window checks. */
    public int getSneakCheckIntervalTicks() {
        return sneakCheckIntervalTicks;
    }

    /** Configured interval between water-presence checks. */
    public int getWaterCheckIntervalTicks() {
        return waterCheckIntervalTicks;
    }

    /** Configured soft radiation limit (normal increases are reduced above it). */
    public static double getSoftLimit() {
        return instance != null ? instance.softLimit : RadiationLimits.DEFAULT_SOFT_LIMIT;
    }

    /** Configured hard radiation limit (stored radiation is clamped to it). */
    public static double getHardLimit() {
        return instance != null ? instance.hardLimit : RadiationLimits.DEFAULT_HARD_LIMIT;
    }

    /**
     * Radiation value at which the given 1-based level starts
     * ({@code radiation.level_thresholds[level - 1]}). Returns
     * {@link Double#POSITIVE_INFINITY} for an out-of-range level.
     */
    public double getLevelThreshold(int level) {
        int index = level - 1;
        if (index < 0 || index >= levelThresholds.length) return Double.POSITIVE_INFINITY;
        return levelThresholds[index];
    }

    /**
     * Records a radiation value change and accumulates it into the dosimeter
     * rate sample. Every mutation (including decay and incoming sources) goes
     * through here.
     */
    private static void setValue(UUID uuid, double value) {
        if (instance == null) return;
        double clamped = RadiationLimits.clamp(value, instance.hardLimit);
        double old = instance.radiationMap.getOrDefault(uuid, 0.0);
        if (clamped == old) return;
        instance.radiationMap.put(uuid, clamped);
        instance.pendingRateDelta.merge(uuid, clamped - old, Double::sum);
    }

    /**
     * Linear sneak-window multiplier: starts at {@code startMultiplier} when the
     * window opens and reaches 1.0 exactly at the end of the window.
     */
    static double sneakMultiplierAt(long elapsedMillis, long windowMillis, double startMultiplier) {
        if (windowMillis <= 0L || elapsedMillis < 0L) return 1.0;
        if (elapsedMillis >= windowMillis) return 1.0;
        double progress = (double) elapsedMillis / (double) windowMillis;
        return 1.0 + (startMultiplier - 1.0) * (1.0 - progress);
    }

    /**
     * Sneak and water bonuses stack additively: each multiplier contributes its
     * bonus above 1.0 (e.g. 2x sneak + 2x water = 3x total, not 4x).
     */
    static double combineDecayMultipliers(double sneakMultiplier, double waterMultiplier) {
        return 1.0
                + Math.max(0.0, sneakMultiplier - 1.0)
                + Math.max(0.0, waterMultiplier - 1.0);
    }

    /**
     * Adds positive incoming radiation scaled by the player's Hazmat trim
     * protection. Every radiation source goes through this method (via
     * {@link RadiationApi#addIncoming}).
     */
    static double addIncoming(Player player, double amount) {
        if (instance == null || !instance.enabled || player == null || amount <= 0.0) return 0.0;
        double protection = HazmatManager.getProtection(player);
        double scaled = amount * (1.0 - protection);
        if (scaled <= 0.0) return 0.0;
        UUID uuid = player.getUniqueId();
        double current = instance.radiationMap.getOrDefault(uuid, 0.0);
        // Soft limit: reductions are computed from the current radiation before
        // this increase, then the hard limit clamps the stored result.
        double effective = RadiationLimits.applySoftLimit(current, scaled, instance.softLimit);
        if (effective <= 0.0) return 0.0;
        double target = RadiationLimits.clamp(current + effective, instance.hardLimit);
        double added = target - current;
        if (added <= 0.0) return 0.0;
        setValue(uuid, target);
        return added;
    }

    static void addIncomingNear(Location loc, double radius, double amount) {
        if (instance == null || !instance.enabled || loc == null || loc.getWorld() == null) return;
        double radiusSq = radius * radius;
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getWorld().equals(loc.getWorld())
                    && player.getLocation().distanceSquared(loc) <= radiusSq) {
                addIncoming(player, amount);
            }
        }
    }

    /** Reduces stored radiation (food, kills) — never scaled by protection. */
    static void reduce(Player player, double amount) {
        if (instance == null || player == null || amount <= 0.0) return;
        UUID uuid = player.getUniqueId();
        double current = instance.radiationMap.getOrDefault(uuid, 0.0);
        setValue(uuid, current - amount);
    }

    public static void addRadiation(Player player, double amount) {
        if (amount < 0.0) {
            reduce(player, -amount);
        } else {
            addIncoming(player, amount);
        }
    }

    public static void addRadiationNear(Location loc, double radius, double amount) {
        addIncomingNear(loc, radius, amount);
    }

    public static double getRadiation(Player player) {
        if (instance == null || player == null) return 0.0;
        return instance.radiationMap.getOrDefault(player.getUniqueId(), 0.0);
    }

    public static void setRadiation(Player player, double amount) {
        if (instance == null || player == null) return;
        setValue(player.getUniqueId(), amount);
    }

    public static void resetRadiation(Player player) {
        setRadiation(player, 0);
    }

    // =========================
    // DB PERSISTENCE (REAL column — no rounding)
    // =========================

    private void saveToDB(Player player) {
        double rad = radiationMap.getOrDefault(player.getUniqueId(), 0.0);
        saveToDB(player.getUniqueId(), rad);
    }

    private void saveToDB(UUID uuid, double radiation) {
        String sql = "INSERT OR REPLACE INTO player_radiation (uuid, radiation) VALUES (?, ?)";
        try (Connection con = DatabaseManager.getConnection();
             PreparedStatement st = con.prepareStatement(sql)) {
            st.setString(1, uuid.toString());
            st.setDouble(2, radiation);
            st.executeUpdate();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private double loadFromDB(UUID uuid) {
        String sql = "SELECT radiation FROM player_radiation WHERE uuid = ?";
        try (Connection con = DatabaseManager.getConnection();
             PreparedStatement st = con.prepareStatement(sql)) {
            st.setString(1, uuid.toString());
            ResultSet rs = st.executeQuery();
            if (rs.next()) {
                return rs.getDouble("radiation");
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return 0.0;
    }

    public static void saveAll() {
        if (instance == null) return;
        for (Map.Entry<UUID, Double> entry : instance.radiationMap.entrySet()) {
            instance.saveToDB(entry.getKey(), entry.getValue());
        }
    }

    // =========================
    // DEATH / RESPAWN / JOIN / QUIT EVENTS
    // =========================

    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent e) {
        Player player = e.getEntity();
        if (!enabled || !deathReset) return;
        resetRadiation(player);
        clearRateTracking(player.getUniqueId());
        // Persist 0 IMMEDIATELY — otherwise the old value stays in the DB until the
        // next autosave (up to 5 min) or quit, and a restart within that window
        // would restore the radiation the player should have lost on death.
        saveToDB(player);
    }

    @EventHandler
    public void onPlayerRespawn(PlayerRespawnEvent e) {
        Player player = e.getPlayer();
        if (!enabled || !deathReset) return;
        // Safety net: after respawn radiation is definitely 0
        resetRadiation(player);
        clearRateTracking(player.getUniqueId());
        saveToDB(player);
    }

    // =========================
    // KILL REDUCTION (kill_reduction config)
    // =========================

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityDeath(EntityDeathEvent e) {
        if (!enabled) return;
        Player killer = e.getEntity().getKiller();
        if (killer == null) return;
        if (e.getEntity() instanceof Player) {
            onPlayerKill(killer);
        } else {
            onMobKill(killer);
        }
    }

    // =========================
    // WEAPON-USE RADIATION (mace/trident/elytra configs)
    // =========================

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMaceHit(EntityDamageByEntityEvent e) {
        if (!enabled) return;
        if (!(e.getDamager() instanceof Player player)) return;
        if (player.getInventory().getItemInMainHand().getType() != Material.MACE) return;
        onMaceUse(player);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTridentThrow(ProjectileLaunchEvent e) {
        if (!enabled) return;
        if (e.getEntity() instanceof Trident && e.getEntity().getShooter() instanceof Player player) {
            onTridentUse(player);
        }
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent e) {
        Player player = e.getPlayer();
        UUID uuid = player.getUniqueId();
        double rad = loadFromDB(uuid);
        radiationMap.put(uuid, RadiationLimits.clamp(rad, hardLimit));
        pendingRateDelta.remove(uuid);
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent e) {
        Player player = e.getPlayer();
        UUID uuid = player.getUniqueId();
        // Save to DB before removing from memory so radiation is not lost
        saveToDB(player);
        radiationMap.remove(uuid);
        clearRateTracking(uuid);
        HazmatManager.handleQuit(uuid);
    }

    private void clearRateTracking(UUID uuid) {
        pendingRateDelta.remove(uuid);
        DosimeterTask.clearRate(uuid);
        sneakDecayMultipliers.remove(uuid);
        waterDecayMultipliers.remove(uuid);
        sneakWindowStates.remove(uuid);
    }

    // =========================
    // ENVIRONMENT CHECKS (sneak window + water, configurable intervals)
    // =========================
    public void tickEnvironmentChecks(int tick) {
        if (!enabled) return;
        if (tick % sneakCheckIntervalTicks == 0) {
            updateSneakStates();
        }
        if (tick % waterCheckIntervalTicks == 0) {
            updateWaterStates();
        }
    }

    private void updateSneakStates() {
        long now = System.currentTimeMillis();
        long windowMillis = sneakWindowTicks * 50L;
        double threshold = firstLevelThreshold();
        for (Player player : Bukkit.getOnlinePlayers()) {
            UUID uuid = player.getUniqueId();
            if (player.isDead() || player.getHealth() <= 0) {
                sneakDecayMultipliers.remove(uuid);
                sneakWindowStates.remove(uuid);
                continue;
            }
            SneakWindowState state = sneakWindowStates.computeIfAbsent(
                    uuid, k -> new SneakWindowState());
            boolean sneaking = player.isSneaking();
            double rad = radiationMap.getOrDefault(uuid, 0.0);

            boolean activeWindow = state.hasWindow && !state.expired
                    && now - state.startMillis < windowMillis;
            if (state.hasWindow && !activeWindow) {
                state.expired = true;
                activeWindow = false;
            }

            // Open a new 10s window only on a fresh sneak press at/above the
            // first level threshold. Releasing and re-pressing while the window
            // is still active keeps the remaining time (no multiplier reset).
            if (sneaking && !activeWindow && !state.wasSneaking && rad >= threshold) {
                state.startMillis = now;
                state.hasWindow = true;
                state.expired = false;
                activeWindow = true;
            }

            double multiplier = 1.0;
            if (sneaking && activeWindow) {
                long elapsed = now - state.startMillis;
                if (elapsed >= windowMillis) {
                    state.expired = true;
                } else {
                    multiplier = sneakMultiplierAt(elapsed, windowMillis, sneakDecayMultiplier);
                }
            }
            state.wasSneaking = sneaking;

            if (multiplier > 1.0) {
                sneakDecayMultipliers.put(uuid, multiplier);
            } else {
                sneakDecayMultipliers.remove(uuid);
            }
        }
    }

    private void updateWaterStates() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            UUID uuid = player.getUniqueId();
            if (player.isDead() || player.getHealth() <= 0) {
                waterDecayMultipliers.remove(uuid);
                continue;
            }
            Location loc = player.getLocation();
            boolean feetWater = isWaterBlock(loc.getBlock());
            boolean headWater = isWaterBlock(loc.clone().add(0.0, 1.0, 0.0).getBlock());
            double multiplier;
            if (feetWater && headWater) {
                multiplier = waterFullDecayMultiplier;
            } else if (feetWater || headWater) {
                multiplier = waterDecayMultiplier;
            } else {
                multiplier = 1.0;
            }
            if (multiplier > 1.0) {
                waterDecayMultipliers.put(uuid, multiplier);
            } else {
                waterDecayMultipliers.remove(uuid);
            }
        }
    }

    private static boolean isWaterBlock(Block block) {
        if (block == null) return false;
        Material type = block.getType();
        if (type == Material.WATER || type == Material.BUBBLE_COLUMN) return true;
        return block.getBlockData() instanceof Waterlogged waterlogged
                && waterlogged.isWaterlogged();
    }

    // =========================
    // MAIN TICK (every 20 ticks = 1 second)
    // =========================
    public void tick() {
        if (!enabled) return;

        for (Player player : Bukkit.getOnlinePlayers()) {
            // Game mode does NOT matter — radiation is physics, not a privilege.
            // (Creative/Spectator are intentionally included.)

            // Skip dead players — radiation was reset on death
            if (player.isDead() || player.getHealth() <= 0) continue;

            UUID uuid = player.getUniqueId();
            double before = radiationMap.getOrDefault(uuid, 0.0);

            // =========================
            // NATURAL DECAY — base decay comes from the configurable formula
            // radiation.natural_decay_formula (variables rad / natural_decay,
            // default: natural_decay * rad / 1000). Non-finite or negative
            // results fail closed to zero so bad config can never add radiation.
            // Sneak-window and water bonuses stack additively on the decay rate.
            // =========================
            double decayMultiplier = combineDecayMultipliers(
                    sneakDecayMultipliers.getOrDefault(uuid, 1.0),
                    waterDecayMultipliers.getOrDefault(uuid, 1.0));
            double decayed = before;
            if (decayed > 0.0) {
                double baseDecay = decayFormula.evaluate(decayed, naturalDecay);
                if (!Double.isFinite(baseDecay) || baseDecay < 0.0) baseDecay = 0.0;
                double decayAmount = baseDecay * decayMultiplier;
                decayed = Math.max(0.0, decayed - decayAmount);
            }
            setValue(uuid, decayed);

            // =========================
            // PERIODIC INCOMING SOURCES — summed and then passed through the
            // single RadiationApi entry point, which applies the Hazmat trim
            // protection to the INCOMING amount only (stored dose is not
            // multiplied again).
            // =========================
            double incoming = 0.0;

            // ANCIENT DEBRIS IN INVENTORY — radiation × amount.
            // 1 debris → 1x rate, 64 debris → 64x rate. Bundles do NOT shield
            // (debris inside still counts), shulker boxes DO shield.
            int debrisCount = countInInventory(player, Material.ANCIENT_DEBRIS);
            if (debrisCount > 0) {
                incoming += ancientDebrisRad * debrisCount;
            }

            // BASALT_DELTAS BIOME
            if (player.getLocation().getBlock().getBiome() == org.bukkit.block.Biome.BASALT_DELTAS) {
                incoming += basaltDeltasRad;
            }

            // THE END — RADIATION UNDER OPEN SKY
            // The End has no skylight engine, so "open sky" means no block above
            // the player up to the max build height (upward block ray trace).
            if (player.getWorld().getEnvironment() == World.Environment.THE_END
                    && hasNoBlocksAbove(player)) {
                incoming += endRad;
            }

            // SPACE DIMENSION — constant radiation every main tick
            if (com.ultimateimprovements.space.SpaceManager.isInSpace(player.getWorld())) {
                incoming += spaceRadiation;
            }

            // ELYTRA GLIDING ADDS RADIATION (elytra_use_radiation)
            if (player.isGliding()) {
                incoming += elytraUseRad;
            }

            // The admin radiation overlay (/ui radiation show) is rendered by DosimeterTask
            // in the dosimeter format (with a red '*' marker) so it can override the
            // dosimeter readout — see DosimeterTask.run().
            RadiationApi.addIncoming(player, incoming);

            // Feed the dosimeter rate readout: net change since the previous
            // main tick across all factors (decay, periodic sources and every
            // event/API mutation), so R shows what is happening right now.
            double delta = pendingRateDelta.getOrDefault(uuid, 0.0);
            pendingRateDelta.put(uuid, 0.0);
            DosimeterTask.recordRate(uuid, delta, tickIntervalTicks);

            checkRadiationAdvancements(player);
        }
    }

    // =========================
    // RADIATION ADVANCEMENTS (checked once per main tick)
    // =========================
    // 360 units = 3.6 R/h (100 units = 1 R/h); 10000 and 19000 match the
    // default soft and near-hard limits. The level-based achievements read the
    // configured thresholds so retuned levels stay consistent.
    private static final double ADV_FIRST_DOSE = 360.0;
    private static final double ADV_NOT_SO_WEAK_DOSE = 10000.0;
    private static final double ADV_OUT_OF_PROTOCOL_DOSE = 19000.0;

    private void checkRadiationAdvancements(Player player) {
        double rad = radiationMap.getOrDefault(player.getUniqueId(), 0.0);
        if (rad <= 0.0) return;
        if (rad >= ADV_FIRST_DOSE) {
            Advancements.grant(player, "roentgen_36");
        }
        if (rad >= getLevelThreshold(1)) {
            Advancements.grant(player, "radiation_level_1");
        }
        if (rad >= getLevelThreshold(5)) {
            Advancements.grant(player, "still_alive_for_now");
        }
        if (rad >= getLevelThreshold(8)) {
            Advancements.grant(player, "say_goodbye");
        }
        if (rad >= ADV_NOT_SO_WEAK_DOSE) {
            Advancements.grant(player, "not_so_weak");
        }
        if (rad >= ADV_OUT_OF_PROTOCOL_DOSE) {
            Advancements.grant(player, "out_of_protocol");
        }
    }

    // =========================
    // EFFECTS TICK (every 10 ticks)
    // =========================
    public void tickEffects() {
        if (!enabled || !effectsEnabled) return;

        for (Player player : Bukkit.getOnlinePlayers()) {
            // Game mode does NOT matter (see tick()).
            if (player.isDead() || player.getHealth() <= 0) continue;

            double rad = radiationMap.getOrDefault(player.getUniqueId(), 0.0);
            if (rad < levelThresholds[0]) continue;

            int levelIndex = 0;
            for (int i = 1; i < levelThresholds.length; i++) {
                if (rad >= levelThresholds[i]) {
                    levelIndex = i;
                } else {
                    break;
                }
            }
            if (levelIndex >= levelEffects.size()) continue;
            for (EffectSpec spec : levelEffects.get(levelIndex)) {
                giveEffect(player, spec.type(), effectDurationTicks, spec.amplifier());
            }
        }
    }

    private void giveEffect(Player player, PotionEffectType type, int duration, int amplifier) {
        player.addPotionEffect(new PotionEffect(type, duration, amplifier, true));
    }

    // =========================
    // LISTENER TRIGGERS (call from event handlers)
    // =========================

    public static void onPlayerKill(Player killer) {
        if (instance == null || !instance.enabled) return;
        double rad = instance.radiationMap.getOrDefault(killer.getUniqueId(), 0.0);
        if (rad >= instance.firstLevelThreshold()) {
            reduce(killer, instance.killReduction);
        }
    }

    public static void onMobKill(Player killer) {
        if (instance == null || !instance.enabled) return;
        double rad = instance.radiationMap.getOrDefault(killer.getUniqueId(), 0.0);
        if (rad >= instance.firstLevelThreshold()) {
            reduce(killer, instance.killReduction);
        }
    }

    public static void onMaceUse(Player player) {
        if (instance == null || !instance.enabled) return;
        addIncoming(player, instance.maceUseRad);
    }

    public static void onTridentUse(Player player) {
        if (instance == null || !instance.enabled) return;
        addIncoming(player, instance.tridentUseRad);
    }

    public static void onElytraUse(Player player) {
        if (instance == null || !instance.enabled) return;
        addIncoming(player, instance.elytraUseRad);
    }

    // =========================
    // FOOD REDUCES RADIATION ((nutrition + saturation) × multiplier, at/above level 1)
    // =========================

    @EventHandler
    public void onPlayerConsume(PlayerItemConsumeEvent e) {
        if (!enabled) return;
        Player player = e.getPlayer();
        // Game mode does NOT matter.

        ItemStack item = e.getItem();
        if (item == null || item.getType().isAir()) return;
        if (!item.getType().isEdible()) return;

        double rad = radiationMap.getOrDefault(player.getUniqueId(), 0.0);
        if (rad < firstLevelThreshold()) return;

        FoodProperties food = item.getData(DataComponentTypes.FOOD);
        double reduction = foodRadiationReduction(food, foodReductionMultiplier);
        if (reduction <= 0.0) return;

        double removed = Math.min(reduction, rad);
        reduce(player, removed);
        // Action bar, not chat: eating is frequent and a chat line per meal is spam.
        String message = MessagesManager.getString("radiation.food_reduction",
                "<green>✔ -%amount% Radiation (ate food)</green>");
        player.sendActionBar(MessageUtil.parse(
                message.replace("%amount%", formatReduction(removed))));
    }

    /**
     * Radiation removed by eating one food item:
     * {@code (nutrition + saturation) × multiplier}, rounded to 3 decimals.
     * Saturation is converted through its float string so {@code 14.4f}
     * becomes {@code 14.4} instead of {@code 14.40000057220459}.
     */
    static double foodRadiationReduction(FoodProperties food, double multiplier) {
        if (food == null || multiplier <= 0.0) return 0.0;
        double saturation = Double.parseDouble(Float.toString(food.saturation()));
        double raw = (food.nutrition() + saturation) * multiplier;
        if (!(raw > 0.0)) return 0.0;
        return Math.round(raw * 1000.0) / 1000.0;
    }

    /** Formats a fractional radiation amount without trailing zeros (e.g. 20.4). */
    static String formatReduction(double amount) {
        return java.math.BigDecimal.valueOf(amount)
                .stripTrailingZeros()
                .toPlainString();
    }

    /*
     * ANTIRAD ITEMS — removed together with the Lead Shield.
     * The legacy config key radiation.antirad_reduction is still read above
     * so old on-disk configs do not trigger repair warnings, but nothing
     * consumes it. Hazmat armor (HazmatManager) is the replacement.
     */

    // =========================
    // HELPER METHODS
    // =========================

    private int countInInventory(Player player, Material material) {
        int count = 0;
        for (ItemStack item : player.getInventory().getContents()) {
            if (item == null) continue;
            if (item.getType() == material) {
                count += item.getAmount();
            }
            // Bundles are NOT shielding: debris inside a bundle still radiates.
            count += countInBundle(item, material);
            // Shulker boxes (any color) and any other container items DO shield:
            // their contents are not scanned.
        }
        for (ItemStack item : player.getInventory().getExtraContents()) {
            if (item != null && item.getType() == material) {
                count += item.getAmount();
            }
            if (item != null) {
                count += countInBundle(item, material);
            }
        }
        return count;
    }

    /**
     * Counts {@code material} inside a bundle's BUNDLE_CONTENTS component.
     * Recurses for nested bundles — a bundle in a bundle is still not shielding.
     */
    private int countInBundle(ItemStack item, Material material) {
        if (item.getType() != Material.BUNDLE
                && !item.getType().getKey().getKey().endsWith("_bundle")) {
            return 0;
        }
        BundleContents contents = item.getData(DataComponentTypes.BUNDLE_CONTENTS);
        if (contents == null) return 0;
        int count = 0;
        for (ItemStack inner : contents.contents()) {
            if (inner == null) continue;
            if (inner.getType() == material) {
                count += inner.getAmount();
            }
            count += countInBundle(inner, material);
        }
        return count;
    }

    /**
     * True if nothing solid is above the player up to the max build height.
     * Used instead of the skylight check in dimensions without a skylight
     * engine (the End): an upward block ray trace from the eyes; passable
     * blocks (grass, torches, ...) and liquids do not count as cover.
     */
    private boolean hasNoBlocksAbove(Player player) {
        Location eye = player.getEyeLocation();
        double topY = player.getWorld().getMaxHeight();
        if (eye.getY() >= topY) return true; // already above the build limit
        org.bukkit.util.RayTraceResult hit = player.getWorld().rayTraceBlocks(
                eye,
                new org.bukkit.util.Vector(0, 1, 0), // straight up
                topY - eye.getY(),                    // up to the build limit
                org.bukkit.FluidCollisionMode.NEVER,
                true);                                // ignore passable blocks
        return hit == null;
    }
}
