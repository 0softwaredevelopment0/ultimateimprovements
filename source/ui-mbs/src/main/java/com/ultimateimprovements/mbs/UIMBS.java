package com.ultimateimprovements.mbs;

import com.ultimateimprovements.core.Main;
import com.ultimateimprovements.structure.StructureChunkTracker;
import com.ultimateimprovements.structure.StructureMarker;
import com.ultimateimprovements.util.ConsoleLogger;
import com.ultimateimprovements.util.StructureTemplate;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * UI-MBS — Multi-Block Structures part.
 * <p>
 * Owns everything structure-related: the NBT templates ({@link StructureTemplate}),
 * the SQLite-backed structure marker registry ({@link StructureMarker}),
 * chunk tracking ({@link StructureChunkTracker}) and the structure mechanics
 * (lightning, magnet, reactor/generator validation).
 * <p>
 * Energy-dependent behaviour is exposed through the {@code MbsEnergy} API bridge,
 * which UI-Energy registers at startup — UI-MBS never depends on UI-Energy.
 */
public class UIMBS extends JavaPlugin {

    private static UIMBS instance;
    /** Templates live in a static map and the JAR cannot change without a restart. */
    private static boolean templatesLoaded = false;

    public static UIMBS getInstance() {
        return instance;
    }

    @Override
    public void onEnable() {
        runStartup();
    }

    @Override
    public void onDisable() {
        ConsoleLogger.info("[UI-MBS] Disabling...");
        runShutdown();
        ConsoleLogger.success("[UI-MBS] Disabled!");
        instance = null;
    }

    /**
     * In-place reload (soft /ui reload): saves structure data, then re-runs
     * the startup path (templates + DB reload). Never disables the plugin —
     * on Paper that would close the JAR and re-enabling does not reopen it
     * ("zip file closed" zombie).
     */
        public void softReload() {
        ConsoleLogger.info("[UI-MBS] Soft reload (in place)...");
        runShutdown();
        runStartup();
    }

    private void runStartup() {
        instance = this;

        Main main = Main.getInstance();
        if (main == null) {
            getLogger().severe("UI-Core not loaded! UI-MBS cannot start.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        ConsoleLogger.info("");
        ConsoleLogger.info("===========================================");
        ConsoleLogger.info("  UI-MBS v" + getPluginMeta().getVersion());
        ConsoleLogger.info("  Multi-Block Structures");
        ConsoleLogger.info("===========================================");

        // Load NBT structure templates from this plugin's resources (once per session;
        // a soft /ui reload reuses the already-loaded static template map).
        if (!templatesLoaded) {
            StructureTemplate.initAll();
            templatesLoaded = true;
        }

        // Restore structure markers + tracked chunks from the DB. The chunk
        // set is then re-derived from the markers themselves, so a stale/empty
        // structure_chunks table can no longer hide cables, reactors and
        // batteries after a restart.
        StructureMarker.loadFromDatabase();
        StructureChunkTracker.load();
        StructureChunkTracker.rebuildFromCache();
        StructureChunkTracker.loadTrackedChunks();

        ConsoleLogger.success("[UI-MBS] Multi-block structures enabled!");
    }

    private void runShutdown() {
        StructureMarker.saveAll();
        StructureChunkTracker.save();
    }
}
