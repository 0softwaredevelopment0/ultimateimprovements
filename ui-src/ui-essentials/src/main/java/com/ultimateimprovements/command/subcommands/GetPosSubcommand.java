package com.ultimateimprovements.command.subcommands;

import com.ultimateimprovements.command.CommandErrors;

import com.ultimateimprovements.command.GetPosDialogScreen;
import com.ultimateimprovements.command.SubCommand;
import com.ultimateimprovements.util.MessageUtil;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/**
 * /ui getpos — opens a dialog to fetch a player's coordinates and world.
 * <p>
 * Works like /ui askpos: no arguments needed — the command opens a dialog with a
 * nickname field and ✔ Get / ❌ Cancel buttons. On ✔ Get the target's world and
 * coordinates are printed to the sender's chat. The dialog uses
 * {@code DialogAction.CLOSE}, so there is no ~4 second "Waiting for server…" hang
 * after a button click.
 * <p>
 * Permission: {@code ui.command.getpos} (registered in {@code Permissions} — in code, not plugin.yml).
 */
public final class GetPosSubcommand implements SubCommand {

    private static final String PERMISSION = "ui.command.getpos";

    @Override
    public String getName() {
        return "getpos";
    }

    @Override
    public boolean execute(CommandSender sender, String[] args) {
        if (!sender.hasPermission(PERMISSION)) {
            CommandErrors.noPermission(sender, PERMISSION);
            return true;
        }

        // /ui getpos <player> — direct lookup (also the console form).
        if (args.length >= 2) {
            Player target = Bukkit.getPlayerExact(args[1]);
            if (target == null) {
                sender.sendMessage(MessageUtil.parse("<red>❌ Player</red> <yellow>" + args[1] + "</yellow> <red>not found or not online!</red>"));
                return true;
            }
            showPosition(sender, target);
            return true;
        }

        if (!(sender instanceof Player player)) {
            CommandErrors.playerOnly(sender);
            sender.sendMessage(MessageUtil.parse("<gray>Console form: </gray><white>/ui getpos <player></white>"));
            return true;
        }

        GetPosDialogScreen.openRequest(player);
        return true;
    }

    /**
     * Prints the target's world and coordinates to the sender's chat.
     * Called from {@link GetPosDialogHandler} when the ✔ Get button is clicked.
     */
    public static void showPosition(CommandSender sender, Player target) {
        Location loc = target.getLocation();
        World world = loc.getWorld();
        String worldName = world != null ? world.getName() : "unknown";
        int x = loc.getBlockX();
        int y = loc.getBlockY();
        int z = loc.getBlockZ();

        sender.sendMessage("");
        sender.sendMessage(MessageUtil.parse("<gold>═══════════════════════════════════</gold>"));
        sender.sendMessage(MessageUtil.parse("<gold>  ✦ </gold><green>Coordinates</green>"));
        sender.sendMessage(MessageUtil.parse("<gold>═══════════════════════════════════</gold>"));
        sender.sendMessage(MessageUtil.parse("<gray>Player: </gray><yellow>" + target.getName() + "</yellow>"));
        sender.sendMessage(MessageUtil.parse("<gray>World: </gray><white>" + worldName + "</white>"));
        sender.sendMessage(MessageUtil.parse("<gray>Coordinates: </gray><white>" + x + " / " + y + " / " + z + "</white>"));
        sender.sendMessage(MessageUtil.parse("<gold>═══════════════════════════════════</gold>"));
        sender.sendMessage("");
    }
}
