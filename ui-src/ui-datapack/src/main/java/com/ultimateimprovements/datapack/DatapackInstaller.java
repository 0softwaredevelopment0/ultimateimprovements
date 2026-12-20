package com.ultimateimprovements.datapack;

import com.ultimateimprovements.util.ConsoleLogger;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;

/**
 * DatapackInstaller — runtime status reporter for the former UI-Datapack.
 * <p>
 * The datapack is gone (zero-pack): all its content is registered from code
 * ({@link UIDatapackBootstrap} for registry/tag bootstrap and
 * {@link NmsContentBootstrap} for worldgen/loot/advancement injection). This
 * class only reports the code content state and removes leftovers of previous
 * versions (the materialised zip in {@code plugins/.../datapack/} and any
 * {@code world/datapacks/ui-datapack*} copy) so nothing is loaded twice.
 */
public class DatapackInstaller {

    private static DatapackInstaller instance;

    public static void init(JavaPlugin plugin) {
        instance = new DatapackInstaller();
    }

    public static DatapackInstaller getInstance() {
        return instance;
    }

    public void reportStatus(JavaPlugin plugin) {
        ConsoleLogger.info("[Datapack] Zero-pack mode: worldgen, loot tables, structures and advancements "
                + "are injected through code/NMS registries (no datapack files are registered).");
        if (!DatapackModules.isMasterEnabled()) {
            ConsoleLogger.info("[Datapack] Master toggle OFF (datapack.enabled: false) — "
                    + "no worldgen/loot/advancement content is injected.");
            return;
        }
        ConsoleLogger.info("[Datapack] Parts: " + DatapackModules.describe());
        ConsoleLogger.info("[Datapack] Custom achievements: "
                + (com.ultimateimprovements.advancement.Advancements.isMasterEnabled()
                    ? "ON (configs/UI-Advancements.toml)" : "OFF (advancements.enabled: false)"));

        plugin.getServer().getScheduler().runTaskLater(plugin, this::removeLegacyLeftovers, 40L);
    }

    private void removeLegacyLeftovers() {
        try {
            File shared = new File(new File("plugins"), "UltimateImprovements");
            File oldDatapackDir = new File(shared, "datapack");
            if (oldDatapackDir.isDirectory()) {
                ConsoleLogger.info("[Datapack] Removing legacy materialised pack directory "
                        + oldDatapackDir.getAbsolutePath() + ".");
                deleteRecursively(oldDatapackDir.toPath());
            }
            for (World world : Bukkit.getWorlds()) {
                File datapacks = new File(world.getWorldFolder(), "datapacks");
                File[] copies = datapacks.listFiles((dir, name) ->
                        name.toLowerCase(java.util.Locale.ROOT).startsWith("ui-datapack"));
                if (copies == null) continue;
                for (File legacy : copies) {
                    ConsoleLogger.info("[Datapack] Removing legacy world copy "
                            + legacy.getAbsolutePath() + " (zero-pack mode).");
                    deleteRecursively(legacy.toPath());
                }
            }
        } catch (Throwable t) {
            ConsoleLogger.warn("[Datapack] Legacy leftover cleanup failed: " + t.getMessage());
        }
    }

    private static void deleteRecursively(Path path) {
        if (!Files.exists(path)) return;
        try (var walk = Files.walk(path)) {
            walk.sorted(Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (Exception ignored) {
                }
            });
        } catch (Exception ignored) {
        }
    }
}
