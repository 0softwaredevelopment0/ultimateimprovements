package com.ultimateimprovements.mechanics.features.creativetablog;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * {@code features.creative_tab_log.max_diff_chars} must stay inside the range
 * a single chat message can carry, whatever the config file says.
 */
class CreativeTabLogConfigTest {

    @Test
    @DisplayName("max_diff_chars keeps valid values untouched")
    void keepsValidValues() {
        assertEquals(16_000, CreativeTabLogManager.clampDiffChars(16_000));
        assertEquals(CreativeTabLogManager.MIN_DIFF_CHARS,
                CreativeTabLogManager.clampDiffChars(CreativeTabLogManager.MIN_DIFF_CHARS));
        assertEquals(CreativeTabLogManager.MAX_DIFF_CHARS_LIMIT,
                CreativeTabLogManager.clampDiffChars(CreativeTabLogManager.MAX_DIFF_CHARS_LIMIT));
    }

    @Test
    @DisplayName("max_diff_chars clamps zero, negatives and oversized values")
    void clampsOutOfRangeValues() {
        assertEquals(CreativeTabLogManager.MIN_DIFF_CHARS, CreativeTabLogManager.clampDiffChars(0));
        assertEquals(CreativeTabLogManager.MIN_DIFF_CHARS, CreativeTabLogManager.clampDiffChars(-5));
        assertEquals(CreativeTabLogManager.MAX_DIFF_CHARS_LIMIT,
                CreativeTabLogManager.clampDiffChars(Integer.MAX_VALUE));
    }
}
