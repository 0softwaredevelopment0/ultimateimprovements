package com.ultimateimprovements.command.loggers;

import com.ultimateimprovements.command.CommandErrors;
import com.ultimateimprovements.command.SubCommand;
import com.ultimateimprovements.core.Permissions;
import com.ultimateimprovements.logs.LoggerMode;
import com.ultimateimprovements.listener.XrayLogger;
import com.ultimateimprovements.listener.XrayLogger.ChangeResult;
import com.ultimateimprovements.listener.XrayLogger.Target;
import com.ultimateimprovements.util.MessageUtil;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Handler for the X-ray ore mining logger, reachable only as
 * {@code /ui logs xray …}.
 *
 * <pre>
 *   /ui logs xray &lt;on|off&gt;                    — runtime switch (starts off)
 *   /ui logs xray status                      — target and statistics
 *   /ui logs xray list [page]                 — players currently watched
 *   /ui logs xray target &lt;console|admins|both&gt;
 *   /ui logs xray add &lt;all|player&gt;
 *   /ui logs xray remove &lt;all|player&gt;
 * </pre>
 *
 * <p>When the feature is disabled in {@code UI-Other.toml}
 * ({@code xray_logger.enabled = false}), every action answers with error
 * <b>018</b> (module disabled).</p>
 *
 * <p>Permissions: {@code ui.command.xraylog} plus one node per action
 * ({@code .toggle}, {@code .status}, {@code .list}, {@code .target},
 * {@code .add.self|other|all}, {@code .remove.self|other|all}). The log itself
 * is delivered to holders of {@code ui.xraylog.receive} (default: OP) when the
 * target includes admins.</p>
 */
public final class XrayLogSubcommand implements SubCommand {

    private static final int LIST_PAGE_SIZE = 15;

    private static final List<String> ACTIONS = List.of(
            "on", "off", "status", "list", "target", "mode", "add", "remove");

    @Override
    public String getName() {
        return "xraylog";
    }

    @Override
    public boolean execute(CommandSender sender, String[] args) {
        if (!sender.hasPermission(Permissions.CMD_XRAYLOG)) {
            CommandErrors.noPermission(sender, Permissions.CMD_XRAYLOG);
            return true;
        }

        XrayLogger manager = XrayLogger.getInstance();
        if (manager == null || !XrayLogger.isModuleEnabled()) {
            CommandErrors.moduleDisabled(sender, "xray_logger.enabled");
            return true;
        }

        if (args.length < 2) {
            sendUsage(sender);
            return true;
        }

        String action = args[1].toLowerCase(Locale.ROOT);
        return switch (action) {
            case "on" -> toggle(sender, manager, true);
            case "off" -> toggle(sender, manager, false);
            case "status" -> status(sender, manager);
            case "list" -> list(sender, manager, args);
            case "target" -> target(sender, manager, args);
            case "mode" -> mode(sender, manager, args);
            case "add" -> change(sender, manager, args, true);
            case "remove" -> change(sender, manager, args, false);
            default -> {
                sendUsage(sender);
                yield true;
            }
        };
    }

    // =========================
    // ACTIONS
    // =========================

    private static boolean toggle(CommandSender sender, XrayLogger manager, boolean on) {
        if (!sender.hasPermission(Permissions.CMD_XRAYLOG_TOGGLE)) {
            CommandErrors.noPermission(sender, Permissions.CMD_XRAYLOG_TOGGLE);
            return true;
        }
        manager.setLoggingOn(on);
        sender.sendMessage(MessageUtil.parse(on
                ? "<green>✔ <white>X-ray mining logging is now <green>enabled</green>.</white>"
                : "<green>✔ <white>X-ray mining logging is now <red>disabled</red>.</white>"));
        return true;
    }

    private static boolean status(CommandSender sender, XrayLogger manager) {
        if (!sender.hasPermission(Permissions.CMD_XRAYLOG_STATUS)) {
            CommandErrors.noPermission(sender, Permissions.CMD_XRAYLOG_STATUS);
            return true;
        }

        String state = manager.isLoggingOn()
                ? "<green>on</green>"
                : "<red>off</red>";
        String watched = manager.watchedCount() + " player(s)";
        String last = manager.getLastSessionAt() == 0
                ? "<gray>never</gray>"
                : "<white>" + formatAge(System.currentTimeMillis() - manager.getLastSessionAt())
                + "</white> <gray>ago</gray> <gray>by</gray> <yellow>"
                + escape(manager.getLastSessionPlayer() == null ? "?" : manager.getLastSessionPlayer())
                + "</yellow>";

        sender.sendMessage(MessageUtil.parse("<dark_gray>┏━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━┓</dark_gray>"));
        sender.sendMessage(MessageUtil.parse("<dark_gray>┃</dark_gray> <gold>✦</gold> <white>X-ray mining logger</white>"));
        sender.sendMessage(MessageUtil.parse("<dark_gray>┃</dark_gray>   <aqua>State:</aqua> " + state));
        sender.sendMessage(MessageUtil.parse("<dark_gray>┃</dark_gray>   <aqua>Target:</aqua> <white>"
                + manager.getTarget().id() + "</white>"));
        sender.sendMessage(MessageUtil.parse("<dark_gray>┃</dark_gray>   <aqua>Mode:</aqua> <white>"
                + manager.getMode().id() + "</white>"));
        sender.sendMessage(MessageUtil.parse("<dark_gray>┃</dark_gray>   <aqua>Watch list:</aqua> <white>"
                + watched + "</white>"));
        sender.sendMessage(MessageUtil.parse("<dark_gray>┃</dark_gray>   <aqua>Window:</aqua> <white>"
                + XrayLogger.getDurationSeconds() + "s</white>"));
        sender.sendMessage(MessageUtil.parse("<dark_gray>┃</dark_gray>   <aqua>Sessions logged:</aqua> <white>"
                + manager.getTotalSessions() + "</white>"));
        sender.sendMessage(MessageUtil.parse("<dark_gray>┃</dark_gray>   <aqua>Last session:</aqua> " + last));
        sender.sendMessage(MessageUtil.parse("<dark_gray>┗━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━┛</dark_gray>"));
        return true;
    }

    private static boolean list(CommandSender sender, XrayLogger manager, String[] args) {
        if (!sender.hasPermission(Permissions.CMD_XRAYLOG_LIST)) {
            CommandErrors.noPermission(sender, Permissions.CMD_XRAYLOG_LIST);
            return true;
        }

        List<String> names = manager.watchedNames();
        sender.sendMessage(MessageUtil.parse("<dark_gray>┏━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━┓</dark_gray>"));
        sender.sendMessage(MessageUtil.parse("<dark_gray>┃</dark_gray> <gold>✦</gold> <white>X-ray watch list</white>"
                + " <gray>(" + manager.getMode().id() + ")</gray>"));

        if (names.isEmpty()) {
            sender.sendMessage(MessageUtil.parse("<dark_gray>┃</dark_gray>   <gray>"
                    + "The watch list is empty."
                    + "</gray>"));
            sender.sendMessage(MessageUtil.parse("<dark_gray>┗━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━┛</dark_gray>"));
            return true;
        }

        int pages = (names.size() + LIST_PAGE_SIZE - 1) / LIST_PAGE_SIZE;
        int page = parsePage(args.length >= 3 ? args[2] : null, pages);
        int from = (page - 1) * LIST_PAGE_SIZE;
        int to = Math.min(names.size(), from + LIST_PAGE_SIZE);

        for (int i = from; i < to; i++) {
            sender.sendMessage(MessageUtil.parse("<dark_gray>┃</dark_gray>   <gray>" + (i + 1) + ".</gray> <yellow>"
                    + escape(names.get(i)) + "</yellow>"));
        }
        sender.sendMessage(MessageUtil.parse("<dark_gray>┃</dark_gray>   <gray>Page " + page + "/" + pages
                + " — " + names.size() + " player(s)</gray>"));
        sender.sendMessage(MessageUtil.parse("<dark_gray>┗━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━┛</dark_gray>"));
        return true;
    }

    private static boolean target(CommandSender sender, XrayLogger manager, String[] args) {
        if (!sender.hasPermission(Permissions.CMD_XRAYLOG_TARGET)) {
            CommandErrors.noPermission(sender, Permissions.CMD_XRAYLOG_TARGET);
            return true;
        }
        if (args.length < 3) {
            sender.sendMessage(MessageUtil.parse("<red>❌ Usage: </red><white>/ui logs xray target <console|admins|both></white>"));
            return true;
        }
        Target parsed = Target.parse(args[2]);
        if (parsed == null) {
            sender.sendMessage(MessageUtil.parse("<red>❌ Unknown target: </red><yellow>" + escape(args[2])
                    + "</yellow><gray>. Use console, admins or both.</gray>"));
            return true;
        }
        manager.setTarget(parsed);
        sender.sendMessage(MessageUtil.parse("<green>✔ <white>X-ray log target set to </white><yellow>"
                + parsed.id() + "</yellow><white>.</white>"));
        return true;
    }

    private static boolean mode(CommandSender sender, XrayLogger manager, String[] args) {
        if (!sender.hasPermission(Permissions.CMD_XRAYLOG_MODE)) {
            CommandErrors.noPermission(sender, Permissions.CMD_XRAYLOG_MODE);
            return true;
        }
        if (args.length < 3) {
            sender.sendMessage(MessageUtil.parse("<red>❌ Usage: </red><white>/ui logs xray mode <whitelist|blacklist></white>"));
            return true;
        }
        LoggerMode parsed = LoggerMode.parse(args[2]);
        if (parsed == null) {
            sender.sendMessage(MessageUtil.parse("<red>❌ Unknown mode: </red><yellow>" + escape(args[2])
                    + "</yellow><gray>. Use whitelist or blacklist.</gray>"));
            return true;
        }
        manager.setMode(parsed);
        sender.sendMessage(MessageUtil.parse("<green>✔ <white>X-ray log mode set to </white><yellow>"
                + parsed.id() + "</yellow><white>.</white>"));
        return true;
    }

    private static boolean change(CommandSender sender, XrayLogger manager,
                                  String[] args, boolean add) {
        if (args.length < 3) {
            sender.sendMessage(MessageUtil.parse("<red>❌ Usage: </red><white>/ui logs xray "
                    + (add ? "add" : "remove") + " <all|player></white>"));
            return true;
        }

        String who = args[2];
        boolean all = who.equalsIgnoreCase("all");
        String permission;
        if (all) {
            permission = add ? Permissions.CMD_XRAYLOG_ADD_ALL : Permissions.CMD_XRAYLOG_REMOVE_ALL;
        } else if (sender instanceof Player player
                && who.equalsIgnoreCase(player.getName())) {
            permission = add ? Permissions.CMD_XRAYLOG_ADD_SELF : Permissions.CMD_XRAYLOG_REMOVE_SELF;
        } else {
            permission = add ? Permissions.CMD_XRAYLOG_ADD_OTHER : Permissions.CMD_XRAYLOG_REMOVE_OTHER;
        }
        if (!sender.hasPermission(permission)) {
            String umbrella = add ? Permissions.CMD_XRAYLOG_ADD : Permissions.CMD_XRAYLOG_REMOVE;
            if (!sender.hasPermission(umbrella)) {
                CommandErrors.noPermission(sender, permission);
                return true;
            }
        }

        if (all) {
            if (add) {
                manager.addAll();
                sender.sendMessage(MessageUtil.parse(
                        "<green>✔ <white>Now watching <green>every online player</green>.</white>"));
            } else {
                manager.removeAll();
                sender.sendMessage(MessageUtil.parse(
                        "<green>✔ <white>The X-ray watch list is now empty.</white>"));
            }
            return true;
        }

        ChangeResult result = add ? manager.addPlayer(who) : manager.removePlayer(who);
        switch (result) {
            case OK -> sender.sendMessage(MessageUtil.parse("<green>✔ <white>"
                    + (add ? "Added" : "Removed") + " </white><yellow>" + escape(who)
                    + "</yellow> <white>" + (add ? "to" : "from") + " the X-ray watch list.</white>"));
            case ALREADY -> sender.sendMessage(MessageUtil.parse("<yellow>⚠ <yellow>" + escape(who)
                    + "</yellow> <white>is already on the X-ray watch list.</white>"));
            case NOT_LISTED -> sender.sendMessage(MessageUtil.parse("<yellow>⚠ <yellow>" + escape(who)
                    + "</yellow> <white>is not on the X-ray watch list.</white>"));
            case NOT_FOUND -> sender.sendMessage(MessageUtil.parse("<red>❌ Player </red><yellow>"
                    + escape(who) + "</yellow><red> was not found online or in the server cache.</red>"));
            default -> sender.sendMessage(MessageUtil.parse("<red>❌ Could not "
                    + (add ? "add" : "remove") + " </red><yellow>" + escape(who) + "</yellow><red>.</red>"));
        }
        return true;
    }

    // =========================
    // HELPERS
    // =========================

    private static void sendUsage(CommandSender sender) {
        sender.sendMessage(MessageUtil.parse("<red>❌ Usage:</red> <white>/ui logs xray <on|off|status|list|target|mode|add|remove></white>"));
        sender.sendMessage(MessageUtil.parse("<gray>  /ui logs xray on|off</gray> <dark_gray>—</dark_gray> <gray>runtime switch (starts off)</gray>"));
        sender.sendMessage(MessageUtil.parse("<gray>  /ui logs xray status</gray> <dark_gray>—</dark_gray> <gray>target, mode and statistics</gray>"));
        sender.sendMessage(MessageUtil.parse("<gray>  /ui logs xray list [page]</gray> <dark_gray>—</dark_gray> <gray>players on the watch list</gray>"));
        sender.sendMessage(MessageUtil.parse("<gray>  /ui logs xray target <console|admins|both></gray>"));
        sender.sendMessage(MessageUtil.parse("<gray>  /ui logs xray mode <whitelist|blacklist></gray>"));
        sender.sendMessage(MessageUtil.parse("<gray>  /ui logs xray add|remove <all|player></gray>"));
    }

    private static int parsePage(String raw, int pages) {
        if (raw == null) return 1;
        try {
            int page = Integer.parseInt(raw);
            return Math.max(1, Math.min(page, pages));
        } catch (NumberFormatException e) {
            return 1;
        }
    }

    private static String formatAge(long millis) {
        long seconds = Math.max(0, millis / 1000);
        if (seconds < 60) return seconds + "s";
        long minutes = seconds / 60;
        if (minutes < 60) return minutes + "m";
        long hours = minutes / 60;
        if (hours < 24) return hours + "h";
        return (hours / 24) + "d";
    }

    private static String escape(String text) {
        if (text == null) return "";
        return text.replace("\\", "\\\\")
                .replace("<", "\\<")
                .replace(">", "\\>")
                .replace("\u00A7", "");
    }

    @Override
    public List<String> tabComplete(CommandSender sender, String[] args) {
        if (args.length == 2) {
            return ACTIONS;
        }
        if (args.length == 3) {
            String action = args[1].toLowerCase(Locale.ROOT);
            if (action.equals("target")) {
                return List.of("console", "admins", "both");
            }
            if (action.equals("mode")) {
                return List.of("whitelist", "blacklist");
            }
            if (action.equals("add") || action.equals("remove")) {
                List<String> names = new ArrayList<>();
                names.add("all");
                for (Player player : Bukkit.getOnlinePlayers()) names.add(player.getName());
                return names;
            }
        }
        return List.of();
    }
}
