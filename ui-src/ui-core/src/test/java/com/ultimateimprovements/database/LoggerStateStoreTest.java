package com.ultimateimprovements.database;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class LoggerStateStoreTest {

    @Test
    void snapshotRoundTripsEveryPersistedField() throws Exception {
        UUID watchedId = UUID.fromString("e1a4c013-3b28-4db5-9db7-4c31b5e6df55");
        UUID excludedId = UUID.fromString("0a2b4e8f-5c6d-4a70-9a11-123456789abc");
        Map<UUID, String> watched = new LinkedHashMap<>();
        watched.put(watchedId, "Player With Spaces");
        Set<UUID> excluded = new LinkedHashSet<>();
        excluded.add(excludedId);

        LoggerStateStore.Snapshot original = new LoggerStateStore.Snapshot(
                true, "admins", true, true, watched, excluded, true);

        LoggerStateStore.Snapshot restored = LoggerStateStore.decode(
                LoggerStateStore.encode(original));

        assertTrue(restored.persisted());
        assertTrue(restored.enabled());
        assertEquals("admins", restored.target());
        assertTrue(restored.targetOverridden());
        assertTrue(restored.allPlayers());
        assertEquals(watched, restored.watched());
        assertEquals(excluded, restored.excluded());
    }

    @Test
    void emptyStateKeepsExplicitOffAndConsoleTarget() throws Exception {
        LoggerStateStore.Snapshot original = new LoggerStateStore.Snapshot(
                false, "console", false, false, Map.of(), Set.of(), true);

        LoggerStateStore.Snapshot restored = LoggerStateStore.decode(
                LoggerStateStore.encode(original));

        assertFalse(restored.enabled());
        assertEquals("console", restored.target());
        assertFalse(restored.targetOverridden());
        assertFalse(restored.allPlayers());
        assertTrue(restored.watched().isEmpty());
        assertTrue(restored.excluded().isEmpty());
    }

    @Test
    void rejectsUnsupportedSnapshotVersion() {
        assertThrows(Exception.class, () -> LoggerStateStore.decode("AAAAAA=="));
    }
}
