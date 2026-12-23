package com.ultimateimprovements.util;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Config-friendly duration text such as {@code 30s}, {@code 5m}, {@code 2h},
 * {@code 7d}, or a combined value like {@code 1h30m}.
 * <p>
 * The parser also accepts spaces between the amount and the unit and between
 * tokens ({@code 1h 30m}), and upper-case units ({@code 5M}). Every amount must
 * be a positive whole number; an empty, partial or unknown value yields
 * {@code -1} so callers can fall back to their default.
 * <p>
 * {@link #parseMillisAllowZero(String)} additionally accepts a zero total —
 * {@code 0}, {@code 0s}, {@code 0m}, {@code 0h}, {@code 0d} — returning
 * {@code 0L}, which callers may use as a "feature disabled" marker.
 */
public final class DurationUtil {

    private static final Pattern TOKEN =
            Pattern.compile("(\\d+)\\s*([smhd])\\s*", Pattern.CASE_INSENSITIVE);

    private DurationUtil() {}

    /**
     * Parses a duration with the {@code s}/{@code m}/{@code h}/{@code d}
     * suffixes into milliseconds.
     *
     * @return milliseconds, or {@code -1} when the text is not a valid duration
     *         (zero included)
     */
    public static long parseMillis(String raw) {
        return parse(raw, false);
    }

    /**
     * Parses a duration like {@link #parseMillis(String)}, but a zero value
     * ({@code 0} with any unit, or a bare {@code 0}) is valid and returns
     * {@code 0L} — the "disabled" marker for cooldowns.
     *
     * @return milliseconds (possibly {@code 0L}), or {@code -1} when invalid
     */
    public static long parseMillisAllowZero(String raw) {
        return parse(raw, true);
    }

    private static long parse(String raw, boolean allowZero) {
        if (raw == null) return -1L;

        String value = raw.toLowerCase(Locale.ROOT).trim();
        if (value.isEmpty()) return -1L;
        if (allowZero && value.equals("0")) return 0L;

        Matcher matcher = TOKEN.matcher(value);
        long total = 0L;
        int consumed = 0;
        boolean found = false;

        while (matcher.find()) {
            // Reject gaps such as "5x10m" or a leading/trailing junk token.
            if (matcher.start() != consumed) return -1L;
            consumed = matcher.end();

            long amount;
            try {
                amount = Long.parseLong(matcher.group(1));
            } catch (NumberFormatException e) {
                return -1L;
            }
            if (amount < 0L || (!allowZero && amount == 0L)) return -1L;

            long unit = switch (matcher.group(2).charAt(0)) {
                case 's' -> 1000L;
                case 'm' -> 60_000L;
                case 'h' -> 3_600_000L;
                case 'd' -> 86_400_000L;
                default -> -1L;
            };
            if (unit < 0L) return -1L;

            try {
                total = Math.addExact(total, Math.multiplyExact(amount, unit));
            } catch (ArithmeticException e) {
                return -1L;
            }
            found = true;
        }

        if (!found || consumed != value.length()) return -1L;
        if (total < 0L || (!allowZero && total == 0L)) return -1L;
        return total;
    }

    /**
     * Human-readable duration such as {@code 1d 2h 3m 4s}; {@code 0s} for zero
     * or negative input. Useful for log lines and admin messages.
     */
    public static String format(long millis) {
        long totalSeconds = Math.max(0L, millis) / 1000L;
        long days = totalSeconds / 86_400L;
        long hours = (totalSeconds % 86_400L) / 3_600L;
        long minutes = (totalSeconds % 3_600L) / 60L;
        long seconds = totalSeconds % 60L;

        StringBuilder out = new StringBuilder();
        appendUnit(out, days, "d");
        appendUnit(out, hours, "h");
        appendUnit(out, minutes, "m");
        if (seconds > 0L) appendUnit(out, seconds, "s");
        return out.length() == 0 ? "0s" : out.toString();
    }

    /**
     * Compact duration for cooldown placeholders: exact whole seconds stay
     * integer ({@code 1s}, {@code 15s}), sub-second and fractional values keep
     * one decimal ({@code 0.4s}, {@code 1.5s}), and anything from ten seconds
     * up uses {@link #format(long)} ({@code 2m 5s}).
     */
    public static String formatCooldown(long millis) {
        long safe = Math.max(0L, millis);
        if (safe < 10_000L) {
            if (safe % 1000L == 0L) return (safe / 1000L) + "s";
            return String.format(Locale.ROOT, "%.1fs", safe / 1000.0D);
        }
        return format(safe);
    }

    private static void appendUnit(StringBuilder out, long amount, String unit) {
        if (amount <= 0L) return;
        if (out.length() > 0) out.append(' ');
        out.append(amount).append(unit);
    }
}
