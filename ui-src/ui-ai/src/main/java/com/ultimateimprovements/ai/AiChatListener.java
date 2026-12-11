package com.ultimateimprovements.ai;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

/**
 * Captures accepted public chat messages for the AI {@code read_chat} tool and
 * starts a reply when the message addresses a configured trigger word.
 * <p>
 * {@code MONITOR} runs after the chat filter/mute checks, and the cancelled
 * check keeps blocked messages out of the history and out of the trigger.
 */
public final class AiChatListener implements Listener {

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        String text = PlainTextComponentSerializer.plainText().serialize(event.message());
        AiChatHistory.add(event.getPlayer().getName(), text);
        AiService.onChatMessage(event.getPlayer(), text);
    }
}
