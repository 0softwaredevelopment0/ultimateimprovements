package com.ultimateimprovements.mechanics.security.auth;

import java.util.Locale;

/**
 * Commands an unauthenticated player may run before login.
 * <p>
 * Shared by {@link AuthListener} (execution gate) and
 * {@link UnauthenticatedCommandLogFilter} (console log gate): only
 * {@code /ui auth} and {@code /ui auth login [args]} re-open the auth dialog;
 * everything else is blocked and kept out of the server log.
 */
public final class AuthCommandAllowlist {

    private AuthCommandAllowlist() {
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
                || msg.startsWith("/ui auth login ");
    }
}
