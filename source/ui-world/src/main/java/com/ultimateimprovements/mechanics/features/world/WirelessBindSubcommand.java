package com.ultimateimprovements.mechanics.features.world;

import com.ultimateimprovements.command.CommandErrors;
import com.ultimateimprovements.command.SubCommand;
import com.ultimateimprovements.config.MessagesManager;
import com.ultimateimprovements.core.hooks.CoreHooks;
import com.ultimateimprovements.database.PlayerSettingsDB;
import com.ultimateimprovements.mechanics.features.world.WirelessRedstoneManager.BlockPos;
import com.ultimateimprovements.util.MessageUtil;
import com.ultimateimprovements.util.PlayerLookup;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.util.RayTraceResult;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * {@code /ui wirelessbind [player] on|off|status} plus the hidden action
 * commands used by the status screen's clickable buttons.
 * <p>
 * A player acts on themselves when no nickname is given. Console / RCON must
 * name the player and then acts on that player's binding state; {@code status}
 * ray-traces from the named player's eyes and lists every wireless partner of
 * the device they are looking at. Each entry carries a {@code [Disconnect]}
 * button and the list ends with {@code [Disconnect all]}; the buttons run
 * {@code disconnect}/{@code disconnectall} with the exact coordinates shown.
 */
public final class WirelessBindSubcommand implements SubCommand {

    /** 006 — command-specific: invalid device coordinates in an action command. */
    private static final int ERR_INVALID_COORDS = 6;

    /** 007 — command-specific: the player never activated a WR Binder. */
    private static final int ERR_BINDER_REQUIRED = 7;

    private static final String PERM = "ui.command.wirelessbind";

    private static final List<String> ACTIONS =
            List.of("on", "off", "status", "disconnect", "disconnectall");

    @Override
    public String getName() {
        return "wirelessbind";
    }

    @Override
    public boolean execute(CommandSender sender, String[] args) {
        if (!sender.hasPermission(PERM)) {
            CommandErrors.noPermission(sender, PERM);
            return true;
        }
        if (args.length < 2) {
            CommandErrors.syntaxError(sender);
            sendUsage(sender);
            return true;
        }

        Player senderPlayer = sender instanceof Player p ? p : null;
        Player target = senderPlayer;
        String[] effArgs = args;

        // Optional target player: /ui wirelessbind [player] <action> ...
        // Console / RCON always needs it; a player defaults to themselves.
        if (!ACTIONS.contains(args[1].toLowerCase(Locale.ROOT))) {
            target = PlayerLookup.online(args[1]);
            if (target == null) {
                send(sender, MessagesManager.getString("wireless_redstone.player_not_found",
                                "<red>❌ Player <white>%player%</white> is not online!</red>")
                        .replace("%player%", args[1]));
                return true;
            }
            effArgs = dropFirst(args);
        }
        if (target == null) {
            CommandErrors.syntaxError(sender);
            sendUsage(sender);
            return true;
        }
        if (effArgs.length < 2) {
            CommandErrors.syntaxError(sender);
            sendUsage(sender);
            return true;
        }

        // A player acting on themselves must have activated the WR Binder
        // first: the item's chat menu grants a short access window so its
        // buttons work, while a bare /ui wirelessbind typed in chat is refused.
        // Console/RCON and staff acting on another player keep working.
        if (senderPlayer != null && target.equals(senderPlayer)
                && !CoreHooks.hasWirelessBinderAccess(target.getUniqueId())) {
            CommandErrors.custom(sender, ERR_BINDER_REQUIRED,
                    MessagesManager.getString("wireless_redstone.binder_required",
                            "<red>❌ Use a <white>WR Binder</white> first — Shift+RMB opens the wireless binding menu.</red>"));
            return true;
        }

        return switch (effArgs[1].toLowerCase(Locale.ROOT)) {
            case "on" -> setEnabled(sender, target, true);
            case "off" -> setEnabled(sender, target, false);
            case "status" -> status(sender, senderPlayer, target);
            case "disconnect" -> disconnect(sender, target, effArgs);
            case "disconnectall" -> disconnectAll(sender, target, effArgs);
            default -> {
                CommandErrors.syntaxError(sender);
                sendUsage(sender);
                yield true;
            }
        };
    }

    @Override
    public List<String> tabComplete(CommandSender sender, String[] args) {
        if (args.length == 2) {
            List<String> out = new java.util.ArrayList<>();
            for (Player online : Bukkit.getOnlinePlayers()) {
                out.add(online.getName());
            }
            out.addAll(List.of("on", "off", "status"));
            return out;
        }
        if (args.length == 3 && PlayerLookup.online(args[1]) != null) {
            return List.of("on", "off", "status");
        }
        return List.of();
    }

    private static String[] dropFirst(String[] args) {
        String[] out = new String[args.length - 1];
        System.arraycopy(args, 1, out, 0, args.length - 1);
        return out;
    }

    private void sendUsage(CommandSender sender) {
        send(sender, MessagesManager.getString("wireless_redstone.usage",
                "<gray>Usage: </gray><white>/ui wirelessbind [player] on|off|status</white>"));
    }

    // =========================
    // SUBCOMMANDS
    // =========================

    private boolean setEnabled(CommandSender sender, Player player, boolean enabled) {
        PlayerSettingsDB.setWirelessBindEnabled(player.getUniqueId(), enabled);
        String key = enabled ? "wireless_redstone.bind_on" : "wireless_redstone.bind_off";
        String def = enabled
                ? "<green>✔</green> <white>Wireless redstone binding: </white><green>ON</green>"
                : "<red>❌</red> <white>Wireless redstone binding: </white><red>OFF</red>";
        send(sender, MessagesManager.getString(key, def));
        // Staff acting on another player: let the target know the state changed.
        if (player != sender) {
            send(player, MessagesManager.getString(key, def));
        }
        return true;
    }

    private boolean status(CommandSender sender, Player actor, Player player) {
        WirelessRedstoneManager manager = WirelessRedstoneManager.getInstance();
        if (manager == null) {
            CommandErrors.moduleDisabled(sender, "wireless_redstone");
            return true;
        }

        RayTraceResult hit = lookingAt(player);
        Block target = hit == null ? null : hit.getHitBlock();
        if (target == null || !WirelessRedstoneManager.isLinkable(target)) {
            send(sender, MessagesManager.getString("wireless_redstone.no_target",
                    "<red>❌ Look at a supported redstone device (lamp, observer, piston, dispenser, dropper or redstone wire).</red>"));
            return true;
        }

        double softReach = interactionReach(player);
        double hitDistance = hit.getHitPosition().distance(player.getEyeLocation().toVector());
        if (hitDistance > softReach + 1.0E-6D) {
            send(sender, MessagesManager.getString("wireless_redstone.status_out_of_range",
                            "<red>❌ That device is out of your interaction range (max <white>%reach%</white> blocks).</red>")
                    .replace("%reach%", WirelessRedstoneManager.formatDistance(softReach)));
            return true;
        }

        sendStatus(sender, actor, player, BlockPos.fromLocation(target.getLocation()), manager);
        return true;
    }

    private boolean disconnect(CommandSender sender, Player player, String[] args) {
        if (args.length < 9) {
            CommandErrors.syntaxError(sender);
            sendUsage(sender);
            return true;
        }
        WirelessRedstoneManager manager = WirelessRedstoneManager.getInstance();
        if (manager == null) {
            CommandErrors.moduleDisabled(sender, "wireless_redstone");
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
            invalidCoords(sender);
            return true;
        }
        if (!enforceReach(sender)) {
            // Console / RCON is trusted: no dimension or reach restriction.
        } else if (!world.equals(player.getWorld())) {
            send(sender, MessagesManager.getString("wireless_redstone.different_world",
                    "<red>✕ Couldn't connect to destination in another dimension.</red>"));
            return true;
        }

        BlockPos source = new BlockPos(world.getUID().toString(), sx, sy, sz);
        BlockPos target = new BlockPos(world.getUID().toString(), tx, ty, tz);
        if (enforceReach(sender) && !withinActionReach(player, source)) {
            send(sender, MessagesManager.getString("wireless_redstone.too_far",
                    "<red>✕ Destination is too far away.</red>"));
            return true;
        }

        if (!manager.getConnections(source).contains(target)) {
            send(sender, MessagesManager.getString("wireless_redstone.not_linked",
                    "<red>❌ That device is no longer connected.</red>"));
            sendStatus(sender, sender instanceof Player p ? p : null, player, source, manager);
            return true;
        }

        manager.disconnect(source, target);
        String type = deviceName(target);
        send(sender, MessagesManager.getString("wireless_redstone.disconnected",
                        "<green>✔ <white>Disconnected <yellow>%type%</yellow> at <white>%x% %y% %z%</white>.</green>")
                .replace("%type%", type)
                .replace("%x%", String.valueOf(tx))
                .replace("%y%", String.valueOf(ty))
                .replace("%z%", String.valueOf(tz)));
        sendStatus(sender, sender instanceof Player p ? p : null, player, source, manager);
        return true;
    }

    private boolean disconnectAll(CommandSender sender, Player player, String[] args) {
        // args: wirelessbind, [player,] disconnectall, worldUid, x, y, z (5 tokens
        // without the player). This used to require 7, so every valid
        // /ui wirelessbind disconnectall call failed the arity check and the
        // status screen's [Disconnect all] button only ever printed the usage line.
        int base = 2;
        if (args.length < base + 4) {
            CommandErrors.syntaxError(sender);
            sendUsage(sender);
            return true;
        }
        WirelessRedstoneManager manager = WirelessRedstoneManager.getInstance();
        if (manager == null) {
            CommandErrors.moduleDisabled(sender, "wireless_redstone");
            return true;
        }

        World world = parseWorld(args[base]);
        Integer x = parseCoord(args[base + 1]);
        Integer y = parseCoord(args[base + 2]);
        Integer z = parseCoord(args[base + 3]);
        if (world == null || x == null || y == null || z == null) {
            invalidCoords(sender);
            return true;
        }
        if (enforceReach(sender) && !world.equals(player.getWorld())) {
            send(sender, MessagesManager.getString("wireless_redstone.different_world",
                    "<red>✕ Couldn't connect to destination in another dimension.</red>"));
            return true;
        }

        BlockPos source = new BlockPos(world.getUID().toString(), x, y, z);
        if (enforceReach(sender) && !withinActionReach(player, source)) {
            send(sender, MessagesManager.getString("wireless_redstone.too_far",
                    "<red>✕ Destination is too far away.</red>"));
            return true;
        }

        int removed = manager.disconnectAll(source);
        if (removed == 0) {
            send(sender, MessagesManager.getString("wireless_redstone.not_linked",
                    "<red>❌ That device is no longer connected.</red>"));
            sendStatus(sender, sender instanceof Player p ? p : null, player, source, manager);
            return true;
        }

        send(sender, MessagesManager.getString("wireless_redstone.disconnected_all",
                        "<green>✔ <white>Disconnected <yellow>%count%</yellow> device(s).</white>")
                .replace("%count%", String.valueOf(removed)));
        sendStatus(sender, sender instanceof Player p ? p : null, player, source, manager);
        return true;
    }

    /** Reach and dimension checks apply to a player sender, never to console. */
    private static boolean enforceReach(CommandSender sender) {
        return sender instanceof Player;
    }

    // =========================
    // STATUS RENDERING
    // =========================

    private void sendStatus(CommandSender sender, Player actor, Player player,
                            BlockPos source, WirelessRedstoneManager manager) {
        List<BlockPos> connections = manager.getConnections(source);
        String worldName = worldName(source);
        String sourceType = deviceName(source);

        send(sender, MessagesManager.getString("wireless_redstone.status_header",
                "<dark_gray>────────── <white>Wireless redstone</white> <dark_gray>──────────"));
        send(sender, MessagesManager.getString("wireless_redstone.status_source",
                        "<gray>Device: <white>%type%</white> <dark_gray>at <white>%x% %y% %z%</white> <dark_gray>[<white>%world%</white>]")
                .replace("%type%", sourceType)
                .replace("%x%", String.valueOf(source.x()))
                .replace("%y%", String.valueOf(source.y()))
                .replace("%z%", String.valueOf(source.z()))
                .replace("%world%", worldName));
        send(sender, MessagesManager.getString("wireless_redstone.status_count",
                        "<gray>Connected devices: <yellow>%count%</yellow><dark_gray>/</dark_gray><white>%max%</white> <dark_gray>· link range <white>%range%</white> blocks")
                .replace("%count%", String.valueOf(connections.size()))
                .replace("%max%", String.valueOf(WirelessRedstoneManager.getMaxConnections()))
                .replace("%range%", WirelessRedstoneManager.formatDistance(WirelessRedstoneManager.getMaxDistance())));

        if (connections.isEmpty()) {
            send(sender, MessagesManager.getString("wireless_redstone.status_empty",
                    "<gray>• <white>No connected devices.</white>"));
            return;
        }

        String prefix = actionPrefix(actor, player);
        for (BlockPos target : connections) {
            String command = disconnectCommand(prefix, source, target);
            String entry = MessagesManager.getString("wireless_redstone.status_entry",
                            "<gray>• <white>%type%</white> <dark_gray>at <white>%x% %y% %z%</white> <dark_gray>(<white>%distance%</white>m)</dark_gray> <click:run_command:'%command%'><hover:show_text:'<gray>Disconnect this device</gray>'><red>[Disconnect]</red></hover></click>")
                    .replace("%type%", deviceName(target))
                    .replace("%x%", String.valueOf(target.x()))
                    .replace("%y%", String.valueOf(target.y()))
                    .replace("%z%", String.valueOf(target.z()))
                    .replace("%distance%", WirelessRedstoneManager.formatDistance(
                            WirelessRedstoneManager.distance(source, target)))
                    .replace("%command%", command);
            send(sender, entry);
        }

        String allCommand = prefix + "disconnectall " + source.worldUid()
                + " " + source.x() + " " + source.y() + " " + source.z();
        send(sender, MessagesManager.getString("wireless_redstone.status_disconnect_all",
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

    /**
     * A player acting on themselves keeps the short command; when a player or
     * console acts on someone else the clickable buttons carry the nickname so
     * they keep addressing the same target.
     */
    private String actionPrefix(Player actor, Player target) {
        if (actor != null && actor.equals(target)) {
            return "/ui wirelessbind ";
        }
        return "/ui wirelessbind " + target.getName() + " ";
    }

    private String disconnectCommand(String prefix, BlockPos source, BlockPos target) {
        return prefix + "disconnect " + source.worldUid()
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

    private void invalidCoords(CommandSender sender) {
        CommandErrors.custom(sender, ERR_INVALID_COORDS,
                MessagesManager.getString("wireless_redstone.bad_target",
                        "<red>Invalid device coordinates.</red>"));
    }

    /** Replies always carry the plugin prefix. */
    private void send(CommandSender sender, String miniMessage) {
        sender.sendMessage(MessageUtil.parse(MessageUtil.PREFIX + miniMessage));
    }
}
