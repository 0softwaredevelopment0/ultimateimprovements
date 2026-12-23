package com.ultimateimprovements.mechanics.features.world;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Time parsing/formatting used by the {@code /ui cmdblock} timer flags. */
class CmdBlockSupportTest {

    @Test
    void parsesEverySupportedSuffix() {
        assertEquals(30_000L, CmdBlockSupport.parseDuration("30s"));
        assertEquals(5L * 60_000L, CmdBlockSupport.parseDuration("5m"));
        assertEquals(2L * 3_600_000L, CmdBlockSupport.parseDuration("2h"));
        assertEquals(7L * 86_400_000L, CmdBlockSupport.parseDuration("7d"));
        assertEquals(90_000L, CmdBlockSupport.parseDuration(" 90S "));
    }

    @Test
    void rejectsMalformedOrNonPositiveValues() {
        assertEquals(-1L, CmdBlockSupport.parseDuration("5"));
        assertEquals(-1L, CmdBlockSupport.parseDuration("abc"));
        assertEquals(-1L, CmdBlockSupport.parseDuration("0s"));
        assertEquals(-1L, CmdBlockSupport.parseDuration("-5m"));
        assertEquals(-1L, CmdBlockSupport.parseDuration("5x"));
        assertEquals(-1L, CmdBlockSupport.parseDuration(""));
        assertEquals(-1L, CmdBlockSupport.parseDuration(null));
    }

    @Test
    void formatsDurationsWithLargestUnits() {
        assertEquals("30s", CmdBlockSupport.formatDuration(30_000L));
        assertEquals("1m 30s", CmdBlockSupport.formatDuration(90_000L));
        assertEquals("2h", CmdBlockSupport.formatDuration(2L * 3_600_000L));
        assertEquals("1d 2h 3m 4s", CmdBlockSupport.formatDuration(
                86_400_000L + 2L * 3_600_000L + 3L * 60_000L + 4_000L));
        assertEquals("0s", CmdBlockSupport.formatDuration(0L));
    }
}
