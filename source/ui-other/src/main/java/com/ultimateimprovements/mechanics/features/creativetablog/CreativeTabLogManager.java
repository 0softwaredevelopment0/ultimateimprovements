package com.ultimateimprovements.mechanics.features.creativetablog;

import com.ultimateimprovements.core.Main;
import com.ultimateimprovements.database.LoggerStateStore;
import com.ultimateimprovements.util.ConsoleLogger;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.craftbukkit.CraftServer;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryCreativeEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

/**
 * Creative Tab (CT) packet logger.
 *
 * <p>Every {@link InventoryCreativeEvent} is the server-side representation of a
 * creative-mode slot packet ({@code ServerboundSetCreativeModeSlotPacket}). When
 * the runtime logger is switched on ({@code /ui logs ctp on}) and the acting
 * player is on the watch list, the event is written to the configured target
 * (console, permission holders, or both) together with an SNBT diff of the
 * item before and after the packet.</p>
 *
 * <p>The diff shows only what was <b>new</b>, <b>changed/overridden</b> or
 * <b>removed</b> — never the full item NBT that {@code /ui item view} prints.
 * Example:</p>
 * <pre>{@code
 * {new:{count:2},changed:{components:{"minecraft:custom_name":'"Gold"'}},removed:{"components.lore":[...]}}
 * }</pre>
 *
 * <p>The module switch and defaults live in {@code UI-Other.toml} under
 * {@code [features.creative_tab_log]}: {@code enabled}, {@code target},
 * {@code receive_permission} and {@code max_diff_chars} (the per-record SNBT
 * cap, 16,000 by default, re-read by {@code /ui reload}). The runtime on/off
 * switch, delivery target and watch-list rules are stored in the shared
 * SQLite {@code ui_state} table and survive server restarts.</p>
 */
public final class CreativeTabLogManager implements Listener {

    /** Sender / recipient target. */
    public enum Target {
        CONSOLE,
        ADMINS,
        BOTH;

        public static Target parse(String raw) {
            if (raw == null) return null;
            return switch (raw.toLowerCase(Locale.ROOT)) {
                case "console" -> CONSOLE;
                case "admins" -> ADMINS;
                case "both" -> BOTH;
                default -> null;
            };
        }

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** Result of an add/remove operation, translated by the command layer. */
    public enum ChangeResult {
        OK,
        ALREADY,
        NOT_FOUND,
        NOT_LISTED
    }

    private static CreativeTabLogManager instance;

    /** Config: master switch (on by default). */
    private static boolean moduleEnabled = true;
    private static Target configTarget = Target.CONSOLE;
    private static String receivePermission = "ui.ctplog.receive";

    static final int DEFAULT_MAX_DIFF_CHARS = 16_000;
    /** Bounds for a misconfigured file: below this records are useless, above this a chat packet may be too large. */
    static final int MIN_DIFF_CHARS = 100;
    static final int MAX_DIFF_CHARS_LIMIT = 100_000;

    /** Config: cap on the SNBT diff (characters) sent with one record. */
    private static int maxDiffChars = DEFAULT_MAX_DIFF_CHARS;

    // ── runtime state (not persisted; off + empty on startup) ──
    private boolean loggingOn = false;
    private Target target = Target.CONSOLE;
    private boolean targetInitialized = false;
    private boolean allPlayers = false;
    private final Map<UUID, String> watched = new LinkedHashMap<>();
    private final Set<UUID> excluded = new LinkedHashSet<>();

    // ── statistics ──
    private long totalPackets = 0;
    private long lastPacketAt = 0;
    private String lastPacketPlayer = null;

    private CreativeTabLogManager() {
    }

    // =========================
    // LIFECYCLE
    // =========================

    public static CreativeTabLogManager init(Main plugin) {
        if (instance != null) {
            org.bukkit.event.HandlerList.unregisterAll(instance);
        }
        instance = new CreativeTabLogManager();
        reloadConfig();
        instance.loadPersistentState();
        plugin.getServer().getPluginManager().registerEvents(instance, plugin);
        ConsoleLogger.info("[CreativeTabLog] Initialized. moduleEnabled=" + moduleEnabled
                + " target=" + configTarget.id());
        return instance;
    }

    public static void shutdown() {
        if (instance != null) {
            org.bukkit.event.HandlerList.unregisterAll(instance);
            instance = null;
        }
    }

    public static void reloadConfig() {
        var cfg = Main.getInstance().getConfig()
                .getConfigurationSection("features.creative_tab_log");
        if (cfg == null) {
            moduleEnabled = true;
            configTarget = Target.CONSOLE;
            receivePermission = "ui.ctplog.receive";
            maxDiffChars = DEFAULT_MAX_DIFF_CHARS;
            ConsoleLogger.warn("[CreativeTabLog] No config section "
                    + "'features.creative_tab_log' found, using defaults");
            return;
        }

        moduleEnabled = cfg.getBoolean("enabled", true);
        Target parsed = Target.parse(cfg.getString("target", "console"));
        configTarget = parsed == null ? Target.CONSOLE : parsed;
        receivePermission = cfg.getString("receive_permission", "ui.ctplog.receive");
        maxDiffChars = clampDiffChars(
                cfg.getInt("max_diff_chars", DEFAULT_MAX_DIFF_CHARS));

        CreativeTabLogManager mgr = instance;
        if (mgr != null && !mgr.targetInitialized) {
            mgr.target = configTarget;
        }

        ConsoleLogger.info("[CreativeTabLog] Config reloaded: enabled=" + moduleEnabled
                + " target=" + configTarget.id()
                + " receivePermission=" + receivePermission
                + " maxDiffChars=" + maxDiffChars);
    }

    /** Keeps a configured {@code max_diff_chars} inside the safe packet range. */
    static int clampDiffChars(int configured) {
        return Math.min(MAX_DIFF_CHARS_LIMIT, Math.max(MIN_DIFF_CHARS, configured));
    }

    public static CreativeTabLogManager getInstance() {
        return instance;
    }

    public static boolean isModuleEnabled() {
        return moduleEnabled;
    }

    public static String getReceivePermission() {
        return receivePermission;
    }

    public boolean isLoggingOn() {
        return loggingOn && moduleEnabled;
    }

    public void setLoggingOn(boolean on) {
        this.loggingOn = on;
        persistState();
    }

    public Target getTarget() {
        return target;
    }

    public void setTarget(Target target) {
        this.target = target == null ? Target.CONSOLE : target;
        this.targetInitialized = true;
        persistState();
    }

    private static final String STATE_NAMESPACE = "logger_ctp";

    private void loadPersistentState() {
        LoggerStateStore.Snapshot state = LoggerStateStore.load(
                STATE_NAMESPACE, false, configTarget.id());
        if (!state.persisted()) return;

        loggingOn = state.enabled();
        target = state.targetOverridden() ? Target.parse(state.target()) : configTarget;
        if (target == null) target = configTarget;
        targetInitialized = state.targetOverridden();
        allPlayers = state.allPlayers();
        watched.putAll(state.watched());
        excluded.addAll(state.excluded());
    }

    private void persistState() {
        LoggerStateStore.save(STATE_NAMESPACE, new LoggerStateStore.Snapshot(
                loggingOn, target.id(), targetInitialized, allPlayers,
                watched, excluded, true));
    }

    // =========================
    // WATCH LIST
    // =========================

    public boolean isAllPlayers() {
        return allPlayers;
    }

    public int watchedCount() {
        if (!allPlayers) return watched.size();
        int online = 0;
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!excluded.contains(player.getUniqueId())) online++;
        }
        return online;
    }

    /** Names currently watched, in a stable order. */
    public List<String> watchedNames() {
        if (allPlayers) {
            List<String> names = new ArrayList<>();
            for (Player player : Bukkit.getOnlinePlayers()) {
                if (!excluded.contains(player.getUniqueId())) names.add(player.getName());
            }
            names.sort(String.CASE_INSENSITIVE_ORDER);
            return names;
        }
        List<String> names = new ArrayList<>(watched.values());
        names.sort(String.CASE_INSENSITIVE_ORDER);
        return names;
    }

    public ChangeResult addPlayer(String name) {
        OfflinePlayer offline = resolvePlayer(name);
        if (offline == null) return ChangeResult.NOT_FOUND;

        UUID id = offline.getUniqueId();
        if (allPlayers) {
            boolean wasExcluded = excluded.remove(id);
            if (wasExcluded) persistState();
            return wasExcluded ? ChangeResult.OK : ChangeResult.ALREADY;
        }
        if (watched.containsKey(id)) return ChangeResult.ALREADY;
        watched.put(id, displayName(offline, name));
        persistState();
        return ChangeResult.OK;
    }

    public ChangeResult removePlayer(String name) {
        OfflinePlayer offline = resolvePlayer(name);
        if (offline == null) return ChangeResult.NOT_FOUND;

        UUID id = offline.getUniqueId();
        if (allPlayers) {
            if (excluded.contains(id)) return ChangeResult.NOT_LISTED;
            excluded.add(id);
            persistState();
            return ChangeResult.OK;
        }
        if (watched.remove(id) == null) return ChangeResult.NOT_LISTED;
        persistState();
        return ChangeResult.OK;
    }

    public void addAll() {
        allPlayers = true;
        watched.clear();
        excluded.clear();
        persistState();
    }

    public void removeAll() {
        allPlayers = false;
        watched.clear();
        excluded.clear();
        persistState();
    }

    private boolean isWatched(Player player) {
        if (!allPlayers) return watched.containsKey(player.getUniqueId());
        return !excluded.contains(player.getUniqueId());
    }

    private static OfflinePlayer resolvePlayer(String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) return online;
        OfflinePlayer cached = Bukkit.getOfflinePlayerIfCached(name);
        return cached == null || (!cached.hasPlayedBefore() && !cached.isOnline()) ? null : cached;
    }

    private static String displayName(OfflinePlayer player, String fallback) {
        String name = player.getName();
        return name == null || name.isBlank() ? fallback : name;
    }

    // =========================
    // STATISTICS
    // =========================

    public long getTotalPackets() {
        return totalPackets;
    }

    public long getLastPacketAt() {
        return lastPacketAt;
    }

    public String getLastPacketPlayer() {
        return lastPacketPlayer;
    }

    // =========================
    // PACKET RECORDING
    // =========================

    /**
     * Creative-mode slot packet hook. Runs at MONITOR without
     * {@code ignoreCancelled}, so blocked crash-item attempts are recorded too
     * (they are marked as cancelled in the log).
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onCreativeSlot(InventoryCreativeEvent event) {
        if (!isLoggingOn()) return;
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (!isWatched(player)) return;

        ItemStack before = event.getCurrentItem();
        ItemStack after = event.getCursor();

        String diff;
        try {
            diff = diffSnbt(before, after);
        } catch (Throwable t) {
            diff = "(SNBT diff failed: " + t.getClass().getSimpleName()
                    + ": " + t.getMessage() + ")";
        }

        totalPackets++;
        lastPacketAt = System.currentTimeMillis();
        lastPacketPlayer = player.getName();

        emit(player, event, diff);
    }

    private void emit(Player player, InventoryCreativeEvent event, String diff) {
        String action = event.getAction() == null ? "?" : event.getAction().name();
        boolean cancelled = event.isCancelled();

        String safe = diff == null || diff.isBlank() ? "(no changes)" : diff;
        String body = safe.length() > maxDiffChars
                ? safe.substring(0, maxDiffChars) + "… (truncated)"
                : safe;

        // Persist first (DB is the source of truth; export writes files).
        com.ultimateimprovements.logs.ActionLogStore.insert(
                com.ultimateimprovements.logs.LogType.CTP,
                player.getName(),
                player.getName() + " slot=" + event.getRawSlot()
                        + " action=" + action
                        + (cancelled ? " CANCELLED" : "")
                        + " " + body);

        // One packet = one log record: the header and the SNBT diff are a
        // single message, so console logs and chat never split an event.
        Component message = Component.text("[CT] ", NamedTextColor.DARK_AQUA)
                .append(Component.text(player.getName(), NamedTextColor.YELLOW))
                .append(Component.text(" slot=" + event.getRawSlot()
                        + " action=" + action, NamedTextColor.GRAY));
        if (cancelled) {
            message = message.append(Component.text(" CANCELLED", NamedTextColor.RED));
        }
        message = message.append(Component.text(" " + body, NamedTextColor.WHITE));

        sendToTargets(message);
    }

    private void sendToTargets(Component message) {
        Target current = target == null ? Target.CONSOLE : target;
        if (current == Target.CONSOLE || current == Target.BOTH) {
            try {
                Bukkit.getConsoleSender().sendMessage(message);
            } catch (RuntimeException ignored) {
                // Server not running (tests / early startup).
            }
        }
        if (current == Target.ADMINS || current == Target.BOTH) {
            for (Player online : Bukkit.getOnlinePlayers()) {
                if (online.hasPermission(receivePermission)) {
                    online.sendMessage(message);
                }
            }
        }
    }

    // =========================
    // SNBT DIFF
    // =========================

    /**
     * Builds a compact SNBT compound containing only the differences between
     * the two items: {@code new}, {@code changed} and {@code removed} subtrees.
     */
    static String diffSnbt(ItemStack before, ItemStack after) {
        CompoundTag oldTag = toTag(before);
        CompoundTag newTag = toTag(after);

        if (oldTag == null && newTag == null) return "(empty → empty)";

        CompoundTag added = new CompoundTag();
        CompoundTag changed = new CompoundTag();
        CompoundTag removed = new CompoundTag();

        if (oldTag == null) {
            // The whole item is new.
            added.put("item", newTag);
        } else if (newTag == null) {
            // The whole item was cleared.
            removed.put("item", oldTag);
        } else {
            diffCompound("", oldTag, newTag, added, changed, removed);
        }

        CompoundTag root = new CompoundTag();
        if (!added.isEmpty()) root.put("new", added);
        if (!changed.isEmpty()) root.put("changed", changed);
        if (!removed.isEmpty()) root.put("removed", removed);

        return root.isEmpty() ? "(no changes)" : root.toString();
    }

    private static void diffCompound(String path,
                                     CompoundTag oldTag,
                                     CompoundTag newTag,
                                     CompoundTag added,
                                     CompoundTag changed,
                                     CompoundTag removed) {
        Set<String> keys = new TreeSet<>();
        keys.addAll(oldTag.keySet());
        keys.addAll(newTag.keySet());

        for (String key : keys) {
            Tag oldValue = oldTag.get(key);
            Tag newValue = newTag.get(key);
            String childPath = path.isEmpty() ? key : path + "." + key;

            if (oldValue == null) {
                added.put(key, newValue);
            } else if (newValue == null) {
                removed.put(childPath, oldValue);
            } else if (oldValue instanceof CompoundTag oldCompound
                    && newValue instanceof CompoundTag newCompound) {
                CompoundTag nestedAdded = new CompoundTag();
                CompoundTag nestedChanged = new CompoundTag();
                diffCompound(childPath, oldCompound, newCompound,
                        nestedAdded, nestedChanged, removed);
                if (!nestedAdded.isEmpty()) added.put(key, nestedAdded);
                if (!nestedChanged.isEmpty()) changed.put(key, nestedChanged);
            } else if (!oldValue.equals(newValue)) {
                changed.put(key, newValue);
            }
        }
    }

    private static CompoundTag toTag(ItemStack item) {
        if (item == null || item.getType().isAir()) return null;
        try {
            var nms = CraftItemStack.asNMSCopy(item);
            RegistryOps<Tag> ops = ((CraftServer) Bukkit.getServer())
                    .getServer()
                    .registryAccess()
                    .createSerializationContext(NbtOps.INSTANCE);
            Tag tag = net.minecraft.world.item.ItemStack.CODEC.encodeStart(ops, nms)
                    .result()
                    .orElse(null);
            return tag instanceof CompoundTag compound ? compound : null;
        } catch (Throwable t) {
            return null;
        }
    }
}
