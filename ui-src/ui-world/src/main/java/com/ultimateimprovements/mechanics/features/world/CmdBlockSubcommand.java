package com.ultimateimprovements.mechanics.features.world;

import com.ultimateimprovements.command.CommandErrors;
import com.ultimateimprovements.core.Permissions;
import com.ultimateimprovements.util.MessageUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * {@code /ui cmdblock} — complete command-block control tool.
 *
 * <pre>
 * /ui cmdblock list [page]
 * /ui cmdblock breaker on|off|on-temp|off-temp [-t &lt;time&gt;]
 * /ui cmdblock breaker status
 * /ui cmdblock delete &lt;#number|all&gt; [-t &lt;time&gt;] [-w &lt;world,...&gt;] [-confirm]
 * /ui cmdblock status
 * </pre>
 *
 * The old {@code /ui cmdblocklist [page]} is still accepted as an alias for
 * {@code /ui cmdblock list [page]}. Every operation has its own permission
 * (default: OP).
 */
public final class CmdBlockSubcommand {

    /** Time values offered by tab completion. */
    private static final List<String> TIME_SUGGESTIONS =
            List.of("30s", "1m", "5m", "10m", "30m", "1h", "2h", "1d", "7d");

    /** Pending deletion batches shown by the status screen. */
    private static final int STATUS_BATCH_LIMIT = 8;

    private CmdBlockSubcommand() {}

    // =========================
    // DISPATCH
    // =========================

    public static boolean execute(CommandSender sender, String[] args) {
        // Legacy entry point: /ui cmdblocklist [page] == /ui cmdblock list [page]
        boolean legacy = args.length > 0 && args[0].equalsIgnoreCase("cmdblocklist");

        String sub;
        int from;
        if (legacy) {
            sub = "list";
            from = 1;
        } else if (args.length < 2) {
            usage(sender);
            return true;
        } else {
            sub = args[1].toLowerCase(Locale.ROOT);
            from = 2;
        }

        return switch (sub) {
            case "list" -> list(sender, args, from);
            case "breaker" -> breaker(sender, args, from);
            case "delete" -> delete(sender, args, from);
            case "status" -> status(sender);
            default -> {
                usage(sender);
                yield true;
            }
        };
    }

    // =========================
    // LIST
    // =========================

    private static boolean list(CommandSender sender, String[] args, int from) {
        if (!require(sender, Permissions.CMD_CMDBLOCK_LIST)) return true;

        int requestedPage = 1;
        if (args.length > from) {
            try {
                requestedPage = Integer.parseInt(args[from]);
            } catch (NumberFormatException ignored) {
                send(sender, "<yellow>Usage: </yellow><white>/ui cmdblock list [page]</white>");
                return true;
            }
        }

        List<CmdBlockTracker.ActiveCmdBlock> all = CmdBlockTracker.getActive();
        int totalPages = Math.max(1, (all.size() + CmdBlockTracker.PER_PAGE - 1) / CmdBlockTracker.PER_PAGE);
        int page = Math.max(1, Math.min(requestedPage, totalPages));

        int fromIndex = (page - 1) * CmdBlockTracker.PER_PAGE;
        int toIndex = Math.min(fromIndex + CmdBlockTracker.PER_PAGE, all.size());
        List<CmdBlockTracker.ActiveCmdBlock> pageBlocks = all.subList(fromIndex, toIndex);

        send(sender, "<dark_gray>┏━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━┓");
        send(sender, "<dark_gray>┃  <gold>✦ <white>Active Command Blocks <gray>— <yellow>"
                + all.size() + "</yellow> <dark_gray>(page " + page + "/" + totalPages + ")");
        send(sender, "<dark_gray>┣━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━┫");

        if (pageBlocks.isEmpty()) {
            send(sender, "<dark_gray>┃  <gray>No active command blocks right now.");
        } else {
            for (int i = 0; i < pageBlocks.size(); i++) {
                CmdBlockTracker.ActiveCmdBlock block = pageBlocks.get(i);
                long agoSec = Math.max(0L, (System.currentTimeMillis() - block.lastExecMs()) / 1000L);
                String tp = "/tp " + block.x() + " " + block.y() + " " + block.z();
                String coords = "<click:run_command:'" + tp + "'>"
                        + "<hover:show_text:'<gray>Teleport to this command block</gray>'>"
                        + "<white>" + block.x() + "</white><dark_gray>, </dark_gray>"
                        + "<white>" + block.y() + "</white><dark_gray>, </dark_gray>"
                        + "<white>" + block.z() + "</white>"
                        + "</hover></click>";
                send(sender, "<dark_gray>┃  <yellow>#" + (fromIndex + i + 1)
                        + " <gray>— <white>" + block.world() + " <dark_gray>(" + coords
                        + "<dark_gray>) <dark_gray>" + agoSec + "s ago");
            }
        }

        send(sender, "<dark_gray>┣━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━┫");

        Component footer = MessageUtil.parse("<dark_gray>┃  <gray>Page <yellow>" + page
                + "<gray>/" + totalPages + "   ");
        footer = footer.append(page > 1
                ? pageButton("[<]", "/ui cmdblock list " + (page - 1), "Previous page", NamedTextColor.YELLOW)
                : MessageUtil.parse("<dark_gray>[<]"));
        footer = footer.append(MessageUtil.parse("  "));
        footer = footer.append(page < totalPages
                ? pageButton("[>]", "/ui cmdblock list " + (page + 1), "Next page", NamedTextColor.YELLOW)
                : MessageUtil.parse("<dark_gray>[>]"));
        sender.sendMessage(footer);
        send(sender, "<dark_gray>┗━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━┛");
        return true;
    }

    private static Component pageButton(String label, String command, String hover, NamedTextColor color) {
        return Component.text(label)
                .color(color)
                .clickEvent(ClickEvent.runCommand(command))
                .hoverEvent(HoverEvent.showText(MessageUtil.parse("<gray>" + hover + "</gray>")));
    }

    // =========================
    // BREAKER
    // =========================

    private static boolean breaker(CommandSender sender, String[] args, int from) {
        if (args.length <= from) {
            usage(sender);
            return true;
        }

        String action = args[from].toLowerCase(Locale.ROOT);
        if (action.equals("status")) {
            if (!requireAny(sender, Permissions.CMD_CMDBLOCK_BREAKER, Permissions.CMD_CMDBLOCK_STATUS)) return true;
            showBreakerStatus(sender);
            return true;
        }

        if (!require(sender, Permissions.CMD_CMDBLOCK_BREAKER)) return true;

        boolean enable;
        boolean temporary;
        switch (action) {
            case "on" -> {
                enable = true;
                temporary = false;
            }
            case "off" -> {
                enable = false;
                temporary = false;
            }
            case "on-temp" -> {
                enable = true;
                temporary = true;
            }
            case "off-temp" -> {
                enable = false;
                temporary = true;
            }
            default -> {
                send(sender, "<red>❌</red> <white>Unknown breaker action: </white><yellow>"
                        + args[from] + "</yellow><white>. Use </white><yellow>on, off, on-temp, off-temp</yellow><white> or </white><yellow>status</yellow><white>.</white>");
                return true;
            }
        }

        Long delay = parseTimeOnly(sender, args, from + 1);
        if (delay == null) return true;
        if (temporary && delay <= 0) {
            send(sender, "<red>❌</red> <white><yellow>" + action
                    + "</yellow> requires a duration: </white><white>/ui cmdblock breaker " + action
                    + " -t [time]</white> <dark_gray>(e.g. -t 5m)</dark_gray>");
            return true;
        }

        String requester = CmdBlockSupport.requesterName(sender);
        if (delay <= 0) {
            CmdBlockBreaker.setNow(enable, requester);
        } else if (temporary) {
            CmdBlockBreaker.setTemporary(enable, delay, requester);
        } else {
            CmdBlockBreaker.schedule(enable, delay, requester);
        }
        return true;
    }

    private static void showBreakerStatus(CommandSender sender) {
        CmdBlockBreaker.Status status = CmdBlockBreaker.status();
        send(sender, "<dark_gray>────────── <white>Command-block breaker</white> <dark_gray>──────────");
        send(sender, "<gray>State: </gray>" + stateTag(status.enabled())
                + " <dark_gray>(</dark_gray><gray>command blocks are </gray>"
                + (status.enabled() ? "<red>blocked</red>" : "<green>allowed</green>")
                + "<dark_gray>)</dark_gray>");
        send(sender, pendingBreakerLine(status.pending()));
    }

    private static String pendingBreakerLine(CmdBlockBreaker.Pending pending) {
        if (pending == null) return "<gray>Pending action: </gray><dark_gray>none</dark_gray>";
        long remaining = Math.max(0L, pending.executeAt() - System.currentTimeMillis());
        return "<gray>Pending action: turn </gray>" + stateTag(pending.enable())
                + " <gray>in </gray><yellow>" + CmdBlockSupport.formatDuration(remaining) + "</yellow>"
                + " <dark_gray>(at " + CmdBlockSupport.formatTime(pending.executeAt()) + ")</dark_gray>"
                + " <dark_gray>— by </dark_gray><white>" + pending.requester() + "</white>";
    }

    // =========================
    // DELETE
    // =========================

    private static boolean delete(CommandSender sender, String[] args, int from) {
        if (args.length <= from) {
            usage(sender);
            return true;
        }

        String targetArg = args[from];
        boolean all = targetArg.equalsIgnoreCase("all");
        if (!require(sender, all
                ? Permissions.CMD_CMDBLOCK_DELETE_ALL
                : Permissions.CMD_CMDBLOCK_DELETE_ONE)) {
            return true;
        }

        Flags flags = parseDeleteFlags(sender, args, from + 1);
        if (flags == null) return true;

        List<CmdBlockTracker.ActiveCmdBlock> active = CmdBlockTracker.getActive();
        List<CmdBlockDeleter.Target> targets;
        String label;

        if (all) {
            targets = filterByWorlds(active, flags.worlds());
            if (targets.isEmpty()) {
                send(sender, flags.worlds() == null
                        ? "<gray>No active command blocks to delete.</gray>"
                        : "<gray>No active command blocks in the selected world(s).</gray>");
                return true;
            }
            label = targets.size() + " command block(s)";
        } else {
            Integer index = parseIndex(targetArg);
            if (index == null || index < 1 || index > active.size()) {
                send(sender, "<red>❌</red> <white>No active command block </white><yellow>"
                        + targetArg + "</yellow><white>. Use </white><yellow>/ui cmdblock list</yellow>"
                        + "<white> to see the current numbers.</white>");
                return true;
            }

            CmdBlockTracker.ActiveCmdBlock block = active.get(index - 1);
            if (flags.worlds() != null && !inWorlds(block.world(), flags.worlds())) {
                send(sender, "<red>❌</red> <white>Command block #" + index + " is in </white><yellow>"
                        + block.world() + "</yellow><white>, which is not selected with </white><yellow>-w</yellow><white>.</white>");
                return true;
            }
            targets = List.of(toTarget(block));
            label = "#" + index + " <dark_gray>(" + block.world() + " " + block.x() + " "
                    + block.y() + " " + block.z() + ")</dark_gray>";
        }

        // "all" is destructive — ask once unless the caller added -confirm.
        if (all && !flags.confirm()) {
            sendDeleteConfirmation(sender, args, targets.size(), flags);
            return true;
        }

        String requester = CmdBlockSupport.requesterName(sender);
        if (flags.delayMs() > 0) {
            long executeAt = CmdBlockDeleter.schedule(targets, flags.delayMs(), requester);
            send(sender, "<yellow>🕒</yellow> <white>Scheduled deletion of </white><yellow>"
                    + targets.size() + "</yellow> <white>command block(s)</white> "
                    + (all ? "" : "<dark_gray>" + label + "</dark_gray> ")
                    + "<white>in </white><yellow>" + CmdBlockSupport.formatDuration(flags.delayMs())
                    + "</yellow> <dark_gray>(at " + CmdBlockSupport.formatTime(executeAt)
                    + ")</dark_gray><white>. You will be notified when it completes.</white>");
            return true;
        }

        CmdBlockDeleter.cancelForTargets(targets);
        CmdBlockDeleter.Result result = CmdBlockDeleter.deleteNow(targets);
        String message = "<green>✔</green> <white>Deleted </white><yellow>" + result.removed()
                + "</yellow> <white>command block(s)</white>"
                + (all ? "" : " <dark_gray>" + label + "</dark_gray>");
        if (result.skipped() > 0) {
            message += " <dark_gray>(<white>" + result.skipped()
                    + "</white> skipped — no longer a command block)</dark_gray>";
        }
        send(sender, message + "<white>.</white>");
        return true;
    }

    private static void sendDeleteConfirmation(CommandSender sender, String[] args,
                                               int count, Flags flags) {
        String confirmCommand = "/ui " + String.join(" ", args) + " -confirm";
        String when = flags.delayMs() > 0
                ? " <gray>after </gray><yellow>" + CmdBlockSupport.formatDuration(flags.delayMs())
                        + "</yellow><gray> (at " + CmdBlockSupport.formatTime(
                                System.currentTimeMillis() + flags.delayMs()) + ")</gray>"
                : " <gray>immediately</gray>";
        String worlds = flags.worlds() == null
                ? ""
                : " <gray>in </gray><white>" + String.join(", ",
                        flags.worlds().stream().map(World::getName).toList()) + "</white>";

        send(sender, "<yellow>⚠</yellow> <white>Delete </white><yellow>" + count
                + "</yellow> <white>command block(s)</white>" + worlds + when
                + "<white>?</white> <dark_gray>This cannot be undone.</dark_gray>");
        Component buttons = MessageUtil.parse("<dark_gray>┃  ")
                .append(Component.text("[✔ Confirm]")
                        .color(NamedTextColor.GREEN)
                        .clickEvent(ClickEvent.runCommand(confirmCommand))
                        .hoverEvent(HoverEvent.showText(MessageUtil.parse(
                                "<gray>Run: " + confirmCommand + "</gray>"))))
                .append(MessageUtil.parse("  "))
                .append(Component.text("[✖ Cancel]")
                        .color(NamedTextColor.RED)
                        .clickEvent(ClickEvent.runCommand("/ui cmdblock list"))
                        .hoverEvent(HoverEvent.showText(MessageUtil.parse(
                                "<gray>Keep the command blocks</gray>"))));
        sender.sendMessage(buttons);
        if (!(sender instanceof Player)) {
            send(sender, "<gray>Console: re-run the command with </gray><yellow>-confirm</yellow><gray>.</gray>");
        }
    }

    // =========================
    // STATUS
    // =========================

    private static boolean status(CommandSender sender) {
        if (!require(sender, Permissions.CMD_CMDBLOCK_STATUS)) return true;

        CmdBlockBreaker.Status breaker = CmdBlockBreaker.status();
        int activeCount = CmdBlockTracker.activeCount();
        List<CmdBlockDeleter.PendingBatch> batches = CmdBlockDeleter.pendingBatches();
        int pendingBlocks = CmdBlockDeleter.pendingBlockCount();

        send(sender, "<dark_gray>────────── <white>Command blocks</white> <dark_gray>──────────");
        send(sender, "<gray>Breaker: </gray>" + stateTag(breaker.enabled())
                + " <dark_gray>(</dark_gray><gray>current action: </gray>"
                + (breaker.enabled() ? "<red>BLOCKING</red>" : "<green>ALLOWING</green>")
                + "<dark_gray>)</dark_gray>");
        send(sender, pendingBreakerLine(breaker.pending()));
        send(sender, "<gray>Active command blocks: </gray><yellow>" + activeCount
                + "</yellow> <dark_gray>(executed in the last 60s)</dark_gray>");

        if (batches.isEmpty()) {
            send(sender, "<gray>Pending deletions: </gray><dark_gray>none</dark_gray>");
        } else {
            send(sender, "<gray>Pending deletions: </gray><yellow>" + pendingBlocks
                    + "</yellow> <gray>block(s) in </gray><yellow>" + batches.size()
                    + "</yellow> <gray>batch(es)</gray>");
            int shown = Math.min(batches.size(), STATUS_BATCH_LIMIT);
            for (int i = 0; i < shown; i++) {
                CmdBlockDeleter.PendingBatch batch = batches.get(i);
                CmdBlockDeleter.Target first = batch.targets().get(0);
                long remaining = Math.max(0L, batch.executeAt() - System.currentTimeMillis());
                String more = batch.targets().size() > 1
                        ? " <dark_gray>(+" + (batch.targets().size() - 1) + " more)</dark_gray>"
                        : "";
                send(sender, "<gray>• </gray><yellow>" + batch.targets().size()
                        + "</yellow><gray> block(s) — </gray><white>" + first.world() + " "
                        + first.x() + " " + first.y() + " " + first.z() + "</white>" + more
                        + " <dark_gray>in </dark_gray><yellow>"
                        + CmdBlockSupport.formatDuration(remaining) + "</yellow>"
                        + " <dark_gray>(at " + CmdBlockSupport.formatTime(batch.executeAt())
                        + ") — by " + batch.requester() + "</dark_gray>");
            }
            if (batches.size() > shown) {
                send(sender, "<dark_gray>• … and " + (batches.size() - shown) + " more batch(es)</dark_gray>");
            }
        }
        return true;
    }

    // =========================
    // TAB COMPLETE
    // =========================

    public static List<String> tabComplete(CommandSender sender, String[] args) {
        if (args.length > 0 && args[0].equalsIgnoreCase("cmdblocklist")) {
            return List.of();
        }
        if (args.length == 2) {
            List<String> out = new ArrayList<>(4);
            if (sender.hasPermission(Permissions.CMD_CMDBLOCK_LIST)) out.add("list");
            if (sender.hasPermission(Permissions.CMD_CMDBLOCK_STATUS)) out.add("status");
            if (sender.hasPermission(Permissions.CMD_CMDBLOCK_BREAKER)) out.add("breaker");
            if (sender.hasPermission(Permissions.CMD_CMDBLOCK_DELETE_ONE)
                    || sender.hasPermission(Permissions.CMD_CMDBLOCK_DELETE_ALL)) {
                out.add("delete");
            }
            return out;
        }

        String sub = args[1].toLowerCase(Locale.ROOT);
        if (sub.equals("breaker")) return tabCompleteBreaker(sender, args);
        if (sub.equals("delete")) return tabCompleteDelete(sender, args);
        return List.of();
    }

    private static List<String> tabCompleteBreaker(CommandSender sender, String[] args) {
        if (args.length == 3) {
            List<String> out = new ArrayList<>(5);
            if (sender.hasPermission(Permissions.CMD_CMDBLOCK_BREAKER)) {
                out.addAll(List.of("on", "off", "on-temp", "off-temp"));
            }
            if (sender.hasPermission(Permissions.CMD_CMDBLOCK_BREAKER)
                    || sender.hasPermission(Permissions.CMD_CMDBLOCK_STATUS)) {
                out.add("status");
            }
            return out;
        }

        if (args.length == 4) {
            String action = args[2].toLowerCase(Locale.ROOT);
            if (action.equals("status")) return List.of();
            String last = args[3].toLowerCase(Locale.ROOT);
            if (last.startsWith("-t") && last.length() > 2) {
                String suffix = last.substring(2);
                return TIME_SUGGESTIONS.stream()
                        .filter(time -> time.startsWith(suffix))
                        .map(time -> "-t" + time)
                        .toList();
            }
            return List.of("-t");
        }

        if (args.length == 5 && args[3].equalsIgnoreCase("-t")) {
            String partial = args[4].toLowerCase(Locale.ROOT);
            return TIME_SUGGESTIONS.stream()
                    .filter(time -> time.startsWith(partial))
                    .toList();
        }
        return List.of();
    }

    private static List<String> tabCompleteDelete(CommandSender sender, String[] args) {
        if (args.length == 3) {
            List<String> out = new ArrayList<>();
            if (sender.hasPermission(Permissions.CMD_CMDBLOCK_DELETE_ONE)) {
                int count = CmdBlockTracker.getActive().size();
                for (int i = 1; i <= count; i++) out.add("#" + i);
            }
            if (sender.hasPermission(Permissions.CMD_CMDBLOCK_DELETE_ALL)) {
                out.add("all");
            }
            return out;
        }

        int length = args.length;
        String last = args[length - 1];
        String previous = args[length - 2];

        if (previous.equalsIgnoreCase("-t")) {
            return TIME_SUGGESTIONS;
        }
        if (previous.equalsIgnoreCase("-w")) {
            return worldSuggestions(last);
        }
        if (last.toLowerCase(Locale.ROOT).startsWith("-t") && last.length() > 2) {
            String suffix = last.substring(2);
            return TIME_SUGGESTIONS.stream()
                    .filter(time -> time.startsWith(suffix))
                    .map(time -> "-t" + time)
                    .toList();
        }
        if (last.toLowerCase(Locale.ROOT).startsWith("-w") && last.length() > 2) {
            String value = last.substring(2);
            return worldSuggestions(value).stream()
                    .map(suggestion -> "-w" + suggestion)
                    .toList();
        }

        List<String> flags = new ArrayList<>(3);
        flags.add("-t");
        flags.add("-w");
        if (args.length > 2 && args[2].equalsIgnoreCase("all")) {
            flags.add("-confirm");
        }
        return flags;
    }

    // =========================
    // FLAG / WORLD PARSING
    // =========================

    private record Flags(long delayMs, List<World> worlds, boolean confirm) {}

    /** Parses {@code -t}, {@code -w} and {@code -confirm}; null after reporting an error. */
    private static Flags parseDeleteFlags(CommandSender sender, String[] args, int start) {
        long delayMs = 0L;
        List<World> worlds = new ArrayList<>();
        boolean hasWorldFilter = false;
        boolean confirm = false;

        for (int i = start; i < args.length; i++) {
            String lower = args[i].toLowerCase(Locale.ROOT);

            if (lower.equals("-t")) {
                if (i + 1 >= args.length) {
                    invalidTime(sender);
                    return null;
                }
                long parsed = CmdBlockSupport.parseDuration(args[++i]);
                if (parsed <= 0) {
                    invalidTime(sender);
                    return null;
                }
                delayMs = parsed;
                continue;
            }
            if (lower.startsWith("-t") && lower.length() > 2) {
                long parsed = CmdBlockSupport.parseDuration(lower.substring(2));
                if (parsed <= 0) {
                    invalidTime(sender);
                    return null;
                }
                delayMs = parsed;
                continue;
            }

            if (lower.equals("-w")) {
                if (i + 1 >= args.length) {
                    send(sender, "<red>❌</red> <white>-w requires a world name (or a comma-separated list).</white>");
                    return null;
                }
                if (!appendWorlds(sender, worlds, args[++i])) return null;
                hasWorldFilter = true;
                continue;
            }
            if (lower.startsWith("-w") && lower.length() > 2) {
                if (!appendWorlds(sender, worlds, args[i].substring(2))) return null;
                hasWorldFilter = true;
                continue;
            }

            if (lower.equals("-confirm")) {
                confirm = true;
                continue;
            }

            send(sender, "<yellow>⚠</yellow> <white>Unknown flag: </white><yellow>"
                    + args[i] + "</yellow>");
            return null;
        }

        return new Flags(delayMs, hasWorldFilter ? List.copyOf(worlds) : null, confirm);
    }

    private static boolean appendWorlds(CommandSender sender, List<World> worlds, String raw) {
        for (String token : raw.split(",")) {
            if (token.isBlank()) continue;
            World world = resolveWorld(token.trim());
            if (world == null) {
                send(sender, "<red>❌</red> <white>Unknown world: </white><yellow>" + token
                        + "</yellow> <gray>Available: " + String.join(", ", worldNames()) + "</gray>");
                return false;
            }
            if (!worlds.contains(world)) worlds.add(world);
        }
        return true;
    }

    /** Resolves an exact world name or a short alias (nether/end/world). */
    private static World resolveWorld(String token) {
        String lower = token.toLowerCase(Locale.ROOT);
        for (World world : Bukkit.getWorlds()) {
            if (world.getName().equalsIgnoreCase(token)) return world;
        }
        for (World world : Bukkit.getWorlds()) {
            String name = world.getName().toLowerCase(Locale.ROOT);
            if (name.equals(lower)
                    || name.endsWith("_" + lower)
                    || name.equals("world_" + lower)
                    || name.endsWith("_the_" + lower)) {
                return world;
            }
        }
        return null;
    }

    private static Set<String> worldNames() {
        Set<String> names = new LinkedHashSet<>();
        for (World world : Bukkit.getWorlds()) names.add(world.getName());
        names.add("world");
        names.add("nether");
        names.add("end");
        return names;
    }

    private static List<String> worldSuggestions(String lastToken) {
        String prefix = "";
        String partial = lastToken;
        int comma = lastToken.lastIndexOf(',');
        if (comma >= 0) {
            prefix = lastToken.substring(0, comma + 1);
            partial = lastToken.substring(comma + 1);
        }

        String needle = partial.toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (String name : worldNames()) {
            if (name.toLowerCase(Locale.ROOT).startsWith(needle)) out.add(prefix + name);
        }
        return out;
    }

    /** Parses the optional {@code -t} flag for the breaker; 0 means "not supplied". */
    private static Long parseTimeOnly(CommandSender sender, String[] args, int start) {
        long delayMs = 0L;
        for (int i = start; i < args.length; i++) {
            String lower = args[i].toLowerCase(Locale.ROOT);
            if (lower.equals("-t")) {
                if (i + 1 >= args.length) {
                    invalidTime(sender);
                    return null;
                }
                long parsed = CmdBlockSupport.parseDuration(args[++i]);
                if (parsed <= 0) {
                    invalidTime(sender);
                    return null;
                }
                delayMs = parsed;
                continue;
            }
            if (lower.startsWith("-t") && lower.length() > 2) {
                long parsed = CmdBlockSupport.parseDuration(lower.substring(2));
                if (parsed <= 0) {
                    invalidTime(sender);
                    return null;
                }
                delayMs = parsed;
                continue;
            }
            send(sender, "<yellow>⚠</yellow> <white>Unknown flag: </white><yellow>"
                    + args[i] + "</yellow>");
            return null;
        }
        return delayMs;
    }

    private static void invalidTime(CommandSender sender) {
        send(sender, "<red>❌</red> <white>Invalid time: expected a value with a unit, e.g. </white>"
                + "<yellow>30s</yellow><white>, </white><yellow>5m</yellow><white>, </white>"
                + "<yellow>2h</yellow><white>, </white><yellow>1d</yellow><white>.</white>");
    }

    // =========================
    // HELPERS
    // =========================

    private static List<CmdBlockDeleter.Target> filterByWorlds(
            List<CmdBlockTracker.ActiveCmdBlock> active, List<World> worlds) {
        List<CmdBlockDeleter.Target> out = new ArrayList<>();
        for (CmdBlockTracker.ActiveCmdBlock block : active) {
            if (worlds == null || inWorlds(block.world(), worlds)) out.add(toTarget(block));
        }
        return out;
    }

    private static boolean inWorlds(String worldName, List<World> worlds) {
        for (World world : worlds) {
            if (world.getName().equalsIgnoreCase(worldName)) return true;
        }
        return false;
    }

    private static CmdBlockDeleter.Target toTarget(CmdBlockTracker.ActiveCmdBlock block) {
        return new CmdBlockDeleter.Target(block.world(), block.x(), block.y(), block.z());
    }

    private static Integer parseIndex(String raw) {
        String value = raw.startsWith("#") ? raw.substring(1) : raw;
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String stateTag(boolean enabled) {
        return enabled ? "<green>ON</green>" : "<red>OFF</red>";
    }

    private static boolean require(CommandSender sender, String permission) {
        if (sender.hasPermission(permission)) return true;
        CommandErrors.noPermission(sender, permission);
        return false;
    }

    private static boolean requireAny(CommandSender sender, String... permissions) {
        for (String permission : permissions) {
            if (sender.hasPermission(permission)) return true;
        }
        CommandErrors.noPermission(sender, permissions[0]);
        return false;
    }

    private static void send(CommandSender sender, String miniMessage) {
        sender.sendMessage(MessageUtil.parse(MessageUtil.PREFIX + miniMessage));
    }

    private static void usage(CommandSender sender) {
        send(sender, "<dark_gray>────────── <white>Command block control</white> <dark_gray>──────────");
        send(sender, "<gray>/ui cmdblock </gray><yellow>list</yellow><gray> [page]</gray>");
        send(sender, "<gray>/ui cmdblock </gray><yellow>breaker</yellow><gray> "
                + "on|off|on-temp|off-temp [-t [time]]</gray>");
        send(sender, "<gray>/ui cmdblock </gray><yellow>breaker status</yellow>");
        send(sender, "<gray>/ui cmdblock </gray><yellow>delete</yellow><gray> "
                + "[#number|all] [-t [time]] [-w [world,...]] [-confirm]</gray>");
        send(sender, "<gray>/ui cmdblock </gray><yellow>status</yellow>");
        send(sender, "<dark_gray>Time suffixes: </dark_gray><white>s</white><dark_gray>=sec, </dark_gray>"
                + "<white>m</white><dark_gray>=min, </dark_gray><white>h</white><dark_gray>=hour, </dark_gray>"
                + "<white>d</white><dark_gray>=day</dark_gray>");
    }
}
