package com.ultimateimprovements.config;

import com.moandjiezana.toml.Toml;
import com.ultimateimprovements.util.MessageUtil;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Guards the countdown messages for timed access lists: whitelist removals,
 * blacklist additions and the OP-list warnings (OP-whitelist removal, OP-blacklist
 * addition). Every text must exist in both language sections so the
 * config-repair step can fill it on existing installations.
 */
class TimedAccessWarningsMessagesTest {

    private static YamlConfiguration loadBundledTemplate() throws Exception {
        try (InputStream in = TimedAccessWarningsMessagesTest.class.getClassLoader()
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
    @DisplayName("Removal and addition countdown texts exist in BOTH languages")
    void countdownTextsExistInBothLanguages() throws Exception {
        YamlConfiguration cfg = loadBundledTemplate();
        for (String path : List.of(
                "messages.punishment.timed.removal_warning",
                "messages.punishment.timed.addition_warning",
                "messages.punishment.timed.op_whitelist_removal_warning",
                "messages.punishment.timed.op_blacklist_addition_warning",
                "messages_en.punishment.timed.removal_warning",
                "messages_en.punishment.timed.addition_warning",
                "messages_en.punishment.timed.op_whitelist_removal_warning",
                "messages_en.punishment.timed.op_blacklist_addition_warning")) {
            List<String> lines = cfg.getStringList(path);
            assertFalse(lines.isEmpty(), path + " missing");
            String text = String.join("\n", lines);
            assertTrue(text.contains("%list%"), path + " must contain %list%");
            assertTrue(text.contains("%time%"), path + " must contain %time%");
            assertTrue(text.contains("%unit%"), path + " must contain %unit%");
            assertNotNull(MessageUtil.parse(text), path + " must render");
        }
    }
}
