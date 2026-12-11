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
            return List.of("trigger", "private", "breaker");
        }
        if (args.length == 3 && args[1].equalsIgnoreCase("breaker")) {
            return List.of("status", "on", "off", "on-temp", "off-temp");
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
