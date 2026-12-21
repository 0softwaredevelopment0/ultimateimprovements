package com.ultimateimprovements.datapack;

import io.papermc.paper.plugin.bootstrap.BootstrapContext;
import io.papermc.paper.plugin.bootstrap.PluginBootstrap;

/**
 * UIDatapackBootstrap — registers the bootstrap-time registry content:
 * the 18 custom enchantments ({@link EnchantmentRegistryBootstrap}) and all
 * item/block/enchantment tags ({@link TagsBootstrap}) through Paper's registry
 * and tag lifecycle APIs. No datapack is registered or shipped any more; the
 * remaining worldgen/loot/advancement content is injected by
 * {@link NmsContentBootstrap} when the plugin enables.
 */
public class UIDatapackBootstrap implements PluginBootstrap {

    @Override
    public void bootstrap(BootstrapContext context) {
        EnchantmentRegistryBootstrap.register(context);
        HazmatTrimBootstrap.register(context);
        TagsBootstrap.register(context);
    }
}
