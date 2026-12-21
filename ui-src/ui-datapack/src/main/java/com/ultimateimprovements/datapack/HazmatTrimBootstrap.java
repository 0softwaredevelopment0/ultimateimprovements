package com.ultimateimprovements.datapack;

import io.papermc.paper.plugin.bootstrap.BootstrapContext;
import io.papermc.paper.registry.RegistryKey;
import io.papermc.paper.registry.TypedKey;
import io.papermc.paper.registry.event.RegistryEvents;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import org.bukkit.inventory.meta.trim.TrimMaterial;
import org.bukkit.inventory.meta.trim.TrimPattern;

/**
 * Registers the custom Hazmat armor trim (material + pattern) through Paper's
 * registry lifecycle API — no datapack JSON is required.
 * <p>
 * The material reuses the vanilla {@code netherite} palette and the pattern
 * reuses the vanilla {@code silence} asset id, so the trim renders without a
 * resource pack. Protection is granted only when a worn armor piece carries
 * BOTH {@code ui:hazmat} material and {@code ui:hazmat} pattern.
 */
final class HazmatTrimBootstrap {

    private HazmatTrimBootstrap() {}

    /** Registry id shared by the material and the pattern (separate registries). */
    static final String TRIM_ID = "hazmat";
    static final String TRIM_NAMESPACE = "ui";

    private static final Key VANILLA_NETHERITE_PALETTE = Key.key("minecraft", "trim/netherite");
    private static final Key VANILLA_SILENCE_ASSET = Key.key("minecraft", "silence");

    /** Registers the compose handlers; must be called from {@link UIDatapackBootstrap}. */
    static void register(BootstrapContext context) {
        context.getLifecycleManager().registerEventHandler(
                RegistryEvents.TRIM_MATERIAL.compose(),
                event -> event.registry().register(
                        TypedKey.create(RegistryKey.TRIM_MATERIAL,
                                Key.key(TRIM_NAMESPACE, TRIM_ID)),
                        builder -> builder
                                .paletteId(VANILLA_NETHERITE_PALETTE)
                                .description(Component.text("Hazmat"))
                )
        );

        context.getLifecycleManager().registerEventHandler(
                RegistryEvents.TRIM_PATTERN.compose(),
                event -> event.registry().register(
                        TypedKey.create(RegistryKey.TRIM_PATTERN,
                                Key.key(TRIM_NAMESPACE, TRIM_ID)),
                        builder -> builder
                                .assetId(VANILLA_SILENCE_ASSET)
                                .description(Component.text("Hazmat"))
                                .decal(false)
                )
        );
    }
}
