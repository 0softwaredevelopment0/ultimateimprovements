package com.ultimateimprovements.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DurationUtilTest {

    @Test
    @DisplayName("single tokens in every supported unit")
    void singleTokens() {
        assertEquals(30_000L, DurationUtil.parseMillis("30s"));
        assertEquals(5L * 60_000L, DurationUtil.parseMillis("5m"));
        assertEquals(2L * 3_600_000L, DurationUtil.parseMillis("2h"));
        assertEquals(7L * 86_400_000L, DurationUtil.parseMillis("7d"));
        assertEquals(60_000L, DurationUtil.parseMillis("1m"));
    }

    @Test
    @DisplayName("case, surrounding spaces and combined tokens")
    void lenientForms() {
        assertEquals(90_000L, DurationUtil.parseMillis(" 90S "));
        assertEquals(5L * 60_000L, DurationUtil.parseMillis("5M"));
        assertEquals(90_000L, DurationUtil.parseMillis("1m 30s"));
        assertEquals(5_400_000L, DurationUtil.parseMillis("1h30m"));
        assertEquals(3_600_000L + 5L * 60_000L, DurationUtil.parseMillis("1h 5m"));
    }

    @Test
    @DisplayName("invalid values yield -1")
    void invalidValues() {
        assertEquals(-1L, DurationUtil.parseMillis(null));
        assertEquals(-1L, DurationUtil.parseMillis(""));
        assertEquals(-1L, DurationUtil.parseMillis("   "));
        assertEquals(-1L, DurationUtil.parseMillis("5"));
        assertEquals(-1L, DurationUtil.parseMillis("m5"));
        assertEquals(-1L, DurationUtil.parseMillis("0s"));
        assertEquals(-1L, DurationUtil.parseMillis("0m"));
        assertEquals(-1L, DurationUtil.parseMillis("-5m"));
        assertEquals(-1L, DurationUtil.parseMillis("5x"));
        assertEquals(-1L, DurationUtil.parseMillis("5x10m"));
        assertEquals(-1L, DurationUtil.parseMillis("5m10"));
        assertEquals(-1L, DurationUtil.parseMillis("abc"));
        assertEquals(-1L, DurationUtil.parseMillis("99999999999999999999d"));
    }

    @Test
    @DisplayName("zero is only valid when explicitly allowed")
    void zeroHandling() {
        assertEquals(0L, DurationUtil.parseMillisAllowZero("0"));
        assertEquals(0L, DurationUtil.parseMillisAllowZero("0s"));
        assertEquals(0L, DurationUtil.parseMillisAllowZero("0m"));
        assertEquals(0L, DurationUtil.parseMillisAllowZero("0H"));
        assertEquals(0L, DurationUtil.parseMillisAllowZero(" 0d "));
        assertEquals(1_800_000L, DurationUtil.parseMillisAllowZero("0h30m"));
        assertEquals(-1L, DurationUtil.parseMillisAllowZero(""));
        assertEquals(-1L, DurationUtil.parseMillisAllowZero("0x"));
        assertEquals(-1L, DurationUtil.parseMillisAllowZero("-0s"));
        assertEquals(-1L, DurationUtil.parseMillis("0"));
        assertEquals(-1L, DurationUtil.parseMillis("0s"));
    }

    @Test
    @DisplayName("format renders a compact human value")
    void format() {
        assertEquals("0s", DurationUtil.format(0L));
        assertEquals("0s", DurationUtil.format(-1L));
        assertEquals("30s", DurationUtil.format(30_000L));
        assertEquals("5m", DurationUtil.format(5L * 60_000L));
        assertEquals("1h 30m", DurationUtil.format(5_400_000L));
        assertEquals("1d 2h 3m 4s", DurationUtil.format(
                86_400_000L + 2L * 3_600_000L + 3L * 60_000L + 4_000L));
    }

    @Test
    @DisplayName("cooldown formatting keeps sub-second precision")
    void formatCooldown() {
        assertEquals("0s", DurationUtil.formatCooldown(0L));
        assertEquals("1s", DurationUtil.formatCooldown(1000L));
        assertEquals("0.4s", DurationUtil.formatCooldown(420L));
        assertEquals("1.5s", DurationUtil.formatCooldown(1500L));
        assertEquals("9.9s", DurationUtil.formatCooldown(9_900L));
        assertEquals("10s", DurationUtil.formatCooldown(10_000L));
        assertEquals("2m 5s", DurationUtil.formatCooldown(125_000L));
    }
}
