package com.ultimateimprovements.mechanics.features.world;

import com.ultimateimprovements.core.Main;
import com.ultimateimprovements.util.ConsoleLogger;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.command.BlockCommandSender;
import org.bukkit.command.CommandSender;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.server.ServerCommandEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks <b>active command blocks</b> — command blocks that have executed
 * their command within the last {@link #ACTIVE_WINDOW_MS} (1 minute).
 * <p>
 * {@code /ui cmdblock list} shows them as a paged chat list (like
 * {@code /ui help}): each entry is numbered ({@code #1}, {@code #2}, ...) with
 * the world and coordinates, sorted by most recent execution. The coordinates
 * are clickable and run {@code /tp <x> <y> <z>}.
 * <p>
 * The same tracker backs {@code /ui cmdblock delete}: deleting an entry breaks
 * the command block in the world and forgets it immediately, and an active
 * {@link CmdBlockBreaker} cancels command-block execution before the tracker
 * ever sees it (a blocked execution is not "active").
 */
public final class CmdBlockTracker implements Listener {

    /** A command block counts as "active" if it executed within this window. */
    private static final long ACTIVE_WINDOW_MS = 60_000L;

    /** Command blocks per page. */
    static final int PER_PAGE = 8;

    /** Block position key → last execution time (epoch ms). */
    private static final Map<BlockKey, Long> LAST_EXEC = new ConcurrentHashMap<>();

    private CmdBlockTracker() {}

    /** Immutable position key (world name + integer block coordinates). */
    private record BlockKey(String world, int x, int y, int z) {}

    // =========================
    // TRACKING
    // =========================

    @EventHandler(priority = EventPriority.MONITOR)
    public void onServerCommand(ServerCommandEvent e) {
        // The breaker cancels command-block execution; a cancelled command did
        // not run, so it must not appear in the active list.
        if (e.isCancelled()) return;
        if (!(e.getSender() instanceof BlockCommandSender sender)) return;
        LAST_EXEC.put(new BlockKey(sender.getBlock().getWorld().getName(),
                        sender.getBlock().getX(),
                        sender.getBlock().getY(),
                        sender.getBlock().getZ()),
                System.currentTimeMillis());
    }

    // =========================
    // ACTIVE LIST
    // =========================

    /** Active command block entry. */
    public record ActiveCmdBlock(String world, int x, int y, int z, long lastExecMs) {}

    /** Returns active command blocks (executed within the window), most recent first. */
    public static List<ActiveCmdBlock> getActive() {
        long now = System.currentTimeMillis();

        // Lazy cleanup of stale entries
        LAST_EXEC.entrySet().removeIf(e -> now - e.getValue() > ACTIVE_WINDOW_MS);

        List<ActiveCmdBlock> result = new ArrayList<>();
        for (Map.Entry<BlockKey, Long> e : LAST_EXEC.entrySet()) {
            BlockKey key = e.getKey();
            result.add(new ActiveCmdBlock(key.world(), key.x(), key.y(), key.z(), e.getValue()));
        }
        result.sort(Comparator.comparingLong(ActiveCmdBlock::lastExecMs).reversed());
        return result;
    }

    /** Number of currently active command blocks (same window as {@link #getActive()}). */
    public static int activeCount() {
        return getActive().size();
    }

    /** Removes one block from the active list (after it was deleted or left behind). */
    public static void forget(String world, int x, int y, int z) {
        LAST_EXEC.remove(new BlockKey(world, x, y, z));
    }

    /** True for every command-block material (impulse, chain and repeating). */
    public static boolean isCommandBlock(Block block) {
        return block != null && isCommandBlock(block.getType());
    }

    /** True for every command-block material (impulse, chain and repeating). */
    public static boolean isCommandBlock(Material material) {
        return material == Material.COMMAND_BLOCK
                || material == Material.CHAIN_COMMAND_BLOCK
                || material == Material.REPEATING_COMMAND_BLOCK;
    }

    // =========================
    // REGISTRATION
    // =========================

    public static void register(Main plugin) {
        plugin.getServer().getPluginManager().registerEvents(new CmdBlockTracker(), plugin);
        ConsoleLogger.info("[CmdBlockTracker] Registered (tracks active command blocks).");
    }

    /** Kept for call sites that used to invoke the old static display directly. */
    public static boolean execute(CommandSender sender, String[] args) {
        return CmdBlockSubcommand.execute(sender, args);
    }
}
