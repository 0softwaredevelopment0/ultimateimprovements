package com.ultimateimprovements.mechanics.security.boat;

import com.ultimateimprovements.config.MessagesManager;
import com.ultimateimprovements.core.Main;
import com.ultimateimprovements.core.Permissions;
import com.ultimateimprovements.util.BlockVisibility;
import com.ultimateimprovements.util.MessageUtil;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Boat;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.vehicle.VehicleEnterEvent;

/**
 * 🛡 BoatSeatGuard — refuses to seat a player in a boat when the block directly
 * above the boat is not soft.
 * <p>
 * "Soft" uses the same rule as {@link BlockVisibility#isSeeThrough(Material)}:
 * air, liquids, plants, torches, carpets and any other non-solid block are
 * soft and allow seating; a solid block directly above the boat rejects it.
 * <p>
 * The check runs on {@link VehicleEnterEvent} for every {@link Boat}
 * (including chest boats and bamboo rafts). Players with
 * {@link Permissions#UI_BOAT_GUARD_BYPASS} are not affected. Controlled by
 * {@code boat_guard.enabled} (default {@code true}); the rejection message is
 * {@code messages.boat_guard.blocked}.
 */
public class BoatSeatGuard implements Listener {

    /** Master switch ({@code boat_guard.enabled}, default true). */
    public static boolean isEnabled() {
        return Main.getInstance().getConfig().getBoolean("boat_guard.enabled", true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onVehicleEnter(VehicleEnterEvent event) {
        if (!isEnabled()) return;
        if (!(event.getVehicle() instanceof Boat boat)) return;

        Entity entered = event.getEntered();
        if (!(entered instanceof Player player)) return;
        if (player.hasPermission(Permissions.UI_BOAT_GUARD_BYPASS)) return;

        Material above = blockAbove(boat.getLocation());
        if (above == null || isSoft(above)) return;

        event.setCancelled(true);
        notifyBlocked(player);
    }

    /** Material of the block directly above the vehicle's block position. */
    static Material blockAbove(Location location) {
        if (location == null) return null;
        World world = location.getWorld();
        if (world == null) return null;
        Block block = world.getBlockAt(location.getBlockX(),
                location.getBlockY() + 1, location.getBlockZ());
        return block.getType();
    }

    /**
     * Whether a block above the boat counts as soft (does not obstruct the
     * player). Mirrors the area-breaker visibility rule: air, liquids, plants,
     * torches and other non-solid blocks are soft; glass, stone, planks and
     * every other solid block are not.
     */
    public static boolean isSoft(Material material) {
        return BlockVisibility.isSeeThrough(material);
    }

    private static void notifyBlocked(Player player) {
        String raw = MessagesManager.getString("boat_guard.blocked",
                "<red>❌</red> <white>You can't sit in a boat with a block above it!</white>");
        if (raw == null || raw.isBlank()) return;
        player.sendMessage(MessageUtil.parse(raw, player));
    }
}
