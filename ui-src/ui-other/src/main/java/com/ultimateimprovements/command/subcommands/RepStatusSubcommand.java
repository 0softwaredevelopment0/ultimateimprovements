package com.ultimateimprovements.command.subcommands;

import com.ultimateimprovements.command.CommandErrors;

import com.ultimateimprovements.config.MessagesManager;
import com.ultimateimprovements.report.ReportManager;
import com.ultimateimprovements.report.ReportManager.ReportData;
import com.ultimateimprovements.util.MessageUtil;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/**
 * Handles /ui repstatus — checks the status of your own report.
 */
public final class RepStatusSubcommand {

    private RepStatusSubcommand() {}

    public static boolean execute(CommandSender sender, String[] args) {
        if (!sender.hasPermission("ui.command.repstatus")) {
            CommandErrors.noPermission(sender, "ui.command.repstatus");
            return true;
        }

        String targetUuid;
        String targetLabel;
        if (args.length >= 2) {
            // /ui repstatus <player> — admin/console form.
            if (!sender.hasPermission("ui.command.reports")) {
                CommandErrors.noPermission(sender, "ui.command.reports");
                return true;
            }
            @SuppressWarnings("deprecation")
            org.bukkit.OfflinePlayer target = org.bukkit.Bukkit.getOfflinePlayer(args[1]);
            targetUuid = target.getUniqueId().toString();
            targetLabel = target.getName() != null ? target.getName() : args[1];
        } else {
            if (!(sender instanceof Player player)) {
                CommandErrors.playerOnly(sender);
                sender.sendMessage(MessageUtil.parse("<gray>Console form: </gray><white>/ui repstatus <player></white>"));
                return true;
            }
            targetUuid = player.getUniqueId().toString();
            targetLabel = player.getName();
        }

        ReportData report = ReportManager.getActiveReport(targetUuid);
        if (report == null) {
            sender.sendMessage(MessageUtil.parse(
                    MessagesManager.getString("report.no_active_report",
                            "<yellow>✦</yellow> <white>You have no active reports.</white>")));
            return true;
        }

        String timeLeft = ReportManager.formatTimeLeft(report.expiresAt);

        sender.sendMessage(MessageUtil.parse(
                "<gray>═══ <white>Report Status</white> ═══</gray>"));
        sender.sendMessage(MessageUtil.parse(
                "<gray>Player: </gray><white>" + targetLabel + "</white>"));
        sender.sendMessage(MessageUtil.parse(
                "<gray>Reported: </gray><white>" + report.reportedName + "</white>"));
        sender.sendMessage(MessageUtil.parse(
                "<gray>Reason: </gray><white>" + report.reason + "</white>"));
        if (report.status.equals("pending")) {
            sender.sendMessage(MessageUtil.parse(
                    "<gray>Status: </gray><yellow>Pending</yellow>"));
            sender.sendMessage(MessageUtil.parse(
                    "<gray>Expires: </gray><white>" + timeLeft + "</white>"));
        }

        return true;
    }
}
