package com.ultimateimprovements.ai;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.ultimateimprovements.database.StateStore;
import com.ultimateimprovements.util.ConsoleLogger;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Per-player AI usage blocks ("AI anti-abuse").
 * <p>
 * A block refuses every AI request from that player (chat trigger word,
 * {@code /ui ai trigger}, {@code /ui ai private}) for a chosen duration or
 * permanently. Blocks are persisted in the shared {@code ui_state} table under
 * the {@code ai_blocks} namespace, so they survive restarts and reconnects.
 */
public final class AiBlockManager {

    private static final String STATE_NAMESPACE = "ai_blocks";
    private static final Pattern TIME = Pattern.compile("^(\\d+)([smhd])$");

    private static final Map<UUID, BlockEntry> BLOCKS = new ConcurrentHashMap<>();

    private AiBlockManager() {}

    /** One active AI block. {@code expiresAt == 0} means permanent. */
    public record BlockEntry(String uuid, String name, long expiresAt, long blockedAt,
                             String blockedBy, String reason) {

        public boolean permanent() {
            return expiresAt <= 0;
        }

        public long remainingMs() {
            if (permanent()) return -1L;
            return Math.max(0L, expiresAt - System.currentTimeMillis());
        }

        public boolean expired() {
            return !permanent() && System.currentTimeMillis() >= expiresAt;
        }
    }

    // ========================================================================
    // LIFECYCLE / PERSISTENCE
    // ========================================================================

    public static void init() {
        BLOCKS.clear();
        Map<String, String> raw = StateStore.getAll(STATE_NAMESPACE);
        long now = System.currentTimeMillis();
        for (Map.Entry<String, String> e : raw.entrySet()) {
            BlockEntry entry = parse(e.getKey(), e.getValue());
            if (entry == null) continue;
            if (!entry.permanent() && entry.expiresAt() <= now) {
                StateStore.remove(STATE_NAMESPACE, entry.uuid());
                continue;
            }
            try {
                BLOCKS.put(UUID.fromString(entry.uuid()), entry);
            } catch (IllegalArgumentException ignored) {
                StateStore.remove(STATE_NAMESPACE, e.getKey());
            }
        }
        if (!BLOCKS.isEmpty()) {
            ConsoleLogger.info("[AI] Loaded " + BLOCKS.size() + " active AI usage block(s).");
        }
    }

    private static void persist(BlockEntry entry) {
        JsonObject json = new JsonObject();
        json.addProperty("uuid", entry.uuid());
        json.addProperty("name", entry.name());
        json.addProperty("expires_at", entry.expiresAt());
        json.addProperty("blocked_at", entry.blockedAt());
        json.addProperty("blocked_by", entry.blockedBy());
        json.addProperty("reason", entry.reason());
        StateStore.put(STATE_NAMESPACE, entry.uuid(), json.toString());
    }

    private static BlockEntry parse(String key, String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            JsonObject json = JsonParser.parseString(raw).getAsJsonObject();
            String uuid = json.has("uuid") ? json.get("uuid").getAsString() : key;
            String name = json.has("name") && !json.get("name").isJsonNull()
                    ? json.get("name").getAsString() : "?";
            long expiresAt = json.has("expires_at") ? json.get("expires_at").getAsLong() : 0L;
            long blockedAt = json.has("blocked_at") ? json.get("blocked_at").getAsLong() : 0L;
            String blockedBy = json.has("blocked_by") && !json.get("blocked_by").isJsonNull()
                    ? json.get("blocked_by").getAsString() : "?";
            String reason = json.has("reason") && !json.get("reason").isJsonNull()
                    ? json.get("reason").getAsString() : "";
            return new BlockEntry(uuid, name, expiresAt, blockedAt, blockedBy, reason);
        } catch (Exception e) {
            return null;
        }
    }

    // ========================================================================
    // QUERIES / MUTATIONS
    // ========================================================================

    /** Returns the active block for the player, pruning an expired entry. */
    public static BlockEntry getBlock(UUID playerId) {
        if (playerId == null) return null;
        BlockEntry entry = BLOCKS.get(playerId);
        if (entry == null) return null;
        if (entry.expired()) {
            BLOCKS.remove(playerId, entry);
            StateStore.remove(STATE_NAMESPACE, playerId.toString());
            return null;
        }
        return entry;
    }

    /** Finds an active block by stored player name (case-insensitive). */
    public static BlockEntry findByName(String name) {
        if (name == null || name.isBlank()) return null;
        String target = name.strip();
        for (BlockEntry entry : new ArrayList<>(BLOCKS.values())) {
            if (entry.expired()) {
                try {
                    BLOCKS.remove(UUID.fromString(entry.uuid()), entry);
                } catch (IllegalArgumentException ignored) {
                    // ignore malformed entry
                }
                StateStore.remove(STATE_NAMESPACE, entry.uuid());
                continue;
            }
            if (entry.name().equalsIgnoreCase(target) || entry.uuid().equalsIgnoreCase(target)) {
                return entry;
            }
        }
        return null;
    }

    /**
     * Creates or replaces a player's AI block.
     *
     * @param durationMs block length in milliseconds; {@code <= 0} means permanent
     */
    public static BlockEntry block(UUID playerId, String playerName, long durationMs,
                                   String actor, String reason) {
        if (playerId == null) return null;
        long now = System.currentTimeMillis();
        long expiresAt = durationMs <= 0 ? 0L : now + durationMs;
        BlockEntry entry = new BlockEntry(playerId.toString(),
                playerName == null ? "?" : playerName, expiresAt, now,
                actor == null ? "?" : actor, reason == null ? "" : reason);
        BLOCKS.put(playerId, entry);
        persist(entry);
        return entry;
    }

    /** Removes the block for the player. Returns the removed entry, or null. */
    public static BlockEntry unblock(UUID playerId) {
        if (playerId == null) return null;
        BlockEntry removed = BLOCKS.remove(playerId);
        if (removed != null) {
            StateStore.remove(STATE_NAMESPACE, playerId.toString());
        }
        return removed;
    }

    /** All active blocks, pruned and sorted: permanent first, then soonest expiry, then name. */
    public static List<BlockEntry> list() {
        List<BlockEntry> out = new ArrayList<>();
        long now = System.currentTimeMillis();
        for (BlockEntry entry : new ArrayList<>(BLOCKS.values())) {
            if (!entry.permanent() && entry.expiresAt() <= now) {
                try {
                    BLOCKS.remove(UUID.fromString(entry.uuid()), entry);
                } catch (IllegalArgumentException ignored) {
                    // ignore malformed entry
                }
                StateStore.remove(STATE_NAMESPACE, entry.uuid());
                continue;
            }
            out.add(entry);
        }
        out.sort(Comparator
                .comparing((BlockEntry e) -> !e.permanent())
                .thenComparingLong(e -> e.permanent() ? 0L : e.expiresAt())
                .thenComparing(BlockEntry::name, String.CASE_INSENSITIVE_ORDER));
        return out;
    }

    // ========================================================================
    // TIME PARSING / FORMATTING
    // ========================================================================

    /**
     * Parses a block time: {@code <number><s|m|h|d>} or {@code inf} (permanent).
     *
     * @return duration in milliseconds, or {@code 0} for permanent
     * @throws IllegalArgumentException when the value is malformed
     */
    public static long parseTime(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Missing time. Use 30s, 5m, 2h, 1d or inf.");
        }
        String value = raw.strip().toLowerCase(Locale.ROOT);
        if (value.equals("inf") || value.equals("permanent")) return 0L;
        Matcher matcher = TIME.matcher(value);
        if (!matcher.matches()) {
            throw new IllegalArgumentException("Invalid time: " + raw
                    + ". Use <number>s, m, h, d or inf (for example 30s, 5m, 2h, 1d, inf).");
        }
        long amount;
        try {
            amount = Long.parseLong(matcher.group(1));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid time: " + raw);
        }
        if (amount <= 0) {
            throw new IllegalArgumentException("Time must be greater than zero: " + raw);
        }
        long multiplier = switch (matcher.group(2)) {
            case "s" -> 1_000L;
            case "m" -> 60_000L;
            case "h" -> 3_600_000L;
            default -> 86_400_000L;
        };
        try {
            return Math.multiplyExact(amount, multiplier);
        } catch (ArithmeticException e) {
            throw new IllegalArgumentException("Time is too large: " + raw);
        }
    }

    /** Compact remaining-time text: "2d 4h", "5m 20s", "10s". */
    public static String formatDuration(long ms) {
        long seconds = Math.max(0L, (ms + 999L) / 1000L);
        if (seconds >= 86_400) {
            long days = seconds / 86_400;
            long hours = (seconds % 86_400) / 3_600;
            return hours > 0 ? days + "d " + hours + "h" : days + "d";
        }
        if (seconds >= 3_600) {
            long hours = seconds / 3_600;
            long minutes = (seconds % 3_600) / 60;
            return minutes > 0 ? hours + "h " + minutes + "m" : hours + "h";
        }
        if (seconds >= 60) {
            long minutes = seconds / 60;
            long secs = seconds % 60;
            return secs > 0 ? minutes + "m " + secs + "s" : minutes + "m";
        }
        return seconds + "s";
    }
}
