package com.ultimateimprovements.command.home;

import com.ultimateimprovements.command.CommandErrors;

import com.ultimateimprovements.core.Main;
import com.ultimateimprovements.core.Permissions;
import com.ultimateimprovements.config.MessagesManager;
import com.ultimateimprovements.util.ConsoleLogger;
import com.ultimateimprovements.util.MessageUtil;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * HomeCommand — handles home point commands:
 * /ui sethome &lt;name&gt;
 * /ui home &lt;name&gt;
 * /ui delhome &lt;name&gt;
 * /ui listhomes
 * /ui home list [player]
 * /ui home delete &lt;name&gt;
 * /ui home delete &lt;player&gt; &lt;name&gt; [confirm]
 *
 * <p>Other players' homes are reachable through the same {@code list}/{@code delete}
 * branches as your own: a player argument switches to the other-player path, which is
 * gated by its own permission. Listing somebody else's homes prints a warning first;
 * deleting one requires a trailing {@code confirm} token within the configured timeout.
 */
public final class HomeCommand {

    private static final Map<UUID, Pending> PENDING = new ConcurrentHashMap<>();

    private record Pending(String action, String targetUuid, String homeName, long expiresAt) {}

    private HomeCommand() {}

    /** Clears pending confirmations (called on reload). */
    public static void reset() {
        PENDING.clear();
    }

    private static int getNameMin() {
        return Main.getInstance().getConfig().getInt("home.name_min_length", 1);
    }

    private static int getNameMax() {
        return Main.getInstance().getConfig().getInt("home.name_max_length", 16);
    }

    // ============================================================
    // DISPATCH
    // ============================================================
    public static boolean dispatch(CommandSender sender, String[] args) {
        String root = args.length == 0 ? "home" : args[0].toLowerCase(Locale.ROOT);
        String[] subArgs = switch (root) {
            case "sethome" -> prepend("set", args);
            case "delhome" -> prepend("delete", args);
            case "listhomes" -> prepend("list", args);
            default -> tail(args);
        };

        if (subArgs.length == 0) {
            sender.sendMessage(MessageUtil.parse(MessagesManager.getString("home.usage_home",
                    "<red>❌ Usage: </red><white>/ui home teleport <name></white>")));
            return true;
        }

        String sub = subArgs[0].toLowerCase(Locale.ROOT);
        return switch (sub) {
            case "teleport", "tp" -> executeTeleportHome(sender, subArgs);
            case "set" -> executeSetHomeGroup(sender, subArgs);
            case "delete", "del", "remove" -> executeDelHomeGroup(sender, subArgs);
            case "list" -> executeListHomes(sender, tail(subArgs));
            // Legacy shape: /ui home <name> — the player's own home only.
            default -> {
                if (!(sender instanceof Player player)) {
                    CommandErrors.playerOnly(sender);
                    yield true;
                }
                yield executeGetHome(sender, player, subArgs[0]);
            }
        };
    }

    // ============================================================
    // NEW COMMAND TREE HELPERS
    // ============================================================

    /** /ui home — use the "home" entry, the only saved home, or list them all. */
    private static boolean executeDefaultHome(CommandSender sender, Player player) {
        String name = resolveDefaultHome(player.getUniqueId());
        if (name != null) {
            return executeGetHome(sender, player, name);
        }
        if (HomeDatabase.listHomes(player.getUniqueId()).isEmpty()) {
            return sendNoHomes(sender);
        }
        return executeListHomes(sender, new String[0]);
    }

    /** /ui home teleport [name] — console: /ui home teleport &lt;player&gt; [name]. */
    private static boolean executeTeleportHome(CommandSender sender, String[] subArgs) {
        if (sender instanceof Player player) {
            if (subArgs.length >= 2) {
                return executeGetHome(sender, player, subArgs[1]);
            }
            return executeDefaultHome(sender, player);
        }

        if (subArgs.length < 2) {
            CommandErrors.playerOnly(sender);
            sender.sendMessage(MessageUtil.parse("<gray>Console form: </gray><white>/ui home teleport <player> [name]</white>"));
            return true;
        }
        Player target = Bukkit.getPlayerExact(subArgs[1]);
        if (target == null) {
            sender.sendMessage(MessageUtil.parse("<red>❌ Player</red> <yellow>" + subArgs[1] + "</yellow> <red>not found or not online!</red>"));
            return true;
        }
        String name = subArgs.length >= 3 ? subArgs[2] : resolveDefaultHome(target.getUniqueId());
        if (name == null) {
            sender.sendMessage(MessageUtil.parse(MessagesManager.getString("home.no_homes_player",
                            "<yellow>ℹ</yellow> <white>Player</white> <yellow>%player%</yellow> <white>has no saved homes.</white>")
                    .replace("%player%", target.getName())));
            return true;
        }
        return executeGetHome(sender, target, name);
    }

    /** /ui home set [name] — console: /ui home set &lt;player&gt; [name]. */
    private static boolean executeSetHomeGroup(CommandSender sender, String[] subArgs) {
        if (sender instanceof Player player) {
            String name = subArgs.length >= 2 ? subArgs[1] : "home";
            return executeSetHome(sender, player, name);
        }

        if (subArgs.length < 2) {
            CommandErrors.playerOnly(sender);
            sender.sendMessage(MessageUtil.parse("<gray>Console form: </gray><white>/ui home set <player> [name]</white>"));
            return true;
        }
        Player target = Bukkit.getPlayerExact(subArgs[1]);
        if (target == null) {
            sender.sendMessage(MessageUtil.parse("<red>❌ Player</red> <yellow>" + subArgs[1] + "</yellow> <red>not found or not online!</red>"));
            return true;
        }
        String name = subArgs.length >= 3 ? subArgs[2] : "home";
        return executeSetHome(sender, target, name);
    }

    /** /ui home delete [name] — falls back to the only/default home. */
    private static boolean executeDelHomeGroup(CommandSender sender, String[] subArgs) {
        boolean confirm = subArgs.length > 1
                && subArgs[subArgs.length - 1].equalsIgnoreCase("confirm");
        int end = confirm ? subArgs.length - 1 : subArgs.length;
        int count = end - 1; // tokens after "delete"

        // /ui home delete <player> <name> [confirm] — another player's home.
        if (count >= 2) {
            return executeDeleteOtherHome(sender, subArgs[1], subArgs[2], confirm);
        }

        if (!(sender instanceof Player player)) {
            CommandErrors.playerOnly(sender);
            return true;
        }

        String name;
        if (count == 1) {
            name = subArgs[1];
        } else {
            name = resolveDefaultHome(player.getUniqueId());
            if (name == null) {
                if (HomeDatabase.listHomes(player.getUniqueId()).isEmpty()) {
                    return sendNoHomes(player);
                }
                player.sendMessage(MessageUtil.parse(MessagesManager.getString("home.usage_delhome",
                        "<red>❌ Usage: </red><white>/ui home delete <name></white>")));
                return true;
            }
        }
        return executeDelHome(sender, new String[]{name});
    }

    /** Preferred home for a bare command: an entry named "home", or the only one. */
    private static String resolveDefaultHome(UUID uuid) {
        List<String> names = HomeDatabase.getHomeNames(uuid);
        if (names.isEmpty()) return null;
        for (String name : names) {
            if (name.equalsIgnoreCase("home")) return name;
        }
        return names.size() == 1 ? names.get(0) : null;
    }

    private static boolean sendNoHomes(CommandSender sender) {
        sender.sendMessage(MessageUtil.parse(MessagesManager.getString("home.no_homes",
                "<yellow>ℹ</yellow> <white>You have no saved home points.</white>")));
        sender.sendMessage(MessageUtil.parse(MessagesManager.getString("home.no_homes_hint",
                "<gray> Use </gray><white>/ui home set <name></white><gray> to save one.</gray>")));
        return true;
    }

    private static String[] tail(String[] args) {
        if (args.length <= 1) return new String[0];
        return Arrays.copyOfRange(args, 1, args.length);
    }

    private static String[] prepend(String first, String[] args) {
        String[] out = new String[args.length];
        out[0] = first;
        System.arraycopy(args, 1, out, 1, args.length - 1);
        return out;
    }

    // ============================================================
    // TAB COMPLETE
    // ============================================================
    public static List<String> tabComplete(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) return List.of();

        String root = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        List<String> homeNames = HomeDatabase.getHomeNames(player.getUniqueId());

        // Legacy alias shapes: /ui sethome <name>, /ui delhome <name>
        if (root.equals("sethome")) {
            return args.length == 2 ? matching(homeNames, args[1]) : List.of();
        }
        if (root.equals("delhome")) {
            return args.length == 2 ? matching(homeNames, args[1]) : List.of();
        }
        if (root.equals("listhomes")) return List.of();

        // /ui home <subcommand|name>
        if (args.length == 2) {
            List<String> options = new ArrayList<>();
            if (player.hasPermission(Permissions.CMD_HOME)) {
                options.add("teleport");
            }
            if (player.hasPermission(Permissions.CMD_SETHOME)) {
                options.add("set");
            }
            if (player.hasPermission(Permissions.CMD_DELHOME)) {
                options.add("delete");
            }
            if (player.hasPermission(Permissions.CMD_LISTHOMES)) {
                options.add("list");
            }
            // /ui home <name> is still accepted as a shortcut for teleport.
            options.addAll(homeNames);
            return options;
        }

        // /ui home teleport|set <name>
        // /ui home delete <name> — own homes, plus player names when allowed
        // /ui home list <player> — other players when allowed
        if (args.length == 3) {
            String sub = args[1].toLowerCase(Locale.ROOT);
            if (sub.equals("teleport") || sub.equals("tp") || sub.equals("set")) {
                return matching(homeNames, args[2]);
            }
            if (sub.equals("delete") || sub.equals("del") || sub.equals("remove")) {
                List<String> options = new ArrayList<>(matching(homeNames, args[2]));
                for (String online : matchingOnlinePlayers(player, args[2], Permissions.CMD_HOME_DELETE_OTHER)) {
                    if (!options.contains(online)) options.add(online);
                }
                return options;
            }
            if (sub.equals("list")) {
                return matchingOnlinePlayers(player, args[2], Permissions.CMD_HOME_LIST_OTHER);
            }
        }

        // /ui home delete <player> <name> [confirm]
        if (args.length == 4) {
            String sub = args[1].toLowerCase(Locale.ROOT);
            if (sub.equals("delete") || sub.equals("del") || sub.equals("remove")) {
                Player target = Bukkit.getPlayerExact(args[2]);
                if (target != null && !target.getUniqueId().equals(player.getUniqueId())) {
                    return matching(HomeDatabase.getHomeNames(target.getUniqueId()), args[3]);
                }
            }
        }

        // /ui home delete <player> <name> confirm
        if (args.length == 5) {
            String sub = args[1].toLowerCase(Locale.ROOT);
            if ((sub.equals("delete") || sub.equals("del") || sub.equals("remove"))
                    && "confirm".startsWith(args[4].toLowerCase(Locale.ROOT))) {
                return List.of("confirm");
            }
        }

        return List.of();
    }

    private static List<String> matchingOnlinePlayers(Player player, String prefix, String permission) {
        if (!player.hasPermission(permission)) return List.of();
        List<String> out = new ArrayList<>();
        String lower = prefix.toLowerCase(Locale.ROOT);
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (online.getName() != null && online.getName().toLowerCase(Locale.ROOT).startsWith(lower)) {
                out.add(online.getName());
            }
        }
        return out;
    }

    private static List<String> matching(List<String> names, String prefix) {
        List<String> out = new ArrayList<>();
        String lower = prefix.toLowerCase(Locale.ROOT);
        for (String name : names) {
            if (name.toLowerCase(Locale.ROOT).startsWith(lower)) {
                out.add(name);
            }
        }
        return out;
    }

    // ============================================================
    // SETHOME
    // ============================================================
    private static boolean executeSetHome(CommandSender sender, Player player, String name) {
        if (!sender.hasPermission("ui.command.sethome")) {
            CommandErrors.noPermission(sender, "ui.command.sethome");
            return true;
        }

        String homeName = name.trim();
        if (homeName.isEmpty()) {
            sender.sendMessage(MessageUtil.parse(MessagesManager.getString("home.usage_sethome", "<red>❌ Usage: </red><white>/ui sethome <name></white>")));
            return true;
        }

        int nameMin = getNameMin();
        int nameMax = getNameMax();
        if (homeName.length() < nameMin || homeName.length() > nameMax) {
            sender.sendMessage(MessageUtil.parse(MessagesManager.getString("home.name_length_error", "<red>❌ Home name must be between %min% and %max% characters!</red>").replace("%min%", String.valueOf(nameMin)).replace("%max%", String.valueOf(nameMax))));
            sender.sendMessage(MessageUtil.parse(MessagesManager.getString("home.name_current_length", "<gray> Current length: </gray><white>%length%</white><gray> characters.</gray>").replace("%length%", String.valueOf(homeName.length()))));
            return true;
        }

        UUID uuid = player.getUniqueId();

        int maxHomes = HomeDatabase.getMaxHomes();
        if (!HomeDatabase.homeExists(uuid, homeName) && HomeDatabase.countHomes(uuid) >= maxHomes) {
            sender.sendMessage(MessageUtil.parse(MessagesManager.getString("home.limit_reached", "<red>❌ You have reached the limit of</red> <yellow>%max%</yellow> <red>home points!</red>").replace("%max%", String.valueOf(maxHomes))));
            sender.sendMessage(MessageUtil.parse(MessagesManager.getString("home.limit_hint", "<gray> Use </gray><white>/ui delhome <name></white><gray> to remove unwanted ones.</gray>")));
            return true;
        }

        Location loc = player.getLocation();

        if (HomeDatabase.saveHome(uuid, homeName, loc)) {
            sender.sendMessage(MessageUtil.parse(MessagesManager.getString("home.save_success", "<green>✔</green> <white>Home</white> <yellow>%name%</yellow> <white>saved!</white>").replace("%name%", homeName)));
            sender.sendMessage(MessageUtil.parse(MessagesManager.getString("home.save_info_world", "<gray>World:</gray> <white>%world%</white>").replace("%world%", loc.getWorld().getName())));
            sender.sendMessage(MessageUtil.parse(MessagesManager.getString("home.save_info_coords", "<gray>Coordinates:</gray> <white>%x% / %y% / %z%</white>")
                    .replace("%x%", String.format("%.1f", loc.getX()))
                    .replace("%y%", String.format("%.1f", loc.getY()))
                    .replace("%z%", String.format("%.1f", loc.getZ()))));
            int used = HomeDatabase.countHomes(uuid);
            sender.sendMessage(MessageUtil.parse(MessagesManager.getString("home.save_info_used", "<gray>Used:</gray> <white>%used%<gray>/%max%</gray></white>").replace("%used%", String.valueOf(used)).replace("%max%", String.valueOf(HomeDatabase.getMaxHomes()))));
            if (!sender.equals(player)) {
                player.sendMessage(MessageUtil.parse(MessagesManager.getString("home.save_notify_target",
                                "<green>✔</green> <white>A home</white> <yellow>%name%</yellow> <white>was saved at your location by staff.</white>")
                        .replace("%name%", homeName)));
            }
        } else {
            sender.sendMessage(MessageUtil.parse(MessagesManager.getString("home.save_error", "<red>❌ Error saving home!</red>")));
        }
        return true;
    }

    // ============================================================
    // HOME
    // ============================================================
    private static boolean executeGetHome(CommandSender sender, Player player, String homeNameArg) {
        if (!sender.hasPermission("ui.command.home")) {
            CommandErrors.noPermission(sender, "ui.command.home");
            return true;
        }

        String homeName = homeNameArg.trim();
        UUID uuid = player.getUniqueId();
        HomeDatabase.HomeData homeEntry = HomeDatabase.getHome(uuid, homeName);

        if (homeEntry == null) {
            sender.sendMessage(MessageUtil.parse(MessagesManager.getString("home.not_found", "<yellow>ℹ</yellow> <white>Home</white> <yellow>%name%</yellow> <white>not found.</white>").replace("%name%", homeName)));
            sender.sendMessage(MessageUtil.parse(MessagesManager.getString("home.not_found_hint", "<gray> Use </gray><white>/ui sethome %name%</white><gray> to save it.</gray>").replace("%name%", homeName)));
            return true;
        }

        String mode = Main.getInstance().getConfig().getString("home.mode", "legit");

        if (mode.equalsIgnoreCase("standard")) {
            // Teleport to home
            World world = sender.getServer().getWorld(homeEntry.world());
            if (world == null) {
                sender.sendMessage(MessageUtil.parse(MessagesManager.getString("home.world_not_found", "<red>❌ World</red> <yellow>%world%</yellow> <red>not found!</red>").replace("%world%", homeEntry.world())));
                return true;
            }
            Location homeLoc = new Location(world, homeEntry.x(), homeEntry.y(), homeEntry.z(), homeEntry.yaw(), homeEntry.pitch());
            player.teleport(homeLoc);
            sender.sendMessage(MessageUtil.parse(MessagesManager.getString("home.teleported", "<green>✔</green> <white>Teleported to home</white> <yellow>%name%</yellow><white>!</white>").replace("%name%", homeName)));
            if (!sender.equals(player)) {
                player.sendMessage(MessageUtil.parse(MessagesManager.getString("home.teleported_by_staff",
                                "<green>✔</green> <white>You were teleported to your home</white> <yellow>%name%</yellow><white> by staff.</white>")
                        .replace("%name%", homeName)));
            }
        } else {
            // Legit mode — show coordinates
            sender.sendMessage(MessageUtil.parse(MessagesManager.getString("home.info_header", "<gold>═══════════════════════════════════</gold>")));
            sender.sendMessage(MessageUtil.parse(MessagesManager.getString("home.info_name", "<gold>  ✦ </gold><white>Home: </white><yellow>%name%</yellow>").replace("%name%", homeEntry.homeName())));
            sender.sendMessage(MessageUtil.parse(MessagesManager.getString("home.info_header", "<gold>═══════════════════════════════════</gold>")));
            sender.sendMessage(MessageUtil.parse(MessagesManager.getString("home.info_world", "<gray>World: </gray><white>%world%</white>").replace("%world%", homeEntry.world())));
            sender.sendMessage(MessageUtil.parse(MessagesManager.getString("home.info_x", "<gray>X: </gray><white>%x%</white>").replace("%x%", String.format("%.1f", homeEntry.x()))));
            sender.sendMessage(MessageUtil.parse(MessagesManager.getString("home.info_y", "<gray>Y: </gray><white>%y%</white>").replace("%y%", String.format("%.1f", homeEntry.y()))));
            sender.sendMessage(MessageUtil.parse(MessagesManager.getString("home.info_z", "<gray>Z: </gray><white>%z%</white>").replace("%z%", String.format("%.1f", homeEntry.z()))));
            sender.sendMessage(MessageUtil.parse(MessagesManager.getString("home.info_header", "<gold>═══════════════════════════════════</gold>")));
            sender.sendMessage(MessageUtil.parse("<yellow>⚠</yellow> <gray>Home is in </gray><yellow>legit</yellow> <gray>mode — no teleport. Travel manually.</gray>"));
        }
        return true;
    }

    // ============================================================
    // DELHOME
    // ============================================================
    private static boolean executeDelHome(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(MessageUtil.parse(MessagesManager.getString("home.player_only", "<red>❌ Only players can use this command!</red>")));
            return true;
        }
        if (!player.hasPermission("ui.command.delhome")) {
            CommandErrors.noPermission(player, "ui.command.delhome");
            return true;
        }
        if (args.length < 1) {
            player.sendMessage(MessageUtil.parse(MessagesManager.getString("home.usage_delhome", "<red>❌ Usage: </red><white>/ui delhome <name></white>")));
            return true;
        }

        String homeName = args[0].trim();

        if (!HomeDatabase.homeExists(player.getUniqueId(), homeName)) {
            player.sendMessage(MessageUtil.parse(MessagesManager.getString("home.not_found_del", "<red>❌ Home</red> <yellow>%name%</yellow> <red>not found!</red>").replace("%name%", homeName)));
            return true;
        }

        if (HomeDatabase.deleteHome(player.getUniqueId(), homeName)) {
            player.sendMessage(MessageUtil.parse(MessagesManager.getString("home.delete_success", "<green>✔</green> <white>Home</white> <yellow>%name%</yellow> <white>deleted.</white>").replace("%name%", homeName)));
        } else {
            player.sendMessage(MessageUtil.parse(MessagesManager.getString("home.delete_error", "<red>❌ Error deleting home!</red>")));
        }
        return true;
    }

    // ============================================================
    // LISTHOMES
    // ============================================================
    private static boolean executeListHomes(CommandSender sender, String[] args) {
        // /ui home list <player> — another player's homes; console must name one.
        if (args.length >= 1) {
            if (!(sender instanceof Player player) || !args[0].equalsIgnoreCase(player.getName())) {
                if (!sender.hasPermission("ui.command.listhomes")) {
                    CommandErrors.noPermission(sender, "ui.command.listhomes");
                    return true;
                }
                return executeListOtherHomes(sender, args[0]);
            }
        }
        if (!(sender instanceof Player player)) {
            CommandErrors.playerOnly(sender);
            return true;
        }
        if (!player.hasPermission("ui.command.listhomes")) {
            CommandErrors.noPermission(player, "ui.command.listhomes");
            return true;
        }

        UUID uuid = player.getUniqueId();
        List<HomeDatabase.HomeData> homes = HomeDatabase.listHomes(uuid);

        if (homes.isEmpty()) {
            player.sendMessage(MessageUtil.parse(MessagesManager.getString("home.no_homes", "<yellow>ℹ</yellow> <white>You have no saved home points.</white>")));
            player.sendMessage(MessageUtil.parse(MessagesManager.getString("home.no_homes_hint", "<gray> Use </gray><white>/ui sethome <name></white><gray> to save one.</gray>")));
            return true;
        }

        int used = homes.size();
        player.sendMessage(MessageUtil.parse(MessagesManager.getString("home.info_header", "<gold>═══════════════════════════════════</gold>")));
        player.sendMessage(MessageUtil.parse(MessagesManager.getString("home.list_title", "<gold>  ✦ </gold><white>Your Homes </white><gray>(%used%/%max%)</gray>")
                .replace("%used%", String.valueOf(used))
                .replace("%max%", String.valueOf(HomeDatabase.getMaxHomes()))));
        player.sendMessage(MessageUtil.parse(MessagesManager.getString("home.info_header", "<gold>═══════════════════════════════════</gold>")));

        for (int i = 0; i < homes.size(); i++) {
            HomeDatabase.HomeData h = homes.get(i);
            player.sendMessage(MessageUtil.parse(MessagesManager.getString("home.list_entry_name", "<gray>┌─ </gray><yellow>%num%. </yellow><white>%name%</white>")
                    .replace("%num%", String.valueOf(i + 1))
                    .replace("%name%", h.homeName())));
            player.sendMessage(MessageUtil.parse(MessagesManager.getString("home.list_entry_world", "<gray>│ </gray><gray>World: </gray><white>%world%</white>").replace("%world%", h.world())));
            player.sendMessage(MessageUtil.parse(MessagesManager.getString("home.list_entry_coords", "<gray>│ </gray><gray>X: </gray><white>%x%</white> <gray>Y: </gray><white>%y%</white> <gray>Z: </gray><white>%z%</white>")
                    .replace("%x%", String.format("%.1f", h.x()))
                    .replace("%y%", String.format("%.1f", h.y()))
                    .replace("%z%", String.format("%.1f", h.z()))));
            if (i < homes.size() - 1) {
                player.sendMessage(MessageUtil.parse(MessagesManager.getString("home.list_entry_sep", "<gray>│</gray>")));
            }
        }

        player.sendMessage(MessageUtil.parse(MessagesManager.getString("home.info_header", "<gold>═══════════════════════════════════</gold>")));
        return true;
    }

    // ============================================================
    // LIST ANOTHER PLAYER'S HOMES — /ui home list <player>
    // ============================================================
    private static boolean executeListOtherHomes(CommandSender sender, String playerName) {
        if (!sender.hasPermission(Permissions.CMD_HOME_LIST_OTHER)) {
            CommandErrors.noPermission(sender, Permissions.CMD_HOME_LIST_OTHER);
            return true;
        }

        OfflinePlayer target = resolvePlayer(playerName);
        String targetName = displayName(target, playerName);
        List<HomeDatabase.HomeData> homes = HomeDatabase.listHomes(target.getUniqueId());

        if (homes.isEmpty()) {
            sender.sendMessage(MessageUtil.parse(MessagesManager.getString("home.no_homes_player", "<yellow>ℹ</yellow> <white>Player</white> <yellow>%player%</yellow> <white>has no saved homes.</white>")
                    .replace("%player%", targetName)));
            return true;
        }

        ConsoleLogger.info("[Homes] " + sender.getName() + " listed the homes of " + targetName);

        // Explicit warning: this is not the sender's own home list.
        sender.sendMessage(MessageUtil.parse(MessagesManager.getString("home.list_other_warning",
                        "<yellow>⚠</yellow> <white>You are viewing the homes of</white> <yellow>%player%</yellow><white> — this is another player's home list.</white>")
                .replace("%player%", targetName)));
        sender.sendMessage(MessageUtil.parse(MessagesManager.getString("home.info_header", "<gold>═══════════════════════════════════</gold>")));
        sender.sendMessage(MessageUtil.parse(MessagesManager.getString("home.other_list_title", "<gold>  ✦ </gold><white>Player's Homes </white><yellow>%player%</yellow> <gray>(%count%)</gray>")
                .replace("%player%", targetName)
                .replace("%count%", String.valueOf(homes.size()))));
        sender.sendMessage(MessageUtil.parse(MessagesManager.getString("home.info_header", "<gold>═══════════════════════════════════</gold>")));

        for (int i = 0; i < homes.size(); i++) {
            HomeDatabase.HomeData h = homes.get(i);
            sender.sendMessage(MessageUtil.parse(MessagesManager.getString("home.list_entry_name", "<gray>┌─ </gray><yellow>%num%. </yellow><white>%name%</white>")
                    .replace("%num%", String.valueOf(i + 1))
                    .replace("%name%", h.homeName())));
            sender.sendMessage(MessageUtil.parse(MessagesManager.getString("home.list_entry_world", "<gray>│ </gray><gray>World: </gray><white>%world%</white>").replace("%world%", h.world())));
            sender.sendMessage(MessageUtil.parse(MessagesManager.getString("home.list_entry_coords", "<gray>│ </gray><gray>X: </gray><white>%x%</white> <gray>Y: </gray><white>%y%</white> <gray>Z: </gray><white>%z%</white>")
                    .replace("%x%", String.format("%.1f", h.x()))
                    .replace("%y%", String.format("%.1f", h.y()))
                    .replace("%z%", String.format("%.1f", h.z()))));
            if (i < homes.size() - 1) {
                sender.sendMessage(MessageUtil.parse(MessagesManager.getString("home.list_entry_sep", "<gray>│</gray>")));
            }
        }

        sender.sendMessage(MessageUtil.parse(MessagesManager.getString("home.info_header", "<gold>═══════════════════════════════════</gold>")));
        return true;
    }

    // ============================================================
    // DELETE ANOTHER PLAYER'S HOME — /ui home delete <player> <name> [confirm]
    // ============================================================
    private static boolean executeDeleteOtherHome(CommandSender sender, String playerName, String homeName, boolean confirm) {
        if (!sender.hasPermission(Permissions.CMD_HOME_DELETE_OTHER)) {
            CommandErrors.noPermission(sender, Permissions.CMD_HOME_DELETE_OTHER);
            return true;
        }

        OfflinePlayer target = resolvePlayer(playerName);
        String targetName = displayName(target, playerName);
        String targetUuid = target.getUniqueId().toString();

        if (!HomeDatabase.homeExists(target.getUniqueId(), homeName)) {
            sender.sendMessage(MessageUtil.parse(MessagesManager.getString("home.not_found_player", "<red>❌ Player</red> <yellow>%player%</yellow><red> has no home</red> <yellow>%name%</yellow><red>!</red>")
                    .replace("%player%", targetName)
                    .replace("%name%", homeName)));
            return true;
        }

        Player player = sender instanceof Player p ? p : null;
        String command = "/ui home delete " + targetName + " " + homeName + " confirm";
        if (player != null && !confirm) {
            PENDING.put(player.getUniqueId(), pending("delete_other", targetUuid, homeName));
            sender.sendMessage(MessageUtil.parse(MessagesManager.getString("home.info_header", "<gold>═══════════════════════════════════</gold>")));
            sender.sendMessage(MessageUtil.parse(MessagesManager.getString("home.delete_other_warning",
                            "<gold>⚠</gold> <white>Home</white> <yellow>%name%</yellow> <white>belongs to</white> <yellow>%player%</yellow><white>; deleting it cannot be undone.</white>")
                    .replace("%name%", homeName)
                    .replace("%player%", targetName)));
            sender.sendMessage(MessageUtil.parse(MessagesManager.getString("home.delete_other_hint",
                            "<gray>Run </gray><white>%command%</white><gray> within %seconds%s to delete it.</gray>")
                    .replace("%command%", command)
                    .replace("%seconds%", String.valueOf(confirmTimeoutSeconds()))));
            sender.sendMessage(MessageUtil.parse(MessagesManager.getString("home.info_header", "<gold>═══════════════════════════════════</gold>")));
            return true;
        }

        // Console/RCON is trusted: it runs directly, without the player confirmation step.
        if (player != null && !consumePending(player, "delete_other", targetUuid, homeName)) return true;

        if (HomeDatabase.deleteHome(target.getUniqueId(), homeName)) {
            ConsoleLogger.info("[Homes] " + sender.getName() + " deleted home '" + homeName
                    + "' of " + targetName + " (" + targetUuid + ")");
            sender.sendMessage(MessageUtil.parse(MessagesManager.getString("home.delete_op_success", "<green>✔</green> <white>Home</white> <yellow>%name%</yellow> <white>of player</white> <yellow>%player%</yellow> <white>deleted.</white>")
                    .replace("%name%", homeName)
                    .replace("%player%", targetName)));
        } else {
            sender.sendMessage(MessageUtil.parse(MessagesManager.getString("home.delete_error", "<red>❌ Error deleting home!</red>")));
        }
        return true;
    }

    // ============================================================
    // CONFIRMATION AND PLAYER LOOKUP HELPERS
    // ============================================================
    @SuppressWarnings("deprecation")
    private static OfflinePlayer resolvePlayer(String name) {
        return Bukkit.getOfflinePlayer(name);
    }

    private static String displayName(OfflinePlayer player, String fallback) {
        String name = player.getName();
        return name == null || name.isBlank() ? fallback : name;
    }

    private static Pending pending(String action, String targetUuid, String homeName) {
        return new Pending(action, targetUuid, homeName,
                System.currentTimeMillis() + confirmTimeoutSeconds() * 1000L);
    }

    private static boolean consumePending(Player player, String action, String targetUuid, String homeName) {
        Pending pending = PENDING.remove(player.getUniqueId());
        if (validPending(pending, action, targetUuid, homeName)) return true;
        player.sendMessage(MessageUtil.parse(MessagesManager.getString("home.confirm_expired",
                "<red>⌛ Confirmation expired or no pending action. Run the command again.</red>")));
        return false;
    }

    private static boolean validPending(Pending pending, String action, String targetUuid, String homeName) {
        if (pending == null || pending.expiresAt() < System.currentTimeMillis()) return false;
        if (!pending.action().equals(action)) return false;
        return targetUuid.equals(pending.targetUuid()) && homeName.equalsIgnoreCase(pending.homeName());
    }

    private static int confirmTimeoutSeconds() {
        return Math.max(1, Main.getInstance().getConfig().getInt("home.confirm_timeout_seconds", 30));
    }
}
