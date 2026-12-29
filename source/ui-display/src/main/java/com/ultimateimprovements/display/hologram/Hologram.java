package com.ultimateimprovements.display.hologram;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * In-memory model of a persistent hologram (one {@link org.bukkit.entity.TextDisplay}
 * entity). The raw {@link #getName() name} is the exact identity: it is stored in
 * the database, in the entity PDC and is never stripped of MiniMessage tags.
 */
public final class Hologram {

    /** Raw name (MiniMessage allowed) — exact identity, used for lookup/DB/PDC. */
    private final String name;
    /** Lines of text, 1-based line numbers in commands map to index + 1. */
    private final List<String> lines;
    /** Explicit parameter overrides (parameter key → canonical value). */
    private final Map<String, String> parameters;
    private String worldName;
    private double x;
    private double y;
    private double z;
    private float yaw;
    private float pitch;
    /** UUID of the spawned TextDisplay entity (confirmed identity saved in DB). */
    private UUID entityId;

    public Hologram(String name, List<String> lines, Map<String, String> parameters,
                    String worldName, double x, double y, double z,
                    float yaw, float pitch, UUID entityId) {
        this.name = name;
        this.lines = new ArrayList<>(lines != null ? lines : List.of());
        this.parameters = new LinkedHashMap<>(parameters != null ? parameters : Map.of());
        this.worldName = worldName;
        this.x = x;
        this.y = y;
        this.z = z;
        this.yaw = yaw;
        this.pitch = pitch;
        this.entityId = entityId;
    }

    public String getName() { return name; }
    public List<String> getLines() { return lines; }
    public Map<String, String> getParameters() { return parameters; }
    public String getWorldName() { return worldName; }
    public double getX() { return x; }
    public double getY() { return y; }
    public double getZ() { return z; }
    public float getYaw() { return yaw; }
    public float getPitch() { return pitch; }
    public UUID getEntityId() { return entityId; }

    public void setEntityId(UUID entityId) { this.entityId = entityId; }

    public void setLocation(String worldName, double x, double y, double z) {
        this.worldName = worldName;
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public World getWorld() {
        return Bukkit.getWorld(worldName);
    }

    public Location getLocation() {
        World world = getWorld();
        return world == null ? null : new Location(world, x, y, z, yaw, pitch);
    }

    public int chunkX() { return (int) Math.floor(x) >> 4; }
    public int chunkZ() { return (int) Math.floor(z) >> 4; }
}
