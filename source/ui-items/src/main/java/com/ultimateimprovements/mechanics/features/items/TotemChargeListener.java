package com.ultimateimprovements.mechanics.features.items;

import com.ultimateimprovements.core.Keys;
import com.ultimateimprovements.core.Main;
import com.ultimateimprovements.util.MessageUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityResurrectEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.AnvilInventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.view.AnvilView;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.List;
import java.util.function.Consumer;

/**
 * ⚡ Totem Charge System
 * <p>
 * <b>Mechanics:</b>
 * <ul>
 *   <li>A vanilla totem counts as charge 1 and behaves exactly like vanilla</li>
 *   <li>Totem + netherite scrap on an anvil: each scrap adds +1 charge, the whole
 *       stack is consumed in one craft (up to the configured charge limit)</li>
 *   <li>A charged totem (charge &gt;= 2) spends 1 charge on death instead of being
 *       consumed; when its charge drops to 1 it turns back into a vanilla totem</li>
 *   <li>Without PDC {@code TOTEM_CHARGE} — vanilla behavior (not overridden)</li>
 *   <li>On fatal damage the charged totem triggers BEFORE death (via EntityDamageEvent)</li>
 *   <li>Legacy PDC charge &lt;= 1 is auto-converted back to a plain vanilla totem</li>
 *   <li>Charged name/lore are kept in sync on acquisition, inventory access and a 5s task</li>
 * </ul>
 */
public class TotemChargeListener implements Listener {

    /** Charge of a plain vanilla totem (implicit, no PDC). */
    public static final int VANILLA_CHARGE = 1;
    /** Lowest charge stored on a charged totem; 1 means vanilla, so anything below 2 is vanilla. */
    public static final int MIN_CHARGED = 2;

    private static final String CONFIG_LIMIT_PATH = "totem_charge.charge_limit";
    private static final int DEFAULT_CHARGE_LIMIT = 1024;

    private static final Component CHARGED_NAME =
            MessageUtil.parse("<!italic><white>Charged totem");

    // =========================
    // CHARGE DATA / DISPLAY
    // =========================

    /**
     * Returns the configured maximum charge, or {@code -1} when unlimited.
     * Values below -1 are treated as unlimited; 0 is treated as 1 (vanilla only).
     */
    public static int getChargeLimit() {
        int raw = Main.getInstance().getConfig().getInt(CONFIG_LIMIT_PATH, DEFAULT_CHARGE_LIMIT);
        if (raw < 0) return -1;
        return Math.max(VANILLA_CHARGE, raw);
    }

    private static boolean isVanillaTotem(ItemStack item) {
        return item != null && item.getType() == Material.TOTEM_OF_UNDYING && !isChargedTotem(item);
    }

    /** True for a totem carrying an effective charge >= 2. */
    public static boolean isChargedTotem(ItemStack item) {
        if (item == null || item.getType() != Material.TOTEM_OF_UNDYING) return false;
        if (!item.hasItemMeta()) return false;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return false;
        var pdc = meta.getPersistentDataContainer();
        if (!pdc.has(Keys.TOTEM_CHARGE, PersistentDataType.INTEGER)) return false;
        int charge = pdc.getOrDefault(Keys.TOTEM_CHARGE, PersistentDataType.INTEGER, 0);
        return charge >= MIN_CHARGED;
    }

    /**
     * Effective charge of a totem: 1 for vanilla (or legacy PDC <= 1), the stored
     * charge for a charged totem. Returns 0 for a non-totem item.
     */
    public static int getCharge(ItemStack item) {
        if (item == null || item.getType() != Material.TOTEM_OF_UNDYING) return 0;
        if (!item.hasItemMeta()) return VANILLA_CHARGE;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return VANILLA_CHARGE;
        var pdc = meta.getPersistentDataContainer();
        if (!pdc.has(Keys.TOTEM_CHARGE, PersistentDataType.INTEGER)) return VANILLA_CHARGE;
        int charge = pdc.getOrDefault(Keys.TOTEM_CHARGE, PersistentDataType.INTEGER, 0);
        return charge >= MIN_CHARGED ? charge : VANILLA_CHARGE;
    }

    private static List<Component> chargedLore(int charge) {
        return List.of(
                MessageUtil.parse("<!italic><gray>Charged using netherite scrap"),
                MessageUtil.parse("<!italic><gray>Charge it in anvil with netherite scrap"),
                MessageUtil.parse("<!italic><white>Charge: <gray>" + charge)
        );
    }

    private static void applyChargedMeta(ItemMeta meta, int charge) {
        var pdc = meta.getPersistentDataContainer();
        pdc.set(Keys.TOTEM_CHARGE, PersistentDataType.INTEGER, charge);
        meta.displayName(CHARGED_NAME);
        meta.lore(chargedLore(charge));
    }

    /**
     * Writes the given charge onto a totem item. Charge <= 1 turns it into a plain
     * vanilla totem (removing the PDC tag, name and lore); charge >= 2 writes the
     * standard charged name/lore. The charge is clamped to the configured limit
     * (when one is set). Returns true when the item was modified.
     */
    public static boolean setCharge(ItemStack item, int charge) {
        if (item == null || item.getType() != Material.TOTEM_OF_UNDYING) return false;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return false;

        int limit = getChargeLimit();
        if (limit != -1 && charge > limit) {
            charge = limit;
        }

        if (charge < MIN_CHARGED) {
            resetToVanilla(meta);
        } else {
            applyChargedMeta(meta, charge);
        }
        item.setItemMeta(meta);
        return true;
    }

    private static void resetToVanilla(ItemMeta meta) {
        meta.getPersistentDataContainer().remove(Keys.TOTEM_CHARGE);
        meta.displayName(null);
        meta.lore(null);
    }

    /**
     * Normalizes a totem item in place:
     * <ul>
     *   <li>legacy PDC charge <= 1 → plain vanilla totem;</li>
     *   <li>charged totem with missing/stale name or lore → standard display;</li>
     *   <li>plain vanilla totem → untouched.</li>
     * </ul>
     *
     * @return true when the item stack was modified
     */
    public static boolean normalizeTotem(ItemStack item) {
        if (item == null || item.getType() != Material.TOTEM_OF_UNDYING) return false;
        if (!item.hasItemMeta()) return false;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return false;

        var pdc = meta.getPersistentDataContainer();
        if (!pdc.has(Keys.TOTEM_CHARGE, PersistentDataType.INTEGER)) return false;

        int charge = pdc.getOrDefault(Keys.TOTEM_CHARGE, PersistentDataType.INTEGER, 0);
        if (charge < MIN_CHARGED) {
            resetToVanilla(meta);
            item.setItemMeta(meta);
            return true;
        }

        List<Component> expectedLore = chargedLore(charge);
        if (CHARGED_NAME.equals(meta.displayName()) && expectedLore.equals(meta.lore())) {
            return false;
        }
        applyChargedMeta(meta, charge);
        item.setItemMeta(meta);
        return true;
    }

    // =========================
    // ANVIL: totem + netherite scrap stack → +N charge
    // =========================
    @EventHandler(priority = EventPriority.NORMAL)
    public void onPrepareAnvil(PrepareAnvilEvent event) {
        AnvilInventory inv = event.getInventory();
        ItemStack slot0 = inv.getItem(0);
        ItemStack slot1 = inv.getItem(1);

        if (slot0 == null || slot0.getType() != Material.TOTEM_OF_UNDYING) return;
        if (slot1 == null || slot1.getType() != Material.NETHERITE_SCRAP) return;

        int currentCharge = getCharge(slot0);
        int scrapCount = slot1.getAmount();

        int limit = getChargeLimit();
        // An unlimited totem is still bounded by the 32-bit PDC integer storage.
        int maxCharge = limit == -1 ? Integer.MAX_VALUE : limit;
        if (currentCharge >= maxCharge) {
            event.setResult(null);
            return;
        }

        int add = Math.min(scrapCount, maxCharge - currentCharge);
        if (add <= 0) {
            event.setResult(null);
            return;
        }

        // Safe from overflow: add <= maxCharge - currentCharge <= Integer.MAX_VALUE.
        int newCharge = currentCharge + add;
        ItemStack result = slot0.clone();
        setCharge(result, newCharge);

        event.setResult(result);
        setAnvilCost(event.getView(), 0, add);
    }

    // =========================
    // ⚡ FATAL DAMAGE: intercept BEFORE death (charged totems only)
    // =========================
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onFatalDamage(EntityDamageEvent event) {
        if (event.isCancelled()) return;
        if (!(event.getEntity() instanceof Player player)) return;

        if (event.getCause() == EntityDamageEvent.DamageCause.VOID) return;

        double finalDamage = event.getFinalDamage();
        double health = player.getHealth();

        if (health - finalDamage > 0) return;

        FoundTotem totem = findUsableTotem(player);
        if (totem == null) return;

        event.setCancelled(true);
        activateTotem(player, totem);
    }

    private record FoundTotem(ItemStack item, Consumer<ItemStack> setter) {}

    private static FoundTotem findUsableTotem(Player player) {
        var inv = player.getInventory();

        // A plain vanilla totem in a hand must keep its native behavior.
        ItemStack offhand = inv.getItemInOffHand();
        if (isChargedTotem(offhand)) return new FoundTotem(offhand, inv::setItemInOffHand);
        if (isVanillaTotem(offhand)) return null;

        ItemStack mainhand = inv.getItemInMainHand();
        if (isChargedTotem(mainhand)) return new FoundTotem(mainhand, inv::setItemInMainHand);
        if (isVanillaTotem(mainhand)) return null;

        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack item = inv.getItem(i);
            if (isChargedTotem(item)) {
                int idx = i;
                return new FoundTotem(item, stack -> inv.setItem(idx, stack));
            }
        }

        return null;
    }

    // =========================
    // TOTEM USE: spend a charge instead of the item (charged totems only)
    // =========================
    @EventHandler(priority = EventPriority.NORMAL)
    public void onEntityResurrect(EntityResurrectEvent event) {
        if (event.isCancelled()) return;
        if (!(event.getEntity() instanceof Player player)) return;

        var hand = event.getHand();
        if (hand == null) return;

        ItemStack totem = player.getInventory().getItem(hand);
        if (!isChargedTotem(totem)) return;

        event.setCancelled(true);
        spendCharge(totem);
        player.getInventory().setItem(hand, totem);
        applyTotemEffects(player);
    }

    // =========================
    // TOTEM ACTIVATION: consume a charge + effects
    // =========================
    private static void activateTotem(Player player, FoundTotem totem) {
        spendCharge(totem.item());
        totem.setter().accept(totem.item());
        applyTotemEffects(player);
    }

    private static void spendCharge(ItemStack totem) {
        int nextCharge = Math.max(VANILLA_CHARGE, getCharge(totem) - 1);
        setCharge(totem, nextCharge);
    }

    // =========================
    // TOTEM EFFECTS
    // =========================
    private static void applyTotemEffects(Player player) {
        player.setHealth(1.0);

        for (var effect : player.getActivePotionEffects()) {
            player.removePotionEffect(effect.getType());
        }

        player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 900, 1));
        player.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, 100, 1));
        player.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, 800, 0));

        player.getWorld().spawnParticle(
                Particle.TOTEM_OF_UNDYING,
                player.getLocation().add(0, 1, 0),
                30, 0.5, 0.5, 0.5, 0.5
        );
        player.getWorld().playSound(player.getLocation(), Sound.ITEM_TOTEM_USE, 1.0f, 1.0f);
    }

    // =========================
    // ITEM PICKUP
    // =========================
    @EventHandler(priority = EventPriority.MONITOR)
    public void onItemPickup(EntityPickupItemEvent event) {
        if (event.isCancelled()) return;
        if (!(event.getEntity() instanceof Player player)) return;

        ItemStack item = event.getItem().getItemStack();
        if (normalizeTotem(item)) {
            event.getItem().setItemStack(item);
        }
    }

    // =========================
    // INVENTORY OPEN
    // =========================
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInventoryOpen(InventoryOpenEvent event) {
        if (!(event.getPlayer() instanceof Player player)) return;
        ensureTotemState(player);
    }

    // =========================
    // INVENTORY CLICK
    // =========================
    @EventHandler(priority = EventPriority.MONITOR)
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;

        ItemStack current = event.getCurrentItem();
        if (current != null && normalizeTotem(current)) {
            event.setCurrentItem(current);
        }

        ItemStack cursor = event.getCursor();
        if (cursor != null && normalizeTotem(cursor)) {
            event.getView().setCursor(cursor);
        }
    }

    // =========================
    // PLAYER JOIN
    // =========================
    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerJoin(PlayerJoinEvent event) {
        ensureTotemState(event.getPlayer());
    }

    // =========================
    // UTILITIES
    // =========================

    private static void ensureTotemState(Player player) {
        var inv = player.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack item = inv.getItem(i);
            if (item != null && normalizeTotem(item)) {
                inv.setItem(i, item);
            }
        }
    }

    // =========================
    // PERIODIC TASK (every 5s — defence-in-depth)
    // =========================
    public static void startPeriodicLoreCheck() {
        new BukkitRunnable() {
            @Override
            public void run() {
                for (Player player : Bukkit.getOnlinePlayers()) {
                    ensureTotemState(player);
                }
            }
        }.runTaskTimer(Main.getInstance(), 100L, 100L); // every 5 seconds
    }

    // =========================
    // ANVIL COST
    // =========================
    private static void setAnvilCost(AnvilView view, int repairCost, int repairCostAmount) {
        view.setRepairCost(repairCost);
        view.setRepairItemCountCost(repairCostAmount);
    }
}
