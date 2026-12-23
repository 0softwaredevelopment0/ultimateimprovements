package com.ultimateimprovements.command.warp;

import com.ultimateimprovements.config.MessagesManager;
import com.ultimateimprovements.core.Main;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * Safety analysis of warp destinations, cached in memory.
 * <p>
 * A warp is unsafe when at least one condition holds:
 * <ul>
 *   <li>the block below the teleport spot is not solid (the player may fall);</li>
 *   <li>any block occupies the feet or head position (the player is obstructed);</li>
 *   <li>a configured dangerous block (lava, water, cobweb, tnt, ...) is at the
 *       feet, head or floor position.</li>
 * </ul>
 * The result is cached for {@code warp.safety_cache_seconds} (default 10), so
 * {@code info} and {@code teleport} do not scan blocks on every call.
 */
public final class WarpSafety {

    private static final ConcurrentMap<String, Cached> CACHE = new ConcurrentHashMap<>();

    private WarpSafety() {}

    public record Result(boolean safe, List<String> reasons) {}

    private record Cached(Result result, long expiresAt) {}

    /** Returns the (possibly cached) safety analysis for a warp. */
    public static Result check(WarpDatabase.Warp warp) {
        long now = System.currentTimeMillis();
        int ttlSeconds = Main.getInstance().getConfig().getInt("warp.safety_cache_seconds", 10);
        if (ttlSeconds <= 0) return compute(warp);

        Cached cached = CACHE.get(warp.key());
        if (cached != null && cached.expiresAt() > now) return cached.result();

        Result result = compute(warp);
        CACHE.put(warp.key(), new Cached(result, now + ttlSeconds * 1000L));
        return result;
    }

    /** Drops a warp's cached result (called after create/rename/delete). */
    public static void invalidate(String key) {
        if (key != null) CACHE.remove(key);
    }

    /** Drops every cached result (called on reload and after mass deletes). */
    public static void clear() {
        CACHE.clear();
    }

    private static Result compute(WarpDatabase.Warp warp) {
        List<String> reasons = new ArrayList<>();
        World world = Bukkit.getWorld(warp.world());
        if (world == null) {
            reasons.add(MessagesManager.getString("warp.safety_world_missing",
                    "<red>Warp world is not loaded: %world%</red>")
                    .replace("%world%", warp.world()));
            return new Result(false, reasons);
        }

        Location location = new Location(world, warp.x(), warp.y(), warp.z());
        Block feet = world.getBlockAt(location.getBlockX(), location.getBlockY(), location.getBlockZ());
        Block head = feet.getRelative(0, 1, 0);
        Block under = feet.getRelative(0, -1, 0);

        if (!under.getType().isSolid()) {
            reasons.add(MessagesManager.getString("warp.safety_no_floor",
                    "<red>No supporting block under the teleport spot</red>"));
        }
        if (!feet.getType().isAir() || !head.getType().isAir()) {
            reasons.add(MessagesManager.getString("warp.safety_obstructed",
                    "<red>The teleport spot is obstructed</red>"));
        }

        Set<String> dangerous = new LinkedHashSet<>();
        for (Block block : List.of(under, feet, head)) {
            Material type = block.getType();
            if (isDangerous(type)) dangerous.add(type.name());
        }
        if (!dangerous.isEmpty()) {
            reasons.add(MessagesManager.getString("warp.safety_dangerous",
                    "<red>Dangerous blocks near the teleport: %blocks%</red>")
                    .replace("%blocks%", String.join(", ", dangerous)));
        }

        return new Result(reasons.isEmpty(), List.copyOf(reasons));
    }

    private static boolean isDangerous(Material type) {
        if (type == null || type.isAir()) return false;
        for (String raw : Main.getInstance().getConfig().getStringList("warp.dangerous_blocks")) {
            if (raw == null || raw.isBlank()) continue;
            Material configured = Material.matchMaterial(raw.trim().toUpperCase(Locale.ROOT));
            if (configured == type) return true;
        }
        return false;
    }
}
