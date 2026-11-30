package com.ultimateimprovements.datapack;

import com.moandjiezana.toml.Toml;
import net.kyori.adventure.text.logger.slf4j.ComponentLogger;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * DatapackMessages — the datapack's display texts, substituted into the pack
 * while it is built.
 * <p>
 * The bundled pack is language-neutral: a JSON file carries a config key in its
 * {@code "text"} fields (for example {@code datapack.advancement.kaboom.title})
 * instead of a translated string. The translations live in
 * {@code configs/UI-Datapack.toml} — {@code [messages.datapack]} for the default
 * (English) texts, {@code [messages.datapack]} for Russian and
 * {@code [messages_<lang>.datapack]} for any extra language added by hand. The
 * language is chosen like everywhere else: {@code datapack.lang}, or
 * {@code messages.lang} when it is {@code auto} ({@link PackLanguage}), with
 * {@code messages.fallback} then English as fallbacks.
 * <p>
 * The substitution happens in {@link DatapackPackBootstrap#buildZip}, so the
 * archive (and its {@code hash.txt} entry) changes when either the pack source or
 * the selected translation changes. If the config is missing the bundled
 * template from the JAR is used; a key that has no translation is left as-is and
 * reported once, which makes a typo visible instead of silently dropping the
 * advancement title.
 */
final class DatapackMessages {

    /** Message group: {@code messages.datapack.*} / {@code messages_<lang>.datapack.*}. */
    static final String GROUP = "datapack";

    /** Bundled config template inside the plugin JAR. */
    private static final String BUNDLED_TEMPLATE = "config/UI-Datapack.toml";

    /** Prefix every datapack config key carries (see the pack JSON files). */
    private static final String KEY_PREFIX = GROUP + ".";

    /**
     * A {@code "text": "..."} field of a JSON text component. Only the value is
     * replaced; formatting ({@code color}, {@code bold}, ...) is untouched.
     */
    private static final Pattern TEXT_FIELD =
            Pattern.compile("(\"text\"\\s*:\\s*\")((?:[^\"\\\\]|\\\\.)*)(\")");

    /** Flat dotted key -> text. */
    private final Map<String, String> values;

    /** Keys found in the pack but missing from the selected translation. */
    private final Set<String> missing = new LinkedHashSet<>();

    private DatapackMessages(Map<String, String> values) {
        this.values = values;
    }

    /** An empty table (no substitution) — used by tests and as a safe default. */
    static DatapackMessages empty() {
        return new DatapackMessages(Map.of());
    }

    /**
     * Builds the message table for one language.
     *
     * @param configFile {@code plugins/UltimateImprovements/configs/UI-Datapack.toml}
     *                   (may not exist yet — the bundled template is used then)
     * @param source     the JAR/folder the pack is built from (template fallback)
     * @param lang       resolved language: {@code "en"} or {@code "ru"}
     */
    static DatapackMessages load(File configFile, File source, String lang, ComponentLogger log) {
        Map<String, String> values = read(configFile, lang, log);
        if (values.isEmpty()) {
            // First start (no config yet) or a config without the message block:
            // fall back to the template shipped in the JAR so the pack is never
            // built with raw keys.
            String template = readTemplate(source);
            if (template != null) {
                values = parse(template, lang);
            }
        }
        if (values.isEmpty()) {
            log.warn("No datapack messages found in " + configFile
                    + " — the pack is built with raw config keys.");
        }
        return new DatapackMessages(values);
    }

    /** @return true when the selected translation has at least one entry */
    boolean isEmpty() {
        return values.isEmpty();
    }

    /** @return the translation of {@code key}, or {@code null} */
    String get(String key) {
        return values.get(key);
    }

    /**
     * Replaces every {@code "text"} value that is a datapack config key with its
     * translation. Non-JSON files (and binary assets such as {@code pack.png})
     * pass through untouched.
     */
    byte[] apply(String relPath, byte[] data) {
        if (data == null) return null;
        if (!relPath.endsWith(".json") && !"pack.mcmeta".equals(relPath)) return data;

        String json = new String(data, StandardCharsets.UTF_8);
        Matcher matcher = TEXT_FIELD.matcher(json);
        StringBuilder out = new StringBuilder(json.length() + 64);
        int last = 0;
        boolean changed = false;
        while (matcher.find()) {
            String key = matcher.group(2);
            String text = values.get(key);
            if (text == null) {
                if (key.startsWith(KEY_PREFIX)) missing.add(key);
                continue;
            }
            out.append(json, last, matcher.start(2));
            out.append(escapeJson(text));
            last = matcher.end(2);
            changed = true;
        }
        if (!changed) return data;
        out.append(json, last, json.length());
        return out.toString().getBytes(StandardCharsets.UTF_8);
    }

    /** Logs keys that were referenced by the pack but have no translation. */
    void logMissing(ComponentLogger log) {
        if (missing.isEmpty()) return;
        List<String> keys = new ArrayList<>(missing);
        int shown = Math.min(keys.size(), 10);
        log.warn("Datapack messages missing from configs/UI-Datapack.toml ("
                + keys.size() + "): " + String.join(", ", keys.subList(0, shown))
                + (keys.size() > shown ? ", ..." : "")
                + " — the raw key is written into the pack instead.");
    }

    // =========================
    // LOADING
    // =========================

    private static Map<String, String> read(File configFile, String lang, ComponentLogger log) {
        if (configFile == null || !configFile.isFile()) return Map.of();
        try {
            return parse(Files.readString(configFile.toPath(), StandardCharsets.UTF_8), lang);
        } catch (Exception e) {
            log.warn("Could not read datapack messages from " + configFile + " (" + e.getMessage()
                    + ") — using the bundled defaults.");
            return Map.of();
        }
    }

    /** Parses one TOML document and picks the section for {@code lang}. */
    private static Map<String, String> parse(String tomlText, String lang) {
        Toml toml = new Toml().read(tomlText);
        Toml settings = toml.getTable(com.ultimateimprovements.config.MessageLanguages.DEFAULT_SECTION);
        String fallback = settings == null ? com.ultimateimprovements.config.MessageLanguages.DEFAULT
                : com.ultimateimprovements.config.MessageLanguages.normalize(
                        settings.getString("fallback", com.ultimateimprovements.config.MessageLanguages.DEFAULT));

        for (String section : new java.util.LinkedHashSet<>(java.util.List.of(
                com.ultimateimprovements.config.MessageLanguages.section(lang),
                com.ultimateimprovements.config.MessageLanguages.section(fallback),
                com.ultimateimprovements.config.MessageLanguages.DEFAULT_SECTION))) {
            Map<String, String> values = new HashMap<>();
            flatten(tableMap(toml, section), GROUP, values);
            if (!values.isEmpty()) return Map.copyOf(values);
        }
        return Map.of();
    }

    /** @return {@code <root>.datapack} as a raw map, or an empty map */
    private static Map<String, Object> tableMap(Toml toml, String root) {
        Toml table = toml.getTable(root + "." + GROUP);
        if (table == null) return Map.of();
        @SuppressWarnings("unchecked")
        Map<String, Object> map = (Map<String, Object>) table.toMap();
        return map;
    }

    private static void flatten(Map<String, Object> table, String prefix, Map<String, String> out) {
        if (table == null) return;
        for (Map.Entry<String, Object> entry : table.entrySet()) {
            // toml4j keeps the quotes of a quoted key: "advancement.x.title"
            // arrives with the quotes included (see CommentedTomlTemplate).
            String segment = stripQuotes(entry.getKey());
            String key = prefix.isEmpty() ? segment : prefix + "." + segment;
            Object value = entry.getValue();
            if (value instanceof Map<?, ?> nested) {
                @SuppressWarnings("unchecked")
                Map<String, Object> nestedMap = (Map<String, Object>) nested;
                flatten(nestedMap, key, out);
            } else if (value != null) {
                out.put(key, value.toString());
            }
        }
    }

    private static String stripQuotes(String key) {
        if (key != null && key.length() >= 2 && key.startsWith("\"") && key.endsWith("\"")) {
            return key.substring(1, key.length() - 1);
        }
        return key;
    }

    /** @return the bundled {@code config/UI-Datapack.toml}, or {@code null} */
    private static String readTemplate(File source) {
        // 1. The pack source itself (a stripped build may ship the config too).
        String text = readTemplateFrom(source);
        if (text != null) return text;
        // 2. The plugin classpath (UI-Core is joined into this plugin).
        try (InputStream in = DatapackMessages.class.getResourceAsStream("/" + BUNDLED_TEMPLATE)) {
            if (in != null) return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (Exception ignored) {
        }
        // 3. Any plugin JAR in plugins/ (the template lives in UI-Core's JAR; on the
        //    very first start the config does not exist yet and the bootstrap runs
        //    before UI-Core has generated it).
        File[] jars = new File("plugins").listFiles((dir, name) -> name.endsWith(".jar"));
        if (jars != null) {
            for (File jar : jars) {
                text = readTemplateFrom(jar);
                if (text != null) return text;
            }
        }
        return null;
    }

    private static String readTemplateFrom(File source) {
        if (source == null) return null;
        try {
            if (source.isDirectory()) {
                File file = new File(source, BUNDLED_TEMPLATE);
                return file.isFile() ? Files.readString(file.toPath(), StandardCharsets.UTF_8) : null;
            }
            try (ZipFile zip = new ZipFile(source)) {
                ZipEntry entry = zip.getEntry(BUNDLED_TEMPLATE);
                if (entry == null) return null;
                try (InputStream in = zip.getInputStream(entry)) {
                    return new String(in.readAllBytes(), StandardCharsets.UTF_8);
                }
            }
        } catch (Exception e) {
            return null;
        }
    }

    // =========================
    // JSON HELPERS
    // =========================

    private static String escapeJson(String text) {
        StringBuilder out = new StringBuilder(text.length() + 8);
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                case '\b' -> out.append("\\b");
                case '\f' -> out.append("\\f");
                default -> {
                    if (c < 0x20) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        return out.toString();
    }
}
