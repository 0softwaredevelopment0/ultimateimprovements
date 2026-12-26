package com.ultimateimprovements.server;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HysteresisAlertTest {

    @Test
    @DisplayName("Fires only on the rising edge")
    void risingEdgeOnly() {
        HysteresisAlert alert = new HysteresisAlert();
        assertFalse(alert.update(false, true, 0L, 10L));
        assertTrue(alert.update(true, false, 100L, 10L));
        assertFalse(alert.update(true, false, 200L, 10L));
        assertTrue(alert.isActive());
    }

    @Test
    @DisplayName("Oscillation inside the hysteresis band neither clears nor re-fires")
    void hysteresisBandPreventsFlapping() {
        HysteresisAlert alert = new HysteresisAlert();
        assertTrue(alert.update(true, false, 0L, 10L));

        // Between clear threshold and alert threshold: stays active, no new event.
        for (long t = 1; t < 50; t++) {
            assertFalse(alert.update(false, false, t, 10L));
            assertTrue(alert.isActive());
        }
        // Brief calm below the clear threshold is not enough.
        assertFalse(alert.update(false, true, 100L, 10L));
        assertFalse(alert.update(false, true, 105L, 10L));
        assertTrue(alert.isActive());
        assertFalse(alert.update(true, false, 106L, 10L)); // still active -> no re-fire
        // Calm interrupted before recovery ends restarts the calm timer.
        assertFalse(alert.update(false, true, 200L, 10L));
        assertFalse(alert.update(true, false, 205L, 10L));
        assertFalse(alert.update(false, true, 300L, 10L));
        assertFalse(alert.update(false, true, 309L, 10L));
        assertTrue(alert.isActive());
        assertFalse(alert.update(false, true, 310L, 10L));
        assertFalse(alert.isActive());
        // Fully cleared: crossing the threshold fires again.
        assertTrue(alert.update(true, false, 400L, 10L));
    }

    @Test
    @DisplayName("Zero recovery clears on the first below-clear sample")
    void zeroRecovery() {
        HysteresisAlert alert = new HysteresisAlert();
        assertTrue(alert.update(true, false, 0L, 0L));
        assertFalse(alert.update(false, true, 1L, 0L));
        assertFalse(alert.isActive());
        assertTrue(alert.update(true, false, 2L, 0L));
    }

    @Test
    @DisplayName("reset clears the active state")
    void resetClears() {
        HysteresisAlert alert = new HysteresisAlert();
        assertTrue(alert.update(true, false, 0L, 10L));
        alert.reset();
        assertFalse(alert.isActive());
        assertTrue(alert.update(true, false, 1L, 10L));
    }
}
