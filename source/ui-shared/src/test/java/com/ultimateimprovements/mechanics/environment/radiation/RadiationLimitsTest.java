package com.ultimateimprovements.mechanics.environment.radiation;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RadiationLimitsTest {

    @Test
    @DisplayName("Soft limit multiplier is 1 up to the limit and falls linearly to 0 at 2x")
    void softLimitMultiplierCurve() {
        assertEquals(1.0, RadiationLimits.softLimitMultiplier(0.0, 10000.0), 0.0001);
        assertEquals(1.0, RadiationLimits.softLimitMultiplier(10000.0, 10000.0), 0.0001);
        assertEquals(0.5, RadiationLimits.softLimitMultiplier(15000.0, 10000.0), 0.0001);
        assertEquals(0.25, RadiationLimits.softLimitMultiplier(17500.0, 10000.0), 0.0001);
        assertEquals(0.0, RadiationLimits.softLimitMultiplier(20000.0, 10000.0), 0.0001);
        assertEquals(0.0, RadiationLimits.softLimitMultiplier(25000.0, 10000.0), 0.0001);
    }

    @Test
    @DisplayName("applySoftLimit scales the incoming amount from the current radiation")
    void applySoftLimitScalesIncoming() {
        assertEquals(100.0, RadiationLimits.applySoftLimit(10000.0, 100.0, 10000.0), 0.0001);
        assertEquals(50.0, RadiationLimits.applySoftLimit(15000.0, 100.0, 10000.0), 0.0001);
        assertEquals(25.0, RadiationLimits.applySoftLimit(17500.0, 100.0, 10000.0), 0.0001);
        assertEquals(0.0, RadiationLimits.applySoftLimit(20000.0, 100.0, 10000.0), 0.0001);
        assertEquals(0.0, RadiationLimits.applySoftLimit(15000.0, 0.0, 10000.0), 0.0001);
    }

    @Test
    @DisplayName("Non-positive or non-finite soft limits disable the soft reduction")
    void invalidSoftLimitDisablesReduction() {
        assertEquals(1.0, RadiationLimits.softLimitMultiplier(15000.0, 0.0), 0.0001);
        assertEquals(1.0, RadiationLimits.softLimitMultiplier(15000.0, -5.0), 0.0001);
        assertEquals(1.0, RadiationLimits.softLimitMultiplier(15000.0, Double.NaN), 0.0001);
    }

    @Test
    @DisplayName("Hard limit clamps stored radiation to [0, hard]")
    void hardLimitClamp() {
        assertEquals(0.0, RadiationLimits.clamp(-10.0, 20000.0), 0.0001);
        assertEquals(15000.0, RadiationLimits.clamp(15000.0, 20000.0), 0.0001);
        assertEquals(20000.0, RadiationLimits.clamp(25000.0, 20000.0), 0.0001);
        assertEquals(20000.0, RadiationLimits.clamp(20000.0, 20000.0), 0.0001);
    }

    @Test
    @DisplayName("exceedsHardLimit only flags targets strictly above a positive hard limit")
    void exceedsHardLimitCheck() {
        assertFalse(RadiationLimits.exceedsHardLimit(20000.0, 20000.0));
        assertTrue(RadiationLimits.exceedsHardLimit(20000.01, 20000.0));
        assertFalse(RadiationLimits.exceedsHardLimit(999999.0, 0.0));
        assertFalse(RadiationLimits.exceedsHardLimit(999999.0, Double.NaN));
    }
}
