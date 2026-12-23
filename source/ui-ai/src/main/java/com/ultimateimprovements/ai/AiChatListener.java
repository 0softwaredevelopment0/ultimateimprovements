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
 * With UI-Chat installed this listener never fires for normal chat: UI-Chat
 * cancels the event at {@code LOWEST} and re-broadcasts the message itself, so
 * it reports accepted lines to UI-AI through {@code CoreHooks.ChatMessageSink}
 * instead. This listener remains the fallback for servers that run UI-AI
 * without the custom chat (vanilla chat stays uncancelled), and the
 * {@code MONITOR}/{@code ignoreCancelled} pair keeps blocked messages out of
 * the history and out of the trigger.
 */
public final class AiChatListener implements Listener {

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        String text = PlainTextComponentSerializer.plainText().serialize(event.message());
        AiChatHistory.add(event.getPlayer().getName(), text);
        AiService.onChatMessage(event.getPlayer(), text);
    }
}
