package com.ultimateimprovements.energy.generation.reactor;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReactorVentTest {

    private static final double DELTA = 1e-9;

    private static final ReactorVent.Tuning DEFAULTS =
            new ReactorVent.Tuning(0.55, 0.25, 0.30, 0.30, 0.15, 0.85, 0.50, 1.00);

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
        ReactorVent.Weights cold = ReactorVent.weights(0.0, DEFAULTS);
        assertEquals(1.0, cold.total(), DELTA);
        assertEquals(0.0, cold.signal(), DELTA);
        assertEquals(0.0, cold.large(), DELTA);

        ReactorVent.Weights hot = ReactorVent.weights(1.0, DEFAULTS);
        assertEquals(1.0, hot.total(), DELTA);
        assertTrue(hot.signal() > 0.0, "signal smoke must appear at high pressure");
        assertTrue(hot.large() > 0.0, "large smoke must appear at high pressure");
        assertTrue(hot.signal() > cold.signal(), "signal smoke must grow with pressure");
        assertTrue(hot.large() > cold.large(), "large smoke must grow with pressure");
    }

    @Test
    void customSignalThresholdsDelayTheSignalLayer() {
        ReactorVent.Weights late = ReactorVent.weights(0.5,
                new ReactorVent.Tuning(1.0, 1.0, 1.0, 1.0, 0.80, 1.00, 0.50, 1.00));
        assertEquals(0.0, late.signal(), DELTA);
        assertEquals(0.0, late.large(), DELTA);

        ReactorVent.Weights early = ReactorVent.weights(0.5,
                new ReactorVent.Tuning(1.0, 1.0, 1.0, 1.0, 0.00, 0.50, 0.50, 1.00));
        assertTrue(early.signal() > 0.2, "signal layer must start at the custom threshold");
    }

    @Test
    void zeroWeightsFallBackToWhiteSmoke() {
        ReactorVent.Weights none = ReactorVent.weights(0.5,
                new ReactorVent.Tuning(0.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 1.0));
        assertEquals(1.0, none.white(), DELTA);
        assertEquals(0.0, none.total() - none.white(), DELTA);
    }
}
