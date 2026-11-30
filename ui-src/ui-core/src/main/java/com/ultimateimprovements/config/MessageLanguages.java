package com.ultimateimprovements.config;

import org.bukkit.configuration.file.FileConfiguration;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * MessageLanguages — the single source of truth for how message languages map
 * to config sections.
 * <p>
 * English is the default language and lives in the plain {@code messages}
 * section (no suffix). Every other language lives in {@code messages_<code>},
 * for example {@code messages_ru} for Russian or {@code messages_cn} for a
 * manually added Chinese translation. Any language code matching
 * {@code [a-z0-9_-]+} is accepted, so a server owner can add a translation
 * without a plugin update.
 * <p>
 * Settings (inside the {@code messages} table of {@code UI-Core.toml}):
 * <ul>
 *   <li>{@code messages.lang} — active language, default {@code "en"};</li>
 *   <li>{@code messages.fallback} — language used when a key is missing from
 *       the active language, default {@code "en"}.</li>
 * </ul>
 */
public final class MessageLanguages {

    /** Default language code (also the language of the unsuffixed section). */
    public static final String DEFAULT = "en";

    /** Section holding the default (English) texts and the language settings. */
    public static final String DEFAULT_SECTION = "messages";

    /** Prefix of every non-default language section ({@code messages_<code>}). */
    public static final String SECTION_PREFIX = "messages_";

    /** Language codes may be added by hand, so allow letters, digits, '_' and '-'. */
    private static final Pattern CODE = Pattern.compile("[a-z0-9_-]+");

    private MessageLanguages() {}

    /**
     * Normalizes a language code: trims, lower-cases and validates it. Blank or
     * malformed values fall back to {@link #DEFAULT}.
     */
    public static String normalize(String raw) {
        if (raw == null) return DEFAULT;
        String value = raw.trim().toLowerCase(Locale.ROOT);
        return CODE.matcher(value).matches() ? value : DEFAULT;
    }

    /** @return true when {@code raw} is a usable language code (after normalization). */
    public static boolean isValid(String raw) {
        if (raw == null) return false;
        String value = raw.trim().toLowerCase(Locale.ROOT);
        return !value.isEmpty() && CODE.matcher(value).matches();
    }

    /**
     * @return the config section for a language: {@code messages} for English,
     *         {@code messages_<code>} for every other language.
     */
    public static String section(String lang) {
        String normalized = normalize(lang);
        return DEFAULT.equals(normalized) ? DEFAULT_SECTION : SECTION_PREFIX + normalized;
    }

    /** Active language from {@code messages.lang}. */
    public static String current(FileConfiguration config) {
        return config == null ? DEFAULT : normalize(config.getString(DEFAULT_SECTION + ".lang", DEFAULT));
    }

    /** Fallback language from {@code messages.fallback}. */
    public static String fallback(FileConfiguration config) {
        return config == null ? DEFAULT : normalize(config.getString(DEFAULT_SECTION + ".fallback", DEFAULT));
    }

    /**
     * Sections to try, in order: active language, configured fallback, then the
     * default English section. Duplicates are removed, so an English server gets
     * a single lookup.
     */
    public static List<String> sections(FileConfiguration config) {
        Set<String> out = new LinkedHashSet<>();
        out.add(section(current(config)));
        out.add(section(fallback(config)));
        out.add(DEFAULT_SECTION);
        return new ArrayList<>(out);
    }
}
