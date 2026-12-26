package com.ultimateimprovements.mechanics.benchmark;

import org.bukkit.Location;

/**
 * One load generator of a stress-test run. Lifecycle (all on the main thread
 * unless stated):
 * <ol>
 *   <li>{@link #start(Location)} — validate only; MUST NOT modify the world
 *       yet (called before the warmup so the baseline stays clean); may throw,
 *       the manager then reports the failure and rolls back;</li>
 *   <li>{@link #begin()} — called once the warmup is over; world changes /
 *       async preparation start here (a generator may finish preparing
 *       asynchronously and report {@link #isReady()} == false meanwhile);</li>
 *   <li>{@link #tick()} — one load cycle, called every
 *       {@code stresstest.interval_ticks} once {@link #isReady()} is true;</li>
 *   <li>{@link #stopSlice(int)} — incremental cleanup, called once per tick
 *       while the manager is in its STOPPING phase; {@link #isStopped()}
 *       reports when the cleanup is finished. {@link #stop()} is the immediate
 *       full-cleanup fallback used on module disable / plugin shutdown.</li>
 * </ol>
 * {@link #work()} reports the amount of load actually produced. {@link #failure()}
 * lets an asynchronous preparation report an error to the manager.
 */
public interface StressLoad {

    /** Validates and reserves the generator around the given anchor (no world changes). */
    void start(Location anchor) throws Exception;

    /** Starts producing/preparing the load once the warmup is over. */
    default void begin() throws Exception {}

    /** @return true when the generator is ready for {@link #tick()} (false while preparing async) */
    default boolean isReady() {
        return true;
    }

    /** @return an error message when asynchronous preparation failed, otherwise null */
    default String failure() {
        return null;
    }

    /** Produces one load cycle. */
    void tick() throws Exception;

    /** Immediate full cleanup (idempotent; used on shutdown / as the base of stopSlice). */
    void stop();

    /** Incremental cleanup step: performs up to {@code budget} units of cleanup work. */
    default void stopSlice(int budget) {
        stop();
    }

    /** @return true once the cleanup started by {@link #stopSlice(int)} / {@link #stop()} is complete */
    default boolean isStopped() {
        return true;
    }

    /** @return load units produced since the run started */
    long work();
}
