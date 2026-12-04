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

    /** Maximum particles emitted in one server tick, so a bad config cannot spike. */
    private static final int MAX_PARTICLES_PER_TICK = 40;

    private static final double WHITE_WEIGHT = 0.55;
    private static final double CLOUD_WEIGHT = 0.25;
    private static final double SIGNAL_WEIGHT = 0.30;
    private static final double LARGE_WEIGHT = 0.30;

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
     * column ramps in from mid pressure and large smoke only near the top.
     */
    static Weights weights(double t) {
        double clamped = Math.max(0.0, Math.min(1.0, t));
        double signal = SIGNAL_WEIGHT * smoothstep(0.15, 0.85, clamped);
        double large = LARGE_WEIGHT * smoothstep(0.50, 1.0, clamped);
        double total = WHITE_WEIGHT + CLOUD_WEIGHT + signal + large;
        return new Weights(
                WHITE_WEIGHT / total,
                CLOUD_WEIGHT / total,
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
        count = Math.min(count, MAX_PARTICLES_PER_TICK);

        Weights weights = weights(t);
        Location vent = base.clone().add(0.5, 0.05, 0.5);
        double spread = 0.05 + 0.18 * t;

        for (int i = 0; i < count; i++) {
            Particle particle = pick(weights);
            vent.getWorld().spawnParticle(
                    particle,
                    vent,
                    1,
                    spread, 0.02, spread,
                    riseSpeed(particle, t)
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
}
