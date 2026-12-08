package com.ultimateimprovements.command.subcommands;

import com.ultimateimprovements.command.SubCommand;
import com.ultimateimprovements.util.MessageUtil;
import org.bukkit.command.CommandSender;

import java.util.List;
import java.util.Locale;

/**
 * /ui log — unified entry point for the runtime loggers.
 *
 * <pre>
 *   /ui log ctp &lt;…&gt;   — creative-tab packet logger (same as /ui ctplog)
 *   /ui log cmd &lt;…&gt;   — player command logger (same as /ui cmdlog)
 *   /ui log death &lt;…&gt; — watched-player death logger (same as /ui deathlog)
 * </pre>
 *
 * <p>This is a router only: every action checks the permission nodes of the
 * selected logger, so no extra {@code ui.command.log} gate is involved. The
 * legacy {@code /ui ctplog} and {@code /ui cmdlog} entry points keep working
 * unchanged.</p>
 */
public final class LogSubcommand implements SubCommand {

    private static final List<String> LOGGERS = List.of("ctp", "cmd", "death");

    private final CtplogSubcommand ctplog = new CtplogSubcommand();
    private final CmdLogSubcommand cmdlog = new CmdLogSubcommand();
    private final DeathLogSubcommand deathlog = new DeathLogSubcommand();

    @Override
    public String getName() {
        return "log";
    }

    @Override
    public boolean execute(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sendUsage(sender);
            return true;
        }

        SubCommand delegate = resolve(args[1]);
        if (delegate == null) {
            sendUsage(sender);
            return true;
        }

        return delegate.execute(sender, shift(args));
    }

    @Override
    public List<String> tabComplete(CommandSender sender, String[] args) {
        if (args.length == 2) {
            return LOGGERS;
        }
        SubCommand delegate = resolve(args[1]);
        return delegate == null ? List.of() : delegate.tabComplete(sender, shift(args));
    }

    /** /ui log &lt;logger&gt; … → the logger's own /ui &lt;logger&gt; … argument array. */
    private static String[] shift(String[] args) {
        String[] shifted = new String[args.length - 1];
        System.arraycopy(args, 1, shifted, 0, shifted.length);
        return shifted;
    }

    private SubCommand resolve(String raw) {
        return switch (raw.toLowerCase(Locale.ROOT)) {
            case "ctp", "ct", "ctplog" -> ctplog;
            case "cmd", "command", "cmdlog" -> cmdlog;
            case "death", "deaths", "deathlog" -> deathlog;
            default -> null;
        };
    }

    private static void sendUsage(CommandSender sender) {
        sender.sendMessage(MessageUtil.parse("<red>❌ Usage:</red> <white>/ui log <ctp|cmd|death> <…></white>"));
        sender.sendMessage(MessageUtil.parse("<gray>  /ui log ctp <on|off|status|list|target|add|remove></gray>"
                + " <dark_gray>—</dark_gray> <gray>creative-tab packet logger</gray>"));
        sender.sendMessage(MessageUtil.parse("<gray>  /ui log cmd <on|off|status|list|target|add|remove></gray>"
                + " <dark_gray>—</dark_gray> <gray>player command logger</gray>"));
        sender.sendMessage(MessageUtil.parse("<gray>  /ui log death <on|off|status|list|target|add|remove></gray>"
                + " <dark_gray>—</dark_gray> <gray>watched-player death logger</gray>"));
    }
}
