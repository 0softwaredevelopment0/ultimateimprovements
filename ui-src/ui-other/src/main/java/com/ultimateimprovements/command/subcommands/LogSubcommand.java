package com.ultimateimprovements.command.subcommands;

import com.ultimateimprovements.command.SubCommand;
import com.ultimateimprovements.command.loggers.CmdLogSubcommand;
import com.ultimateimprovements.command.loggers.CtplogSubcommand;
import com.ultimateimprovements.command.loggers.DeathLogSubcommand;
import com.ultimateimprovements.command.loggers.XrayLogSubcommand;
import com.ultimateimprovements.util.MessageUtil;
import org.bukkit.command.CommandSender;

import java.util.List;
import java.util.Locale;

/**
 * /ui log — unified entry point for the runtime loggers.
 *
 * <pre>
 *   /ui log ctp &lt;…&gt;   — creative-tab packet logger
 *   /ui log cmd &lt;…&gt;   — player command logger
 *   /ui log death &lt;…&gt; — watched-player death logger
 *   /ui log xray &lt;…&gt;  — watched-player ore mining (xray) logger
 * </pre>
 *
 * <p>This is a router only: every action checks the permission nodes of the
 * selected logger, so no extra {@code ui.command.log} gate is involved. The
 * loggers no longer have standalone {@code /ui ctplog}, {@code /ui cmdlog} or
 * {@code /ui deathlog} entry points.</p>
 */
public final class LogSubcommand implements SubCommand {

    private static final List<String> LOGGERS = List.of("ctp", "cmd", "death", "xray");

    private final CtplogSubcommand ctplog = new CtplogSubcommand();
    private final CmdLogSubcommand cmdlog = new CmdLogSubcommand();
    private final DeathLogSubcommand deathlog = new DeathLogSubcommand();
    private final XrayLogSubcommand xraylog = new XrayLogSubcommand();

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
            case "ctp", "ct" -> ctplog;
            case "cmd", "command" -> cmdlog;
            case "death", "deaths" -> deathlog;
            case "xray", "x-ray", "xraylog" -> xraylog;
            default -> null;
        };
    }

    private static void sendUsage(CommandSender sender) {
        sender.sendMessage(MessageUtil.parse("<red>❌ Usage:</red> <white>/ui log <ctp|cmd|death|xray> <…></white>"));
        sender.sendMessage(MessageUtil.parse("<gray>  /ui log ctp <on|off|status|list|target|add|remove></gray>"
                + " <dark_gray>—</dark_gray> <gray>creative-tab packet logger</gray>"));
        sender.sendMessage(MessageUtil.parse("<gray>  /ui log cmd <on|off|status|list|target|add|remove></gray>"
                + " <dark_gray>—</dark_gray> <gray>player command logger</gray>"));
        sender.sendMessage(MessageUtil.parse("<gray>  /ui log death <on|off|status|list|target|add|remove></gray>"
                + " <dark_gray>—</dark_gray> <gray>watched-player death logger</gray>"));
        sender.sendMessage(MessageUtil.parse("<gray>  /ui log xray <on|off|status|list|target|add|remove></gray>"
                + " <dark_gray>—</dark_gray> <gray>watched-player ore mining logger</gray>"));
    }
}
