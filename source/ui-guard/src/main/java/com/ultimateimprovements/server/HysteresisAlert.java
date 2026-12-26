package com.ultimateimprovements.server;

/**
 * Pure helper for an advisory alert level with recovery hysteresis.
 * <p>
 * Rising edge: returns true on the first evaluation where the threshold is
 * crossed. The alert stays active until the value has been below the clear
 * threshold (threshold minus hysteresis) continuously for the recovery time,
 * so an MSPT oscillating around the threshold cannot re-alert repeatedly.
 */
public final class HysteresisAlert {

    private boolean active = false;
    private long calmSinceNanos = -1L;

    /**
     * Feeds the current state.
     *
     * @param overThreshold  value is at/above the alert threshold
     * @param belowClear     value is below the clear threshold (threshold - hysteresis)
     * @param nowNanos       monotonic timestamp
     * @param recoveryNanos  continuous calm time before the alert clears
     * @return true exactly on the tick the alert fires (rising edge)
     */
    public boolean update(boolean overThreshold, boolean belowClear, long nowNanos, long recoveryNanos) {
        if (overThreshold) {
            calmSinceNanos = -1L;
            if (!active) {
                active = true;
                return true;
            }
            return false;
        }
        if (active) {
            if (belowClear) {
                if (calmSinceNanos < 0L) calmSinceNanos = nowNanos;
                if (recoveryNanos <= 0L || nowNanos - calmSinceNanos >= recoveryNanos) {
                    active = false;
                    calmSinceNanos = -1L;
                }
            } else {
                calmSinceNanos = -1L;
            }
        }
        return false;
    }

    /** Whether this alert level is currently active. */
    public boolean isActive() {
        return active;
    }

    /** Clears the alert state. */
    public void reset() {
        active = false;
        calmSinceNanos = -1L;
    }
}
