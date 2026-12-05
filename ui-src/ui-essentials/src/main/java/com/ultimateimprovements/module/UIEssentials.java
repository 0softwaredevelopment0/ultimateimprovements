package com.ultimateimprovements.module;

import com.ultimateimprovements.command.SubCommandRegistry;
import com.ultimateimprovements.command.subcommands.*;
import com.ultimateimprovements.command.home.HomeCommand;
import com.ultimateimprovements.command.warp.WarpCommand;
import com.ultimateimprovements.report.ReportManager;
import com.ultimateimprovements.util.ConsoleLogger;
import org.bukkit.event.HandlerList;
import org.bukkit.plugin.java.JavaPlugin;

public final class UIEssentials extends JavaPlugin {

    private static UIEssentials instance;

    public static UIEssentials getInstance() { return instance; }

    @Override
    public void onEnable() {
        runStartup();
    }

    @Override
    public void onDisable() {
        HandlerList.unregisterAll(this);
        ConsoleLogger.info("[Essentials] Disabled.");
        instance = null;
    }

    /**
     * In-place reload (soft /ui reload): private cleanup + startup path.
     * Never disables the plugin — on Paper that would close the JAR and
     * re-enabling does not reopen it ("zip file closed" zombie).
     * Command re-registration is safe: SubCommandRegistry replaces by name.
     */
        public void softReload() {
        ConsoleLogger.info("[Essentials] Soft reload (in place)...");
        HandlerList.unregisterAll(this);
        runStartup();
    }

    private void runStartup() {
        instance = this;
        // Single config lives in UI-Core (Main.getInstance().getConfig());
        // UI-Essentials does not ship its own config.yml.
        ConsoleLogger.info("[Essentials] Initializing...");
        WarpCommand.reset();
        ReportManager.init();
        registerCommands();
        ConsoleLogger.info("[Essentials] Enabled.");
    }

    private void registerCommands() {
        try {
            SubCommandRegistry registry = SubCommandRegistry.getInstance();
            if (registry == null) {
                ConsoleLogger.warn("[Essentials] SubCommandRegistry not available.");
                return;
            }

            // Home system — /ui home is the main command; the old flat
            // names remain as aliases of the same tree.
            registry.register(LegacySubCommandAdapter.of("home",
                    (s, a) -> { HomeCommand.dispatch(s, a); return true; },
                    LegacySubCommandAdapter.tc((s, a) -> HomeCommand.tabComplete(s, a)),
                    java.util.List.of("sethome", "delhome", "listhomes")));
            registry.register(LegacySubCommandAdapter.of("ophomels",
                    (s, a) -> { HomeCommand.dispatch(s, a); return true; },
                    LegacySubCommandAdapter.tc((s, a) -> HomeCommand.tabComplete(s, a))));
            registry.register(LegacySubCommandAdapter.of("opdelhome",
                    (s, a) -> { HomeCommand.dispatch(s, a); return true; },
                    LegacySubCommandAdapter.tc((s, a) -> HomeCommand.tabComplete(s, a))));

            // Warp system
            registry.register(LegacySubCommandAdapter.of("warp",
                    WarpCommand::dispatch,
                    LegacySubCommandAdapter.tc((s, a) -> WarpCommand.tabComplete(s, a))));

            // Heal/Feed
            registry.register(LegacySubCommandAdapter.of("heal",
                    (s, a) -> { HealFeedSubcommand.heal(s, a); return true; },
                    LegacySubCommandAdapter.tc((s, a) -> HealFeedSubcommand.tabCompleteHeal(a))));
            registry.register(LegacySubCommandAdapter.of("feed",
                    (s, a) -> { HealFeedSubcommand.feed(s, a); return true; },
                    LegacySubCommandAdapter.tc((s, a) -> HealFeedSubcommand.tabCompleteFeed(a))));

            // Teleport
            registry.register(LegacySubCommandAdapter.of("rtp", RtpSubcommand::execute));
            // Spawn system — /ui spawn is the main command; /ui setspawn is an alias.
            registry.register(LegacySubCommandAdapter.of("spawn",
                    (s, a) -> { SpawnCommand.dispatch(s, a); return true; },
                    LegacySubCommandAdapter.tc((s, a) -> SpawnCommand.tabComplete(s, a)),
                    java.util.List.of("setspawn")));

            // Position
            registry.register(new GetPosSubcommand());
            registry.register(new SharePosSubcommand());

            // Near
            registry.register(LegacySubCommandAdapter.of("near", NearSubcommand::execute));

            // UUID
            registry.register(LegacySubCommandAdapter.of("uuid", UuidSubcommand::execute,
                    LegacySubCommandAdapter.tc((s, a) -> UuidSubcommand.tabComplete(a))));

            // Fly speed
            registry.register(LegacySubCommandAdapter.of("flyspeed", FlySpeedSubcommand::execute,
                    LegacySubCommandAdapter.tc((s, a) -> FlySpeedSubcommand.tabComplete(a))));

            // Invsee/Endersee
            registry.register(new InvseeSubcommand());
            registry.register(new EnderseeSubcommand());

            // Reports
            registry.register(LegacySubCommandAdapter.of("report", ReportSubcommand::execute,
                    LegacySubCommandAdapter.tc((s, a) -> ReportSubcommand.tabComplete(a))));

            // Reputation (two-scale: numeric + Discord-style status)
            registry.register(LegacySubCommandAdapter.of("rep", RepSubcommand::execute,
                    LegacySubCommandAdapter.tc((s, a) -> RepSubcommand.tabComplete(s, a))));
            registry.register(LegacySubCommandAdapter.of("reports", ReportsSubcommand::execute,
                    LegacySubCommandAdapter.tc((s, a) -> ReportsSubcommand.tabComplete(a))));
            registry.register(LegacySubCommandAdapter.of("modreport", ModReportSubcommand::execute));

            // PDC
            registry.register(new PdcSubcommand());

            // Help
            registry.register(new HelpSubCommand());


            ConsoleLogger.info("[Essentials] Registered 20+ commands.");
        } catch (Exception e) {
            ConsoleLogger.warn("[Essentials] Failed: " + e.getMessage());
        }
    }
}
