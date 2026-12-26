package com.ultimateimprovements.mechanics.benchmark;

import com.ultimateimprovements.database.StateStore;
import com.ultimateimprovements.util.ConsoleLogger;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.List;

/**
 * {@code block} load — chain block updates.
 * <p>
 * Builds a stone platform above the anchor and toggles a full layer of redstone
 * dust on top of it between {@code REDSTONE_WIRE} and {@code AIR} every cycle.
 * Each placement/removal recalculates the connections of the neighbouring dust,
 * which is exactly the cascading {@code neighborChanged} traffic this type is
 * meant to measure.
 * <p>
 * Safety rules:
 * <ul>
 *   <li><b>Air-only footprint</b>: {@link #start(Location)} refuses to run
 *       unless all cells of both target layers (Y+8 and Y+9, {@code side × side})
 *       are air — the test never rewrites terrain or builds. World changes only
 *       happen in {@link #begin()}, i.e. after the warmup baseline is complete.</li>
 *   <li><b>Snapshot before edit</b>: both layers are snapshotted and the
 *       snapshot is persisted to the DB asynchronously BEFORE the first block
 *       is modified; the platform is built only after that write succeeds.</li>
 *   <li><b>Ownership-aware restore</b>: clean-up only restores cells that still
 *       hold what the generator placed (stone on the platform layer, dust or
 *       air on the dust layer) or already match the snapshot. Cells changed by
 *       players in the meantime are left untouched and logged — player edits
 *       are never overwritten. The same policy is used by the crash-recovery
 *       restore of a leftover region at startup.</li>
 *   <li><b>Sliced cleanup</b>: {@link #stopSlice(int)} restores up to
 *       {@code budget} cells per tick; the chunks are pinned with plugin chunk
 *       tickets until the restore is complete.</li>
 * </ul>
 */
public final class BlockLoad implements StressLoad {

    /** Vertical gap between the anchor and the platform (keeps the test off the player). */
    private static final int HEIGHT_OFFSET = 8;

    /** DB namespace of the leftover-region record. */
    private static final String DB_NAMESPACE = "stresstest";
    /** DB key of the leftover-region record. */
    private static final String DB_KEY = "block_region";

    private record Snapshot(int x, int y, int z, BlockData data) {}

    private final StressPower power;
    private final List<Snapshot> snapshot = new ArrayList<>();
    private final List<int[]> pinnedChunks = new ArrayList<>();

    private World world;
    private int x0;
    private int y0;
    private int z0;
    private int side;
    private boolean dustPlaced;
    private long work;

    // Lifecycle state machine.
    private boolean started;     // start() validated the footprint
    private boolean preparing;   // begin() is persisting the snapshot asynchronously
    private boolean ready;       // platform built, tick() may load
    private boolean stopped;
    private String failure;

    private int restoreCursor;
    private int restoreFailures;
    private int restoreSkipped;

    public BlockLoad(StressPower power) {
        this.power = power;
    }

    // ============================================================
    // LIFECYCLE
    // ============================================================

    @Override
    public void start(Location anchor) throws Exception {
        if (anchor == null || anchor.getWorld() == null) {
            throw new IllegalStateException("no world to run the block test in");
        }
        world = anchor.getWorld();
        side = sideFor(power);
        x0 = anchor.getBlockX() - side / 2;
        z0 = anchor.getBlockZ() - side / 2;
        y0 = anchor.getBlockY() + HEIGHT_OFFSET;
        y0 = Math.max(world.getMinHeight() + 1, Math.min(y0, world.getMaxHeight() - 2));

        // Air-only footprint: refuse to touch anything that is not air.
        for (int dx = 0; dx < side; dx++) {
            for (int dz = 0; dz < side; dz++) {
                for (int layer = 0; layer < 2; layer++) {
                    Block block = world.getBlockAt(x0 + dx, y0 + layer, z0 + dz);
                    if (!block.getType().isAir()) {
                        throw new IllegalStateException("target region "
                                + side + "x" + side + " at "
                                + world.getName() + " " + x0 + "," + y0 + "," + z0
                                + " is not empty (block " + block.getType()
                                + " at " + block.getX() + "," + block.getY() + "," + block.getZ()
                                + ") — choose a clear area above builds");
                    }
                }
            }
        }
        started = true;
        stopped = false;
    }

    @Override
    public void begin() throws Exception {
        if (!started || stopped) return;
        if (world == null) throw new IllegalStateException("no world to run the block test in");

        // 1. Snapshot both layers BEFORE touching anything. Re-check the
        //    air-only rule: the world may have changed during the warmup.
        snapshot.clear();
        for (int dx = 0; dx < side; dx++) {
            for (int dz = 0; dz < side; dz++) {
                for (int layer = 0; layer < 2; layer++) {
                    Block block = world.getBlockAt(x0 + dx, y0 + layer, z0 + dz);
                    BlockData data = block.getBlockData();
                    if (!data.getMaterial().isAir()) {
                        snapshot.clear();
                        throw new IllegalStateException("target region " + side + "x" + side
                                + " at " + world.getName() + " " + x0 + "," + y0 + "," + z0
                                + " is no longer empty (block " + data.getMaterial()
                                + " at " + block.getX() + "," + block.getY() + "," + block.getZ()
                                + ") — choose a clear area above builds");
                    }
                    snapshot.add(new Snapshot(block.getX(), block.getY(), block.getZ(), data));
                }
            }
        }

        // 2. Persist the snapshot asynchronously BEFORE the first modification.
        final String payload = buildRegionRecord();
        Plugin owner = StressTestManager.ownerPlugin();
        preparing = true;
        Bukkit.getScheduler().runTaskAsynchronously(owner, () -> {
            boolean ok;
            try {
                StateStore.put(DB_NAMESPACE, DB_KEY, payload);
                ok = true;
            } catch (Throwable t) {
                ConsoleLogger.warn("[StressTest] Failed to persist the block snapshot: " + t);
                ok = false;
            }
            final boolean success = ok;
            try {
                Bukkit.getScheduler().runTask(owner, () -> onPersisted(success));
            } catch (Throwable ignored) {
                // Plugin disabled while the write was in flight.
            }
        });
    }

    /** Main-thread continuation after the snapshot write: pin chunks and build the platform. */
    private void onPersisted(boolean success) {
        preparing = false;
        if (stopped) {
            // The run was stopped while the snapshot was being written — clean the record.
            if (success) scheduleRecordDelete();
            return;
        }
        if (!success) {
            failure = "could not persist the block snapshot — the world was not modified";
            return;
        }
        if (world == null) {
            failure = "world is no longer available";
            return;
        }

        // 3. Pin the affected chunks so the modified state always stays in memory.
        Plugin owner = StressTestManager.ownerPlugin();
        int minCx = x0 >> 4;
        int maxCx = (x0 + side - 1) >> 4;
        int minCz = z0 >> 4;
        int maxCz = (z0 + side - 1) >> 4;
        for (int cx = minCx; cx <= maxCx; cx++) {
            for (int cz = minCz; cz <= maxCz; cz++) {
                world.addPluginChunkTicket(cx, cz, owner);
                pinnedChunks.add(new int[]{cx, cz});
            }
        }

        // 4. Build the platform, then lay the initial dust layer.
        for (int dx = 0; dx < side; dx++) {
            for (int dz = 0; dz < side; dz++) {
                world.getBlockAt(x0 + dx, y0, z0 + dz).setType(Material.STONE, false);
            }
        }
        for (int dx = 0; dx < side; dx++) {
            for (int dz = 0; dz < side; dz++) {
                world.getBlockAt(x0 + dx, y0 + 1, z0 + dz).setType(Material.REDSTONE_WIRE, false);
            }
        }
        dustPlaced = true;
        ready = true;
        ConsoleLogger.info("[StressTest] block region: " + side + "x" + side + " at "
                + world.getName() + " " + x0 + "," + y0 + "," + z0 + " (chunks pinned: "
                + pinnedChunks.size() + ")");
    }

    @Override
    public boolean isReady() {
        return ready;
    }

    @Override
    public String failure() {
        return failure;
    }

    @Override
    public void tick() {
        if (!started || !ready || stopped || world == null) return;
        Material target = dustPlaced ? Material.AIR : Material.REDSTONE_WIRE;
        for (int dx = 0; dx < side; dx++) {
            for (int dz = 0; dz < side; dz++) {
                // applyPhysics = true: the update cascades to the neighbours
                world.getBlockAt(x0 + dx, y0 + 1, z0 + dz).setType(target, true);
                work++;
            }
        }
        dustPlaced = !dustPlaced;
    }

    @Override
    public void stopSlice(int budget) {
        if (stopped) return;
        if (!ready) {
            // Never touched the world (still preparing or begin() never ran).
            stopped = true;
            snapshot.clear();
            pinnedChunks.clear();
            return;
        }
        if (world == null) {
            finishRestore();
            return;
        }

        int perCall = Math.max(1, budget);
        int processed = 0;
        while (restoreCursor < snapshot.size() && processed < perCall) {
            Snapshot saved = snapshot.get(restoreCursor++);
            processed++;
            try {
                Block block = world.getBlockAt(saved.x(), saved.y(), saved.z());
                BlockData current = block.getBlockData();
                if (current.matches(saved.data())) {
                    continue; // already back to the original state
                }
                int layer = saved.y() - y0;
                Material expected = layer == 0
                        ? Material.STONE
                        : (dustPlaced ? Material.REDSTONE_WIRE : Material.AIR);
                if (current.getMaterial() == expected) {
                    block.setBlockData(saved.data(), false);
                } else {
                    // A player changed this cell during the run — never overwrite edits.
                    restoreSkipped++;
                    ConsoleLogger.info("[StressTest] Left block at " + saved.x() + ","
                            + saved.y() + "," + saved.z() + " untouched (modified by a player: "
                            + current.getMaterial() + ")");
                }
            } catch (Throwable t) {
                restoreFailures++;
                ConsoleLogger.warn("[StressTest] Failed to restore block " + saved.x() + ","
                        + saved.y() + "," + saved.z() + ": " + t.getMessage());
            }
        }

        if (restoreCursor >= snapshot.size()) {
            finishRestore();
        }
    }

    private void finishRestore() {
        if (restoreFailures == 0) {
            scheduleRecordDelete();
        } else {
            // The DB record stays, so the next startup retries the restore.
            ConsoleLogger.warn("[StressTest] " + restoreFailures + " block(s) failed to restore"
                    + " — the DB record is kept and retried at the next startup.");
        }
        if (restoreSkipped > 0) {
            ConsoleLogger.info("[StressTest] " + restoreSkipped
                    + " block(s) inside the test region were modified by players and were left as-is.");
        }
        Plugin owner = StressTestManager.ownerPlugin();
        if (world != null) {
            for (int[] chunk : pinnedChunks) {
                try {
                    world.removePluginChunkTicket(chunk[0], chunk[1], owner);
                } catch (Throwable ignored) {
                    // The world may already be closing during a full shutdown.
                }
            }
        }
        snapshot.clear();
        pinnedChunks.clear();
        ready = false;
        stopped = true;
        world = null;
    }

    @Override
    public void stop() {
        while (!stopped) {
            stopSlice(Integer.MAX_VALUE);
            if (preparing) {
                // Snapshot write still in flight: callback cleans the record.
                stopped = true;
                snapshot.clear();
            }
        }
    }

    @Override
    public boolean isStopped() {
        return stopped;
    }

    @Override
    public long work() {
        return work;
    }

    private static void scheduleRecordDelete() {
        Plugin owner = StressTestManager.ownerPlugin();
        try {
            Bukkit.getScheduler().runTaskAsynchronously(owner, () -> {
                try {
                    StateStore.remove(DB_NAMESPACE, DB_KEY);
                } catch (Throwable t) {
                    ConsoleLogger.warn("[StressTest] Failed to clear the block-region record: " + t);
                }
            });
        } catch (Throwable ignored) {
            // Plugin already disabled.
        }
    }

    // ============================================================
    // CRASH-RECOVERY RECORD (DB)
    // ============================================================

    /** Builds the persisted region record: header + one line per block. */
    private String buildRegionRecord() {
        StringBuilder sb = new StringBuilder(64 + snapshot.size() * 48);
        sb.append(world.getName()).append(';')
                .append(x0).append(';').append(y0).append(';').append(z0).append(';')
                .append(side).append('\n');
        for (Snapshot saved : snapshot) {
            sb.append(saved.x()).append(',').append(saved.y()).append(',').append(saved.z())
                    .append('=').append(saved.data().getAsString()).append('\n');
        }
        return sb.toString();
    }

    /** Parsed leftover-region record, restored incrementally by the startup sweep. */
    static final class LeftoverRestore {
        final World world;
        final int y0;
        final int side;
        final List<Snapshot> entries;
        int cursor;
        int restored;
        int skipped;
        int failed;
        boolean done;

        LeftoverRestore(World world, int y0, int side, List<Snapshot> entries) {
            this.world = world;
            this.y0 = y0;
            this.side = side;
            this.entries = entries;
        }
    }

    /**
     * Parses a leftover region record. Returns null (and drops the record) when
     * the record is malformed or references an unknown world.
     */
    static LeftoverRestore parseLeftoverRestore(String payload) {
        if (payload == null || payload.isBlank()) return null;
        String[] lines = payload.split("\n");
        String[] header = lines[0].split(";");
        if (header.length < 5) {
            ConsoleLogger.warn("[StressTest] Leftover block-region record is malformed — dropping it.");
            scheduleRecordDelete();
            return null;
        }
        World regionWorld = Bukkit.getWorld(header[0]);
        if (regionWorld == null) {
            ConsoleLogger.warn("[StressTest] Leftover block-region record references unknown world '"
                    + header[0] + "' — dropping it.");
            scheduleRecordDelete();
            return null;
        }
        int regionY0;
        int regionSide;
        try {
            regionY0 = Integer.parseInt(header[2]);
            regionSide = Integer.parseInt(header[4]);
        } catch (NumberFormatException ex) {
            ConsoleLogger.warn("[StressTest] Leftover block-region record has an invalid header — dropping it.");
            scheduleRecordDelete();
            return null;
        }
        List<Snapshot> entries = new ArrayList<>();
        for (int i = 1; i < lines.length; i++) {
            String line = lines[i];
            if (line.isBlank()) continue;
            int eq = line.indexOf('=');
            if (eq <= 0) continue;
            String[] xyz = line.substring(0, eq).split(",");
            if (xyz.length < 3) continue;
            try {
                int x = Integer.parseInt(xyz[0]);
                int y = Integer.parseInt(xyz[1]);
                int z = Integer.parseInt(xyz[2]);
                BlockData data = Bukkit.createBlockData(line.substring(eq + 1));
                entries.add(new Snapshot(x, y, z, data));
            } catch (Throwable t) {
                ConsoleLogger.warn("[StressTest] Skipping malformed leftover-block line: " + t.getMessage());
            }
        }
        return new LeftoverRestore(regionWorld, regionY0, regionSide, entries);
    }

    /**
     * Restores up to {@code budget} leftover cells with the same ownership-aware
     * policy as {@link #stopSlice(int)}: cells already matching the snapshot are
     * skipped; platform-layer cells are restored only if they still hold STONE
     * and dust-layer cells only if they still hold REDSTONE_WIRE or AIR; any
     * other cell (a player's block) is left untouched.
     *
     * @return true when the restore is complete
     */
    static boolean stepLeftoverRestore(LeftoverRestore restore, int budget) {
        if (restore == null) return true;
        if (restore.done) return true;
        int perCall = Math.max(1, budget);
        int processed = 0;
        while (restore.cursor < restore.entries.size() && processed < perCall) {
            Snapshot saved = restore.entries.get(restore.cursor++);
            processed++;
            try {
                Block block = restore.world.getBlockAt(saved.x(), saved.y(), saved.z());
                BlockData current = block.getBlockData();
                if (current.matches(saved.data())) {
                    restore.restored++;
                    continue;
                }
                int layer = saved.y() - restore.y0;
                boolean owned = layer == 0
                        ? current.getMaterial() == Material.STONE
                        : current.getMaterial() == Material.REDSTONE_WIRE
                          || current.getMaterial() == Material.AIR;
                if (owned) {
                    block.setBlockData(saved.data(), false);
                    restore.restored++;
                } else {
                    restore.skipped++;
                    ConsoleLogger.info("[StressTest] Leftover restore skipped block " + saved.x() + ","
                            + saved.y() + "," + saved.z() + " (modified by a player: "
                            + current.getMaterial() + ")");
                }
            } catch (Throwable t) {
                restore.failed++;
                ConsoleLogger.warn("[StressTest] Failed to restore leftover block at "
                        + saved.x() + "," + saved.y() + "," + saved.z() + ": " + t.getMessage());
            }
        }
        if (restore.cursor >= restore.entries.size()) {
            restore.done = true;
            if (restore.failed == 0) {
                scheduleRecordDelete();
            } else {
                ConsoleLogger.warn("[StressTest] Leftover block-region restore had " + restore.failed
                        + " failure(s) — the DB record is kept and retried at the next startup.");
            }
            ConsoleLogger.info("[StressTest] Restored " + restore.restored
                    + " block(s) of a region left by a crashed stress test"
                    + (restore.skipped > 0 ? " (" + restore.skipped + " player-modified cell(s) left as-is)" : "")
                    + ".");
        }
        return restore.done;
    }

    /** Region edge length (blocks) for a power level. */
    private static int sideFor(StressPower power) {
        return switch (power) {
            case MINIMAL -> 4;
            case LOW -> 8;
            case MODERATE -> 12;
            case HIGH -> 16;
            case MAX -> 24;
        };
    }
}
