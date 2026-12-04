package com.ultimateimprovements.energy.generation.reactor;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReactorVentTest {

    private static final double DELTA = 1e-9;

    @Test
    void intensityIsClampedToTheConfiguredRange() {
        assertEquals(0.0, ReactorVent.intensity(0.4, 0.5, 20.0), DELTA);
        assertEquals(1.0, ReactorVent.intensity(25.0, 0.5, 20.0), DELTA);
    }

    @Test
    void nominalWorkingPressureIsAboutHalfStrength() {
        double t = ReactorVent.intensity(10.01, 0.5, 20.0);
        assertEquals(0.4877, t, 0.001);
    }

    @Test
    void intensityIsMonotonic() {
        double previous = 0.0;
        for (double pressure = 0.5; pressure <= 20.0; pressure += 0.25) {
            double current = ReactorVent.intensity(pressure, 0.5, 20.0);
            assertTrue(current >= previous, "intensity must not decrease with pressure");
            previous = current;
        }
    }

    @Test
    void invalidRangeDoesNotThrowOrDivideByZero() {
        assertEquals(0.0, ReactorVent.intensity(10.0, 20.0, 20.0), DELTA);
        assertEquals(1.0, ReactorVent.intensity(20.0, 20.0, 20.0), DELTA);
    }

    @Test
    void particleWeightsAreNormalizedAndPressureDependent() {
        ReactorVent.Weights cold = ReactorVent.weights(0.0);
        assertEquals(1.0, cold.total(), DELTA);
        assertEquals(0.0, cold.signal(), DELTA);
        assertEquals(0.0, cold.large(), DELTA);

        ReactorVent.Weights hot = ReactorVent.weights(1.0);
        assertEquals(1.0, hot.total(), DELTA);
        assertTrue(hot.signal() > 0.0, "signal smoke must appear at high pressure");
        assertTrue(hot.large() > 0.0, "large smoke must appear at high pressure");
        assertTrue(hot.signal() > cold.signal(), "signal smoke must grow with pressure");
        assertTrue(hot.large() > cold.large(), "large smoke must grow with pressure");
    }
}
