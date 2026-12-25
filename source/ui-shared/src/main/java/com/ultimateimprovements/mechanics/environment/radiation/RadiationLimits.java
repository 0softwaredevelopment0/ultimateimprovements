package com.ultimateimprovements.mechanics.environment.radiation;

/**
 * Pure soft/hard radiation limit math shared by {@link RadiationManager}
 * and unit tests.
 *
 * <p>Soft limit: every normal radiation increase is multiplied by
 * {@code clamp((2 * soft - current) / soft, 0, 1)} so it is reduced by 1% for
 * each 1% the current radiation is above the soft limit and blocked completely
 * at {@code 2 * soft}. The stored dose (and therefore the dosimeter) always
 * reflects the real post-reduction value.</p>
 *
 * <p>Hard limit: stored radiation is clamped to the hard limit everywhere.</p>
 */
public final class RadiationLimits {

    public static final double DEFAULT_SOFT_LIMIT = 10000.0;
    public static final double DEFAULT_HARD_LIMIT = 20000.0;

    private RadiationLimits() {}

    /**
     * Fraction of an incoming increase that passes the soft limit at the given
     * current radiation: 1.0 at or below {@code softLimit}, 0.5 at
     * {@code 1.5 * softLimit}, 0.25 at {@code 1.75 * softLimit} and 0.0 at or
     * above {@code 2 * softLimit}.
     */
    public static double softLimitMultiplier(double currentRadiation, double softLimit) {
        if (!Double.isFinite(softLimit) || softLimit <= 0.0) return 1.0;
        if (!(currentRadiation > softLimit)) return 1.0;
        double factor = 1.0 - (currentRadiation - softLimit) / softLimit;
        if (!Double.isFinite(factor) || factor <= 0.0) return 0.0;
        return Math.min(1.0, factor);
    }

    /** Effective increase after the soft-limit reduction (before the hard cap). */
    public static double applySoftLimit(double currentRadiation, double incoming, double softLimit) {
        if (!(incoming > 0.0)) return 0.0;
        return incoming * softLimitMultiplier(currentRadiation, softLimit);
    }

    /** Clamps stored radiation to {@code [0, hardLimit]}. */
    public static double clamp(double value, double hardLimit) {
        double nonNegative = Math.max(0.0, value);
        if (!Double.isFinite(hardLimit) || hardLimit <= 0.0) return nonNegative;
        return Math.min(nonNegative, hardLimit);
    }

    /** True when {@code target} exceeds a positive hard limit. */
    public static boolean exceedsHardLimit(double target, double hardLimit) {
        return Double.isFinite(hardLimit) && hardLimit > 0.0 && target > hardLimit;
    }
}
