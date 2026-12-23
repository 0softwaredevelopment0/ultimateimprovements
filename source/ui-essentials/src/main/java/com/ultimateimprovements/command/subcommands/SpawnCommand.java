package com.ultimateimprovements.command.subcommands;

import com.ultimateimprovements.command.CommandErrors;
import com.ultimateimprovements.core.Main;
import com.ultimateimprovements.core.Permissions;
import com.ultimateimprovements.util.MessageUtil;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * SpawnCommand — server spawn points.
 *
 * <pre>
 * /ui spawn                  teleport to spawn (mode-aware)
 * /ui spawn teleport         teleport to spawn (mode-aware)
 * /ui spawn set              set the spawn point (with confirmation on overwrite)
 * /ui spawn set confirm      confirm the overwrite
 * /ui spawn delete           remove the spawn point
 * /ui setspawn [confirm]     legacy alias for /ui spawn set
 * </pre>
 */
public final class SpawnCommand {

    private SpawnCommand() {}

    private static final Map<UUID, Long> CONFIRM_PENDING = new HashMap<>();
    private static final long CONFIRM_TIMEOUT_MS = 30_000; // 30 seconds

    // ============================================================
    // DISPATCH
    // ============================================================
    public static boolean dispatch(CommandSender sender, String[] args) {
        // Normalise the legacy /ui setspawn alias into /ui spawn set [confirm].
        String root = args.length == 0 ? "spawn" : args[0].toLowerCase(Locale.ROOT);
        String[] rest = tail(args);
        if (root.equals("setspawn")) {
            rest = prepend("set", args);
        }

        if (rest.length == 0) {
            sender.sendMessage(MessageUtil.parse("<red>❌ Usage: </red><white>/ui spawn teleport [player]</white><red>, </red><white>/ui spawn set [player]</white><red> or </red><white>/ui spawn delete</white>"));
            return true;
        }

        String sub = rest[0].toLowerCase(Locale.ROOT);
        return switch (sub) {
            case "teleport", "tp", "spawn" -> executeSpawn(sender, rest);
            case "set", "setspawn" -> executeSetSpawn(sender, rest);
            case "delete", "del", "remove" -> executeDeleteSpawn(sender);
            // Backwards compatibility for the old /ui spawn confirm shape.
            case "confirm" -> executeSetSpawn(sender, rest);
            default -> false;
        };
    }

    /** Player target for the console form: /ui spawn <sub> <player>. */
    private static Player consoleTarget(CommandSender sender, String[] rest) {
        if (sender instanceof Player) return null;
        String name = rest.length > 1 ? rest[1] : null;
        if (name == null || name.equalsIgnoreCase("confirm")) return null;
        return Bukkit.getPlayerExact(name);
    }

    // ============================================================
    // SETSPAWN
    // ============================================================
    private static boolean executeSetSpawn(CommandSender sender, String[] rest) {
        if (!sender.hasPermission(Permissions.CMD_SETSPAWN)) {
            CommandErrors.noPermission(sender, Permissions.CMD_SETSPAWN);
            return true;
        }

        Player player = sender instanceof Player p ? p : null;
        Player target = player != null ? player : consoleTarget(sender, rest);
        if (target == null) {
            CommandErrors.playerOnly(sender);
            sender.sendMessage(MessageUtil.parse("<gray>Console form: </gray><white>/ui spawn set <player> [confirm]</white>"));
            return true;
        }

        boolean confirm = hasConfirm(rest, player != null);

        // Overwrite confirmation
        if (confirm) {
            if (player != null) {
                Long pending = CONFIRM_PENDING.remove(player.getUniqueId());
                if (pending == null || System.currentTimeMillis() - pending > CONFIRM_TIMEOUT_MS) {
                    sender.sendMessage(MessageUtil.parse("<red>❌ Confirmation timed out or no pending request. Use </red><white>/ui spawn set</white><red> first.</red>"));
                    return true;
                }
            }
            saveSpawn(target.getLocation());
            sender.sendMessage(MessageUtil.parse("<green>✔</green> <white>Spawn point has been overridden.</white>"));
            return true;
        }

        Location loc = target.getLocation();
        FileConfiguration config = Main.getInstance().getConfig();

        // Check whether a spawn already exists
        if (config.contains("spawn.location.world")) {
            if (player != null) {
                CONFIRM_PENDING.put(player.getUniqueId(), System.currentTimeMillis());
            }
            String command = player != null ? "/ui spawn set confirm" : "/ui spawn set " + target.getName() + " confirm";
            sender.sendMessage(MessageUtil.parse("<gold>═══════════════════════════════════</gold>"));
            sender.sendMessage(MessageUtil.parse("<gold>  ✦ </gold><yellow>Spawn point already exists!</yellow>"));
            sender.sendMessage(MessageUtil.parse("<gray>  Current spawn:</gray>"));
            sender.sendMessage(MessageUtil.parse(" <gray>World: </gray><white>" + config.getString("spawn.location.world") + "</white>"));
            sender.sendMessage(MessageUtil.parse(" <gray>X: </gray><white>" + config.getDouble("spawn.location.x") + "</white> <gray>Y: </gray><white>" + config.getDouble("spawn.location.y") + "</white> <gray>Z: </gray><white>" + config.getDouble("spawn.location.z") + "</white>"));
            sender.sendMessage(MessageUtil.parse("<gold>═══════════════════════════════════</gold>"));
            sender.sendMessage(MessageUtil.parse("<gold>✦</gold> <white>Are you sure you want to override it?</white>"));
            sender.sendMessage(MessageUtil.parse(" <gray>Type </gray><white>" + command + "</white><gray> within 30 seconds.</gray>"));
            return true;
        }

        // No spawn yet — just save it
        saveSpawn(loc);
        sender.sendMessage(MessageUtil.parse("<green>✔</green> <white>Spawn point set at </white><yellow>" + target.getName() + "</yellow><white>'s location.</white>"));
        showSpawnCoords(sender, loc);
        return true;
    }

    /** Player: any "confirm" token works (legacy shapes). Console: only the trailing token. */
    private static boolean hasConfirm(String[] rest, boolean playerSender) {
        if (rest.length == 0) return false;
        if (playerSender) {
            for (String token : rest) {
                if (token.equalsIgnoreCase("confirm")) return true;
            }
            return false;
        }
        return rest.length > 2 && rest[rest.length - 1].equalsIgnoreCase("confirm");
    }

    private static void saveSpawn(Location loc) {
        FileConfiguration config = Main.getInstance().getConfig();
        config.set("spawn.location.world", loc.getWorld().getName());
        config.set("spawn.location.x", loc.getX());
        config.set("spawn.location.y", loc.getY());
        config.set("spawn.location.z", loc.getZ());
        config.set("spawn.location.yaw", (double) loc.getYaw());
        config.set("spawn.location.pitch", (double) loc.getPitch());
        Main.getInstance().saveConfig();
        Main.getInstance().reloadConfig();
    }

    // ============================================================
    // DELETE SPAWN
    // ============================================================
    private static boolean executeDeleteSpawn(CommandSender sender) {
        if (!sender.hasPermission(Permissions.CMD_SPAWN_DELETE)) {
            CommandErrors.noPermission(sender, Permissions.CMD_SPAWN_DELETE);
            return true;
        }

        FileConfiguration config = Main.getInstance().getConfig();
        if (!config.contains("spawn.location.world")) {
            sender.sendMessage(MessageUtil.parse("<yellow>ℹ</yellow> <white>Spawn point has not been set yet.</white>"));
            return true;
        }

        config.set("spawn.location", null);
        Main.getInstance().saveConfig();
        Main.getInstance().reloadConfig();

        sender.sendMessage(MessageUtil.parse("<green>✔</green> <white>Spawn point deleted.</white>"));
        return true;
    }

    // ============================================================
    // SPAWN
    // ============================================================
    private static boolean executeSpawn(CommandSender sender, String[] rest) {
        Player player = sender instanceof Player p ? p : null;
        Player target = player != null ? player : consoleTarget(sender, rest);
        if (target == null) {
            CommandErrors.playerOnly(sender);
            sender.sendMessage(MessageUtil.parse("<gray>Console form: </gray><white>/ui spawn teleport <player></white>"));
            return true;
        }

        if (!sender.hasPermission(Permissions.CMD_SPAWN)) {
            CommandErrors.noPermission(sender, Permissions.CMD_SPAWN);
            return true;
        }

        FileConfiguration config = Main.getInstance().getConfig();

        if (!config.contains("spawn.location.world")) {
            sender.sendMessage(MessageUtil.parse("<red>❌ Spawn point has not been set yet!</red>"));
            sender.sendMessage(MessageUtil.parse("<gray>  Use </gray><white>/ui spawn set</white><gray> to set it.</gray>"));
            return true;
        }

        String worldName = config.getString("spawn.location.world");
        double x = config.getDouble("spawn.location.x");
        double y = config.getDouble("spawn.location.y");
        double z = config.getDouble("spawn.location.z");
        float yaw = (float) config.getDouble("spawn.location.yaw", 0.0);
        float pitch = (float) config.getDouble("spawn.location.pitch", 0.0);

        String mode = config.getString("spawn.mode", "legit");

        if (mode.equalsIgnoreCase("standard")) {
            // Teleport
            World world = sender.getServer().getWorld(worldName);
            if (world == null) {
                sender.sendMessage(MessageUtil.parse("<red>❌ Spawn world</red> <yellow>" + worldName + "</yellow> <red>not found!</red>"));
                return true;
            }
            Location spawnLoc = new Location(world, x, y, z, yaw, pitch);
            target.teleport(spawnLoc);
            if (target.getUniqueId().equals(player != null ? player.getUniqueId() : null)) {
                sender.sendMessage(MessageUtil.parse("<green>✔</green> <white>Teleported to spawn!</white>"));
            } else {
                sender.sendMessage(MessageUtil.parse("<green>✔</green> <white>Teleported</white> <yellow>" + target.getName() + "</yellow> <white>to spawn.</white>"));
                target.sendMessage(MessageUtil.parse("<green>✔</green> <white>You have been teleported to spawn!</white>"));
            }
            showSpawnCoords(sender, spawnLoc);
        } else {
            // Legit — only show the coords
            sender.sendMessage(MessageUtil.parse("<gold>═══════════════════════════════════</gold>"));
            sender.sendMessage(MessageUtil.parse("<gold>  ✦ </gold><white>Spawn Point</white>"));
            sender.sendMessage(MessageUtil.parse("<gold>═══════════════════════════════════</gold>"));
            sender.sendMessage(MessageUtil.parse(" <gray>World: </gray><white>" + worldName + "</white>"));
            sender.sendMessage(MessageUtil.parse(" <gray>X: </gray><white>" + String.format("%.1f", x) + "</white>"));
            sender.sendMessage(MessageUtil.parse(" <gray>Y: </gray><white>" + String.format("%.1f", y) + "</white>"));
            sender.sendMessage(MessageUtil.parse(" <gray>Z: </gray><white>" + String.format("%.1f", z) + "</white>"));
            sender.sendMessage(MessageUtil.parse("<gold>═══════════════════════════════════</gold>"));
            sender.sendMessage(MessageUtil.parse("<yellow>⚠</yellow> <gray>Spawn is in </gray><yellow>legit</yellow> <gray>mode — no teleport. Travel manually.</gray>"));
        }
        return true;
    }

    private static void showSpawnCoords(CommandSender sender, Location loc) {
        sender.sendMessage(MessageUtil.parse(" <gray>World: </gray><white>" + loc.getWorld().getName() + "</white>"));
        sender.sendMessage(MessageUtil.parse(" <gray>X: </gray><white>" + String.format("%.1f", loc.getX()) + "</white> <gray>Y: </gray><white>" + String.format("%.1f", loc.getY()) + "</white> <gray>Z: </gray><white>" + String.format("%.1f", loc.getZ()) + "</white>"));
    }

    // ============================================================
    // TAB COMPLETE
    // ============================================================
    public static List<String> tabComplete(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) return List.of();

        String root = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);

        // /ui setspawn [confirm]
        if (root.equals("setspawn")) {
            if (args.length == 2 && player.hasPermission(Permissions.CMD_SETSPAWN)
                    && CONFIRM_PENDING.containsKey(player.getUniqueId())) {
                return List.of("confirm");
            }
            return List.of();
        }

        // /ui spawn <sub>
        if (args.length == 2) {
            List<String> options = new ArrayList<>();
            if (player.hasPermission(Permissions.CMD_SPAWN)) {
                options.add("teleport");
            }
            if (player.hasPermission(Permissions.CMD_SETSPAWN)) {
                options.add("set");
            }
            if (player.hasPermission(Permissions.CMD_SPAWN_DELETE)) {
                options.add("delete");
            }
            return options;
        }

        // /ui spawn set confirm
        if (args.length == 3 && args[1].equalsIgnoreCase("set")
                && player.hasPermission(Permissions.CMD_SETSPAWN)
                && CONFIRM_PENDING.containsKey(player.getUniqueId())) {
            return List.of("confirm");
        }

        return List.of();
    }

    // ============================================================
    // ARGUMENT HELPERS
    // ============================================================
    private static String[] tail(String[] args) {
        if (args.length <= 1) return new String[0];
        String[] out = new String[args.length - 1];
        System.arraycopy(args, 1, out, 0, out.length);
        return out;
    }

    private static String[] prepend(String first, String[] args) {
        String[] out = new String[args.length];
        out[0] = first;
        System.arraycopy(args, 1, out, 1, args.length - 1);
        return out;
    }
}
