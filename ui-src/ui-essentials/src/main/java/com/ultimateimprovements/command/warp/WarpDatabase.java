package com.ultimateimprovements.command.warp;

import com.ultimateimprovements.database.DatabaseManager;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Database access for {@code /ui warp} — named world warp points.
 * <p>
 * A warp is identified by its plain key (MiniMessage stripped, lowercased),
 * so two colour variants of the same visible name are the same warp.
 */
public final class WarpDatabase {

    private WarpDatabase() {}

    public static Warp get(String key) {
        if (key == null || key.isBlank()) return null;
        try (Connection con = DatabaseManager.getConnection();
             PreparedStatement ps = con.prepareStatement("""
                     SELECT warp_key, warp_name, owner_uuid, owner_name, world,
                            x, y, z, yaw, pitch
                     FROM warps WHERE warp_key = ?
                     """)) {
            ps.setString(1, key.toLowerCase(Locale.ROOT));
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? read(rs) : null;
            }
        } catch (Exception e) {
            return null;
        }
    }

    public static boolean exists(String key) {
        return get(key) != null;
    }

    /** Inserts a warp or replaces the existing row with the same key. */
    public static boolean save(Warp warp) {
        try (Connection con = DatabaseManager.getConnection();
             PreparedStatement ps = con.prepareStatement("""
                     INSERT OR REPLACE INTO warps
                     (warp_key, warp_name, owner_uuid, owner_name, world,
                      x, y, z, yaw, pitch)
                     VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                     """)) {
            ps.setString(1, warp.key());
            ps.setString(2, warp.name());
            ps.setString(3, warp.ownerUuid());
            ps.setString(4, warp.ownerName());
            ps.setString(5, warp.world());
            ps.setDouble(6, warp.x());
            ps.setDouble(7, warp.y());
            ps.setDouble(8, warp.z());
            ps.setFloat(9, warp.yaw());
            ps.setFloat(10, warp.pitch());
            ps.executeUpdate();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean delete(String key) {
        try (Connection con = DatabaseManager.getConnection();
             PreparedStatement ps = con.prepareStatement(
                     "DELETE FROM warps WHERE warp_key = ?")) {
            ps.setString(1, key.toLowerCase(Locale.ROOT));
            return ps.executeUpdate() > 0;
        } catch (Exception e) {
            return false;
        }
    }

    /** @return number of deleted rows, or -1 on a database error. */
    public static int deleteAll() {
        try (Connection con = DatabaseManager.getConnection();
             PreparedStatement ps = con.prepareStatement("DELETE FROM warps")) {
            return ps.executeUpdate();
        } catch (Exception e) {
            return -1;
        }
    }

    /** @return number of deleted rows, or -1 on a database error. */
    public static int deleteAllOwned(UUID uuid) {
        try (Connection con = DatabaseManager.getConnection();
             PreparedStatement ps = con.prepareStatement(
                     "DELETE FROM warps WHERE owner_uuid = ?")) {
            ps.setString(1, uuid.toString());
            return ps.executeUpdate();
        } catch (Exception e) {
            return -1;
        }
    }

    /**
     * Renames a warp. The caller checks that the new key is free.
     *
     * @return true when a row was updated
     */
    public static boolean rename(String oldKey, String newName) {
        String newKey = WarpNames.key(newName);
        if (newKey.isBlank()) return false;
        try (Connection con = DatabaseManager.getConnection();
             PreparedStatement ps = con.prepareStatement(
                     "UPDATE warps SET warp_key = ?, warp_name = ? WHERE warp_key = ?")) {
            ps.setString(1, newKey);
            ps.setString(2, newName);
            ps.setString(3, oldKey.toLowerCase(Locale.ROOT));
            return ps.executeUpdate() > 0;
        } catch (Exception e) {
            return false;
        }
    }

    public static int countAll() {
        try (Connection con = DatabaseManager.getConnection();
             PreparedStatement ps = con.prepareStatement("SELECT COUNT(*) FROM warps");
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getInt(1) : 0;
        } catch (Exception e) {
            return 0;
        }
    }

    public static int countOwned(UUID uuid) {
        try (Connection con = DatabaseManager.getConnection();
             PreparedStatement ps = con.prepareStatement(
                     "SELECT COUNT(*) FROM warps WHERE owner_uuid = ?")) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        } catch (Exception e) {
            return 0;
        }
    }

    public static List<Warp> listAll() {
        List<Warp> warps = new ArrayList<>();
        try (Connection con = DatabaseManager.getConnection();
             PreparedStatement ps = con.prepareStatement("""
                     SELECT warp_key, warp_name, owner_uuid, owner_name, world,
                            x, y, z, yaw, pitch
                     FROM warps ORDER BY warp_key
                     """);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) warps.add(read(rs));
        } catch (Exception ignored) {}
        return warps;
    }

    private static Warp read(ResultSet rs) throws java.sql.SQLException {
        return new Warp(
                rs.getString("warp_key"),
                rs.getString("warp_name"),
                rs.getString("owner_uuid"),
                rs.getString("owner_name"),
                rs.getString("world"),
                rs.getDouble("x"),
                rs.getDouble("y"),
                rs.getDouble("z"),
                rs.getFloat("yaw"),
                rs.getFloat("pitch")
        );
    }

    /** Immutable warp row. */
    public record Warp(
            String key,
            String name,
            String ownerUuid,
            String ownerName,
            String world,
            double x, double y, double z,
            float yaw, float pitch
    ) {
        public boolean ownedBy(UUID uuid) {
            return uuid != null && uuid.toString().equals(ownerUuid);
        }
    }
}
