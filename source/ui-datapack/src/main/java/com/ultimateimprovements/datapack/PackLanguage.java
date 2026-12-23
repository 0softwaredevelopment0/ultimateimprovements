package com.ultimateimprovements.datapack;

import com.moandjiezana.toml.Toml;
import net.kyori.adventure.text.logger.slf4j.ComponentLogger;

import java.io.File;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * PackLanguage — the single source of truth for the bundled datapack's message
 * language.
 * <p>
 * Two very different pieces have to agree on it: {@link DatapackPackBootstrap}
 * (writes the {@code [messages]} / {@code [messages_<lang>]} texts into the zip, see
 * {@link DatapackMessages}) and {@link EnchantmentRegistryBootstrap} (picks the
 * enchantment display names, see there for why the language is baked in at
 * bootstrap time). If they diverged, a Russian server would render English names
 * for enchantments that came from the Russian config section, so the resolution
 * lives in one place only.
 * <p>
 * Resolution order: explicit {@code datapack.lang} (a language code such as
 * {@code "en"} or {@code "ru"}) wins, anything else ({@code "auto"}, blank,
 * unknown) follows {@code messages.lang} from {@code UI-Core.toml}, falling
 * back to {@link #DEFAULT_LANG}. A language without its own datapack section
 * falls back to {@code messages.fallback} and then English.
 */
final class PackLanguage {

    static final String EN = "en";
    static final String RU = "ru";

    /** Language used when nothing is configured and UI-Core has no preference yet. */
    static final String DEFAULT_LANG = EN;

    /** Section holding the default (English) texts. */
    static final String DEFAULT_SECTION = "messages";

    /** Prefix of every non-default language section ({@code messages_<code>}). */
    static final String SECTION_PREFIX = "messages_";

    /**
     * Language codes may be added by hand, so allow letters, digits, '_' and '-'.
     * Kept here instead of using {@code MessageLanguages} from UI-Core: the
     * bootstrapper runs before plugin classes are loadable, so UI-Core is not on
     * this JAR's classpath at that point.
     */
    private static final Pattern CODE = Pattern.compile("[a-z0-9_-]+");

    private PackLanguage() {}

    /**
     * Resolves the language: an explicit {@code datapack.lang} code wins,
     * anything else ("auto", blank, unknown) follows {@code messages.lang} from
     * {@code UI-Core.toml}, falling back to {@link #DEFAULT_LANG}.
     */
    static String resolve(String configured, File shared, ComponentLogger log) {
        String wanted = normalize(configured);
        if (wanted != null) return wanted;

        if (configured != null && !configured.isBlank()
                && !"auto".equalsIgnoreCase(configured.trim())) {
            log.warn("Unknown datapack.lang '" + configured
                    + "' (expected a language code such as 'en'/'ru', or 'auto')"
                    + " — following messages.lang instead.");
        }
        String global = readCoreLanguage(shared);
        return global == null ? DEFAULT_LANG : global;
    }

    /** Reads {@code messages.lang} straight from {@code configs/UI-Core.toml} (may not exist yet). */
    static String readCoreLanguage(File shared) {
        File core = new File(new File(shared, "configs"), "UI-Core.toml");
        if (!core.isFile()) return null;
        try {
            Toml messages = new Toml().read(core).getTable("messages");
            return messages == null ? null : normalize(messages.getString("lang"));
        } catch (Exception ignored) {
            return null;
        }
    }

    /** @return the normalized language code, or {@code null} when it is not a valid code */
    static String normalize(String lang) {
        if (lang == null) return null;
        String value = lang.trim().toLowerCase(Locale.ROOT);
        return CODE.matcher(value).matches() ? value : null;
    }

    /** @return the normalized code, or {@link #DEFAULT_LANG} for a blank/malformed value */
    static String normalizeOrDefault(String lang) {
        String value = normalize(lang);
        return value == null ? DEFAULT_LANG : value;
    }

    /** @return the config section for a language: {@code messages} for English, {@code messages_<code>} otherwise */
    static String section(String lang) {
        String value = normalizeOrDefault(lang);
        return EN.equals(value) ? DEFAULT_SECTION : SECTION_PREFIX + value;
    }
}
