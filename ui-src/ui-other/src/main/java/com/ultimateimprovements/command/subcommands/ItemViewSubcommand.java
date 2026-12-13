package com.ultimateimprovements.command.subcommands;

import com.ultimateimprovements.command.CommandErrors;
import com.ultimateimprovements.core.Permissions;
import com.ultimateimprovements.util.MessageUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import org.bukkit.craftbukkit.CraftServer;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

/**
 * /ui item view &lt;player&gt; [slot] — read-only item-data viewer.
 *
 * <p>Prints the item as a single SNBT compound. Unlike a per-field table,
 * SNBT only contains data the item actually carries: the item id, the count
 * and the data component patch — added/overridden components, plus removed
 * ones as {@code !namespace:component}. Vanilla default components are not
 * written, so the output is short even for ordinary items.</p>
 *
 * <p>The command never mutates the item or the player, so it is open to every
 * player by default ({@code ui.command.item.view}); {@code ui.command.item}
 * also grants it.</p>
 *
 * <p>Slots mirror {@code /ui enchant}: mainhand (default), offhand, bothhand,
 * cursor, hotbar, armor, inventory, all — plus helmet/chestplate/leggings/
 * boots and raw numbers 0-40 for the underlying player inventory.</p>
 */
final class ItemViewSubcommand {

    private static final int MAX_NBT_CHARS = 200_000;
    private static final int CHUNK_CHARS = 1_600;

    private static final List<String> SLOTS = List.of(
            "mainhand", "offhand", "bothhand", "cursor", "hotbar", "armor",
            "inventory", "all", "helmet", "chestplate", "leggings", "boots");

    private record SlotRef(String label, Supplier<ItemStack> getter) {
        ItemStack get() {
            return getter.get();
        }
    }

    private ItemViewSubcommand() {}

    // ══════════════════════════════════════════════════════════════
    // EXECUTE
    // ══════════════════════════════════════════════════════════════

    static boolean execute(CommandSender sender, String[] args) {
        if (!sender.hasPermission(Permissions.CMD_ITEM_VIEW)
                && !sender.hasPermission(Permissions.CMD_ITEM)) {
            CommandErrors.noPermission(sender, Permissions.CMD_ITEM_VIEW);
            return true;
        }
        if (args.length < 3) {
            sendUsage(sender);
            return true;
        }

        Player target = Bukkit.getPlayerExact(args[2]);
        if (target == null) {
            sender.sendMessage(MessageUtil.parse("<red>❌ Player </red><yellow>" + args[2]
                    + "</yellow><red> is not online!</red>"));
            return true;
        }

        String slotName = args.length >= 4 ? args[3].toLowerCase(Locale.ROOT) : "mainhand";
        List<SlotRef> slots = slots(target, slotName);
        if (slots == null) {
            sender.sendMessage(MessageUtil.parse("<red>❌ Unknown slot: </red><yellow>" + args[3]
                    + "</yellow><gray>. Use mainhand, offhand, bothhand, cursor, hotbar, armor, "
                    + "inventory, all, helmet, chestplate, leggings, boots or a number 0-40.</gray>"));
            return true;
        }

        sender.sendMessage(MessageUtil.parse("<dark_gray>┏━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━┓</dark_gray>"));
        sender.sendMessage(MessageUtil.parse("<dark_gray>┃</dark_gray> <gold>✦</gold> <white>Item data</white>"
                + " <gray>—</gray> <yellow>" + target.getName() + "</yellow>"
                + " <gray>(</gray><white>" + slotName + "</white><gray>)</gray>"));

        for (SlotRef slot : slots) {
            ItemStack item = slot.get();
            if (item == null || item.getType() == Material.AIR) {
                if (slots.size() > 1) {
                    sender.sendMessage(MessageUtil.parse("<dark_gray>┃</dark_gray> <aqua>▸ " + slot.label()
                            + "</aqua> <gray>— empty —</gray>"));
                }
                continue;
            }
            line(sender, slot.label(), toSnbt(item));
        }

        sender.sendMessage(MessageUtil.parse("<dark_gray>┗━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━┛</dark_gray>"));
        return true;
    }

    // ══════════════════════════════════════════════════════════════
    // SLOTS
    // ══════════════════════════════════════════════════════════════

    private static List<SlotRef> slots(Player player, String name) {
        PlayerInventory inv = player.getInventory();
        List<SlotRef> out = new ArrayList<>();

        switch (name) {
            case "mainhand" -> out.add(new SlotRef("Main Hand", inv::getItemInMainHand));
            case "offhand" -> out.add(new SlotRef("Off Hand", inv::getItemInOffHand));
            case "bothhand" -> {
                out.add(new SlotRef("Main Hand", inv::getItemInMainHand));
                out.add(new SlotRef("Off Hand", inv::getItemInOffHand));
            }
            case "cursor" -> out.add(new SlotRef("Cursor", () -> player.getOpenInventory().getCursor()));
            case "hotbar" -> {
                for (int i = 0; i < 9; i++) {
                    int idx = i;
                    out.add(new SlotRef("Hotbar " + (i + 1), () -> inv.getItem(idx)));
                }
            }
            case "armor" -> addArmor(out, inv);
            case "helmet", "head" -> addArmorSlot(out, inv, 3, "Helmet");
            case "chestplate", "chest" -> addArmorSlot(out, inv, 2, "Chestplate");
            case "leggings", "legs" -> addArmorSlot(out, inv, 1, "Leggings");
            case "boots", "feet" -> addArmorSlot(out, inv, 0, "Boots");
            case "inventory" -> {
                for (int i = 9; i < 36; i++) {
                    int idx = i;
                    out.add(new SlotRef("Inventory " + (i - 8), () -> inv.getItem(idx)));
                }
            }
            case "all" -> {
                out.addAll(slots(player, "mainhand"));
                out.addAll(slots(player, "offhand"));
                out.addAll(slots(player, "armor"));
                out.addAll(slots(player, "hotbar"));
                out.addAll(slots(player, "inventory"));
                out.addAll(slots(player, "cursor"));
            }
            default -> {
                try {
                    int index = Integer.parseInt(name);
                    if (index < 0 || index >= inv.getSize()) return null;
                    out.add(new SlotRef("Slot " + index, () -> inv.getItem(index)));
                } catch (NumberFormatException e) {
                    return null;
                }
            }
        }
        return out;
    }

    private static void addArmor(List<SlotRef> out, PlayerInventory inv) {
        addArmorSlot(out, inv, 0, "Boots");
        addArmorSlot(out, inv, 1, "Leggings");
        addArmorSlot(out, inv, 2, "Chestplate");
        addArmorSlot(out, inv, 3, "Helmet");
    }

    private static void addArmorSlot(List<SlotRef> out, PlayerInventory inv, int index, String label) {
        out.add(new SlotRef(label, () -> {
            ItemStack[] armor = inv.getArmorContents();
            return index < armor.length ? armor[index] : null;
        }));
    }

    static List<String> tabComplete(CommandSender sender, String[] args) {
        if (args.length == 3) {
            return Bukkit.getOnlinePlayers().stream().map(Player::getName).toList();
        }
        if (args.length == 4) return SLOTS;
        return List.of();
    }

    private static void sendUsage(CommandSender sender) {
        sender.sendMessage(MessageUtil.parse("<red>❌ Usage: </red><white>/ui item view <player> [slot]</white>"));
        sender.sendMessage(MessageUtil.parse("<gray>Slots: mainhand (default), offhand, bothhand, cursor, hotbar, "
                + "armor, inventory, all, helmet, chestplate, leggings, boots, 0-40.</gray>"));
    }

    // ══════════════════════════════════════════════════════════════
    // SNBT
    // ══════════════════════════════════════════════════════════════

    /**
     * Serializes the stack through the vanilla {@code ItemStack.CODEC}, which
     * emits only {@code id}, {@code count} and the data component patch:
     * set/overridden components plus removed ones as
     * {@code !namespace:component}. Default components are not written (the
     * patch field is dropped entirely when nothing is patched).
     */
    private static String toSnbt(ItemStack item) {
        try {
            var nms = CraftItemStack.asNMSCopy(item);
            RegistryOps<Tag> ops = ((CraftServer) Bukkit.getServer())
                    .getServer()
                    .registryAccess()
                    .createSerializationContext(NbtOps.INSTANCE);
            Tag tag = net.minecraft.world.item.ItemStack.CODEC.encodeStart(ops, nms)
                    .result()
                    .orElse(null);
            if (tag == null) return "(unavailable)";
            String snbt = tag.toString();
            if (snbt.length() > MAX_NBT_CHARS) {
                return snbt.substring(0, MAX_NBT_CHARS) + "… (truncated at " + MAX_NBT_CHARS + " chars)";
            }
            return snbt;
        } catch (Throwable t) {
            return "(failed: " + t.getClass().getSimpleName() + ": " + t.getMessage() + ")";
        }
    }

    // ══════════════════════════════════════════════════════════════
    // OUTPUT HELPERS
    // ══════════════════════════════════════════════════════════════

    /** Prints {@code ▸ Label: <snbt>}, wrapping the SNBT across several lines. */
    private static void line(CommandSender sender, String label, String value) {
        String text = value == null ? "" : value;
        for (int i = 0; i < text.length(); i += CHUNK_CHARS) {
            int end = Math.min(text.length(), i + CHUNK_CHARS);
            Component chunk = Component.text(text.substring(i, end), NamedTextColor.WHITE);
            if (i == 0) {
                sender.sendMessage(Component.text("┃ ", NamedTextColor.DARK_GRAY)
                        .append(Component.text("▸ ", NamedTextColor.AQUA))
                        .append(Component.text(label, NamedTextColor.AQUA))
                        .append(Component.text(": ", NamedTextColor.DARK_GRAY))
                        .append(chunk));
            } else {
                sender.sendMessage(Component.text("┃ ", NamedTextColor.DARK_GRAY)
                        .append(Component.text("  ", NamedTextColor.DARK_GRAY))
                        .append(chunk));
            }
        }
        if (text.isEmpty()) {
            sender.sendMessage(Component.text("┃ ", NamedTextColor.DARK_GRAY)
                    .append(Component.text("▸ " + label + ": ", NamedTextColor.AQUA)));
        }
    }
}
