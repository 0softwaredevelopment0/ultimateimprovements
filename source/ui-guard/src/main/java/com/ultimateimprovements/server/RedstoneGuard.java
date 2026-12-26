package com.ultimateimprovements.server;

import com.ultimateimprovements.config.MessagesManager;
import com.ultimateimprovements.core.Main;
import com.ultimateimprovements.database.DatabaseManager;
import com.ultimateimprovements.mechanics.benchmark.StressTestManager;
import com.ultimateimprovements.util.ConsoleLogger;
import com.ultimateimprovements.util.MessageUtil;
import org.bukkit.Chunk;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * RedstoneGuard — protection against redstone overload.
 * <p>
 * If the shared overload meter ({@link OverloadMeter}) stays above
 * {@code mspt_threshold} (default 50 ms) for {@code sustain_seconds}
 * (default 5 s) — the plugin takes the most active unblocked chunk and blocks
 * its redstone iterations until the chunk is released.
 * <p>
 * 🔎 ONLY chunks with real redstone activity are blocked (iterations above
 * {@code chunk_iterations_limit}, default 100) in the current tick. A chunk
 * without redstone iterations is not frozen — to not waste server resources.
 * <p>
 * ⏱ Auto-unblock: a blocked chunk is released automatically once it has been
 * blocked for {@code auto_unblock_after_seconds} (default 60) AND the current
 * MSPT is not above {@code auto_unblock_max_mspt} (default 40).
 * {@code auto_unblock_after_seconds = 0} disables the automatic release.
 * {@code /ui redstone unlock <number>} always unblocks immediately (forces it).
 * <p>
 * 🧪 Both blocking and auto-unblocking are suspended while a stress test is
 * running (the benchmark is the load source, not the players' redstone).
 * <p>
 * 📣 On blocking, all players inside that chunk are notified.
 * <p>
 * 💾 Blocked chunks are saved to the plugin DB (table {@code redstone_blocks})
 * and survive server restarts. All DB reads/writes run on a dedicated
 * single-thread executor — the main-thread tick never touches SQLite.
 */
public final class RedstoneGuard {

    private static RedstoneGuard instance;

    private static final String DB_TABLE = "redstone_blocks";

    /** Delay between DB load retries when the DB is not ready or the query failed. */
    private static final long DB_RETRY_DELAY_MS = 5_000L;

    private final Main plugin;

    private boolean enabled = true;
    private double msptThreshold = 50.0;
    private int chunkIterationsLimit = 100;
    private long autoUnblockAfterMs = 60_000L;
    private double autoUnblockMaxMspt = 40.0;
    private int sustainSeconds = 5;

    private final SustainWindow blockSustain = new SustainWindow();

    private final Map<ChunkKey, Integer> currentTickCounts = new java.util.HashMap<>();
    /** Number → blocked chunk (permanent block). */
    private final Map<Integer, BlockedChunk> blockedChunks = new LinkedHashMap<>();
    /** O(1) chunk-block check (mirror of blockedChunks). */
    private final Set<ChunkKey> blockedKeys = new HashSet<>();
    private int nextBlockNumber = 1;

    /** Dedicated single-thread executor for all SQLite work of this guard. */
    private ExecutorService dbExecutor;
    /** Flag: blocks already loaded from the DB. */
    private volatile boolean dbLoaded = false;
    /** Async load in flight. */
    private boolean dbLoading = false;
    /** Backoff: do not retry the DB load before this timestamp. */
    private long nextDbRetryAtMs = 0L;

    private RedstoneGuard(Main plugin) {
        this.plugin = plugin;
    }

    public static void init(Main plugin) {
        if (instance != null) {
            shutdown();
        }
        RedstoneGuard guard = new RedstoneGuard(plugin);
        guard.dbExecutor = Executors.newSingleThreadExecutor(r -> {
            Thread thread = new Thread(r, "UI-RedstoneGuard-DB");
            thread.setDaemon(true);
            return thread;
        });
        instance = guard;
        guard.reload();
        guard.ensureDbLoaded();
    }

    /** Stops the DB executor and clears the singleton (module disable / reload). */
    public static void shutdown() {
        RedstoneGuard current = instance;
        instance = null;
        if (current != null) {
            current.dbLoaded = false;
            current.dbLoading = false;
            if (current.dbExecutor != null) {
                // Graceful: queued persist/delete writes finish on the daemon thread.
                current.dbExecutor.shutdown();
                current.dbExecutor = null;
            }
        }
    }

    public static RedstoneGuard getInstance() {
        return instance;
    }

    public static void reload() {
        if (instance != null) {
            instance.loadConfig();
            ConsoleLogger.info("[REDSTONE_GUARD] Config reloaded (enabled=" + instance.enabled + ")");
        }
    }

    public void loadConfig() {
        FileConfiguration cfg = plugin.getConfig();
        enabled = cfg.getBoolean("redstone_guard.enabled", true);
        msptThreshold = cfg.getDouble("redstone_guard.mspt_threshold", 50.0);
        chunkIterationsLimit = Math.max(1, cfg.getInt("redstone_guard.chunk_iterations_limit", 100));
        autoUnblockAfterMs = Math.max(0L, cfg.getLong("redstone_guard.auto_unblock_after_seconds", 60L)) * 1000L;
        autoUnblockMaxMspt = cfg.getDouble("redstone_guard.auto_unblock_max_mspt", 40.0);
        sustainSeconds = Math.max(0, cfg.getInt("redstone_guard.sustain_seconds", 5));

        long cooldownMs = Math.max(0L, cfg.getLong("server_overload_warning.notify_cooldown_seconds", 30)) * 1000L;
        ServerOverloadNotify.setCooldown(ServerOverloadNotify.Channel.REDSTONE, cooldownMs);
        ServerOverloadNotify.setCooldown(ServerOverloadNotify.Channel.UNLOCK, cooldownMs);
        OverloadMeter.reloadMetric();
        blockSustain.reset();
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void recordIteration(Chunk chunk) {
        if (!enabled) {
            return;
        }
        ChunkKey key = ChunkKey.from(chunk);
        synchronized (currentTickCounts) {
            currentTickCounts.merge(key, 1, Integer::sum);
        }
    }

    public boolean isChunkBlocked(Chunk chunk) {
        if (!enabled) {
            return false;
        }
        return isKeyBlocked(ChunkKey.from(chunk));
    }

    private boolean isKeyBlocked(ChunkKey key) {
        return blockedKeys.contains(key);
    }

    /**
     * 🔎 Check «is the chunk redstone-active at all»: freeze only chunks with
     * real redstone activity (iterations above the limit). Chunks without
     * redstone iterations are not blocked — we don't waste server resources.
     */
    private boolean isRedstoneChunk(int iterations) {
        return iterations > chunkIterationsLimit;
    }

    private static boolean isStressTestActive() {
        StressTestManager manager = StressTestManager.getInstance();
        return manager != null && manager.isActive();
    }

    /**
     * Called once per tick: auto-unblocks expired chunks when calm, and blocks
     * the chunk with the most iterations once the overloaded state has been
     * held for {@code sustain_seconds}. On the following ticks the cycle
     * repeats until the load drops below the threshold.
     */
    public void tick() {
        if (!enabled) {
            // Do not keep stale iteration counts (or a partial sustain timer)
            // across a disable/enable cycle.
            synchronized (currentTickCounts) {
                currentTickCounts.clear();
            }
            blockSustain.reset();
            return;
        }
        ensureDbLoaded();

        Map<ChunkKey, Integer> snapshot;
        synchronized (currentTickCounts) {
            if (currentTickCounts.isEmpty()) {
                snapshot = null;
            } else {
                snapshot = new java.util.HashMap<>(currentTickCounts);
                currentTickCounts.clear();
            }
        }

        double mspt = OverloadMeter.currentMspt();

        // Auto-unblock runs regardless of new redstone activity: a chunk with no
        // current iterations must still be released once its time is up.
        autoUnblockExpired(mspt);

        boolean overloaded = mspt > msptThreshold && !isStressTestActive();
        boolean sustained = blockSustain.check(overloaded, System.nanoTime(),
                sustainSeconds * 1_000_000_000L);
        if (!sustained || snapshot == null || snapshot.isEmpty()) {
            return;
        }

        // The most loaded unblocked chunk (only with real redstone)
        ChunkKey hottest = null;
        int hottestIterations = 0;
        for (Map.Entry<ChunkKey, Integer> e : snapshot.entrySet()) {
            // 🔎 Without redstone iterations the chunk isn't frozen
            if (!isRedstoneChunk(e.getValue())) continue;
            if (isKeyBlocked(e.getKey())) continue;
            if (e.getValue() > hottestIterations) {
                hottestIterations = e.getValue();
                hottest = e.getKey();
            }
        }

        if (hottest == null) {
            return;
        }

        int number = nextBlockNumber++;
        BlockedChunk blocked = new BlockedChunk(number, hottest, System.currentTimeMillis(), hottestIterations);
        blockedChunks.put(number, blocked);
        blockedKeys.add(hottest);
        persistBlock(blocked); // 💾 async to the DB
        notifyChunkBlocked(mspt, hottest, number, hottestIterations);
        notifyPlayersInChunk(hottest, number); // 📣 to players inside the chunk
    }

    // =========================
    // BLOCK MANAGEMENT
    // =========================

    /**
     * Releases blocked chunks whose auto-unblock timer has expired, but only
     * while the server is calm (MSPT not above {@code auto_unblock_max_mspt}).
     * Runs every tick before the block decision so the release does not depend
     * on new redstone activity in the chunk. Suspended during a stress test.
     */
    private void autoUnblockExpired(double mspt) {
        if (autoUnblockAfterMs <= 0L || blockedChunks.isEmpty()) {
            return;
        }
        if (mspt > autoUnblockMaxMspt || isStressTestActive()) {
            return;
        }
        long now = System.currentTimeMillis();
        List<BlockedChunk> expired = null;
        for (BlockedChunk bc : blockedChunks.values()) {
            if (now - bc.blockedAtMs() >= autoUnblockAfterMs) {
                if (expired == null) expired = new ArrayList<>(1);
                expired.add(bc);
            }
        }
        if (expired == null) {
            return;
        }
        for (BlockedChunk bc : expired) {
            BlockedChunk removed = blockedChunks.remove(bc.number());
            if (removed == null) continue;
            blockedKeys.remove(removed.key);
            deleteBlock(bc.number()); // 💾 async from the DB
            ConsoleLogger.info("[REDSTONE_GUARD] Chunk #" + bc.number() + " auto-unblocked after "
                    + (autoUnblockAfterMs / 1000L) + "s: " + removed.key
                    + " (MSPT=" + String.format("%.1f", mspt) + " <= " + autoUnblockMaxMspt + ")");
            announceUnblocked(removed);
        }
    }

    /** Unblocks a chunk by number immediately (forced, ignores auto-unblock conditions). */
    public boolean unlock(int number) {
        BlockedChunk removed = blockedChunks.remove(number);
        if (removed == null) return false;
        blockedKeys.remove(removed.key);
        deleteBlock(number); // 💾 async from the DB
        ConsoleLogger.info("[REDSTONE_GUARD] Chunk #" + number + " unblocked: " + removed.key);
        announceUnblocked(removed);
        return true;
    }

    /** Notifies staff that a chunk was released (manual force or auto-unblock). */
    private void announceUnblocked(BlockedChunk removed) {
        ServerOverloadNotify.broadcast(ServerOverloadNotify.Channel.UNLOCK,
                MessageUtil.PREFIX + MessagesManager.getString(
                        "redstone_guard.chunk_unlocked",
                        "<white>Chunk </white><yellow>#%number%</yellow> <gray>(%chunk%) </gray><green>unblocked</green>")
                        .replace("%number%", String.valueOf(removed.number()))
                        .replace("%chunk%", removed.key.toString()));
    }

    /** List of all blocked chunks (in numbering order). */
    public List<BlockedChunk> getBlockedChunks() {
        ensureDbLoaded();
        return new ArrayList<>(blockedChunks.values());
    }

    public int getBlockedCount() {
        ensureDbLoaded();
        return blockedChunks.size();
    }

    // =========================
    // ALERTS
    // =========================

    private void notifyChunkBlocked(double mspt, ChunkKey key, int number, int iterations) {
        String msptText = String.format("%.1f", mspt);
        ConsoleLogger.log(
                "<red>MSPT=" + msptText
                        + " → BLOCKED CHUNK #" + number + " " + key + "</red>"
                        + " <gray>(iterations=" + iterations + ", limit " + chunkIterationsLimit + ")</gray>"
        );

        // Alert text lives in the config (messages_ru.redstone_guard / messages.redstone_guard)
        String message = MessagesManager.getString(
                        "redstone_guard.chunk_blocked",
                        "<white>MSPT </white><red>%mspt%</red> <gray>→ </gray><red>Chunk blocked </red>"
                                + "<yellow>#%number%</yellow> <gray>(%chunk%)</gray>"
                                + " <dark_gray>| /ui redstone unlock %number%</dark_gray>")
                .replace("%mspt%", msptText)
                .replace("%number%", String.valueOf(number))
                .replace("%chunk%", key.toString())
                .replace("%iterations%", String.valueOf(iterations))
                .replace("%limit%", String.valueOf(chunkIterationsLimit));
        ServerOverloadNotify.broadcast(ServerOverloadNotify.Channel.REDSTONE,
                MessageUtil.PREFIX + message);
    }

    /**
     * 📣 Notifies all players currently standing in the blocked chunk.
     */
    private void notifyPlayersInChunk(ChunkKey key, int number) {
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            if (player == null || !player.isOnline()) continue;
            if (!player.getWorld().getName().equals(key.world())) continue;
            Chunk chunk = player.getLocation().getChunk();
            if (chunk.getX() == key.x() && chunk.getZ() == key.z()) {
                player.sendMessage(MessageUtil.parse(MessagesManager.getString(
                        "redstone_guard.chunk_frozen",
                        "<red>⚠</red> <white>Your chunk </white><yellow>#%number%</yellow> <white>is frozen</white>"
                                + " <gray>(%chunk%) — redstone is disabled here because the server is overloaded.</gray>")
                        .replace("%number%", String.valueOf(number))
                        .replace("%chunk%", key.toString())));
            }
        }
    }

    // =========================
    // 💾 PERSISTENCE (plugin DB, async)
    // =========================

    /**
     * Schedules an async load of blocked chunks from the DB when connected.
     * Never blocks the main thread; retries are backed off by
     * {@link #DB_RETRY_DELAY_MS}, so an unavailable/unhealthy DB does not turn
     * into a per-tick query storm while the server is overloaded.
     */
    private void ensureDbLoaded() {
        if (dbLoaded || dbLoading) return;
        long now = System.currentTimeMillis();
        if (now < nextDbRetryAtMs) return;
        if (!DatabaseManager.isConnected()) {
            nextDbRetryAtMs = now + DB_RETRY_DELAY_MS;
            return;
        }
        ExecutorService executor = dbExecutor;
        if (executor == null || executor.isShutdown()) return;

        dbLoading = true;
        executor.execute(() -> {
            List<BlockedChunk> loaded = new ArrayList<>();
            boolean ok = false;
            String sql = "SELECT block_number, world, chunk_x, chunk_z, blocked_at, iterations FROM " + DB_TABLE;
            try (Connection con = DatabaseManager.getConnection();
                 PreparedStatement st = con.prepareStatement(sql);
                 ResultSet rs = st.executeQuery()) {
                while (rs.next()) {
                    int number = rs.getInt("block_number");
                    ChunkKey key = new ChunkKey(
                            rs.getString("world"),
                            rs.getInt("chunk_x"),
                            rs.getInt("chunk_z")
                    );
                    loaded.add(new BlockedChunk(number, key,
                            rs.getLong("blocked_at"), rs.getInt("iterations")));
                }
                ok = true;
            } catch (Exception e) {
                ConsoleLogger.warn("[REDSTONE_GUARD] Failed to load blocked chunks from DB: " + e.getMessage());
            }
            final boolean success = ok;
            BukkitSchedulerBridge.runSync(plugin, () -> onDbLoaded(success, loaded));
        });
    }

    /** Main-thread continuation of the async DB load. */
    private void onDbLoaded(boolean success, List<BlockedChunk> loaded) {
        dbLoading = false;
        if (instance != this) return;
        if (!success) {
            nextDbRetryAtMs = System.currentTimeMillis() + DB_RETRY_DELAY_MS;
            return;
        }
        int maxNumber = 0;
        for (BlockedChunk bc : loaded) {
            // Merge instead of replacing: a chunk blocked while the async load
            // was in flight must not be lost.
            if (!blockedKeys.contains(bc.key())) {
                blockedChunks.put(bc.number(), bc);
                blockedKeys.add(bc.key());
            }
            if (bc.number() > maxNumber) maxNumber = bc.number();
        }
        nextBlockNumber = Math.max(nextBlockNumber, maxNumber + 1);
        dbLoaded = true;
        ConsoleLogger.info("[REDSTONE_GUARD] Loaded " + blockedChunks.size()
                + " blocked chunk(s) from DB (next #" + nextBlockNumber + ")");
    }

    /** Saves a block to the DB asynchronously (ordering preserved by the single-thread executor). */
    private void persistBlock(BlockedChunk bc) {
        if (!DatabaseManager.isConnected()) return;
        ExecutorService executor = dbExecutor;
        if (executor == null || executor.isShutdown()) return;
        executor.execute(() -> {
            String sql = "INSERT OR REPLACE INTO " + DB_TABLE
                    + " (block_number, world, chunk_x, chunk_z, blocked_at, iterations) VALUES (?, ?, ?, ?, ?, ?)";
            try (Connection con = DatabaseManager.getConnection();
                 PreparedStatement st = con.prepareStatement(sql)) {
                st.setInt(1, bc.number());
                st.setString(2, bc.key().world());
                st.setInt(3, bc.key().x());
                st.setInt(4, bc.key().z());
                st.setLong(5, bc.blockedAtMs());
                st.setInt(6, bc.iterations());
                st.executeUpdate();
            } catch (Exception e) {
                ConsoleLogger.warn("[REDSTONE_GUARD] Failed to save block #" + bc.number()
                        + " to DB: " + e.getMessage());
            }
        });
    }

    /** Removes a block from the DB asynchronously. */
    private void deleteBlock(int number) {
        if (!DatabaseManager.isConnected()) return;
        ExecutorService executor = dbExecutor;
        if (executor == null || executor.isShutdown()) return;
        executor.execute(() -> {
            String sql = "DELETE FROM " + DB_TABLE + " WHERE block_number = ?";
            try (Connection con = DatabaseManager.getConnection();
                 PreparedStatement st = con.prepareStatement(sql)) {
                st.setInt(1, number);
                st.executeUpdate();
            } catch (Exception e) {
                ConsoleLogger.warn("[REDSTONE_GUARD] Failed to delete block #" + number
                        + " from DB: " + e.getMessage());
            }
        });
    }

    /** Tiny indirection so the DB callback uses the scheduler without importing Bukkit in tests. */
    private static final class BukkitSchedulerBridge {
        private static void runSync(Main plugin, Runnable task) {
            try {
                org.bukkit.Bukkit.getScheduler().runTask(plugin, task);
            } catch (Exception ignored) {
                // Plugin already disabled — drop the callback.
            }
        }
    }

    // =========================
    // DATA
    // =========================

    public record BlockedChunk(int number, ChunkKey key, long blockedAtMs, int iterations) {}

    public record ChunkKey(String world, int x, int z) {

        public static ChunkKey from(Chunk chunk) {
            return new ChunkKey(
                    chunk.getWorld().getName(),
                    chunk.getX(),
                    chunk.getZ()
            );
        }

        /** Chunk center coordinates (for teleportation). */
        public int centerX() { return x * 16 + 8; }
        public int centerZ() { return z * 16 + 8; }

        @Override
        public String toString() {
            return world + ":" + x + "," + z;
        }
    }
}
