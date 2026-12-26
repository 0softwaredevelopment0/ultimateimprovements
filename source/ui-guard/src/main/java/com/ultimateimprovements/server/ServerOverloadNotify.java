package com.ultimateimprovements.server;

import com.ultimateimprovements.util.AlertBroadcast;
import com.ultimateimprovements.util.MessageUtil;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.EnumMap;
import java.util.Map;

/**
 * Overload alert delivery with per-channel cooldowns.
 * <p>
 * Every alert category is its own {@link Channel} with its own configured
 * cooldown and last-sent timestamp, so one feature can never suppress another
 * feature's alerts (an emergency entity-kill broadcast does not swallow a
 * critical MSPT warning, an unlock notice does not reset the warning timer,
 * and so on).
 */
public final class ServerOverloadNotify {

    /** Alert channels — each has its own cooldown and timestamp. */
    public enum Channel {
        WARNING, CRITICAL, REDSTONE, UNLOCK, ENTITY_KILL
    }

    private static final long DEFAULT_COOLDOWN_MS = 30_000L;

    private static final Map<Channel, Long> cooldownMs = new EnumMap<>(Channel.class);
    private static final Map<Channel, Long> lastSentMs = new EnumMap<>(Channel.class);

    static {
        for (Channel channel : Channel.values()) {
            cooldownMs.put(channel, DEFAULT_COOLDOWN_MS);
            lastSentMs.put(channel, 0L);
        }
    }

    private ServerOverloadNotify() {}

    /** Sets the cooldown of one channel (0 = no cooldown). */
    public static synchronized void setCooldown(Channel channel, long ms) {
        if (channel == null) return;
        cooldownMs.put(channel, Math.max(0L, ms));
    }

    /** Clears all channel timestamps (module disable / reload). */
    public static synchronized void reset() {
        for (Channel channel : Channel.values()) {
            lastSentMs.put(channel, 0L);
        }
    }

    /** Sends a staff alert on the channel using the channel's configured cooldown. */
    public static boolean broadcast(Channel channel, String message) {
        return send(channel, message, cooldownMs.getOrDefault(channel, DEFAULT_COOLDOWN_MS), false);
    }

    /** Sends a staff alert on the channel with an explicit cooldown. */
    public static boolean broadcast(Channel channel, String message, long cooldownMillis) {
        return send(channel, message, cooldownMillis, false);
    }

    /** Sends to EVERY online player on the channel with an explicit cooldown. */
    public static boolean broadcastAll(Channel channel, String message, long cooldownMillis) {
        return send(channel, message, cooldownMillis, true);
    }

    /** Sends a staff alert on the channel ignoring its cooldown. */
    public static boolean broadcastForce(Channel channel, String message) {
        return send(channel, message, 0L, false, true);
    }

    /**
     * @return true when the alert was actually delivered (not suppressed by the
     *         channel cooldown and the message was non-null)
     */
    private static synchronized boolean send(Channel channel, String message, long cooldown,
                                             boolean all) {
        return send(channel, message, cooldown, all, false);
    }

    private static synchronized boolean send(Channel channel, String message, long cooldown,
                                             boolean all, boolean force) {
        if (channel == null || message == null) return false;
        long now = System.currentTimeMillis();
        long last = lastSentMs.getOrDefault(channel, 0L);
        if (!force && cooldown > 0L && (now - last) < cooldown) {
            return false;
        }
        lastSentMs.put(channel, now);

        if (all) {
            var parsed = MessageUtil.parse(message);
            for (Player player : Bukkit.getOnlinePlayers()) {
                player.sendMessage(parsed);
            }
        } else {
            AlertBroadcast.send(message);
        }
        return true;
    }
}
