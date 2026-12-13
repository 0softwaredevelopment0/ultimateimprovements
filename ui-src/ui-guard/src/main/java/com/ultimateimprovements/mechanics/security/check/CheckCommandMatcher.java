package com.ultimateimprovements.mechanics.security.check;

import java.util.List;
import java.util.Locale;

/**
 * Command allow-list used while a player is frozen during an anti-cheat check.
 * <p>
 * Entries are matched against the command a player tried to run, without the
 * leading slash and case-insensitively. The {@code /ui} command is always
 * canonicalised, so {@code ui chatchnl check},
 * {@code ultimateimprovements chatchnl check} and
 * {@code ui:chatchnl check} are the same command.
 * <p>
 * A {@code *} token is a wildcard matching zero or more remaining tokens, so
 * the default entry {@code ui chatchnl *} allows {@code /ui chatchnl} and every
 * subcommand such as {@code /ui chatchnl check} or
 * {@code /ui chatchnl private Alex}.
 */
final class CheckCommandMatcher {

    /** The canonical name of the plugin's root command. */
    private static final String ROOT_COMMAND = "ui";
    /** Alternate name of the root command (paper-plugin aliases). */
    private static final String ROOT_COMMAND_ALIAS = "ultimateimprovements";
    /** Wildcard token. */
    private static final String WILDCARD = "*";

    private CheckCommandMatcher() {}

    /**
     * @param rawCommand the command as typed by the player (with or without a
     *                   leading slash)
     * @param patterns   configured allow-list entries
     * @return {@code true} when the command matches at least one entry
     */
    static boolean matches(String rawCommand, List<String> patterns) {
        String command = normalize(rawCommand);
        if (command.isEmpty() || patterns == null) return false;
        for (String pattern : patterns) {
            if (matchesNormalized(command, normalize(pattern))) return true;
        }
        return false;
    }

    /**
     * Normalizes a command or a pattern: strips the leading slash, lower-cases,
     * collapses whitespace, drops a plugin namespace prefix and maps the
     * {@code ultimateimprovements} alias to {@code ui}.
     */
    static String normalize(String raw) {
        if (raw == null) return "";
        String value = raw.trim();
        while (value.startsWith("/")) {
            value = value.substring(1).trim();
        }
        if (value.isEmpty()) return "";

        value = value.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");

        int space = value.indexOf(' ');
        String head = space < 0 ? value : value.substring(0, space);
        String tail = space < 0 ? "" : value.substring(space + 1);

        int colon = head.indexOf(':');
        if (colon >= 0 && colon + 1 < head.length()) {
            head = head.substring(colon + 1);
        }
        if (head.equals(ROOT_COMMAND_ALIAS)) head = ROOT_COMMAND;

        return tail.isEmpty() ? head : head + " " + tail;
    }

    /** Glob match with {@code *} tokens matching zero or more tokens. */
    private static boolean matchesNormalized(String command, String pattern) {
        if (pattern.isEmpty()) return false;
        String[] commandTokens = command.split(" ");
        String[] patternTokens = pattern.split(" ");
        return matchesTokens(commandTokens, 0, patternTokens, 0);
    }

    private static boolean matchesTokens(String[] command, int commandIndex,
                                         String[] pattern, int patternIndex) {
        if (patternIndex == pattern.length) {
            return commandIndex == command.length;
        }
        String patternToken = pattern[patternIndex];
        if (patternToken.equals(WILDCARD)) {
            // `*` consumes zero or more command tokens.
            for (int next = commandIndex; next <= command.length; next++) {
                if (matchesTokens(command, next, pattern, patternIndex + 1)) return true;
            }
            return false;
        }
        if (commandIndex >= command.length) return false;
        if (!patternToken.equals(command[commandIndex])) return false;
        return matchesTokens(command, commandIndex + 1, pattern, patternIndex + 1);
    }
}
