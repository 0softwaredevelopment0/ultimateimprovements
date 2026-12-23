package com.ultimateimprovements.command.logs;

import com.ultimateimprovements.command.CommandErrors;
import com.ultimateimprovements.core.Main;
import com.ultimateimprovements.core.Permissions;
import com.ultimateimprovements.logs.ActionLogStore;
import com.ultimateimprovements.logs.ActionLogStore.ExportLine;
import com.ultimateimprovements.logs.ActionLogStore.ExportResult;
import com.ultimateimprovements.logs.ActionLogStore.LogRow;
import com.ultimateimprovements.logs.ActionLogStore.PurgeResult;
import com.ultimateimprovements.logs.LogType;
import com.ultimateimprovements.punish.PardonMessages;
import com.ultimateimprovements.punish.PunishmentManager;
import com.ultimateimprovements.util.MessageUtil;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.io.File;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * {@code /ui logs <type> view|export|purge} and the confirm/cancel flow.
 * <p>
 * All database lookups and exports run asynchronously; only the final chat
 * response is scheduled back on the main thread. The log types are
 * {@code cmd}, {@code ctp}, {@code death}, {@code xray} and {@code punish}.
 */
public final class ActionLogsCommand {

    private static final List<LogType> TYPES = List.of(
            LogType.CMD, LogType.CTP, LogType.DEATH, LogType.XRAY, LogType.PUNISH);

    private static final DateTimeFormatter TIME_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault());

    private static final long PURGE_TIMEOUT_MS = 30_000L;
    private static final int DEFAULT_PAGE_SIZE = 5;

    private static final Map<String, PendingPurge> PENDING = new ConcurrentHashMap<>();

    private record PendingPurge(LogType type, long since, long until, String timeRaw, long expiresAt) {}

    private ActionLogsCommand() {}

    // =========================
    // ROUTING
    // =========================

    /** Handles {@code /ui logs <type> …}. Returns true when consumed. */
    public static boolean handle(CommandSender sender, LogType type, String[] args) {
        // args[0] = logs, args[1] = type, args[2] = action or flag
        String action = args.length >= 3 ? args[2].toLowerCase(Locale.ROOT) : "view";
        if (action.startsWith("-")) {
            return view(sender, type, args, 2);
        }
        return switch (action) {
            case "view" -> view(sender, type, args, 3);
            case "export" -> export(sender, type, args);
            case "purge" -> purge(sender, type, args);
            default -> {
                sender.sendMessage(MessageUtil.parse(LogsMessages.usage()));
                yield true;
            }
        };
    }

    /** Handles {@code /ui logs confirm} and {@code /ui logs cancel}. */
    public static boolean handleConfirm(CommandSender sender, boolean confirm) {
        String perm = confirm ? Permissions.CMD_LOGS_CONFIRM : Permissions.CMD_LOGS_CANCEL;
        if (!sender.hasPermission(perm)) {
            CommandErrors.noPermission(sender, perm);
            return true;
        }

        String key = senderKey(sender);
        PendingPurge pending = PENDING.remove(key);
        if (pending == null) {
            sender.sendMessage(MessageUtil.parse(LogsMessages.purgeNoPending()));
            return true;
        }
        if (System.currentTimeMillis() > pending.expiresAt()) {
            sender.sendMessage(MessageUtil.parse(LogsMessages.purgeExpired()));
            return true;
        }
        if (!confirm) {
            sender.sendMessage(MessageUtil.parse(LogsMessages.purgeCancelled()));
            return true;
        }
        if (!sender.hasPermission(permissionFor(pending.type(), "purge"))) {
            CommandErrors.noPermission(sender, permissionFor(pending.type(), "purge"));
            return true;
        }

        LogType type = pending.type();
        long since = pending.since();
        long until = pending.until();
        async(sender, () -> {
            PurgeResult result = executePurge(type, since, until);
            String msg = LogsMessages.purgeDone(typeLabel(type), result.rows(),
                    ActionLogStore.formatSize(result.bytes()));
            main(() -> sender.sendMessage(MessageUtil.parse(msg)));
        });
        return true;
    }

    private static PurgeResult executePurge(LogType type, long since, long until) {
        if (type == LogType.PUNISH) {
            return PunishmentManager.purgeLogsWithin(since, until);
        }
        return ActionLogStore.purgeWithin(type, since, until);
    }

    // =========================
    // VIEW
    // =========================

    private static boolean view(CommandSender sender, LogType type, String[] args, int start) {
        String perm = permissionFor(type, "view");
        if (!sender.hasPermission(perm)) {
            CommandErrors.noPermission(sender, perm);
            return true;
        }

        long since = -1L;
        String timeRaw = null;
        int page = 1;
        for (int i = start; i < args.length; i++) {
            String raw = args[i];
            String lower = raw.toLowerCase(Locale.ROOT);
            if (lower.equals("-p") || lower.startsWith("-p:")) {
                String value = lower.equals("-p")
                        ? (i + 1 < args.length ? args[++i] : "")
                        : unquote(raw.substring(3));
                try {
                    page = Math.max(1, Integer.parseInt(value.trim()));
                } catch (NumberFormatException e) {
                    sender.sendMessage(MessageUtil.parse(LogsMessages.viewUsage()));
                    return true;
                }
            } else if (lower.equals("-t") || lower.startsWith("-t:")) {
                timeRaw = unquote(lower.equals("-t")
                        ? (i + 1 < args.length ? args[++i] : "")
                        : raw.substring(3)).trim();
                long ms = parseDurationMs(timeRaw);
                if (ms <= 0) {
                    sender.sendMessage(MessageUtil.parse(LogsMessages.invalidTime(timeRaw)));
                    return true;
                }
                since = System.currentTimeMillis() - ms;
            } else {
                sender.sendMessage(MessageUtil.parse(LogsMessages.viewUsage()));
                return true;
            }
        }

        final long sinceFilter = since;
        final String timeFilter = timeRaw;
        final int requestedPage = page;
        final long until = System.currentTimeMillis();
        final int pageSize = pageSize();

        async(sender, () -> {
            int total = count(type, sinceFilter, until);
            int totalPages = Math.max(1, (int) Math.ceil(total / (double) pageSize));
            int safePage = Math.min(requestedPage, totalPages);
            int offset = (safePage - 1) * pageSize;

            List<String> rendered = new ArrayList<>();
            if (type == LogType.PUNISH) {
                for (PunishmentManager.LogEntry e : PunishmentManager.findLogEntriesInWindow(
                        sinceFilter < 0 ? 0 : sinceFilter, until, offset, pageSize)) {
                    rendered.add(renderPunishEntry(e));
                }
            } else {
                for (LogRow row : ActionLogStore.find(type, sinceFilter < 0 ? null : sinceFilter,
                        offset, pageSize)) {
                    rendered.add(LogsMessages.entry(row.id(),
                            TIME_FORMAT.format(Instant.ofEpochMilli(row.createdAt())),
                            row.playerName(), row.content()));
                }
            }

            final int finalTotal = total;
            final int finalPage = safePage;
            final int finalTotalPages = totalPages;
            main(() -> renderView(sender, type, finalTotal, finalPage, finalTotalPages,
                    rendered, timeFilter));
        });
        return true;
    }

    private static int count(LogType type, Long since, long until) {
        if (type == LogType.PUNISH) {
            return PunishmentManager.countLogEntriesInWindow(since == null ? 0 : since, until);
        }
        return ActionLogStore.count(type, since);
    }

    private static void renderView(CommandSender sender, LogType type, int total, int page,
                                   int totalPages, List<String> entries, String timeFilter) {
        boolean clickable = sender instanceof Player;
        sender.sendMessage(MessageUtil.parse(LogsMessages.header(typeLabel(type), total)));

        StringBuilder tabs = new StringBuilder();
        for (LogType tab : TYPES) {
            String label = typeLabel(tab);
            if (tab == type) {
                tabs.append(LogsMessages.tabActive(label));
            } else if (clickable) {
                String cmd = "/ui logs " + tab.id() + " view -p 1"
                        + (timeFilter != null ? " -t " + timeFilter : "");
                tabs.append("<click:run_command:").append(cmd).append('>')
                        .append(LogsMessages.tabInactive(label)).append("</click>");
            } else {
                tabs.append(LogsMessages.tabInactive(label));
            }
            tabs.append(' ');
        }
        sender.sendMessage(MessageUtil.parse(tabs.toString()));

        if (entries.isEmpty()) {
            sender.sendMessage(MessageUtil.parse(LogsMessages.empty()));
        } else {
            for (String line : entries) {
                sender.sendMessage(MessageUtil.parse(line));
            }
        }

        String suffix = timeFilter != null ? " -t " + timeFilter : "";
        String prev;
        if (page > 1) {
            String label = LogsMessages.prevLabel();
            prev = clickable
                    ? "<click:run_command:/ui logs " + type.id() + " view -p " + (page - 1)
                        + suffix + ">" + label + "</click>"
                    : label;
        } else {
            prev = LogsMessages.disabledLabel("« Prev");
        }
        String next;
        if (page < totalPages) {
            String label = LogsMessages.nextLabel();
            next = clickable
                    ? "<click:run_command:/ui logs " + type.id() + " view -p " + (page + 1)
                        + suffix + ">" + label + "</click>"
                    : label;
        } else {
            next = LogsMessages.disabledLabel("Next »");
        }
        sender.sendMessage(MessageUtil.parse(prev + "  " + LogsMessages.page(page, totalPages)
                + "  " + next));
    }

    private static String renderPunishEntry(PunishmentManager.LogEntry entry) {
        String typeLabel = PardonMessages.typeLabel(entry.type);
        String time = TIME_FORMAT.format(Instant.ofEpochMilli(entry.createdAt));
        return switch (entry.action) {
            case PARDON -> LogsMessages.entryPardon(
                    entry.id, typeLabel, entry.playerName, entry.actor, time, entry.reason);
            case EXPIRE -> LogsMessages.entryExpire(
                    entry.id, typeLabel, entry.playerName, entry.actor, time, entry.reason);
            case PUNISH -> LogsMessages.entryPunish(
                    entry.id, typeLabel, entry.playerName, entry.actor, time, entry.reason);
        };
    }

    // =========================
    // EXPORT
    // =========================

    private static boolean export(CommandSender sender, LogType type, String[] args) {
        String perm = permissionFor(type, "export");
        if (!sender.hasPermission(perm)) {
            CommandErrors.noPermission(sender, perm);
            return true;
        }

        String timeRaw = null;
        boolean badFlag = false;
        for (int i = 3; i < args.length; i++) {
            String raw = args[i];
            String lower = raw.toLowerCase(Locale.ROOT);
            if (lower.equals("-t") || lower.startsWith("-t:")) {
                timeRaw = unquote(lower.equals("-t")
                        ? (i + 1 < args.length ? args[++i] : "")
                        : raw.substring(3)).trim();
            } else {
                badFlag = true;
            }
        }
        if (badFlag) {
            sender.sendMessage(MessageUtil.parse(LogsMessages.exportUsage()));
            return true;
        }
        if (timeRaw == null || timeRaw.isBlank()) {
            sender.sendMessage(MessageUtil.parse(LogsMessages.exportRequiresTime()));
            return true;
        }
        long ms = parseDurationMs(timeRaw);
        if (ms <= 0) {
            sender.sendMessage(MessageUtil.parse(LogsMessages.invalidTime(timeRaw)));
            return true;
        }

        long until = System.currentTimeMillis();
        long since = until - ms;
        final String actor = sender instanceof Player player ? player.getName() : "Console";
        async(sender, () -> {
            ExportResult result = exportNow(type, since, until, actor);
            if (result.noChanges()) {
                String msg = LogsMessages.exportNoChanges(typeLabel(type));
                main(() -> sender.sendMessage(MessageUtil.parse(msg)));
                return;
            }
            if (result.entries() == 0) {
                String msg = LogsMessages.exportEmpty(typeLabel(type));
                main(() -> sender.sendMessage(MessageUtil.parse(msg)));
                return;
            }
            List<String> names = new ArrayList<>();
            for (File f : result.files()) names.add(f.getName());
            String msg = LogsMessages.exportDone(typeLabel(type), result.entries(),
                    String.join(", ", names), ActionLogStore.formatSize(result.bytes()));
            main(() -> sender.sendMessage(MessageUtil.parse(msg)));
        });
        return true;
    }

    private static ExportResult exportNow(LogType type, long since, long until, String actor) {
        if (type != LogType.PUNISH) {
            return ActionLogStore.export(type, since, until, actor);
        }
        List<PunishmentManager.LogEntry> entries =
                PunishmentManager.findAllLogEntriesInWindow(since, until);
        List<ExportLine> lines = new ArrayList<>(entries.size());
        for (PunishmentManager.LogEntry e : entries) {
            String action = e.action.name().toLowerCase(Locale.ROOT);
            String body = "#" + e.id + " " + action + " " + e.type.name().toLowerCase(Locale.ROOT)
                    + " " + e.playerName + " by " + e.actor
                    + (e.reason == null || e.reason.isBlank() ? "" : " | " + e.reason);
            lines.add(new ExportLine(e.createdAt, body));
        }
        return ActionLogStore.writeExport(LogType.PUNISH.fileBase(), lines, actor);
    }

    // =========================
    // PURGE
    // =========================

    private static boolean purge(CommandSender sender, LogType type, String[] args) {
        String perm = permissionFor(type, "purge");
        if (!sender.hasPermission(perm)) {
            CommandErrors.noPermission(sender, perm);
            return true;
        }

        String timeRaw = null;
        boolean badFlag = false;
        for (int i = 3; i < args.length; i++) {
            String raw = args[i];
            String lower = raw.toLowerCase(Locale.ROOT);
            if (lower.equals("-t") || lower.startsWith("-t:")) {
                timeRaw = unquote(lower.equals("-t")
                        ? (i + 1 < args.length ? args[++i] : "")
                        : raw.substring(3)).trim();
            } else {
                badFlag = true;
            }
        }
        if (badFlag) {
            sender.sendMessage(MessageUtil.parse(LogsMessages.purgeUsage()));
            return true;
        }
        if (timeRaw == null || timeRaw.isBlank()) {
            sender.sendMessage(MessageUtil.parse(LogsMessages.purgeRequiresTime()));
            return true;
        }
        long ms = parseDurationMs(timeRaw);
        if (ms <= 0) {
            sender.sendMessage(MessageUtil.parse(LogsMessages.invalidTime(timeRaw)));
            return true;
        }

        long until = System.currentTimeMillis();
        long since = until - ms;
        String timeLabel = timeRaw;
        PENDING.put(senderKey(sender), new PendingPurge(
                type, since, until, timeLabel, until + PURGE_TIMEOUT_MS));

        final long finalSince = since;
        final long finalUntil = until;
        async(sender, () -> {
            int count = count(type, finalSince, finalUntil);
            boolean clickable = sender instanceof Player;
            int timeoutSeconds = (int) (PURGE_TIMEOUT_MS / 1000L);
            String msg = clickable
                    ? LogsMessages.purgeConfirm(typeLabel(type), timeLabel, count, timeoutSeconds)
                    : LogsMessages.purgeConfirmConsole(typeLabel(type), timeLabel, count, timeoutSeconds);
            main(() -> sender.sendMessage(MessageUtil.parse(msg)));
        });
        return true;
    }

    // =========================
    // HELPERS
    // =========================

    private static int pageSize() {
        try {
            Main plugin = Main.getInstance();
            if (plugin == null) return DEFAULT_PAGE_SIZE;
            int configured = plugin.getConfig().getInt("logs.page_size", DEFAULT_PAGE_SIZE);
            return Math.max(1, Math.min(200, configured));
        } catch (Exception ignored) {
            return DEFAULT_PAGE_SIZE;
        }
    }

    private static String typeLabel(LogType type) {
        String fallback = switch (type) {
            case CMD -> "Command";
            case CTP -> "Creative-tab";
            case DEATH -> "Death";
            case XRAY -> "X-ray";
            case PUNISH -> "Punish";
        };
        return LogsMessages.typeLabel(type.id(), fallback);
    }

    public static String permissionFor(LogType type, String action) {
        return "ui.command.logs." + type.id() + "." + action;
    }

    private static String senderKey(CommandSender sender) {
        if (sender instanceof Player player) return "player:" + player.getUniqueId();
        return "console:" + sender.getName().toLowerCase(Locale.ROOT);
    }

    private static void async(CommandSender sender, Runnable work) {
        Main plugin = Main.getInstance();
        if (plugin == null || !plugin.isEnabled()) {
            try {
                work.run();
            } catch (Throwable t) {
                sender.sendMessage(MessageUtil.parse(LogsMessages.error(t.getMessage())));
            }
            return;
        }
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                work.run();
            } catch (Throwable t) {
                main(() -> sender.sendMessage(MessageUtil.parse(
                        LogsMessages.error(t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage()))));
            }
        });
    }

    private static void main(Runnable task) {
        Main plugin = Main.getInstance();
        if (plugin == null || !plugin.isEnabled()) {
            task.run();
            return;
        }
        try {
            Bukkit.getScheduler().runTask(plugin, task);
        } catch (Throwable ignored) {
            task.run();
        }
    }

    /** Parses s/m/h/d/w durations; -1 when invalid. */
    public static long parseDurationMs(String value) {
        if (value == null) return -1;
        String lower = value.trim().toLowerCase(Locale.ROOT);
        if (lower.length() < 2) return -1;
        char unit = lower.charAt(lower.length() - 1);
        long amount;
        try {
            amount = Long.parseLong(lower.substring(0, lower.length() - 1));
        } catch (NumberFormatException e) {
            return -1;
        }
        if (amount <= 0) return -1;
        long factor = switch (unit) {
            case 's' -> 1_000L;
            case 'm' -> 60_000L;
            case 'h' -> 3_600_000L;
            case 'd' -> 86_400_000L;
            case 'w' -> 604_800_000L;
            default -> -1L;
        };
        if (factor <= 0) return -1;
        try {
            long ms = Math.multiplyExact(amount, factor);
            return ms > 0 ? ms : -1;
        } catch (ArithmeticException e) {
            return -1;
        }
    }

    private static String unquote(String value) {
        if (value == null || value.length() < 2) return value == null ? "" : value;
        if (value.startsWith("\"") && value.endsWith("\"")) {
            return value.substring(1, value.length() - 1);
        }
        return value;
    }
}
