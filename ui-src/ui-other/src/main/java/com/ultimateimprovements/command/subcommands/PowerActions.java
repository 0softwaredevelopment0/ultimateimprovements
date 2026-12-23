package com.ultimateimprovements.command.subcommands;

import com.ultimateimprovements.command.CommandErrors;
import com.ultimateimprovements.command.PowerManager;
import com.ultimateimprovements.config.MessagesManager;
import com.ultimateimprovements.core.Permissions;
import com.ultimateimprovements.util.MessageUtil;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.Locale;

/**
 * Shared implementation of {@code /ui stop [confirm|undo]} and
 * {@code /ui restart [confirm|undo]}.
 * <p>
 * A player request creates a pending action and prints a clickable
 * confirmation prompt. Confirming starts the configured countdown and then
 * shuts the server down or restarts it. A console request creates a pending
 * action too and prints a plain-text prompt (the console cannot click chat
 * buttons) telling the operator to run {@code /ui <command> confirm} or
 * {@code /ui <command> cancel}. The request expires after
 * {@code power.request_timeout} seconds; console confirmation runs the action
 * directly.
 * <p>
 * Error codes used here (command-specific, see {@link CommandErrors}):
 * <ul>
 *   <li>{@code 034} — another power action is already pending or counting down;</li>
 *   <li>{@code 035} — there is no pending power action to confirm or undo.</li>
 * </ul>
 */
final class PowerActions {

    /** 034 — another server power action is already pending. */
    static final int ERR_ALREADY_PENDING = 34;
    /** 035 — no pending server power action. */
    static final int ERR_NO_PENDING = 35;

    private PowerActions() {}

    static boolean execute(CommandSender sender, String[] args, boolean restart) {
        String command = restart ? "restart" : "stop";
        String permission = restart ? Permissions.CMD_POWER_REBOOT : Permissions.CMD_POWER_OFF;

        PowerManager power = PowerManager.getInstance();
        if (power == null) {
            CommandErrors.unknownError(sender);
            return true;
        }

        String arg = args.length >= 2 ? args[1].toLowerCase(Locale.ROOT) : "";
        return switch (arg) {
            case "" -> request(sender, power, restart, command, permission);
            case "confirm" -> confirm(sender, power, restart, command, permission);
            case "undo", "cancel" -> undo(sender, power, restart);
            default -> {
                CommandErrors.syntaxError(sender);
                send(sender, message("power.usage",
                        "<gray>Usage:</gray> <white>/ui %command% [confirm|undo]</white>")
                        .replace("%command%", command));
                yield true;
            }
        };
    }

    private static boolean request(CommandSender sender, PowerManager power,
                                   boolean restart, String command, String permission) {
        if (!(sender instanceof Player player)) {
            if (power.hasPendingRequest() || power.hasActiveCountdown()) {
                sendAlreadyPending(sender, command, actionTitle(restart));
                return true;
            }
            if (restart) {
                power.requestRestart(null, null);
            } else {
                power.requestStop(null, null);
            }
            String action = actionTitle(restart);
            send(sender, message("power.console_request",
                    "<dark_gray>[<dark_red>⚠</dark_red>]</dark_gray> <red>%action% requested.</red> "
                            + "<gray>Type</gray> <white>/ui %command% confirm</white> "
                            + "<gray>or</gray> <white>/ui %command% cancel</white> "
                            + "<gray>within</gray> <white>%seconds% s</white><gray>.</gray>")
                    .replace("%command%", command)
                    .replace("%action%", action)
                    .replace("%seconds%", String.valueOf(power.getRequestTimeout())));
            return true;
        }

        if (!player.hasPermission(permission)) {
            CommandErrors.noPermission(player, permission);
            return true;
        }

        if (power.hasPendingRequest() || power.hasActiveCountdown()) {
            sendAlreadyPending(player, command, actionTitle(restart));
            return true;
        }

        if (restart) {
            power.requestRestart(player.getName(), player.getUniqueId());
        } else {
            power.requestStop(player.getName(), player.getUniqueId());
        }

        String action = actionTitle(restart);
        send(player, message("power.request_prompt",
                "<dark_gray>[<dark_red>⚠</dark_red>]</dark_gray> <red>%action% requested.</red> "
                        + "<gray>Click the confirm button below, or if you can't use it, type</gray> "
                        + "<white>/ui %command% confirm</white> <gray>instead.</gray>")
                .replace("%command%", command)
                .replace("%action%", action));
        player.sendMessage(MessageUtil.parse(buttons(command, action)));

        Bukkit.getConsoleSender().sendMessage(MessageUtil.parse(MessageUtil.PREFIX
                + message("power.request_console",
                        "<yellow>%player%</yellow> <gray>requested server %command%.</gray> "
                                + "<gray>Confirm with</gray> <white>/ui %command% confirm</white> "
                                + "<gray>or cancel with</gray> <white>/ui %command% undo</white><gray>.</gray>")
                .replace("%player%", player.getName())
                .replace("%command%", command)));
        return true;
    }

    private static boolean confirm(CommandSender sender, PowerManager power,
                                   boolean restart, String command, String permission) {
        if (!(sender instanceof Player player)) {
            if (!power.hasPendingRequest()) {
                sendNoPending(sender, restart);
                return true;
            }

            PowerManager.RequestType expected = restart
                    ? PowerManager.RequestType.RESTART
                    : PowerManager.RequestType.STOP;
            if (power.getCurrentRequestType() != expected
                    || !power.consumePendingRequest()) {
                sendAlreadyPending(sender, command, actionTitle(restart));
                return true;
            }

            send(sender, message("power.console_confirm_started",
                    "<green>✔</green> <gray>Confirmed — server %action% is starting.</gray>")
                    .replace("%action%", actionTitle(restart)));
            power.executeDirect(restart);
            return true;
        }

        if (!player.hasPermission(permission)) {
            CommandErrors.noPermission(player, permission);
            return true;
        }

        if (!power.hasPendingRequest()) {
            sendNoPending(player, restart);
            return true;
        }

        PowerManager.RequestType expected = restart
                ? PowerManager.RequestType.RESTART
                : PowerManager.RequestType.STOP;
        if (power.getCurrentRequestType() != expected) {
            sendAlreadyPending(player, command, actionTitle(restart));
            return true;
        }

        if (power.getRequesterUuid() == null) {
            // A console-originated pending request can only be confirmed from
            // the console; a player must not bypass that step.
            sendNoPending(player, restart);
            return true;
        }

        if (!power.confirmRequest()) {
            sendAlreadyPending(player, command, actionTitle(restart));
            return true;
        }

        send(player, message("power.confirm_started",
                "<green>✔</green> <gray>Confirmed — server %action% is starting the countdown.</gray>")
                .replace("%action%", actionTitle(restart)));
        return true;
    }

    private static boolean undo(CommandSender sender, PowerManager power, boolean restart) {
        if (sender instanceof Player player
                && !power.isRequester(player.getUniqueId())
                && !player.hasPermission(Permissions.CMD_POWER_UNDO)) {
            CommandErrors.noPermission(player, Permissions.CMD_POWER_UNDO);
            return true;
        }

        if (!power.hasPendingRequest() && !power.hasActiveCountdown()) {
            sendNoPending(sender, restart);
            return true;
        }

        String undoer = sender instanceof Player player ? player.getName() : "Console";
        String action = power.undoRequest(undoer);
        if (action == null) {
            sendNoPending(sender, restart);
            return true;
        }

        send(sender, message("power.undo_done",
                "<green>✔</green> <gray>%action% cancelled.</gray>")
                .replace("%action%", action));
        return true;
    }

    // ═══════════ MESSAGES ═══════════

    private static void sendAlreadyPending(CommandSender sender, String command, String action) {
        CommandErrors.custom(sender, ERR_ALREADY_PENDING,
                message("power.error_already_pending",
                        "<red>Another server power action is already pending.</red> "
                                + "<gray>Wait for it to finish, or cancel it with</gray> "
                                + "<white>/ui %command% undo</white><gray>.</gray>")
                        .replace("%command%", command)
                        .replace("%action%", action));
    }

    private static void sendNoPending(CommandSender sender, boolean restart) {
        CommandErrors.custom(sender, ERR_NO_PENDING,
                message("power.error_no_request",
                        "<red>There is no pending %action% request to confirm or cancel.</red>")
                        .replace("%action%", actionTitle(restart)));
    }

    private static String buttons(String command, String action) {
        String confirm = message("power.confirm_button",
                "<dark_gray>[<dark_green>✔</dark_green> <green>Confirm</green><dark_gray>]</dark_gray>")
                .replace("%command%", command)
                .replace("%action%", action);
        String undo = message("power.undo_button",
                "<dark_gray>[<dark_red>❌</dark_red> <red>Cancel</red><dark_gray>]</dark_gray>")
                .replace("%command%", command);
        return "<click:run_command:'/ui " + command + " confirm'>" + confirm + "</click>  "
                + "<click:run_command:'/ui " + command + " undo'>" + undo + "</click>";
    }

    private static String actionTitle(boolean restart) {
        return restart
                ? MessagesManager.getString("power.action_restart_title", "Restart")
                : MessagesManager.getString("power.action_stop_title", "Shutdown");
    }

    private static String message(String key, String def) {
        return MessagesManager.getString(key, def);
    }

    private static void send(CommandSender sender, String miniMessage) {
        sender.sendMessage(MessageUtil.parse(MessageUtil.PREFIX + miniMessage));
    }
}
