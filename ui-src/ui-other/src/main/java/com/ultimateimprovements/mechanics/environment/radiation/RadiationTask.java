package com.ultimateimprovements.mechanics.environment.radiation;

import org.bukkit.scheduler.BukkitRunnable;

public class RadiationTask extends BukkitRunnable {

    private int tick;

    @Override
    public void run() {
        RadiationManager rad = RadiationManager.getInstance();
        if (rad == null) return;

        tick++;

        // Sneak-window and water-presence checks (default every 20 ticks each).
        rad.tickEnvironmentChecks(tick);

        // Main radiation tick (default every 20 ticks = 1 sec).
        int mainInterval = Math.max(1, rad.getTickIntervalTicks());
        if (tick % mainInterval == 0) {
            rad.tick();
        }

        // Radiation effects (default every 10 ticks = 0.5 sec).
        int effectsInterval = Math.max(1, rad.getEffectsIntervalTicks());
        if (tick % effectsInterval == 0) {
            rad.tickEffects();
        }
    }
}
