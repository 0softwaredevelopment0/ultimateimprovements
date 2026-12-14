package com.ultimateimprovements.listener;

import com.ultimateimprovements.command.AskCordsManager;
import com.ultimateimprovements.command.subcommands.MsgSubcommand;
import com.ultimateimprovements.command.SuicideCommand;
import com.ultimateimprovements.config.MessagesManager;
import com.ultimateimprovements.mechanics.features.omniscanner.OmniscannerManager;
import com.ultimateimprovements.util.MessageUtil;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

/**
 * Central per-player cleanup on quit.
 * <p>
 * Several subsystems keep small per-UUID entries in static maps (command
 * cooldowns, reply targets, code-panel sessions) but never dropped them
 * when the player left, so the maps grew slowly over the uptime of the
 * server. This listener gives every one of them a single quit hook.
 */
public class PlayerQuitCleanupListener implements Listener {

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        var id = event.getPlayer().getUniqueId();

        // ui-other — cancel a pending suicide so leaving never counts as one
        SuicideCommand.cancelOnQuit(id);

        // ui-essentials
        com.ultimateimprovements.command.subcommands.RtpSubcommand.cleanup(id);

        // ui-other
        MsgSubcommand.cleanup(id);
        AskCordsManager.cleanup(id);
        com.ultimateimprovements.command.ExpSplitDialogHandler.cleanup(id);

        // ui-shared
        OmniscannerManager.cleanup(id);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        var player = event.getPlayer();
        if (SuicideCommand.consumeQuitCancelNotice(player.getUniqueId())) {
            String msg = MessagesManager.getString("suicide.messages.cancelled_on_quit",
                    "<yellow>ℹ</yellow> <white>Your suicide was cancelled because you left the server.</white>");
            player.sendMessage(MessageUtil.parse(msg));
        }
    }
}
