package com.ultimateimprovements.database;

import com.ultimateimprovements.logs.LoggerMode;
import com.ultimateimprovements.util.ConsoleLogger;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Persists the runtime configuration of a {@code /ui logs} logger in the shared
 * {@code ui_state} table. The complete snapshot is stored under one key so a
 * watch-list update cannot leave a partially written state behind.
 */
public final class LoggerStateStore {

    private static final String STATE_KEY = "snapshot";
    private static final int FORMAT_VERSION = 2;
    private static final int LEGACY_FORMAT_VERSION = 1;
    private static final int MAX_ENTRIES = 1_000_000;

    private LoggerStateStore() {}

    /**
     * {@code persisted} indicates whether a valid snapshot was found in the
     * database. It is not serialized; it lets callers distinguish an absent
     * target override from one explicitly saved by an administrator.
     */
    public record Snapshot(
            boolean enabled,
            String target,
            boolean targetOverridden,
            boolean allPlayers,
            Map<UUID, String> watched,
            Set<UUID> excluded,
            boolean persisted,
            LoggerMode mode
    ) {
        public Snapshot {
            target = target == null || target.isBlank() ? "console" : target;
            watched = Collections.unmodifiableMap(new LinkedHashMap<>(
                    watched == null ? Map.of() : watched));
            excluded = Collections.unmodifiableSet(new LinkedHashSet<>(
                    excluded == null ? Set.of() : excluded));
            mode = mode == null ? LoggerMode.WHITELIST : mode;
        }

        /** Backwards-compatible constructor: mode defaults to whitelist. */
        public Snapshot(boolean enabled, String target, boolean targetOverridden,
                        boolean allPlayers, Map<UUID, String> watched, Set<UUID> excluded,
                        boolean persisted) {
            this(enabled, target, targetOverridden, allPlayers, watched, excluded,
                    persisted, LoggerMode.WHITELIST);
        }
    }

    /** Loads a logger snapshot, falling back to its config defaults on first use. */
    public static Snapshot load(String namespace, boolean defaultEnabled, String defaultTarget) {
        return load(namespace, defaultEnabled, defaultTarget, LoggerMode.WHITELIST);
    }

    /** Loads a logger snapshot, falling back to the given mode on first use. */
    public static Snapshot load(String namespace, boolean defaultEnabled, String defaultTarget,
                                LoggerMode defaultMode) {
        LoggerMode fallbackMode = defaultMode == null ? LoggerMode.WHITELIST : defaultMode;
        String stored = StateStore.get(namespace, STATE_KEY);
        if (stored == null || stored.isBlank()) {
            return new Snapshot(defaultEnabled, defaultTarget, false, false,
                    Map.of(), Set.of(), false, fallbackMode);
        }

        try {
            return decode(stored);
        } catch (Exception e) {
            ConsoleLogger.warn("[LoggerState] Invalid state for " + namespace
                    + "; using defaults: " + e.getMessage());
            return new Snapshot(defaultEnabled, defaultTarget, false, false,
                    Map.of(), Set.of(), false, fallbackMode);
        }
    }

    /** Atomically replaces the logger's complete snapshot with one SQLite upsert. */
    public static void save(String namespace, Snapshot snapshot) {
        if (namespace == null || namespace.isBlank() || snapshot == null) return;
        StateStore.put(namespace, STATE_KEY, encode(snapshot));
    }

    static String encode(Snapshot snapshot) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (DataOutputStream out = new DataOutputStream(bytes)) {
                out.writeInt(FORMAT_VERSION);
                out.writeBoolean(snapshot.enabled());
                out.writeUTF(snapshot.target());
                out.writeBoolean(snapshot.targetOverridden());
                out.writeBoolean(snapshot.allPlayers());
                out.writeUTF(snapshot.mode().id());

                out.writeInt(snapshot.watched().size());
                for (Map.Entry<UUID, String> entry : snapshot.watched().entrySet()) {
                    out.writeUTF(entry.getKey().toString());
                    out.writeUTF(entry.getValue() == null ? "" : entry.getValue());
                }

                out.writeInt(snapshot.excluded().size());
                for (UUID uuid : snapshot.excluded()) {
                    out.writeUTF(uuid.toString());
                }
            }
            return java.util.Base64.getEncoder().encodeToString(bytes.toByteArray());
        } catch (IOException e) {
            // ByteArrayOutputStream does not normally throw, but keep the API
            // unchecked so command handlers do not need persistence plumbing.
            throw new IllegalStateException("Could not encode logger state", e);
        }
    }

    static Snapshot decode(String encoded) throws IOException {
        byte[] bytes;
        try {
            bytes = java.util.Base64.getDecoder().decode(encoded.getBytes(StandardCharsets.US_ASCII));
        } catch (IllegalArgumentException e) {
            throw new IOException("invalid Base64 snapshot", e);
        }

        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes))) {
            int version = in.readInt();
            if (version != FORMAT_VERSION && version != LEGACY_FORMAT_VERSION) {
                throw new IOException("unsupported snapshot version " + version);
            }

            boolean enabled = in.readBoolean();
            String target = in.readUTF();
            boolean targetOverridden = in.readBoolean();
            boolean allPlayers = in.readBoolean();
            LoggerMode mode = null;
            if (version >= FORMAT_VERSION) {
                try {
                    mode = LoggerMode.parse(in.readUTF());
                } catch (IllegalArgumentException e) {
                    throw new IOException("invalid logger mode", e);
                }
                if (mode == null) throw new IOException("invalid logger mode");
            }

            int watchedCount = readCount(in, "watched");
            Map<UUID, String> watched = new LinkedHashMap<>();
            for (int i = 0; i < watchedCount; i++) {
                UUID uuid = UUID.fromString(in.readUTF());
                String name = in.readUTF();
                watched.put(uuid, name);
            }

            int excludedCount = readCount(in, "excluded");
            Set<UUID> excluded = new LinkedHashSet<>();
            for (int i = 0; i < excludedCount; i++) {
                excluded.add(UUID.fromString(in.readUTF()));
            }

            if (in.available() != 0) {
                throw new IOException("unexpected trailing snapshot data");
            }

            if (version == LEGACY_FORMAT_VERSION) {
                // Version 1 stored the blacklist as `allPlayers + excluded`.
                // Convert it to the unified list + mode representation.
                if (allPlayers) {
                    LoggerMode legacyMode = LoggerMode.BLACKLIST;
                    Map<UUID, String> list = new LinkedHashMap<>();
                    for (UUID id : excluded) list.put(id, id.toString());
                    return new Snapshot(enabled, target, targetOverridden, false,
                            list, Set.of(), true, legacyMode);
                }
                return new Snapshot(enabled, target, targetOverridden, false,
                        watched, Set.of(), true, LoggerMode.WHITELIST);
            }

            return new Snapshot(enabled, target, targetOverridden, allPlayers,
                    watched, excluded, true, mode);
        } catch (IllegalArgumentException e) {
            throw new IOException("invalid UUID in snapshot", e);
        }
    }

    private static int readCount(DataInputStream in, String label) throws IOException {
        int count = in.readInt();
        if (count < 0 || count > MAX_ENTRIES) {
            throw new IOException("invalid " + label + " entry count: " + count);
        }
        return count;
    }
}
