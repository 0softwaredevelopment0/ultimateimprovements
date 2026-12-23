package com.ultimateimprovements.command.subcommands;

import com.ultimateimprovements.command.SubCommand;
import com.ultimateimprovements.command.loggers.CmdLogSubcommand;
import com.ultimateimprovements.command.loggers.CtplogSubcommand;
import com.ultimateimprovements.command.loggers.DeathLogSubcommand;
import com.ultimateimprovements.command.loggers.XrayLogSubcommand;
import com.ultimateimprovements.command.logs.ActionLogsCommand;
import com.ultimateimprovements.command.logs.LogsMessages;
import com.ultimateimprovements.logs.LogType;
import com.ultimateimprovements.util.MessageUtil;
import org.bukkit.command.CommandSender;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * /ui logs — unified entry point for the runtime loggers and the DB-backed
 * log viewer/exporter/purger.
 *
 * <pre>
 *   /ui logs &lt;cmd|ctp|death|xray|punish&gt; view [-t &lt;time&gt;] [-p &lt;page&gt;]
 *   /ui logs &lt;cmd|ctp|death|xray|punish&gt; export -t &lt;time&gt;
 *   /ui logs &lt;cmd|ctp|death|xray|punish&gt; purge -t &lt;time&gt;
 *   /ui logs confirm | cancel
 *   /ui logs &lt;cmd|ctp|death|xray&gt; &lt;on|off|status|list|target|add|remove&gt;
 * </pre>
 *
 * <p>The older {@code /ui log} name remains as an alias.</p>
 */
public final class LogSubcommand implements SubCommand {

    private static final List<String> TYPES = List.of("cmd", "ctp", "death", "xray", "punish");
    private static final List<String> ACTIONS = List.of("view", "export", "purge");
    private static final List<String> OTHER_ACTIONS =
            List.of("on", "off", "status", "list", "target", "add", "remove");
    private static final List<String> TIME_VALUES = List.of("30s", "5m", "1h", "12h", "1d", "7d");

    private final CtplogSubcommand ctplog = new CtplogSubcommand();
    private final CmdLogSubcommand cmdlog = new CmdLogSubcommand();
    private final DeathLogSubcommand deathlog = new DeathLogSubcommand();
    private final XrayLogSubcommand xraylog = new XrayLogSubcommand();

    @Override
    public String getName() {
        return "logs";
    }

    @Override
    public List<String> getAliases() {
        return List.of("log");
    }

    @Override
    public boolean execute(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sendUsage(sender);
            return true;
        }

        String first = args[1].toLowerCase(Locale.ROOT);
        if (first.equals("confirm")) return ActionLogsCommand.handleConfirm(sender, true);
        if (first.equals("cancel")) return ActionLogsCommand.handleConfirm(sender, false);

        LogType type = LogType.parse(first);
        if (type == null) {
            sender.sendMessage(MessageUtil.parse(LogsMessages.unknownType(args[1])));
            return true;
        }

        if (args.length >= 3) {
            String action = args[2].toLowerCase(Locale.ROOT);
            if (action.equals("view") || action.equals("export") || action.equals("purge")
                    || action.startsWith("-")) {
                return ActionLogsCommand.handle(sender, type, args);
            }
        }

        // Old logger control actions (on/off/status/list/target/add/remove).
        SubCommand delegate = loggerFor(type);
        if (delegate != null) {
            return delegate.execute(sender, shift(args));
        }
        sender.sendMessage(MessageUtil.parse(LogsMessages.usage()));
        return true;
    }

    @Override
    public List<String> tabComplete(CommandSender sender, String[] args) {
        if (args.length == 2) {
            List<String> out = new ArrayList<>(TYPES);
            out.add("confirm");
            out.add("cancel");
            return out;
        }
        LogType type = LogType.parse(args[1]);
        if (type == null) return List.of();
        if (type == LogType.PUNISH) {
            if (args.length == 3) return ACTIONS;
            String prev = args.length >= 2 ? args[args.length - 2].toLowerCase(Locale.ROOT) : "";
            if (prev.equals("-t") || prev.equals("-t:")) return TIME_VALUES;
            if (prev.equals("-p") || prev.equals("-p:")) return List.of("1");
            return args.length >= 4 ? List.of("-t", "-p") : ACTIONS;
        }
        if (args.length == 3) {
            List<String> out = new ArrayList<>(ACTIONS);
            out.addAll(OTHER_ACTIONS);
            return out;
        }
        String action = args[2].toLowerCase(Locale.ROOT);
        if (ACTIONS.contains(action) || action.startsWith("-")) {
            String prev = args[args.length - 2].toLowerCase(Locale.ROOT);
            if (prev.equals("-t") || prev.equals("-t:")) return TIME_VALUES;
            if (prev.equals("-p") || prev.equals("-p:")) return List.of("1");
            return action.equals("export") || action.equals("purge")
                    ? List.of("-t") : List.of("-t", "-p");
        }
        SubCommand delegate = loggerFor(type);
        return delegate == null ? List.of() : delegate.tabComplete(sender, shift(args));
    }

    private SubCommand loggerFor(LogType type) {
        return switch (type) {
            case CTP -> ctplog;
            case CMD -> cmdlog;
            case DEATH -> deathlog;
            case XRAY -> xraylog;
            case PUNISH -> null;
        };
    }

    /** /ui logs &lt;type&gt; … → the logger's own &lt;type&gt; … argument array. */
    private static String[] shift(String[] args) {
        String[] shifted = new String[args.length - 1];
        System.arraycopy(args, 1, shifted, 0, shifted.length);
        return shifted;
    }

    private static void sendUsage(CommandSender sender) {
        sender.sendMessage(MessageUtil.parse("<red>❌ Usage:</red> <white>/ui logs <cmd|ctp|death|xray|punish> <…></white>"));
        sender.sendMessage(MessageUtil.parse("<gray>  /ui logs <type> view [-t <time>] [-p <page>]</gray>"));
        sender.sendMessage(MessageUtil.parse("<gray>  /ui logs <type> export -t <time></gray>"));
        sender.sendMessage(MessageUtil.parse("<gray>  /ui logs <type> purge -t <time></gray>"));
        sender.sendMessage(MessageUtil.parse("<gray>  /ui logs confirm | cancel</gray>"));
        sender.sendMessage(MessageUtil.parse("<gray>  /ui logs <cmd|ctp|death|xray> <on|off|status|list|target|add|remove></gray>"));
    }
}
