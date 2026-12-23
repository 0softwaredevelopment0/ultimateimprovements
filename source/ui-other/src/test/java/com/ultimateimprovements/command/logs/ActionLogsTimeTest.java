package com.ultimateimprovements.command.logs;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ActionLogsTimeTest {

    @Test
    void parsesSupportedSuffixes() {
        assertEquals(5_000L, ActionLogsCommand.parseDurationMs("5s"));
        assertEquals(5 * 60_000L, ActionLogsCommand.parseDurationMs("5m"));
        assertEquals(2 * 3_600_000L, ActionLogsCommand.parseDurationMs("2h"));
        assertEquals(7 * 86_400_000L, ActionLogsCommand.parseDurationMs("7d"));
        assertEquals(604_800_000L, ActionLogsCommand.parseDurationMs("1w"));
    }

    @Test
    void rejectsInvalidTimes() {
        assertEquals(-1L, ActionLogsCommand.parseDurationMs(null));
        assertEquals(-1L, ActionLogsCommand.parseDurationMs(""));
        assertEquals(-1L, ActionLogsCommand.parseDurationMs("5"));
        assertEquals(-1L, ActionLogsCommand.parseDurationMs("0m"));
        assertEquals(-1L, ActionLogsCommand.parseDurationMs("-5m"));
        assertEquals(-1L, ActionLogsCommand.parseDurationMs("5x"));
        assertEquals(-1L, ActionLogsCommand.parseDurationMs("abc"));
        assertEquals(-1L, ActionLogsCommand.parseDurationMs("9223372036854775807d"));
    }
}
