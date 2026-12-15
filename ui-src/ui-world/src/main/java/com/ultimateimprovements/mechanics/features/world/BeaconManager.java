package com.ultimateimprovements.mechanics.features.world;

import com.ultimateimprovements.core.Main;
import com.ultimateimprovements.util.ConsoleLogger;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Registry;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Beacon effects: players standing on a beacon block receive every potion
 * effect configured as a subsection of {@code features.beacon}.
 * <p>
 * Each subsection is named after a potion effect id (for example
 * {@code [features.beacon.glowing]} or {@code [features.beacon.blindness]})
 * and holds:
 * <pre>
 * [features.beacon]
 * enabled = true
 * interval_ticks = 20
 *
 * [features.beacon.glowing]
 * level = 0          # amplifier, 0 = level I (0-255)
 * duration = 20      # ticks
 * icon = true        # show the HUD effect icon
 * particles = true   # show effect particles
 * ambient = true     # beacon-style ambient effect
 * </pre>
 * Defaults per effect: level 0, duration 20, ambient/particles/icon true.
 * Unknown effect names and malformed values are logged and skipped/clamped.
 */
public class BeaconManager extends BukkitRunnable {

    /** One configured potion effect granted while standing on a beacon. */
    private record EffectSpec(PotionEffectType type, int level, int duration,
                              boolean ambient, boolean particles, boolean icon) {}

    private static BeaconManager instance;
    private static BukkitTask task;
    private static boolean enabled = true;
    private static int intervalTicks = 20;
    private static List<EffectSpec> effects = List.of();

    public static void init(Main plugin) {
        instance = new BeaconManager();
        reloadConfig();
    }

    public static void reloadConfig() {
        if (task != null) {
            task.cancel();
            task = null;
        }

        Main plugin = Main.getInstance();
        if (plugin == null) return;

        ConfigurationSection cfg = plugin.getConfig().getConfigurationSection("features.beacon");
        if (cfg == null) return;

        enabled = cfg.getBoolean("enabled", true);
        intervalTicks = clamp(cfg.getInt("interval_ticks", 20), 1, 72000);

        List<EffectSpec> parsed = new ArrayList<>();
        for (String key : cfg.getKeys(false)) {
            if (key.equals("enabled") || key.equals("interval_ticks")) continue;
            ConfigurationSection effectCfg = cfg.getConfigurationSection(key);
            if (effectCfg == null) continue; // legacy scalar keys are ignored

            PotionEffectType type = resolveEffect(key);
            if (type == null) {
                ConsoleLogger.warn("[Beacon] Unknown potion effect '" + key + "' — skipped.");
                continue;
            }

            int level = clamp(effectCfg.getInt("level", 0), 0, 255);
            int duration = Math.max(1, effectCfg.getInt("duration", 20));
            boolean ambient = effectCfg.getBoolean("ambient", true);
            boolean particles = effectCfg.getBoolean("particles", true);
            boolean icon = effectCfg.isSet("icon")
                    ? effectCfg.getBoolean("icon", true)
                    : effectCfg.getBoolean("show_icon", true);
            parsed.add(new EffectSpec(type, level, duration, ambient, particles, icon));
        }
        effects = List.copyOf(parsed);

        if (instance != null) {
            task = Bukkit.getScheduler().runTaskTimer(plugin, (Runnable) instance, 20L, intervalTicks);
        }
    }

    public static void shutdown() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        effects = List.of();
        instance = null;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    /** Resolves a potion effect by key name (e.g. "glowing" or "minecraft:glowing"). */
    private static PotionEffectType resolveEffect(String rawName) {
        if (rawName == null) return null;
        String name = rawName.trim().toLowerCase(Locale.ROOT);
        if (name.startsWith("minecraft:")) name = name.substring("minecraft:".length());
        if (name.isEmpty()) return null;
        try {
            for (PotionEffectType type : Registry.POTION_EFFECT_TYPE) {
                if (type.getKey().getKey().equalsIgnoreCase(name)) return type;
            }
        } catch (Exception e) {
            ConsoleLogger.warn("[Beacon] Effect registry lookup failed: " + e.getMessage());
        }
        return null;
    }

    @Override
    public void run() {
        if (!enabled || effects.isEmpty()) return;

        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getLocation().getBlock().getRelative(0, -1, 0).getType() != Material.BEACON) continue;
            for (EffectSpec effect : effects) {
                player.addPotionEffect(new PotionEffect(effect.type(), effect.duration(),
                        effect.level(), effect.ambient(), effect.particles(), effect.icon()));
            }
        }
    }
}
