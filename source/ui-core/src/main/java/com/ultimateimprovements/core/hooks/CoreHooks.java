package com.ultimateimprovements.core.hooks;

import com.ultimateimprovements.core.Main;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * CoreHooks — tiny indirection points shared by every addon, so addons never
 * depend on each other's classes. UI-Core owns the contract; the addon that
 * provides a behaviour installs its implementation at ITS own startup. An unset
 * hook is a safe no-op.
 * <p>
 * This is what lets e.g. the enchantment addon react to auth state, challenge
 * counters, or the ore→stone mechanic without importing the auth / world / core
 * feature code.
 */
public final class CoreHooks {

    /** Counter of player-broken blocks (used by timed challenges). */
    public interface BlockBreakCounter {
        void onBlockBroken(Player player, Material type);
    }

    private static volatile Predicate<UUID> pendingAuth = id -> false;
    private static volatile Predicate<UUID> vanished = id -> false;
    private static volatile Consumer<OfflinePlayer> vanishToggle = p -> {};
    private static volatile BlockBreakCounter blockBreakCounter;

    /** Ore → replacement block left behind when an ore is mined. */
    private static final Map<Material, Material> ORE_TO_STONE = Map.ofEntries(
            // Stone ores -> STONE
            Map.entry(Material.COAL_ORE, Material.STONE),
            Map.entry(Material.IRON_ORE, Material.STONE),
            Map.entry(Material.COPPER_ORE, Material.STONE),
            Map.entry(Material.GOLD_ORE, Material.STONE),
            Map.entry(Material.REDSTONE_ORE, Material.STONE),
            Map.entry(Material.LAPIS_ORE, Material.STONE),
            Map.entry(Material.DIAMOND_ORE, Material.STONE),
            Map.entry(Material.EMERALD_ORE, Material.STONE),
            // Deepslate ores -> DEEPSLATE
            Map.entry(Material.DEEPSLATE_COAL_ORE, Material.DEEPSLATE),
            Map.entry(Material.DEEPSLATE_IRON_ORE, Material.DEEPSLATE),
            Map.entry(Material.DEEPSLATE_COPPER_ORE, Material.DEEPSLATE),
            Map.entry(Material.DEEPSLATE_GOLD_ORE, Material.DEEPSLATE),
            Map.entry(Material.DEEPSLATE_REDSTONE_ORE, Material.DEEPSLATE),
            Map.entry(Material.DEEPSLATE_LAPIS_ORE, Material.DEEPSLATE),
            Map.entry(Material.DEEPSLATE_DIAMOND_ORE, Material.DEEPSLATE),
            Map.entry(Material.DEEPSLATE_EMERALD_ORE, Material.DEEPSLATE),
            // Nether ores -> NETHERRACK
            Map.entry(Material.NETHER_QUARTZ_ORE, Material.NETHERRACK),
            Map.entry(Material.NETHER_GOLD_ORE, Material.NETHERRACK)
    );

    private CoreHooks() {}

    // ── Auth ─────────────────────────────────────────────────────────────

    /** Installed by the auth addon. Null resets to "nobody pending". */
    public static void setPendingAuth(Predicate<UUID> predicate) {
        pendingAuth = predicate != null ? predicate : id -> false;
    }

    /** @return true while the player is frozen awaiting authentication. */
    public static boolean isPendingAuth(UUID playerId) {
        return playerId != null && pendingAuth.test(playerId);
    }

    /** Installed by the vanish feature. Null resets to "nobody vanished". */
    public static void setVanishedPredicate(Predicate<UUID> predicate) {
        vanished = predicate != null ? predicate : id -> false;
    }

    /** @return true while the player is hidden (vanish). */
    public static boolean isVanished(UUID playerId) {
        return playerId != null && vanished.test(playerId);
    }

    /** Installed by the vanish feature: toggles the vanish state of a player. */
    public static void setVanishToggler(Consumer<OfflinePlayer> toggler) {
        vanishToggle = toggler != null ? toggler : p -> {};
    }

    /** Toggles vanish for the given player (no-op when the feature is absent). */
    public static void toggleVanish(OfflinePlayer player) {
        if (player != null) vanishToggle.accept(player);
    }

    // ── Accepted chat messages (installed by UI-AI) ──────────────────────

    /**
     * Receives chat lines that passed every game-side check. UI-Chat cancels
     * {@code AsyncChatEvent} and re-broadcasts the message itself, so a normal
     * Bukkit listener never sees an accepted line. UI-Chat reports it here
     * instead; UI-AI installs the sink for its chat history and chat triggers.
     */
    public interface ChatMessageSink {
        /**
         * @param player      the sender
         * @param message     the plain-text message
         * @param privateChat true when the message went to the private channel
         *                    (player-to-player, not a public broadcast)
         */
        void onChatMessage(Player player, String message, boolean privateChat);
    }

    private static volatile ChatMessageSink chatMessageSink;

    /** Installed by UI-AI at startup, cleared on its shutdown. */
    public static void setChatMessageSink(ChatMessageSink sink) {
        chatMessageSink = sink;
    }

    /** Reports one accepted chat line (no-op when UI-AI is absent). */
    public static void onChatMessage(Player player, String message, boolean privateChat) {
        ChatMessageSink sink = chatMessageSink;
        if (sink != null && player != null && message != null) {
            sink.onChatMessage(player, message, privateChat);
        }
    }

    // ── Punishment log (installed by UI-Punish) ──────────────────────────

    /**
     * Forwards a punishment event into the punish logger without an addon
     * depending on UI-Punish. {@code miniMessage} is rendered as MiniMessage.
     */
    public interface PunishLogSink {
        void emit(String playerUuid, String playerName, String miniMessage);

        /**
         * Appends one event to the persistent punishment log and emits the
         * live line. {@code action} is {@code punish|pardon|expire}; {@code type}
         * is {@code ban|mute|kick|warn|block}.
         */
        void record(String action, String type, String playerUuid, String playerName,
                    String actor, String reason, String miniMessage);
    }

    private static volatile PunishLogSink punishLogSink;

    /** Installed by UI-Punish at startup, cleared on its shutdown. */
    public static void setPunishLogSink(PunishLogSink sink) {
        punishLogSink = sink;
    }

    /** Emits one punishment log line (no-op when UI-Punish is absent). */
    public static void emitPunishLog(String playerUuid, String playerName, String miniMessage) {
        PunishLogSink sink = punishLogSink;
        if (sink != null && miniMessage != null) {
            sink.emit(playerUuid, playerName, miniMessage);
        }
    }

    /**
     * Records one persistent punishment log event and emits its live line
     * (no-op when UI-Punish is absent).
     */
    public static void recordPunishLog(String action, String type, String playerUuid,
                                       String playerName, String actor, String reason,
                                       String miniMessage) {
        PunishLogSink sink = punishLogSink;
        if (sink != null) {
            sink.record(action, type, playerUuid, playerName, actor, reason, miniMessage);
        }
    }

    // ── Block-break counters (timed challenges) ──────────────────────────

    /** Installed by the world/challenge addon. */
    public static void setBlockBreakCounter(BlockBreakCounter counter) {
        blockBreakCounter = counter;
    }

    /** Reports one broken block to whichever challenge is listening. */
    public static void onBlockBroken(Player player, Material type) {
        BlockBreakCounter c = blockBreakCounter;
        if (c != null && player != null && type != null) {
            c.onBlockBroken(player, type);
        }
    }

    // ── Self-suicide counter (timed challenges) ──────────────────────────

    /** Counter of completed self-suicides (used by timed challenges). */
    public interface SuicideCounter {
        void onSuicide(Player player);
    }

    private static volatile SuicideCounter suicideCounter;

    /** Installed by the world/challenge addon. */
    public static void setSuicideCounter(SuicideCounter counter) {
        suicideCounter = counter;
    }

    /** Reports one completed self-suicide (forced suicides do not count). */
    public static void onSuicide(Player player) {
        SuicideCounter c = suicideCounter;
        if (c != null && player != null) {
            c.onSuicide(player);
        }
    }

    // ── Ore → stone ──────────────────────────────────────────────────────

    /**
     * Leaves the ore's replacement block (stone/deepslate/netherrack) behind
     * after mining, deferred one tick and only when the block is still AIR.
     *
     * @param block   the broken block (may already be AIR at call time)
     * @param oreType the ore type the block was before breaking
     */
    public static void scheduleOreStone(Block block, Material oreType) {
        if (block == null || oreType == null) return;
        Material replacement = ORE_TO_STONE.get(oreType);
        if (replacement == null) return;
        Bukkit.getScheduler().runTask(Main.getInstance(), () -> {
            if (block.getType() == Material.AIR) {
                block.setType(replacement, false);
            }
        });
    }

    // ── Minecart speed display (installed by the world addon) ────────────

    private static volatile Predicate<UUID> minecartSpeedDisplay = id -> false;
    private static volatile Consumer<UUID> minecartSpeedToggle = id -> {};

    /** Installed by the world feature. Null resets to "disabled for nobody". */
    public static void setMinecartSpeed(Predicate<UUID> enabled, Consumer<UUID> toggle) {
        minecartSpeedDisplay = enabled != null ? enabled : id -> false;
        minecartSpeedToggle = toggle != null ? toggle : id -> {};
    }

    /** @return true while the speed actionbar is enabled for the player. */
    public static boolean isMinecartSpeedDisplayEnabled(UUID playerId) {
        return playerId != null && minecartSpeedDisplay.test(playerId);
    }

    /** Toggles the speed actionbar (no-op when the feature is absent). */
    public static void toggleMinecartSpeedDisplay(UUID playerId) {
        if (playerId != null) minecartSpeedToggle.accept(playerId);
    }

    // ── Shutdown advancement (installed by the world addon) ──────────────

    private static volatile Runnable shutdownGranter = () -> {};

    /** Installed by the world feature. */
    public static void setShutdownGranter(Runnable granter) {
        shutdownGranter = granter != null ? granter : () -> {};
    }

    /** Grants the shutdown advancement to every online player (no-op when absent). */
    public static void grantShutdownToAllOnline() {
        shutdownGranter.run();
    }

    // ── Bedrock-break challenge (installed by the world addon) ───────────

    private static volatile Consumer<Player> bedrockBreakGranter = p -> {};

    /** Installed by the world feature. */
    public static void setBedrockBreakGranter(Consumer<Player> granter) {
        bedrockBreakGranter = granter != null ? granter : p -> {};
    }

    /** Grants the bedrock-break advancement to the player (no-op when absent). */
    public static void grantBedrockBreak(Player player) {
        if (player != null) bedrockBreakGranter.accept(player);
    }

    // ── Particle accelerator (installed by the items addon) ──────────────

    /**
     * Read-only view of the particle-accelerator manager, so ui-other tools
     * (multimeter, structure chunk listener) do not depend on the items addon.
     */
    public interface ParticleAccelerator {
        Material engineMaterial();
        Material sensorMaterial();
        double maxSpeed();
        int getEngineEnergy(Location loc);
        boolean canEngineAccelerate(Location loc);
        double getSensorLastSpeed(Location loc);
        void scanExistingAccelerators();
    }

    private static volatile ParticleAccelerator particleAccelerator;

    /** Installed by the items addon at startup. Null disables every query. */
    public static void setParticleAccelerator(ParticleAccelerator accelerator) {
        particleAccelerator = accelerator;
    }

    public static boolean isParticleEngine(Material type) {
        ParticleAccelerator pa = particleAccelerator;
        return pa != null && type != null && type == pa.engineMaterial();
    }

    public static boolean isParticleSensor(Material type) {
        ParticleAccelerator pa = particleAccelerator;
        return pa != null && type != null && type == pa.sensorMaterial();
    }

    public static double particleMaxSpeed() {
        ParticleAccelerator pa = particleAccelerator;
        return pa != null ? pa.maxSpeed() : 1.0;
    }

    public static int particleEngineEnergy(Location loc) {
        ParticleAccelerator pa = particleAccelerator;
        return pa != null ? pa.getEngineEnergy(loc) : 0;
    }

    public static boolean particleCanEngineAccelerate(Location loc) {
        ParticleAccelerator pa = particleAccelerator;
        return pa != null && pa.canEngineAccelerate(loc);
    }

    public static double particleSensorLastSpeed(Location loc) {
        ParticleAccelerator pa = particleAccelerator;
        return pa != null ? pa.getSensorLastSpeed(loc) : 0.0;
    }

    public static void scanParticleAccelerators() {
        ParticleAccelerator pa = particleAccelerator;
        if (pa != null) pa.scanExistingAccelerators();
    }

    // ── Exp-bottle split (installed by ui-other) ─────────────────────────

    /** Contract of the exp-split bottle, implemented by UI-Other. */
    public interface ExpBottleUser {
        /** Returns true when the item is an exp-split bottle (tagged with the stored amount). */
        boolean isBottle(ItemStack item);

        /** Returns true when the bottle was consumed and its charge applied. */
        boolean useBottle(Player player, ItemStack item, EquipmentSlot hand);

        /** Exact experience stored in the bottle, 0 when it is not an exp-split bottle. */
        int storedXp(ItemStack item);

        /** Builds a bottle holding exactly {@code xp} experience. */
        ItemStack createBottle(int xp);
    }

    private static volatile ExpBottleUser expBottleUser;

    /** Installed by ui-other (owns {@code ExpSplitSubcommand}). */
    public static void setExpBottleUser(ExpBottleUser user) {
        expBottleUser = user;
    }

    /** No-op returning false when the feature is absent. */
    public static boolean isExpBottle(ItemStack item) {
        ExpBottleUser u = expBottleUser;
        return u != null && item != null && u.isBottle(item);
    }

    /** No-op returning false when the feature is absent. */
    public static boolean useExpBottle(Player player, ItemStack item, EquipmentSlot hand) {
        ExpBottleUser u = expBottleUser;
        return u != null && item != null && u.useBottle(player, item, hand);
    }

    /** Exact experience stored in the bottle, 0 when the feature is absent. */
    public static int expBottleAmount(ItemStack item) {
        ExpBottleUser u = expBottleUser;
        return u != null && item != null && u.isBottle(item) ? u.storedXp(item) : 0;
    }

    /** Builds an exp-split bottle, or null when the feature is absent. */
    public static ItemStack createExpBottle(int xp) {
        ExpBottleUser u = expBottleUser;
        return u != null ? u.createBottle(xp) : null;
    }

    // ── Territory protection (installed by UI-Protection) ────────────────

    /**
     * Contract of the «Protection Block» territory system, implemented by UI-Protection.
     * <p>
     * Area-breakers (AoE / VeinMiner / TreeCapitator), piston guards and other
     * addons query it instead of depending on the protection addon's classes.
     * Every method must be cheap: called from block-break loops, i.e. possibly
     * dozens of times per tick.
     */
    public interface BlockProtectionApi {
        /**
         * @return true when the block at {@code loc} lies inside an ACTIVE protection
         *         zone whose whitelist does not contain {@code actor} (or {@code actor} is null).
         */
        boolean isProtected(Location loc, Player actor);

        /**
         * @return true when the block at {@code loc} IS a protection block itself.
         */
        boolean isProtectionBlock(Location loc);

        /**
         * Charges the integrity of every protection block guarding {@code loc} for
         * {@code blocks} blocked actions (e.g. 5 blocks refused by an AoE sweep).
         * Never destroys a block silently — destruction goes through the normal path
         * (physical block removal + DB delete + hologram despawn).
         */
        void chargeAttempt(Location loc, int blocks);
    }

    private static volatile BlockProtectionApi blockProtection;

    /** Installed by UI-Protection at startup, cleared on its shutdown. */
    public static void setBlockProtection(BlockProtectionApi api) {
        blockProtection = api;
    }

    /** @return true when the block must not be touched by {@code actor}. */
    public static boolean isBlockProtected(Location loc, Player actor) {
        BlockProtectionApi api = blockProtection;
        return api != null && loc != null && loc.getWorld() != null && api.isProtected(loc, actor);
    }

    /** @return true when the block at {@code loc} is a «Protection Block» itself. */
    public static boolean isProtectionBlock(Location loc) {
        BlockProtectionApi api = blockProtection;
        return api != null && loc != null && api.isProtectionBlock(loc);
    }

    /** Charges integrity for {@code blocks} refused actions at {@code loc}. */
    public static void chargeProtectionAttempt(Location loc, int blocks) {
        BlockProtectionApi api = blockProtection;
        if (api != null && loc != null && blocks > 0) api.chargeAttempt(loc, blocks);
    }

    // ── Wireless Redstone Binder access (installed by UI-Items) ──────────

    /**
     * Default window ({@code wireless_binder.unlock_window}): one minute. The
     * window only has to cover clicking one of the menu buttons (and the
     * follow-up status/disconnect buttons), so it is deliberately short.
     */
    public static final long DEFAULT_WIRELESS_BINDER_ACCESS_MS = 60_000L;

    /** Currently configured window, set from {@code UI-Items.toml} by UI-Items. */
    private static volatile long wirelessBinderAccessMs = DEFAULT_WIRELESS_BINDER_ACCESS_MS;

    private static final Map<UUID, Long> WIRELESS_BINDER_ACCESS =
            new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * Applies the configured window. Already granted windows keep the deadline
     * they were given; the new value is used by the next activation.
     *
     * @param millis window length in milliseconds; non-positive resets to the default
     */
    public static void setWirelessBinderAccessWindow(long millis) {
        wirelessBinderAccessMs = millis > 0L ? millis : DEFAULT_WIRELESS_BINDER_ACCESS_MS;
    }

    /** @return the configured window in milliseconds (never negative). */
    public static long getWirelessBinderAccessWindow() {
        return wirelessBinderAccessMs;
    }

    /**
     * Records that {@code playerId} activated a WR Binder. Called by UI-Items
     * when the item is used; {@code /ui wirelessbind} checks it before acting on
     * a player who typed the command themselves.
     */
    public static void grantWirelessBinderAccess(UUID playerId) {
        if (playerId != null) {
            WIRELESS_BINDER_ACCESS.put(playerId, System.currentTimeMillis() + wirelessBinderAccessMs);
        }
    }

    /** @return true while the player's last WR Binder activation is still valid. */
    public static boolean hasWirelessBinderAccess(UUID playerId) {
        if (playerId == null) return false;
        Long until = WIRELESS_BINDER_ACCESS.get(playerId);
        if (until == null) return false;
        if (until < System.currentTimeMillis()) {
            WIRELESS_BINDER_ACCESS.remove(playerId, until);
            return false;
        }
        return true;
    }

    /** Drops the activation window early (player quit / module shutdown). */
    public static void clearWirelessBinderAccess(UUID playerId) {
        if (playerId != null) WIRELESS_BINDER_ACCESS.remove(playerId);
    }
}
