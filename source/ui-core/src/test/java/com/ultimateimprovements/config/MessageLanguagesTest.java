package com.ultimateimprovements.config;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Guards the generic language → config-section mapping: English is the
 * unsuffixed default, every other language (including hand-added codes such as
 * {@code cn}) gets a {@code messages_<code>} section, and the configured
 * fallback is consulted in order.
 */
class MessageLanguagesTest {

    @Test
    @DisplayName("English uses the plain section, other languages use messages_<code>")
    void mapsLanguagesToSections() {
        assertEquals("messages", MessageLanguages.section("en"));
        assertEquals("messages", MessageLanguages.section("EN"));
        assertEquals("messages_ru", MessageLanguages.section("ru"));
        assertEquals("messages_cn", MessageLanguages.section("cn"));
        assertEquals("messages_pt-br", MessageLanguages.section("pt-br"));
    }

    @Test
    @DisplayName("Invalid or blank codes fall back to English")
    void normalizesInvalidCodes() {
        assertEquals("en", MessageLanguages.normalize(null));
        assertEquals("en", MessageLanguages.normalize("  "));
        assertEquals("en", MessageLanguages.normalize("../bad"));
        assertTrue(MessageLanguages.isValid("cn"));
        assertTrue(MessageLanguages.isValid("pt-br"));
        assertFalse(MessageLanguages.isValid("../bad"));
        assertFalse(MessageLanguages.isValid(""));
    }

    @Test
    @DisplayName("Lookup tries active language, configured fallback, then English")
    void buildsLookupOrder() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("messages.lang", "cn");
        config.set("messages.fallback", "ru");
        assertEquals(List.of("messages_cn", "messages_ru", "messages"),
                MessageLanguages.sections(config));
    }

    @Test
    @DisplayName("Fallback defaults to English and duplicates are removed")
    void defaultFallbackIsEnglish() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("messages.lang", "ru");
        assertEquals("en", MessageLanguages.fallback(config));
        assertEquals(List.of("messages_ru", "messages"), MessageLanguages.sections(config));
    }
}
