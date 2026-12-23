package com.ultimateimprovements.logs;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LoggerModeTest {

    @Test
    void parseRecognizesWhitelistAndBlacklist() {
        assertEquals(LoggerMode.WHITELIST, LoggerMode.parse("whitelist"));
        assertEquals(LoggerMode.WHITELIST, LoggerMode.parse(" WhiteList "));
        assertEquals(LoggerMode.BLACKLIST, LoggerMode.parse("blacklist"));
        assertEquals(LoggerMode.BLACKLIST, LoggerMode.parse("BLACK"));
        assertNull(LoggerMode.parse("unknown"));
        assertNull(LoggerMode.parse(null));
    }

    @Test
    void inclusionSemanticsMatchListMode() {
        // Whitelist: listed included, unlisted excluded.
        assertTrue(LoggerMode.WHITELIST.includes(true));
        assertFalse(LoggerMode.WHITELIST.includes(false));
        // Blacklist: unlisted included (e.g. a newly joined player), listed excluded.
        assertTrue(LoggerMode.BLACKLIST.includes(false));
        assertFalse(LoggerMode.BLACKLIST.includes(true));
    }
}
