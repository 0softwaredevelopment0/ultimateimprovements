package com.ultimateimprovements.mechanics.features.world;

import com.ultimateimprovements.advancement.Advancements;
import com.ultimateimprovements.util.ConsoleLogger;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/**
 * We're shutting down! — grants the {@code ui:datapack/halt_the_plugin}
 * achievement to every player who is online when the server initiates a
 * shutdown. The Bukkit/Paper API has no shutdown event, so this is hooked
 * from {@link com.ultimateimprovements.core.Main#onDisable()} (which the
 * server calls when it starts shutting down, while players are still online).
 */
public final class ShutdownListener {

    /** Achievement id (without the {@code datapack/} folder; parent: {@code server_overload}). */
    private static final String ACHIEVEMENT = "halt_the_plugin";

    private ShutdownListener() {}

    /**
     * Grants the achievement to every currently online player. Goes through
     * {@link Advancements#grant(Player, String)}, so the global
     * {@code advancements.enabled} switch and {@code advancements.halt_the_plugin.enabled}
     * are respected and already-granted players are skipped. Idempotent.
     */
    public static void grantToAllOnline() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            try {
                Advancements.grant(player, ACHIEVEMENT);
            } catch (Exception e) {
                ConsoleLogger.warn("[ShutdownListener] Award error for " + player.getName() + ": " + e.getMessage());
            }
        }
    }
}
