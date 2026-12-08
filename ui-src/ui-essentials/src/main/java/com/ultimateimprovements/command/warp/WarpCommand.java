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
        if (!Main.getInstance().getConfig().getBoolean("warp.enabled", true)) {
            send(sender, message("disabled", "<red>❌ The warp system is disabled on this server.</red>"));
            return true;
        }

        if (args.length < 2) {
            sendUsage(sender);
            return true;
        }

        Player player = sender instanceof Player p ? p : null;
        return switch (args[1].toLowerCase(Locale.ROOT)) {
            case "create" -> player != null
                    ? executeCreate(player, args)
                    : executeCreateConsole(sender, args);
            case "delete" -> executeDelete(sender, args);
            case "rename" -> executeRename(sender, args);
            case "teleport", "tp" -> executeTeleport(sender, args);
            case "info" -> executeInfo(sender, args);
            case "list" -> executeList(sender);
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

    /**
     * Console form of create: {@code /ui warp create "<name>" <world> <x> <y> <z> [confirm]}.
     * The warp is owned by "console" so it is managed with the {@code .other} nodes.
     */
    private static boolean executeCreateConsole(CommandSender sender, String[] args) {
        boolean confirm = args.length > 2 && args[args.length - 1].equalsIgnoreCase("confirm");
        int end = confirm ? args.length - 1 : args.length;
        if (end < 7) {
            send(sender, message("usage_create_console",
                    "<red>❌ Console usage: </red><white>/ui warp create \"<name>\" <world> <x> <y> <z> [confirm]</white>"));
            return true;
        }

        String rawName = validateName(sender, WarpNames.unquote(args[2]));
        if (rawName == null) return true;
        String key = WarpNames.key(rawName);

        World world = Bukkit.getWorld(args[3]);
        if (world == null) {
            send(sender, message("world_not_found_create",
                            "<red>❌ World</red> <yellow>%world%</yellow> <red>not found or not loaded!</red>")
                    .replace("%world%", args[3]));
            return true;
        }

        double x, y, z;
        try {
            x = Double.parseDouble(args[4]);
            y = Double.parseDouble(args[5]);
            z = Double.parseDouble(args[6]);
        } catch (NumberFormatException e) {
            send(sender, message("usage_create_console",
                    "<red>❌ Console usage: </red><white>/ui warp create \"<name>\" <world> <x> <y> <z> [confirm]</white>"));
            return true;
        }

        WarpDatabase.Warp existing = WarpDatabase.get(key);
        if (existing == null) {
            if (!sender.hasPermission(Permissions.CMD_WARP_CREATE)) {
                CommandErrors.noPermission(sender, Permissions.CMD_WARP_CREATE);
                return true;
            }
        } else if (!sender.hasPermission(Permissions.CMD_WARP_CREATE_OTHER)) {
            CommandErrors.noPermission(sender, Permissions.CMD_WARP_CREATE_OTHER);
            return true;
        }

        if (existing != null && !confirm) {
            String command = "/ui warp create " + WarpNames.quoteForCommand(key)
                    + " " + world.getName() + " " + x + " " + y + " " + z + " confirm";
            send(sender, message("info_header", "<gold>═══════════════════════════════════</gold>"));
            send(sender, message("create_override_title",
                            "<gold>⚠</gold> <white>Warp</white> %name% <white>already belongs to</white> <yellow>%owner%</yellow><white>.</white>")
                    .replace("%name%", existing.name())
                    .replace("%owner%", ownerName(existing)));
            send(sender, message("create_override_hint",
                            "<gray>Run </gray><white>%command%</white><gray> within %seconds%s to override it.</gray>")
                    .replace("%command%", command)
                    .replace("%seconds%", String.valueOf(confirmTimeoutSeconds())));
            send(sender, message("info_header", "<gold>═══════════════════════════════════</gold>"));
            return true;
        }

        boolean saved = WarpDatabase.save(new WarpDatabase.Warp(
                key, rawName, "console", "Console", world.getName(),
                x, y, z, 0f, 0f));
        if (saved) {
            WarpSafety.invalidate(key);
            send(sender, message(existing != null ? "create_override_success" : "create_success",
                            existing != null
                                    ? "<green>✔</green> <white>Warp</white> %name% <white>was overridden (previous owner:</white> <yellow>%owner%</yellow><white>).</white>"
                                    : "<green>✔</green> <white>Warp</white> %name% <white>created at the given coordinates.</white>")
                    .replace("%name%", rawName)
                    .replace("%owner%", existing != null ? ownerName(existing) : "Console"));
        } else {
            send(sender, message("database_error", "<red>❌ Database error while saving the warp!</red>"));
        }
        return true;
    }

    // ============================================================
    // DELETE
    // ============================================================
    private static boolean executeDelete(CommandSender sender, String[] args) {
        if (args.length < 3) {
            send(sender, message("usage_delete",
                    "<red>❌ Usage: </red><white>/ui warp delete <name|all> [confirm]</white>"));
            return true;
        }

        // Unquoted `all` is the mass-delete target; a warp literally named
        // "all" can still be addressed as "all" in quotes.
        if (args[2].equalsIgnoreCase("all")) {
            return executeDeleteAll(sender, args);
        }

        String rawName = nameArg(args, 2);
        if (rawName.isBlank()) {
            send(sender, message("usage_delete",
                    "<red>❌ Usage: </red><white>/ui warp delete <name|all> [confirm]</white>"));
            return true;
        }

        String key = WarpNames.key(rawName);
        WarpDatabase.Warp warp = WarpDatabase.get(key);
        if (warp == null) {
            sendNotFound(sender, key);
            return true;
        }

        Player player = sender instanceof Player p ? p : null;
        boolean own = player != null && warp.ownedBy(player.getUniqueId());
        if (own) {
            if (!sender.hasPermission(Permissions.CMD_WARP_DELETE)) {
                CommandErrors.noPermission(sender, Permissions.CMD_WARP_DELETE);
                return true;
            }
            deleteNow(sender, warp);
            return true;
        }

        if (!sender.hasPermission(Permissions.CMD_WARP_DELETE_OTHER)) {
            CommandErrors.noPermission(sender, Permissions.CMD_WARP_DELETE_OTHER);
            return true;
        }

        // Console/RCON is trusted and has no pending map: it deletes directly.
        if (player == null) {
            deleteNow(sender, warp);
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
        deleteNow(sender, warp);
        return true;
    }

    private static void deleteNow(CommandSender sender, WarpDatabase.Warp warp) {
        boolean own = sender instanceof Player player && warp.ownedBy(player.getUniqueId());
        if (WarpDatabase.delete(warp.key())) {
            WarpSafety.invalidate(warp.key());
            if (own) {
                send(sender, message("delete_success",
                                "<green>✔</green> <white>Warp</white> %name% <white>deleted.</white>")
                        .replace("%name%", warp.name()));
            } else {
                send(sender, message("delete_other_success",
                                "<green>✔</green> <white>Warp</white> %name% <white>of</white> <yellow>%owner%</yellow> <white>deleted.</white>")
                        .replace("%name%", warp.name())
                        .replace("%owner%", ownerName(warp)));
            }
        } else {
            send(sender, message("database_error", "<red>❌ Database error while deleting the warp!</red>"));
        }
    }

    private static boolean executeDeleteAll(CommandSender sender, String[] args) {
        Player player = sender instanceof Player p ? p : null;
        boolean ownOnly = false;
        boolean confirm = false;
        for (int i = 3; i < args.length; i++) {
            String flag = args[i].toLowerCase(Locale.ROOT);
            if (flag.equals("own")) {
                ownOnly = true;
            } else if (flag.equals("confirm")) {
                confirm = true;
            } else {
                send(sender, message("usage_delete_all",
                        "<red>❌ Usage: </red><white>/ui warp delete all [own] [confirm]</white>"));
                return true;
            }
        }

        boolean canAll = sender.hasPermission(Permissions.CMD_WARP_DELETE_ALL);
        boolean canOwn = player != null && sender.hasPermission(Permissions.CMD_WARP_DELETE);

        if (!confirm) {
            int total = WarpDatabase.countAll();
            int own = player != null ? WarpDatabase.countOwned(player.getUniqueId()) : 0;
            if (total == 0) {
                send(sender, message("delete_all_empty", "<yellow>ℹ</yellow> <white>There are no warps to delete.</white>"));
                return true;
            }
            if (!canAll && !canOwn) {
                CommandErrors.noPermission(sender, Permissions.CMD_WARP_DELETE_ALL);
                return true;
            }

            if (player != null) {
                PENDING.put(player.getUniqueId(), pending("delete_all", null, null));
            }
            send(sender, message("info_header", "<gold>═══════════════════════════════════</gold>"));
            send(sender, message("delete_all_title", "<gold>⚠</gold> <white>Delete warps</white>"));
            send(sender, message("delete_all_counts",
                            "<gray>Server total:</gray> <white>%total%</white> <gray>| yours:</gray> <white>%own%</white>")
                    .replace("%total%", String.valueOf(total))
                    .replace("%own%", String.valueOf(own)));
            if (!canAll) {
                send(sender, message("delete_all_warn_limited",
                        "<red>You don't have permission to delete other players' warps — only your own warps can be deleted.</red>"));
            }
            if (canAll) {
                send(sender, message("delete_all_option_server",
                                "<gray>• </gray><white>%command%</white> <gray>— delete every warp on the server.</gray>")
                        .replace("%command%", "/ui warp delete all confirm"));
            }
            if (canOwn) {
                send(sender, message("delete_all_option_own",
                                "<gray>• </gray><white>%command%</white> <gray>— delete only your warps.</gray>")
                        .replace("%command%", "/ui warp delete all own confirm"));
            }
            send(sender, message("delete_all_hint",
                            "<gray>Confirm within %seconds%s.</gray>")
                    .replace("%seconds%", String.valueOf(confirmTimeoutSeconds())));
            send(sender, message("info_header", "<gold>═══════════════════════════════════</gold>"));
            return true;
        }

        // Console/RCON has no pending map: the typed `confirm` flag is enough.
        if (player != null && !consumePending(player, "delete_all", null)) return true;

        if (ownOnly) {
            if (!canOwn) {
                CommandErrors.noPermission(sender, Permissions.CMD_WARP_DELETE);
                return true;
            }
            int deleted = WarpDatabase.deleteAllOwned(player.getUniqueId());
            if (deleted < 0) {
                send(sender, message("database_error", "<red>❌ Database error while deleting the warps!</red>"));
            } else {
                WarpSafety.clear();
                send(sender, message("delete_all_own_success",
                                "<green>✔</green> <white>Deleted</white> <yellow>%count%</yellow> <white>of your warps.</white>")
                        .replace("%count%", String.valueOf(deleted)));
            }
            return true;
        }

        if (!canAll) {
            CommandErrors.noPermission(sender, Permissions.CMD_WARP_DELETE_ALL);
            return true;
        }
        int deleted = WarpDatabase.deleteAll();
        if (deleted < 0) {
            send(sender, message("database_error", "<red>❌ Database error while deleting the warps!</red>"));
        } else {
            WarpSafety.clear();
            send(sender, message("delete_all_success",
                            "<green>✔</green> <white>Deleted</white> <yellow>%count%</yellow> <white>warps from the server.</white>")
                    .replace("%count%", String.valueOf(deleted)));
        }
        return true;
    }

    // ============================================================
    // RENAME
    // ============================================================
    private static boolean executeRename(CommandSender sender, String[] args) {
        if (args.length < 4) {
            send(sender, message("usage_rename",
                    "<red>❌ Usage: </red><white>/ui warp rename <name> \"<new name>\"</white>"));
            return true;
        }

        String oldRaw = WarpNames.unquote(args[2]);
        String oldKey = WarpNames.key(oldRaw);
        WarpDatabase.Warp warp = WarpDatabase.get(oldKey);
        if (warp == null) {
            sendNotFound(sender, oldKey);
            return true;
        }

        String newName = validateName(sender, nameArg(args, 3));
        if (newName == null) return true;
        String newKey = WarpNames.key(newName);

        Player player = sender instanceof Player p ? p : null;
        boolean own = player != null && warp.ownedBy(player.getUniqueId());
        String permission = own ? Permissions.CMD_WARP_RENAME : Permissions.CMD_WARP_RENAME_OTHER;
        if (!sender.hasPermission(permission)) {
            CommandErrors.noPermission(sender, permission);
            return true;
        }

        if (!newKey.equals(oldKey) && WarpDatabase.exists(newKey)) {
            send(sender, message("rename_taken",
                            "<red>❌ A warp named</red> <white>%name%</white> <red>already exists.</red>")
                    .replace("%name%", newName));
            return true;
        }

        if (!own && player != null && !hasTrailingConfirm(args, 3)) {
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

        if (!own && player != null) {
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
            send(sender, template
                    .replace("%old%", warp.name())
                    .replace("%new%", newName)
                    .replace("%owner%", ownerName(warp)));
        } else {
            send(sender, message("database_error", "<red>❌ Database error while renaming the warp!</red>"));
        }
        return true;
    }

    // ============================================================
    // TELEPORT
    // ============================================================
    private static boolean executeTeleport(CommandSender sender, String[] args) {
        Player self = sender instanceof Player p ? p : null;
        Player target;
        String key;
        boolean confirm;

        if (self != null) {
            if (args.length < 3) {
                send(sender, message("usage_teleport",
                        "<red>❌ Usage: </red><white>/ui warp teleport <name></white>"));
                return true;
            }
            target = self;
            key = WarpNames.key(nameArg(args, 2));
            confirm = hasTrailingConfirm(args, 2);
        } else {
            // Console form: /ui warp teleport <name> <player> [confirm]
            if (args.length < 4) {
                send(sender, message("usage_teleport_console",
                        "<red>❌ Usage: </red><white>/ui warp teleport <name> <player> [confirm]</white>"));
                return true;
            }
            target = Bukkit.getPlayerExact(args[3]);
            if (target == null) {
                send(sender, message("player_not_found",
                                "<red>❌ Player</red> <yellow>%player%</yellow> <red>not found or not online!</red>")
                        .replace("%player%", args[3]));
                return true;
            }
            key = WarpNames.key(WarpNames.unquote(args[2]));
            confirm = args.length > 4 && args[4].equalsIgnoreCase("confirm");
        }

        WarpDatabase.Warp warp = WarpDatabase.get(key);
        if (warp == null) {
            sendNotFound(sender, key);
            return true;
        }

        boolean own = warp.ownedBy(target.getUniqueId());
        String permission = own ? Permissions.CMD_WARP_TELEPORT : Permissions.CMD_WARP_TELEPORT_OTHER;
        if (!sender.hasPermission(permission)) {
            CommandErrors.noPermission(sender, permission);
            return true;
        }

        if (isLegitMode()) {
            showInfo(sender, warp);
            send(sender, message("teleport_legit_hint",
                    "<yellow>⚠</yellow> <gray>The warp system is in </gray><yellow>legit</yellow> <gray>mode — no teleport. Travel manually.</gray>"));
            return true;
        }

        World world = Bukkit.getWorld(warp.world());
        if (world == null) {
            sendWorldNotFound(sender, warp, key);
            return true;
        }

        WarpSafety.Result safety = WarpSafety.check(warp);
        if (!safety.safe() && !confirm) {
            String command = self != null
                    ? "/ui warp teleport " + WarpNames.quoteForCommand(key) + " confirm"
                    : "/ui warp teleport " + WarpNames.quoteForCommand(key) + " " + target.getName() + " confirm";
            if (self != null) {
                PENDING.put(self.getUniqueId(), pending("teleport", key, null));
            }
            send(sender, message("info_header", "<gold>═══════════════════════════════════</gold>"));
            send(sender, message("teleport_unsafe_title",
                            "<gold>⚠</gold> <white>Warp</white> %name% <white>is marked unsafe:</white>")
                    .replace("%name%", warp.name()));
            for (String reason : safety.reasons()) {
                send(sender, message("teleport_unsafe_reason", "  <gray>•</gray> %reason%")
                        .replace("%reason%", reason));
            }
            send(sender, message("teleport_unsafe_hint",
                            "<gray>Run </gray><white>%command%</white><gray> within %seconds%s to teleport anyway.</gray>")
                    .replace("%command%", command)
                    .replace("%seconds%", String.valueOf(confirmTimeoutSeconds())));
            send(sender, message("info_header", "<gold>═══════════════════════════════════</gold>"));
            return true;
        }
        if (!safety.safe() && self != null && !consumePending(self, "teleport", key)) return true;

        teleport(sender, target, warp, world);
        return true;
    }

    private static void teleport(CommandSender sender, Player target, WarpDatabase.Warp warp, World world) {
        Location destination = new Location(world, warp.x(), warp.y(), warp.z(), warp.yaw(), warp.pitch());
        target.teleport(destination);
        send(target, message("teleport_success",
                        "<green>✔</green> <white>Teleported to warp</white> %name%<white>.</white>")
                .replace("%name%", warp.name()));
        if (!(sender instanceof Player player) || !player.getUniqueId().equals(target.getUniqueId())) {
            send(sender, message("teleport_other_success",
                            "<green>✔</green> <white>Teleported</white> <yellow>%player%</yellow> <white>to warp</white> %name%<white>.</white>")
                    .replace("%player%", target.getName())
                    .replace("%name%", warp.name()));
        }
    }

    // ============================================================
    // INFO / LIST
    // ============================================================
    private static boolean executeInfo(CommandSender sender, String[] args) {
        if (args.length < 3) {
            send(sender, message("usage_info",
                    "<red>❌ Usage: </red><white>/ui warp info <name></white>"));
            return true;
        }
        String key = WarpNames.key(nameArg(args, 2));
        WarpDatabase.Warp warp = WarpDatabase.get(key);
        if (warp == null) {
            sendNotFound(sender, key);
            return true;
        }
        Player player = sender instanceof Player p ? p : null;
        boolean own = player != null && warp.ownedBy(player.getUniqueId());
        String permission = own ? Permissions.CMD_WARP_INFO : Permissions.CMD_WARP_INFO_OTHER;
        if (!sender.hasPermission(permission)) {
            CommandErrors.noPermission(sender, permission);
            return true;
        }
        showInfo(sender, warp);
        return true;
    }

    private static void showInfo(CommandSender sender, WarpDatabase.Warp warp) {
        send(sender, message("info_header", "<gold>═══════════════════════════════════</gold>"));
        send(sender, message("info_name",
                        "<gold>  ✦ </gold><white>Warp: </white>%name%")
                .replace("%name%", warp.name()));
        send(sender, message("info_owner",
                        "<gray>Owner:</gray> <white>%owner%</white>")
                .replace("%owner%", ownerName(warp)));
        send(sender, message("info_world",
                        "<gray>World:</gray> <white>%world%</white>")
                .replace("%world%", warp.world()));
        send(sender, message("info_coords",
                        "<gray>Coordinates:</gray> <white>%x% / %y% / %z%</white>")
                .replace("%x%", coord(warp.x()))
                .replace("%y%", coord(warp.y()))
                .replace("%z%", coord(warp.z())));
        WarpSafety.Result safety = WarpSafety.check(warp);
        if (safety.safe()) {
            send(sender, message("info_safe", "<green>✔ Safe</green>"));
        } else {
            send(sender, message("info_unsafe",
                            "<red>✖ Not safe</red> <gray>(%reasons%)</gray>")
                    .replace("%reasons%", String.join(message("safety_separator",
                            "<gray>, </gray>"), safety.reasons())));
        }
        send(sender, message("info_header", "<gold>═══════════════════════════════════</gold>"));
    }

    private static boolean executeList(CommandSender sender) {
        Player player = sender instanceof Player p ? p : null;
        boolean canOwn = player != null && sender.hasPermission(Permissions.CMD_WARP_LIST);
        boolean canOther = sender.hasPermission(Permissions.CMD_WARP_LIST_OTHER);
        if (!canOwn && !canOther) {
            CommandErrors.noPermission(sender, Permissions.CMD_WARP_LIST);
            return true;
        }

        List<WarpDatabase.Warp> visible = new ArrayList<>();
        for (WarpDatabase.Warp warp : WarpDatabase.listAll()) {
            boolean own = player != null && warp.ownedBy(player.getUniqueId());
            if ((own && canOwn) || (!own && canOther)) visible.add(warp);
        }

        if (visible.isEmpty()) {
            send(sender, message("list_empty", "<yellow>ℹ</yellow> <white>No warps to show.</white>"));
            return true;
        }

        String owned = message("list_owned", "<green>O</green>");
        String other = message("list_not_owned", "<red>X</red>");
        send(sender, message("info_header", "<gold>═══════════════════════════════════</gold>"));
        send(sender, message("list_title",
                        "<gold>  ✦ </gold><white>Warps </white><gray>(%count%)</gray>")
                .replace("%count%", String.valueOf(visible.size())));
        send(sender, message("info_header", "<gold>═══════════════════════════════════</gold>"));
        for (WarpDatabase.Warp warp : visible) {
            boolean own = player != null && warp.ownedBy(player.getUniqueId());
            send(sender, message("list_entry",
                            "%marker% <white>%name%</white> <gray>—</gray> <white>%world%</white> <gray>(</gray><white>%x%</white><gray>, </gray><white>%y%</white><gray>, </gray><white>%z%</white><gray>)</gray>")
                    .replace("%marker%", own ? owned : other)
                    .replace("%name%", warp.name())
                    .replace("%world%", warp.world())
                    .replace("%x%", coord(warp.x()))
                    .replace("%y%", coord(warp.y()))
                    .replace("%z%", coord(warp.z())));
        }
        send(sender, message("info_header", "<gold>═══════════════════════════════════</gold>"));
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

    private static String validateName(CommandSender sender, String input) {
        String raw = WarpNames.unquote(input);
        String plain = WarpNames.plain(raw).trim();
        int min = Main.getInstance().getConfig().getInt("warp.name_min_length", 1);
        int max = Main.getInstance().getConfig().getInt("warp.name_max_length", 32);
        if (plain.isEmpty()) {
            send(sender, message("name_empty", "<red>❌ Warp name cannot be empty!</red>"));
            return null;
        }
        if (plain.length() < min || plain.length() > max) {
            send(sender, message("name_length_error",
                            "<red>❌ Warp name must be between %min% and %max% characters!</red>")
                    .replace("%min%", String.valueOf(min))
                    .replace("%max%", String.valueOf(max)));
            send(sender, message("name_current_length",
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

    private static void sendNotFound(CommandSender sender, String key) {
        send(sender, message("not_found",
                        "<yellow>ℹ</yellow> <white>Warp</white> <white>%name%</white> <white>not found.</white>")
                .replace("%name%", key));
    }

    private static void sendWorldNotFound(CommandSender sender, WarpDatabase.Warp warp, String key) {
        send(sender, message("world_not_found",
                        "<red>❌ World</red> <yellow>%world%</yellow> <red>of warp</red> <white>%name%</white> <red>is not loaded!</red>")
                .replace("%world%", warp.world())
                .replace("%name%", key));
    }

    private static void sendUsage(CommandSender sender) {
        send(sender, message("usage",
                "<red>❌ Usage: </red><white>/ui warp <create|delete|rename|teleport|info|list></white>"));
        send(sender, message("usage_create",
                "<red>❌ Usage: </red><white>/ui warp create \"<name>\"</white>"));
        if (!(sender instanceof Player)) {
            send(sender, message("usage_create_console",
                    "<red>❌ Console usage: </red><white>/ui warp create \"<name>\" <world> <x> <y> <z> [confirm]</white>"));
        }
        send(sender, message("usage_delete",
                "<red>❌ Usage: </red><white>/ui warp delete <name|all> [confirm]</white>"));
        send(sender, message("usage_rename",
                "<red>❌ Usage: </red><white>/ui warp rename <name> \"<new name>\"</white>"));
        send(sender, message("usage_teleport",
                "<red>❌ Usage: </red><white>/ui warp teleport <name></white>"));
        if (!(sender instanceof Player)) {
            send(sender, message("usage_teleport_console",
                    "<red>❌ Console usage: </red><white>/ui warp teleport <name> <player> [confirm]</white>"));
        }
        send(sender, message("usage_info",
                "<red>❌ Usage: </red><white>/ui warp info <name></white>"));
    }

    private static String message(String key, String def) {
        return MessagesManager.getString("warp." + key, def);
    }

    private static void send(CommandSender sender, String text) {
        sender.sendMessage(MessageUtil.parse(text, sender instanceof Player player ? player : null));
    }
}
