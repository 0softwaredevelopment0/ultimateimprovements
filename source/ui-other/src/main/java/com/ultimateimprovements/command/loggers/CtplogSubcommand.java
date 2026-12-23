package com.ultimateimprovements.command.loggers;

import com.ultimateimprovements.command.CommandErrors;
import com.ultimateimprovements.command.SubCommand;
import com.ultimateimprovements.core.Permissions;
import com.ultimateimprovements.logs.LoggerMode;
import com.ultimateimprovements.mechanics.features.creativetablog.CreativeTabLogManager;
import com.ultimateimprovements.mechanics.features.creativetablog.CreativeTabLogManager.ChangeResult;
import com.ultimateimprovements.mechanics.features.creativetablog.CreativeTabLogManager.Target;
import com.ultimateimprovements.util.MessageUtil;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Handler for the creative-tab (CT) packet logger, reachable only as
 * {@code /ui logs ctp …}.
 *
 * <pre>
 *   /ui logs ctp &lt;on|off&gt;                    — runtime switch (starts off)
 *   /ui logs ctp status                      — target and statistics
 *   /ui logs ctp list [page]                 — players currently watched
 *   /ui logs ctp target &lt;console|admins|both&gt;
 *   /ui logs ctp add &lt;all|player&gt;
 *   /ui logs ctp remove &lt;all|player&gt;
 * </pre>
 *
 * <p>When the feature is disabled in {@code UI-Other.toml}
 * ({@code features.creative_tab_log.enabled = false}), every action answers
 * with error <b>014</b> (this command's own "module disabled" code).</p>
 *
 * <p>Permissions: {@code ui.command.ctplog} plus one node per action
 * ({@code .toggle}, {@code .status}, {@code .list}, {@code .target},
 * {@code .add.self|other|all}, {@code .remove.self|other|all}). The log itself
 * is delivered to holders of {@code ui.ctplog.receive} (default: OP) when the
 * target includes admins.</p>
 */
public final class CtplogSubcommand implements SubCommand {

    /** Special error 014 (this command's own): the module is disabled in the config. */
    public static final int ERR_MODULE_DISABLED = 14;

    private static final int LIST_PAGE_SIZE = 15;

    private static final List<String> ACTIONS = List.of(
            "on", "off", "status", "list", "target", "mode", "add", "remove");

    @Override
    public String getName() {
        return "ctplog";
    }

    @Override
    public boolean execute(CommandSender sender, String[] args) {
        if (!sender.hasPermission(Permissions.CMD_CTPLOG)) {
            CommandErrors.noPermission(sender, Permissions.CMD_CTPLOG);
            return true;
        }

        CreativeTabLogManager manager = CreativeTabLogManager.getInstance();
        if (manager == null || !CreativeTabLogManager.isModuleEnabled()) {
            moduleDisabled(sender);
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

    private static boolean toggle(CommandSender sender, CreativeTabLogManager manager, boolean on) {
        if (!sender.hasPermission(Permissions.CMD_CTPLOG_TOGGLE)) {
            CommandErrors.noPermission(sender, Permissions.CMD_CTPLOG_TOGGLE);
            return true;
        }
        manager.setLoggingOn(on);
        sender.sendMessage(MessageUtil.parse(on
                ? "<green>✔ <white>Creative-tab packet logging is now <green>enabled</green>.</white>"
                : "<green>✔ <white>Creative-tab packet logging is now <red>disabled</red>.</white>"));
        return true;
    }

    private static boolean status(CommandSender sender, CreativeTabLogManager manager) {
        if (!sender.hasPermission(Permissions.CMD_CTPLOG_STATUS)) {
            CommandErrors.noPermission(sender, Permissions.CMD_CTPLOG_STATUS);
            return true;
        }

        String state = manager.isLoggingOn()
                ? "<green>on</green>"
                : "<red>off</red>";
        String watched = manager.watchedCount() + " player(s)";
        String last = manager.getLastPacketAt() == 0
                ? "<gray>never</gray>"
                : "<white>" + formatAge(System.currentTimeMillis() - manager.getLastPacketAt())
                + "</white> <gray>ago</gray> <gray>by</gray> <yellow>"
                + escape(manager.getLastPacketPlayer() == null ? "?" : manager.getLastPacketPlayer())
                + "</yellow>";

        sender.sendMessage(MessageUtil.parse("<dark_gray>┏━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━┓</dark_gray>"));
        sender.sendMessage(MessageUtil.parse("<dark_gray>┃</dark_gray> <gold>✦</gold> <white>Creative-tab packet logger</white>"));
        sender.sendMessage(MessageUtil.parse("<dark_gray>┃</dark_gray>   <aqua>State:</aqua> " + state));
        sender.sendMessage(MessageUtil.parse("<dark_gray>┃</dark_gray>   <aqua>Target:</aqua> <white>"
                + manager.getTarget().id() + "</white>"));
        sender.sendMessage(MessageUtil.parse("<dark_gray>┃</dark_gray>   <aqua>Mode:</aqua> <white>"
                + manager.getMode().id() + "</white>"));
        sender.sendMessage(MessageUtil.parse("<dark_gray>┃</dark_gray>   <aqua>Watch list:</aqua> <white>"
                + watched + "</white>"));
        sender.sendMessage(MessageUtil.parse("<dark_gray>┃</dark_gray>   <aqua>Packets logged:</aqua> <white>"
                + manager.getTotalPackets() + "</white>"));
        sender.sendMessage(MessageUtil.parse("<dark_gray>┃</dark_gray>   <aqua>Last packet:</aqua> " + last));
        sender.sendMessage(MessageUtil.parse("<dark_gray>┗━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━┛</dark_gray>"));
        return true;
    }

    private static boolean list(CommandSender sender, CreativeTabLogManager manager, String[] args) {
        if (!sender.hasPermission(Permissions.CMD_CTPLOG_LIST)) {
            CommandErrors.noPermission(sender, Permissions.CMD_CTPLOG_LIST);
            return true;
        }

        List<String> names = manager.watchedNames();
        sender.sendMessage(MessageUtil.parse("<dark_gray>┏━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━┓</dark_gray>"));
        sender.sendMessage(MessageUtil.parse("<dark_gray>┃</dark_gray> <gold>✦</gold> <white>CT watch list</white>"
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

    private static boolean target(CommandSender sender, CreativeTabLogManager manager, String[] args) {
        if (!sender.hasPermission(Permissions.CMD_CTPLOG_TARGET)) {
            CommandErrors.noPermission(sender, Permissions.CMD_CTPLOG_TARGET);
            return true;
        }
        if (args.length < 3) {
            sender.sendMessage(MessageUtil.parse("<red>❌ Usage: </red><white>/ui logs ctp target <console|admins|both></white>"));
            return true;
        }
        Target parsed = Target.parse(args[2]);
        if (parsed == null) {
            sender.sendMessage(MessageUtil.parse("<red>❌ Unknown target: </red><yellow>" + escape(args[2])
                    + "</yellow><gray>. Use console, admins or both.</gray>"));
            return true;
        }
        manager.setTarget(parsed);
        sender.sendMessage(MessageUtil.parse("<green>✔ <white>CT log target set to </white><yellow>"
                + parsed.id() + "</yellow><white>.</white>"));
        return true;
    }

    private static boolean mode(CommandSender sender, CreativeTabLogManager manager, String[] args) {
        if (!sender.hasPermission(Permissions.CMD_CTPLOG_MODE)) {
            CommandErrors.noPermission(sender, Permissions.CMD_CTPLOG_MODE);
            return true;
        }
        if (args.length < 3) {
            sender.sendMessage(MessageUtil.parse("<red>❌ Usage: </red><white>/ui logs ctp mode <whitelist|blacklist></white>"));
            return true;
        }
        LoggerMode parsed = LoggerMode.parse(args[2]);
        if (parsed == null) {
            sender.sendMessage(MessageUtil.parse("<red>❌ Unknown mode: </red><yellow>" + escape(args[2])
                    + "</yellow><gray>. Use whitelist or blacklist.</gray>"));
            return true;
        }
        manager.setMode(parsed);
        sender.sendMessage(MessageUtil.parse("<green>✔ <white>CT log mode set to </white><yellow>"
                + parsed.id() + "</yellow><white>.</white>"));
        return true;
    }

    private static boolean change(CommandSender sender, CreativeTabLogManager manager,
                                  String[] args, boolean add) {
        if (args.length < 3) {
            sender.sendMessage(MessageUtil.parse("<red>❌ Usage: </red><white>/ui logs ctp "
                    + (add ? "add" : "remove") + " <all|player></white>"));
            return true;
        }

        String who = args[2];
        boolean all = who.equalsIgnoreCase("all");
        String permission;
        if (all) {
            permission = add ? Permissions.CMD_CTPLOG_ADD_ALL : Permissions.CMD_CTPLOG_REMOVE_ALL;
        } else if (sender instanceof Player player
                && who.equalsIgnoreCase(player.getName())) {
            permission = add ? Permissions.CMD_CTPLOG_ADD_SELF : Permissions.CMD_CTPLOG_REMOVE_SELF;
        } else {
            permission = add ? Permissions.CMD_CTPLOG_ADD_OTHER : Permissions.CMD_CTPLOG_REMOVE_OTHER;
        }
        if (!sender.hasPermission(permission)) {
            String umbrella = add ? Permissions.CMD_CTPLOG_ADD : Permissions.CMD_CTPLOG_REMOVE;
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
                        "<green>✔ <white>The CT watch list is now empty.</white>"));
            }
            return true;
        }

        ChangeResult result = add ? manager.addPlayer(who) : manager.removePlayer(who);
        String action = add ? "add" : "remove";
        switch (result) {
            case OK -> sender.sendMessage(MessageUtil.parse("<green>✔ <white>"
                    + (add ? "Added" : "Removed") + " </white><yellow>" + escape(who)
                    + "</yellow> <white>" + (add ? "to" : "from") + " the CT watch list.</white>"));
            case ALREADY -> sender.sendMessage(MessageUtil.parse("<yellow>⚠ <yellow>" + escape(who)
                    + "</yellow> <white>is already on the CT watch list.</white>"));
            case NOT_LISTED -> sender.sendMessage(MessageUtil.parse("<yellow>⚠ <yellow>" + escape(who)
                    + "</yellow> <white>is not on the CT watch list.</white>"));
            case NOT_FOUND -> sender.sendMessage(MessageUtil.parse("<red>❌ Player </red><yellow>"
                    + escape(who) + "</yellow><red> was not found online or in the server cache.</red>"));
            default -> sender.sendMessage(MessageUtil.parse("<red>❌ Could not " + action
                    + " </red><yellow>" + escape(who) + "</yellow><red>.</red>"));
        }
        return true;
    }

    // =========================
    // HELPERS
    // =========================

    private static void moduleDisabled(CommandSender sender) {
        CommandErrors.custom(sender, ERR_MODULE_DISABLED,
                "<red>Creative-tab packet logging is disabled in the config</red> <gray>(</gray>"
                        + "<white>features.creative_tab_log.enabled = false</white><gray>).</gray>");
    }

    private static void sendUsage(CommandSender sender) {
        sender.sendMessage(MessageUtil.parse("<red>❌ Usage:</red> <white>/ui logs ctp <on|off|status|list|target|mode|add|remove></white>"));
        sender.sendMessage(MessageUtil.parse("<gray>  /ui logs ctp on|off</gray> <dark_gray>—</dark_gray> <gray>runtime switch (starts off)</gray>"));
        sender.sendMessage(MessageUtil.parse("<gray>  /ui logs ctp status</gray> <dark_gray>—</dark_gray> <gray>target, mode and statistics</gray>"));
        sender.sendMessage(MessageUtil.parse("<gray>  /ui logs ctp list [page]</gray> <dark_gray>—</dark_gray> <gray>players on the watch list</gray>"));
        sender.sendMessage(MessageUtil.parse("<gray>  /ui logs ctp target <console|admins|both></gray>"));
        sender.sendMessage(MessageUtil.parse("<gray>  /ui logs ctp mode <whitelist|blacklist></gray>"));
        sender.sendMessage(MessageUtil.parse("<gray>  /ui logs ctp add|remove <all|player></gray>"));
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
