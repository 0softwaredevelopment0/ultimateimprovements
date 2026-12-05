package com.ultimateimprovements.command.warp;

import com.ultimateimprovements.command.CommandErrors;
import com.ultimateimprovements.config.MessagesManager;
import com.ultimateimprovements.core.Main;
import com.ultimateimprovements.core.Permissions;
import com.ultimateimprovements.util.MessageUtil;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * /ui warp — named world warp points with MiniMessage names.
 *
 * <pre>
 * /ui warp create "&lt;name&gt;"
 * /ui warp delete &lt;name|all&gt; [own] [confirm]
 * /ui warp rename &lt;name&gt; "&lt;new name&gt;" [confirm]
 * /ui warp teleport &lt;name&gt; [confirm]
 * /ui warp info &lt;name&gt;
 * /ui warp list
 * </pre>
 *
 * Names are stored as raw MiniMessage and rendered on output. Command targets
 * are matched by their plain key (tags stripped), so {@code "<white>home"} and
 * {@code home} address the same warp. A trailing {@code confirm} token confirms
 * a pending dangerous action.
 */
public final class WarpCommand {

    private static final Map<UUID, Pending> PENDING = new ConcurrentHashMap<>();

    private record Pending(String action, String key, String newName, long expiresAt) {}

    private WarpCommand() {}

    // ============================================================
    // DISPATCH
    // ============================================================
    public static boolean dispatch(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            CommandErrors.playerOnly(sender);
            return true;
        }

        if (!Main.getInstance().getConfig().getBoolean("warp.enabled", true)) {
            send(player, message("disabled", "<red>❌ The warp system is disabled on this server.</red>"));
            return true;
        }

        if (args.length < 2) {
            sendUsage(player);
            return true;
        }

        return switch (args[1].toLowerCase(Locale.ROOT)) {
            case "create" -> executeCreate(player, args);
            case "delete" -> executeDelete(player, args);
            case "rename" -> executeRename(player, args);
            case "teleport", "tp" -> executeTeleport(player, args);
            case "info" -> executeInfo(player, args);
            case "list" -> executeList(player);
            default -> false;
        };
    }

    /** Clears pending confirmations and the safety cache (called on reload). */
    public static void reset() {
        PENDING.clear();
        WarpSafety.clear();
    }

    // ============================================================
    // CREATE
    // ============================================================
    private static boolean executeCreate(Player player, String[] args) {
        if (args.length < 3) {
            send(player, message("usage_create",
                    "<red>❌ Usage: </red><white>/ui warp create \"<name>\"</white>"));
            return true;
        }

        boolean confirm = hasTrailingConfirm(args, 2);
        String rawName = validateName(player, nameArg(args, 2));
        if (rawName == null) return true;
        String key = WarpNames.key(rawName);
        WarpDatabase.Warp existing = WarpDatabase.get(key);

        if (existing == null || existing.ownedBy(player.getUniqueId())) {
            if (!player.hasPermission(Permissions.CMD_WARP_CREATE)) {
                CommandErrors.noPermission(player, Permissions.CMD_WARP_CREATE);
                return true;
            }
            boolean updated = existing != null;
            if (saveWarp(player, key, rawName)) {
                WarpSafety.invalidate(key);
                send(player, message(updated ? "create_updated" : "create_success",
                                updated
                                        ? "<green>✔</green> <white>Warp</white> %name% <white>updated at your location.</white>"
                                        : "<green>✔</green> <white>Warp</white> %name% <white>created at your location.</white>")
                        .replace("%name%", rawName)
                        .replace("%world%", player.getWorld().getName())
                        .replace("%coords%", coords(player.getLocation())));
            } else {
                send(player, message("database_error", "<red>❌ Database error while saving the warp!</red>"));
            }
            return true;
        }

        if (!player.hasPermission(Permissions.CMD_WARP_CREATE_OTHER)) {
            CommandErrors.noPermission(player, Permissions.CMD_WARP_CREATE_OTHER);
            return true;
        }

        String command = "/ui warp create " + WarpNames.quoteForCommand(key) + " confirm";
        if (!confirm) {
            PENDING.put(player.getUniqueId(), pending("create", key, null));
            send(player, message("info_header", "<gold>═══════════════════════════════════</gold>"));
            send(player, message("create_override_title",
                            "<gold>⚠</gold> <white>Warp</white> %name% <white>already belongs to</white> <yellow>%owner%</yellow><white>.</white>")
                    .replace("%name%", existing.name())
                    .replace("%owner%", ownerName(existing)));
            send(player, message("create_override_info",
                            "<gray>Current location:</gray> <white>%world% (%coords%)</white>")
                    .replace("%world%", existing.world())
                    .replace("%coords%", coords(existing)));
            send(player, message("create_override_hint",
                            "<gray>Run </gray><white>%command%</white><gray> within %seconds%s to override it.</gray>")
                    .replace("%command%", command)
                    .replace("%seconds%", String.valueOf(confirmTimeoutSeconds())));
            send(player, message("info_header", "<gold>═══════════════════════════════════</gold>"));
            return true;
        }

        if (!consumePending(player, "create", key)) return true;
        if (saveWarp(player, key, rawName)) {
            WarpSafety.invalidate(key);
            send(player, message("create_override_success",
                            "<green>✔</green> <white>Warp</white> %name% <white>was overridden from</white> <yellow>%owner%</yellow><white>.</white>")
                    .replace("%name%", rawName)
                    .replace("%owner%", ownerName(existing)));
        } else {
            send(player, message("database_error", "<red>❌ Database error while saving the warp!</red>"));
        }
        return true;
    }

    private static boolean saveWarp(Player player, String key, String rawName) {
        Location loc = player.getLocation();
        return WarpDatabase.save(new WarpDatabase.Warp(
                key,
                rawName,
                player.getUniqueId().toString(),
                player.getName(),
                loc.getWorld().getName(),
                loc.getX(), loc.getY(), loc.getZ(),
                loc.getYaw(), loc.getPitch()
        ));
    }

    // ============================================================
    // DELETE
    // ============================================================
    private static boolean executeDelete(Player player, String[] args) {
        if (args.length < 3) {
            send(player, message("usage_delete",
                    "<red>❌ Usage: </red><white>/ui warp delete <name|all> [confirm]</white>"));
            return true;
        }

        // Unquoted `all` is the mass-delete target; a warp literally named
        // "all" can still be addressed as "all" in quotes.
        if (args[2].equalsIgnoreCase("all")) {
            return executeDeleteAll(player, args);
        }

        String rawName = nameArg(args, 2);
        if (rawName.isBlank()) {
            send(player, message("usage_delete",
                    "<red>❌ Usage: </red><white>/ui warp delete <name|all> [confirm]</white>"));
            return true;
        }

        String key = WarpNames.key(rawName);
        WarpDatabase.Warp warp = WarpDatabase.get(key);
        if (warp == null) {
            sendNotFound(player, key);
            return true;
        }

        boolean own = warp.ownedBy(player.getUniqueId());
        if (own) {
            if (!player.hasPermission(Permissions.CMD_WARP_DELETE)) {
                CommandErrors.noPermission(player, Permissions.CMD_WARP_DELETE);
                return true;
            }
            deleteNow(player, warp);
            return true;
        }

        if (!player.hasPermission(Permissions.CMD_WARP_DELETE_OTHER)) {
            CommandErrors.noPermission(player, Permissions.CMD_WARP_DELETE_OTHER);
            return true;
        }

        String command = "/ui warp delete " + WarpNames.quoteForCommand(key) + " confirm";
        if (!hasTrailingConfirm(args, 2)) {
            PENDING.put(player.getUniqueId(), pending("delete", key, null));
            send(player, message("info_header", "<gold>═══════════════════════════════════</gold>"));
            send(player, message("delete_confirm_title",
                            "<gold>⚠</gold> <white>Warp</white> %name% <white>belongs to</white> <yellow>%owner%</yellow><white>.</white>")
                    .replace("%name%", warp.name())
                    .replace("%owner%", ownerName(warp)));
            send(player, message("delete_confirm_hint",
                            "<gray>Run </gray><white>%command%</white><gray> within %seconds%s to delete it.</gray>")
                    .replace("%command%", command)
                    .replace("%seconds%", String.valueOf(confirmTimeoutSeconds())));
            send(player, message("info_header", "<gold>═══════════════════════════════════</gold>"));
            return true;
        }

        if (!consumePending(player, "delete", key)) return true;
        deleteNow(player, warp);
        return true;
    }

    private static void deleteNow(Player player, WarpDatabase.Warp warp) {
        boolean own = warp.ownedBy(player.getUniqueId());
        if (WarpDatabase.delete(warp.key())) {
            WarpSafety.invalidate(warp.key());
            if (own) {
                send(player, message("delete_success",
                                "<green>✔</green> <white>Warp</white> %name% <white>deleted.</white>")
                        .replace("%name%", warp.name()));
            } else {
                send(player, message("delete_other_success",
                                "<green>✔</green> <white>Warp</white> %name% <white>of</white> <yellow>%owner%</yellow> <white>deleted.</white>")
                        .replace("%name%", warp.name())
                        .replace("%owner%", ownerName(warp)));
            }
        } else {
            send(player, message("database_error", "<red>❌ Database error while deleting the warp!</red>"));
        }
    }

    private static boolean executeDeleteAll(Player player, String[] args) {
        boolean ownOnly = false;
        boolean confirm = false;
        for (int i = 3; i < args.length; i++) {
            String flag = args[i].toLowerCase(Locale.ROOT);
            if (flag.equals("own")) {
                ownOnly = true;
            } else if (flag.equals("confirm")) {
                confirm = true;
            } else {
                send(player, message("usage_delete_all",
                        "<red>❌ Usage: </red><white>/ui warp delete all [own] [confirm]</white>"));
                return true;
            }
        }

        boolean canAll = player.hasPermission(Permissions.CMD_WARP_DELETE_ALL);
        boolean canOwn = player.hasPermission(Permissions.CMD_WARP_DELETE);

        if (!confirm) {
            int total = WarpDatabase.countAll();
            int own = WarpDatabase.countOwned(player.getUniqueId());
            if (total == 0) {
                send(player, message("delete_all_empty", "<yellow>ℹ</yellow> <white>There are no warps to delete.</white>"));
                return true;
            }
            if (!canAll && !canOwn) {
                CommandErrors.noPermission(player, Permissions.CMD_WARP_DELETE_ALL);
                return true;
            }

            PENDING.put(player.getUniqueId(), pending("delete_all", null, null));
            send(player, message("info_header", "<gold>═══════════════════════════════════</gold>"));
            send(player, message("delete_all_title", "<gold>⚠</gold> <white>Delete warps</white>"));
            send(player, message("delete_all_counts",
                            "<gray>Server total:</gray> <white>%total%</white> <gray>| yours:</gray> <white>%own%</white>")
                    .replace("%total%", String.valueOf(total))
                    .replace("%own%", String.valueOf(own)));
            if (!canAll) {
                send(player, message("delete_all_warn_limited",
                        "<red>You don't have permission to delete other players' warps — only your own warps can be deleted.</red>"));
            }
            if (canAll) {
                send(player, message("delete_all_option_server",
                                "<gray>• </gray><white>%command%</white> <gray>— delete every warp on the server.</gray>")
                        .replace("%command%", "/ui warp delete all confirm"));
            }
            if (canOwn) {
                send(player, message("delete_all_option_own",
                                "<gray>• </gray><white>%command%</white> <gray>— delete only your warps.</gray>")
                        .replace("%command%", "/ui warp delete all own confirm"));
            }
            send(player, message("delete_all_hint",
                            "<gray>Confirm within %seconds%s.</gray>")
                    .replace("%seconds%", String.valueOf(confirmTimeoutSeconds())));
            send(player, message("info_header", "<gold>═══════════════════════════════════</gold>"));
            return true;
        }

        if (!consumePending(player, "delete_all", null)) return true;

        if (ownOnly) {
            if (!canOwn) {
                CommandErrors.noPermission(player, Permissions.CMD_WARP_DELETE);
                return true;
            }
            int deleted = WarpDatabase.deleteAllOwned(player.getUniqueId());
            if (deleted < 0) {
                send(player, message("database_error", "<red>❌ Database error while deleting the warps!</red>"));
            } else {
                WarpSafety.clear();
                send(player, message("delete_all_own_success",
                                "<green>✔</green> <white>Deleted</white> <yellow>%count%</yellow> <white>of your warps.</white>")
                        .replace("%count%", String.valueOf(deleted)));
            }
            return true;
        }

        if (!canAll) {
            CommandErrors.noPermission(player, Permissions.CMD_WARP_DELETE_ALL);
            return true;
        }
        int deleted = WarpDatabase.deleteAll();
        if (deleted < 0) {
            send(player, message("database_error", "<red>❌ Database error while deleting the warps!</red>"));
        } else {
            WarpSafety.clear();
            send(player, message("delete_all_success",
                            "<green>✔</green> <white>Deleted</white> <yellow>%count%</yellow> <white>warps from the server.</white>")
                    .replace("%count%", String.valueOf(deleted)));
        }
        return true;
    }

    // ============================================================
    // RENAME
    // ============================================================
    private static boolean executeRename(Player player, String[] args) {
        if (args.length < 4) {
            send(player, message("usage_rename",
                    "<red>❌ Usage: </red><white>/ui warp rename <name> \"<new name>\"</white>"));
            return true;
        }

        String oldRaw = WarpNames.unquote(args[2]);
        String oldKey = WarpNames.key(oldRaw);
        WarpDatabase.Warp warp = WarpDatabase.get(oldKey);
        if (warp == null) {
            sendNotFound(player, oldKey);
            return true;
        }

        String newName = validateName(player, nameArg(args, 3));
        if (newName == null) return true;
        String newKey = WarpNames.key(newName);

        boolean own = warp.ownedBy(player.getUniqueId());
        String permission = own ? Permissions.CMD_WARP_RENAME : Permissions.CMD_WARP_RENAME_OTHER;
        if (!player.hasPermission(permission)) {
            CommandErrors.noPermission(player, permission);
            return true;
        }

        if (!newKey.equals(oldKey) && WarpDatabase.exists(newKey)) {
            send(player, message("rename_taken",
                            "<red>❌ A warp named</red> <white>%name%</white> <red>already exists.</red>")
                    .replace("%name%", newName));
            return true;
        }

        if (!own && !hasTrailingConfirm(args, 3)) {
            String command = "/ui warp rename " + WarpNames.quoteForCommand(oldKey)
                    + " " + WarpNames.quoteForCommand(newName) + " confirm";
            PENDING.put(player.getUniqueId(), pending("rename", oldKey, newName));
            send(player, message("info_header", "<gold>═══════════════════════════════════</gold>"));
            send(player, message("rename_confirm_title",
                            "<gold>⚠</gold> <white>Warp</white> %name% <white>belongs to</white> <yellow>%owner%</yellow><white>.</white>")
                    .replace("%name%", warp.name())
                    .replace("%owner%", ownerName(warp)));
            send(player, message("rename_confirm_hint",
                            "<gray>Run </gray><white>%command%</white><gray> within %seconds%s to rename it to</gray> %new%<gray>.</gray>")
                    .replace("%command%", command)
                    .replace("%seconds%", String.valueOf(confirmTimeoutSeconds()))
                    .replace("%new%", newName));
            send(player, message("info_header", "<gold>═══════════════════════════════════</gold>"));
            return true;
        }

        if (!own) {
            Pending pending = PENDING.get(player.getUniqueId());
            if (!validPending(pending, "rename", oldKey)) {
                send(player, message("confirm_expired",
                        "<red>⌛ Confirmation expired or no pending action. Run the command again.</red>"));
                return true;
            }
            newName = pending.newName();
            newKey = WarpNames.key(newName);
            if (!newKey.equals(oldKey) && WarpDatabase.exists(newKey)) {
                PENDING.remove(player.getUniqueId());
                send(player, message("rename_taken",
                                "<red>❌ A warp named</red> <white>%name%</white> <red>already exists.</red>")
                        .replace("%name%", newName));
                return true;
            }
            PENDING.remove(player.getUniqueId());
        }

        if (WarpDatabase.rename(oldKey, newName)) {
            WarpSafety.invalidate(oldKey);
            WarpSafety.invalidate(WarpNames.key(newName));
            String template = own
                    ? message("rename_success",
                            "<green>✔</green> <white>Warp</white> %old% <white>renamed to</white> %new%<white>.</white>")
                    : message("rename_other_success",
                            "<green>✔</green> <white>Warp</white> %old% <white>of</white> <yellow>%owner%</yellow> <white>renamed to</white> %new%<white>.</white>");
            send(player, template
                    .replace("%old%", warp.name())
                    .replace("%new%", newName)
                    .replace("%owner%", ownerName(warp)));
        } else {
            send(player, message("database_error", "<red>❌ Database error while renaming the warp!</red>"));
        }
        return true;
    }

    // ============================================================
    // TELEPORT
    // ============================================================
    private static boolean executeTeleport(Player player, String[] args) {
        if (args.length < 3) {
            send(player, message("usage_teleport",
                    "<red>❌ Usage: </red><white>/ui warp teleport <name></white>"));
            return true;
        }

        String key = WarpNames.key(nameArg(args, 2));
        WarpDatabase.Warp warp = WarpDatabase.get(key);
        if (warp == null) {
            sendNotFound(player, key);
            return true;
        }

        boolean own = warp.ownedBy(player.getUniqueId());
        String permission = own ? Permissions.CMD_WARP_TELEPORT : Permissions.CMD_WARP_TELEPORT_OTHER;
        if (!player.hasPermission(permission)) {
            CommandErrors.noPermission(player, permission);
            return true;
        }

        if (isLegitMode()) {
            showInfo(player, warp);
            send(player, message("teleport_legit_hint",
                    "<yellow>⚠</yellow> <gray>The warp system is in </gray><yellow>legit</yellow> <gray>mode — no teleport. Travel manually.</gray>"));
            return true;
        }

        World world = Bukkit.getWorld(warp.world());
        if (world == null) {
            sendWorldNotFound(player, warp, key);
            return true;
        }

        WarpSafety.Result safety = WarpSafety.check(warp);
        if (!safety.safe()) {
            String command = "/ui warp teleport " + WarpNames.quoteForCommand(key) + " confirm";
            if (!hasTrailingConfirm(args, 2)) {
                PENDING.put(player.getUniqueId(), pending("teleport", key, null));
                send(player, message("info_header", "<gold>═══════════════════════════════════</gold>"));
                send(player, message("teleport_unsafe_title",
                                "<gold>⚠</gold> <white>Warp</white> %name% <white>is marked unsafe:</white>")
                        .replace("%name%", warp.name()));
                for (String reason : safety.reasons()) {
                    send(player, message("teleport_unsafe_reason", "  <gray>•</gray> %reason%")
                            .replace("%reason%", reason));
                }
                send(player, message("teleport_unsafe_hint",
                                "<gray>Run </gray><white>%command%</white><gray> within %seconds%s to teleport anyway.</gray>")
                        .replace("%command%", command)
                        .replace("%seconds%", String.valueOf(confirmTimeoutSeconds())));
                send(player, message("info_header", "<gold>═══════════════════════════════════</gold>"));
                return true;
            }
            if (!consumePending(player, "teleport", key)) return true;
        }

        teleport(player, warp, world);
        return true;
    }

    private static void teleport(Player player, WarpDatabase.Warp warp, World world) {
        Location target = new Location(world, warp.x(), warp.y(), warp.z(), warp.yaw(), warp.pitch());
        player.teleport(target);
        send(player, message("teleport_success",
                        "<green>✔</green> <white>Teleported to warp</white> %name%<white>.</white>")
                .replace("%name%", warp.name()));
    }

    // ============================================================
    // INFO / LIST
    // ============================================================
    private static boolean executeInfo(Player player, String[] args) {
        if (args.length < 3) {
            send(player, message("usage_info",
                    "<red>❌ Usage: </red><white>/ui warp info <name></white>"));
            return true;
        }
        String key = WarpNames.key(nameArg(args, 2));
        WarpDatabase.Warp warp = WarpDatabase.get(key);
        if (warp == null) {
            sendNotFound(player, key);
            return true;
        }
        boolean own = warp.ownedBy(player.getUniqueId());
        String permission = own ? Permissions.CMD_WARP_INFO : Permissions.CMD_WARP_INFO_OTHER;
        if (!player.hasPermission(permission)) {
            CommandErrors.noPermission(player, permission);
            return true;
        }
        showInfo(player, warp);
        return true;
    }

    private static void showInfo(Player player, WarpDatabase.Warp warp) {
        send(player, message("info_header", "<gold>═══════════════════════════════════</gold>"));
        send(player, message("info_name",
                        "<gold>  ✦ </gold><white>Warp: </white>%name%")
                .replace("%name%", warp.name()));
        send(player, message("info_owner",
                        "<gray>Owner:</gray> <white>%owner%</white>")
                .replace("%owner%", ownerName(warp)));
        send(player, message("info_world",
                        "<gray>World:</gray> <white>%world%</white>")
                .replace("%world%", warp.world()));
        send(player, message("info_coords",
                        "<gray>Coordinates:</gray> <white>%x% / %y% / %z%</white>")
                .replace("%x%", coord(warp.x()))
                .replace("%y%", coord(warp.y()))
                .replace("%z%", coord(warp.z())));
        WarpSafety.Result safety = WarpSafety.check(warp);
        if (safety.safe()) {
            send(player, message("info_safe", "<green>✔ Safe</green>"));
        } else {
            send(player, message("info_unsafe",
                            "<red>✖ Not safe</red> <gray>(%reasons%)</gray>")
                    .replace("%reasons%", String.join(message("safety_separator",
                            "<gray>, </gray>"), safety.reasons())));
        }
        send(player, message("info_header", "<gold>═══════════════════════════════════</gold>"));
    }

    private static boolean executeList(Player player) {
        boolean canOwn = player.hasPermission(Permissions.CMD_WARP_LIST);
        boolean canOther = player.hasPermission(Permissions.CMD_WARP_LIST_OTHER);
        if (!canOwn && !canOther) {
            CommandErrors.noPermission(player, Permissions.CMD_WARP_LIST);
            return true;
        }

        List<WarpDatabase.Warp> visible = new ArrayList<>();
        for (WarpDatabase.Warp warp : WarpDatabase.listAll()) {
            boolean own = warp.ownedBy(player.getUniqueId());
            if ((own && canOwn) || (!own && canOther)) visible.add(warp);
        }

        if (visible.isEmpty()) {
            send(player, message("list_empty", "<yellow>ℹ</yellow> <white>No warps to show.</white>"));
            return true;
        }

        String owned = message("list_owned", "<green>O</green>");
        String other = message("list_not_owned", "<red>X</red>");
        send(player, message("info_header", "<gold>═══════════════════════════════════</gold>"));
        send(player, message("list_title",
                        "<gold>  ✦ </gold><white>Warps </white><gray>(%count%)</gray>")
                .replace("%count%", String.valueOf(visible.size())));
        send(player, message("info_header", "<gold>═══════════════════════════════════</gold>"));
        for (WarpDatabase.Warp warp : visible) {
            send(player, message("list_entry",
                            "%marker% <white>%name%</white> <gray>—</gray> <white>%world%</white> <gray>(</gray><white>%x%</white><gray>, </gray><white>%y%</white><gray>, </gray><white>%z%</white><gray>)</gray>")
                    .replace("%marker%", warp.ownedBy(player.getUniqueId()) ? owned : other)
                    .replace("%name%", warp.name())
                    .replace("%world%", warp.world())
                    .replace("%x%", coord(warp.x()))
                    .replace("%y%", coord(warp.y()))
                    .replace("%z%", coord(warp.z())));
        }
        send(player, message("info_header", "<gold>═══════════════════════════════════</gold>"));
        return true;
    }

    // ============================================================
    // TAB COMPLETE
    // ============================================================
    public static List<String> tabComplete(CommandSender sender, String[] args) {
        if (args.length == 2) {
            return filter(List.of("create", "delete", "rename", "teleport", "info", "list"), args[1]);
        }
        if (args.length < 3) return List.of();

        String sub = args[1].toLowerCase(Locale.ROOT);
        if (args.length == 3) {
            List<String> names = warpKeys();
            if (sub.equals("delete")) names.add("all");
            return filter(names, args[2]);
        }

        if (sub.equals("delete") && args[2].equalsIgnoreCase("all")) {
            List<String> flags = new ArrayList<>();
            flags.add("own");
            flags.add("confirm");
            return filter(flags, args[args.length - 1]);
        }
        return List.of();
    }

    private static List<String> warpKeys() {
        List<String> keys = new ArrayList<>();
        for (WarpDatabase.Warp warp : WarpDatabase.listAll()) keys.add(warp.key());
        return keys;
    }

    private static List<String> filter(List<String> values, String prefix) {
        String lower = prefix == null ? "" : prefix.toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (String value : values) {
            if (value.toLowerCase(Locale.ROOT).startsWith(lower)) out.add(value);
        }
        return out;
    }

    // ============================================================
    // HELPERS
    // ============================================================
    private static boolean isLegitMode() {
        String mode = Main.getInstance().getConfig().getString("warp.mode", "legit");
        return mode == null || !mode.equalsIgnoreCase("standard");
    }

    private static String validateName(Player player, String input) {
        String raw = WarpNames.unquote(input);
        String plain = WarpNames.plain(raw).trim();
        int min = Main.getInstance().getConfig().getInt("warp.name_min_length", 1);
        int max = Main.getInstance().getConfig().getInt("warp.name_max_length", 32);
        if (plain.isEmpty()) {
            send(player, message("name_empty", "<red>❌ Warp name cannot be empty!</red>"));
            return null;
        }
        if (plain.length() < min || plain.length() > max) {
            send(player, message("name_length_error",
                            "<red>❌ Warp name must be between %min% and %max% characters!</red>")
                    .replace("%min%", String.valueOf(min))
                    .replace("%max%", String.valueOf(max)));
            send(player, message("name_current_length",
                            "<gray> Current length: </gray><white>%length%</white><gray> characters.</gray>")
                    .replace("%length%", String.valueOf(plain.length())));
            return null;
        }
        return raw;
    }

    private static String nameArg(String[] args, int from) {
        int end = args.length;
        if (end > from && args[end - 1].equalsIgnoreCase("confirm")) end--;
        if (end <= from) return "";
        return WarpNames.unquote(String.join(" ", java.util.Arrays.copyOfRange(args, from, end)));
    }

    private static boolean hasTrailingConfirm(String[] args, int from) {
        return args.length > from && args[args.length - 1].equalsIgnoreCase("confirm");
    }

    private static Pending pending(String action, String key, String newName) {
        return new Pending(action, key, newName,
                System.currentTimeMillis() + confirmTimeoutSeconds() * 1000L);
    }

    private static boolean consumePending(Player player, String action, String key) {
        Pending pending = PENDING.remove(player.getUniqueId());
        if (validPending(pending, action, key)) return true;
        send(player, message("confirm_expired",
                "<red>⌛ Confirmation expired or no pending action. Run the command again.</red>"));
        return false;
    }

    private static boolean validPending(Pending pending, String action, String key) {
        if (pending == null || pending.expiresAt() < System.currentTimeMillis()) return false;
        if (!pending.action().equals(action)) return false;
        return key == null || key.equals(pending.key());
    }

    private static int confirmTimeoutSeconds() {
        return Math.max(1, Main.getInstance().getConfig().getInt("warp.confirm_timeout_seconds", 30));
    }

    private static String ownerName(WarpDatabase.Warp warp) {
        return warp.ownerName() == null || warp.ownerName().isBlank()
                ? warp.ownerUuid() : warp.ownerName();
    }

    private static String coord(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    private static String coords(Location loc) {
        return coord(loc.getX()) + " / " + coord(loc.getY()) + " / " + coord(loc.getZ());
    }

    private static String coords(WarpDatabase.Warp warp) {
        return coord(warp.x()) + " / " + coord(warp.y()) + " / " + coord(warp.z());
    }

    private static void sendNotFound(Player player, String key) {
        send(player, message("not_found",
                        "<yellow>ℹ</yellow> <white>Warp</white> <white>%name%</white> <white>not found.</white>")
                .replace("%name%", key));
    }

    private static void sendWorldNotFound(Player player, WarpDatabase.Warp warp, String key) {
        send(player, message("world_not_found",
                        "<red>❌ World</red> <yellow>%world%</yellow> <red>of warp</red> <white>%name%</white> <red>is not loaded!</red>")
                .replace("%world%", warp.world())
                .replace("%name%", key));
    }

    private static void sendUsage(Player player) {
        send(player, message("usage",
                "<red>❌ Usage: </red><white>/ui warp <create|delete|rename|teleport|info|list></white>"));
        send(player, message("usage_create",
                "<red>❌ Usage: </red><white>/ui warp create \"<name>\"</white>"));
        send(player, message("usage_delete",
                "<red>❌ Usage: </red><white>/ui warp delete <name|all> [confirm]</white>"));
        send(player, message("usage_rename",
                "<red>❌ Usage: </red><white>/ui warp rename <name> \"<new name>\"</white>"));
        send(player, message("usage_teleport",
                "<red>❌ Usage: </red><white>/ui warp teleport <name></white>"));
        send(player, message("usage_info",
                "<red>❌ Usage: </red><white>/ui warp info <name></white>"));
    }

    private static String message(String key, String def) {
        return MessagesManager.getString("warp." + key, def);
    }

    private static void send(Player player, String text) {
        player.sendMessage(MessageUtil.parse(text, player));
    }
}
