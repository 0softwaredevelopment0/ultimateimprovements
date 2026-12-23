package com.ultimateimprovements.logs;

import java.util.Locale;

/**
 * Watch-list mode of a {@code /ui logs} logger.
 *
 * <ul>
 *   <li>{@link #WHITELIST} — only players present in the list are logged;</li>
 *   <li>{@link #BLACKLIST} — every player is logged except those present in
 *       the list (so a newly joined player is logged automatically).</li>
 * </ul>
 */
public enum LoggerMode {
    WHITELIST,
    BLACKLIST;

    /** Lower-case id used by commands and persistence ({@code whitelist}/{@code blacklist}). */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Parses {@code whitelist}/{@code blacklist}; returns {@code null} for anything else. */
    public static LoggerMode parse(String raw) {
        if (raw == null) return null;
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "whitelist", "white" -> WHITELIST;
            case "blacklist", "black" -> BLACKLIST;
            default -> null;
        };
    }

    /** Resolves a player's inclusion from whether the player is present in the list. */
    public boolean includes(boolean listed) {
        return this == WHITELIST ? listed : !listed;
    }
}
