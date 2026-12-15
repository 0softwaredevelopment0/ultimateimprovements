package com.ultimateimprovements.enchantment.selfdestruct;

import com.ultimateimprovements.core.Main;
import com.ultimateimprovements.util.ConsoleLogger;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Listener: Curse of Self-Destruct — the silent countdown engine.
 * <p>
 * While a player carries the cursed item in ANY inventory slot (storage, armor,
 * offhand, main hand or cursor), a 30-second timer runs in TOTAL silence: no
 * sounds, no particles. The only feedback is a lore line on the item itself —
 * {@code Self-destruct: Ns} — which ticks down every second.
 * <p>
 * When the timer ends, the item is destroyed and the holder takes 19 damage
 * (9.5 hearts, armor-reducible). No explosion.
 * <p>
 * The item can NOT be removed while the timer runs — {@link InventoryLockListener}
 * cancels clicks, drags, drops, hand swaps, hopper extraction and death drops.
 * The countdown start is stored on the item itself in PDC (epoch millis), so the
 * timer keeps running while the player is offline and across server restarts.
 * <p>
 * Uses wall-clock time for timing. The sweep runs every
 * {@value #SWEEP_INTERVAL_TICKS} tick.
 */
public final class EnchantmentListener implements Listener {

    /** Sweep interval: 1 tick — the timer must feel exact. */
    static final long SWEEP_INTERVAL_TICKS = 1L;

    /** Timer duration in milliseconds: 30 seconds. */
    static final long TIMER_MILLIS = Enchantment.TIMER_SECONDS * 1000L;

    /** Damage dealt to the holder when the timer ends (19 = 9.5 hearts). */
    private static final double DETONATION_DAMAGE = 19.0;

    /** player → last seconds value written to the item lore (display cache only). */
    private static final Map<UUID, Integer> LAST_SHOWN = new HashMap<>();

    /** Kind constants for where the cursed item lives. */
    private static final int KIND_STORAGE = 0;
    private static final int KIND_ARMOR = 1;
    private static final int KIND_OFFHAND = 2;
    private static final int KIND_MAINHAND = 3;
    private static final int KIND_CURSOR = 4;

    /** A location of the cursed item inside a player's inventory. */
    private record CurseSlot(int kind, int index) {}

    private EnchantmentListener() {}

    // ─────────────────────────────────────────────────────────────
    //  SWEEP
    // ─────────────────────────────────────────────────────────────

    /** One sweep tick: update every online player's countdown. */
    private static void sweepAllPlayers() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            try {
                updatePlayer(player);
            } catch (Exception e) {
                ConsoleLogger.warn("[SelfDestruct] Sweep error for " + player.getName() + ": " + e.getMessage());
            }
        }
    }

    /** Advances the countdown for one player. */
    static void updatePlayer(Player player) {
        UUID id = player.getUniqueId();

        // No cursed item anywhere → nothing to do.
        CurseSlot slot = findCursedSlot(player);
        if (slot == null) {
            LAST_SHOWN.remove(id);
            return;
        }

        ItemStack item = readAt(player, slot);
        if (item == null || !Enchantment.isCursed(item)) {
            LAST_SHOWN.remove(id);
            return;
        }

        // The countdown start lives on the item (epoch millis), so it survives
        // quitting and server restarts. First time seen in a player inventory → start now.
        long start = Enchantment.getStartMillis(item);
        if (start <= 0L) {
            start = System.currentTimeMillis();
            Enchantment.setStartMillis(item, start);
            writeAt(player, slot, item);
        }

        long elapsed = System.currentTimeMillis() - start;
        if (elapsed >= TIMER_MILLIS) {
            LAST_SHOWN.remove(id);
            detonate(player, slot);
            return;
        }

        // Update the lore countdown once per second — silence, no sound/particles.
        int secondsLeft = (int) Math.ceil((TIMER_MILLIS - elapsed) / 1000.0);
        Integer last = LAST_SHOWN.get(id);
        if (last == null || last != secondsLeft) {
            Enchantment.setCountdownLore(item, secondsLeft);
            writeAt(player, slot, item);
            LAST_SHOWN.put(id, secondsLeft);
        }
    }

    // ─────────────────────────────────────────────────────────────
    //  DETONATION
    // ─────────────────────────────────────────────────────────────

    /** Removes the cursed item and deals 19 damage to the holder. No explosion. */
    private static void detonate(Player player, CurseSlot slot) {
        removeAt(player, slot);

        // Normal (armor-reducible) damage to the player who carried the item.
        DamageSource source = DamageSource.builder(DamageType.GENERIC).build();
        player.damage(DETONATION_DAMAGE, source);

        ConsoleLogger.warn("[SelfDestruct] " + player.getName()
                + " — Curse of Self-Destruct detonated (19 damage, item destroyed).");
    }

    // ─────────────────────────────────────────────────────────────
    //  INVENTORY HELPERS
    // ─────────────────────────────────────────────────────────────

    /** Returns the location of the first cursed item in the player's inventory, or null. */
    private static CurseSlot findCursedSlot(Player player) {
        PlayerInventory inv = player.getInventory();

        ItemStack[] storage = inv.getStorageContents();
        for (int i = 0; i < storage.length; i++) {
            if (Enchantment.isCursed(storage[i])) return new CurseSlot(KIND_STORAGE, i);
        }
        ItemStack[] armor = inv.getArmorContents();
        for (int i = 0; i < armor.length; i++) {
            if (Enchantment.isCursed(armor[i])) return new CurseSlot(KIND_ARMOR, i);
        }
        if (Enchantment.isCursed(inv.getItemInOffHand())) return new CurseSlot(KIND_OFFHAND, 0);
        if (Enchantment.isCursed(inv.getItemInMainHand())) return new CurseSlot(KIND_MAINHAND, 0);
        if (Enchantment.isCursed(player.getOpenInventory().getCursor())) return new CurseSlot(KIND_CURSOR, 0);
        return null;
    }

    /** Reads the stack at the given location. */
    private static ItemStack readAt(Player player, CurseSlot slot) {
        PlayerInventory inv = player.getInventory();
        return switch (slot.kind()) {
            case KIND_STORAGE -> inv.getItem(slot.index());
            case KIND_ARMOR -> {
                ItemStack[] armor = inv.getArmorContents();
                yield slot.index() < armor.length ? armor[slot.index()] : null;
            }
            case KIND_OFFHAND -> inv.getItemInOffHand();
            case KIND_MAINHAND -> inv.getItemInMainHand();
            case KIND_CURSOR -> player.getOpenInventory().getCursor();
            default -> null; // unreachable
        };
    }

    /** Writes the stack (or removes it when null) at the given location. */
    private static void writeAt(Player player, CurseSlot slot, ItemStack item) {
        PlayerInventory inv = player.getInventory();
        switch (slot.kind()) {
            case KIND_STORAGE -> inv.setItem(slot.index(), item);
            case KIND_ARMOR -> {
                ItemStack[] armor = inv.getArmorContents();
                if (slot.index() < armor.length) {
                    armor[slot.index()] = item;
                    inv.setArmorContents(armor);
                }
            }
            case KIND_OFFHAND -> inv.setItemInOffHand(item);
            case KIND_MAINHAND -> inv.setItemInMainHand(item);
            case KIND_CURSOR -> player.getOpenInventory().setCursor(item);
            default -> { /* unreachable */ }
        }
    }

    /** Removes the stack at the given location. */
    private static void removeAt(Player player, CurseSlot slot) {
        writeAt(player, slot, null);
    }

    // ─────────────────────────────────────────────────────────────
    //  EVENTS
    // ─────────────────────────────────────────────────────────────

    /**
     * Leaving the game does NOT reset the countdown — the start time is stored on
     * the item in PDC, so the timer keeps elapsing while the player is offline.
     * Only the display cache entry is dropped.
     */
    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        LAST_SHOWN.remove(event.getPlayer().getUniqueId());
    }

    // ─────────────────────────────────────────────────────────────
    //  REGISTRATION
    // ─────────────────────────────────────────────────────────────

    /**
     * Starts the countdown sweep and registers the quit cleanup.
     */
    public static void register(Main plugin) {
        Bukkit.getPluginManager().registerEvents(new EnchantmentListener(), plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, EnchantmentListener::sweepAllPlayers,
                SWEEP_INTERVAL_TICKS, SWEEP_INTERVAL_TICKS);
        ConsoleLogger.info("[SelfDestruct] Listener registered (silent 30s countdown sweep every tick).");
    }
}
