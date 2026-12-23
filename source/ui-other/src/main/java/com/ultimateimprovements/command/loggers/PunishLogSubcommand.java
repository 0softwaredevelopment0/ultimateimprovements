package com.ultimateimprovements.command.loggers;

import com.ultimateimprovements.command.CommandErrors;
import com.ultimateimprovements.command.SubCommand;
import com.ultimateimprovements.core.Permissions;
import com.ultimateimprovements.logs.LoggerMode;
import com.ultimateimprovements.punish.PunishLogger;
import com.ultimateimprovements.punish.PunishLogger.ChangeResult;
import com.ultimateimprovements.punish.PunishLogger.Target;
import com.ultimateimprovements.util.MessageUtil;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Handler for the punishment logger, reachable only as
 * {@code /ui logs punish …}.
 *
 * <pre>
 *   /ui logs punish &lt;on|off&gt;                    — runtime switch (enabled by default)
 *   /ui logs punish status                      — target, mode and statistics
 *   /ui logs punish list [page]                 — players on the watch list
 *   /ui logs punish target &lt;console|admins|both&gt;
 *   /ui logs punish mode &lt;whitelist|blacklist&gt;
 *   /ui logs punish add &lt;all|player&gt;
 *   /ui logs punish remove &lt;all|player&gt;
 * </pre>
 *
 * <p>Defaults differ from the other loggers: enabled, target {@code both} and
 * mode {@code blacklist} with an empty list, so every punishment is logged
 * until configured otherwise.</p>
 */
public final class PunishLogSubcommand implements SubCommand {

    private static final int LIST_PAGE_SIZE = 15;

    private static final List<String> ACTIONS = List.of(
            "on", "off", "status", "list", "target", "mode", "add", "remove");

    @Override
    public String getName() {
        return "punishlog";
    }

    @Override
    public boolean execute(CommandSender sender, String[] args) {
        if (!sender.hasPermission(Permissions.CMD_PUNISHLOG)) {
            CommandErrors.noPermission(sender, Permissions.CMD_PUNISHLOG);
            return true;
        }

        PunishLogger manager = PunishLogger.getInstance();
        if (manager == null || !PunishLogger.isModuleEnabled()) {
            CommandErrors.moduleDisabled(sender, "punish_logger.enabled");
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

    private static boolean toggle(CommandSender sender, PunishLogger manager, boolean on) {
        if (!sender.hasPermission(Permissions.CMD_PUNISHLOG_TOGGLE)) {
            CommandErrors.noPermission(sender, Permissions.CMD_PUNISHLOG_TOGGLE);
            return true;
        }
        manager.setLoggingOn(on);
        sender.sendMessage(MessageUtil.parse(on
                ? "<green>✔ <white>Punishment logging is now <green>enabled</green>.</white>"
                : "<green>✔ <white>Punishment logging is now <red>disabled</red>.</white>"));
        return true;
    }

    private static boolean status(CommandSender sender, PunishLogger manager) {
        if (!sender.hasPermission(Permissions.CMD_PUNISHLOG_STATUS)) {
            CommandErrors.noPermission(sender, Permissions.CMD_PUNISHLOG_STATUS);
            return true;
        }

        String state = manager.isLoggingOn()
                ? "<green>on</green>"
                : "<red>off</red>";
        String watched = manager.watchedCount() + " player(s)";
        String last = manager.getLastEventAt() == 0
                ? "<gray>never</gray>"
                : "<white>" + formatAge(System.currentTimeMillis() - manager.getLastEventAt())
                + "</white> <gray>ago</gray> <gray>by</gray> <yellow>"
                + escape(manager.getLastEventPlayer() == null ? "?" : manager.getLastEventPlayer())
                + "</yellow>";

        sender.sendMessage(MessageUtil.parse("<dark_gray>┏━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━┓</dark_gray>"));
        sender.sendMessage(MessageUtil.parse("<dark_gray>┃</dark_gray> <gold>✦</gold> <white>Punishment logger</white>"));
        sender.sendMessage(MessageUtil.parse("<dark_gray>┃</dark_gray>   <aqua>State:</aqua> " + state));
        sender.sendMessage(MessageUtil.parse("<dark_gray>┃</dark_gray>   <aqua>Target:</aqua> <white>"
                + manager.getTarget().id() + "</white>"));
        sender.sendMessage(MessageUtil.parse("<dark_gray>┃</dark_gray>   <aqua>Mode:</aqua> <white>"
                + manager.getMode().id() + "</white>"));
        sender.sendMessage(MessageUtil.parse("<dark_gray>┃</dark_gray>   <aqua>Watch list:</aqua> <white>"
                + watched + "</white>"));
        sender.sendMessage(MessageUtil.parse("<dark_gray>┃</dark_gray>   <aqua>Events logged:</aqua> <white>"
                + manager.getTotalEvents() + "</white>"));
        sender.sendMessage(MessageUtil.parse("<dark_gray>┃</dark_gray>   <aqua>Last event:</aqua> " + last));
        sender.sendMessage(MessageUtil.parse("<dark_gray>┗━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━┛</dark_gray>"));
        return true;
    }

    private static boolean list(CommandSender sender, PunishLogger manager, String[] args) {
        if (!sender.hasPermission(Permissions.CMD_PUNISHLOG_LIST)) {
            CommandErrors.noPermission(sender, Permissions.CMD_PUNISHLOG_LIST);
            return true;
        }

        List<String> names = manager.watchedNames();
        sender.sendMessage(MessageUtil.parse("<dark_gray>┏━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━┓</dark_gray>"));
        sender.sendMessage(MessageUtil.parse("<dark_gray>┃</dark_gray> <gold>✦</gold> <white>Punish watch list</white>"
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

    private static boolean target(CommandSender sender, PunishLogger manager, String[] args) {
        if (!sender.hasPermission(Permissions.CMD_PUNISHLOG_TARGET)) {
            CommandErrors.noPermission(sender, Permissions.CMD_PUNISHLOG_TARGET);
            return true;
        }
        if (args.length < 3) {
            sender.sendMessage(MessageUtil.parse("<red>❌ Usage: </red><white>/ui logs punish target <console|admins|both></white>"));
            return true;
        }
        Target parsed = Target.parse(args[2]);
        if (parsed == null) {
            sender.sendMessage(MessageUtil.parse("<red>❌ Unknown target: </red><yellow>" + escape(args[2])
                    + "</yellow><gray>. Use console, admins or both.</gray>"));
            return true;
        }
        manager.setTarget(parsed);
        sender.sendMessage(MessageUtil.parse("<green>✔ <white>Punish log target set to </white><yellow>"
                + parsed.id() + "</yellow><white>.</white>"));
        return true;
    }

    private static boolean mode(CommandSender sender, PunishLogger manager, String[] args) {
        if (!sender.hasPermission(Permissions.CMD_PUNISHLOG_MODE)) {
            CommandErrors.noPermission(sender, Permissions.CMD_PUNISHLOG_MODE);
            return true;
        }
        if (args.length < 3) {
            sender.sendMessage(MessageUtil.parse("<red>❌ Usage: </red><white>/ui logs punish mode <whitelist|blacklist></white>"));
            return true;
        }
        LoggerMode parsed = LoggerMode.parse(args[2]);
        if (parsed == null) {
            sender.sendMessage(MessageUtil.parse("<red>❌ Unknown mode: </red><yellow>" + escape(args[2])
                    + "</yellow><gray>. Use whitelist or blacklist.</gray>"));
            return true;
        }
        manager.setMode(parsed);
        sender.sendMessage(MessageUtil.parse("<green>✔ <white>Punish log mode set to </white><yellow>"
                + parsed.id() + "</yellow><white>.</white>"));
        return true;
    }

    private static boolean change(CommandSender sender, PunishLogger manager,
                                  String[] args, boolean add) {
        if (args.length < 3) {
            sender.sendMessage(MessageUtil.parse("<red>❌ Usage: </red><white>/ui logs punish "
                    + (add ? "add" : "remove") + " <all|player></white>"));
            return true;
        }

        String who = args[2];
        boolean all = who.equalsIgnoreCase("all");
        String permission;
        if (all) {
            permission = add ? Permissions.CMD_PUNISHLOG_ADD_ALL : Permissions.CMD_PUNISHLOG_REMOVE_ALL;
        } else if (sender instanceof Player player
                && who.equalsIgnoreCase(player.getName())) {
            permission = add ? Permissions.CMD_PUNISHLOG_ADD_SELF : Permissions.CMD_PUNISHLOG_REMOVE_SELF;
        } else {
            permission = add ? Permissions.CMD_PUNISHLOG_ADD_OTHER : Permissions.CMD_PUNISHLOG_REMOVE_OTHER;
        }
        if (!sender.hasPermission(permission)) {
            String umbrella = add ? Permissions.CMD_PUNISHLOG_ADD : Permissions.CMD_PUNISHLOG_REMOVE;
            if (!sender.hasPermission(umbrella)) {
                CommandErrors.noPermission(sender, permission);
                return true;
            }
        }

        if (all) {
            if (add) {
                manager.addAll();
                sender.sendMessage(MessageUtil.parse(
                        "<green>✔ <white>Added <green>every online player</green> to the punish watch list.</white>"));
            } else {
                manager.removeAll();
                sender.sendMessage(MessageUtil.parse(
                        "<green>✔ <white>The punish watch list is now empty.</white>"));
            }
            return true;
        }

        ChangeResult result = add ? manager.addPlayer(who) : manager.removePlayer(who);
        switch (result) {
            case OK -> sender.sendMessage(MessageUtil.parse("<green>✔ <white>"
                    + (add ? "Added" : "Removed") + " </white><yellow>" + escape(who)
                    + "</yellow> <white>" + (add ? "to" : "from") + " the punish watch list.</white>"));
            case ALREADY -> sender.sendMessage(MessageUtil.parse("<yellow>⚠ <yellow>" + escape(who)
                    + "</yellow> <white>is already on the punish watch list.</white>"));
            case NOT_LISTED -> sender.sendMessage(MessageUtil.parse("<yellow>⚠ <yellow>" + escape(who)
                    + "</yellow> <white>is not on the punish watch list.</white>"));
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
        sender.sendMessage(MessageUtil.parse("<red>❌ Usage:</red> <white>/ui logs punish <on|off|status|list|target|mode|add|remove></white>"));
        sender.sendMessage(MessageUtil.parse("<gray>  /ui logs punish on|off</gray> <dark_gray>—</dark_gray> <gray>runtime switch (enabled by default)</gray>"));
        sender.sendMessage(MessageUtil.parse("<gray>  /ui logs punish status</gray> <dark_gray>—</dark_gray> <gray>target, mode and statistics</gray>"));
        sender.sendMessage(MessageUtil.parse("<gray>  /ui logs punish list [page]</gray> <dark_gray>—</dark_gray> <gray>players on the watch list</gray>"));
        sender.sendMessage(MessageUtil.parse("<gray>  /ui logs punish target <console|admins|both></gray>"));
        sender.sendMessage(MessageUtil.parse("<gray>  /ui logs punish mode <whitelist|blacklist></gray>"));
        sender.sendMessage(MessageUtil.parse("<gray>  /ui logs punish add|remove <all|player></gray>"));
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
