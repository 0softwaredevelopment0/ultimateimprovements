package com.ultimateimprovements.command.subcommands;

import com.ultimateimprovements.command.CommandErrors;
import com.ultimateimprovements.core.Permissions;
import com.ultimateimprovements.mechanics.features.items.TotemChargeListener;
import com.ultimateimprovements.util.MessageUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * {@code /ui totemcharge view|add|set|remove ...} — inspect and edit totem charges.
 *
 * <p>Slot syntax mirrors {@code /ui enchant} and {@code /ui item view}:
 * mainhand (default), offhand, bothhand, cursor, hotbar, armor, inventory, all,
 * helmet/head, chestplate/chest, leggings/legs, boots/feet, or a raw inventory
 * slot number 0-40.</p>
 *
 * <p>Target rules for all actions: no player/slot → sender's main hand;
 * only a slot → sender's slot; only a player → that player's main hand;
 * player + slot → that player's slot.</p>
 */
public final class TotemChargeSubcommand {

    // Sequential command-specific error codes (0036+, after PowerActions 0034/0035).
    public static final int ERR_INVALID_POINTS = 36;
    public static final int ERR_INVALID_CHARGE = 37;
    public static final int ERR_LIMIT_EXCEEDED = 38;
    public static final int ERR_PLAYER_NOT_FOUND = 39;
    public static final int ERR_INVALID_SLOT = 40;
    public static final int ERR_EMPTY_SLOT = 41;
    public static final int ERR_WRONG_ITEM = 42;
    public static final int ERR_NO_TOTEMS = 43;

    private static final List<String> ACTIONS = List.of("view", "add", "set", "remove");

    private static final List<String> SLOT_SUGGESTIONS = List.of(
            "mainhand", "offhand", "bothhand", "cursor", "hotbar", "armor",
            "inventory", "all", "helmet", "chestplate", "leggings", "boots");

    private static final List<String> SLOT_WORDS = List.of(
            "mainhand", "offhand", "bothhand", "cursor", "hotbar", "armor",
            "inventory", "all", "helmet", "head", "chestplate", "chest",
            "leggings", "legs", "boots", "feet");

    private enum Op { ADD, SET, REMOVE }

    private record Slot(String label, Supplier<ItemStack> getter, Consumer<ItemStack> setter) {
        ItemStack get() {
            return getter.get();
        }

        void set(ItemStack item) {
            setter.accept(item);
        }
    }

    private record ResolvedTarget(Player player, String slotArg) {}

    private TotemChargeSubcommand() {}

    // =========================
    // EXECUTE
    // =========================

    public static boolean execute(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sendUsage(sender);
            return true;
        }

        String action = args[1].toLowerCase(Locale.ROOT);
        return switch (action) {
            case "view" -> {
                if (!requirePermission(sender, Permissions.CMD_TOTEMCHARGE_VIEW)) yield true;
                yield view(sender, args);
            }
            case "add" -> {
                if (!requirePermission(sender, Permissions.CMD_TOTEMCHARGE_ADD)) yield true;
                yield modify(sender, args, Op.ADD);
            }
            case "set" -> {
                if (!requirePermission(sender, Permissions.CMD_TOTEMCHARGE_SET)) yield true;
                yield modify(sender, args, Op.SET);
            }
            case "remove" -> {
                if (!requirePermission(sender, Permissions.CMD_TOTEMCHARGE_REMOVE)) yield true;
                yield modify(sender, args, Op.REMOVE);
            }
            default -> {
                sendUsage(sender);
                yield true;
            }
        };
    }

    private static boolean requirePermission(CommandSender sender, String permission) {
        if (sender.hasPermission(permission)) return true;
        CommandErrors.noPermission(sender, permission);
        return false;
    }

    private static void sendUsage(CommandSender sender) {
        sender.sendMessage(MessageUtil.parse("<yellow>Usage:</yellow>"));
        sender.sendMessage(MessageUtil.parse("<white>/ui totemcharge view [player] [slot]</white>"));
        sender.sendMessage(MessageUtil.parse("<white>/ui totemcharge add <points> [player] [slot]</white>"));
        sender.sendMessage(MessageUtil.parse("<white>/ui totemcharge set <points> [player] [slot]</white>"));
        sender.sendMessage(MessageUtil.parse("<white>/ui totemcharge remove <points> [player] [slot]</white>"));
        sender.sendMessage(MessageUtil.parse("<gray>Slots: mainhand (default), offhand, bothhand, cursor, hotbar, " +
                "armor, inventory, all, helmet, chestplate, leggings, boots or a number 0-40.</gray>"));
    }

    // =========================
    // VIEW
    // =========================

    private static boolean view(CommandSender sender, String[] args) {
        if (args.length > 4) {
            sendUsage(sender);
            return true;
        }

        String first = args.length >= 3 ? args[2] : null;
        String second = args.length >= 4 ? args[3] : null;
        ResolvedTarget resolved = resolveTarget(sender, first, second);
        if (resolved == null) return true;

        List<Slot> slots = resolveSlots(resolved.player(), resolved.slotArg());
        if (slots == null) {
            error(sender, ERR_INVALID_SLOT,
                    "<red>Unknown slot: </red><yellow>" + resolved.slotArg() + "</yellow><gray>. Use mainhand, " +
                            "offhand, bothhand, cursor, hotbar, armor, inventory, all, helmet, chestplate, " +
                            "leggings, boots or a number 0-40.</gray>");
            return true;
        }

        for (Slot slot : slots) {
            ItemStack item = slot.get();
            String label = "<gray>" + slot.label() + ":</gray> ";

            if (item == null || item.getType() == Material.AIR) {
                sender.sendMessage(MessageUtil.parse(label + "<yellow>empty</yellow>"));
                continue;
            }
            if (item.getType() != Material.TOTEM_OF_UNDYING) {
                sender.sendMessage(MessageUtil.parse(label + "<red>wrong item</red>"));
                continue;
            }

            if (TotemChargeListener.normalizeTotem(item)) {
                slot.set(item);
            }
            int charge = TotemChargeListener.getCharge(item);
            sender.sendMessage(MessageUtil.parse(label + "<white>Charge: <gray>" + charge));
        }
        return true;
    }

    // =========================
    // ADD / SET / REMOVE
    // =========================

    private static boolean modify(CommandSender sender, String[] args, Op op) {
        if (args.length < 3 || args.length > 5) {
            sendUsage(sender);
            return true;
        }

        String rawPoints = args[2];
        long points;
        if (op == Op.SET) {
            if (isNonFiniteToken(rawPoints)) {
                error(sender, ERR_INVALID_CHARGE,
                        "<red>Charge must be a finite integer >= 1.</red>");
                return true;
            }
            Long parsed = parseLongStrict(rawPoints);
            if (parsed == null) {
                error(sender, ERR_INVALID_POINTS,
                        "<red>Invalid charge value: </red><yellow>" + rawPoints + "</yellow>");
                return true;
            }
            points = parsed;
            if (points < 1) {
                error(sender, ERR_INVALID_CHARGE,
                        "<red>Charge must be at least 1 (1 = vanilla totem, >= 2 = charged).</red>");
                return true;
            }
            if (points > Integer.MAX_VALUE) {
                error(sender, ERR_INVALID_CHARGE,
                        "<red>Charge value is too large.</red>");
                return true;
            }
        } else {
            Long parsed = parseLongStrict(rawPoints);
            if (parsed == null || parsed <= 0 || parsed > Integer.MAX_VALUE) {
                error(sender, ERR_INVALID_POINTS,
                        "<red>Points must be a positive integer: </red><yellow>" + rawPoints + "</yellow>");
                return true;
            }
            points = parsed;
        }

        String first = args.length >= 4 ? args[3] : null;
        String second = args.length >= 5 ? args[4] : null;
        ResolvedTarget resolved = resolveTarget(sender, first, second);
        if (resolved == null) return true;

        List<Slot> slots = resolveSlots(resolved.player(), resolved.slotArg());
        if (slots == null) {
            error(sender, ERR_INVALID_SLOT,
                    "<red>Unknown slot: </red><yellow>" + resolved.slotArg() + "</yellow><gray>. Use mainhand, " +
                            "offhand, bothhand, cursor, hotbar, armor, inventory, all, helmet, chestplate, " +
                            "leggings, boots or a number 0-40.</gray>");
            return true;
        }

        boolean singleSlot = slots.size() == 1;
        List<Slot> totemSlots = new ArrayList<>();
        for (Slot slot : slots) {
            ItemStack item = slot.get();
            if (item == null || item.getType() == Material.AIR) {
                if (singleSlot) {
                    error(sender, ERR_EMPTY_SLOT,
                            "<red>Slot </red><yellow>" + slot.label() + "</yellow><red> is empty.</red>");
                    return true;
                }
                continue;
            }
            if (item.getType() != Material.TOTEM_OF_UNDYING) {
                if (singleSlot) {
                    error(sender, ERR_WRONG_ITEM,
                            "<red>Slot </red><yellow>" + slot.label() + "</yellow><red> does not contain a totem.</red>");
                    return true;
                }
                continue;
            }
            if (TotemChargeListener.normalizeTotem(item)) {
                slot.set(item);
            }
            totemSlots.add(slot);
        }

        if (totemSlots.isEmpty()) {
            error(sender, ERR_NO_TOTEMS,
                    "<red>No totems found in the selected slot(s).</red>");
            return true;
        }

        int limit = TotemChargeListener.getChargeLimit();
        List<Integer> newCharges = new ArrayList<>(totemSlots.size());
        for (Slot slot : totemSlots) {
            int current = TotemChargeListener.getCharge(slot.get());
            long next = switch (op) {
                case ADD -> (long) current + points;
                case SET -> points;
                case REMOVE -> (long) current - points;
            };

            if (next < 1) {
                error(sender, ERR_INVALID_CHARGE,
                        "<red>Charge cannot go below 1 (1 = vanilla totem).</red>");
                return true;
            }
            if (next > Integer.MAX_VALUE) {
                error(sender, ERR_INVALID_CHARGE,
                        "<red>Charge value is too large.</red>");
                return true;
            }
            if (op != Op.REMOVE && limit != -1 && next > limit) {
                error(sender, ERR_LIMIT_EXCEEDED,
                        "<red>Charge would exceed the configured limit of </red><yellow>" + limit + "</yellow><red>.</red>");
                return true;
            }
            newCharges.add((int) next);
        }

        for (int i = 0; i < totemSlots.size(); i++) {
            Slot slot = totemSlots.get(i);
            ItemStack item = slot.get();
            TotemChargeListener.setCharge(item, newCharges.get(i));
            slot.set(item);
        }

        String actionWord = switch (op) {
            case ADD -> "Added charge to";
            case SET -> "Set charge on";
            case REMOVE -> "Removed charge from";
        };
        sender.sendMessage(MessageUtil.parse("<green>✔</green> <white>" + actionWord + " </white><yellow>"
                + totemSlots.size() + "</yellow> <white>totem(s) of</white> <aqua>"
                + resolved.player().getName() + "</aqua> <gray>(" + resolved.slotArg() + ")</gray><white>.</white>"));
        return true;
    }

    private static boolean isNonFiniteToken(String raw) {
        String s = raw.trim().toLowerCase(Locale.ROOT);
        return s.equals("nan") || s.equals("inf") || s.equals("+inf") || s.equals("-inf")
                || s.equals("infinity") || s.equals("+infinity") || s.equals("-infinity");
    }

    private static Long parseLongStrict(String raw) {
        try {
            return Long.parseLong(raw.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    // =========================
    // TARGET / SLOT RESOLUTION
    // =========================

    private static ResolvedTarget resolveTarget(CommandSender sender, String first, String second) {
        Player target;
        String slotArg;

        if (first == null) {
            if (!(sender instanceof Player player)) {
                CommandErrors.playerOnly(sender);
                return null;
            }
            target = player;
            slotArg = "mainhand";
        } else if (second == null) {
            if (looksLikeSlot(first)) {
                if (!(sender instanceof Player player)) {
                    CommandErrors.playerOnly(sender);
                    return null;
                }
                target = player;
                slotArg = first.toLowerCase(Locale.ROOT);
            } else {
                target = findOnlinePlayer(first);
                if (target == null) {
                    error(sender, ERR_PLAYER_NOT_FOUND,
                            "<red>Player </red><yellow>" + first + "</yellow><red> is not online.</red>");
                    return null;
                }
                slotArg = "mainhand";
            }
        } else {
            target = findOnlinePlayer(first);
            if (target == null) {
                error(sender, ERR_PLAYER_NOT_FOUND,
                        "<red>Player </red><yellow>" + first + "</yellow><red> is not online.</red>");
                return null;
            }
            slotArg = second.toLowerCase(Locale.ROOT);
        }
        return new ResolvedTarget(target, slotArg);
    }

    private static Player findOnlinePlayer(String name) {
        Player exact = Bukkit.getPlayerExact(name);
        if (exact != null) return exact;
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (online.getName().equalsIgnoreCase(name)) return online;
        }
        return null;
    }

    private static boolean looksLikeSlot(String raw) {
        String name = raw.toLowerCase(Locale.ROOT);
        if (SLOT_WORDS.contains(name)) return true;
        try {
            int index = Integer.parseInt(name);
            return index >= 0 && index < 41;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private static List<Slot> resolveSlots(Player player, String rawName) {
        PlayerInventory inv = player.getInventory();
        String name = rawName.toLowerCase(Locale.ROOT);
        int held = inv.getHeldItemSlot();

        return switch (name) {
            case "mainhand" -> List.of(new Slot("Main Hand", inv::getItemInMainHand, inv::setItemInMainHand));
            case "offhand" -> List.of(new Slot("Off Hand", inv::getItemInOffHand, inv::setItemInOffHand));
            case "bothhand" -> List.of(
                    new Slot("Main Hand", inv::getItemInMainHand, inv::setItemInMainHand),
                    new Slot("Off Hand", inv::getItemInOffHand, inv::setItemInOffHand));
            case "cursor" -> List.of(new Slot("Cursor",
                    () -> player.getOpenInventory().getCursor(),
                    item -> player.getOpenInventory().setCursor(item)));
            case "hotbar" -> {
                List<Slot> out = new ArrayList<>();
                for (int i = 0; i < 9; i++) {
                    int idx = i;
                    out.add(new Slot("Hotbar " + (i + 1),
                            () -> inv.getItem(idx), item -> inv.setItem(idx, item)));
                }
                yield out;
            }
            case "armor" -> {
                List<Slot> out = new ArrayList<>();
                out.add(armorSlot(inv, 0, "Boots"));
                out.add(armorSlot(inv, 1, "Leggings"));
                out.add(armorSlot(inv, 2, "Chestplate"));
                out.add(armorSlot(inv, 3, "Helmet"));
                yield out;
            }
            case "helmet", "head" -> List.of(armorSlot(inv, 3, "Helmet"));
            case "chestplate", "chest" -> List.of(armorSlot(inv, 2, "Chestplate"));
            case "leggings", "legs" -> List.of(armorSlot(inv, 1, "Leggings"));
            case "boots", "feet" -> List.of(armorSlot(inv, 0, "Boots"));
            case "inventory" -> {
                List<Slot> out = new ArrayList<>();
                for (int i = 9; i < 36; i++) {
                    int idx = i;
                    out.add(new Slot("Inventory " + (i - 8),
                            () -> inv.getItem(idx), item -> inv.setItem(idx, item)));
                }
                yield out;
            }
            case "all" -> {
                Map<Integer, Slot> unique = new LinkedHashMap<>();
                unique.putIfAbsent(held, new Slot("Main Hand", inv::getItemInMainHand, inv::setItemInMainHand));
                unique.putIfAbsent(40, new Slot("Off Hand", inv::getItemInOffHand, inv::setItemInOffHand));
                unique.putIfAbsent(36, armorSlot(inv, 0, "Boots"));
                unique.putIfAbsent(37, armorSlot(inv, 1, "Leggings"));
                unique.putIfAbsent(38, armorSlot(inv, 2, "Chestplate"));
                unique.putIfAbsent(39, armorSlot(inv, 3, "Helmet"));
                for (int i = 0; i < 9; i++) {
                    int idx = i;
                    unique.putIfAbsent(idx, new Slot("Hotbar " + (i + 1),
                            () -> inv.getItem(idx), item -> inv.setItem(idx, item)));
                }
                for (int i = 9; i < 36; i++) {
                    int idx = i;
                    unique.putIfAbsent(idx, new Slot("Inventory " + (i - 8),
                            () -> inv.getItem(idx), item -> inv.setItem(idx, item)));
                }
                unique.putIfAbsent(100, new Slot("Cursor",
                        () -> player.getOpenInventory().getCursor(),
                        item -> player.getOpenInventory().setCursor(item)));
                yield new ArrayList<>(unique.values());
            }
            default -> {
                try {
                    int index = Integer.parseInt(name);
                    if (index < 0 || index >= inv.getSize()) yield null;
                    yield List.of(new Slot("Slot " + index,
                            () -> inv.getItem(index), item -> inv.setItem(index, item)));
                } catch (NumberFormatException e) {
                    yield null;
                }
            }
        };
    }

    private static Slot armorSlot(PlayerInventory inv, int armorIndex, String label) {
        return new Slot(label,
                () -> {
                    ItemStack[] armor = inv.getArmorContents();
                    return armorIndex < armor.length ? armor[armorIndex] : null;
                },
                item -> {
                    ItemStack[] armor = inv.getArmorContents();
                    if (armorIndex < armor.length) {
                        armor[armorIndex] = item;
                        inv.setArmorContents(armor);
                    }
                });
    }

    // =========================
    // TAB COMPLETE
    // =========================

    public static List<String> tabComplete(CommandSender sender, String[] args) {
        if (args.length == 2) {
            return ACTIONS;
        }
        String action = args.length >= 2 ? args[1].toLowerCase(Locale.ROOT) : "";
        boolean modifyAction = action.equals("add") || action.equals("set") || action.equals("remove");
        boolean knownAction = action.equals("view") || modifyAction;

        if (args.length == 3) {
            if (action.equals("view")) {
                List<String> out = new ArrayList<>(onlinePlayerNames());
                out.addAll(SLOT_SUGGESTIONS);
                return out;
            }
            if (modifyAction) {
                return List.of("1", "2", "3", "5", "10");
            }
        }
        if (args.length == 4) {
            if (action.equals("view")) {
                return SLOT_SUGGESTIONS;
            }
            if (modifyAction) {
                List<String> out = new ArrayList<>(onlinePlayerNames());
                out.addAll(SLOT_SUGGESTIONS);
                return out;
            }
        }
        if (args.length == 5 && modifyAction) {
            return SLOT_SUGGESTIONS;
        }
        if (!knownAction) return List.of();
        return List.of();
    }

    private static List<String> onlinePlayerNames() {
        return Bukkit.getOnlinePlayers().stream().map(Player::getName).toList();
    }

    private static void error(CommandSender sender, int code, String miniMessage) {
        CommandErrors.custom(sender, code, miniMessage);
    }
}
