package com.ultimateimprovements.display.hologram;

import com.ultimateimprovements.database.DatabaseManager;
import com.ultimateimprovements.util.ConsoleLogger;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * SQLite persistence for holograms.
 * <p>
 * Table {@code holograms} stores the hologram data (lines, parameter overrides,
 * world/coordinates) and the UUID of the spawned TextDisplay entity ("identity").
 * The entity itself carries the raw hologram name in its PersistentDataContainer
 * (entity NBT), so on startup/chunk-load the saved entity can be confirmed
 * against the database row and either adopted or replaced.
 */
public final class HologramDatabase {

    private HologramDatabase() {}

    public static synchronized void ensureTable() {
        try (Connection con = DatabaseManager.getConnection();
             Statement st = con.createStatement()) {
            st.execute("""
                CREATE TABLE IF NOT EXISTS holograms (
                    name        TEXT PRIMARY KEY,
                    lines       TEXT NOT NULL,
                    parameters  TEXT NOT NULL DEFAULT '',
                    world       TEXT NOT NULL,
                    x           REAL NOT NULL,
                    y           REAL NOT NULL,
                    z           REAL NOT NULL,
                    yaw         REAL NOT NULL DEFAULT 0,
                    pitch       REAL NOT NULL DEFAULT 0,
                    entity_uuid TEXT NOT NULL DEFAULT ''
                );
            """);
        } catch (Exception e) {
            ConsoleLogger.error("[Holograms] DB table init failed: " + e.getMessage());
        }
    }

    public static synchronized List<Hologram> loadAll() {
        List<Hologram> out = new ArrayList<>();
        try (Connection con = DatabaseManager.getConnection();
             PreparedStatement ps = con.prepareStatement("""
                SELECT name, lines, parameters, world, x, y, z, yaw, pitch, entity_uuid
                FROM holograms ORDER BY name COLLATE NOCASE
                """)) {
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    UUID uuid = null;
                    String rawUuid = rs.getString(10);
                    if (rawUuid != null && !rawUuid.isBlank()) {
                        try {
                            uuid = UUID.fromString(rawUuid);
                        } catch (IllegalArgumentException ignored) {
                            // corrupted UUID — treat as no saved entity
                        }
                    }
                    out.add(new Hologram(
                            rs.getString(1),
                            decodeLines(rs.getString(2)),
                            decodeParameters(rs.getString(3)),
                            rs.getString(4),
                            rs.getDouble(5),
                            rs.getDouble(6),
                            rs.getDouble(7),
                            rs.getFloat(8),
                            rs.getFloat(9),
                            uuid));
                }
            }
        } catch (Exception e) {
            ConsoleLogger.error("[Holograms] DB load failed: " + e.getMessage());
        }
        return out;
    }

    public static synchronized boolean save(Hologram hologram) {
        try (Connection con = DatabaseManager.getConnection();
             PreparedStatement ps = con.prepareStatement("""
                INSERT INTO holograms
                    (name, lines, parameters, world, x, y, z, yaw, pitch, entity_uuid)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT(name) DO UPDATE SET
                    lines = excluded.lines,
                    parameters = excluded.parameters,
                    world = excluded.world,
                    x = excluded.x,
                    y = excluded.y,
                    z = excluded.z,
                    yaw = excluded.yaw,
                    pitch = excluded.pitch,
                    entity_uuid = excluded.entity_uuid
                """)) {
            ps.setString(1, hologram.getName());
            ps.setString(2, encodeLines(hologram.getLines()));
            ps.setString(3, encodeParameters(hologram.getParameters()));
            ps.setString(4, hologram.getWorldName());
            ps.setDouble(5, hologram.getX());
            ps.setDouble(6, hologram.getY());
            ps.setDouble(7, hologram.getZ());
            ps.setFloat(8, hologram.getYaw());
            ps.setFloat(9, hologram.getPitch());
            ps.setString(10, hologram.getEntityId() == null ? "" : hologram.getEntityId().toString());
            ps.executeUpdate();
            return true;
        } catch (Exception e) {
            ConsoleLogger.error("[Holograms] DB save failed: " + e.getMessage());
            return false;
        }
    }

    public static synchronized boolean delete(String name) {
        try (Connection con = DatabaseManager.getConnection();
             PreparedStatement ps = con.prepareStatement("DELETE FROM holograms WHERE name = ?")) {
            ps.setString(1, name);
            return ps.executeUpdate() > 0;
        } catch (Exception e) {
            ConsoleLogger.error("[Holograms] DB delete failed: " + e.getMessage());
            return false;
        }
    }

    // =========================
    // CODECS — lines and parameters are base64 per entry so MiniMessage
    // characters (quotes, colons, newlines, backslashes) survive untouched.
    // =========================

    static String encodeLines(List<String> lines) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < lines.size(); i++) {
            if (i > 0) sb.append('\n');
            sb.append(Base64.getEncoder().encodeToString(
                    lines.get(i).getBytes(StandardCharsets.UTF_8)));
        }
        return sb.toString();
    }

    static List<String> decodeLines(String raw) {
        List<String> lines = new ArrayList<>();
        if (raw == null || raw.isEmpty()) return lines;
        for (String part : raw.split("\n", -1)) {
            if (part.isEmpty()) {
                lines.add("");
                continue;
            }
            try {
                lines.add(new String(Base64.getDecoder().decode(part), StandardCharsets.UTF_8));
            } catch (IllegalArgumentException e) {
                // Legacy/plain fallback: keep the raw token
                lines.add(part);
            }
        }
        return lines;
    }

    static String encodeParameters(Map<String, String> parameters) {
        StringBuilder sb = new StringBuilder();
        boolean first = true;
        for (Map.Entry<String, String> entry : parameters.entrySet()) {
            if (!first) sb.append('\n');
            first = false;
            sb.append(entry.getKey()).append(':').append(Base64.getEncoder().encodeToString(
                    entry.getValue().getBytes(StandardCharsets.UTF_8)));
        }
        return sb.toString();
    }

    static Map<String, String> decodeParameters(String raw) {
        Map<String, String> out = new LinkedHashMap<>();
        if (raw == null || raw.isEmpty()) return out;
        for (String part : raw.split("\n")) {
            if (part.isBlank()) continue;
            int colon = part.indexOf(':');
            if (colon <= 0) continue;
            String key = part.substring(0, colon);
            String value;
            try {
                value = new String(Base64.getDecoder().decode(part.substring(colon + 1)),
                        StandardCharsets.UTF_8);
            } catch (IllegalArgumentException e) {
                value = part.substring(colon + 1);
            }
            out.put(key, value);
        }
        return out;
    }
}
