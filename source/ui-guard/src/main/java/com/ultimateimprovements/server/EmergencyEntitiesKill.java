package com.ultimateimprovements.server;

import com.ultimateimprovements.config.MessagesManager;
import com.ultimateimprovements.core.Main;
import com.ultimateimprovements.mechanics.benchmark.StressTestManager;
import com.ultimateimprovements.util.ConsoleLogger;
import com.ultimateimprovements.util.MessageUtil;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * EmergencyEntitiesKill — unified entity cleanup mechanic on overload.
 * <p>
 * Trigger conditions (checked once per second):
 * <ul>
 *   <li>average MSPT is strictly greater than {@code mspt_threshold} (default 50 ms), and</li>
 *   <li>at least one chunk in the configured worlds has strictly more than
 *       {@code chunk_entity_limit} non-player entities (default 500).</li>
 * </ul>
 * When both conditions are met the server waits for the longer of
 * {@code sustain_seconds} (default 5 s, the shared sustain-window model) and
 * {@code start_delay_seconds} (default 5 s) before acting; if they stop being
 * met during that wait the countdown is cancelled. The procedure then works in
 * steps separated by {@code delay_ticks} (default 20 ticks): each step takes
 * the chunk with the most entities and removes every entity of the most common
 * non-player type in that chunk. The procedure ends as soon as the conditions
 * are no longer met. Everything is suspended while a stress test is running
 * (the benchmark is the load source, not the players' entities).
 * <p>
 * MSPT comes from the shared {@link OverloadMeter} (5-second average by default).
 */
public class EmergencyEntitiesKill extends BukkitRunnable {

    /** How often the trigger conditions are re-evaluated (ticks). */
    private static final int CHECK_INTERVAL_TICKS = 20;

    private boolean enabled = true;
    private double msptThreshold = 50.0;
    private int chunkEntityLimit = 500;
    private int delayTicks = 20;
    private int startDelaySeconds = 5;
    private int sustainSeconds = 5;
    private Set<String> killWorlds = null;
    private boolean logEnabled = true;
    private boolean broadcastToAll = false;
    private long cooldownMs = 30_000L;

    private static EmergencyEntitiesKill instance;

    // State machine (main thread only).
    private long tickCounter = 0L;
    private long lastCheckTick = Long.MIN_VALUE / 2;
    private boolean waitingForStart = false;
    private int waitTicksLeft = 0;
    private boolean procedureActive = false;
    private long nextStepTick = 0L;

    public EmergencyEntitiesKill() {
        instance = this;
        reloadConfig();
    }

    public static void reload() {
        if (instance != null) {
            instance.reloadConfig();
            ConsoleLogger.info("[EMERGENCY_KILL] Config reloaded (enabled=" + instance.enabled + ")");
        }
    }

    public void reloadConfig() {
        var cfg = Main.getInstance().getConfig();
        enabled = cfg.getBoolean("emergency_entity_kill.enabled", true);
        msptThreshold = cfg.getDouble("emergency_entity_kill.mspt_threshold", 50.0);
        chunkEntityLimit = Math.max(1, cfg.getInt("emergency_entity_kill.chunk_entity_limit", 500));
        delayTicks = Math.max(1, cfg.getInt("emergency_entity_kill.delay_ticks", 20));
        startDelaySeconds = Math.max(0, cfg.getInt("emergency_entity_kill.start_delay_seconds", 5));
        sustainSeconds = Math.max(0, cfg.getInt("emergency_entity_kill.sustain_seconds", 5));
        List<String> worlds = cfg.getStringList("emergency_entity_kill.kill_worlds");
        if (worlds.isEmpty()) {
            killWorlds = null;
        } else {
            killWorlds = worlds.stream()
                    .map(s -> s.toLowerCase(java.util.Locale.ROOT))
                    .collect(Collectors.toSet());
        }
        logEnabled = cfg.getBoolean("emergency_entity_kill.log", true);
        broadcastToAll = cfg.getBoolean("emergency_entity_kill.broadcast_to_all", false);
        cooldownMs = cfg.getLong("emergency_entity_kill.notification_cooldown_ms", 30_000L);
        ServerOverloadNotify.setCooldown(ServerOverloadNotify.Channel.ENTITY_KILL, cooldownMs);
        OverloadMeter.reloadMetric();
    }

    private static final class ChunkCount {
        final Chunk chunk;
        int count;

        ChunkCount(Chunk chunk, int count) {
            this.chunk = chunk;
            this.count = count;
        }
    }

    private record ChunkRef(UUID worldId, int x, int z) {}

    @Override
    public void run() {
        if (!enabled) {
            resetProcedure();
            return;
        }
        tickCounter++;

        if (procedureActive) {
            if (tickCounter >= nextStepTick) {
                nextStepTick = tickCounter + delayTicks;
                performProcedureStep();
            }
            return;
        }

        if (waitingForStart) {
            if (tickCounter - lastCheckTick >= CHECK_INTERVAL_TICKS) {
                lastCheckTick = tickCounter;
                if (!conditionsMet()) {
                    // The server calmed down during the countdown — cancel it.
                    waitingForStart = false;
                    waitTicksLeft = 0;
                    return;
                }
            }
            waitTicksLeft--;
            if (waitTicksLeft <= 0) {
                waitingForStart = false;
                startProcedure();
            }
            return;
        }

        if (tickCounter - lastCheckTick >= CHECK_INTERVAL_TICKS) {
            lastCheckTick = tickCounter;
            if (conditionsMet()) {
                int wait = Math.max(startDelaySeconds, sustainSeconds) * 20;
                if (wait <= 0) {
                    startProcedure();
                } else {
                    waitingForStart = true;
                    waitTicksLeft = wait;
                }
            }
        }
    }

    private void startProcedure() {
        procedureActive = true;
        nextStepTick = tickCounter + delayTicks;
        performProcedureStep();
    }

    private void resetProcedure() {
        waitingForStart = false;
        waitTicksLeft = 0;
        procedureActive = false;
    }

    private void endProcedure() {
        procedureActive = false;
        waitingForStart = false;
        waitTicksLeft = 0;
    }

    private static boolean isStressTestActive() {
        StressTestManager manager = StressTestManager.getInstance();
        return manager != null && manager.isActive();
    }

    /** Both trigger conditions: MSPT strictly above the threshold and some chunk above the entity limit. */
    private boolean conditionsMet() {
        if (isStressTestActive()) return false;
        double mspt = OverloadMeter.currentMspt();
        if (!(mspt > msptThreshold)) return false;
        return !findOverloadedChunks().isEmpty();
    }

    private List<World> getRelevantWorlds() {
        List<World> allWorlds = Bukkit.getWorlds();
        if (killWorlds == null || killWorlds.isEmpty()) {
            return allWorlds;
        }
        return allWorlds.stream()
                .filter(w -> killWorlds.contains(w.getName().toLowerCase(java.util.Locale.ROOT)))
                .collect(Collectors.toList());
    }

    /**
     * Counts non-player entities per chunk and returns the chunks whose count
     * exceeds {@code chunk_entity_limit}, biggest first.
     */
    private List<ChunkCount> findOverloadedChunks() {
        Map<ChunkRef, ChunkCount> counts = new HashMap<>();
        for (World world : getRelevantWorlds()) {
            for (Entity entity : world.getEntities()) {
                if (entity instanceof Player) continue;
                if (!entity.isValid()) continue;
                Location loc = entity.getLocation();
                Chunk chunk = loc.getChunk();
                ChunkRef ref = new ChunkRef(world.getUID(), chunk.getX(), chunk.getZ());
                ChunkCount cc = counts.get(ref);
                if (cc == null) {
                    counts.put(ref, new ChunkCount(chunk, 1));
                } else {
                    cc.count++;
                }
            }
        }
        List<ChunkCount> result = new ArrayList<>();
        for (ChunkCount cc : counts.values()) {
            if (cc.count > chunkEntityLimit) {
                result.add(cc);
            }
        }
        result.sort(Comparator
                .comparingInt((ChunkCount cc) -> cc.count).reversed()
                .thenComparing(cc -> cc.chunk.getWorld().getName())
                .thenComparingInt(cc -> cc.chunk.getX())
                .thenComparingInt(cc -> cc.chunk.getZ()));
        return result;
    }

    /** One cleanup step: most populated overloaded chunk, most common non-player type in it. */
    private void performProcedureStep() {
        if (isStressTestActive()) {
            endProcedure();
            return;
        }
        double mspt = OverloadMeter.currentMspt();
        if (!(mspt > msptThreshold)) {
            endProcedure();
            return;
        }
        List<ChunkCount> overloaded = findOverloadedChunks();
        if (overloaded.isEmpty()) {
            endProcedure();
            return;
        }
        Chunk chunk = overloaded.get(0).chunk;

        Map<EntityType, Integer> typeCounts = new HashMap<>();
        for (Entity entity : chunk.getEntities()) {
            if (entity instanceof Player) continue;
            if (!entity.isValid()) continue;
            typeCounts.merge(entity.getType(), 1, Integer::sum);
        }
        EntityType topType = null;
        int maxCount = 0;
        for (Map.Entry<EntityType, Integer> e : typeCounts.entrySet()) {
            int count = e.getValue();
            if (count > maxCount
                    || (count == maxCount && topType != null
                        && e.getKey().name().compareTo(topType.name()) < 0)) {
                maxCount = count;
                topType = e.getKey();
            }
        }
        if (topType == null) {
            return;
        }

        int removed = 0;
        for (Entity entity : chunk.getEntities()) {
            if (entity instanceof Player) continue;
            if (!entity.isValid()) continue;
            if (entity.getType() == topType) {
                entity.remove();
                removed++;
            }
        }

        if (logEnabled) {
            ConsoleLogger.log(
                    "<yellow>Removed " + removed + " " + topType.name()
                            + " from chunk " + chunk.getX() + "," + chunk.getZ()
                            + " (" + chunk.getWorld().getName() + ", "
                            + overloaded.get(0).count + " entities, MSPT="
                            + String.format("%.1f", mspt) + ")</yellow>"
            );
        }

        announceRemoved(removed, topType.name(), mspt);
    }

    private void announceRemoved(int removed, String typeName, double mspt) {
        String message = MessageUtil.PREFIX + MessagesManager.getString(
                "emergency_entity_kill.entity_removed",
                "<white>Removed </white><yellow>%count% </yellow><white>%type%</white>"
                        + " <gray>(MSPT </gray><red>%mspt%</red><gray>)</gray>")
                .replace("%count%", String.valueOf(removed))
                .replace("%type%", typeName)
                .replace("%mspt%", String.format("%.1f", mspt));

        if (broadcastToAll) {
            ServerOverloadNotify.broadcastAll(ServerOverloadNotify.Channel.ENTITY_KILL, message, cooldownMs);
        } else {
            ServerOverloadNotify.broadcast(ServerOverloadNotify.Channel.ENTITY_KILL, message, cooldownMs);
        }
    }
}
