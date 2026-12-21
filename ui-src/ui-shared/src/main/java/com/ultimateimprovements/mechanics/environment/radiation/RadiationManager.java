package com.ultimateimprovements.mechanics.environment.radiation;

import com.ultimateimprovements.config.MessagesManager;
import com.ultimateimprovements.core.Main;
import com.ultimateimprovements.database.DatabaseManager;
import com.ultimateimprovements.util.ConsoleLogger;
import com.ultimateimprovements.util.MessageUtil;

import org.bukkit.*;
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
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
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
    private final Set<UUID> radViewEnabled = new HashSet<>();

    public static boolean isRadViewEnabled(Player player) {
        if (instance == null || player == null) return false;
        return instance.radViewEnabled.contains(player.getUniqueId());
    }

    /** Admin radiation overlay: {@code /ui radview on|off}. */
    public static void setRadView(Player player, boolean enabled) {
        if (instance == null || player == null) return;
        UUID uuid = player.getUniqueId();
        if (enabled) {
            instance.radViewEnabled.add(uuid);
        } else {
            instance.radViewEnabled.remove(uuid);
        }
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
    private int effectsIntervalTicks = 10;

    // =========================
    // RADIATION LEVELS (config: radiation.level_thresholds / level_effects_N)
    // =========================
    // 100 internal units = 1 R/h (see /ui setrad). Level N covers
    // [threshold[N - 1], threshold[N]); the last level extends to infinity.
    private static final int LEVEL_COUNT = 8;
    private static final int[] DEFAULT_LEVEL_THRESHOLDS = {
            500, 1000, 2000, 3000, 4000, 5000, 6000, 6400
    };
    private static final String[][] DEFAULT_LEVEL_EFFECTS = {
            {"hunger:0"},
            {"hunger:0", "slowness:0"},
            {"hunger:1", "slowness:0", "weakness:0"},
            {"hunger:1", "slowness:1", "weakness:0", "mining_fatigue:0"},
            {"hunger:1", "slowness:1", "weakness:1", "mining_fatigue:0", "nausea:0"},
            {"hunger:2", "slowness:1", "weakness:1", "mining_fatigue:1", "nausea:0", "blindness:0"},
            {"hunger:2", "slowness:2", "weakness:1", "mining_fatigue:1", "nausea:1",
                    "blindness:0", "wither:0"},
            {"hunger:2", "slowness:2", "weakness:2", "mining_fatigue:2", "nausea:1",
                    "blindness:0", "wither:1"}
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
        effectsIntervalTicks = Math.max(1, cfg.getInt("radiation.effects_interval_ticks", 10));
        effectDurationTicks = Math.max(1, cfg.getInt("radiation.effect_duration_ticks", 40));
        foodReductionMultiplier = Math.max(0.0,
                cfg.getDouble("radiation.food_reduction_multiplier", 1.0));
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
        double current = instance.radiationMap.getOrDefault(player.getUniqueId(), 0.0);
        instance.radiationMap.put(player.getUniqueId(), Math.max(0.0, current + scaled));
        return scaled;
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
        double current = instance.radiationMap.getOrDefault(player.getUniqueId(), 0.0);
        instance.radiationMap.put(player.getUniqueId(), Math.max(0.0, current - amount));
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
        instance.radiationMap.put(player.getUniqueId(), Math.max(0.0, amount));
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
        double rad = loadFromDB(player.getUniqueId());
        radiationMap.put(player.getUniqueId(), Math.max(0.0, rad));
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent e) {
        Player player = e.getPlayer();
        // Save to DB before removing from memory so radiation is not lost
        saveToDB(player);
        radiationMap.remove(player.getUniqueId());
        radViewEnabled.remove(player.getUniqueId());
        DosimeterTask.clearRate(player.getUniqueId());
        HazmatManager.handleQuit(player.getUniqueId());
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
            // NATURAL DECAY — proportional to the current level, 1 unit/sec at
            // 100 rad. Small doses fade slowly; large doses decay proportionally
            // faster. Floor-cut at ~0 so the value actually reaches zero.
            // =========================
            double decayed = before;
            if (decayed > 0.0) {
                decayed = Math.max(0.0, decayed - naturalDecay * (decayed / 100.0));
            }
            radiationMap.put(uuid, decayed);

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

            // The admin radiation overlay (/ui radview) is rendered by DosimeterTask
            // in the dosimeter format (with a red '*' marker) so it can override the
            // dosimeter readout — see DosimeterTask.run().
            RadiationApi.addIncoming(player, incoming);

            double after = radiationMap.getOrDefault(uuid, 0.0);
            // Feed the dosimeter rate readout: net gain this tick interval
            // (sources minus decay), so R shows what the environment is doing
            // to the player right now, not the stored dose.
            DosimeterTask.recordRate(uuid, after - before, tickIntervalTicks);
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
