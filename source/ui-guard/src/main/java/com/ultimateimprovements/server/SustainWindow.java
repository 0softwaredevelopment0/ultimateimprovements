package com.ultimateimprovements.server;

/**
 * Pure helper: reports whether a condition has been continuously true for at
 * least a required duration. Used as the "sustain window" for remediation
 * actions (entity kill, redstone block, stress-test abort) so a single spike
 * or GC pause never triggers them.
 */
public final class SustainWindow {

    private long sinceNanos = -1L;

    /**
     * Feeds the current condition state.
     *
     * @param condition     whether the condition holds on this tick
     * @param nowNanos      monotonic timestamp (e.g. {@link System#nanoTime()})
     * @param requiredNanos required continuous duration in nanoseconds
     *                      ({@code <= 0} = fire immediately, no tracking)
     * @return true once the condition has held for the required duration
     */
    public boolean check(boolean condition, long nowNanos, long requiredNanos) {
        if (!condition) {
            sinceNanos = -1L;
            return false;
        }
        if (requiredNanos <= 0L) {
            sinceNanos = -1L;
            return true;
        }
        if (sinceNanos < 0L) sinceNanos = nowNanos;
        return nowNanos - sinceNanos >= requiredNanos;
    }

    /** How long the condition has been continuously true (0 when not held). */
    public long heldNanos(long nowNanos) {
        return sinceNanos < 0L ? 0L : Math.max(0L, nowNanos - sinceNanos);
    }

    /** Clears the tracked duration. */
    public void reset() {
        sinceNanos = -1L;
    }
}
