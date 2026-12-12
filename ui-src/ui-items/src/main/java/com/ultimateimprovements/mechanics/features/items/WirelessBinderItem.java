package com.ultimateimprovements.mechanics.features.items;

import com.ultimateimprovements.config.MessageLanguages;
import com.ultimateimprovements.config.MessagesManager;
import com.ultimateimprovements.core.Keys;
import com.ultimateimprovements.core.Main;
import com.ultimateimprovements.util.MessageUtil;
import io.papermc.paper.datacomponent.DataComponentType;
import io.papermc.paper.datacomponent.DataComponentTypes;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;

/**
 * The WR Binder item: identity, PDC tag and durability.
 * <p>
 * Base material is {@link Material#WOODEN_SPEAR}, because the item is meant to
 * look like a wooden spear. Every spear behaviour is stripped at creation
 * ({@code piercing_weapon}, {@code kinetic_weapon}, {@code attack_range}, the
 * stab animation, weapon damage and use effects are marked as removed), so the
 * stack is just a durable binder and never acts like a spear. In addition,
 * {@link WirelessBinderListener} cancels interaction and attack packets with
 * the binder in hand.
 * <p>
 * One Shift+RMB spends one durability point. When the last point is spent the
 * item breaks like a normal tool: the stack is removed from the hand, the break
 * sound plays and the player gets the {@code wireless_binder.broken} message.
 * <p>
 * Name, lore and messages live in {@code configs/UI-Items.toml} under
 * {@code [messages_ru.wireless_binder]} (RU) / {@code [messages.wireless_binder]}
 * (EN), so the item stays fully bilingual.
 */
public final class WirelessBinderItem {

    /** Base material of the binder. */
    public static final Material MATERIAL = Material.WOODEN_SPEAR;

    /** Durability used when the config does not say otherwise. */
    public static final int DEFAULT_MAX_USES = 128;

    private static final String DEFAULT_NAME = "<white>WR Binder</white>";
    private static final List<String> DEFAULT_LORE = List.of(
            "<gray>Wireless Redstone Binder</gray>",
            "<gray>Used to bind wireless redstone</gray>",
            "<yellow>Shift+RMB to open menu</yellow>");

    /**
     * Components of the vanilla spear that would make the binder behave like a
     * weapon. They are marked as removed on every created stack.
     */
    private static final List<DataComponentType> SPEAR_COMPONENTS = List.of(
            DataComponentTypes.PIERCING_WEAPON,
            DataComponentTypes.KINETIC_WEAPON,
            DataComponentTypes.ATTACK_RANGE,
            DataComponentTypes.ATTACK_ANIMATION,
            DataComponentTypes.WEAPON,
            DataComponentTypes.MINIMUM_ATTACK_CHARGE,
            DataComponentTypes.USE_EFFECTS,
            DataComponentTypes.DAMAGE_TYPE);

    private WirelessBinderItem() {}

    /** Builds a fresh binder with the configured durability. */
    public static ItemStack createItem() {
        ItemStack item = new ItemStack(MATERIAL);
        item.editMeta(meta -> {
            meta.displayName(MessageUtil.parse("<i:false>" + MessagesManager.getString(
                    "wireless_binder.name", DEFAULT_NAME)));
            meta.lore(loreLines());
            meta.getPersistentDataContainer().set(
                    Keys.WIRELESS_BINDER, PersistentDataType.BYTE, (byte) 1);
            meta.setMaxStackSize(1);
            if (meta instanceof Damageable damageable) {
                damageable.setMaxDamage(maxUses());
                damageable.setDamage(0);
            }
        });
        stripSpearBehaviour(item);
        return item;
    }

    /** @return {@code true} when the stack is a WR Binder. */
    public static boolean isBinder(ItemStack item) {
        if (item == null || item.getType() != MATERIAL) return false;
        ItemMeta meta = item.getItemMeta();
        return meta != null
                && meta.getPersistentDataContainer().has(Keys.WIRELESS_BINDER, PersistentDataType.BYTE);
    }

    /**
     * Removes every default spear combat component from an existing stack.
     * <p>
     * Paper stores component removals on the stack itself, so they survive
     * inventory saves and are inherited by {@link #isBinder(ItemStack)} checks.
     */
    public static void stripSpearBehaviour(ItemStack item) {
        if (item == null) return;
        for (DataComponentType type : SPEAR_COMPONENTS) {
            item.unsetData(type);
        }
    }

    /**
     * Spends one durability point.
     *
     * @return {@code true} when that point was the last one and the item must break
     */
    public static boolean useOnce(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        if (!(meta instanceof Damageable damageable)) return false;

        int max = damageable.hasMaxDamage() ? damageable.getMaxDamage() : maxUses();
        int damage = damageable.getDamage() + 1;
        if (damage >= max) return true;

        damageable.setDamage(damage);
        item.setItemMeta(damageable);
        return false;
    }

    /** Remaining durability of the stack (max minus damage). */
    public static int remainingDurability(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        if (!(meta instanceof Damageable damageable)) return 0;
        int max = damageable.hasMaxDamage() ? damageable.getMaxDamage() : maxUses();
        return Math.max(0, max - damageable.getDamage());
    }

    /** Durability of a freshly created binder ({@code wireless_binder.max_uses}). */
    public static int maxUses() {
        Main main = Main.getInstance();
        if (main == null) return DEFAULT_MAX_USES;
        return Math.max(1, main.getConfig().getInt("wireless_binder.max_uses", DEFAULT_MAX_USES));
    }

    private static List<Component> loreLines() {
        List<String> raw = new ArrayList<>();
        Main main = Main.getInstance();
        if (main != null) {
            for (String section : MessageLanguages.sections(main.getConfig())) {
                raw = main.getConfig().getStringList(section + ".wireless_binder.lore");
                if (!raw.isEmpty()) break;
            }
        }
        if (raw == null || raw.isEmpty()) raw = DEFAULT_LORE;

        List<Component> lines = new ArrayList<>(raw.size());
        for (String line : raw) {
            lines.add(MessageUtil.parse("<i:false>" + line));
        }
        return lines;
    }
}
