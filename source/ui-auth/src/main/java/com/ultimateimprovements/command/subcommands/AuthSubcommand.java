package com.ultimateimprovements.command.subcommands;

import com.ultimateimprovements.command.CommandErrors;

import com.ultimateimprovements.config.MessagesManager;
import com.ultimateimprovements.core.Main;
import com.ultimateimprovements.core.Permissions;
import com.ultimateimprovements.mechanics.security.auth.AuthCommandAllowlist;
import com.ultimateimprovements.mechanics.security.auth.AuthConfig;
import com.ultimateimprovements.mechanics.security.auth.AuthDatabase;
import com.ultimateimprovements.mechanics.security.auth.AuthDialogs;
import com.ultimateimprovements.mechanics.security.auth.AuthForceLoginRequests;
import com.ultimateimprovements.mechanics.security.auth.AuthManager;
import com.ultimateimprovements.mechanics.security.auth.AuthPrompt;
import com.ultimateimprovements.mechanics.security.auth.PasswordPolicy;
import com.ultimateimprovements.util.AlertBroadcast;
import com.ultimateimprovements.util.MessageUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public final class AuthSubcommand {

    private AuthSubcommand() {}

    /**
     * Config message for the current language, parsed to a Component. Optional
     * {@code replacements} are (placeholder, value) pairs substituted before parsing.
     */
    private static Component msg(String path, String def, String... replacements) {
        String text = MessagesManager.getString(path, def);
        for (int i = 0; i + 1 < replacements.length; i += 2) {
            text = text.replace(replacements[i], replacements[i + 1]);
        }
        return MessageUtil.parse(text);
    }

    public static boolean execute(CommandSender sender, String[] args) {
        if (!Main.getInstance().getConfig().getBoolean("auth.enabled", true)) {
            CommandErrors.moduleDisabled(sender, "auth");
            return true;
        }
        if (args.length < 2) {
            // Bare /ui auth: before login it is the "show me the login window again"
            // shortcut (the only auth command allowed while frozen), otherwise usage.
            if (sender instanceof Player player && !isAuthenticated(player)) {
                return handleLogin(player);
            }
            sender.sendMessage(MessageUtil.parse(MessagesManager.getString("auth.admin.usage",
                    "<red>❌ Usage: </red><white>/ui auth login|whitelist|2fa|logout|changepassword|forcelogin|forceloginrequest|resetauth|delsession</white>")));
            return true;
        }

        return switch (args[1].toLowerCase(Locale.ROOT)) {
            case "login" -> handleLogin(sender);
            case "whitelist" -> handleWhitelist(sender, args);
            case "2fa" -> handle2FA(sender, args);
            case "forcelogin" -> handleForceLogin(sender, args);
            case "forceloginrequest" -> handleForceLoginRequestToggle(sender, args);
            case "resetauth" -> handleResetAuth(sender, args);
            case "delsession" -> handleDelSession(sender, args);
            case "logout" -> handleLogout(sender, args);
            case "changepassword" -> handleChangePassword(sender, args);
            default -> {
                sender.sendMessage(msg("auth.admin.unknown_subcommand",
                        "<red>❌ Unknown subcommand: </red><white>%subcommand%</white>",
                        "%subcommand%", args[1]));
                yield true;
            }
        };
    }

    /** True when the player passed authentication (or auth is off). */
    static boolean isAuthenticated(Player player) {
        AuthManager manager = AuthManager.getInstance();
        if (manager == null) return true;
        return manager.isAuthenticated(player.getUniqueId());
    }

    /**
     * {@code /ui auth login} — re-opens the auth dialog (the window is a client-side
     * Custom Screen, so the player may have lost it; this is the only auth command
     * allowed before login).
     */
    private static boolean handleLogin(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            CommandErrors.playerOnly(sender);
            return true;
        }
        if (AuthManager.getInstance() == null) {
            player.sendMessage(msg("auth.messages.not_initialized",
                    "<red>❌ Authorization system is not initialized!</red>"));
            return true;
        }
        if (isAuthenticated(player)) {
            player.sendMessage(MessageUtil.parse(MessagesManager.getString("auth.messages.already_authenticated",
                    "<gold>✦</gold> <white>You are already logged in!</white>")));
            return true;
        }
        player.sendMessage(MessageUtil.parse(MessagesManager.getString("auth.messages.opening_auth_window",
                "<yellow>✦</yellow> <gray>Opening authorization window...</gray>")));
        AuthPrompt.openNow(player);
        return true;
    }

    // =========================================================================
    // /ui auth whitelist [page] — chat menu of pre-login allowed commands
    // =========================================================================
    private static final int WHITELIST_PER_PAGE = 8;

    private static boolean handleWhitelist(CommandSender sender, String[] args) {
        if (!sender.hasPermission(Permissions.CMD_AUTH_WHITELIST)) {
            CommandErrors.noPermission(sender, Permissions.CMD_AUTH_WHITELIST);
            return true;
        }

        int requestedPage = 1;
        if (args.length >= 3) {
            try {
                requestedPage = Integer.parseInt(args[2]);
            } catch (NumberFormatException ignored) {
                requestedPage = 1;
            }
        }

        List<AuthCommandAllowlist.Entry> all = AuthCommandAllowlist.entries();
        int totalPages = Math.max(1, (all.size() + WHITELIST_PER_PAGE - 1) / WHITELIST_PER_PAGE);
        int page = Math.max(1, Math.min(requestedPage, totalPages));
        int from = (page - 1) * WHITELIST_PER_PAGE;
        int to = Math.min(from + WHITELIST_PER_PAGE, all.size());

        // ─── Header ───
        sender.sendMessage(MessageUtil.parse("<dark_gray>┏━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━┓"));
        String title = MessagesManager.getString("auth.messages.whitelist_title",
                "<gold>✦ <white>UltimateImprovements <gray>— Auth whitelist <dark_gray>(%page%/%pages%)");
        title = title.replace("%page%", String.valueOf(page)).replace("%pages%", String.valueOf(totalPages));
        sender.sendMessage(MessageUtil.parse("<dark_gray>┃ ").append(MessageUtil.parse(title)));
        String hint = MessagesManager.getString("auth.messages.whitelist_hint",
                "<gray>Check using tab-completion or this command.");
        sender.sendMessage(MessageUtil.parse("<dark_gray>┃ ").append(MessageUtil.parse(hint)));
        sender.sendMessage(MessageUtil.parse("<dark_gray>┣━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━┫"));

        // ─── Rows: /ui auth ... — description ───
        for (AuthCommandAllowlist.Entry entry : all.subList(from, to)) {
            String description = MessagesManager.getString(entry.descriptionKey(), entry.descriptionDefault());
            String clickCommand = entry.command().replace("[page]", "1");
            Component commandPart = Component.text(entry.command())
                    .color(NamedTextColor.WHITE)
                    .clickEvent(ClickEvent.runCommand(clickCommand))
                    .hoverEvent(HoverEvent.showText(MessageUtil.parse("<gray>Click to run")));
            Component line = MessageUtil.parse("<dark_gray>┃ ")
                    .append(commandPart)
                    .append(MessageUtil.parse(" <dark_gray>— <gray>" + description));
            sender.sendMessage(line);
        }

        // ─── Footer: page indicator + [<] / [>] ───
        sender.sendMessage(MessageUtil.parse("<dark_gray>┣━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━┫"));
        Component footer = MessageUtil.parse("<dark_gray>┃ <gray>Page <yellow>" + page + "<gray>/" + totalPages + "   ");
        if (page > 1) {
            footer = footer.append(Component.text("[<]")
                    .color(NamedTextColor.YELLOW)
                    .clickEvent(ClickEvent.runCommand("/ui auth whitelist " + (page - 1)))
                    .hoverEvent(HoverEvent.showText(MessageUtil.parse("<gray>Previous page"))));
        } else {
            footer = footer.append(MessageUtil.parse("<dark_gray>[<]"));
        }
        footer = footer.append(MessageUtil.parse("  "));
        if (page < totalPages) {
            footer = footer.append(Component.text("[>]")
                    .color(NamedTextColor.YELLOW)
                    .clickEvent(ClickEvent.runCommand("/ui auth whitelist " + (page + 1)))
                    .hoverEvent(HoverEvent.showText(MessageUtil.parse("<gray>Next page"))));
        } else {
            footer = footer.append(MessageUtil.parse("<dark_gray>[>]"));
        }
        sender.sendMessage(footer);
        sender.sendMessage(MessageUtil.parse("<dark_gray>┗━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━┛"));
        return true;
    }

    // =========================================================================
    // TAB-COMPLETE
    // Suggestions are per-sender: before login only {@code login} and
    // {@code whitelist} are allowed, after login the set depends on the
    // permission nodes. An empty-string entry is the SubCommandRegistry
    // convention for "suggest nothing, do not fall back to online player names".
    // =========================================================================
    public static List<String> tabComplete(CommandSender sender, String[] args) {
        if (args == null || args.length < 2) return List.of();
        String sub = args[1].toLowerCase(Locale.ROOT);

        if (args.length == 2) {
            return subcommandsFor(sender);
        }
        switch (sub) {
            case "whitelist" -> {
                return args.length == 3 ? List.of("1") : List.of("");
            }
            case "2fa" -> {
                return args.length == 3 ? List.of("setup", "disable") : List.of("");
            }
            case "forcelogin", "resetauth", "delsession" -> {
                if (args.length == 3) return onlinePlayerNames();
                return List.of(""); // password field — never suggest player names
            }
            case "changepassword" -> {
                return tabCompleteChangePassword(sender, args);
            }
            case "forceloginrequest" -> {
                return args.length == 3 ? List.of("on", "off") : List.of("");
            }
            default -> {
                return List.of("");
            }
        }
    }

    /** Subcommand names the sender may actually use right now. */
    private static List<String> subcommandsFor(CommandSender sender) {
        if (sender instanceof Player player && !isAuthenticated(player)) {
            // Frozen, unauthenticated player: the dialog re-open shortcut and the
            // whitelist menu (the two pre-login allow-listed auth subcommands).
            List<String> names = new ArrayList<>(List.of("login"));
            if (sender.hasPermission(Permissions.CMD_AUTH_WHITELIST)) names.add("whitelist");
            return names;
        }
        List<String> names = new ArrayList<>(List.of("2fa", "logout"));
        if (sender.hasPermission(Permissions.CMD_AUTH_CHANGEPASSWORD_SELF)
                || sender.hasPermission(Permissions.CMD_AUTH_CHANGEPASSWORD_OTHER)) {
            names.add("changepassword");
        }
        if (sender.hasPermission(Permissions.CMD_AUTH_WHITELIST)) names.add("whitelist");
        if (sender instanceof Player player && AlertBroadcast.hasAlertPermission(player)) {
            names.add("forceloginrequest");
        }
        if (sender.hasPermission("ui.command.auth.forcelogin")) names.add("forcelogin");
        if (sender.hasPermission("ui.command.auth.resetauth")) names.add("resetauth");
        if (sender.hasPermission("ui.command.auth.delsession")) names.add("delsession");
        return names;
    }

    private static List<String> tabCompleteChangePassword(CommandSender sender, String[] args) {
        if (args.length == 3) {
            List<String> modes = new ArrayList<>();
            if (sender.hasPermission(Permissions.CMD_AUTH_CHANGEPASSWORD_SELF)) modes.add("self");
            if (sender.hasPermission(Permissions.CMD_AUTH_CHANGEPASSWORD_OTHER)) modes.add("other");
            return modes;
        }
        String mode = args[2].toLowerCase(Locale.ROOT);
        if (mode.equals("other") && !(sender instanceof Player)) {
            if (args.length == 4) return onlinePlayerNames();
            return List.of(""); // password field — never suggest player names
        }
        return List.of("");
    }

    private static List<String> onlinePlayerNames() {
        List<String> names = new ArrayList<>();
        for (Player online : Bukkit.getOnlinePlayers()) names.add(online.getName());
        return names;
    }

    @SuppressWarnings("deprecation")
    private static UUID getOfflineUuid(String name) {
        return Bukkit.getOfflinePlayer(name).getUniqueId();
    }

    private static boolean handle2FA(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            CommandErrors.playerOnly(sender);
            return true;
        }

        UUID uuid = player.getUniqueId();
        AuthManager mgr = AuthManager.getInstance();
        if (mgr == null) {
            player.sendMessage(msg("auth.messages.not_initialized",
                    "<red>❌ Authorization system is not initialized!</red>"));
            return true;
        }

        // /ui auth 2fa setup <github_username>
        if (args.length >= 3 && args[2].equalsIgnoreCase("setup")) {
            if (args.length < 4) {
                player.sendMessage(msg("auth.twofa.usage_setup",
                        "<dark_red>❌</dark_red> <red>Usage: </red><white>/ui auth 2fa setup <github_username></white>"));
                return true;
            }
            if (!mgr.isAuthenticated(uuid)) {
                player.sendMessage(msg("auth.twofa.login_required_setup",
                        "<dark_red>❌</dark_red> <red>You must be logged in to set up 2FA!</red>"));
                return true;
            }
            String githubAccount = args[3].trim();
            if (githubAccount.isEmpty()) {
                player.sendMessage(msg("auth.twofa.usage_setup",
                        "<dark_red>❌</dark_red> <red>Usage: </red><white>/ui auth 2fa setup <github_username></white>"));
                return true;
            }
            if (!mgr.setupGithub2FA(uuid, githubAccount)) {
                player.sendMessage(msg("auth.twofa.github_taken",
                        "<red>❌ This GitHub account is already linked to another player.</red>"));
                return true;
            }
            player.sendMessage("");
            player.sendMessage(msg("auth.twofa.setup_title",
                    "<gold>✦ <white>2FA <dark_gray>— <gray>Setup"));
            player.sendMessage(msg("auth.twofa.divider", "<gray>━━━━━━━━━━━━━━━━━━━━━"));
            player.sendMessage(msg("auth.twofa.setup_enabled", "<green>✔ 2FA enabled!"));
            player.sendMessage(msg("auth.twofa.github_account",
                    "<gray>GitHub account: <white>%account%", "%account%", githubAccount));
            player.sendMessage(msg("auth.twofa.login_link_hint",
                    "<gray>On the next login you will receive a GitHub authorization link."));
            player.sendMessage(msg("auth.twofa.divider", "<gray>━━━━━━━━━━━━━━━━━━━━━"));
            player.sendMessage("");
            return true;
        }

        // /ui auth 2fa disable
        if (args.length >= 3 && args[2].equalsIgnoreCase("disable")) {
            if (!mgr.isAuthenticated(uuid)) {
                player.sendMessage(msg("auth.twofa.login_required_disable",
                        "<dark_red>❌</dark_red> <red>You must be logged in to disable 2FA!</red>"));
                return true;
            }
            if (!mgr.is2FAEnabled(uuid)) {
                player.sendMessage(msg("auth.twofa.not_enabled",
                        "<dark_red>❌</dark_red> <red>2FA is not enabled!</red>"));
                return true;
            }
            mgr.disable2FA(uuid);
            player.sendMessage(msg("auth.twofa.status_disabled", "<red>❌ 2FA disabled"));
            return true;
        }

        // /ui auth 2fa — the code flow is gone; with or without a 3rd argument show the status
        send2FAStatus(player, mgr);
        return true;
    }

    /**
     * 2FA status block for {@code /ui auth 2fa}: whether 2FA is on, which GitHub
     * account is linked and how to flip the switch.
     */
    private static void send2FAStatus(Player player, AuthManager mgr) {
        UUID uuid = player.getUniqueId();
        if (!mgr.is2FAEnabled(uuid)) {
            player.sendMessage(msg("auth.twofa.status_disabled", "<red>❌ 2FA disabled"));
            player.sendMessage(msg("auth.twofa.enable_hint",
                    "<gray>Enable: <yellow>/ui auth 2fa setup <github_username>"));
            return;
        }
        String account = mgr.getGithubUsername(uuid);
        player.sendMessage(msg("auth.twofa.status_enabled", "<green>✔ 2FA enabled"));
        player.sendMessage(msg("auth.twofa.github_account",
                "<gray>GitHub account: <white>%account%", "%account%", account == null ? "-" : account));
        player.sendMessage(AuthConfig.isGithub2FAEnabled()
                ? msg("auth.twofa.login_link_hint_short",
                        "<gray>On login you will get a GitHub authorization link.")
                : msg("auth.twofa.config_disabled",
                        "<red>⚠ GitHub 2FA is disabled in the config (auth.twofa.github.enabled: false)"));
        player.sendMessage(msg("auth.twofa.disable_hint",
                "<gray>Disable: <yellow>/ui auth 2fa disable"));
    }

    private static boolean handleForceLogin(CommandSender sender, String[] args) {
        if (!sender.hasPermission("ui.command.auth.forcelogin")) {
            CommandErrors.noPermission(sender, "ui.command.auth.forcelogin");
            return true;
        }
        if (args.length < 3) {
            sender.sendMessage(msg("auth.admin.forcelogin_usage",
                    "<red>❌ Usage: </red><white>/ui auth forcelogin <nick></white>"));
            return true;
        }
        String name = args[2];
        UUID uuid = getOfflineUuid(name);
        if (!AuthDatabase.isRegistered(uuid)) {
            sender.sendMessage(msg("auth.admin.forcelogin_not_registered",
                    "<red>❌ Player</red> <yellow>%player%</yellow> <red>is not registered!</red>",
                    "%player%", name));
            return true;
        }
        AuthManager mgr = AuthManager.getInstance();
        if (mgr == null) {
            sender.sendMessage(msg("auth.admin.forcelogin_not_initialized",
                    "<red>❌ Authorization system is not initialized!</red>"));
            return true;
        }
        sender.sendMessage(mgr.forceLogin(uuid, name, sender.getName())
                ? msg("auth.admin.forcelogin_success",
                        "<green>✔</green> <white>Player</white> <yellow>%player%</yellow> <white>force logged in.</white>",
                        "%player%", name)
                : msg("auth.admin.forcelogin_fail",
                        "<red>❌ Failed to force login player</red> <yellow>%player%</yellow>",
                        "%player%", name));
        return true;
    }

    /**
     * {@code /ui auth forceloginrequest <on|off>} — opt out of (or back in to) the
     * chat notifications sent when a player clicks "request a force login".
     * Only recipients of the alert permission need it; the console log always
     * keeps recording requests.
     */
    private static boolean handleForceLoginRequestToggle(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            CommandErrors.playerOnly(sender);
            return true;
        }
        if (!AlertBroadcast.hasAlertPermission(player)) {
            CommandErrors.noPermission(player, AlertBroadcast.PERMISSION);
            return true;
        }
        if (args.length < 3) {
            player.sendMessage(msg("auth.forcelogin_request.usage",
                    "<red>❌ Usage: </red><white>/ui auth forceloginrequest <on|off></white>"));
            return true;
        }
        String value = args[2].toLowerCase(Locale.ROOT);
        boolean enabled;
        if (value.equals("on") || value.equals("true") || value.equals("enable")) {
            enabled = true;
        } else if (value.equals("off") || value.equals("false") || value.equals("disable")) {
            enabled = false;
        } else {
            player.sendMessage(msg("auth.forcelogin_request.usage",
                    "<red>❌ Usage: </red><white>/ui auth forceloginrequest <on|off></white>"));
            return true;
        }
        AuthForceLoginRequests.setAlertsEnabled(player.getUniqueId(), enabled);
        player.sendMessage(enabled
                ? msg("auth.forcelogin_request.toggle_on",
                        "<green>✔</green> <white>Force-login request notifications enabled.</white>")
                : msg("auth.forcelogin_request.toggle_off",
                        "<yellow>✦</yellow> <white>Force-login request notifications disabled.</white>"));
        return true;
    }

    private static boolean handleResetAuth(CommandSender sender, String[] args) {
        if (!sender.hasPermission("ui.command.auth.resetauth")) {
            CommandErrors.noPermission(sender, "ui.command.auth.resetauth");
            return true;
        }
        if (args.length < 3) {
            sender.sendMessage(msg("auth.admin.resetauth_usage",
                    "<red>❌ Usage: </red><white>/ui auth resetauth <nick></white>"));
            return true;
        }
        String name = args[2];
        UUID uuid = getOfflineUuid(name);
        if (!AuthDatabase.isRegistered(uuid)) {
            sender.sendMessage(msg("auth.admin.resetauth_not_registered",
                    "<red>❌ Player</red> <yellow>%player%</yellow> <red>is not registered!</red>",
                    "%player%", name));
            return true;
        }
        AuthManager mgr = AuthManager.getInstance();
        if (mgr == null) {
            sender.sendMessage(msg("auth.admin.resetauth_not_initialized",
                    "<red>❌ Authorization system is not initialized!</red>"));
            return true;
        }
        sender.sendMessage(mgr.resetAuth(uuid)
                ? msg("auth.admin.resetauth_success",
                        "<green>✔</green> <white>Registration of player</white> <yellow>%player%</yellow> <white>completely removed.</white>",
                        "%player%", name)
                : msg("auth.admin.resetauth_fail",
                        "<red>❌ Failed to delete registration of player</red> <yellow>%player%</yellow>",
                        "%player%", name));
        return true;
    }

    private static boolean handleDelSession(CommandSender sender, String[] args) {
        if (!sender.hasPermission("ui.command.auth.delsession")) {
            CommandErrors.noPermission(sender, "ui.command.auth.delsession");
            return true;
        }
        if (args.length < 3) {
            sender.sendMessage(msg("auth.admin.delsession_usage",
                    "<red>❌ Usage: </red><white>/ui auth delsession <nick></white>"));
            return true;
        }
        String name = args[2];
        UUID uuid = getOfflineUuid(name);
        if (!AuthDatabase.isRegistered(uuid)) {
            sender.sendMessage(msg("auth.admin.delsession_not_registered",
                    "<red>❌ Player</red> <yellow>%player%</yellow> <red>is not registered!</red>",
                    "%player%", name));
            return true;
        }
        AuthManager mgr = AuthManager.getInstance();
        if (mgr == null) {
            sender.sendMessage(msg("auth.admin.delsession_not_initialized",
                    "<red>❌ Authorization system is not initialized!</red>"));
            return true;
        }
        sender.sendMessage(mgr.deleteSession(uuid)
                ? msg("auth.admin.delsession_success",
                        "<green>✔</green> <white>Session of player</white> <yellow>%player%</yellow> <white>reset (logout).</white>",
                        "%player%", name)
                : msg("auth.admin.delsession_fail",
                        "<red>❌ Failed to reset session of player</red> <yellow>%player%</yellow>",
                        "%player%", name));
        return true;
    }

    /**
     * Chat-based logout: /ui auth logout — opens the confirmation dialog.
     * Confirming resets the stored session and kicks the player; no password is
     * involved, so nothing secret can leak through chat.
     */
    private static boolean handleLogout(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            CommandErrors.playerOnly(sender);
            return true;
        }
        AuthManager mgr = AuthManager.getInstance();
        if (mgr == null) {
            player.sendMessage(msg("auth.messages.not_initialized",
                    "<red>❌ Authorization system is not initialized!</red>"));
            return true;
        }
        if (!mgr.isAuthenticated(player.getUniqueId())) {
            player.sendMessage(msg("auth.admin.not_authenticated",
                    "<red>❌ You are not logged in!</red>"));
            return true;
        }
        AuthDialogs.openLogoutConfirm(player);
        return true;
    }

    /**
     * {@code /ui auth changepassword self|other} — the single password-change
     * command. {@code self} opens the old+new dialog for the sender; {@code other}
     * opens the admin reset dialog (with confirmation) for players, while the
     * console uses the argument form {@code other <nick> <new_password>}.
     */
    private static boolean handleChangePassword(CommandSender sender, String[] args) {
        String mode = args.length >= 3 ? args[2].toLowerCase(Locale.ROOT) : "";
        return switch (mode) {
            case "self" -> handleSelfChangePassword(sender, args);
            case "other" -> handleChangePasswordOther(sender, args);
            default -> {
                sender.sendMessage(msg("auth.admin.changepassword_usage",
                        "<red>❌ Usage: </red><white>/ui auth changepassword self|other</white>"));
                yield true;
            }
        };
    }

    /**
     * Self-service password change: opens the dialog with the old and the new
     * password fields. Nothing is accepted through chat — command arguments would
     * end up in the console, chat-plugin logs and the client's command history.
     */
    private static boolean handleSelfChangePassword(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            CommandErrors.playerOnly(sender);
            return true;
        }
        if (!player.hasPermission(Permissions.CMD_AUTH_CHANGEPASSWORD_SELF)) {
            CommandErrors.noPermission(player, Permissions.CMD_AUTH_CHANGEPASSWORD_SELF);
            return true;
        }
        AuthManager mgr = AuthManager.getInstance();
        if (mgr == null) {
            player.sendMessage(msg("auth.messages.not_initialized",
                    "<red>❌ Authorization system is not initialized!</red>"));
            return true;
        }
        if (!mgr.isAuthenticated(player.getUniqueId())) {
            player.sendMessage(msg("auth.admin.not_authenticated",
                    "<red>❌ You are not logged in!</red>"));
            return true;
        }
        if (args.length > 3) {
            player.sendMessage(msg("auth.messages.no_password_in_chat",
                    "<yellow>⚠ Do not type passwords in chat — open the password change window.</yellow>"));
        }
        AuthDialogs.openChangePassword(player);
        return true;
    }

    /**
     * Admin password reset. A player with
     * {@code ui.command.auth.changepassword.other} gets the dialog (nickname + new
     * password, then a confirmation screen); the console keeps plain arguments,
     * since console input is not broadcast to chat logs.
     */
    private static boolean handleChangePasswordOther(CommandSender sender, String[] args) {
        if (!sender.hasPermission(Permissions.CMD_AUTH_CHANGEPASSWORD_OTHER)) {
            CommandErrors.noPermission(sender, Permissions.CMD_AUTH_CHANGEPASSWORD_OTHER);
            return true;
        }
        if (sender instanceof Player player) {
            if (!isAuthenticated(player)) {
                player.sendMessage(msg("auth.admin.not_authenticated",
                        "<red>❌ You are not logged in!</red>"));
                return true;
            }
            if (args.length > 3) {
                player.sendMessage(msg("auth.messages.no_password_in_chat",
                        "<yellow>⚠ Do not type passwords in chat — open the password change window.</yellow>"));
            }
            AuthDialogs.openAdminChangePassword(player);
            return true;
        }
        if (args.length < 5) {
            sender.sendMessage(msg("auth.admin.chgpass_usage",
                    "<red>❌ Usage: </red><white>/ui auth changepassword other <nick> <new_password></white>"));
            return true;
        }
        String name = args[3], newPass = args[4];
        String policyError = PasswordPolicy.validate(newPass);
        if (policyError != null) {
            sender.sendMessage(MessageUtil.parse(policyError));
            return true;
        }
        UUID uuid = getOfflineUuid(name);
        if (!AuthDatabase.isRegistered(uuid)) {
            sender.sendMessage(msg("auth.admin.chgpass_not_registered",
                    "<red>❌ Player</red> <yellow>%player%</yellow> <red>is not registered!</red>",
                    "%player%", name));
            return true;
        }
        AuthManager mgr = AuthManager.getInstance();
        if (mgr == null) {
            sender.sendMessage(msg("auth.admin.chgpass_not_initialized",
                    "<red>❌ Authorization system is not initialized!</red>"));
            return true;
        }
        boolean changed = mgr.changePassword(uuid, newPass);
        sender.sendMessage(changed
                ? msg("auth.admin.chgpass_dialog_success",
                        "<green>✔</green> <white>Password of player </white><yellow>%player%</yellow><white> changed.</white>",
                        "%player%", name)
                : msg("auth.admin.chgpass_dialog_fail",
                        "<red>❌ Failed to change the password (check the length).</red>"));
        return true;
    }
}
