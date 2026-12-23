package com.ultimateimprovements.energy.generation.reactor;

import org.bukkit.Location;
import org.bukkit.Particle;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Pressure-driven roof vent for the Dark Fusion Reactor.
 * <p>
 * The plume is purely visual: it is driven by the shield pressure
 * ({@code shieldPress}, the {@code P} value in MPa on the DFC signs) and has no
 * effect on pressure, temperature, energy or radiation. The caller is
 * responsible for the viewer gate ({@link ReactorDisplay#tickVisual()} already
 * checks {@code reactor.particle_view_distance} before calling this).
 * <p>
 * The vent sits on the central top bulb at {@code (0, -1, 0)} relative to the
 * anchor; its top face is the anchor's air cell, so the plume starts just above
 * the roof.
 */
public final class ReactorVent {

    /** Base horizontal spread at zero intensity before the config multiplier. */
    private static final double BASE_SPREAD = 0.05;
    private static final double SPREAD_PER_INTENSITY = 0.18;

    /** Fractional particles carried between ticks. */
    private double emissionAccumulator;

    /**
     * Normalizes the shield pressure to {@code 0..1} over the configured vent
     * range. A range with {@code max <= min} is treated as a hard step so a
     * broken config cannot divide by zero.
     */
    public static double intensity(double pressure, double min, double max) {
        if (max <= min) {
            return pressure >= max ? 1.0 : 0.0;
        }
        double t = (pressure - min) / (max - min);
        if (t <= 0) return 0.0;
        if (t >= 1) return 1.0;
        return t;
    }

    /**
     * Particle mix at intensity {@code t}. Weights are normalized to sum to 1.
     * White smoke and cloud puffs are always present; the campfire signal
     * column ramps in from {@code signalStart} to {@code signalFull}, and large
     * smoke from {@code largeStart} to {@code largeFull}.
     */
    static Weights weights(double t, Tuning tuning) {
        double clamped = Math.max(0.0, Math.min(1.0, t));
        double signal = tuning.signalWeight()
                * smoothstep(tuning.signalStart(), tuning.signalFull(), clamped);
        double large = tuning.largeWeight()
                * smoothstep(tuning.largeStart(), tuning.largeFull(), clamped);
        double total = tuning.whiteWeight() + tuning.cloudWeight() + signal + large;
        if (total <= 0) {
            return new Weights(1.0, 0.0, 0.0, 0.0);
        }
        return new Weights(
                tuning.whiteWeight() / total,
                tuning.cloudWeight() / total,
                signal / total,
                large / total
        );
    }

    /** Emits the vent plume for this tick. Call only while a viewer is nearby. */
    public void tick(Location base, double pressure) {
        if (base == null || base.getWorld() == null) {
            emissionAccumulator = 0;
            return;
        }

        ReactorConfig cfg = ReactorConfig.getInstance();
        double t = intensity(pressure, cfg.getVentPressureMin(), cfg.getVentPressureMax());
        int particlesPerSec = cfg.getVentParticlesPerSec();
        if (t <= 0 || particlesPerSec <= 0) {
            emissionAccumulator = 0;
            return;
        }

        emissionAccumulator += particlesPerSec * t / 20.0;
        int count = (int) emissionAccumulator;
        if (count <= 0) return;

        emissionAccumulator -= count;
        count = Math.min(count, cfg.getVentMaxParticlesPerTick());

        Tuning tuning = new Tuning(
                cfg.getVentWhiteWeight(),
                cfg.getVentCloudWeight(),
                cfg.getVentSignalWeight(),
                cfg.getVentLargeWeight(),
                cfg.getVentSignalStart(),
                cfg.getVentSignalFull(),
                cfg.getVentLargeStart(),
                cfg.getVentLargeFull()
        );
        Weights weights = weights(t, tuning);
        Location vent = base.clone().add(0.5, 0.05, 0.5);
        double spread = (BASE_SPREAD + SPREAD_PER_INTENSITY * t) * cfg.getVentSpreadMultiplier();
        double riseMultiplier = cfg.getVentRiseMultiplier();

        for (int i = 0; i < count; i++) {
            Particle particle = pick(weights);
            vent.getWorld().spawnParticle(
                    particle,
                    vent,
                    1,
                    spread, 0.02, spread,
                    riseSpeed(particle, t) * riseMultiplier
            );
        }
    }

    private static Particle pick(Weights weights) {
        double roll = ThreadLocalRandom.current().nextDouble();
        if (roll < weights.white()) return Particle.WHITE_SMOKE;
        roll -= weights.white();
        if (roll < weights.cloud()) return Particle.CLOUD;
        roll -= weights.cloud();
        if (roll < weights.signal()) return Particle.CAMPFIRE_SIGNAL_SMOKE;
        return Particle.LARGE_SMOKE;
    }

    private static double riseSpeed(Particle particle, double t) {
        if (particle == Particle.CAMPFIRE_SIGNAL_SMOKE) return 0.08 + 0.22 * t;
        if (particle == Particle.LARGE_SMOKE) return 0.03 + 0.05 * t;
        if (particle == Particle.CLOUD) return 0.02 + 0.12 * t;
        return 0.03 + 0.17 * t;
    }

    private static double smoothstep(double edge0, double edge1, double x) {
        if (edge1 <= edge0) return x >= edge1 ? 1.0 : 0.0;
        double u = Math.max(0.0, Math.min(1.0, (x - edge0) / (edge1 - edge0)));
        return u * u * (3.0 - 2.0 * u);
    }

    /** Normalized particle mix for one intensity value. */
    record Weights(double white, double cloud, double signal, double large) {
        double total() {
            return white + cloud + signal + large;
        }
    }

    /** Configurable layer weights and smoothstep thresholds. */
    record Tuning(
            double whiteWeight,
            double cloudWeight,
            double signalWeight,
            double largeWeight,
            double signalStart,
            double signalFull,
            double largeStart,
            double largeFull
    ) {
    }
}
