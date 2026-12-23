package com.ultimateimprovements.command;

import com.ultimateimprovements.command.subcommands.ExpSplitSubcommand;
import com.ultimateimprovements.core.Main;
import com.ultimateimprovements.util.ConsoleLogger;
import com.ultimateimprovements.util.MessageUtil;
import io.papermc.paper.connection.PlayerGameConnection;
import io.papermc.paper.event.player.PlayerCustomClickEvent;
import net.kyori.adventure.key.Key;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

/**
 * ExpSplitDialogHandler — confirmation flow for {@code /ui expsplit -t all}.
 * <p>
 * Every mass split is confirmed through {@link ExpSplitConfirmDialogScreen},
 * with or without {@code -l}. The flow:
 * <ul>
 *   <li><b>✔ Confirm</b> — the pending request is consumed and
 *       {@link ExpSplitSubcommand#runAll} executes the split.</li>
 *   <li><b>❌ Cancel</b> — the pending request is dropped and a chat line
 *       reports the abort.</li>
 *   <li><b>No answer</b> — after {@code expsplit.confirm_timeout_seconds}
 *       (default 15 s) the dialog is closed and the split is aborted with a
 *       chat notification. Closing the dialog with Escape ends up here too,
 *       because the client never reports that close.</li>
 * </ul>
 * Clicks are matched by a per-player pending entry carrying a generation id, so
 * a stale timeout can never abort a newer request.
 */
public final class ExpSplitDialogHandler implements Listener {

    private static final Key CONFIRM_KEY = Key.key("ultimateimprovements", "expsplit_confirm_all");
    private static final Key CANCEL_KEY = Key.key("ultimateimprovements", "expsplit_cancel_all");

    private static final String DEF_CANCELLED =
            "<gray>✦ Experience split aborted.</gray>";
    private static final String DEF_TIMEOUT =
            "<red>⌛ The confirmation expired — the experience split was aborted.</red>";
    private static final String DEF_EXPIRED =
            "<red>❌ This confirmation is no longer valid — the experience split was aborted.</red>";

    /** Pending confirmation of one player ({@code maxLevel} may be null). */
    private record Pending(long id, Integer maxLevel) {}

    private static final Map<UUID, Pending> PENDING = new HashMap<>();
    private static final AtomicLong SEQUENCE = new AtomicLong();

    private ExpSplitDialogHandler() {}

    /**
     * Opens the confirmation dialog and arms the timeout.
     *
     * @param player   the executor
     * @param maxLevel the {@code -l} value, or {@code null}
     */
    public static void begin(Player player, Integer maxLevel) {
        long id = SEQUENCE.incrementAndGet();
        PENDING.put(player.getUniqueId(), new Pending(id, maxLevel));

        int seconds = timeoutSeconds();
        ExpSplitConfirmDialogScreen.open(player, maxLevel, seconds);

        Bukkit.getScheduler().runTaskLater(Main.getInstance(),
                () -> expire(player.getUniqueId(), id, seconds), seconds * 20L);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onCustomClick(PlayerCustomClickEvent event) {
        Key identifier = event.getIdentifier();

        Player player = getPlayerFromConnection(event);
        if (player == null) return;

        // ─── ❌ Cancel ───
        if (identifier.equals(CANCEL_KEY)) {
            Pending pending = PENDING.remove(player.getUniqueId());
            ExpSplitConfirmDialogScreen.close(player);
            player.sendMessage(MessageUtil.parse(
                    raw(pending == null ? "confirm_expired" : "confirm_cancelled",
                            pending == null ? DEF_EXPIRED : DEF_CANCELLED)));
            ConsoleLogger.info("[ExpSplitDialog] " + player.getName() + " aborted the -t all split.");
            return;
        }

        // ─── ✔ Confirm ───
        if (!identifier.equals(CONFIRM_KEY)) return;

        Pending pending = PENDING.remove(player.getUniqueId());
        ExpSplitConfirmDialogScreen.close(player);
        if (pending == null) {
            player.sendMessage(MessageUtil.parse(raw("confirm_expired", DEF_EXPIRED)));
            ConsoleLogger.info("[ExpSplitDialog] " + player.getName()
                    + " clicked a stale confirmation — aborted.");
            return;
        }

        ConsoleLogger.info("[ExpSplitDialog] " + player.getName()
                + " confirmed the -t all split (maxLevel=" + pending.maxLevel() + ").");
        ExpSplitSubcommand.runAll(player, pending.maxLevel());
    }

    /** Drops a pending confirmation when the player quits. */
    public static void cleanup(UUID playerId) {
        PENDING.remove(playerId);
    }

    /** Aborts a request after the configured timeout, unless it was replaced or answered. */
    private static void expire(UUID playerId, long id, int seconds) {
        Pending pending = PENDING.get(playerId);
        if (pending == null || pending.id() != id) return;
        PENDING.remove(playerId);

        Player player = Bukkit.getPlayer(playerId);
        if (player == null || !player.isOnline()) return;
        ExpSplitConfirmDialogScreen.close(player);
        player.sendMessage(MessageUtil.parse(raw("confirm_timeout", DEF_TIMEOUT)));
        ConsoleLogger.info("[ExpSplitDialog] " + player.getName()
                + " did not confirm the -t all split within " + seconds + "s — aborted.");
    }

    /** Seconds before an unanswered confirmation is aborted (min 1). */
    private static int timeoutSeconds() {
        return Math.max(1, Main.getInstance().getConfig()
                .getInt("expsplit.confirm_timeout_seconds", 15));
    }

    /** Reads {@code messages.expsplit.<key>} for the active language. */
    private static String raw(String key, String def) {
        return MessageUtil.raw("expsplit." + key, def);
    }

    /** Gets the Bukkit Player from a PlayerCustomClickEvent via PlayerGameConnection. */
    private static Player getPlayerFromConnection(PlayerCustomClickEvent event) {
        if (event.getCommonConnection() instanceof PlayerGameConnection gameConn) {
            return gameConn.getPlayer();
        }
        ConsoleLogger.warn("[ExpSplitDialog] Could not get Player from event connection");
        return null;
    }

    /** Registers the listener in the plugin. */
    public static void register(org.bukkit.plugin.Plugin plugin) {
        Bukkit.getPluginManager().registerEvents(new ExpSplitDialogHandler(), plugin);
        ConsoleLogger.info("[ExpSplitDialog] ExpSplitDialogHandler registered");
    }
}
