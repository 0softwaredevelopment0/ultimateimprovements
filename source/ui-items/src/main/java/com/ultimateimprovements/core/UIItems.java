package com.ultimateimprovements.core;

import com.ultimateimprovements.command.CommandErrors;
import com.ultimateimprovements.command.SubCommandRegistry;
import com.ultimateimprovements.command.subcommands.LegacySubCommandAdapter;
import com.ultimateimprovements.command.subcommands.TotemChargeSubcommand;
import com.ultimateimprovements.mechanics.features.omniscanner.AdminMenuGUI;
import com.ultimateimprovements.module.ModuleManager;
import com.ultimateimprovements.util.ConsoleLogger;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Set;

/**
 * UIItems — the custom-items addon (crafting recipes, item tools, particle
 * accelerator, scanner items, omniscanner + admin menu).
 * Modules are declared in {@link ItemsModules}.
 */
public class UIItems extends JavaPlugin {

    private static final Set<String> OWNED_MODULES = Set.of(
            "Crafting", "EntityLocator", "Waypoint", "Antimatter", "ExpBottleUpgrade",
            "UnbreakableBreaker", "ParticleAccelerator", "ItemEnchantListeners",
            "RemoteDetonator", "FireCharge", "Omniscanner");

    private static UIItems instance;

    public static UIItems getInstance() { return instance; }

    @Override
    public void onEnable() {
        runStartup();
    }

    @Override
    public void onDisable() {
        ConsoleLogger.info("[UI-Items] Disabling...");
        HandlerList.unregisterAll(this);
        ModuleManager mm = ModuleManager.getInstance();
        if (mm != null) {
            mm.shutdownOwnedBy(this);
        }
        instance = null;
        ConsoleLogger.success("[UI-Items] Disabled!");
    }

    /**
     * In-place reload (soft /ui reload): private cleanup + the same startup
     * path as onEnable. Never disables the plugin — on Paper that would close
     * the JAR and re-enabling does not reopen it ("zip file closed" zombie).
     * Re-registering this addon's modules REPLACES the old instances in the
     * shared ModuleManager (see ModuleManager.register).
     */
        public void softReload() {
        ConsoleLogger.info("[UI-Items] Soft reload (in place)...");
        HandlerList.unregisterAll(this);
        runStartup();
    }

    private void runStartup() {
        instance = this;

        ConsoleLogger.info("");
        ConsoleLogger.info("===========================================");
        ConsoleLogger.info("  UI-Items v" + getPluginMeta().getVersion());
        ConsoleLogger.info("===========================================");

        ModuleManager mm = ModuleManager.getInstance();
        if (mm == null) {
            ConsoleLogger.error("[UI-Items] UI-Core not loaded! Disabling...");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        mm.setRegisteringOwner(this);
        try {
            ItemsModules.registerAll(mm);
        } finally {
            mm.clearRegisteringOwner();
        }
        mm.initOwnedBy(this);

        registerCommands();
        reportModuleStats(mm);

        ConsoleLogger.success("[UI-Items] Custom items enabled!");
    }

    /** Registers the addon's {@code /ui} subcommands. */
    private void registerCommands() {
        try {
            SubCommandRegistry registry = SubCommandRegistry.getInstance();
            registry.register(LegacySubCommandAdapter.of("menu", (s, a) -> {
                if (!(s instanceof Player p)) {
                    CommandErrors.playerOnly(s);
                    return true;
                }
                if (!p.hasPermission("ui.command.menu")) {
                    CommandErrors.noPermission(p, "ui.command.menu");
                    return true;
                }
                AdminMenuGUI.open(p);
                return true;
            }));
            registry.register(LegacySubCommandAdapter.of(
                    "totemcharge",
                    TotemChargeSubcommand::execute,
                    TotemChargeSubcommand::tabComplete));
        } catch (Exception e) {
            ConsoleLogger.warn("[UI-Items] Failed to register commands: " + e.getMessage());
        }
    }

    /** Feeds only this addon's module counters/failures into AddonRegistry. */
    private void reportModuleStats(ModuleManager mm) {
        try {
            int total = 0;
            int loaded = 0;
            for (var m : mm.getModules()) {
                if (!OWNED_MODULES.contains(m.getName())) continue;
                total++;
                if (m.isEnabled()) {
                    loaded++;
                } else {
                    com.ultimateimprovements.addon.AddonRegistry.reportError(getName(),
                            "module " + m.getName() + " failed: " + m.getDisableReason());
                }
            }
            com.ultimateimprovements.addon.AddonRegistry.reportModules(getName(), loaded, total);
        } catch (Throwable t) {
            ConsoleLogger.warn("[UI-Items] Module stats report failed: " + t.getMessage());
        }
    }
}
