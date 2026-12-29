package com.ultimateimprovements.config;

import com.moandjiezana.toml.Toml;
import com.ultimateimprovements.util.MessageUtil;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Guards the configurable {@code /ui reload} texts
 * ({@code messages.reload.*} and {@code messages_ru.reload.*}).
 * <p>
 * Regression: the reload subcommand and coordinator used to hard-code every
 * message without the UI prefix.
 */
class ReloadMessagesTest {

    private static final String[] KEYS = {
            "in_progress",
            "reloading_all",
            "reloading_core",
            "reloading_addon",
            "addon_reloaded",
            "addon_disabled",
            "unknown_addon",
            "error_failed_start",
            "error_core_failed_start",
            "error_addon_failed",
            "addon_unloaded_hint",
            "complete",
            "summary",
            "failed_part",
            "save_part",
            "core_reloaded",
            "core_time",
            "error_failed",
            "partial_state"
    };

    private static YamlConfiguration loadBundledTemplate() throws Exception {
        try (InputStream in = ReloadMessagesTest.class.getClassLoader()
                .getResourceAsStream("config/UI-Core.toml")) {
            assertNotNull(in, "bundled config/UI-Core.toml missing from resources");
            Map<String, Object> root = new Toml()
                    .read(new InputStreamReader(in, StandardCharsets.UTF_8)).toMap();
            YamlConfiguration view = new YamlConfiguration();
            flattenInto(root, "", view);
            return view;
        }
    }

    private static void flattenInto(Map<String, Object> map, String prefix, YamlConfiguration target) {
        for (Map.Entry<String, Object> e : map.entrySet()) {
            String path = prefix.isEmpty() ? e.getKey() : prefix + "." + e.getKey();
            Object value = e.getValue();
            if (value instanceof Map<?, ?> nested) {
                @SuppressWarnings("unchecked")
                Map<String, Object> nestedMap = (Map<String, Object>) nested;
                flattenInto(nestedMap, path, target);
            } else {
                target.set(path, value);
            }
        }
    }

    @Test
    @DisplayName("Reload texts exist in BOTH language sections, are not blank and render")
    void reloadTextsExistInBothLanguages() throws Exception {
        YamlConfiguration cfg = loadBundledTemplate();
        for (String section : new String[]{"messages.reload", "messages_ru.reload"}) {
            for (String key : KEYS) {
                String path = section + "." + key;
                String value = cfg.getString(path, null);
                assertNotNull(value, path + " missing");
                assertFalse(value.isBlank(), path + " must not be blank");
                assertNotNull(MessageUtil.parse(value), path + " must render");
            }
        }
    }
}
