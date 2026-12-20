package com.ultimateimprovements.datapack;

import com.moandjiezana.toml.Toml;
import io.papermc.paper.plugin.bootstrap.BootstrapContext;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import io.papermc.paper.registry.RegistryKey;
import io.papermc.paper.registry.TypedKey;
import io.papermc.paper.registry.tag.TagKey;
import io.papermc.paper.tag.TagEntry;
import net.kyori.adventure.key.Key;
import org.bukkit.block.BlockType;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemType;

import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Registers the item/block/enchantment tags that used to be JSON files in the
 * bundled datapack through Paper's tag lifecycle API.
 */
final class TagsBootstrap {

    private TagsBootstrap() {
    }

    private static TagKey<ItemType> itemTag(String namespace, String path) {
        return TagKey.create(RegistryKey.ITEM, Key.key(namespace, path));
    }

    private static TagKey<BlockType> blockTag(String namespace, String path) {
        return TagKey.create(RegistryKey.BLOCK, Key.key(namespace, path));
    }

    private static TagKey<Enchantment> enchantmentTag(String path) {
        return TagKey.create(RegistryKey.ENCHANTMENT, Key.key("minecraft", path));
    }

    private static TypedKey<ItemType> itemKey(String id) {
        return TypedKey.create(RegistryKey.ITEM, Key.key(id.contains(":") ? id : "minecraft:" + id));
    }

    private static TypedKey<BlockType> blockKey(String id) {
        return TypedKey.create(RegistryKey.BLOCK, Key.key(id.contains(":") ? id : "minecraft:" + id));
    }

    private static TagEntry<ItemType> itemValue(String id) {
        return TagEntry.valueEntry(itemKey(id));
    }

    private static TagEntry<ItemType> itemTagEntry(String namespace, String path) {
        return TagEntry.tagEntry(itemTag(namespace, path));
    }

    private static TagEntry<BlockType> blockValue(String id) {
        return TagEntry.valueEntry(blockKey(id));
    }

    static void register(BootstrapContext context) {
        boolean vanillaTags = vanillaTagsEnabled();

        context.getLifecycleManager().registerEventHandler(LifecycleEvents.TAGS.preFlatten(RegistryKey.ITEM),
                event -> {
                    var registrar = event.registrar();

                    // ui:* enchantable tags (former data/ui/tags/item/*.json)
                    registrar.setTag(itemTag("ui", "blunting_enchantable"), List.of(
                            itemTagEntry("minecraft", "enchantable/weapon"),
                            itemTagEntry("minecraft", "enchantable/mining"),
                            itemTagEntry("minecraft", "enchantable/mining_loot")));
                    registrar.setTag(itemTag("ui", "self_destruct_enchantable"), List.of(
                            itemTagEntry("minecraft", "enchantable/equippable"),
                            itemTagEntry("minecraft", "enchantable/durability"),
                            itemValue("minecraft:book"),
                            itemValue("minecraft:written_book")));
                    registrar.setTag(itemTag("ui", "vulnerability_enchantable"), List.of(
                            itemTagEntry("minecraft", "enchantable/armor"),
                            itemTagEntry("minecraft", "enchantable/head_armor"),
                            itemTagEntry("minecraft", "enchantable/chest_armor"),
                            itemTagEntry("minecraft", "enchantable/leg_armor"),
                            itemTagEntry("minecraft", "enchantable/foot_armor"),
                            itemValue("minecraft:elytra")));

                    if (!vanillaTags) return;
                    registrar.setTag(itemTag("minecraft", "explosive"), List.of(
                            itemValue("minecraft:gunpowder"),
                            itemValue("minecraft:tnt")));
                    registrar.setTag(itemTag("minecraft", "trim_templates"),
                            List.of(itemValue("minecraft:ochre_froglight")));
                    registrar.setTag(itemTag("minecraft", "trimmable_magnetic"), List.of(
                            itemTagEntry("minecraft", "foot_armor"),
                            itemTagEntry("minecraft", "head_armor"),
                            itemTagEntry("minecraft", "chest_armor")));
                });

        context.getLifecycleManager().registerEventHandler(LifecycleEvents.TAGS.preFlatten(RegistryKey.BLOCK),
                event -> {
                    if (!vanillaTags) return;
                    var registrar = event.registrar();
                    registrar.addToTag(blockTag("minecraft", "mineable/pickaxe"), List.of(
                            blockValue("minecraft:trial_spawner"),
                            blockValue("minecraft:vault"),
                            blockValue("minecraft:reinforced_deepslate")));
                    registrar.addToTag(blockTag("minecraft", "mineable/shovel"),
                            List.of(blockValue("minecraft:hay_block")));
                });

        context.getLifecycleManager().registerEventHandler(LifecycleEvents.TAGS.postFlatten(RegistryKey.ENCHANTMENT),
                event -> {
                    var registrar = event.registrar();
                    Collection<TypedKey<Enchantment>> keys = new ArrayList<>();
                    for (String id : EnchantmentRegistryBootstrap.registeredIds()) {
                        keys.add(TypedKey.create(RegistryKey.ENCHANTMENT, Key.key("ui", id)));
                    }
                    if (keys.isEmpty()) return;
                    for (String tagPath : List.of(
                            "in_enchanting_table", "on_mob_spawn_equipment", "on_random_loot",
                            "on_traded_equipment", "tradeable")) {
                        TagKey<Enchantment> tag = enchantmentTag(tagPath);
                        if (registrar.hasTag(tag)) {
                            registrar.addToTag(tag, keys);
                        } else {
                            registrar.setTag(tag, keys);
                        }
                    }
                });
    }

    private static boolean vanillaTagsEnabled() {
        File configFile = new File(new File(new File("plugins"), "UltimateImprovements"),
                "configs/UI-Datapack.toml");
        if (!configFile.isFile()) return true;
        try {
            Toml toml = new Toml().read(configFile);
            boolean master = !Boolean.FALSE.equals(toml.getBoolean("datapack.enabled", true));
            boolean part = !Boolean.FALSE.equals(toml.getBoolean("datapack.modules.vanilla_tags", true));
            return master && part;
        } catch (Exception e) {
            return true;
        }
    }
}
