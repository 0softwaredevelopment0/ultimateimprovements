package com.ultimateimprovements.mechanics.security.auth;

import com.ultimateimprovements.command.CommandErrors;
import com.ultimateimprovements.config.MessagesManager;
import com.ultimateimprovements.core.Main;
import com.ultimateimprovements.core.Permissions;
import com.ultimateimprovements.util.ConsoleLogger;
import com.ultimateimprovements.util.MessageUtil;
import io.papermc.paper.connection.PlayerGameConnection;
import io.papermc.paper.dialog.DialogResponseView;
import io.papermc.paper.event.player.PlayerCustomClickEvent;
import net.kyori.adventure.key.Key;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * AuthDialogHandler — listens for {@link PlayerCustomClickEvent} and handles
 * password form submission or authentication cancellation from the Custom Screen.
 * <p>
 * Two modes:
 * <ul>
 *   <li>{@code ultimateimprovements:auth_submit} — submit the password (Continue)</li>
 *   <li>{@code ultimateimprovements:auth_cancel} — cancel authentication (Exit → kick)</li>
 *   <li>{@code ultimateimprovements:auth_forcelogin_request} — ask staff for a
 *       force login (never authenticates by itself)</li>
 * </ul>
 */
public class AuthDialogHandler implements Listener {

    private static final Key AUTH_SUBMIT_KEY = Key.key("ultimateimprovements", "auth_submit");
    private static final Key AUTH_CANCEL_KEY = Key.key("ultimateimprovements", "auth_cancel");
    private static final Key AUTH_FORCELOGIN_REQUEST_KEY =
            Key.key("ultimateimprovements", "auth_forcelogin_request");

    /** A validated admin password reset awaiting the confirmation dialog. */
    private record PendingAdminChange(String targetName, UUID targetUuid, String newPassword, long expiresAt) {}

    private static final long PENDING_ADMIN_CHANGE_TTL_MS = 5 * 60_000L;

    /** Pending admin password reset confirmations, keyed by the acting player. */
    private final Map<UUID, PendingAdminChange> pendingAdminChanges = new ConcurrentHashMap<>();

    @EventHandler(priority = EventPriority.LOWEST)
    public void onCustomClick(PlayerCustomClickEvent event) {
        Key identifier = event.getIdentifier();

        // Get the player through PlayerGameConnection
        Player player = getPlayerFromConnection(event);
        if (player == null) return;
        if (identifier == null) return;

        // The client closes a dialog the moment any button is pressed and never tells
        // the server — remember it, otherwise AuthPrompt would assume the auth screen
        // is still on the player's display.
        if (identifier.equals(AUTH_SUBMIT_KEY) || identifier.equals(AUTH_CANCEL_KEY)
                || identifier.equals(AUTH_FORCELOGIN_REQUEST_KEY)) {
            AuthPrompt.markClosed(player);
        }

        // ─── Force-login request: notify staff, keep the player on the login screen ───
        if (identifier.equals(AUTH_FORCELOGIN_REQUEST_KEY)) {
            AuthForceLoginRequests.request(player);
            // The client always closes the dialog on any button press, so re-send
            // the form after a short delay instead of leaving the player frozen
            // with no window at all.
            AuthPrompt.openLater(player, 500L);
            return;
        }

        // ─── GitHub 2FA challenge: cancel → back to the password window ───
        if (AuthDialogs.matches(identifier, AuthDialogs.TWOFA_CANCEL)) {
            Auth2FA twofa = Auth2FA.getInstance();
            if (twofa != null) twofa.clearPending(player.getUniqueId());
            sendCancelled(player);
            AuthPrompt.openLater(player, 500L);
            return;
        }

        // ─── Logout confirmation ───
        if (AuthDialogs.matches(identifier, AuthDialogs.LOGOUT_CONFIRM)) {
            AuthManager manager = AuthManager.getInstance();
            if (manager != null) manager.logout(player);
            return;
        }
        if (AuthDialogs.matches(identifier, AuthDialogs.LOGOUT_CANCEL)) {
            sendCancelled(player);
            return;
        }

        // ─── Self password change (old + new password) ───
        if (AuthDialogs.matches(identifier, AuthDialogs.CHANGEPASS_SUBMIT)) {
            // The dialog id is client-reported: a crafted custom-click packet must
            // not reach the password change of an unauthenticated player.
            AuthManager manager = AuthManager.getInstance();
            if (manager == null || !manager.isAuthenticated(player.getUniqueId())) {
                player.sendMessage(MessageUtil.parse(MessagesManager.getString(
                        "auth.admin.not_authenticated",
                        "<red>❌ You are not logged in!</red>")));
                return;
            }
            if (!player.hasPermission(Permissions.CMD_AUTH_CHANGEPASSWORD_SELF)) {
                CommandErrors.noPermission(player, Permissions.CMD_AUTH_CHANGEPASSWORD_SELF);
                return;
            }
            DialogResponseView response = event.getDialogResponseView();
            if (response == null) return;
            String oldPassword = response.getText(AuthDialogs.KEY_OLD);
            String newPassword = response.getText(AuthDialogs.KEY_NEW);
            if (oldPassword == null || oldPassword.isEmpty() || newPassword == null || newPassword.isEmpty()) {
                player.sendMessage(MessageUtil.parse(MessagesManager.getString(
                        "auth.messages.changepass_fields_required",
                        "<red>❌ Old and new password are required.</red>")));
                return;
            }
            if (rejectOversizedPassword(player, oldPassword)
                    || rejectOversizedPassword(player, newPassword)) {
                return;
            }
            AuthAuthenticator authenticator = AuthAuthenticator.getInstance();
            if (authenticator != null) {
                authenticator.handleSelfChangePassword(player, oldPassword, newPassword);
            }
            return;
        }
        if (AuthDialogs.matches(identifier, AuthDialogs.CHANGEPASS_CANCEL)) {
            sendCancelled(player);
            return;
        }

        // ─── Admin password reset (nickname + new password) ───
        if (AuthDialogs.matches(identifier, AuthDialogs.CHGPASS_SUBMIT)) {
            AuthManager manager = AuthManager.getInstance();
            if (manager == null || !manager.isAuthenticated(player.getUniqueId())) {
                player.sendMessage(MessageUtil.parse(MessagesManager.getString(
                        "auth.admin.not_authenticated",
                        "<red>❌ You are not logged in!</red>")));
                return;
            }
            if (!player.hasPermission(Permissions.CMD_AUTH_CHANGEPASSWORD_OTHER)) {
                CommandErrors.noPermission(player, Permissions.CMD_AUTH_CHANGEPASSWORD_OTHER);
                return;
            }
            DialogResponseView response = event.getDialogResponseView();
            if (response == null) return;
            String newPassword = response.getText(AuthDialogs.KEY_NEW);
            if (rejectOversizedPassword(player, newPassword)) {
                return;
            }
            requestAdminPasswordChange(player, response.getText(AuthDialogs.KEY_TARGET), newPassword);
            return;
        }
        if (AuthDialogs.matches(identifier, AuthDialogs.CHGPASS_CONFIRM)) {
            AuthManager manager = AuthManager.getInstance();
            if (manager == null || !manager.isAuthenticated(player.getUniqueId())) {
                pendingAdminChanges.remove(player.getUniqueId());
                player.sendMessage(MessageUtil.parse(MessagesManager.getString(
                        "auth.admin.not_authenticated",
                        "<red>❌ You are not logged in!</red>")));
                return;
            }
            if (!player.hasPermission(Permissions.CMD_AUTH_CHANGEPASSWORD_OTHER)) {
                pendingAdminChanges.remove(player.getUniqueId());
                CommandErrors.noPermission(player, Permissions.CMD_AUTH_CHANGEPASSWORD_OTHER);
                return;
            }
            PendingAdminChange pending = pendingAdminChanges.remove(player.getUniqueId());
            if (pending == null || pending.expiresAt() < System.currentTimeMillis()) {
                player.sendMessage(MessageUtil.parse(MessagesManager.getString(
                        "auth.admin.changepassword_expired",
                        "<red>❌ Password change request expired — open the dialog again.</red>")));
                return;
            }
            changePasswordFor(player, pending.targetName(), pending.newPassword());
            return;
        }
        if (AuthDialogs.matches(identifier, AuthDialogs.CHGPASS_CANCEL)) {
            pendingAdminChanges.remove(player.getUniqueId());
            sendCancelled(player);
            return;
        }

        // ─── Cancel (Exit Server) ───
        if (identifier.equals(AUTH_CANCEL_KEY)) {
            String kickMsg = MessagesManager.getString("auth.dialog.kick_cancelled",
                    "<red>❌ Authentication cancelled.\n<gray>You cancelled the authentication process.</red>");
            // Small delay so the client has time to close the dialog
            Bukkit.getScheduler().runTaskLater(Main.getInstance(), () -> {
                if (player.isOnline()) {
                    player.kick(MessageUtil.parse(kickMsg));
                }
            }, 5L);
            ConsoleLogger.info("[AuthDialog] Player " + player.getName() + " cancelled authentication (Exit button).");
            return;
        }

        // ─── Submit (Continue) ───
        if (!identifier.equals(AUTH_SUBMIT_KEY)) return;

        // Extract the password from DialogResponseView (Paper API)
        DialogResponseView response = event.getDialogResponseView();
        if (response == null) {
            ConsoleLogger.warn("[AuthDialog] No dialog response view in auth submit from " + player.getName());
            showErrorAndReopen(player);
            return;
        }

        String password = response.getText("password");
        if (password == null || password.isEmpty()) {
            showErrorAndReopen(player);
            return;
        }
        // The dialog field limit is client-side only — a crafted response packet
        // can exceed max_length, so enforce it here for login and registration too.
        if (rejectOversizedPassword(player, password)) {
            showErrorAndReopen(player);
            return;
        }

        ConsoleLogger.info("[AuthDialog] Password submitted by " + player.getName());

        // The client has already closed the dialog. Mark the request before delegating
        // so AuthPrompt does not interpret post-submit movement/input as a missing window.
        AuthManager manager = AuthManager.getInstance();
        if (manager == null) {
            player.sendMessage(MessageUtil.parse(MessagesManager.getString(
                    "auth.messages.not_initialized",
                    "<red>❌ Authorization system is not initialized!</red>")));
            showErrorAndReopen(player);
            return;
        }

        AuthPrompt.markSubmitting(player);
        try {
            manager.handlePasswordSubmit(player, password);
        } catch (RuntimeException e) {
            AuthPrompt.finishSubmitting(player);
            ConsoleLogger.error("[AuthDialog] Password submission failed for "
                    + player.getName() + ": " + e.getMessage());
            showErrorAndReopen(player);
        }
    }

    /**
     * Validates the admin password reset submitted through the {@code auth_chgpass_submit}
     * dialog and opens the confirmation screen. The change is applied only after
     * the player clicks the confirmation button ({@link AuthDialogs#CHGPASS_CONFIRM}).
     */
    @SuppressWarnings("deprecation")
    private void requestAdminPasswordChange(Player actor, String targetName, String newPassword) {
        if (targetName == null || targetName.isBlank() || newPassword == null || newPassword.isEmpty()) {
            actor.sendMessage(MessageUtil.parse(MessagesManager.getString(
                    "auth.admin.chgpass_dialog_fields",
                    "<red>❌ Player nickname and new password are required.</red>")));
            return;
        }
        String policyError = PasswordPolicy.validate(newPassword);
        if (policyError != null) {
            actor.sendMessage(MessageUtil.parse(policyError));
            return;
        }
        String trimmed = targetName.trim();
        UUID targetUuid = org.bukkit.Bukkit.getOfflinePlayer(trimmed).getUniqueId();
        if (!AuthDatabase.isRegistered(targetUuid)) {
            actor.sendMessage(MessageUtil.parse(MessagesManager.getString(
                    "auth.admin.chgpass_dialog_not_registered",
                    "<red>❌ Player </red><yellow>%player%</yellow><red> is not registered!</red>")
                    .replace("%player%", trimmed)));
            return;
        }
        if (AuthManager.getInstance() == null) {
            actor.sendMessage(MessageUtil.parse(MessagesManager.getString(
                    "auth.admin.chgpass_dialog_not_initialized",
                    "<red>❌ Authorization system is not initialized!</red>")));
            return;
        }
        pendingAdminChanges.put(actor.getUniqueId(), new PendingAdminChange(
                trimmed, targetUuid, newPassword, System.currentTimeMillis() + PENDING_ADMIN_CHANGE_TTL_MS));
        AuthDialogs.openAdminChangePasswordConfirm(actor, trimmed);
    }

    /**
     * Applies the admin password reset submitted through the {@code auth_chgpass_submit} dialog.
     */
    @SuppressWarnings("deprecation")
    private static void changePasswordFor(Player actor, String targetName, String newPassword) {
        if (targetName == null || targetName.isBlank() || newPassword == null || newPassword.isEmpty()) {
            actor.sendMessage(MessageUtil.parse(MessagesManager.getString(
                    "auth.admin.chgpass_dialog_fields",
                    "<red>❌ Player nickname and new password are required.</red>")));
            return;
        }
        String policyError = PasswordPolicy.validate(newPassword);
        if (policyError != null) {
            actor.sendMessage(MessageUtil.parse(policyError));
            return;
        }
        UUID targetUuid = org.bukkit.Bukkit.getOfflinePlayer(targetName.trim()).getUniqueId();
        if (!AuthDatabase.isRegistered(targetUuid)) {
            actor.sendMessage(MessageUtil.parse(MessagesManager.getString(
                    "auth.admin.chgpass_dialog_not_registered",
                    "<red>❌ Player </red><yellow>%player%</yellow><red> is not registered!</red>")
                    .replace("%player%", targetName.trim())));
            return;
        }
        AuthManager manager = AuthManager.getInstance();
        if (manager == null) {
            actor.sendMessage(MessageUtil.parse(MessagesManager.getString(
                    "auth.admin.chgpass_dialog_not_initialized",
                    "<red>❌ Authorization system is not initialized!</red>")));
            return;
        }
        boolean changed = manager.changePassword(targetUuid, newPassword);
        actor.sendMessage(changed
                ? MessageUtil.parse(MessagesManager.getString(
                        "auth.admin.chgpass_dialog_success",
                        "<green>✔</green> <white>Password of player </white><yellow>%player%</yellow><white> changed.</white>")
                        .replace("%player%", targetName.trim()))
                : MessageUtil.parse(MessagesManager.getString(
                        "auth.admin.chgpass_dialog_fail",
                        "<dark_red>❌</dark_red> <red>Failed to change the password (check the length).</red>")));
        ConsoleLogger.info("[Auth] Password reset by " + actor.getName() + " for " + targetName.trim()
                + " (" + targetUuid + "), success=" + changed);
    }

    /**
     * Gets the Bukkit Player from PlayerCustomClickEvent via PlayerGameConnection.
     */
    private static Player getPlayerFromConnection(PlayerCustomClickEvent event) {
        if (event.getCommonConnection() instanceof PlayerGameConnection gameConn) {
            return gameConn.getPlayer();
        }
        ConsoleLogger.warn("[AuthDialog] Could not get Player from event connection");
        return null;
    }

    /**
     * Rejects a password that exceeds the configured maximum length. The
     * {@code max_length} field limit in the dialogs is enforced by the client
     * only, so a crafted custom-click packet can bypass it; every dialog
     * password is validated here on the server. The warning is sent with the
     * configured UI prefix.
     */
    private static boolean rejectOversizedPassword(Player player, String password) {
        if (password == null) return false;
        int max = AuthConfig.getMaxPasswordLength();
        if (password.length() <= max) return false;
        String message = MessagesManager.getString(
                "auth.messages.password_too_long",
                "<red>❌ Password must not exceed </red><yellow>%max%</yellow><red> characters!</red>")
                .replace("%max%", String.valueOf(max));
        player.sendMessage(MessageUtil.parse(MessageUtil.PREFIX + message));
        return true;
    }

    /**
     * Sends the shared "action cancelled" notice — config key {@code auth.messages.cancelled}.
     */
    private static void sendCancelled(Player player) {
        player.sendMessage(MessageUtil.parse(MessagesManager.getString("auth.messages.cancelled",
                "<gray>Cancelled.</gray>")));
    }

    /**
     * Shows an error and re-opens the dialog.
     */
    private void showErrorAndReopen(Player player) {
        AuthPrompt.openLater(player, 500L);
    }



    /**
     * Registers the listener in the plugin.
     */
    public static void register(org.bukkit.plugin.Plugin plugin) {
        Bukkit.getPluginManager().registerEvents(new AuthDialogHandler(), plugin);
        ConsoleLogger.info("[AuthDialog] AuthDialogHandler registered");
    }
}
