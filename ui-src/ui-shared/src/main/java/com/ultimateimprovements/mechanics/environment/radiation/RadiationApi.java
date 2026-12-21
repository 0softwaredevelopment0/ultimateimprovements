package com.ultimateimprovements.mechanics.environment.radiation;

import org.bukkit.Location;
import org.bukkit.entity.Player;

/**
 * ☢ RadiationApi — the single public entry point for radiation sources.
 * <p>
 * All positive incoming radiation goes through {@link #addIncoming(Player, double)}
 * (or {@link #addIncomingNear(Location, double, double)}): the amount is
 * reduced by the player's Hazmat armor-trim protection BEFORE it is added, so
 * protection applies equally to periodic sources, reactor/antimatter bursts
 * and event-driven sources. Reductions (food, kills) and admin/raw changes use
 * {@link #reduce(Player, double)}, {@link #set(Player, double)} and
 * {@link #reset(Player)} and are never scaled by protection.
 */
public final class RadiationApi {

    private RadiationApi() {}

    /** Adds positive incoming radiation, reduced by the player's Hazmat trim protection. */
    public static double addIncoming(Player player, double amount) {
        return RadiationManager.addIncoming(player, amount);
    }

    /** Adds positive incoming radiation (reduced by protection) to every player within radius. */
    public static void addIncomingNear(Location loc, double radius, double amount) {
        RadiationManager.addIncomingNear(loc, radius, amount);
    }

    /** Reduces stored radiation (food, kills, cleanup) — never scaled by protection. */
    public static void reduce(Player player, double amount) {
        RadiationManager.reduce(player, amount);
    }

    /** Current stored radiation dose. */
    public static double get(Player player) {
        return RadiationManager.getRadiation(player);
    }

    /** Raw setter for administrative/debug tools; bypasses protection. */
    public static void set(Player player, double amount) {
        RadiationManager.setRadiation(player, amount);
    }

    /** Resets the stored dose to zero; bypasses protection. */
    public static void reset(Player player) {
        RadiationManager.resetRadiation(player);
    }

    /** Total incoming-radiation protection fraction (0..1) from worn Hazmat trim pieces. */
    public static double getProtection(Player player) {
        return HazmatManager.getProtection(player);
    }
}
