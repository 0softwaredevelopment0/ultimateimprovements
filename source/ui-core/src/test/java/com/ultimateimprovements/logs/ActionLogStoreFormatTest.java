package com.ultimateimprovements.logs;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ActionLogStoreFormatTest {

    @Test
    void formatsBytesWithSuffixes() {
        assertEquals("0 B", ActionLogStore.formatSize(0));
        assertEquals("1023 B", ActionLogStore.formatSize(1023));
        assertEquals("1 KB", ActionLogStore.formatSize(1024));
        assertEquals("1.5 KB", ActionLogStore.formatSize(1536));
        assertEquals("1 MB", ActionLogStore.formatSize(1024L * 1024L));
        assertEquals("1 GB", ActionLogStore.formatSize(1024L * 1024L * 1024L));
        assertEquals("1 TB", ActionLogStore.formatSize(1024L * 1024L * 1024L * 1024L));
        assertEquals("1 PB", ActionLogStore.formatSize(1024L * 1024L * 1024L * 1024L * 1024L));
    }

    @Test
    void parsesLogTypesAndAliases() {
        assertEquals(LogType.CMD, LogType.parse("cmd"));
        assertEquals(LogType.CMD, LogType.parse("command"));
        assertEquals(LogType.CTP, LogType.parse("ctp"));
        assertEquals(LogType.DEATH, LogType.parse("deaths"));
        assertEquals(LogType.XRAY, LogType.parse("x-ray"));
        assertEquals(LogType.PUNISH, LogType.parse("punish"));
        assertNull(LogType.parse("unknown"));
    }

    @Test
    void typesUseExpectedDirectoryAndFileNames() {
        assertEquals("cmd", LogType.CMD.id());
        assertEquals("ctp", LogType.CTP.id());
        assertEquals("death", LogType.DEATH.id());
        assertEquals("xray", LogType.XRAY.id());
        assertEquals("punish", LogType.PUNISH.id());
        assertEquals("cmd", LogType.CMD.fileBase());
        assertEquals("ctp", LogType.CTP.fileBase());
        assertEquals("deaths", LogType.DEATH.fileBase());
        assertEquals("xray", LogType.XRAY.fileBase());
        assertEquals("punish", LogType.PUNISH.fileBase());
    }
}
