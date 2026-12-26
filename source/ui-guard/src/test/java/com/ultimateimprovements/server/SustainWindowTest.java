package com.ultimateimprovements.server;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SustainWindowTest {

    @Test
    @DisplayName("False condition never fires and resets the tracked duration")
    void falseNeverFires() {
        SustainWindow window = new SustainWindow();
        assertFalse(window.check(false, 0L, 1_000L));
        assertFalse(window.check(true, 1_000L, 1_000L));   // starts tracking
        assertFalse(window.check(true, 1_500L, 1_000L));   // only 500 ns held
        assertFalse(window.check(false, 1_600L, 1_000L));  // resets
        assertFalse(window.check(true, 1_700L, 1_000L));   // restarts tracking
        assertFalse(window.check(true, 2_600L, 1_000L));
        assertTrue(window.check(true, 2_700L, 1_000L));    // 1000 ns since restart
    }

    @Test
    @DisplayName("Zero requirement fires immediately when the condition holds")
    void zeroRequirement() {
        SustainWindow window = new SustainWindow();
        assertFalse(window.check(false, 0L, 0L));
        assertTrue(window.check(true, 0L, 0L));
    }

    @Test
    @DisplayName("heldNanos reports the continuous duration and reset clears it")
    void heldAndReset() {
        SustainWindow window = new SustainWindow();
        window.check(true, 100L, 50L);
        assertEquals(100L, window.heldNanos(200L));
        window.reset();
        assertEquals(0L, window.heldNanos(200L));
        assertFalse(window.check(true, 300L, 50L));
    }
}
