package com.ultimateimprovements.ai;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.ultimateimprovements.database.StateStore;
import com.ultimateimprovements.util.ConsoleLogger;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Persistent state of AI usage block appeals.
 * <p>
 * One appeal record exists per player and is tied to the block it was opened
 * for ({@code blockBlockedAt} identifies that block). Every record is stored
 * in the shared {@code ui_state} table under the {@code ai_appeals} namespace
 * as JSON, so an appeal in progress, its conversation history and the lock
 * after a final decision survive a server restart.
 * <p>
 * The lock policy: once an appeal for a block reaches a final state
 * ({@code decline}, {@code close} or "agent isn't responded"), the player
 * cannot send another appeal for that same block. The record is discarded as
 * soon as the block ends (expiry, admin unblock, acceptance) or a new block is
 * issued; a new block always allows a fresh appeal.
 */
public final class AiAppealManager {

    private static final String STATE_NAMESPACE = "ai_appeals";
    private static final Object LOCK = new Object();

    private static final Map<UUID, Entry> APPEALS = new ConcurrentHashMap<>();

    private AiAppealManager() {}

    /** Appeal lifecycle state. */
    public enum Status {
        ACTIVE,
        PROCESSING,
        DECLINED,
        CLOSED,
        ACCEPTED;

        public boolean finalized() {
            return this == DECLINED || this == CLOSED || this == ACCEPTED;
        }

        public static Status parse(String raw) {
            if (raw == null || raw.isBlank()) return ACTIVE;
            try {
                return valueOf(raw.strip().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                return ACTIVE;
            }
        }
    }

    /** One line of the appeal conversation stored in history. */
    public record HistoryLine(String role, String content) {}

    /** Immutable view of one appeal record. */
    public record AppealView(String uuid, String name, long blockBlockedAt, Status status,
                             int remaining, int continuesUsed, long createdAt, long updatedAt,
                             String reason, List<HistoryLine> history) {

        public boolean finalized() {
            return status.finalized();
        }

        public boolean processing() {
            return status == Status.PROCESSING;
        }
    }

    private static final class Entry {
        String uuid;
        String name;
        long blockBlockedAt;
        Status status = Status.ACTIVE;
        int remaining;
        int continuesUsed;
        long createdAt;
        long updatedAt;
        String reason = "";
        List<HistoryLine> history = new ArrayList<>();

        AppealView view() {
            return new AppealView(uuid, name, blockBlockedAt, status, remaining, continuesUsed,
                    createdAt, updatedAt, reason == null ? "" : reason, new ArrayList<>(history));
        }
    }

    // ========================================================================
    // LIFECYCLE / PERSISTENCE
    // ========================================================================

    /** Loads persisted appeal records and drops stale ones. Call after {@link AiBlockManager#init()}. */
    public static void init() {
        synchronized (LOCK) {
            APPEALS.clear();
            Map<String, String> raw = StateStore.getAll(STATE_NAMESPACE);
            int loaded = 0;
            for (Map.Entry<String, String> e : raw.entrySet()) {
                Entry entry = parse(e.getKey(), e.getValue());
                if (entry == null) {
                    StateStore.remove(STATE_NAMESPACE, e.getKey());
                    continue;
                }
                UUID id;
                try {
                    id = UUID.fromString(entry.uuid);
                } catch (IllegalArgumentException ex) {
                    StateStore.remove(STATE_NAMESPACE, e.getKey());
                    continue;
                }
                AiBlockManager.BlockEntry block = AiBlockManager.getBlock(id);
                if (block == null || block.blockedAt() != entry.blockBlockedAt) {
                    StateStore.remove(STATE_NAMESPACE, entry.uuid);
                    continue;
                }
                if (entry.status == Status.PROCESSING) {
                    // The server stopped while the model was answering. Reopen the
                    // appeal with one message granted so the player can retry.
                    entry.status = Status.ACTIVE;
                    entry.remaining = Math.max(entry.remaining, 1);
                    persist(entry);
                }
                APPEALS.put(id, entry);
                loaded++;
            }
            if (loaded > 0) {
                ConsoleLogger.info("[AI] Loaded " + loaded + " AI usage appeal record(s).");
            }
        }
    }

    private static void persist(Entry entry) {
        JsonObject json = new JsonObject();
        json.addProperty("uuid", entry.uuid);
        json.addProperty("name", entry.name);
        json.addProperty("block_blocked_at", entry.blockBlockedAt);
        json.addProperty("status", entry.status.name().toLowerCase(Locale.ROOT));
        json.addProperty("remaining", entry.remaining);
        json.addProperty("continues_used", entry.continuesUsed);
        json.addProperty("created_at", entry.createdAt);
        json.addProperty("updated_at", entry.updatedAt);
        json.addProperty("reason", entry.reason == null ? "" : entry.reason);
        JsonArray history = new JsonArray();
        for (HistoryLine line : entry.history) {
            JsonObject obj = new JsonObject();
            obj.addProperty("role", line.role());
            obj.addProperty("content", line.content());
            history.add(obj);
        }
        json.add("history", history);
        StateStore.put(STATE_NAMESPACE, entry.uuid, json.toString());
    }

    private static Entry parse(String key, String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            JsonObject json = JsonParser.parseString(raw).getAsJsonObject();
            Entry entry = new Entry();
            entry.uuid = json.has("uuid") && !json.get("uuid").isJsonNull()
                    ? json.get("uuid").getAsString() : key;
            entry.name = json.has("name") && !json.get("name").isJsonNull()
                    ? json.get("name").getAsString() : "?";
            entry.blockBlockedAt = json.has("block_blocked_at")
                    ? json.get("block_blocked_at").getAsLong() : 0L;
            entry.status = Status.parse(json.has("status") && !json.get("status").isJsonNull()
                    ? json.get("status").getAsString() : "active");
            entry.remaining = json.has("remaining") ? Math.max(0, json.get("remaining").getAsInt()) : 0;
            entry.continuesUsed = json.has("continues_used")
                    ? Math.max(0, json.get("continues_used").getAsInt()) : 0;
            entry.createdAt = json.has("created_at") ? json.get("created_at").getAsLong() : 0L;
            entry.updatedAt = json.has("updated_at") ? json.get("updated_at").getAsLong() : 0L;
            entry.reason = json.has("reason") && !json.get("reason").isJsonNull()
                    ? json.get("reason").getAsString() : "";
            if (json.has("history") && json.get("history").isJsonArray()) {
                for (JsonElement element : json.getAsJsonArray("history")) {
                    if (!element.isJsonObject()) continue;
                    JsonObject obj = element.getAsJsonObject();
                    String role = obj.has("role") && !obj.get("role").isJsonNull()
                            ? obj.get("role").getAsString() : "player";
                    String content = obj.has("content") && !obj.get("content").isJsonNull()
                            ? obj.get("content").getAsString() : "";
                    entry.history.add(new HistoryLine(role, content));
                }
            }
            return entry;
        } catch (Exception e) {
            return null;
        }
    }

    // ========================================================================
    // QUERIES
    // ========================================================================

    /**
     * Returns the appeal record for the player if it belongs to the given
     * block. A record from an older block is discarded.
     */
    public static AppealView getForBlock(UUID playerId, long blockBlockedAt) {
        if (playerId == null) return null;
        synchronized (LOCK) {
            Entry entry = APPEALS.get(playerId);
            if (entry == null) return null;
            if (entry.blockBlockedAt != blockBlockedAt) {
                clearLocked(playerId);
                return null;
            }
            return entry.view();
        }
    }

    /** Returns the appeal record for the player, validating that the block still matches. */
    public static AppealView getCurrent(UUID playerId) {
        if (playerId == null) return null;
        synchronized (LOCK) {
            Entry entry = APPEALS.get(playerId);
            if (entry == null) return null;
            AiBlockManager.BlockEntry block = AiBlockManager.getBlock(playerId);
            if (block == null || block.blockedAt() != entry.blockBlockedAt) {
                clearLocked(playerId);
                return null;
            }
            return entry.view();
        }
    }

    /** Builds the transcript text of the stored conversation (oldest first). */
    public static String transcript(AppealView view) {
        if (view == null || view.history() == null || view.history().isEmpty()) {
            return "(no previous messages)";
        }
        StringBuilder out = new StringBuilder();
        for (HistoryLine line : view.history()) {
            if (out.length() > 0) out.append('\n');
            String role = "assistant".equalsIgnoreCase(line.role()) ? "Assistant" : "Player";
            out.append(role).append(": ").append(line.content() == null ? "" : line.content());
        }
        return out.toString();
    }

    // ========================================================================
    // MUTATIONS
    // ========================================================================

    /** Creates and persists a new active appeal with a first player message. */
    public static AppealView beginInitial(UUID playerId, String playerName, long blockBlockedAt,
                                          String message, int maxHistory) {
        if (playerId == null) return null;
        synchronized (LOCK) {
            long now = System.currentTimeMillis();
            Entry entry = new Entry();
            entry.uuid = playerId.toString();
            entry.name = playerName == null ? "?" : playerName;
            entry.blockBlockedAt = blockBlockedAt;
            entry.status = Status.PROCESSING;
            entry.remaining = 0;
            entry.continuesUsed = 0;
            entry.createdAt = now;
            entry.updatedAt = now;
            entry.reason = "";
            entry.history = new ArrayList<>();
            addHistory(entry, "player", message, maxHistory);
            APPEALS.put(playerId, entry);
            persist(entry);
            return entry.view();
        }
    }

    /**
     * Consumes one granted appeal message and marks the appeal as processing.
     * Returns the updated view, or {@code null} when the player has no granted
     * message left or the appeal is not active for this block.
     */
    public static AppealView beginFollowUp(UUID playerId, long blockBlockedAt, String message,
                                           int maxHistory) {
        if (playerId == null) return null;
        synchronized (LOCK) {
            Entry entry = APPEALS.get(playerId);
            if (entry == null || entry.blockBlockedAt != blockBlockedAt) return null;
            if (entry.status != Status.ACTIVE || entry.remaining <= 0) return null;
            entry.remaining--;
            entry.status = Status.PROCESSING;
            entry.updatedAt = System.currentTimeMillis();
            addHistory(entry, "player", message, maxHistory);
            persist(entry);
            return entry.view();
        }
    }

    /** Appends the assistant's answer to the stored appeal history. */
    public static void appendAssistant(UUID playerId, String text, int maxHistory) {
        if (playerId == null || text == null || text.isBlank()) return;
        synchronized (LOCK) {
            Entry entry = APPEALS.get(playerId);
            if (entry == null) return;
            entry.updatedAt = System.currentTimeMillis();
            addHistory(entry, "assistant", text, maxHistory);
            persist(entry);
        }
    }

    /**
     * Grants extra player messages after a {@code continue} action.
     *
     * @return {@code null} on success, or an error message for the model
     */
    public static String grantContinue(UUID playerId, int messagesPerContinue, int maxContinues) {
        if (playerId == null) return "Error: no active appeal.";
        synchronized (LOCK) {
            Entry entry = APPEALS.get(playerId);
            if (entry == null) return "Error: no active appeal.";
            if (entry.status.finalized()) {
                return "Error: the appeal is already closed; no further actions are possible.";
            }
            if (maxContinues > 0 && entry.continuesUsed >= maxContinues) {
                return "Error: the continue limit (" + maxContinues
                        + ") is reached. Make a final decision: decline, accept or close.";
            }
            entry.continuesUsed++;
            entry.remaining += Math.max(1, messagesPerContinue);
            entry.status = Status.ACTIVE;
            entry.updatedAt = System.currentTimeMillis();
            persist(entry);
            return null;
        }
    }

    /**
     * Moves an active appeal into a final state and stores the reason.
     * Returns {@code null} when no appeal exists for the current block.
     */
    public static AppealView finish(UUID playerId, Status status, String reason) {
        if (playerId == null || status == null || !status.finalized()) return null;
        synchronized (LOCK) {
            Entry entry = APPEALS.get(playerId);
            if (entry == null) return null;
            AiBlockManager.BlockEntry block = AiBlockManager.getBlock(playerId);
            if (block == null || block.blockedAt() != entry.blockBlockedAt) {
                clearLocked(playerId);
                return null;
            }
            entry.status = status;
            entry.remaining = 0;
            entry.reason = reason == null ? "" : reason;
            entry.updatedAt = System.currentTimeMillis();
            persist(entry);
            return entry.view();
        }
    }

    /**
     * Turns a processing appeal back into an active one after a response that
     * did not call any appeal action. Returns the updated view, or null when
     * the record is missing/finalized.
     */
    public static AppealView reopenAfterResponse(UUID playerId) {
        if (playerId == null) return null;
        synchronized (LOCK) {
            Entry entry = APPEALS.get(playerId);
            if (entry == null || entry.status.finalized()) return null;
            if (entry.status == Status.PROCESSING) {
                entry.status = Status.ACTIVE;
                entry.updatedAt = System.currentTimeMillis();
                persist(entry);
            }
            return entry.view();
        }
    }

    /**
     * Restores the message consumed by a request that failed with an API error
     * (or an interrupted run), so the player can retry.
     */
    public static void revertProcessing(UUID playerId) {
        if (playerId == null) return;
        synchronized (LOCK) {
            Entry entry = APPEALS.get(playerId);
            if (entry == null || entry.status != Status.PROCESSING) return;
            entry.status = Status.ACTIVE;
            entry.remaining++;
            entry.updatedAt = System.currentTimeMillis();
            persist(entry);
        }
    }

    /** Removes the appeal record for the player (block ended, unblocked or accepted). */
    public static void clear(UUID playerId) {
        if (playerId == null) return;
        synchronized (LOCK) {
            clearLocked(playerId);
        }
    }

    /** Removes a record only when it belongs to a different (older) block. */
    public static void clearIfOtherBlock(UUID playerId, long currentBlockBlockedAt) {
        if (playerId == null) return;
        synchronized (LOCK) {
            Entry entry = APPEALS.get(playerId);
            if (entry != null && entry.blockBlockedAt != currentBlockBlockedAt) {
                clearLocked(playerId);
            }
        }
    }

    private static void clearLocked(UUID playerId) {
        if (APPEALS.remove(playerId) != null) {
            StateStore.remove(STATE_NAMESPACE, playerId.toString());
        }
    }

    private static void addHistory(Entry entry, String role, String content, int maxHistory) {
        if (content == null || content.isBlank()) return;
        entry.history.add(new HistoryLine(role, content));
        int limit = Math.max(2, maxHistory);
        while (entry.history.size() > limit) {
            entry.history.remove(0);
        }
    }
}
