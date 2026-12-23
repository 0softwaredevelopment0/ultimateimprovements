package com.ultimateimprovements.command.subcommands;

import com.ultimateimprovements.command.SubCommand;
import com.ultimateimprovements.core.SubCommandInfo;
import org.bukkit.command.CommandSender;

import java.util.List;

/**
 * {@code /ui restart [confirm|cancel|undo]} — request a server restart with a
 * clickable chat confirmation for players. The console gets a plain-text
 * confirmation prompt and must run {@code /ui restart confirm} within the
 * configured timeout.
 */
@SubCommandInfo(name = "restart")
public final class RestartSubcommand implements SubCommand {

    @Override
    public String getName() {
        return "restart";
    }

    @Override
    public boolean execute(CommandSender sender, String[] args) {
        return PowerActions.execute(sender, args, true);
    }

    @Override
    public List<String> tabComplete(CommandSender sender, String[] args) {
        return args.length == 2 ? List.of("confirm", "undo") : List.of();
    }
}
