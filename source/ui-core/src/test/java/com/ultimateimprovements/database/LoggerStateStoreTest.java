package com.ultimateimprovements.database;

import com.ultimateimprovements.logs.LoggerMode;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.util.Base64;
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
                true, "admins", true, true, watched, excluded, true, LoggerMode.BLACKLIST);

        LoggerStateStore.Snapshot restored = LoggerStateStore.decode(
                LoggerStateStore.encode(original));

        assertTrue(restored.persisted());
        assertTrue(restored.enabled());
        assertEquals("admins", restored.target());
        assertTrue(restored.targetOverridden());
        assertTrue(restored.allPlayers());
        assertEquals(LoggerMode.BLACKLIST, restored.mode());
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
        assertEquals(LoggerMode.WHITELIST, restored.mode());
        assertTrue(restored.watched().isEmpty());
        assertTrue(restored.excluded().isEmpty());
    }

    @Test
    void legacyVersionOneAllPlayersMigratesToBlacklistList() throws Exception {
        UUID excludedId = UUID.fromString("0a2b4e8f-5c6d-4a70-9a11-123456789abc");
        String legacy = encodeLegacy(true, "console", excludedId);

        LoggerStateStore.Snapshot restored = LoggerStateStore.decode(legacy);

        assertEquals(LoggerMode.BLACKLIST, restored.mode());
        assertFalse(restored.allPlayers());
        assertTrue(restored.watched().containsKey(excludedId));
        assertTrue(restored.excluded().isEmpty());
    }

    @Test
    void legacyVersionOneWatchedListMigratesToWhitelist() throws Exception {
        UUID watchedId = UUID.fromString("e1a4c013-3b28-4db5-9db7-4c31b5e6df55");
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeInt(1);
            out.writeBoolean(true);
            out.writeUTF("console");
            out.writeBoolean(false);
            out.writeBoolean(false);
            out.writeInt(1);
            out.writeUTF(watchedId.toString());
            out.writeUTF("Alice");
            out.writeInt(0);
        }
        String legacy = Base64.getEncoder().encodeToString(bytes.toByteArray());

        LoggerStateStore.Snapshot restored = LoggerStateStore.decode(legacy);

        assertEquals(LoggerMode.WHITELIST, restored.mode());
        assertEquals("Alice", restored.watched().get(watchedId));
    }

    private static String encodeLegacy(boolean allPlayers, String target,
                                       UUID excludedId) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeInt(1);
            out.writeBoolean(true);
            out.writeUTF(target);
            out.writeBoolean(false);
            out.writeBoolean(allPlayers);
            out.writeInt(0);
            out.writeInt(1);
            out.writeUTF(excludedId.toString());
        }
        return Base64.getEncoder().encodeToString(bytes.toByteArray());
    }

    @Test
    void rejectsUnsupportedSnapshotVersion() {
        assertThrows(Exception.class, () -> LoggerStateStore.decode("AAAAAA=="));
    }
}
