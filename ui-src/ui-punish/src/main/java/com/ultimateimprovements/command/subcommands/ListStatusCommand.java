package com.ultimateimprovements.command.subcommands;

import com.ultimateimprovements.command.CommandErrors;
import com.ultimateimprovements.punish.PunishmentManager;
import com.ultimateimprovements.util.MessageUtil;
import com.ultimateimprovements.whitelist.TimedAccessLists;
import com.ultimateimprovements.whitelist.TimedAccessLists.AccessList;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * ListStatusCommand — handler for {@code /ui liststatus <all|whitelist|blacklist> [player]}.
 * <p>
 * Shows a player's membership in the whitelist and/or blacklist together with
 * the remaining time of every pending operation (a scheduled add/remove of the
 * player or an enable/disable of the list itself).
 * <p>
 * Permissions:
 * <ul>
 *   <li>{@code ui.command.liststatus} — view your own status (everyone by default);</li>
 *   <li>{@code ui.command.liststatus.other} — view another player's status
 *       (OP by default). Denied requests use the standard error code 002.</li>
 * </ul>
 */
public final class ListStatusCommand {

    static final String PERMISSION = "ui.command.liststatus";
    static final String PERMISSION_OTHER = "ui.command.liststatus.other";

    /** Only these two lists are exposed by this command. */
    private static final List<String> SCOPES = List.of("all", "whitelist", "blacklist");

    private ListStatusCommand() {}

    public static boolean execute(CommandSender sender, String[] args) {
        if (!sender.hasPermission(PERMISSION)) {
            CommandErrors.noPermission(sender, PERMISSION);
            return true;
        }

        if (args.length < 2) {
            sendUsage(sender);
            return true;
        }

        List<AccessList> lists = parseLists(args[1]);
        if (lists == null) {
            sendUsage(sender);
            return true;
        }

        Player self = sender instanceof Player player ? player : null;
        String target = args.length >= 3 ? args[2] : (self != null ? self.getName() : null);
        if (target == null || target.isBlank()) {
            // The console has no "self" — a player must be named explicitly.
            sendUsage(sender);
            return true;
        }

        boolean selfTarget = self != null && self.getName().equalsIgnoreCase(target);
        if (!selfTarget && !sender.hasPermission(PERMISSION_OTHER)) {
            CommandErrors.noPermission(sender, PERMISSION_OTHER);
            return true;
        }

        String displayName = displayName(target);
        sender.sendMessage(MessageUtil.parse(
                "<gray>═══ <white>List status</white> <dark_gray>»</dark_gray> <yellow>"
                        + displayName + "</yellow> <gray>═══</gray>"));

        for (AccessList list : lists) {
            renderList(sender, list, target, displayName, selfTarget);
        }
        return true;
    }

    /**
     * Resolves the requested scope. Returns {@code null} for an unknown value
     * so the caller can print the usage line.
     */
    static List<AccessList> parseLists(String raw) {
        if (raw == null) return null;
        return switch (raw.toLowerCase(Locale.ROOT)) {
            case "all", "both" -> List.of(AccessList.WHITELIST, AccessList.BLACKLIST);
            case "whitelist", "white", "wl" -> List.of(AccessList.WHITELIST);
            case "blacklist", "black", "bl" -> List.of(AccessList.BLACKLIST);
            default -> null;
        };
    }

    /** Renders one list: state, pending state change, membership and pending player change. */
    private static void renderList(CommandSender sender, AccessList list, String target,
                                   String displayName, boolean self) {
        StringBuilder stateLine = new StringBuilder("<gray>")
                .append(list.title()).append(": ")
                .append(list.isEnabled() ? "<green>ENABLED</green>" : "<red>DISABLED</red>");

        TimedAccessLists.PendingOperation state = TimedAccessLists.pendingStateOperation(list);
        if (state != null) {
            stateLine.append(" <dark_gray>— ")
                    .append(state.effect().equals("enable") ? "enables" : "disables")
                    .append(" in ").append(remaining(state.executeAt()))
                    .append("</dark_gray>");
        }
        stateLine.append("</gray>");
        sender.sendMessage(MessageUtil.parse(stateLine.toString()));

        boolean inList = list.contains(target);
        String membership = self
                ? (inList ? "You are in the " + list.title() + "."
                          : "You are not in the " + list.title() + ".")
                : (inList ? displayName + " is in the " + list.title() + "."
                          : displayName + " is not in the " + list.title() + ".");

        TimedAccessLists.PendingOperation pending = TimedAccessLists.pendingPlayerOperation(list, target);
        String change = pending == null
                ? " <dark_gray>— no pending changes</dark_gray>"
                : " <dark_gray>— will be "
                        + (pending.effect().equals("add") ? "added" : "removed")
                        + " in " + remaining(pending.executeAt()) + "</dark_gray>";

        sender.sendMessage(MessageUtil.parse("  <white>" + membership + "</white>" + change));
    }

    /** Compact remaining time for the status lines. */
    private static String remaining(long executeAt) {
        return PunishmentManager.formatRemaining(Math.max(0L, executeAt - System.currentTimeMillis()));
    }

    /** Resolves the display casing of an online player; falls back to the typed name. */
    private static String displayName(String target) {
        Player exact = Bukkit.getPlayerExact(target);
        if (exact != null) return exact.getName();
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (online.getName().equalsIgnoreCase(target)) return online.getName();
        }
        return target;
    }

    private static void sendUsage(CommandSender sender) {
        sender.sendMessage(MessageUtil.parse(
                "<red>❌ Usage:</red> <white>/ui liststatus <all|whitelist|blacklist> [player]</white>"));
    }

    // =========================
    // TAB COMPLETION
    // =========================

    public static List<String> tabComplete(String[] args) {
        List<String> completions = new ArrayList<>();
        String last = args[args.length - 1].toLowerCase(Locale.ROOT);

        if (args.length == 2) {
            for (String scope : SCOPES) {
                if (scope.startsWith(last)) completions.add(scope);
            }
        } else if (args.length == 3) {
            for (Player player : Bukkit.getOnlinePlayers()) {
                if (player.getName().toLowerCase(Locale.ROOT).startsWith(last)) {
                    completions.add(player.getName());
                }
            }
        }
        return completions;
    }
}
