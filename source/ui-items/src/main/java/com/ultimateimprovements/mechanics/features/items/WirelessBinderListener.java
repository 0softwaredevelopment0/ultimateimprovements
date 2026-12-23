package com.ultimateimprovements.mechanics.features.items;

import com.ultimateimprovements.config.MessagesManager;
import com.ultimateimprovements.core.Main;
import com.ultimateimprovements.core.hooks.CoreHooks;
import com.ultimateimprovements.database.PlayerSettingsDB;
import com.ultimateimprovements.util.ConsoleLogger;
import com.ultimateimprovements.util.DurationUtil;
import com.ultimateimprovements.util.MessageUtil;
import com.ultimateimprovements.util.SoundUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockDispenseEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * WR Binder interactions and the chat menu it opens.
 * <ul>
 *   <li><b>Shift + RMB</b> — open the wireless binding chat menu and spend one
 *       durability point. The menu carries three clickable buttons that run
 *       {@code /ui wirelessbind on|off|status}.</li>
 *   <li><b>Any other click / attack</b> — cancelled. The binder is a wooden
 *       spear base, but it must never behave like a spear: interaction is
 *       cancelled here and attack packets are dropped by
 *       {@link WirelessBinderPacketGuard}.</li>
 *   <li><b>Last durability point</b> — the item breaks like a normal tool
 *       (stack removed, break sound, {@code broken} message).</li>
 * </ul>
 * Opening the menu also grants the short command window checked by
 * {@code /ui wirelessbind}, so typing the command without ever using the item
 * is refused. The window length is {@code wireless_binder.unlock_window}
 * (default {@code 1m}); the menu hint shown on a plain right-click can be
 * turned off with {@code wireless_binder.show_hint}.
 * <p>
 * Activations are rate-limited by {@code wireless_binder.cooldown} (default
 * {@code 1s}). While it runs, Shift+RMB does nothing at all — no durability,
 * no menu, no command window — and only the {@code cooldown} action-bar line
 * with the remaining and total time is shown.
 */
public final class WirelessBinderListener implements Listener {

    /** Default activation cooldown ({@code wireless_binder.cooldown}). */
    private static final long DEFAULT_COOLDOWN_MS = 1000L;

    private static final Map<UUID, Long> COOLDOWN_UNTIL = new ConcurrentHashMap<>();

    private static boolean enabled = true;
    private static boolean showHint = true;
    private static long cooldownMs = DEFAULT_COOLDOWN_MS;
    private static Sound openSound = Sound.BLOCK_NOTE_BLOCK_PLING;
    private static Sound breakSound = Sound.ENTITY_ITEM_BREAK;

    private WirelessBinderListener() {}

    public static void init(Main plugin) {
        reloadConfig();
        plugin.getServer().getPluginManager().registerEvents(new WirelessBinderListener(), plugin);
        WirelessBinderPacketGuard.init(plugin);
    }

    /** Reads the {@code [wireless_binder]} section of {@code configs/UI-Items.toml}. */
    public static void reloadConfig() {
        Main main = Main.getInstance();
        if (main == null) return;
        FileConfiguration cfg = main.getConfig();
        enabled = cfg.getBoolean("wireless_binder.enabled", true);
        showHint = cfg.getBoolean("wireless_binder.show_hint", true);
        cooldownMs = readCooldown(cfg);
        openSound = SoundUtil.getSound(cfg.getString("wireless_binder.open_sound"),
                Sound.BLOCK_NOTE_BLOCK_PLING);
        breakSound = SoundUtil.getSound(cfg.getString("wireless_binder.break_sound"),
                Sound.ENTITY_ITEM_BREAK);
        CoreHooks.setWirelessBinderAccessWindow(readUnlockWindow(cfg));
        WirelessBinderPacketGuard.reloadConfig(main);
    }

    /**
     * Reads {@code wireless_binder.cooldown} (default {@code 1s}) into
     * milliseconds. A zero value ({@code 0}, or {@code 0} with any unit)
     * disables the cooldown. Invalid text is reported once per reload and falls
     * back to the default; a missing key silently uses the default.
     */
    private static long readCooldown(FileConfiguration cfg) {
        String raw = cfg.getString("wireless_binder.cooldown", "1s");
        long millis = DurationUtil.parseMillisAllowZero(raw);
        if (millis < 0L) {
            ConsoleLogger.warn("[WRBinder] Invalid cooldown '" + raw
                    + "' — using 1s (expected 30s, 1m, 2h, 1d, or 0 to disable)");
            return DEFAULT_COOLDOWN_MS;
        }
        return millis;
    }

    /**
     * Reads {@code wireless_binder.unlock_window} (default {@code 1m}) and
     * returns it in milliseconds. Invalid text is reported once per reload and
     * falls back to the default so the command is never permanently locked out.
     */
    private static long readUnlockWindow(FileConfiguration cfg) {
        String raw = cfg.getString("wireless_binder.unlock_window", "1m");
        long millis = DurationUtil.parseMillis(raw);
        if (millis < 0L) {
            ConsoleLogger.warn("[WRBinder] Invalid unlock_window '" + raw
                    + "' — using 1m (expected 30s, 5m, 2h, 1d or 1h30m)");
            return CoreHooks.DEFAULT_WIRELESS_BINDER_ACCESS_MS;
        }
        return millis;
    }

    public static void shutdown() {
        COOLDOWN_UNTIL.clear();
        WirelessBinderPacketGuard.shutdown();
    }

    // =========================
    // INTERACTION
    // =========================

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = false)
    public void onInteract(PlayerInteractEvent e) {
        EquipmentSlot hand = e.getHand() == null ? EquipmentSlot.HAND : e.getHand();
        ItemStack item = e.getPlayer().getInventory().getItem(hand);
        if (!WirelessBinderItem.isBinder(item)) return;

        Action action = e.getAction();
        boolean rightClick = action == Action.RIGHT_CLICK_AIR
                || action == Action.RIGHT_CLICK_BLOCK;

        // The binder never opens containers or uses the vanilla spear. Left
        // clicks are left alone so the block can still be mined normally;
        // entity attacks are cancelled below and at the packet level.
        if (rightClick) {
            e.setCancelled(true);
            e.setUseItemInHand(Event.Result.DENY);
            e.setUseInteractedBlock(Event.Result.DENY);
        }

        if (!enabled || !rightClick) return;

        Player player = e.getPlayer();
        if (!player.isSneaking()) {
            if (showHint) sendActionBar(player, "hint", "");
            return;
        }

        // A running cooldown blocks the activation completely: no durability,
        // no menu, no command window. Only the action-bar timer is shown.
        long remaining = cooldownRemaining(player);
        if (remaining > 0L) {
            sendActionBar(player, "cooldown",
                    "<yellow>✧</yellow> <gray>WR Binder is recharging: <white>%remaining%</white><dark_gray>/</dark_gray><white>%total%</white>",
                    "%remaining%", DurationUtil.formatCooldown(remaining),
                    "%total%", DurationUtil.formatCooldown(cooldownMs));
            return;
        }

        startCooldown(player);
        activate(player, item, hand);
    }

    /** Right-clicking an entity with the binder never interacts with it. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent e) {
        if (holdsBinder(e.getPlayer())) e.setCancelled(true);
    }

    /** The spear must not stab or damage anything while held as a binder. */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onAttack(EntityDamageByEntityEvent e) {
        if (e.getDamager() instanceof Player player
                && WirelessBinderItem.isBinder(player.getInventory().getItemInMainHand())) {
            e.setCancelled(true);
        }
    }

    /** A dispenser holding the binder must not fire the spear either. */
    @EventHandler(ignoreCancelled = true)
    public void onDispense(BlockDispenseEvent e) {
        if (WirelessBinderItem.isBinder(e.getItem())) e.setCancelled(true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        UUID playerId = e.getPlayer().getUniqueId();
        CoreHooks.clearWirelessBinderAccess(playerId);
        COOLDOWN_UNTIL.remove(playerId);
    }

    // =========================
    // ACTIVATION
    // =========================

    private void activate(Player player, ItemStack item, EquipmentSlot hand) {
        boolean last = WirelessBinderItem.useOnce(item);
        if (!last) {
            player.getInventory().setItem(hand, item);
        }

        // Using the item is what unlocks the command for this player.
        CoreHooks.grantWirelessBinderAccess(player.getUniqueId());

        int remaining = last ? 0 : WirelessBinderItem.remainingDurability(item);
        sendMenu(player, remaining, WirelessBinderItem.maxUses());
        SoundUtil.playSound(player, openSound, 1.0f, 1.0f);

        if (last) {
            breakItem(player, hand);
        }
    }

    private void sendMenu(Player player, int remaining, int max) {
        player.sendMessage(prefix("header"));

        boolean on = PlayerSettingsDB.isWirelessBindEnabled(player.getUniqueId());
        player.sendMessage(prefix(on ? "status_on" : "status_off"));

        String buttons = MessagesManager.getString(
                "wireless_binder.buttons",
                "<click:run_command:'/ui wirelessbind on'><hover:show_text:'<gray>Enable wireless binding</gray>'><green>[ ON ]</green></hover></click> "
                        + "<click:run_command:'/ui wirelessbind off'><hover:show_text:'<gray>Disable wireless binding</gray>'><red>[ OFF ]</red></hover></click> "
                        + "<click:run_command:'/ui wirelessbind status'><hover:show_text:'<gray>Show devices linked to the block you look at</gray>'><yellow>[ STATUS ]</yellow></hover></click>");
        player.sendMessage(prefixRaw(buttons));

        player.sendMessage(prefix(MessagesManager.getString("wireless_binder.durability",
                        "<gray>Durability: <white>%current%</white><dark_gray>/</dark_gray><white>%max%</white>")
                .replace("%current%", String.valueOf(remaining))
                .replace("%max%", String.valueOf(max))));
    }

    private void breakItem(Player player, EquipmentSlot hand) {
        player.getInventory().setItem(hand, new ItemStack(Material.AIR));
        SoundUtil.playSound(player, breakSound, 1.0f, 1.0f);
        player.sendMessage(prefix("broken"));
    }

    // =========================
    // HELPERS
    // =========================

    private static boolean holdsBinder(Player player) {
        return WirelessBinderItem.isBinder(player.getInventory().getItemInMainHand())
                || WirelessBinderItem.isBinder(player.getInventory().getItemInOffHand());
    }

    private static void sendActionBar(Player player, String key, String fallback, String... replacements) {
        String raw = MessagesManager.getString("wireless_binder." + key, fallback);
        if (raw == null || raw.isBlank()) return;
        for (int i = 0; i + 1 < replacements.length; i += 2) {
            raw = raw.replace(replacements[i], replacements[i + 1]);
        }
        player.sendActionBar(MessageUtil.parse(raw, player));
    }

    /** Milliseconds left of the player's activation cooldown (0 = ready). */
    private static long cooldownRemaining(Player player) {
        Long until = COOLDOWN_UNTIL.get(player.getUniqueId());
        if (until == null) return 0L;
        long remaining = until - System.currentTimeMillis();
        if (remaining <= 0L) {
            COOLDOWN_UNTIL.remove(player.getUniqueId());
            return 0L;
        }
        return remaining;
    }

    /** Starts (or restarts) the activation cooldown for the player. */
    private static void startCooldown(Player player) {
        if (cooldownMs <= 0L) {
            // 0 = cooldown disabled; never leave a stale deadline behind.
            COOLDOWN_UNTIL.remove(player.getUniqueId());
            return;
        }

        long now = System.currentTimeMillis();
        COOLDOWN_UNTIL.put(player.getUniqueId(), now + cooldownMs);

        // Keep the map bounded on long uptimes: expired entries are useless.
        if (COOLDOWN_UNTIL.size() > 256) {
            COOLDOWN_UNTIL.values().removeIf(until -> until <= now);
        }
    }

    /** Menu lines always carry the plugin prefix. */
    private static Component prefix(String key) {
        return MessageUtil.parse(MessageUtil.PREFIX
                + MessagesManager.getString("wireless_binder." + key, ""));
    }

    /** Menu lines that may already contain MiniMessage (buttons) keep the prefix. */
    private static Component prefixRaw(String raw) {
        return MessageUtil.parse(MessageUtil.PREFIX + raw);
    }
}
