package com.ultimateimprovements.command.subcommands;

import com.ultimateimprovements.command.CommandErrors;
import com.ultimateimprovements.config.MessagesManager;
import com.ultimateimprovements.mechanics.environment.radiation.RadiationManager;
import com.ultimateimprovements.util.MessageUtil;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.Locale;

public final class RadiationSubcommand {

    private RadiationSubcommand() {}

    public static boolean execute(CommandSender sender, String[] args) {
        String sub = args[0].toLowerCase(Locale.ROOT);

        if (sub.equals("setrad")) {
            if (sender instanceof Player p && !p.hasPermission("ui.command.setrad")) {
                CommandErrors.noPermission(p, "ui.command.setrad"); return true;
            }
            if (args.length < 3) {
                sender.sendMessage(MessageUtil.parse(MessagesManager.getString(
                        "radiation.setrad_usage",
                        "<dark_red>❌ <red>Usage: <white>/ui setrad <gray><player> <value>")));
                return true;
            }
            @SuppressWarnings("deprecation")
            Player target = Bukkit.getPlayer(args[1]);
            if (target == null) {
                sender.sendMessage(MessageUtil.parse(MessagesManager.getString(
                        "radiation.setrad_player_not_found",
                        "<dark_red>❌ <red>Player <yellow>%player%<red> is offline or not exist!")
                        .replace("%player%", args[1])));
                return true;
            }
            try {
                double value = Double.parseDouble(args[2]);
                if (value < 0 || !Double.isFinite(value)) {
                    sender.sendMessage(MessageUtil.parse(MessagesManager.getString(
                            "radiation.setrad_value_positive",
                            "<dark_red>❌ <red>Radiation value must be a positive number!")));
                    return true;
                }
                RadiationManager.setRadiation(target, value);
                double roentgen = value / 100.0;
                sender.sendMessage(MessageUtil.parse(MessagesManager.getString(
                        "radiation.setrad_success",
                        "<green>✔ <white>Player radiation <yellow>%player%<white> was set to <yellow>%value% <gray>(<white>%roentgen% r/h<gray>)")
                        .replace("%player%", args[1])
                        .replace("%value%", args[2])
                        .replace("%roentgen%", String.format(Locale.US, "%.2f", roentgen))));
            } catch (NumberFormatException e) {
                sender.sendMessage(MessageUtil.parse(MessagesManager.getString(
                        "radiation.setrad_invalid_number",
                        "<dark_red>❌ <red>Incorrect value: <white>%value%")
                        .replace("%value%", args[2])));
            }
            return true;
        }
        return false;
    }
}
