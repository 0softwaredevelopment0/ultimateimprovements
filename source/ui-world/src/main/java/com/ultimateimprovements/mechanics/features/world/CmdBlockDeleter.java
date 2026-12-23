package com.ultimateimprovements.mechanics.features.world;

import com.ultimateimprovements.core.Main;
import com.ultimateimprovements.database.StateStore;
import com.ultimateimprovements.util.ConsoleLogger;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.scheduler.BukkitTask;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Deferred command-block deletion used by {@code /ui cmdblock delete -t}.
 * <p>
 * A deletion is stored as one <b>batch</b> (a single {@code #N} entry or the
 * expanded {@code all}/{@code -w} selection), so a mass deletion produces one
 * completion notification instead of one per block. Batches are persisted in
 * {@code ui_state} and re-armed after a restart (overdue batches run at once).
 * <p>
 * Only command blocks are ever removed: if the block at the stored position is
 * no longer a command block, it is left untouched and reported as skipped.
 */
public final class CmdBlockDeleter {

    private static final String KEY_PREFIX = "delete" + CmdBlockSupport.SEP;
    private static final String TARGET_FIELD = "\u0002";
    private static final String TARGET_SEPARATOR = ";";

    private static Main plugin;
    private static final Map<String, PendingBatch> PENDING = new ConcurrentHashMap<>();
    private static final Map<String, BukkitTask> TASKS = new ConcurrentHashMap<>();

    private CmdBlockDeleter() {}

    /** One command-block position. World is the Bukkit world name. */
    public record Target(String world, int x, int y, int z) {}

    /** A persisted batch of blocks that will be deleted at {@code executeAt}. */
    public record PendingBatch(String id, List<Target> targets, long executeAt, String requester) {}

    /** Outcome of an immediate deletion. */
    public record Result(int removed, int skipped) {}

    // =========================
    // LIFECYCLE
    // =========================

    /** Cancels stale tasks, re-arms persisted batches and keeps the service ready. */
    public static void register(Main plugin) {
        shutdown();
        CmdBlockDeleter.plugin = plugin;
        restore();
    }

    /** Cancels runtime tasks only; persisted batches stay in the DB. */
    public static void shutdown() {
        for (BukkitTask task : TASKS.values()) task.cancel();
        TASKS.clear();
        PENDING.clear();
        plugin = null;
    }

    private static void restore() {
        Map<String, String> rows = StateStore.getAll(CmdBlockSupport.STATE_NAMESPACE);
        int restored = 0;
        for (Map.Entry<String, String> row : rows.entrySet()) {
            if (!row.getKey().startsWith(KEY_PREFIX)) continue;
            PendingBatch batch = parse(row.getKey().substring(KEY_PREFIX.length()), row.getValue());
            if (batch == null) continue;
            arm(batch);
            restored++;
        }
        if (restored > 0) {
            ConsoleLogger.info("[CmdBlockDeleter] Restored " + restored
                    + " pending deletion batch(es) from the database.");
        }
    }

    // =========================
    // PUBLIC API
    // =========================

    /** Cancels pending batches overlapping the given targets, preserving their other blocks. */
    public static void cancelForTargets(List<Target> targets) {
        detachTargets(targets);
    }

    /** Deletes the given blocks immediately and forgets them in the active list. */
    public static Result deleteNow(List<Target> targets) {
        List<Target> unique = deduplicate(targets);
        int removed = 0;
        int skipped = 0;

        for (Target target : unique) {
            World world = Bukkit.getWorld(target.world());
            if (world == null) {
                skipped++;
                CmdBlockTracker.forget(target.world(), target.x(), target.y(), target.z());
                continue;
            }

            Block block = world.getBlockAt(target.x(), target.y(), target.z());
            if (CmdBlockTracker.isCommandBlock(block)) {
                block.setType(org.bukkit.Material.AIR, true);
                removed++;
            } else {
                skipped++;
            }
            CmdBlockTracker.forget(target.world(), target.x(), target.y(), target.z());
        }

        if (removed > 0) {
            ConsoleLogger.info("[CmdBlockDeleter] Deleted " + removed
                    + " command block(s) immediately" + (skipped > 0 ? " (" + skipped + " skipped)" : "") + ".");
        }
        return new Result(removed, skipped);
    }

    /**
     * Schedules one batch after the delay and returns its absolute execution
     * time. The requester is notified when the batch completes.
     */
    public static long schedule(List<Target> targets, long delayMs, String requester) {
        List<Target> unique = deduplicate(targets);
        detachTargets(unique);

        long executeAt = System.currentTimeMillis() + delayMs;
        PendingBatch batch = new PendingBatch(UUID.randomUUID().toString(),
                List.copyOf(unique), executeAt, requester);
        persist(batch);
        arm(batch);

        ConsoleLogger.info("[CmdBlockDeleter] Scheduled deletion of " + unique.size()
                + " command block(s) at " + CmdBlockSupport.formatTime(executeAt)
                + " requested by " + requester + ".");
        return executeAt;
    }

    /** Total number of blocks waiting in scheduled deletion batches. */
    public static int pendingBlockCount() {
        int total = 0;
        for (PendingBatch batch : PENDING.values()) total += batch.targets().size();
        return total;
    }

    /** Snapshot of pending batches, soonest first. */
    public static List<PendingBatch> pendingBatches() {
        List<PendingBatch> result = new ArrayList<>(PENDING.values());
        result.sort((a, b) -> Long.compare(a.executeAt(), b.executeAt()));
        return result;
    }

    // =========================
    // OVERLAP HANDLING
    // =========================

    /**
     * Removes the given targets from existing pending batches. A batch that
     * loses only part of its blocks is re-scheduled with the remainder and its
     * original time/requester, so a new {@code #N} delete cannot silently
     * cancel the other blocks of an earlier {@code all} deletion.
     */
    private static void detachTargets(List<Target> targets) {
        if (targets.isEmpty() || PENDING.isEmpty()) return;
        LinkedHashSet<String> keys = new LinkedHashSet<>();
        for (Target target : targets) keys.add(key(target));

        List<PendingBatch> snapshot = new ArrayList<>(PENDING.values());
        for (PendingBatch batch : snapshot) {
            List<Target> remaining = new ArrayList<>();
            boolean intersects = false;
            for (Target target : batch.targets()) {
                if (keys.contains(key(target))) {
                    intersects = true;
                } else {
                    remaining.add(target);
                }
            }
            if (!intersects) continue;

            cancelBatch(batch.id());
            if (!remaining.isEmpty()) {
                PendingBatch replacement = new PendingBatch(UUID.randomUUID().toString(),
                        List.copyOf(remaining), batch.executeAt(), batch.requester());
                persist(replacement);
                arm(replacement);
            }
        }
    }

    // =========================
    // EXECUTION
    // =========================

    private static void arm(PendingBatch batch) {
        if (plugin == null) return;
        long delayMs = Math.max(50L, batch.executeAt() - System.currentTimeMillis());
        BukkitTask task = Bukkit.getScheduler().runTaskLater(plugin, () -> execute(batch.id()),
                Math.max(1L, delayMs / 50L));
        PENDING.put(batch.id(), batch);
        TASKS.put(batch.id(), task);
    }

    private static void execute(String id) {
        PendingBatch batch = PENDING.remove(id);
        TASKS.remove(id);
        if (batch == null) return;

        StateStore.remove(CmdBlockSupport.STATE_NAMESPACE, KEY_PREFIX + id);
        Result result = deleteNow(batch.targets());

        String message = "<green>✔</green> <white>Scheduled deletion completed: </white><yellow>"
                + result.removed() + "</yellow><white> command block(s) removed</white>";
        if (result.skipped() > 0) {
            message += " <dark_gray>(<white>" + result.skipped()
                    + "</white> skipped — no longer a command block)</dark_gray>";
        }
        message += " <dark_gray>(" + batch.targets().size() + " targeted).</dark_gray>";
        CmdBlockSupport.notifyRequester(batch.requester(), message);
    }

    private static void cancelBatch(String id) {
        BukkitTask task = TASKS.remove(id);
        if (task != null) task.cancel();
        PENDING.remove(id);
        StateStore.remove(CmdBlockSupport.STATE_NAMESPACE, KEY_PREFIX + id);
    }

    // =========================
    // PERSISTENCE
    // =========================

    private static void persist(PendingBatch batch) {
        StateStore.put(CmdBlockSupport.STATE_NAMESPACE, KEY_PREFIX + batch.id(),
                encode(batch));
    }

    private static String encode(PendingBatch batch) {
        StringBuilder targets = new StringBuilder();
        for (Target target : batch.targets()) {
            if (targets.length() > 0) targets.append(TARGET_SEPARATOR);
            targets.append(Base64.getUrlEncoder().withoutPadding()
                            .encodeToString(target.world().getBytes(StandardCharsets.UTF_8)))
                    .append(TARGET_FIELD).append(target.x())
                    .append(TARGET_FIELD).append(target.y())
                    .append(TARGET_FIELD).append(target.z());
        }
        return batch.executeAt() + CmdBlockSupport.SEP + batch.requester()
                + CmdBlockSupport.SEP + targets;
    }

    private static PendingBatch parse(String id, String raw) {
        if (id == null || id.isBlank() || raw == null || raw.isEmpty()) return null;
        String[] parts = raw.split(CmdBlockSupport.SEP, -1);
        if (parts.length < 3) return null;

        try {
            long executeAt = Long.parseLong(parts[0]);
            String requester = parts[1];
            List<Target> targets = new ArrayList<>();
            if (!parts[2].isBlank()) {
                for (String encoded : parts[2].split(TARGET_SEPARATOR)) {
                    String[] fields = encoded.split(TARGET_FIELD, -1);
                    if (fields.length != 4) continue;
                    String world = new String(Base64.getUrlDecoder().decode(fields[0]),
                            StandardCharsets.UTF_8);
                    targets.add(new Target(world,
                            Integer.parseInt(fields[1]),
                            Integer.parseInt(fields[2]),
                            Integer.parseInt(fields[3])));
                }
            }
            if (targets.isEmpty()) return null;
            return new PendingBatch(id, List.copyOf(targets), executeAt, requester);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    // =========================
    // HELPERS
    // =========================

    private static List<Target> deduplicate(List<Target> targets) {
        LinkedHashMap<String, Target> unique = new LinkedHashMap<>();
        for (Target target : targets) unique.putIfAbsent(key(target), target);
        return new ArrayList<>(unique.values());
    }

    private static String key(Target target) {
        return target.world() + CmdBlockSupport.SEP + target.x()
                + CmdBlockSupport.SEP + target.y() + CmdBlockSupport.SEP + target.z();
    }
}
