package com.ultimateimprovements.mechanics.environment.radiation;

import com.ultimateimprovements.config.MessagesManager;
import com.ultimateimprovements.core.Keys;
import com.ultimateimprovements.core.Main;
import com.ultimateimprovements.util.MessageUtil;
import com.ultimateimprovements.util.Registries;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemArmorTrim;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.trim.ArmorTrim;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * ☢ HazmatManager — radiation protection armor trim.
 * <p>
 * Protection comes from the custom {@code ui:hazmat} armor trim: a worn armor
 * piece must carry BOTH the {@code ui:hazmat} trim material and the
 * {@code ui:hazmat} trim pattern ({@link #isHazmatTrim(ItemStack)}). Each
 * matching worn piece reduces incoming radiation by a configurable percentage
 * — {@code protection = pieces * protection_per_piece} (default 0.24 → −24%
 * per piece, −96% for a full set; radiation is weakened, never fully blocked).
 * <p>
 * Armor is NOT scanned every tick: an inventory scan task runs every
 * {@code hazmat.scan_interval_ticks} ticks (default 20 = 1 second) and caches
 * the per-player piece count in {@link #pieceCount}. Consumers
 * ({@link RadiationManager} / {@link RadiationApi}) read the cached value, so
 * the hot radiation tick stays cheap.
 */
public final class HazmatManager {

    private HazmatManager() {}

    /** Registry id shared by the Hazmat trim material and pattern. */
    public static final NamespacedKey HAZMAT_TRIM_KEY = new NamespacedKey("ui", "hazmat");

    /** Worn hazmat-trimmed piece count per player (0..4), refreshed by the scan task. */
    private static final Map<UUID, Integer> pieceCount = new ConcurrentHashMap<>();

    /** The running scan task (kept to cancel on shutdown/reload). */
    private static BukkitTask scanTask;

    // =========================
    // CONFIG
    // =========================
    private static boolean enabled = true;
    private static int scanIntervalTicks = 20;   // 1 second
    private static double protectionPerPiece = 0.24;

    // =========================
    // LIFECYCLE
    // =========================
    public static void init(Main plugin) {
        shutdown();
        loadConfig(plugin);
        // Initial scan right away so protection works from the first seconds.
        scanAll();
        long interval = Math.max(1, scanIntervalTicks);
        scanTask = new BukkitRunnable() {
            @Override
            public void run() {
                try {
                    scanAll();
                } catch (Exception ignored) {
                    // Never let a scan error kill the task.
                }
            }
        }.runTaskTimer(plugin, interval, interval);
    }

    public static void shutdown() {
        if (scanTask != null) {
            try { scanTask.cancel(); } catch (Exception ignored) { }
            scanTask = null;
        }
        pieceCount.clear();
    }

    private static void loadConfig(Main plugin) {
        var cfg = plugin.getConfig();
        enabled = cfg.getBoolean("hazmat.enabled", true);
        scanIntervalTicks = Math.max(1, cfg.getInt("hazmat.scan_interval_ticks", 20));
        protectionPerPiece = clamp01(cfg.getDouble("hazmat.protection_per_piece", 0.24));
    }

    /** Called by /ui reload — re-reads config and restarts the scan task. */
    public static void reloadConfig(Main plugin) {
        init(plugin);
    }

    private static double clamp01(double v) {
        return Math.max(0.0, Math.min(1.0, v));
    }

    // =========================
    // SCAN (every scan_interval_ticks)
    // =========================
    private static void scanAll() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            pieceCount.put(player.getUniqueId(), countPieces(player));
        }
    }

    private static int countPieces(Player player) {
        if (!enabled) return 0;
        int pieces = 0;
        for (ItemStack piece : player.getInventory().getArmorContents()) {
            if (isHazmatTrim(piece)) pieces++;
        }
        return pieces;
    }

    /** Called on quit — drop the cache entry. */
    public static void handleQuit(UUID playerId) {
        pieceCount.remove(playerId);
    }

    // =========================
    // PUBLIC API (consumed by RadiationManager / RadiationApi)
    // =========================

    /**
     * Total radiation protection fraction for the player (0 .. 1), based on the
     * cached scan: pieces * protection_per_piece, capped at 1.0.
     */
    public static double getProtection(Player player) {
        if (!enabled || player == null) return 0.0;
        int pieces = pieceCount.getOrDefault(player.getUniqueId(), 0);
        if (pieces <= 0) return 0.0;
        return clamp01(pieces * protectionPerPiece);
    }

    /** Worn hazmat-trimmed piece count from the last scan (0..4). */
    public static int getWornPieces(Player player) {
        if (player == null) return 0;
        return pieceCount.getOrDefault(player.getUniqueId(), 0);
    }

    /** True if the item carries BOTH the Hazmat trim material and pattern. */
    public static boolean isHazmatTrim(ItemStack item) {
        if (item == null || item.getType().isAir()) return false;
        ItemArmorTrim component = item.getData(DataComponentTypes.TRIM);
        if (component == null) return false;
        ArmorTrim trim = component.armorTrim();
        if (trim == null) return false;
        NamespacedKey materialKey = Registries.trimMaterial().getKey(trim.getMaterial());
        NamespacedKey patternKey = Registries.trimPattern().getKey(trim.getPattern());
        return HAZMAT_TRIM_KEY.equals(materialKey) && HAZMAT_TRIM_KEY.equals(patternKey);
    }

    // =========================
    // ITEM FACTORY — Hazmat smithing template
    // =========================

    private static final Material TEMPLATE_BASE = Material.SILENCE_ARMOR_TRIM_SMITHING_TEMPLATE;

    /**
     * Builds the custom Hazmat smithing template item: silence-template base,
     * fixed name/lore and the {@link Keys#HAZMAT_TEMPLATE} PDC marker so the
     * smithing recipe can match an exact item.
     */
    public static ItemStack createTemplate() {
        ItemStack item = new ItemStack(TEMPLATE_BASE);
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return item;

        String percent = String.valueOf(Math.round(protectionPerPiece * 100));
        String lore2 = MessagesManager.getString("radiation.hazmat_template_lore_2",
                "<i:false><gray>Each trimmed piece: -%percent%% incoming radiation.</gray>");
        meta.displayName(MessageUtil.parse(MessagesManager.getString(
                "radiation.hazmat_template",
                "<i:false><white>Hazmat Armor Trim Smithing Template *</white>")));
        meta.lore(List.of(
                MessageUtil.parse(MessagesManager.getString("radiation.hazmat_template_lore_1",
                        "<i:false><gray>Applies the Hazmat armor trim at a smithing table.</gray>")),
                MessageUtil.parse(lore2.replace("%percent%", percent))
        ));
        meta.getPersistentDataContainer().set(Keys.HAZMAT_TEMPLATE, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    /** True if the item is the Hazmat smithing template created by {@link #createTemplate()}. */
    public static boolean isHazmatTemplate(ItemStack item) {
        if (item == null || item.getType() != TEMPLATE_BASE) return false;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return false;
        return meta.getPersistentDataContainer().has(Keys.HAZMAT_TEMPLATE, PersistentDataType.BYTE);
    }
}
