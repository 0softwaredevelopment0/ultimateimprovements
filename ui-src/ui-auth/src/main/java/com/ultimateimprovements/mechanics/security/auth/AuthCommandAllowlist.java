package com.ultimateimprovements.mechanics.security.auth;

import java.util.List;
import java.util.Locale;

/**
 * Commands an unauthenticated player may run before login.
 * <p>
 * Shared by {@link AuthListener} (execution gate),
 * {@link UnauthenticatedCommandLogFilter} (console log gate) and
 * {@code /ui auth whitelist} (the chat menu that lists these commands): only
 * {@code /ui auth}, {@code /ui auth login [args]} and
 * {@code /ui auth whitelist [page]} are allowed; everything else is blocked and
 * kept out of the server log.
 */
public final class AuthCommandAllowlist {

    /** One row of the {@code /ui auth whitelist} menu. */
    public record Entry(String command, String descriptionKey, String descriptionDefault) {
    }

    private static final List<Entry> ENTRIES = List.of(
            new Entry("/ui auth",
                    "auth.messages.whitelist_entry_auth",
                    "re-open the authorization window"),
            new Entry("/ui auth login",
                    "auth.messages.whitelist_entry_login",
                    "re-open the authorization window (same as /ui auth)"),
            new Entry("/ui auth whitelist [page]",
                    "auth.messages.whitelist_entry_whitelist",
                    "show the commands allowed before login"));

    private AuthCommandAllowlist() {
    }

    /** Rows shown by {@code /ui auth whitelist}; the list mirrors {@link #isAllowed}. */
    public static List<Entry> entries() {
        return ENTRIES;
    }

    /**
     * True when the raw command (with leading {@code /}, arguments allowed)
     * is on the pre-login allow-list. Case-insensitive, surrounding whitespace
     * ignored. A {@code null} or blank command is not allowed.
     */
    public static boolean isAllowed(String rawCommand) {
        if (rawCommand == null) return false;
        String msg = rawCommand.toLowerCase(Locale.ROOT).trim();
        return msg.equals("/ui auth")
                || msg.equals("/ui auth login")
                || msg.startsWith("/ui auth login ")
                || msg.equals("/ui auth whitelist")
                || msg.startsWith("/ui auth whitelist ");
    }
}
