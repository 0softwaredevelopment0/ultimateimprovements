package com.ultimateimprovements.util;

/**
 * Localized messages for the multi-block structures system (structure assembly,
 * NBT matching diagnostics, reactor/lightning rod flow).
 * <p>
 * All strings live in the composite config under {@code messages_ru.structures.*} (RU tab) and
 * {@code messages.structures.*} (EN/default tab). The active section is chosen by
 * {@code messages.lang} ("en" or "ru") via {@link MessageUtil#raw(String, String)}.
 * <p>
 * Every method takes a hardcoded fallback so the code keeps working even when
 * the config section is missing entirely (fresh installs before config repair).
 */
public final class StructuresMessages {

    private StructuresMessages() {}

    /**
     * Raw message for a {@code structures.*} key (MiniMessage format, not parsed).
     *
     * @param key  key WITHOUT the {@code structures.} prefix, e.g. {@code fix_place}
     * @param def  fallback when the key is missing in both language sections
     */
    public static String get(String key, String def) {
        return MessageUtil.raw("structures." + key, def);
    }

    /**
     * Pre-rename display-name keys, still present in configs written by older
     * releases. Read as a fallback so an upgraded server keeps its translated
     * names instead of showing the raw template id.
     */
    private static final java.util.Map<String, String> LEGACY_NAME_KEYS = java.util.Map.of(
            "dark_fusion_reactor", "darkfusionreactor",
            "lightning_structure", "lightning",
            "nuclear_reactor", "nuclearreactor");

    /**
     * Localized display name of a structure template (e.g. {@code dark_fusion_reactor}
     * → "Реактор тёмного синтеза" / "Dark Fusion Reactor"). Falls back to the raw
     * template name when {@code structures.names.<name>} is not configured.
     */
    public static String structureName(String templateName) {
        String name = get("names." + templateName, null);
        if (name != null) return name;
        String legacyKey = LEGACY_NAME_KEYS.get(templateName);
        if (legacyKey != null) {
            name = get("names." + legacyKey, null);
            if (name != null) return name;
        }
        return templateName;
    }
}
