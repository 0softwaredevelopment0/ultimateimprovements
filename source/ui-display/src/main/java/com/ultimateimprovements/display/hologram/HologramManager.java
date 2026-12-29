package com.ultimateimprovements.display.hologram;

import com.ultimateimprovements.core.Keys;
import com.ultimateimprovements.core.UIDisplay;
import com.ultimateimprovements.util.ConsoleLogger;
import com.ultimateimprovements.util.MessageUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Manages persistent holograms (one {@link TextDisplay} entity per hologram).
 * <p>
 * Lifecycle:
 * <ul>
 *   <li><b>save</b> — every change writes the hologram row (lines, parameters,
 *       world/coordinates and entity UUID identity) to SQLite.</li>
 *   <li><b>spawn/adopt</b> — the entity carries the raw hologram name in its PDC
 *       (entity NBT). On startup and chunk load an existing entity with the
 *       matching identity is adopted and refreshed; otherwise a new one is
 *       spawned and its UUID is written back to the database.</li>
 *   <li><b>cleanup</b> — tagged entities that no longer match a hologram (removed
 *       hologram or moved away) are removed when their chunk loads.</li>
 * </ul>
 */
public final class HologramManager {

    /** How many hologram rows fit on one list page. */
    public static final int PER_PAGE = 5;

    private static volatile HologramManager instance;

    private final Map<String, Hologram> holograms = new LinkedHashMap<>();
    private final HologramListener listener = new HologramListener();
    private BukkitTask respawnTask;

    private HologramManager() {}

    public static HologramManager getInstance() {
        return instance;
    }

    // =========================
    // LIFECYCLE
    // =========================

    public static synchronized void init() {
        shutdown();
        HologramManager manager = new HologramManager();
        instance = manager;

        HologramDatabase.ensureTable();
        for (Hologram hologram : HologramDatabase.loadAll()) {
            manager.holograms.put(hologram.getName(), hologram);
        }

        UIDisplay plugin = UIDisplay.getInstance();
        if (plugin != null) {
            Bukkit.getPluginManager().registerEvents(manager.listener, plugin);
            manager.respawnTask = Bukkit.getScheduler().runTaskTimer(
                    plugin, manager::respawnMissing, 100L, 100L);
        }

        for (Hologram hologram : manager.holograms.values()) {
            manager.spawnOrAttach(hologram);
        }
        ConsoleLogger.info("[Holograms] Loaded " + manager.holograms.size() + " hologram(s).");
    }

    public static synchronized void shutdown() {
        HologramManager manager = instance;
        instance = null;
        if (manager == null) return;
        manager.respawnTaskCancel();
        HandlerList.unregisterAll(manager.listener);
        for (Hologram hologram : new ArrayList<>(manager.holograms.values())) {
            manager.despawn(hologram);
        }
        manager.holograms.clear();
    }

    private void respawnTaskCancel() {
        if (respawnTask != null) {
            try { respawnTask.cancel(); } catch (Exception ignored) {}
            respawnTask = null;
        }
    }

    // =========================
    // QUERIES
    // =========================

    /** Exact raw-name lookup (symbol-for-symbol, no MiniMessage parsing). */
    public static Hologram byNameExact(String name) {
        HologramManager manager = instance;
        if (manager == null || name == null) return null;
        return manager.holograms.get(name);
    }

    public static boolean existsExact(String name) {
        return byNameExact(name) != null;
    }

    /** All holograms sorted by name (case-insensitive) for stable listing. */
    public static List<Hologram> listSorted() {
        HologramManager manager = instance;
        if (manager == null) return List.of();
        List<Hologram> out = new ArrayList<>(manager.holograms.values());
        out.sort(Comparator.comparing(Hologram::getName, String.CASE_INSENSITIVE_ORDER));
        return out;
    }

    /** Raw stored names sorted for tab completion. */
    public static List<String> namesSorted() {
        List<String> out = new ArrayList<>();
        for (Hologram hologram : listSorted()) out.add(hologram.getName());
        return out;
    }

    // =========================
    // MUTATIONS
    // =========================

    /** Creates a hologram at the given location. Returns null when the name exists. */
    public static synchronized Hologram create(String name, Location location) {
        HologramManager manager = instance;
        if (manager == null || location == null || location.getWorld() == null) return null;
        if (manager.holograms.containsKey(name)) return null;

        List<String> lines = new ArrayList<>();
        lines.add(name);
        Hologram hologram = new Hologram(
                name, lines, new LinkedHashMap<>(),
                location.getWorld().getName(),
                location.getX(), location.getY(), location.getZ(),
                location.getYaw(), location.getPitch(), null);
        manager.holograms.put(name, hologram);
        HologramDatabase.save(hologram);
        manager.spawnOrAttach(hologram);
        return hologram;
    }

    public static synchronized boolean remove(String name) {
        HologramManager manager = instance;
        if (manager == null) return false;
        Hologram hologram = manager.holograms.remove(name);
        if (hologram == null) return false;
        manager.despawn(hologram);
        HologramDatabase.delete(name);
        return true;
    }

    /** Persists lines/parameter changes and refreshes the entity. */
    public static synchronized void persistAndRefresh(Hologram hologram) {
        HologramManager manager = instance;
        if (manager == null || hologram == null) return;
        HologramDatabase.save(hologram);
        TextDisplay existing = manager.findExisting(hologram);
        if (existing != null) {
            manager.applyEntity(hologram, existing);
        } else {
            manager.spawnOrAttach(hologram);
        }
    }

    public static synchronized void move(Hologram hologram, String worldName, double x, double y, double z) {
        HologramManager manager = instance;
        if (manager == null || hologram == null) return;
        // Remove the old entity first (while the hologram still points at the old chunk).
        manager.despawn(hologram);
        hologram.setLocation(worldName, x, y, z);
        hologram.setEntityId(null);
        HologramDatabase.save(hologram);
        manager.spawnOrAttach(hologram);
    }

    // =========================
    // RENDERING / ENTITY LIFECYCLE
    // =========================

    /** Builds the multi-line Component from the stored raw MiniMessage lines. */
    public static Component buildText(Hologram hologram) {
        Component out = Component.empty();
        List<String> lines = hologram.getLines();
        for (int i = 0; i < lines.size(); i++) {
            if (i > 0) out = out.append(Component.newline());
            out = out.append(safeParse(lines.get(i)));
        }
        return out;
    }

    /** Parses MiniMessage with a plain-text fallback so a malformed line never breaks display. */
    public static Component safeParse(String miniMessage) {
        try {
            return MessageUtil.parse(miniMessage);
        } catch (Throwable t) {
            return Component.text(miniMessage == null ? "" : miniMessage);
        }
    }

    /** True when the text can be parsed as MiniMessage (used to reject broken line input). */
    public static boolean isValidMiniMessage(String miniMessage) {
        try {
            MessageUtil.parse(miniMessage);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private void applyEntity(Hologram hologram, TextDisplay display) {
        if (Keys.HOLOGRAM != null) {
            display.getPersistentDataContainer().set(
                    Keys.HOLOGRAM, PersistentDataType.STRING, hologram.getName());
        }
        display.text(buildText(hologram));
        for (HologramParameter parameter : HologramParameter.values()) {
            try {
                parameter.apply(display, hologram.getParameters().get(parameter.key()));
            } catch (Throwable ignored) {
                // A bad stored value must never stop the rest of the parameters from applying.
            }
        }
        display.setCustomNameVisible(false);
        display.customName(Component.text("Hologram"));
    }

    private String pdcName(TextDisplay display) {
        if (Keys.HOLOGRAM == null) return null;
        try {
            return display.getPersistentDataContainer().get(Keys.HOLOGRAM, PersistentDataType.STRING);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private boolean isHologramEntity(Entity entity) {
        return entity instanceof TextDisplay display && pdcName(display) != null;
    }

    private void spawnOrAttach(Hologram hologram) {
        World world = hologram.getWorld();
        if (world == null) return;
        if (!world.isChunkLoaded(hologram.chunkX(), hologram.chunkZ())) return;

        TextDisplay existing = findExisting(hologram);
        if (existing != null) {
            applyEntity(hologram, existing);
            if (!existing.getUniqueId().equals(hologram.getEntityId())) {
                hologram.setEntityId(existing.getUniqueId());
                HologramDatabase.save(hologram);
            }
            return;
        }

        Location location = new Location(world, hologram.getX(), hologram.getY(), hologram.getZ(),
                hologram.getYaw(), hologram.getPitch());
        try {
            TextDisplay display = world.spawn(location, TextDisplay.class, entity -> {
                entity.setPersistent(true);
                entity.setInvulnerable(true);
                entity.setSilent(true);
                entity.setGravity(false);
                if (Keys.HOLOGRAM != null) {
                    entity.getPersistentDataContainer().set(
                            Keys.HOLOGRAM, PersistentDataType.STRING, hologram.getName());
                }
                applyEntity(hologram, entity);
            });
            if (display != null) {
                hologram.setEntityId(display.getUniqueId());
                HologramDatabase.save(hologram);
            }
        } catch (Throwable t) {
            ConsoleLogger.warn("[Holograms] Failed to spawn '" + hologram.getName() + "': " + t.getMessage());
        }
    }

    /**
     * Finds the entity belonging to a hologram. Confirms identity via the saved
     * UUID and the PDC name tag; falls back to scanning the loaded chunk for a
     * tagged entity (e.g. after a crash before the UUID was saved).
     */
    private TextDisplay findExisting(Hologram hologram) {
        String worldName = hologram.getWorldName();
        if (hologram.getEntityId() != null) {
            Entity entity = Bukkit.getEntity(hologram.getEntityId());
            if (entity instanceof TextDisplay display
                    && !display.isDead() && display.isValid()
                    && display.getWorld().getName().equals(worldName)) {
                String tag = pdcName(display);
                if (tag == null || tag.equals(hologram.getName())) {
                    return display;
                }
            }
        }

        World world = Bukkit.getWorld(worldName);
        if (world == null) return null;
        int chunkX = hologram.chunkX();
        int chunkZ = hologram.chunkZ();
        if (!world.isChunkLoaded(chunkX, chunkZ)) return null;

        TextDisplay found = null;
        for (Entity entity : world.getChunkAt(chunkX, chunkZ).getEntities()) {
            if (!(entity instanceof TextDisplay display)) continue;
            if (display.isDead() || !display.isValid()) continue;
            if (!hologram.getName().equals(pdcName(display))) continue;
            if (found == null) {
                found = display;
            } else {
                // Duplicate tagged entity for the same hologram — keep only one.
                display.remove();
            }
        }
        return found;
    }

    /** Removes all loaded entities of this hologram (identity checked via UUID/PDC). */
    private void despawn(Hologram hologram) {
        UUID entityId = hologram.getEntityId();
        if (entityId != null) {
            Entity entity = Bukkit.getEntity(entityId);
            if (entity instanceof TextDisplay display) {
                String tag = pdcName(display);
                if (tag == null || tag.equals(hologram.getName())) {
                    display.remove();
                }
            }
        }
        World world = hologram.getWorld();
        if (world != null && world.isChunkLoaded(hologram.chunkX(), hologram.chunkZ())) {
            for (Entity entity : world.getChunkAt(hologram.chunkX(), hologram.chunkZ()).getEntities()) {
                if (entity instanceof TextDisplay display
                        && hologram.getName().equals(pdcName(display))) {
                    display.remove();
                }
            }
        }
        hologram.setEntityId(null);
    }

    private void respawnMissing() {
        for (Hologram hologram : new ArrayList<>(holograms.values())) {
            if (hologram.getEntityId() != null) {
                Entity entity = Bukkit.getEntity(hologram.getEntityId());
                if (entity instanceof TextDisplay display && display.isValid() && !display.isDead()) {
                    continue;
                }
            }
            spawnOrAttach(hologram);
        }
    }

    // =========================
    // LISTENER
    // =========================

    private final class HologramListener implements Listener {

        @EventHandler(priority = EventPriority.MONITOR)
        public void onChunkLoad(ChunkLoadEvent event) {
            World world = event.getWorld();
            Chunk chunk = event.getChunk();
            Set<String> spawned = new LinkedHashSet<>();

            // Adopt valid entities, remove stale/orphan ones.
            for (Entity entity : chunk.getEntities()) {
                if (!(entity instanceof TextDisplay display)) continue;
                String tag = pdcName(display);
                if (tag == null) continue;
                Hologram hologram = holograms.get(tag);
                if (hologram == null
                        || !hologram.getWorldName().equals(world.getName())
                        || hologram.chunkX() != chunk.getX()
                        || hologram.chunkZ() != chunk.getZ()) {
                    display.remove();
                    continue;
                }
                applyEntity(hologram, display);
                if (!display.getUniqueId().equals(hologram.getEntityId())) {
                    hologram.setEntityId(display.getUniqueId());
                    HologramDatabase.save(hologram);
                }
                spawned.add(tag);
            }

            // Make sure every hologram in this chunk has an entity.
            for (Hologram hologram : new ArrayList<>(holograms.values())) {
                if (!hologram.getWorldName().equals(world.getName())) continue;
                if (hologram.chunkX() != chunk.getX() || hologram.chunkZ() != chunk.getZ()) continue;
                if (spawned.contains(hologram.getName())) continue;
                spawnOrAttach(hologram);
            }
        }

        @EventHandler(priority = EventPriority.HIGHEST)
        public void onEntityDamage(org.bukkit.event.entity.EntityDamageEvent event) {
            if (isHologramEntity(event.getEntity())) {
                event.setCancelled(true);
            }
        }

        @EventHandler(priority = EventPriority.HIGHEST)
        public void onInteract(PlayerInteractEntityEvent event) {
            if (isHologramEntity(event.getRightClicked())) {
                event.setCancelled(true);
            }
        }
    }
}
