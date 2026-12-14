package com.ultimateimprovements.listener;

import com.ultimateimprovements.config.MessagesManager;
import com.ultimateimprovements.util.MessageUtil;
import org.bukkit.command.CommandSender;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.server.ServerCommandEvent;

import java.util.Locale;

/**
 * Marks the vanilla direct-message commands ({@code /msg}, {@code /tell},
 * {@code /w}, {@code /reply}, {@code /r}) as deprecated in favour of
 * {@code /ui msg}.
 * <p>
 * The commands are <b>not</b> overridden or cancelled: they keep their vanilla
 * behaviour, and every execution prints a deprecation notice with the UI
 * prefix. Intercepts both bare and {@code minecraft:}/{@code bukkit:}
 * namespaced labels, from players and from the console.
 * <p>
 * Runs at {@link EventPriority#MONITOR} and never touches
 * {@code setCancelled}, so it cannot interfere with the actual command.
 */
public class MsgCommandWatcher implements Listener {

    private static final String K_DEPRECATED = "msg.vanilla_deprecated";
    private static final String D_DEPRECATED =
            "<yellow>⚠</yellow> <gray>The <white>%command%</white> command is deprecated. Use "
            + "<hover:show_text:'<gray>Click to insert /ui msg into chat</gray>'><click:suggest_command:'/ui msg'><white>/ui msg</white></click></hover>"
            + " instead.</gray>";

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerCommand(PlayerCommandPreprocessEvent event) {
        String command = parseCommand(event.getMessage());
        if (command == null) return;
        event.getPlayer().sendMessage(notice(command));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onConsoleCommand(ServerCommandEvent event) {
        String command = parseCommand("/" + event.getCommand());
        if (command == null) return;
        event.getSender().sendMessage(notice(command));
    }

    private static String parseCommand(String raw) {
        String text = raw == null ? "" : raw.trim();
        if (text.startsWith("/")) text = text.substring(1);
        if (text.isEmpty()) return null;

        String head = text.split("\\s+", 2)[0].toLowerCase(Locale.ROOT);
        int colon = head.indexOf(':');
        if (colon >= 0) {
            String namespace = head.substring(0, colon);
            if (!namespace.equals("minecraft") && !namespace.equals("bukkit")) return null;
            head = head.substring(colon + 1);
        }

        return switch (head) {
            case "msg", "tell", "w", "reply", "r" -> "/" + head;
            default -> null;
        };
    }

    private static net.kyori.adventure.text.Component notice(String command) {
        String text = MessagesManager.getString(K_DEPRECATED, D_DEPRECATED)
                .replace("%command%", command);
        return MessageUtil.parse(MessageUtil.PREFIX + text);
    }
}
