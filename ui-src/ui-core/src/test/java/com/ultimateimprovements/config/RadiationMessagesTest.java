package com.ultimateimprovements.config;

import com.moandjiezana.toml.Toml;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Guards the radiation messages in {@code UI-Shared.toml}: every message used
 * by the manager, dosimeter, hazmat items and commands must exist in both
 * language sections and keep the placeholders the code replaces.
 */
@SuppressWarnings("unchecked")
class RadiationMessagesTest {

    private static final String[] KEYS = {
            "food_reduction", "dosimeter",
            "setrad_usage", "setrad_player_not_found", "setrad_value_positive",
            "setrad_invalid_number", "setrad_success",
            "radview_enabled", "radview_disabled",
            "hazmat_template", "hazmat_template_lore_1", "hazmat_template_lore_2"
    };

    private static Map<String, Object> root() throws Exception {
        try (InputStream in = RadiationMessagesTest.class.getClassLoader()
                .getResourceAsStream("config/UI-Shared.toml")) {
            assertNotNull(in, "bundled config/UI-Shared.toml missing from resources");
            return new Toml().read(new InputStreamReader(in, StandardCharsets.UTF_8)).toMap();
        }
    }

    private static Map<String, Object> radiationMessages(Map<String, Object> root, String section) {
        Object messages = root.get(section);
        assertNotNull(messages, section + " section missing");
        Object radiation = ((Map<String, Object>) messages).get("radiation");
        assertNotNull(radiation, section + ".radiation section missing");
        return (Map<String, Object>) radiation;
    }

    @Test
    @DisplayName("Bundled UI-Shared.toml has radiation messages in both languages with placeholders")
    void bundledTemplateHasRadiationMessagesInBothLanguages() throws Exception {
        Map<String, Object> root = root();
        for (String section : new String[]{"messages_ru", "messages"}) {
            Map<String, Object> messages = radiationMessages(root, section);
            for (String key : KEYS) {
                Object value = messages.get(key);
                assertNotNull(value, section + ".radiation." + key + " missing");
                assertTrue(!String.valueOf(value).isBlank(),
                        section + ".radiation." + key + " must not be blank");
            }
            assertTrue(String.valueOf(messages.get("food_reduction")).contains("%amount%"));
            String dosimeter = String.valueOf(messages.get("dosimeter"));
            assertTrue(dosimeter.contains("%dose%"));
            assertTrue(dosimeter.contains("%rate%"));
            assertTrue(dosimeter.contains("%star%"));
            String success = String.valueOf(messages.get("setrad_success"));
            assertTrue(success.contains("%player%"));
            assertTrue(success.contains("%value%"));
            assertTrue(success.contains("%roentgen%"));
            assertTrue(String.valueOf(messages.get("hazmat_template_lore_2")).contains("%percent%"));
        }
    }

    @Test
    @DisplayName("Bundled radiation level defaults stay in sync with the code defaults")
    void bundledLevelDefaultsMatchCode() throws Exception {
        Map<String, Object> root = root();
        Map<String, Object> radiation = (Map<String, Object>) root.get("radiation");
        assertNotNull(radiation, "radiation section missing");
        assertEquals(java.util.List.of(500L, 1000L, 2000L, 3000L, 4000L, 5000L, 6000L, 6400L),
                radiation.get("level_thresholds"));
        for (int level = 1; level <= 8; level++) {
            Object effects = radiation.get("level_effects_" + level);
            assertNotNull(effects, "radiation.level_effects_" + level + " missing");
            assertTrue(effects instanceof java.util.List && !((java.util.List<?>) effects).isEmpty(),
                    "radiation.level_effects_" + level + " must not be empty");
        }
        assertEquals(1.0, ((Number) radiation.get("food_reduction_multiplier")).doubleValue(), 0.0001);
        assertTrue(!radiation.containsKey("food_reduction"),
                "obsolete radiation.food_reduction must not remain in the template");
        assertEquals(40L, radiation.get("effect_duration_ticks"));
        assertEquals(20L, radiation.get("tick_interval_ticks"));
        assertEquals(10L, radiation.get("effects_interval_ticks"));
        assertEquals(10L, radiation.get("dosimeter_interval_ticks"));
        assertEquals(20L, radiation.get("sneak_check_interval_ticks"));
        assertEquals(20L, radiation.get("water_check_interval_ticks"));
        assertEquals(200L, radiation.get("sneak_window_ticks"));
        assertEquals(2.0, ((Number) radiation.get("sneak_decay_multiplier")).doubleValue(), 0.0001);
        assertEquals(2.0, ((Number) radiation.get("water_decay_multiplier")).doubleValue(), 0.0001);
        assertEquals(3.0, ((Number) radiation.get("water_full_decay_multiplier")).doubleValue(), 0.0001);
    }

    @Test
    @DisplayName("Bundled hazmat defaults: 20-tick scan and 24% per piece, no full-suit bonus")
    void bundledHazmatDefaults() throws Exception {
        Map<String, Object> root = root();
        Map<String, Object> hazmat = (Map<String, Object>) root.get("hazmat");
        assertNotNull(hazmat, "hazmat section missing");
        assertEquals(true, hazmat.get("enabled"));
        assertEquals(20L, hazmat.get("scan_interval_ticks"));
        assertEquals(0.24, ((Number) hazmat.get("protection_per_piece")).doubleValue(), 0.0001);
        assertTrue(!hazmat.containsKey("full_suit_bonus"), "full_suit_bonus must be removed");
    }
}
