package com.ultimateimprovements.whitelist;

import com.ultimateimprovements.core.Main;
import com.ultimateimprovements.database.DatabaseManager;
import com.ultimateimprovements.punish.PunishmentMessages;
import com.ultimateimprovements.util.MessageUtil;
import com.ultimateimprovements.util.ConsoleLogger;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerLoginEvent;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;

/**
 * WhitelistManager — custom UltimateImprovements whitelist.
 * <p>
 * Disables the vanilla whitelist when enabled.
 * Works independently of the OP whitelist.
 * <p>
 * Commands: /ui whitelist on/off/add/list/remove
 */
public class WhitelistManager implements Listener {

    private static boolean enabled = false;

    // =========================
    // INIT
    // =========================
    public static void init(Main plugin) {
        load();
        plugin.getServer().getPluginManager().registerEvents(new WhitelistManager(), plugin);
    }

    // =========================
    // LOAD
    // =========================
    public static void load() {
        try (Connection con = DatabaseManager.getConnection();
             PreparedStatement st = con.prepareStatement(
                     "SELECT value FROM whitelist_meta WHERE key = ?")) {
            st.setString(1, "enabled");
            try (ResultSet rs = st.executeQuery()) {
                if (rs.next()) {
                    enabled = Boolean.parseBoolean(rs.getString("value"));
                }
            }

            int count = 0;
            try (PreparedStatement cnt = con.prepareStatement("SELECT COUNT(*) FROM whitelist");
                 ResultSet rs = cnt.executeQuery()) {
                if (rs.next()) count = rs.getInt(1);
            }

            ConsoleLogger.info("[Whitelist] Loaded " + count + " players, enabled=" + enabled);

            // Update the vanilla whitelist
            syncVanillaWhitelist();
        } catch (Exception e) {
            Main.getInstance().getLogger().log(Level.WARNING, "[Whitelist] Failed to load", e);
        }
    }

    // =========================
    // SYNC VANILLA WHITELIST
    // =========================

    /**
     * If the UltimateImprovements whitelist is enabled — disables the vanilla one and prints a message.
     */
    private static void syncVanillaWhitelist() {
        if (enabled) {
            Bukkit.setWhitelist(false);
        }
    }

    // =========================
    // GETTERS
    // =========================
    public static boolean isEnabled() {
        return enabled;
    }

    public static List<String> getWhitelistNames() {
        List<String> result = new ArrayList<>();
        try (Connection con = DatabaseManager.getConnection();
             PreparedStatement st = con.prepareStatement(
                     "SELECT player_name FROM whitelist ORDER BY player_name");
             ResultSet rs = st.executeQuery()) {
            while (rs.next()) {
                result.add(rs.getString("player_name"));
            }
        } catch (SQLException e) {
            Main.getInstance().getLogger().log(Level.WARNING, "[Whitelist] Failed to list", e);
        }
        return result;
    }

    // =========================
    // ADD / REMOVE
    // =========================
    public static boolean add(String playerName) {
        if (playerName == null || playerName.isBlank()) return false;
        // Store the nickname as typed (display casing); match it case-insensitively.
        String name = playerName.trim();

        try (Connection con = DatabaseManager.getConnection();
             PreparedStatement st = con.prepareStatement(
                     "INSERT INTO whitelist (player_name) "
                             + "SELECT ? WHERE NOT EXISTS "
                             + "(SELECT 1 FROM whitelist WHERE player_name = ? COLLATE NOCASE)")) {
            st.setString(1, name);
            st.setString(2, name);
            int rows = st.executeUpdate();
            if (rows > 0) {
                ConsoleLogger.info("[Whitelist] Added: " + name);
                return true;
            }
            return false;
        } catch (SQLException e) {
            Main.getInstance().getLogger().log(Level.WARNING, "[Whitelist] Failed to add: " + name, e);
            return false;
        }
    }

    public static boolean remove(String playerName) {
        if (playerName == null || playerName.isBlank()) return false;
        String name = playerName.trim();

        try (Connection con = DatabaseManager.getConnection();
             PreparedStatement st = con.prepareStatement(
                     "DELETE FROM whitelist WHERE player_name = ? COLLATE NOCASE")) {
            st.setString(1, name);
            int rows = st.executeUpdate();
            if (rows > 0) {
                TimedListWarnings.clearReAddedNotice(name);
                ConsoleLogger.info("[Whitelist] Removed: " + name);
                return true;
            }
            return false;
        } catch (SQLException e) {
            Main.getInstance().getLogger().log(Level.WARNING, "[Whitelist] Failed to remove: " + name, e);
            return false;
        }
    }

    // =========================
    // TOGGLE
    // =========================
    public static boolean setEnabled(boolean val) {
        if (enabled == val) return false;
        enabled = val;

        try (Connection con = DatabaseManager.getConnection();
             PreparedStatement st = con.prepareStatement(
                     "INSERT OR REPLACE INTO whitelist_meta (key, value) VALUES (?, ?)")) {
            st.setString(1, "enabled");
            st.setString(2, String.valueOf(val));
            st.executeUpdate();
        } catch (SQLException e) {
            Main.getInstance().getLogger().log(Level.WARNING, "[Whitelist] Failed to save state", e);
        }

        syncVanillaWhitelist();
        return true;
    }

    // =========================
    // CHECK
    // =========================
    public static boolean isWhitelisted(String playerName) {
        if (playerName == null || playerName.isBlank()) return false;
        String name = playerName.trim();
        try (Connection con = DatabaseManager.getConnection();
             PreparedStatement st = con.prepareStatement(
                     "SELECT 1 FROM whitelist WHERE player_name = ? COLLATE NOCASE")) {
            st.setString(1, name);
            try (ResultSet rs = st.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            Main.getInstance().getLogger().log(Level.FINE, "[Whitelist] Check error for: " + name, e);
            return false;
        }
    }

    // =========================
    // JOIN EVENT
    // =========================
    // PlayerLoginEvent is deprecated in Paper 26.3 (async pre-login is the modern hook) -
    // migration is a threading change and needs a dedicated tested task.
    @SuppressWarnings("deprecation")
    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerLogin(PlayerLoginEvent e) {
        if (!enabled) return;

        String playerName = e.getPlayer().getName();
        if (!isWhitelisted(playerName)) {
            // A pending scheduled addition still blocks the login, and the
            // player cannot see the chat countdown while offline — show it on
            // the kick screen instead.
            String pending = TimedListWarnings.pendingJoinWarningLine(
                    TimedAccessLists.AccessList.WHITELIST, playerName, true);
            e.disallow(PlayerLoginEvent.Result.KICK_WHITELIST,
                    MessageUtil.parse(PunishmentMessages.buildWhitelistKickMessage(
                                playerName, PunishmentMessages.getDiscordUrl(), pending)));
        }
    }
}
