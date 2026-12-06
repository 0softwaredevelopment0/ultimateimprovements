package com.ultimateimprovements.mechanics.features.world;

import com.ultimateimprovements.command.CommandErrors;
import com.ultimateimprovements.command.SubCommand;
import com.ultimateimprovements.config.MessagesManager;
import com.ultimateimprovements.database.PlayerSettingsDB;
import com.ultimateimprovements.mechanics.features.world.WirelessRedstoneManager.BlockPos;
import com.ultimateimprovements.util.MessageUtil;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.util.RayTraceResult;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * {@code /ui wirelessbind on|off|status} plus the hidden action commands used
 * by the status screen's clickable buttons.
 * <p>
 * {@code status} ray-traces the block the player is looking at, then lists
 * every wireless partner with its type and coordinates. Each entry carries a
 * {@code [Disconnect]} button and the list ends with {@code [Disconnect all]};
 * the buttons run {@code disconnect}/{@code disconnectall} with the exact
 * coordinates shown.
 */
public final class WirelessBindSubcommand implements SubCommand {

    /** 006 — command-specific: invalid device coordinates in an action command. */
    private static final int ERR_INVALID_COORDS = 6;

    private static final String PERM = "ui.command.wirelessbind";

    @Override
    public String getName() {
        return "wirelessbind";
    }

    @Override
    public boolean execute(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            CommandErrors.playerOnly(sender);
            return true;
        }
        if (!player.hasPermission(PERM)) {
            CommandErrors.noPermission(player, PERM);
            return true;
        }
        if (args.length < 2) {
            CommandErrors.syntaxError(sender);
            send(sender, MessagesManager.getString("wireless_redstone.usage",
                    "<gray>Usage: </gray><white>/ui wirelessbind on|off|status</white>"));
            return true;
        }

        return switch (args[1].toLowerCase(Locale.ROOT)) {
            case "on" -> setEnabled(player, true);
            case "off" -> setEnabled(player, false);
            case "status" -> status(player);
            case "disconnect" -> disconnect(player, args);
            case "disconnectall" -> disconnectAll(player, args);
            default -> {
                CommandErrors.syntaxError(sender);
                send(sender, MessagesManager.getString("wireless_redstone.usage",
                        "<gray>Usage: </gray><white>/ui wirelessbind on|off|status</white>"));
                yield true;
            }
        };
    }

    @Override
    public List<String> tabComplete(CommandSender sender, String[] args) {
        if (args.length == 2) {
            return List.of("on", "off", "status");
        }
        return List.of();
    }

    // =========================
    // SUBCOMMANDS
    // =========================

    private boolean setEnabled(Player player, boolean enabled) {
        PlayerSettingsDB.setWirelessBindEnabled(player.getUniqueId(), enabled);
        String key = enabled ? "wireless_redstone.bind_on" : "wireless_redstone.bind_off";
        String def = enabled
                ? "<green>✔</green> <white>Wireless redstone binding: </white><green>ON</green>"
                : "<red>❌</red> <white>Wireless redstone binding: </white><red>OFF</red>";
        send(player, MessagesManager.getString(key, def));
        return true;
    }

    private boolean status(Player player) {
        WirelessRedstoneManager manager = WirelessRedstoneManager.getInstance();
        if (manager == null) {
            CommandErrors.moduleDisabled(player, "wireless_redstone");
            return true;
        }

        RayTraceResult hit = lookingAt(player);
        Block target = hit == null ? null : hit.getHitBlock();
        if (target == null || !WirelessRedstoneManager.isLinkable(target)) {
            send(player, MessagesManager.getString("wireless_redstone.no_target",
                    "<red>❌ Look at a supported redstone device (lamp, observer, piston, dispenser, dropper or redstone wire).</red>"));
            return true;
        }

        double softReach = interactionReach(player);
        double hitDistance = hit.getHitPosition().distance(player.getEyeLocation().toVector());
        if (hitDistance > softReach + 1.0E-6D) {
            send(player, MessagesManager.getString("wireless_redstone.status_out_of_range",
                            "<red>❌ That device is out of your interaction range (max <white>%reach%</white> blocks).</red>")
                    .replace("%reach%", WirelessRedstoneManager.formatDistance(softReach)));
            return true;
        }

        sendStatus(player, BlockPos.fromLocation(target.getLocation()), manager);
        return true;
    }

    private boolean disconnect(Player player, String[] args) {
        if (args.length < 9) {
            CommandErrors.syntaxError(player);
            send(player, MessagesManager.getString("wireless_redstone.usage",
                    "<gray>Usage: </gray><white>/ui wirelessbind on|off|status</white>"));
            return true;
        }
        WirelessRedstoneManager manager = WirelessRedstoneManager.getInstance();
        if (manager == null) {
            CommandErrors.moduleDisabled(player, "wireless_redstone");
            return true;
        }

        World world = parseWorld(args[2]);
        Integer sx = parseCoord(args[3]);
        Integer sy = parseCoord(args[4]);
        Integer sz = parseCoord(args[5]);
        Integer tx = parseCoord(args[6]);
        Integer ty = parseCoord(args[7]);
        Integer tz = parseCoord(args[8]);
        if (world == null || sx == null || sy == null || sz == null
                || tx == null || ty == null || tz == null) {
            invalidCoords(player);
            return true;
        }
        if (!world.equals(player.getWorld())) {
            send(player, MessagesManager.getString("wireless_redstone.different_world",
                    "<red>✕ Couldn't connect to destination in another dimension.</red>"));
            return true;
        }

        BlockPos source = new BlockPos(world.getUID().toString(), sx, sy, sz);
        BlockPos target = new BlockPos(world.getUID().toString(), tx, ty, tz);
        if (!withinActionReach(player, source)) {
            send(player, MessagesManager.getString("wireless_redstone.too_far",
                    "<red>✕ Destination is too far away.</red>"));
            return true;
        }

        if (!manager.getConnections(source).contains(target)) {
            send(player, MessagesManager.getString("wireless_redstone.not_linked",
                    "<red>❌ That device is no longer connected.</red>"));
            sendStatus(player, source, manager);
            return true;
        }

        manager.disconnect(source, target);
        String type = deviceName(target);
        send(player, MessagesManager.getString("wireless_redstone.disconnected",
                        "<green>✔ <white>Disconnected <yellow>%type%</yellow> at <white>%x% %y% %z%</white>.</green>")
                .replace("%type%", type)
                .replace("%x%", String.valueOf(tx))
                .replace("%y%", String.valueOf(ty))
                .replace("%z%", String.valueOf(tz)));
        sendStatus(player, source, manager);
        return true;
    }

    private boolean disconnectAll(Player player, String[] args) {
        // args: wirelessbind, disconnectall, worldUid, x, y, z (6 tokens). This
        // used to require 7, so every valid /ui wirelessbind disconnectall call
        // failed the arity check and the status screen's [Disconnect all]
        // button only ever printed the usage line.
        if (args.length < 6) {
            CommandErrors.syntaxError(player);
            send(player, MessagesManager.getString("wireless_redstone.usage",
                    "<gray>Usage: </gray><white>/ui wirelessbind on|off|status</white>"));
            return true;
        }
        WirelessRedstoneManager manager = WirelessRedstoneManager.getInstance();
        if (manager == null) {
            CommandErrors.moduleDisabled(player, "wireless_redstone");
            return true;
        }

        World world = parseWorld(args[2]);
        Integer x = parseCoord(args[3]);
        Integer y = parseCoord(args[4]);
        Integer z = parseCoord(args[5]);
        if (world == null || x == null || y == null || z == null) {
            invalidCoords(player);
            return true;
        }
        if (!world.equals(player.getWorld())) {
            send(player, MessagesManager.getString("wireless_redstone.different_world",
                    "<red>✕ Couldn't connect to destination in another dimension.</red>"));
            return true;
        }

        BlockPos source = new BlockPos(world.getUID().toString(), x, y, z);
        if (!withinActionReach(player, source)) {
            send(player, MessagesManager.getString("wireless_redstone.too_far",
                    "<red>✕ Destination is too far away.</red>"));
            return true;
        }

        int removed = manager.disconnectAll(source);
        if (removed == 0) {
            send(player, MessagesManager.getString("wireless_redstone.not_linked",
                    "<red>❌ That device is no longer connected.</red>"));
            sendStatus(player, source, manager);
            return true;
        }

        send(player, MessagesManager.getString("wireless_redstone.disconnected_all",
                        "<green>✔ <white>Disconnected <yellow>%count%</yellow> device(s).</white>")
                .replace("%count%", String.valueOf(removed)));
        sendStatus(player, source, manager);
        return true;
    }

    // =========================
    // STATUS RENDERING
    // =========================

    private void sendStatus(Player player, BlockPos source, WirelessRedstoneManager manager) {
        List<BlockPos> connections = manager.getConnections(source);
        String worldName = worldName(source);
        String sourceType = deviceName(source);

        send(player, MessagesManager.getString("wireless_redstone.status_header",
                "<dark_gray>────────── <white>Wireless redstone</white> <dark_gray>──────────"));
        send(player, MessagesManager.getString("wireless_redstone.status_source",
                        "<gray>Device: <white>%type%</white> <dark_gray>at <white>%x% %y% %z%</white> <dark_gray>[<white>%world%</white>]")
                .replace("%type%", sourceType)
                .replace("%x%", String.valueOf(source.x()))
                .replace("%y%", String.valueOf(source.y()))
                .replace("%z%", String.valueOf(source.z()))
                .replace("%world%", worldName));
        send(player, MessagesManager.getString("wireless_redstone.status_count",
                        "<gray>Connected devices: <yellow>%count%</yellow><dark_gray>/</dark_gray><white>%max%</white> <dark_gray>· link range <white>%range%</white> blocks")
                .replace("%count%", String.valueOf(connections.size()))
                .replace("%max%", String.valueOf(WirelessRedstoneManager.getMaxConnections()))
                .replace("%range%", WirelessRedstoneManager.formatDistance(WirelessRedstoneManager.getMaxDistance())));

        if (connections.isEmpty()) {
            send(player, MessagesManager.getString("wireless_redstone.status_empty",
                    "<gray>• <white>No connected devices.</white>"));
            return;
        }

        for (BlockPos target : connections) {
            String command = disconnectCommand(source, target);
            String entry = MessagesManager.getString("wireless_redstone.status_entry",
                            "<gray>• <white>%type%</white> <dark_gray>at <white>%x% %y% %z%</white> <dark_gray>(<white>%distance%</white>m)</dark_gray> <click:run_command:'%command%'><hover:show_text:'<gray>Disconnect this device</gray>'><red>[Disconnect]</red></hover></click>")
                    .replace("%type%", deviceName(target))
                    .replace("%x%", String.valueOf(target.x()))
                    .replace("%y%", String.valueOf(target.y()))
                    .replace("%z%", String.valueOf(target.z()))
                    .replace("%distance%", WirelessRedstoneManager.formatDistance(
                            WirelessRedstoneManager.distance(source, target)))
                    .replace("%command%", command);
            send(player, entry);
        }

        String allCommand = "/ui wirelessbind disconnectall " + source.worldUid()
                + " " + source.x() + " " + source.y() + " " + source.z();
        send(player, MessagesManager.getString("wireless_redstone.status_disconnect_all",
                        "<click:run_command:'%command%'><hover:show_text:'<gray>Disconnect every device</gray>'><red>[Disconnect all]</red></hover></click>")
                .replace("%command%", allCommand));
    }

    // =========================
    // HELPERS
    // =========================

    /**
     * Ray-traces the looked-at block up to the config hard limit.
     * <p>
     * Two passes are required because redstone wire is a supported device that
     * has <b>no collision box</b>: a collider-only trace (the old behaviour)
     * treats dust like air and reports the block underneath it, so looking
     * straight at wired dust always produced "look at a supported device".
     * The outline pass runs first and accepts a linkable hit (dust included),
     * then the collider pass — which ignores passable plants such as tall grass
     * or flowers in front of the device — resolves everything else. The result
     * is afterwards compared with the player's soft interaction reach, so a
     * device beyond it can be reported as out of range instead of silently
     * missing.
     */
    private RayTraceResult lookingAt(Player player) {
        var eye = player.getEyeLocation();
        double limit = WirelessRedstoneManager.getStatusHardLimit();

        RayTraceResult outline = player.getWorld().rayTraceBlocks(
                eye, eye.getDirection(), limit, FluidCollisionMode.NEVER, false);
        if (isLinkableHit(outline)) return outline;

        RayTraceResult collider = player.getWorld().rayTraceBlocks(
                eye, eye.getDirection(), limit, FluidCollisionMode.NEVER, true);
        if (isLinkableHit(collider)) return collider;

        // Neither pass found a device: return the closest hit so the caller can
        // still measure its distance and decide which message to send.
        return outline != null ? outline : collider;
    }

    private static boolean isLinkableHit(RayTraceResult hit) {
        Block block = hit == null ? null : hit.getHitBlock();
        return block != null && WirelessRedstoneManager.isLinkable(block);
    }

    /**
     * The player's vanilla block interaction range is the soft reach. It is
     * clamped to the configured hard limit: an inflated attribute can never
     * make the server ray-trace farther than that.
     */
    private double interactionReach(Player player) {
        AttributeInstance instance = player.getAttribute(Attribute.BLOCK_INTERACTION_RANGE);
        double value = instance != null ? instance.getValue() : 4.5D;
        return Math.min(value, WirelessRedstoneManager.getStatusHardLimit());
    }

    /** Action commands are accepted only near the device they target. */
    private boolean withinActionReach(Player player, BlockPos source) {
        World world = Bukkit.getWorld(UUID.fromString(source.worldUid()));
        if (world == null || !world.equals(player.getWorld())) return false;
        double dx = (source.x() + 0.5D) - player.getLocation().getX();
        double dy = (source.y() + 0.5D) - player.getLocation().getY();
        double dz = (source.z() + 0.5D) - player.getLocation().getZ();
        double max = interactionReach(player) + 8.0D;
        return dx * dx + dy * dy + dz * dz <= max * max;
    }

    private String disconnectCommand(BlockPos source, BlockPos target) {
        return "/ui wirelessbind disconnect " + source.worldUid()
                + " " + source.x() + " " + source.y() + " " + source.z()
                + " " + target.x() + " " + target.y() + " " + target.z();
    }

    private String deviceName(BlockPos pos) {
        var location = pos.toLocation();
        if (location == null) return "Unknown";
        Block block = location.getBlock();
        return WirelessRedstoneManager.isLinkable(block)
                ? WirelessRedstoneManager.blockName(block)
                : "Unknown";
    }

    private String worldName(BlockPos pos) {
        World world = Bukkit.getWorld(UUID.fromString(pos.worldUid()));
        return world != null ? world.getName() : "?";
    }

    private World parseWorld(String raw) {
        try {
            return Bukkit.getWorld(UUID.fromString(raw));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private Integer parseCoord(String raw) {
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private void invalidCoords(Player player) {
        CommandErrors.custom(player, ERR_INVALID_COORDS,
                MessagesManager.getString("wireless_redstone.bad_target",
                        "<red>Invalid device coordinates.</red>"));
    }

    /** Replies always carry the plugin prefix. */
    private void send(CommandSender sender, String miniMessage) {
        sender.sendMessage(MessageUtil.parse(MessageUtil.PREFIX + miniMessage));
    }
}
