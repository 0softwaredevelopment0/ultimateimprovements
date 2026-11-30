package com.ultimateimprovements.mechanics.features.sculk;

import com.ultimateimprovements.util.ConsoleLogger;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.SculkSpreader;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SculkCatalystBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.World;
import org.bukkit.craftbukkit.CraftWorld;

/**
 * 🧹 Clears the vanilla charge cursors of loaded sculk catalysts.
 * <p>
 * A catalyst keeps its pending bloom work in a {@code SculkSpreader} inside its
 * block entity, not in the plugin's registry. Vanilla saves that list in the
 * block entity NBT and ticks every cursor on every server tick, so long-lived
 * charges (a big {@code charge_per_pulse}, mob deaths in a loaded patch, a
 * generated ancient city) are pure per-tick cost until they decay.
 * {@code SculkSpreader#clear()} drops them at once: the block entity then
 * reports {@code isActive() == false} and {@code serverTick} becomes a no-op
 * until the next bloom. Nothing is written to the world, so the blocks, the
 * growth state and the growth switch are all untouched — the next plugin pulse
 * simply starts fresh charges.
 * <p>
 * <b>Scope.</b> Only <b>loaded</b> chunks of every world are inspected (a
 * catalyst in an unloaded chunk is not ticking, so it costs nothing and its
 * charges stay on disk until it loads again). Catalysts the plugin does not
 * track — vanilla deaths, generated structures — are purged as well, because
 * they cost the same tick time.
 * <p>
 * <b>Discovery.</b> The scan walks the chunk's block-entity map
 * ({@code LevelChunk#getBlockEntities()}) instead of {@link Chunk#getTileEntities()},
 * so no block snapshot is created for each chest or hopper of a chunk.
 * <p>
 * Purge is a maintenance action, never a per-tick one: it runs on the main
 * thread when the {@code /ui sculk purge} command executes.
 */
public final class SculkPurge {

    /**
     * Outcome of one purge run.
     *
     * @param catalysts    catalysts whose cursors were cleared (charges > 0)
     * @param charges      total number of charge cursors removed
     * @param failed       catalysts the purge could not read or clear
     * @param limitReached {@code true} when the limit stopped the scan with
     *                     catalysts still to inspect
     */
    public record Result(int catalysts, int charges, int failed, boolean limitReached) {}

    private SculkPurge() {}

    /**
     * Purges the charge cursors of every loaded sculk catalyst.
     *
     * @param limit maximum number of catalysts to clear ({@code <= 0} = no
     *              limit); only catalysts that actually hold charges count
     *              towards it, so repeated runs always make progress
     */
    public static Result purge(int limit) {
        boolean bounded = limit > 0;
        int purgedCatalysts = 0;
        int purgedCharges = 0;
        int failed = 0;
        boolean limitReached = false;

        worlds:
        for (World world : Bukkit.getWorlds()) {
            if (!(world instanceof CraftWorld craftWorld)) continue;
            ServerLevel level = craftWorld.getHandle();
            for (Chunk chunk : world.getLoadedChunks()) {
                // The chunk is loaded by definition, so this cannot block.
                LevelChunk levelChunk = level.getChunk(chunk.getX(), chunk.getZ());
                for (BlockEntity blockEntity : levelChunk.getBlockEntities().values()) {
                    if (!(blockEntity instanceof SculkCatalystBlockEntity catalyst)) continue;
                    try {
                        SculkSpreader spreader = catalyst.getListener().getSculkSpreader();
                        int charges = spreader.getCursors().size();
                        if (charges <= 0) continue; // nothing to purge, keep scanning
                        spreader.clear();
                        catalyst.setChanged();
                        purgedCatalysts++;
                        purgedCharges += charges;
                    } catch (Throwable t) {
                        failed++;
                        if (failed <= 5) {
                            ConsoleLogger.warn("[SCULK] Purge failed at " + blockEntity.getBlockPos()
                                    + ": " + t);
                        }
                    }
                    if (bounded && purgedCatalysts >= limit) {
                        // Stop only when there may still be work left: report a
                        // limit hit rather than "all done" on a full batch.
                        limitReached = true;
                        break worlds;
                    }
                }
            }
        }
        return new Result(purgedCatalysts, purgedCharges, failed, limitReached);
    }
}
