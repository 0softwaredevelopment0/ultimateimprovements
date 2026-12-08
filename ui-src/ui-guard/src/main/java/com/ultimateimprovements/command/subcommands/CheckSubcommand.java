package com.ultimateimprovements.command.subcommands;

import com.ultimateimprovements.command.CommandErrors;

import com.ultimateimprovements.config.MessagesManager;
import com.ultimateimprovements.util.MessageUtil;
import com.ultimateimprovements.util.PlayerLookup;
import com.ultimateimprovements.mechanics.security.check.CheckManager;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public final class CheckSubcommand {

    private CheckSubcommand() {}

    /**
     * /ui check &lt;player&gt; — call a player in for a cheat check.
     * <p>
     * A player inspector teleports to the suspect. Console / RCON acts as the
     * inspector without a body: the suspect is frozen and told the inspector is
     * "Console"; no teleport happens.
     */
    public static boolean execute(CommandSender sender, String[] args) {
        if (!sender.hasPermission("ui.command.check")) {
            CommandErrors.noPermission(sender, "ui.command.check");
            return true;
        }

        Player inspector = sender instanceof Player p ? p : null;

        if (args.length < 2) {
            sendUsage(sender);
            return true;
        }

        String targetName = args[1];
        Player suspect = PlayerLookup.online(targetName);

        if (suspect == null || !suspect.isOnline()) {
            sender.sendMessage(MessageUtil.parse(MessagesManager.getString("general.player_not_found",
                    "<red>❌ Player</red> <yellow>%player%</yellow> <red>not found!</red>")
                    .replace("%player%", targetName)));
            return true;
        }

        if (inspector != null) {
            CheckManager.startCheck(inspector, suspect);
        } else {
            CheckManager.startConsoleCheck(sender, suspect);
        }
        return true;
    }

    /**
     * /ui uncheck [player] — finish the cheat check
     * <p>
     * Without arguments — ends the current check (force-end if the suspect is offline).
     * With an argument — ends the check of the specified player.
     * <p>
     * Console / RCON must name the player and may end a check started by itself
     * or by a player inspector; a still-online player inspector is teleported
     * back as usual.
     */
    public static boolean uncheck(CommandSender sender, String[] args) {
        if (!sender.hasPermission("ui.command.check")) {
            CommandErrors.noPermission(sender, "ui.command.check");
            return true;
        }

        Player inspector = sender instanceof Player p ? p : null;

        if (inspector == null) {
            if (args.length < 2 || args[1].isEmpty()) {
                sendUsage(sender);
                return true;
            }
            String targetName = args[1];
            Player suspect = PlayerLookup.online(targetName);
            if (suspect != null && suspect.isOnline()) {
                CheckManager.endCheckFromConsole(sender, suspect);
            } else {
                CheckManager.forceEndCheckFromConsole(sender, targetName);
            }
            return true;
        }

        // /ui uncheck (no argument) — force-end the current check
        if (args.length < 2 || args[1].isEmpty()) {
            CheckManager.forceEndCheck(inspector);
            return true;
        }

        String targetName = args[1];
        Player suspect = PlayerLookup.online(targetName);

        // If the suspect is found and online — normal end
        if (suspect != null && suspect.isOnline()) {
            CheckManager.endCheck(inspector, suspect);
            return true;
        }

        // If the suspect is offline — force-end
        inspector.sendMessage(MessageUtil.parse(
                "<yellow>⚠</yellow> <white>Player</white> <yellow>" + targetName +
                "</yellow> <white>is offline. Forcing check end...</white>"));
        CheckManager.forceEndCheck(inspector);
        return true;
    }

    private static void sendUsage(CommandSender sender) {
        sender.sendMessage(MessageUtil.parse(
                "<red>❌ Usage: </red><white>/ui check <nick></white> <gray>·</gray> "
                        + "<white>/ui uncheck [nick]</white>"));
    }
}
