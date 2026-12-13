package com.ultimateimprovements.command.subcommands;

import com.ultimateimprovements.command.SubCommand;
import com.ultimateimprovements.core.SubCommandInfo;
import org.bukkit.command.CommandSender;

import java.util.List;

/**
 * {@code /ui stop [confirm|undo]} — request a server shutdown with a clickable
 * chat confirmation. Players get the configured countdown; the console stops
 * the server directly.
 */
@SubCommandInfo(name = "stop")
public final class StopSubcommand implements SubCommand {

    @Override
    public String getName() {
        return "stop";
    }

    @Override
    public boolean execute(CommandSender sender, String[] args) {
        return PowerActions.execute(sender, args, false);
    }

    @Override
    public List<String> tabComplete(CommandSender sender, String[] args) {
        return args.length == 2 ? List.of("confirm", "undo") : List.of();
    }
}
