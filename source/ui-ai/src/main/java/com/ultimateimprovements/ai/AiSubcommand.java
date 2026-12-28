package com.ultimateimprovements.ai;

import com.ultimateimprovements.command.SubCommand;
import org.bukkit.command.CommandSender;

import java.util.List;
import java.util.Locale;

/** {@code /ui ai} — dispatches to the AI assistant service. */
public final class AiSubcommand implements SubCommand {

    @Override
    public String getName() {
        return "ai";
    }

    @Override
    public boolean execute(CommandSender sender, String[] args) {
        return AiService.handleCommand(sender, args);
    }

    @Override
    public List<String> tabComplete(CommandSender sender, String[] args) {
        if (args.length == 2) {
            return List.of("trigger", "private", "status", "breaker", "block", "trusted");
        }
        if (args.length == 3 && args[1].equalsIgnoreCase("block")) {
            return List.of("list", "unblock", "appeal");
        }
        if (args.length == 3 && args[1].equalsIgnoreCase("trusted")) {
            return List.of("list", "add", "remove", "clear");
        }
        if (args.length == 4 && args[1].equalsIgnoreCase("trusted")
                && args[2].equalsIgnoreCase("list")) {
            List<String> pages = new java.util.ArrayList<>();
            for (int i = 1; i <= AiService.trustedListPages(); i++) pages.add(String.valueOf(i));
            return pages;
        }
        if (args.length == 4 && args[1].equalsIgnoreCase("trusted")
                && (args[2].equalsIgnoreCase("add") || args[2].equalsIgnoreCase("remove"))) {
            List<String> names = new java.util.ArrayList<>();
            if (args[2].equalsIgnoreCase("remove")) {
                names.addAll(AiService.trustedPlayerNames());
            }
            for (org.bukkit.entity.Player player : org.bukkit.Bukkit.getOnlinePlayers()) {
                if (!names.contains(player.getName())) names.add(player.getName());
            }
            return names;
        }
        if (args.length == 4 && args[1].equalsIgnoreCase("block")
                && args[2].equalsIgnoreCase("list")) {
            return List.of("-p");
        }
        if (args.length == 5 && args[1].equalsIgnoreCase("block")
                && args[2].equalsIgnoreCase("list") && args[3].equalsIgnoreCase("-p")) {
            List<String> pages = new java.util.ArrayList<>();
            for (int i = 1; i <= AiService.blockListPages(); i++) pages.add(String.valueOf(i));
            return pages;
        }
        if (args.length >= 4 && args[1].equalsIgnoreCase("block")
                && args[2].equalsIgnoreCase("unblock")) {
            if (args.length >= 5 && args[args.length - 2].equalsIgnoreCase("-t")) {
                List<String> names = new java.util.ArrayList<>();
                for (org.bukkit.entity.Player player : org.bukkit.Bukkit.getOnlinePlayers()) {
                    names.add(player.getName());
                }
                for (AiBlockManager.BlockEntry entry : AiBlockManager.list()) {
                    if (!names.contains(entry.name())) names.add(entry.name());
                }
                return names;
            }
            if (args.length >= 5 && args[args.length - 2].equalsIgnoreCase("-r")) {
                return List.of("");
            }
            return List.of("-t", "-r");
        }
        if (args.length == 3 && args[1].equalsIgnoreCase("breaker")) {
            return List.of("status", "on", "off", "on-temp", "off-temp");
        }
        if (args.length == 3 && args[1].equalsIgnoreCase("status")) {
            return List.of("list");
        }
        if (args.length == 4 && args[1].equalsIgnoreCase("status")
                && args[2].equalsIgnoreCase("list")) {
            List<String> pages = new java.util.ArrayList<>();
            for (int i = 1; i <= AiService.statusListPages(); i++) pages.add(String.valueOf(i));
            return pages;
        }
        if (args.length == 4 && args[1].equalsIgnoreCase("breaker")) {
            String action = args[2].toLowerCase(Locale.ROOT);
            if (action.equals("on") || action.equals("off")
                    || action.equals("on-temp") || action.equals("off-temp")) {
                return List.of("-t");
            }
        }
        return List.of();
    }
}
