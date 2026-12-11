package com.ultimateimprovements.ai;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * In-memory chat history used by the AI {@code read_chat} tool.
 * <p>
 * Only accepted player chat messages are recorded (the listener runs at
 * {@code MONITOR} with {@code ignoreCancelled = true}). Commands and private
 * messages are not part of the public chat history.
 */
public final class AiChatHistory {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");

    private static final Deque<String> lines = new ArrayDeque<>();
    private static volatile int capacity = 500;

    private AiChatHistory() {}

    /** Updates the retention size (oldest messages are dropped first). */
    public static synchronized void setCapacity(int size) {
        capacity = Math.max(1, size);
        trim();
    }

    /** Appends one accepted player chat message. */
    public static synchronized void add(String playerName, String message) {
        if (playerName == null || message == null) return;
        String clean = message.replace('\n', ' ').replace('\r', ' ').trim();
        if (clean.isEmpty()) return;
        lines.addLast("[" + LocalTime.now().format(TIME) + "] <" + playerName + "> " + clean);
        trim();
    }

    /** Appends a line written by the assistant (public write_chat/final answer). */
    public static synchronized void addAssistant(String message) {
        if (message == null) return;
        String clean = message.replace('\n', ' ').replace('\r', ' ').trim();
        if (clean.isEmpty()) return;
        lines.addLast("[AI] " + clean);
        trim();
    }

    /** Snapshot ordered from the oldest message to the newest. */
    public static synchronized List<String> snapshot() {
        return new ArrayList<>(lines);
    }

    public static synchronized void clear() {
        lines.clear();
    }

    private static void trim() {
        while (lines.size() > capacity) lines.removeFirst();
    }
}
