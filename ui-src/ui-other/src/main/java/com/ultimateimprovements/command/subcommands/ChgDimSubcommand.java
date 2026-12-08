package com.ultimateimprovements.command.subcommands;

import com.ultimateimprovements.command.CommandErrors;

import com.ultimateimprovements.command.ChgDimCommand;
import com.ultimateimprovements.command.ChgDimDialogScreen;
import com.ultimateimprovements.config.MessagesManager;
import com.ultimateimprovements.core.Permissions;
import com.ultimateimprovements.util.MessageUtil;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public final class ChgDimSubcommand {

    private ChgDimSubcommand() {}

    public static boolean execute(CommandSender sender, String[] args) {
        if (!sender.hasPermission(Permissions.CMD_CHANGEDIMMENSION)) {
            CommandErrors.noPermission(sender, Permissions.CMD_CHANGEDIMMENSION);
            return true;
        }

        // Text form: /ui changedimmension <world> [player] (console must name the player).
        if (args.length >= 2) {
            Player target;
            if (args.length >= 3) {
                target = org.bukkit.Bukkit.getPlayerExact(args[2]);
                if (target == null) {
                    sender.sendMessage(MessageUtil.parse("<red>❌ Player</red> <yellow>" + args[2] + "</yellow> <red>not found or not online!</red>"));
                    return true;
                }
            } else if (sender instanceof Player self) {
                target = self;
            } else {
                sender.sendMessage(MessageUtil.parse("<gray>Console form: </gray><white>/ui changedimmension <world> <player></white>"));
                return true;
            }

            String worldName = args[1];
            if (sender instanceof Player && !sender.hasPermission(Permissions.CMD_CHANGEDIMMENSION + "." + worldName)) {
                CommandErrors.noPermission(sender, Permissions.CMD_CHANGEDIMMENSION + "." + worldName);
                return true;
            }
            if (ChgDimCommand.teleport(target, worldName) && !sender.equals(target)) {
                sender.sendMessage(MessageUtil.parse("<green>✔</green> <white>Teleported</white> <yellow>"
                        + target.getName() + "</yellow> <white>to</white> <yellow>" + worldName + "</yellow><white>.</white>"));
            }
            return true;
        }

        if (!(sender instanceof Player player)) {
            CommandErrors.playerOnly(sender);
            sender.sendMessage(MessageUtil.parse("<gray>Console form: </gray><white>/ui changedimmension <world> <player></white>"));
            return true;
        }
        // Open a Custom Screen (Dialog) to enter the world name
        ChgDimDialogScreen.open(player);
        return true;
    }
}
