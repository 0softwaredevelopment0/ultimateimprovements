package com.ultimateimprovements.ai;

import com.ultimateimprovements.command.SubCommandRegistry;
import com.ultimateimprovements.util.ConsoleLogger;

import org.bukkit.event.HandlerList;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * UI-AI — the DeepSeek/OpenAI-compatible server assistant.
 * <p>
 * The addon owns the {@code /ui ai} command tree, the chat-history listener and
 * the agent loop. Every setting and prompt lives in {@code configs/UI-AI.toml}.
 */
public final class UIAi extends JavaPlugin {

    private static UIAi instance;

    public static UIAi getInstance() {
        return instance;
    }

    @Override
    public void onEnable() {
        instance = this;
        ConsoleLogger.info("");
        ConsoleLogger.info("===========================================");
        ConsoleLogger.info("  UI-AI v" + getPluginMeta().getVersion());
        ConsoleLogger.info("===========================================");

        AiService.init(this);

        SubCommandRegistry registry = SubCommandRegistry.getInstance();
        if (registry == null) {
            ConsoleLogger.warn("[AI] SubCommandRegistry is not available — /ui ai is not registered.");
        } else {
            registry.register(new AiSubcommand());
            ConsoleLogger.success("[AI] /ui ai registered.");
        }
    }

    @Override
    public void onDisable() {
        AiService.shutdown();
        HandlerList.unregisterAll(this);
        ConsoleLogger.success("[AI] Disabled.");
        instance = null;
    }
}
