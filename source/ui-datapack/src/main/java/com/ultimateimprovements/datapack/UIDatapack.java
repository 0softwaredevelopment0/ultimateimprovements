package com.ultimateimprovements.datapack;

import com.ultimateimprovements.datapack.module.DatapackModule;
import com.ultimateimprovements.module.ModuleManager;
import com.ultimateimprovements.util.ConsoleLogger;
import io.papermc.paper.event.server.ServerResourcesReloadedEvent;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * UIDatapack — the UI-Datapack plugin part.
 * <p>
 * Owns the former UI-Datapack content in zero-pack mode:
 * <ul>
 *   <li>reads the {@code datapack.*} config (master toggle and the
 *       {@code datapack.modules.*} parts);</li>
 *   <li>injects worldgen, loot tables, structures and advancements into the
 *       server's NMS registries on enable ({@link NmsContentBootstrap});</li>
 *   <li>installs the {@link ModuleManager.DatapackGate} so UI-Other skips plugin
 *       code modules bound to disabled datapack parts.</li>
 * </ul>
 * Loaded right after UI-Core so the gate is active before UI-Other registers its modules.
 */
public class UIDatapack extends JavaPlugin {

    private static UIDatapack instance;
    private boolean nmsReloadListenerRegistered;

    public static UIDatapack getInstance() {
        return instance;
    }

    @Override
    public void onEnable() {
        runStartup();
    }

    @Override
    public void onDisable() {
        ConsoleLogger.info("[UI-Datapack] Disabling...");
        ModuleManager mm = ModuleManager.getInstance();
        if (mm != null) {
            mm.clearDatapackGate();
            mm.shutdownOwnedBy(this);
        }
        ConsoleLogger.success("[UI-Datapack] Disabled!");
        nmsReloadListenerRegistered = false;
        instance = null;
    }

    /**
     * In-place reload (soft /ui reload): re-reads the datapack config and
     * re-installs the gate + module. Never disables the plugin — on Paper that
     * would close the JAR and re-enabling does not reopen it ("zip file
     * closed" zombie). Registry content is injected once at startup and is not
     * re-applied by a reload.
     */
        public void softReload() {
        ConsoleLogger.info("[UI-Datapack] Soft reload (in place)...");
        runStartup();
    }

    private void runStartup() {
        instance = this;

        // Single config lives in UI-Core (Main.getInstance().getConfig());
        // UI-Datapack does not ship its own config.yml.
        ConsoleLogger.info("");
        ConsoleLogger.info("===========================================");
        ConsoleLogger.info("  UI-Datapack v" + getPluginMeta().getVersion());
        ConsoleLogger.info("===========================================");
        ConsoleLogger.info("");

        ModuleManager mm = ModuleManager.getInstance();
        if (mm == null) {
            ConsoleLogger.error("[UI-Datapack] UI-Core not loaded! Disabling...");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        // Read the datapack config BEFORE any module registration — UI-Other
        // consults the gate when it registers enchantment/achievement modules.
        DatapackModules.init(this);
        NmsContentBootstrap.apply(this);
        registerNmsReloadListener();
        mm.setDatapackGate(DatapackModules.gate());

        mm.setRegisteringOwner(this);
        try {
            registerModules(mm);
        } finally {
            mm.clearRegisteringOwner();
        }
        mm.initOwnedBy(this);

        ConsoleLogger.success("[UI-Datapack] All features enabled!");
    }

    /**
     * Registers the NMS injection for server resource reloads. The reloadable
     * registries (loot tables, advancements) and the structure template manager
     * are rebuilt from the resource manager on {@code /reload}, so the injected
     * code resources have to be applied again after every reload.
     */
    private void registerNmsReloadListener() {
        if (nmsReloadListenerRegistered) return;
        nmsReloadListenerRegistered = true;
        getServer().getPluginManager().registerEvents(new Listener() {
            @EventHandler
            public void onServerResourcesReloaded(ServerResourcesReloadedEvent event) {
                try {
                    NmsContentBootstrap.reapply(UIDatapack.this);
                } catch (Throwable t) {
                    getLogger().warning("[NMS] Failed to re-apply code resources after resource reload: " + t);
                }
            }
        }, this);
    }

    private void registerModules(ModuleManager mm) {
        mm.register(new DatapackModule());
    }
}
