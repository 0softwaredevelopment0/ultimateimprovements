package com.ultimateimprovements.server;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OverloadMeterTest {

    @BeforeEach
    void resetBefore() {
        OverloadMeter.resetWindow();
        OverloadMeter.setMetricForTests("average");
    }

    @AfterEach
    void resetAfter() {
        OverloadMeter.resetWindow();
        OverloadMeter.setMetricForTests("average");
    }

    @Test
    @DisplayName("Average and peak are computed over the recorded gaps")
    void averageAndPeak() {
        OverloadMeter.recordGapMs(10.0);
        OverloadMeter.recordGapMs(20.0);
        OverloadMeter.recordGapMs(30.0);

        assertEquals(3, OverloadMeter.sampleCount());
        assertEquals(20.0, OverloadMeter.averageMspt(), 1e-9);
        assertEquals(30.0, OverloadMeter.peakMspt(), 1e-9);
        assertEquals(30.0, OverloadMeter.lastGapMs(), 1e-9);
        assertEquals(20.0, OverloadMeter.currentMspt(), 1e-9);
    }

    @Test
    @DisplayName("Window keeps only the last WINDOW_TICKS samples")
    void ringBufferWraps() {
        for (int i = 0; i < OverloadMeter.WINDOW_TICKS; i++) {
            OverloadMeter.recordGapMs(10.0);
        }
        OverloadMeter.recordGapMs(110.0);

        assertEquals(OverloadMeter.WINDOW_TICKS, OverloadMeter.sampleCount());
        // 99 * 10 + 110 over 100 samples = 11.0
        assertEquals(11.0, OverloadMeter.averageMspt(), 1e-9);
        assertEquals(110.0, OverloadMeter.peakMspt(), 1e-9);
    }

    @Test
    @DisplayName("Raw metric reports the last tick gap instead of the average")
    void rawMetric() {
        OverloadMeter.recordGapMs(10.0);
        OverloadMeter.recordGapMs(90.0);
        OverloadMeter.setMetricForTests("raw");

        assertEquals(90.0, OverloadMeter.currentMspt(), 1e-9);
        assertEquals(50.0, OverloadMeter.averageMspt(), 1e-9);
    }

    @Test
    @DisplayName("Empty meter reports zero and ignores negative / NaN gaps")
    void emptyAndInvalid() {
        assertEquals(0.0, OverloadMeter.currentMspt(), 1e-9);
        OverloadMeter.recordGapMs(-5.0);
        OverloadMeter.recordGapMs(Double.NaN);
        assertEquals(0, OverloadMeter.sampleCount());
    }

    @Test
    @DisplayName("Reset clears the window and the last gap")
    void resetClears() {
        OverloadMeter.recordGapMs(40.0);
        OverloadMeter.resetWindow();
        assertEquals(0, OverloadMeter.sampleCount());
        assertEquals(0.0, OverloadMeter.currentMspt(), 1e-9);
        assertTrue(OverloadMeter.peakMspt() == 0.0);
    }
}
