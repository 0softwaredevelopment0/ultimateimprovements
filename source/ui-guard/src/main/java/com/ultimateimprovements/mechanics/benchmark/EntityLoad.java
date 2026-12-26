package com.ultimateimprovements.mechanics.benchmark;

import com.ultimateimprovements.core.Main;
import com.ultimateimprovements.util.ConsoleLogger;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Mob;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/**
 * {@code entity} load — repeated spawning of entities around the anchor.
 * <p>
 * Measures the cost of entity creation (PDC, tracker registration) plus the
 * steady-state cost of ticking AI, collision and entity tracking once the
 * {@code stresstest.max_entities} cap is reached. Every spawned entity is
 * tagged with the {@link #MARKER} PDC key so leftovers can be swept after a
 * crash ({@link #sweepAllWorlds()}) and are always removed by {@link #stop()} /
 * {@link #stopSlice(int)}. Spawned entities are invulnerable (no death, no
 * loot) and do not despawn.
 * <p>
 * Only entity types listed in {@code stresstest.allowed_entity_types} (default:
 * passive animals COW, SHEEP, PIG, CHICKEN) may be spawned — dangerous types
 * such as WITHER, PRIMED_TNT or LIGHTNING_BOLT are rejected and fall back to
 * an allowed type with a warning. Cleanup is sliced across ticks by
 * {@link #stopSlice(int)}.
 */
public final class EntityLoad implements StressLoad {

    /** PDC marker on every entity spawned by a stress test (namespace "ui"). */
    public static final NamespacedKey MARKER = new NamespacedKey("ui", "stresstest");

    /** Safe default allow-list (passive only). */
    private static final List<String> DEFAULT_ALLOWED = List.of("COW", "SHEEP", "PIG", "CHICKEN");

    private final StressPower power;
    private final List<Entity> spawned = new ArrayList<>();

    private Location anchor;
    private EntityType entityType;
    private int maxEntities;
    private int perCycle;
    private long work;
    private boolean capReported;
    private boolean stopped;
    private String failure;

    public EntityLoad(StressPower power) {
        this.power = power;
    }

    @Override
    public void start(Location anchor) {
        if (anchor == null || anchor.getWorld() == null) {
            throw new IllegalStateException("no world to spawn entities in");
        }
        this.anchor = anchor;
        this.entityType = resolveEntityType();
        this.maxEntities = Math.max(1, StressTestManager.cfg().getInt("stresstest.max_entities", 2000));
        this.perCycle = power.multiplier();
        this.stopped = false;
        this.failure = null;
    }

    @Override
    public void tick() {
        if (stopped || anchor == null || entityType == null) return;
        World world = anchor.getWorld();
        for (int i = 0; i < perCycle; i++) {
            pruneDead();
            if (spawned.size() >= maxEntities) {
                if (!capReported) {
                    capReported = true;
                    ConsoleLogger.warn("[StressTest] entity cap reached (" + maxEntities
                            + ", stresstest.max_entities) — spawning paused, ticking load continues.");
                }
                return;
            }
            Location spot = anchor.clone().add(
                    ThreadLocalRandom.current().nextDouble(-2.5, 2.5),
                    0.5D,
                    ThreadLocalRandom.current().nextDouble(-2.5, 2.5));
            Entity entity = world.spawnEntity(spot, entityType);
            entity.getPersistentDataContainer().set(MARKER, PersistentDataType.BYTE, (byte) 1);
            // Drop-abuse protection: test entities are invulnerable (no death,
            // no loot for players hitting them mid-run) and never despawn on
            // their own. stop()/stopSlice() REMOVE them via remove(), which
            // produces no drops and no death animation.
            entity.setInvulnerable(true);
            if (entity instanceof Mob mob) {
                mob.setRemoveWhenFarAway(false);
                mob.setPersistent(true);
            }
            spawned.add(entity);
            work++;
        }
    }

    @Override
    public void stopSlice(int budget) {
        if (stopped) return;
        int perCall = Math.max(1, budget);
        int removed = 0;
        while (!spawned.isEmpty() && removed < perCall) {
            Entity entity = spawned.remove(spawned.size() - 1);
            removed++;
            try {
                if (!entity.isDead()) {
                    entity.remove();
                }
            } catch (Throwable ignored) {
                // The entity may already be gone (world unloading, plugin kill).
            }
        }
        if (spawned.isEmpty()) {
            capReported = false;
            stopped = true;
        }
    }

    @Override
    public void stop() {
        for (Entity entity : spawned) {
            try {
                if (!entity.isDead()) {
                    entity.remove();
                }
            } catch (Throwable ignored) {
                // The entity may already be gone (world unloading, plugin kill).
            }
        }
        spawned.clear();
        capReported = false;
        stopped = true;
    }

    @Override
    public boolean isStopped() {
        return stopped;
    }

    @Override
    public String failure() {
        return failure;
    }

    @Override
    public long work() {
        return work;
    }

    /**
     * Drops references to entities that actually died or were removed by
     * someone else. Deliberately uses {@link Entity#isDead()} and NOT
     * {@code isValid()}: an entity in an unloaded chunk is not valid but is
     * still alive — dropping it here would leak it (nothing would remove it
     * in {@link #stop()}) and silently free cap space for new spawns, so the
     * real entity count could exceed {@code stresstest.max_entities}.
     */
    private void pruneDead() {
        spawned.removeIf(Entity::isDead);
    }

    /**
     * Resolves the configured entity type against the allow-list
     * ({@code stresstest.allowed_entity_types}, passive-only defaults). Unknown
     * or disallowed types fall back to COW (or the first allowed type) with a
     * warning.
     */
    private static EntityType resolveEntityType() {
        Set<EntityType> allowed = new LinkedHashSet<>();
        List<String> rawAllowed = StressTestManager.cfg()
                .getStringList("stresstest.allowed_entity_types");
        if (rawAllowed.isEmpty()) rawAllowed = DEFAULT_ALLOWED;
        for (String raw : rawAllowed) {
            EntityType type = parseType(raw);
            if (type != null) allowed.add(type);
        }
        if (allowed.isEmpty()) {
            for (String raw : DEFAULT_ALLOWED) {
                EntityType type = parseType(raw);
                if (type != null) allowed.add(type);
            }
        }
        EntityType fallback = allowed.contains(EntityType.COW) ? EntityType.COW : allowed.iterator().next();

        String raw = StressTestManager.cfg().getString("stresstest.entity_type", "COW");
        EntityType type = parseType(raw);
        if (type != null && allowed.contains(type)) {
            return type;
        }
        ConsoleLogger.warn("[StressTest] Entity type '" + raw
                + "' is unknown or not in stresstest.allowed_entity_types — falling back to "
                + fallback.name() + ".");
        return fallback;
    }

    private static EntityType parseType(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            return EntityType.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    /**
     * Removes every leftover stress-test entity in all loaded worlds.
     * Needed after a crash or a hard kill, when {@link #stop()} never ran.
     *
     * @return how many entities were removed
     */
    static int sweepAllWorlds() {
        int removed = 0;
        for (World world : Main.getInstance().getServer().getWorlds()) {
            for (Entity entity : new ArrayList<>(world.getEntities())) {
                try {
                    if (entity.getPersistentDataContainer().has(MARKER, PersistentDataType.BYTE)) {
                        entity.remove();
                        removed++;
                    }
                } catch (Throwable ignored) {
                    // Exotic entity implementations may not expose a PDC.
                }
            }
        }
        return removed;
    }
}
