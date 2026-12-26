package com.ultimateimprovements.core;

import com.ultimateimprovements.core.hooks.CoreHooks;
import com.ultimateimprovements.mechanics.features.collapse.BlockCollapseListener;
import com.ultimateimprovements.mechanics.features.collapse.BlockCollapseManager;
import com.ultimateimprovements.mechanics.features.movement.BlockFrictionListener;
import com.ultimateimprovements.mechanics.features.netherportal.NetherPortalManager;
import com.ultimateimprovements.mechanics.features.sculk.SculkGrowthListener;
import com.ultimateimprovements.mechanics.features.sculk.SculkGrowthManager;
import com.ultimateimprovements.mechanics.features.sculk.SculkHazardManager;
import com.ultimateimprovements.mechanics.features.world.AlmostNineLivesChallenge;
import com.ultimateimprovements.mechanics.features.world.BeaconManager;
import com.ultimateimprovements.mechanics.features.world.BedrockBreakListener;
import com.ultimateimprovements.mechanics.features.world.CmdBlockBreaker;
import com.ultimateimprovements.mechanics.features.world.CmdBlockDeleter;
import com.ultimateimprovements.mechanics.features.world.CmdBlockTracker;
import com.ultimateimprovements.mechanics.features.world.DeathBellManager;
import com.ultimateimprovements.mechanics.features.world.DragonEggManager;
import com.ultimateimprovements.mechanics.features.world.EarthCoreListener;
import com.ultimateimprovements.mechanics.features.world.EnderPearlChallenge;
import com.ultimateimprovements.mechanics.features.world.KaboomListener;
import com.ultimateimprovements.mechanics.features.world.MinecartSpeedManager;
import com.ultimateimprovements.mechanics.features.world.NetheriteKingListener;
import com.ultimateimprovements.mechanics.features.world.OutOfMemoryListener;
import com.ultimateimprovements.mechanics.features.world.ServerFreezeListener;
import com.ultimateimprovements.mechanics.features.world.ShutdownListener;
import com.ultimateimprovements.mechanics.features.world.WoodcutterChallenge;
import com.ultimateimprovements.mechanics.features.world.WirelessRedstoneManager;
import com.ultimateimprovements.module.ModuleManager;
import com.ultimateimprovements.module.PluginModule;
import com.ultimateimprovements.module.SimpleModule;
import com.ultimateimprovements.module.meteor.MeteorModule;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * WorldModules — registration of the world-mechanics addon (blocks/collapse/friction,
 * meteor, wireless redstone, bedrock/sky challenges, death bell). Moved out of
 * ui-other's SimpleModules.
 */
public final class WorldModules {

    private WorldModules() {}

    public static void registerAll(ModuleManager mm) {
        // Beacon
        mm.register(new SimpleModule("Beacon", "mechanics/features/beacon", false) {
            @Override
            protected void onInit(JavaPlugin plugin) throws Exception {
                BeaconManager.init((Main) plugin);
            }

            @Override
            protected void onDisable(JavaPlugin plugin) {
                BeaconManager.shutdown();
            }

            @Override
            protected void onReloadConfig(JavaPlugin plugin) {
                BeaconManager.reloadConfig();
            }
        });

        // BlockCollapse
        mm.register(new PluginModule("BlockCollapse", "mechanics/features/collapse", false) {
            @Override
            protected void onInit(JavaPlugin plugin) throws Exception {
                Main main = (Main) plugin;
                BlockCollapseManager.init(main);
                main.getServer().getPluginManager().registerEvents(new BlockCollapseListener(), main);
            }

            @Override
            protected void onDisable(JavaPlugin plugin) {
                BlockCollapseManager.shutdown();
            }

            @Override
            protected void onReloadConfig(JavaPlugin plugin) {
                BlockCollapseManager.reload();
            }
        });

        // DragonEgg
        mm.register(new SimpleModule("DragonEgg", "mechanics/features/dragon_egg", false) {
            @Override
            protected void onInit(JavaPlugin plugin) throws Exception {
                DragonEggManager.init((Main) plugin);
            }

            @Override
            protected void onReloadConfig(JavaPlugin plugin) {
                DragonEggManager.reloadConfig();
            }
        });

        // BlockFriction (block acceleration by material)
        mm.register(new SimpleModule("BlockFriction", "mechanics/features/movement", false) {
            @Override
            protected void onInit(JavaPlugin plugin) throws Exception {
                Main main = (Main) plugin;
                BlockFrictionListener.init();
                main.getServer().getPluginManager().registerEvents(new BlockFrictionListener(), main);
            }
        });

        // Beyond Space - bedrock break challenge
        mm.register(new SimpleModule("BedrockBreak", "mechanics/features/bedrock_break", false) {
            @Override
            protected void onInit(JavaPlugin plugin) throws Exception {
                BedrockBreakListener.register((Main) plugin);
                CoreHooks.setBedrockBreakGranter(BedrockBreakListener::grant);
            }
        });

        // Kaboom! - mace damage challenge
        mm.register(new SimpleModule("Kaboom", "mechanics/features/kaboom", false) {
            @Override
            protected void onInit(JavaPlugin plugin) throws Exception {
                KaboomListener.register((Main) plugin);
            }
        });

        // Where is the Earth's core here?
        mm.register(new SimpleModule("EarthCore", "mechanics/features/earth_core", false) {
            @Override
            protected void onInit(JavaPlugin plugin) throws Exception {
                EarthCoreListener.register((Main) plugin);
            }
        });

        // The Woodcutter at Full Throttle - timed challenge
        mm.register(new SimpleModule("WoodcutterChallenge", "mechanics/features/woodcutter_challenge", false) {
            @Override
            protected void onInit(JavaPlugin plugin) throws Exception {
                WoodcutterChallenge.register((Main) plugin);
            }
        });

        // Let me teleport! - timed challenge
        mm.register(new SimpleModule("EnderPearlChallenge", "mechanics/features/ender_pearl_challenge", false) {
            @Override
            protected void onInit(JavaPlugin plugin) throws Exception {
                EnderPearlChallenge.register((Main) plugin);
            }
        });

        // Almost 9 lives - timed challenge
        mm.register(new SimpleModule("AlmostNineLivesChallenge", "mechanics/features/almost_9_lives_challenge", false) {
            @Override
            protected void onInit(JavaPlugin plugin) throws Exception {
                AlmostNineLivesChallenge.register((Main) plugin);
            }
        });

        // A Netherite King
        mm.register(new SimpleModule("NetheriteKing", "mechanics/features/netherite_king", false) {
            @Override
            protected void onInit(JavaPlugin plugin) throws Exception {
                NetheriteKingListener.register((Main) plugin);
            }
        });

        // java.lang.OutOfMemoryError
        mm.register(new SimpleModule("OutOfMemory", "mechanics/features/out_of_memory", false) {
            @Override
            protected void onInit(JavaPlugin plugin) throws Exception {
                OutOfMemoryListener.register((Main) plugin);
            }

            @Override
            protected void onDisable(JavaPlugin plugin) {
                OutOfMemoryListener.unregister();
            }
        });

        // The server has not responding!
        mm.register(new SimpleModule("ServerFreeze", "mechanics/features/server_freeze", false) {
            @Override
            protected void onInit(JavaPlugin plugin) throws Exception {
                ServerFreezeListener.register((Main) plugin);
            }

            @Override
            protected void onDisable(JavaPlugin plugin) {
                ServerFreezeListener.unregister();
            }
        });

        // Command-block control tool: active tracking, breaker and timed deletions
        // (/ui cmdblock list|breaker|delete|status).
        mm.register(new PluginModule("CmdBlockTracker", "mechanics/features/cmdblock_tracker", false) {
            @Override
            protected void onInit(JavaPlugin plugin) throws Exception {
                CmdBlockTracker.register((Main) plugin);
                CmdBlockBreaker.register((Main) plugin);
                CmdBlockDeleter.register((Main) plugin);
            }

            @Override
            protected void onDisable(JavaPlugin plugin) {
                CmdBlockBreaker.shutdown();
                CmdBlockDeleter.shutdown();
            }
        });

        // DeathBell
        mm.register(new SimpleModule("DeathBell", "mechanics/features/bell_lightning", false) {
            @Override
            protected void onInit(JavaPlugin plugin) throws Exception {
                DeathBellManager.init((Main) plugin);
            }

            @Override
            protected void onReloadConfig(JavaPlugin plugin) {
                DeathBellManager.reloadConfig();
            }
        });

        // MinecartSpeed
        mm.register(new PluginModule("MinecartSpeed", "mechanics/features/minecart_speed", false) {
            @Override
            protected void onInit(JavaPlugin plugin) throws Exception {
                MinecartSpeedManager.init((Main) plugin);
                CoreHooks.setMinecartSpeed(MinecartSpeedManager::isSpeedDisplayEnabled,
                        MinecartSpeedManager::toggleSpeedDisplay);
            }

            @Override
            protected void onDisable(JavaPlugin plugin) {
                MinecartSpeedManager.shutdown();
            }

            @Override
            protected void onReloadConfig(JavaPlugin plugin) {
                MinecartSpeedManager.reloadConfig();
            }
        });

        // NetherPortal — break portals when players/entities enter them.
        mm.register(new PluginModule("NetherPortal", "mechanics/features/nether_portal", false) {
            @Override
            protected void onInit(JavaPlugin plugin) throws Exception {
                NetherPortalManager.init((Main) plugin);
            }

            @Override
            protected void onDisable(JavaPlugin plugin) {
                NetherPortalManager.shutdown();
            }

            @Override
            protected void onReloadConfig(JavaPlugin plugin) {
                NetherPortalManager.reload();
            }
        });

        // WirelessRedstone
        mm.register(new PluginModule("WirelessRedstone", "mechanics/features/wireless_redstone", false) {
            @Override
            protected void onInit(JavaPlugin plugin) throws Exception {
                WirelessRedstoneManager.init((Main) plugin);
            }

            @Override
            protected void onDisable(JavaPlugin plugin) {
                WirelessRedstoneManager.shutdown();
            }

            @Override
            protected void onReloadConfig(JavaPlugin plugin) {
                WirelessRedstoneManager.reloadConfig();
            }
        });

        // SculkGrowth — the plugin pulses every loaded sculk catalyst, so the
        // vanilla bloom keeps converting sculk-replaceable blocks forever.
        mm.register(new PluginModule("SculkGrowth", "mechanics/features/sculk", false) {
            @Override
            protected void onInit(JavaPlugin plugin) throws Exception {
                SculkGrowthManager.init((Main) plugin);
                plugin.getServer().getPluginManager().registerEvents(new SculkGrowthListener(), plugin);
            }

            @Override
            protected void onDisable(JavaPlugin plugin) {
                SculkGrowthManager.shutdown();
            }

            @Override
            protected void onReloadConfig(JavaPlugin plugin) {
                SculkGrowthManager.reload();
            }
        });

        // SculkHazards — standing on the sculk alive gives it teeth: wither on
        // veins/sculk, evoker fangs on shriekers, slowness on sensors and
        // mining fatigue on catalysts, all refreshed every second.
        mm.register(new SimpleModule("SculkHazards", "mechanics/features/sculk", false) {
            @Override
            protected void onInit(JavaPlugin plugin) throws Exception {
                SculkHazardManager.init((Main) plugin);
            }

            @Override
            protected void onDisable(JavaPlugin plugin) {
                SculkHazardManager.shutdown();
            }

            @Override
            protected void onReloadConfig(JavaPlugin plugin) {
                SculkHazardManager.reload();
            }
        });

        // Meteor
        mm.register(new MeteorModule());
        CoreHooks.setShutdownGranter(ShutdownListener::grantToAllOnline);
    }
}
