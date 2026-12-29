package com.ultimateimprovements.core;

import com.ultimateimprovements.command.SubCommandRegistry;
import com.ultimateimprovements.command.subcommands.AuthSubcommand;
import com.ultimateimprovements.command.subcommands.LegacySubCommandAdapter;
import com.ultimateimprovements.mechanics.security.auth.AuthConfig;
import com.ultimateimprovements.mechanics.security.auth.AuthDialogHandler;
import com.ultimateimprovements.mechanics.security.auth.AuthManager;
import com.ultimateimprovements.mechanics.security.auth.UnauthenticatedCommandLogFilter;
import com.ultimateimprovements.module.ModuleManager;
import org.bukkit.entity.Player;
import com.ultimateimprovements.util.ConsoleLogger;
import org.bukkit.event.HandlerList;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * UIAuth — the player-authentication addon.
 * <p>
 * Owns the auth system: login/2FA flow, freeze listeners, DB, the auth dialog
 * and the {@code /ui auth} command. Its module is declared in
 * {@link AuthModules}. {@code AuthPlayerState} publishes the pending-auth state
 * to {@code CoreHooks} so unrelated addons can respect the freeze.
 */
public class UIAuth extends JavaPlugin {

    /** Module path prefix owned by this addon. */
    private static final String PATH_PREFIX = "mechanics/security/auth";

    private static UIAuth instance;

    public static UIAuth getInstance() { return instance; }

    @Override
    public void onEnable() {
        runStartup();
    }

    @Override
    public void onDisable() {
        ConsoleLogger.info("[UI-Auth] Disabling...");
        UnauthenticatedCommandLogFilter.unregister();
        HandlerList.unregisterAll(this);
        ModuleManager mm = ModuleManager.getInstance();
        if (mm != null) {
            mm.shutdownOwnedBy(this);
        }
        instance = null;
        ConsoleLogger.success("[UI-Auth] Disabled!");
    }

    /**
     * In-place reload (soft /ui reload): private cleanup + the same startup
     * path as onEnable. Never disables the plugin — on Paper that would close
     * the JAR and re-enabling does not reopen it ("zip file closed" zombie).
     * Re-registering this addon's modules REPLACES the old instances in the
     * shared ModuleManager (see ModuleManager.register).
     */
        public void softReload() {
        ConsoleLogger.info("[UI-Auth] Soft reload (in place)...");
        AuthManager.shutdown();
        HandlerList.unregisterAll(this);
        runStartup();
    }

    private void runStartup() {
        instance = this;

        ConsoleLogger.info("");
        ConsoleLogger.info("===========================================");
        ConsoleLogger.info("  UI-Auth v" + getPluginMeta().getVersion());
        ConsoleLogger.info("===========================================");

        ModuleManager mm = ModuleManager.getInstance();
        if (mm == null) {
            ConsoleLogger.error("[UI-Auth] UI-Core not loaded! Disabling...");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        mm.setRegisteringOwner(this);
        try {
            AuthModules.registerAll(mm);
        } finally {
            mm.clearRegisteringOwner();
        }
        mm.initOwnedBy(this);

        // Suppress "issued server command" console lines from players who have
        // not authenticated yet (the commands are blocked, only the log spam is hidden).
        UnauthenticatedCommandLogFilter.register();

        // Effective policy values, so a stale config (e.g. an old max_length = 32)
        // is visible in the console instead of only being noticed in the dialog.
        ConsoleLogger.info("[UI-Auth] Password length: " + AuthConfig.getMinPasswordLength()
                + ".." + AuthConfig.getMaxPasswordLength()
                + " characters (auth.password.min_length/max_length)");

        // Dialog handler for the auth screen (submit/cancel buttons).
        AuthDialogHandler.register(this);
        registerAuthCommand();

        // A soft reload does not produce PlayerJoinEvent for already connected
        // players. Re-run the auth gate after the manager and listeners are ready.
        AuthManager authManager = AuthManager.getInstance();
        if (authManager != null) {
            for (Player player : getServer().getOnlinePlayers()) {
                authManager.handleJoin(player);
            }
        }

        reportModuleStats(mm);

        ConsoleLogger.success("[UI-Auth] Authentication enabled!");
    }

    /**
     * Registers {@code /ui auth}. The subcommand is a static utility, so the
     * owning addon registers it here.
     */
    private void registerAuthCommand() {
        try {
            SubCommandRegistry.getInstance().register(
                    LegacySubCommandAdapter.of("auth", AuthSubcommand::execute, AuthSubcommand::tabComplete));
        } catch (Exception e) {
            ConsoleLogger.warn("[UI-Auth] Failed to register /ui auth: " + e.getMessage());
        }
    }

    /** Feeds only this addon's module counters/failures into AddonRegistry. */
    private void reportModuleStats(ModuleManager mm) {
        try {
            int total = 0;
            int loaded = 0;
            for (var m : mm.getModules()) {
                if (!m.getModulePath().startsWith(PATH_PREFIX)) continue;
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
            ConsoleLogger.warn("[UI-Auth] Module stats report failed: " + t.getMessage());
        }
    }
}
