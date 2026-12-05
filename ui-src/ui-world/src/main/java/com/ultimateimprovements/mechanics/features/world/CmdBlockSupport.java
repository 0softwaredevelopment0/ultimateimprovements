package com.ultimateimprovements.mechanics.features.world;

import com.ultimateimprovements.util.ConsoleLogger;
import com.ultimateimprovements.util.MessageUtil;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Small shared helpers for the {@code /ui cmdblock} tool: persistence keys,
 * requester notifications and the {@code <N>s|m|h|d} time format (same
 * semantics as {@code /ui whitelist -t}).
 */
final class CmdBlockSupport {

    /** {@code ui_state} namespace shared by the breaker and the pending deletions. */
    static final String STATE_NAMESPACE = "cmdblock";

    /** Field separator for persisted records (never occurs in world/player names). */
    static final String SEP = "\u0001";

    /** Requester marker used when the command came from the console/RCON. */
    static final String CONSOLE = "CONSOLE";

    private static final DateTimeFormatter TIME_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private CmdBlockSupport() {}

    /** Player name for player senders, {@link #CONSOLE} for everything else. */
    static String requesterName(CommandSender sender) {
        return sender instanceof Player player ? player.getName() : CONSOLE;
    }

    /** Sends a prefixed MiniMessage line to the requester (and mirrors it in the console log). */
    static void notifyRequester(String requester, String miniMessage) {
        String full = MessageUtil.PREFIX + miniMessage;
        if (requester != null && !requester.isBlank() && !CONSOLE.equalsIgnoreCase(requester)) {
            Player player = Bukkit.getPlayerExact(requester);
            if (player != null) {
                player.sendMessage(MessageUtil.parse(full, player));
            }
        } else {
            Bukkit.getConsoleSender().sendMessage(MessageUtil.parse(full));
        }
        ConsoleLogger.info("[CmdBlock] " + MessageUtil.toPlainText(full));
    }

    /** Parses {@code 30s}, {@code 5m}, {@code 2h}, {@code 7d}; -1 when invalid. */
    static long parseDuration(String raw) {
        if (raw == null || raw.isEmpty()) return -1L;
        String lower = raw.toLowerCase(Locale.ROOT).trim();
        if (lower.length() < 2) return -1L;

        char unit = lower.charAt(lower.length() - 1);
        long amount;
        try {
            amount = Long.parseLong(lower.substring(0, lower.length() - 1));
        } catch (NumberFormatException e) {
            return -1L;
        }
        if (amount <= 0) return -1L;

        return switch (unit) {
            case 's' -> amount * 1000L;
            case 'm' -> amount * 60_000L;
            case 'h' -> amount * 3_600_000L;
            case 'd' -> amount * 86_400_000L;
            default -> -1L;
        };
    }

    /** Human-readable duration such as {@code 1d 2h 3m 4s}. */
    static String formatDuration(long millis) {
        long totalSeconds = Math.max(0L, (millis + 999L) / 1000L);
        long days = totalSeconds / 86_400L;
        long hours = (totalSeconds % 86_400L) / 3_600L;
        long minutes = (totalSeconds % 3_600L) / 60L;
        long seconds = totalSeconds % 60L;

        StringBuilder out = new StringBuilder();
        appendUnit(out, days, "d");
        appendUnit(out, hours, "h");
        appendUnit(out, minutes, "m");
        if (out.length() == 0 || seconds > 0) appendUnit(out, seconds, "s");
        return out.length() == 0 ? "0s" : out.toString();
    }

    private static void appendUnit(StringBuilder out, long value, String unit) {
        if (value <= 0) return;
        if (out.length() > 0) out.append(' ');
        out.append(value).append(unit);
    }

    /** Absolute local time for the "exact time" part of a schedule confirmation. */
    static String formatTime(long epochMillis) {
        return Instant.ofEpochMilli(epochMillis)
                .atZone(ZoneId.systemDefault())
                .format(TIME_FORMAT);
    }
}
