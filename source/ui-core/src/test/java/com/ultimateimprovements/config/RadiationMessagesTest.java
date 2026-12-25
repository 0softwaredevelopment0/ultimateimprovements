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
            "usage", "unknown_sub", "player_not_found", "no_players_online",
            "invalid_number", "amount_out_of_range", "target_out_of_range", "invalid_toggle",
            "show_usage", "add_usage", "set_usage", "remove_usage", "reset_usage", "check_usage",
            "show_enabled", "show_disabled", "show_enabled_all", "show_disabled_all",
            "add_success", "add_success_all", "set_success", "set_success_all",
            "remove_success", "remove_success_all", "reset_success", "reset_success_all",
            "check", "check_line", "check_all_header",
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
            assertTrue(dosimeter.contains("%unit%"));
            assertTrue(dosimeter.contains("%star%"));
            String success = String.valueOf(messages.get("set_success"));
            assertTrue(success.contains("%player%"));
            assertTrue(success.contains("%value%"));
            assertTrue(success.contains("%roentgen%"));
            String addSuccess = String.valueOf(messages.get("add_success"));
            assertTrue(addSuccess.contains("%amount%"));
            assertTrue(addSuccess.contains("%player%"));
            String checkLine = String.valueOf(messages.get("check_line"));
            assertTrue(checkLine.contains("%player%"));
            assertTrue(checkLine.contains("%value%"));
            assertTrue(checkLine.contains("%roentgen%"));
            assertTrue(String.valueOf(messages.get("amount_out_of_range")).contains("%min%"));
            assertTrue(String.valueOf(messages.get("amount_out_of_range")).contains("%max%"));
            String targetOutOfRange = String.valueOf(messages.get("target_out_of_range"));
            assertTrue(targetOutOfRange.contains("%value%"));
            assertTrue(targetOutOfRange.contains("%player%"));
            assertTrue(targetOutOfRange.contains("%max%"));
            assertTrue(String.valueOf(messages.get("hazmat_template_lore_2")).contains("%percent%"));
        }
    }

    @Test
    @DisplayName("Bundled radiation level defaults stay in sync with the code defaults")
    void bundledLevelDefaultsMatchCode() throws Exception {
        Map<String, Object> root = root();
        Map<String, Object> radiation = (Map<String, Object>) root.get("radiation");
        assertNotNull(radiation, "radiation section missing");
        assertEquals(java.util.List.of(500L, 1000L, 2000L, 3000L, 4000L, 5000L, 6000L, 7000L),
                radiation.get("level_thresholds"));
        java.util.List<java.util.List<String>> expectedEffects = java.util.List.of(
                java.util.List.of("hunger:0"),
                java.util.List.of("hunger:1", "slowness:0"),
                java.util.List.of("hunger:2", "slowness:1", "weakness:0"),
                java.util.List.of("hunger:3", "slowness:2", "weakness:1", "mining_fatigue:0"),
                java.util.List.of("hunger:4", "slowness:3", "weakness:2", "mining_fatigue:1", "nausea:0"),
                java.util.List.of("hunger:5", "slowness:4", "weakness:3", "mining_fatigue:2", "nausea:1", "poison:0"),
                java.util.List.of("hunger:6", "slowness:5", "weakness:4", "mining_fatigue:3", "nausea:2", "poison:1", "wither:0"),
                java.util.List.of("hunger:7", "slowness:6", "weakness:5", "mining_fatigue:4", "nausea:3", "poison:2", "wither:1", "instant_damage:0"));
        for (int level = 1; level <= 8; level++) {
            Object effects = radiation.get("level_effects_" + level);
            assertNotNull(effects, "radiation.level_effects_" + level + " missing");
            assertEquals(expectedEffects.get(level - 1), effects,
                    "radiation.level_effects_" + level + " does not match the reworked defaults");
        }
        assertEquals("natural_decay * rad / 1000", radiation.get("natural_decay_formula"));
        assertEquals(1L, radiation.get("natural_decay"));
        assertEquals(1.0, ((Number) radiation.get("food_reduction_multiplier")).doubleValue(), 0.0001);
        assertEquals(10000.0, ((Number) radiation.get("soft_limit")).doubleValue(), 0.0001);
        assertEquals(20000.0, ((Number) radiation.get("hard_limit")).doubleValue(), 0.0001);
        assertTrue(!radiation.containsKey("food_reduction"),
                "obsolete radiation.food_reduction must not remain in the template");
        assertEquals(21L, radiation.get("effect_duration_ticks"));
        assertEquals(20L, radiation.get("tick_interval_ticks"));
        assertEquals(20L, radiation.get("effects_interval_ticks"));
        assertEquals(20L, radiation.get("dosimeter_interval_ticks"));
        assertEquals("seconds", radiation.get("dosimeter_mode"));
        assertEquals(2L, radiation.get("dosimeter_dose_decimals"));
        assertEquals(2L, radiation.get("dosimeter_rate_decimals"));
        assertEquals(20L, radiation.get("sneak_check_interval_ticks"));
        assertEquals(20L, radiation.get("water_check_interval_ticks"));
        assertEquals(200L, radiation.get("sneak_window_ticks"));
        assertEquals(2.0, ((Number) radiation.get("sneak_decay_multiplier")).doubleValue(), 0.0001);
        assertEquals(2.0, ((Number) radiation.get("water_decay_multiplier")).doubleValue(), 0.0001);
        assertEquals(3.0, ((Number) radiation.get("water_full_decay_multiplier")).doubleValue(), 0.0001);
        Map<String, Object> command = (Map<String, Object>) radiation.get("command");
        assertNotNull(command, "radiation.command section missing");
        assertEquals(0.0, ((Number) command.get("min_amount")).doubleValue(), 0.0001);
        assertEquals(-1.0, ((Number) command.get("max_amount")).doubleValue(), 0.0001);
        assertEquals(2L, command.get("display_decimals"));
        assertEquals(100.0, ((Number) command.get("units_per_roentgen")).doubleValue(), 0.0001);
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
