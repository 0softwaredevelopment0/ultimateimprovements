package com.ultimateimprovements.command.subcommands;

import com.ultimateimprovements.command.CommandErrors;
import com.ultimateimprovements.core.Main;
import com.ultimateimprovements.core.Permissions;
import com.ultimateimprovements.util.MessageUtil;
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
        if (!(sender instanceof Player player)) {
            CommandErrors.playerOnly(sender);
            return true;
        }

        // Normalise the legacy /ui setspawn alias into /ui spawn set [confirm].
        String root = args.length == 0 ? "spawn" : args[0].toLowerCase(Locale.ROOT);
        String[] rest = tail(args);
        if (root.equals("setspawn")) {
            rest = prepend("set", args);
        }

        if (rest.length == 0) {
            player.sendMessage(MessageUtil.parse("<red>❌ Usage: </red><white>/ui spawn teleport</white><red>, </red><white>/ui spawn set</white><red> or </red><white>/ui spawn delete</white>"));
            return true;
        }

        String sub = rest[0].toLowerCase(Locale.ROOT);
        return switch (sub) {
            case "teleport", "tp", "spawn" -> {
                executeSpawn(player);
                yield true;
            }
            case "set", "setspawn" -> executeSetSpawn(player, rest);
            case "delete", "del", "remove" -> executeDeleteSpawn(player);
            // Backwards compatibility for the old /ui spawn confirm shape.
            case "confirm" -> executeSetSpawn(player, rest);
            default -> false;
        };
    }

    // ============================================================
    // SETSPAWN
    // ============================================================
    private static boolean executeSetSpawn(Player player, String[] rest) {
        if (!player.hasPermission(Permissions.CMD_SETSPAWN)) {
            CommandErrors.noPermission(player, Permissions.CMD_SETSPAWN);
            return true;
        }

        boolean confirm = (rest.length > 1 && rest[1].equalsIgnoreCase("confirm"))
                || (rest.length == 1 && rest[0].equalsIgnoreCase("confirm"));

        // Overwrite confirmation
        if (confirm) {
            UUID uuid = player.getUniqueId();
            Long pending = CONFIRM_PENDING.remove(uuid);
            if (pending == null || System.currentTimeMillis() - pending > CONFIRM_TIMEOUT_MS) {
                player.sendMessage(MessageUtil.parse("<red>❌ Confirmation timed out or no pending request. Use </red><white>/ui spawn set</white><red> first.</red>"));
                return true;
            }
            saveSpawn(player, player.getLocation());
            player.sendMessage(MessageUtil.parse("<green>✔</green> <white>Spawn point has been overridden.</white>"));
            return true;
        }

        Location loc = player.getLocation();
        FileConfiguration config = Main.getInstance().getConfig();

        // Check whether a spawn already exists
        if (config.contains("spawn.location.world")) {
            // Ask for confirmation
            CONFIRM_PENDING.put(player.getUniqueId(), System.currentTimeMillis());
            player.sendMessage(MessageUtil.parse("<gold>═══════════════════════════════════</gold>"));
            player.sendMessage(MessageUtil.parse("<gold>  ✦ </gold><yellow>Spawn point already exists!</yellow>"));
            player.sendMessage(MessageUtil.parse("<gray>  Current spawn:</gray>"));
            player.sendMessage(MessageUtil.parse(" <gray>World: </gray><white>" + config.getString("spawn.location.world") + "</white>"));
            player.sendMessage(MessageUtil.parse(" <gray>X: </gray><white>" + config.getDouble("spawn.location.x") + "</white> <gray>Y: </gray><white>" + config.getDouble("spawn.location.y") + "</white> <gray>Z: </gray><white>" + config.getDouble("spawn.location.z") + "</white>"));
            player.sendMessage(MessageUtil.parse("<gold>═══════════════════════════════════</gold>"));
            player.sendMessage(MessageUtil.parse("<gold>✦</gold> <white>Are you sure you want to override it?</white>"));
            player.sendMessage(MessageUtil.parse(" <gray>Type </gray><white>/ui spawn set confirm</white><gray> within 30 seconds.</gray>"));
            return true;
        }

        // No spawn yet — just save it
        saveSpawn(player, loc);
        player.sendMessage(MessageUtil.parse("<green>✔</green> <white>Spawn point set at your current location.</white>"));
        showSpawnCoords(player, loc);
        return true;
    }

    private static void saveSpawn(Player player, Location loc) {
        FileConfiguration config = Main.getInstance().getConfig();
        config.set("spawn.location.world", loc.getWorld().getName());
        config.set("spawn.location.x", loc.getX());
        config.set("spawn.location.y", loc.getY());
        config.set("spawn.location.z", loc.getZ());
        config.set("spawn.location.yaw", (double) loc.getYaw());
        config.set("spawn.location.pitch", (double) loc.getPitch());
        Main.getInstance().saveConfig();
        Main.getInstance().reloadConfig();
        CONFIRM_PENDING.remove(player.getUniqueId());
    }

    // ============================================================
    // DELETE SPAWN
    // ============================================================
    private static boolean executeDeleteSpawn(Player player) {
        if (!player.hasPermission(Permissions.CMD_SPAWN_DELETE)) {
            CommandErrors.noPermission(player, Permissions.CMD_SPAWN_DELETE);
            return true;
        }

        FileConfiguration config = Main.getInstance().getConfig();
        if (!config.contains("spawn.location.world")) {
            player.sendMessage(MessageUtil.parse("<yellow>ℹ</yellow> <white>Spawn point has not been set yet.</white>"));
            return true;
        }

        config.set("spawn.location", null);
        Main.getInstance().saveConfig();
        Main.getInstance().reloadConfig();
        CONFIRM_PENDING.remove(player.getUniqueId());

        player.sendMessage(MessageUtil.parse("<green>✔</green> <white>Spawn point deleted.</white>"));
        return true;
    }

    // ============================================================
    // SPAWN
    // ============================================================
    private static void executeSpawn(Player player) {
        if (!player.hasPermission(Permissions.CMD_SPAWN)) {
            CommandErrors.noPermission(player, Permissions.CMD_SPAWN);
            return;
        }

        FileConfiguration config = Main.getInstance().getConfig();

        if (!config.contains("spawn.location.world")) {
            player.sendMessage(MessageUtil.parse("<red>❌ Spawn point has not been set yet!</red>"));
            player.sendMessage(MessageUtil.parse("<gray>  Use </gray><white>/ui spawn set</white><gray> to set it.</gray>"));
            return;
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
            World world = player.getServer().getWorld(worldName);
            if (world == null) {
                player.sendMessage(MessageUtil.parse("<red>❌ Spawn world</red> <yellow>" + worldName + "</yellow> <red>not found!</red>"));
                return;
            }
            Location spawnLoc = new Location(world, x, y, z, yaw, pitch);
            player.teleport(spawnLoc);
            player.sendMessage(MessageUtil.parse("<green>✔</green> <white>Teleported to spawn!</white>"));
            showSpawnCoords(player, spawnLoc);
        } else {
            // Legit — only show the coords
            player.sendMessage(MessageUtil.parse("<gold>═══════════════════════════════════</gold>"));
            player.sendMessage(MessageUtil.parse("<gold>  ✦ </gold><white>Spawn Point</white>"));
            player.sendMessage(MessageUtil.parse("<gold>═══════════════════════════════════</gold>"));
            player.sendMessage(MessageUtil.parse(" <gray>World: </gray><white>" + worldName + "</white>"));
            player.sendMessage(MessageUtil.parse(" <gray>X: </gray><white>" + String.format("%.1f", x) + "</white>"));
            player.sendMessage(MessageUtil.parse(" <gray>Y: </gray><white>" + String.format("%.1f", y) + "</white>"));
            player.sendMessage(MessageUtil.parse(" <gray>Z: </gray><white>" + String.format("%.1f", z) + "</white>"));
            player.sendMessage(MessageUtil.parse("<gold>═══════════════════════════════════</gold>"));
            player.sendMessage(MessageUtil.parse("<yellow>⚠</yellow> <gray>Spawn is in </gray><yellow>legit</yellow> <gray>mode — no teleport. Travel manually.</gray>"));
        }
    }

    private static void showSpawnCoords(Player player, Location loc) {
        player.sendMessage(MessageUtil.parse(" <gray>World: </gray><white>" + loc.getWorld().getName() + "</white>"));
        player.sendMessage(MessageUtil.parse(" <gray>X: </gray><white>" + String.format("%.1f", loc.getX()) + "</white> <gray>Y: </gray><white>" + String.format("%.1f", loc.getY()) + "</white> <gray>Z: </gray><white>" + String.format("%.1f", loc.getZ()) + "</white>"));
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
