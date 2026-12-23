package com.ultimateimprovements.command.warp;

import com.ultimateimprovements.util.MessageUtil;

import java.util.Locale;

/**
 * Warp name helpers.
 * <p>
 * A warp has two names:
 * <ul>
 *   <li><b>raw name</b> — what the creator typed (MiniMessage allowed), stored
 *       and rendered as-is;</li>
 *   <li><b>key</b> — MiniMessage tags stripped, trimmed and lowercased. Command
 *       targets are always matched by key, so {@code "<white>Home"} and
 *       {@code "home"} refer to the same warp.</li>
 * </ul>
 * Surrounding double quotes are kept by the dispatcher tokenizer; every name
 * read from command arguments goes through {@link #unquote(String)} first.
 */
public final class WarpNames {

    private WarpNames() {}

    /** Removes one pair of surrounding double quotes (the dispatcher keeps them). */
    public static String unquote(String value) {
        if (value == null) return "";
        String trimmed = value.trim();
        if (trimmed.length() >= 2 && trimmed.startsWith("\"") && trimmed.endsWith("\"")) {
            return trimmed.substring(1, trimmed.length() - 1).trim();
        }
        return trimmed;
    }

    /** Visible text of a raw name: MiniMessage/legacy formatting stripped. */
    public static String plain(String rawName) {
        if (rawName == null) return "";
        try {
            return MessageUtil.toPlainText(rawName);
        } catch (Exception e) {
            // Malformed MiniMessage — fall back to a simple tag strip instead of failing.
            return rawName.replaceAll("<[^>]*>", "");
        }
    }

    /** Command identity: visible text, trimmed and lowercased. */
    public static String key(String rawName) {
        return plain(rawName).trim().toLowerCase(Locale.ROOT);
    }

    /** Quotes a plain value for command hints when it contains spaces. */
    public static String quoteForCommand(String value) {
        if (value == null) return "\"\"";
        return value.indexOf(' ') >= 0 ? '"' + value + '"' : value;
    }
}
