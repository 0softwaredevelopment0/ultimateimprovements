package com.ultimateimprovements.command.subcommands;

import com.ultimateimprovements.command.CommandErrors;
import com.ultimateimprovements.command.SubCommand;
import com.ultimateimprovements.config.MessagesManager;
import com.ultimateimprovements.core.Main;
import com.ultimateimprovements.core.Permissions;
import com.ultimateimprovements.mechanics.environment.radiation.RadiationApi;
import com.ultimateimprovements.mechanics.environment.radiation.RadiationLimits;
import com.ultimateimprovements.mechanics.environment.radiation.RadiationManager;
import com.ultimateimprovements.util.MessageUtil;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * {@code /ui radiation} — unified radiation administration command.
 *
 * <pre>
 *   /ui radiation show <on|off> <player|all>  — admin radiation overlay
 *   /ui radiation add <amount> <player|all>   — add radiation
 *   /ui radiation set <amount> <player|all>   — override radiation
 *   /ui radiation remove <amount> <player|all>— remove radiation
 *   /ui radiation reset <player|all>          — reset radiation to zero
 *   /ui radiation check <player|all>          — inspect radiation
 * </pre>
 *
 * <p>Permissions (registered in {@code Permissions}, not plugin.yml; all OP by
 * default):</p>
 * <ul>
 *   <li>{@code ui.command.radiation} — umbrella for the whole tree;</li>
 *   <li>{@code ui.command.radiation.show} — show/overlay toggle;</li>
 *   <li>{@code ui.command.radiation.add} — add radiation;</li>
 *   <li>{@code ui.command.radiation.set} — set radiation;</li>
 *   <li>{@code ui.command.radiation.remove} — remove radiation;</li>
 *   <li>{@code ui.command.radiation.reset} — reset radiation;</li>
 *   <li>{@code ui.command.radiation.check} — inspect radiation.</li>
 * </ul>
 *
 * <p>Parameter limits and every reply live in {@code UI-Shared.toml}:
 * {@code [radiation.command]} and {@code [messages.radiation]}.</p>
 */
public final class RadiationSubcommand implements SubCommand {

    private static final List<String> SUBCOMMANDS =
            List.of("show", "add", "set", "remove", "reset", "check");

    /** 031 — add/set/remove target would exceed the configured hard radiation limit. */
    public static final int ERR_TARGET_OUT_OF_RANGE = 31;

    private static final String DEFAULT_USAGE =
            "<dark_red>❌ <red>Usage:\n"
            + "<white>/ui radiation show <on|off> <player|all>\n"
            + "/ui radiation add <amount> <player|all>\n"
            + "/ui radiation set <amount> <player|all>\n"
            + "/ui radiation remove <amount> <player|all>\n"
            + "/ui radiation reset <player|all>\n"
            + "/ui radiation check <player|all>";

    @Override
    public String getName() {
        return "radiation";
    }

    @Override
    public boolean execute(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sendUsage(sender);
            return true;
        }

        String sub = args[1].toLowerCase(Locale.ROOT);
        return switch (sub) {
            case "show" -> handleShow(sender, args);
            case "add" -> handleAmount(sender, args, AmountAction.ADD);
            case "set" -> handleAmount(sender, args, AmountAction.SET);
            case "remove" -> handleAmount(sender, args, AmountAction.REMOVE);
            case "reset" -> handleReset(sender, args);
            case "check" -> handleCheck(sender, args);
            default -> {
                send(sender, "unknown_sub",
                        "<dark_red>❌ <red>Unknown radiation subcommand: <white>%sub%",
                        "%sub%", args[1]);
                sendUsage(sender);
                yield true;
            }
        };
    }

    @Override
    public List<String> tabComplete(CommandSender sender, String[] args) {
        if (args.length == 2) {
            return SUBCOMMANDS;
        }
        String sub = args[1].toLowerCase(Locale.ROOT);
        if (args.length == 3) {
            return switch (sub) {
                case "show" -> List.of("on", "off");
                case "add", "set", "remove" -> List.of("");
                case "reset", "check" -> targetSuggestions();
                default -> List.of("");
            };
        }
        if (args.length == 4) {
            return switch (sub) {
                case "show", "add", "set", "remove" -> targetSuggestions();
                default -> List.of("");
            };
        }
        return List.of("");
    }

    // =========================
    // SUBCOMMANDS
    // =========================

    private boolean handleShow(CommandSender sender, String[] args) {
        if (!hasPermission(sender, Permissions.CMD_RADIATION_SHOW)) {
            CommandErrors.noPermission(sender, Permissions.CMD_RADIATION_SHOW);
            return true;
        }
        if (args.length < 4) {
            send(sender, "show_usage",
                    "<dark_red>❌ <red>Usage: <white>/ui radiation show <on|off> <player|all>");
            return true;
        }

        Boolean enabled = parseOnOff(args[2]);
        if (enabled == null) {
            send(sender, "invalid_toggle",
                    "<dark_red>❌ <red>Expected <white>on</white> or <white>off</white>, got: <white>%value%",
                    "%value%", args[2]);
            return true;
        }

        boolean all = isAll(args[3]);
        List<Player> targets = resolveTargets(sender, args[3], all);
        if (targets == null) {
            return true;
        }

        for (Player target : targets) {
            RadiationManager.setRadView(target, enabled);
        }

        if (all) {
            String key = enabled ? "show_enabled_all" : "show_disabled_all";
            String def = enabled
                    ? "<green>☢</green> <white>Admin radiation view enabled for <yellow>%count%</yellow> player(s).</white>"
                    : "<red>☢</red> <white>Admin radiation view disabled for <yellow>%count%</yellow> player(s).</white>";
            send(sender, key, def, "%count%", String.valueOf(targets.size()));
        } else {
            Player target = targets.get(0);
            String key = enabled ? "show_enabled" : "show_disabled";
            String def = enabled
                    ? "<green>☢</green> <white>Admin radiation view enabled for <yellow>%player%</yellow>.</white>"
                    : "<red>☢</red> <white>Admin radiation view disabled for <yellow>%player%</yellow>.</white>";
            send(sender, key, def, "%player%", target.getName());
        }
        return true;
    }

    private boolean handleAmount(CommandSender sender, String[] args, AmountAction action) {
        String permission = switch (action) {
            case ADD -> Permissions.CMD_RADIATION_ADD;
            case SET -> Permissions.CMD_RADIATION_SET;
            case REMOVE -> Permissions.CMD_RADIATION_REMOVE;
        };
        if (!hasPermission(sender, permission)) {
            CommandErrors.noPermission(sender, permission);
            return true;
        }
        if (args.length < 4) {
            send(sender, action.usageKey, action.usageDefault);
            return true;
        }

        Double amount = parseAmount(sender, args[2]);
        if (amount == null) {
            return true;
        }

        boolean all = isAll(args[3]);
        List<Player> targets = resolveTargets(sender, args[3], all);
        if (targets == null) {
            return true;
        }

        double hardLimit = RadiationManager.getHardLimit();
        // Validate every target before mutating anyone so `all` is atomic: if
        // any target would exceed the hard limit, the whole command is refused.
        for (Player target : targets) {
            double next = targetValue(action, RadiationApi.get(target), amount);
            if (RadiationLimits.exceedsHardLimit(next, hardLimit)) {
                sendTargetOutOfRange(sender, target, next, hardLimit);
                return true;
            }
        }
        for (Player target : targets) {
            double current = RadiationApi.get(target);
            RadiationApi.set(target, targetValue(action, current, amount));
        }

        String formattedAmount = formatValue(amount);
        if (all) {
            send(sender, action.successAllKey, action.successAllDefault,
                    "%amount%", formattedAmount,
                    "%count%", String.valueOf(targets.size()));
        } else {
            Player target = targets.get(0);
            double value = RadiationApi.get(target);
            send(sender, action.successKey, action.successDefault,
                    "%player%", target.getName(),
                    "%amount%", formattedAmount,
                    "%value%", formatValue(value),
                    "%roentgen%", formatRoentgen(value));
        }
        return true;
    }

    private boolean handleReset(CommandSender sender, String[] args) {
        if (!hasPermission(sender, Permissions.CMD_RADIATION_RESET)) {
            CommandErrors.noPermission(sender, Permissions.CMD_RADIATION_RESET);
            return true;
        }
        if (args.length < 3) {
            send(sender, "reset_usage",
                    "<dark_red>❌ <red>Usage: <white>/ui radiation reset <player|all>");
            return true;
        }

        boolean all = isAll(args[2]);
        List<Player> targets = resolveTargets(sender, args[2], all);
        if (targets == null) {
            return true;
        }

        for (Player target : targets) {
            RadiationApi.reset(target);
        }

        if (all) {
            send(sender, "reset_success_all",
                    "<green>✔</green> <white>Radiation reset to <yellow>0</yellow> for <yellow>%count%</yellow> player(s).",
                    "%count%", String.valueOf(targets.size()));
        } else {
            send(sender, "reset_success",
                    "<green>✔</green> <white>Radiation of <yellow>%player%</yellow> was reset to <yellow>0</yellow>.",
                    "%player%", targets.get(0).getName());
        }
        return true;
    }

    private boolean handleCheck(CommandSender sender, String[] args) {
        if (!hasPermission(sender, Permissions.CMD_RADIATION_CHECK)) {
            CommandErrors.noPermission(sender, Permissions.CMD_RADIATION_CHECK);
            return true;
        }
        if (args.length < 3) {
            send(sender, "check_usage",
                    "<dark_red>❌ <red>Usage: <white>/ui radiation check <player|all>");
            return true;
        }

        boolean all = isAll(args[2]);
        List<Player> targets = resolveTargets(sender, args[2], all);
        if (targets == null) {
            return true;
        }

        if (all) {
            send(sender, "check_all_header",
                    "<gold>☢</gold> <white>Radiation of <yellow>%count%</yellow> online player(s):</white>",
                    "%count%", String.valueOf(targets.size()));
            for (Player target : targets) {
                double value = RadiationApi.get(target);
                send(sender, "check_line",
                        "<gray> - <yellow>%player%</yellow>: <white>%value%</white> <gray>(%roentgen% R/h)</gray>",
                        "%player%", target.getName(),
                        "%value%", formatValue(value),
                        "%roentgen%", formatRoentgen(value));
            }
        } else {
            Player target = targets.get(0);
            double value = RadiationApi.get(target);
            send(sender, "check",
                    "<green>☢</green> <yellow>%player%</yellow>: <white>%value%</white> <gray>(%roentgen% R/h)</gray>",
                    "%player%", target.getName(),
                    "%value%", formatValue(value),
                    "%roentgen%", formatRoentgen(value));
        }
        return true;
    }

    // =========================
    // HELPERS
    // =========================

    private enum AmountAction {
        ADD("add_usage",
                "<dark_red>❌ <red>Usage: <white>/ui radiation add <amount> <player|all>",
                "add_success",
                "<green>✔</green> <white>Added <yellow>%amount%</yellow> radiation to <yellow>%player%</yellow> "
                        + "<gray>(now <white>%value%</white>, <white>%roentgen%</white> R/h)</gray>",
                "add_success_all",
                "<green>✔</green> <white>Added <yellow>%amount%</yellow> radiation to <yellow>%count%</yellow> player(s)."),
        SET("set_usage",
                "<dark_red>❌ <red>Usage: <white>/ui radiation set <amount> <player|all>",
                "set_success",
                "<green>✔</green> <white>Radiation of <yellow>%player%</yellow> was set to <yellow>%value%</yellow> "
                        + "<gray>(<white>%roentgen%</white> R/h)</gray>",
                "set_success_all",
                "<green>✔</green> <white>Radiation was set to <yellow>%amount%</yellow> for <yellow>%count%</yellow> player(s)."),
        REMOVE("remove_usage",
                "<dark_red>❌ <red>Usage: <white>/ui radiation remove <amount> <player|all>",
                "remove_success",
                "<green>✔</green> <white>Removed <yellow>%amount%</yellow> radiation from <yellow>%player%</yellow> "
                        + "<gray>(now <white>%value%</white>, <white>%roentgen%</white> R/h)</gray>",
                "remove_success_all",
                "<green>✔</green> <white>Removed <yellow>%amount%</yellow> radiation from <yellow>%count%</yellow> player(s).");

        final String usageKey;
        final String usageDefault;
        final String successKey;
        final String successDefault;
        final String successAllKey;
        final String successAllDefault;

        AmountAction(String usageKey, String usageDefault,
                     String successKey, String successDefault,
                     String successAllKey, String successAllDefault) {
            this.usageKey = usageKey;
            this.usageDefault = usageDefault;
            this.successKey = successKey;
            this.successDefault = successDefault;
            this.successAllKey = successAllKey;
            this.successAllDefault = successAllDefault;
        }
    }

    private static double targetValue(AmountAction action, double current, double amount) {
        return switch (action) {
            case ADD -> current + amount;
            case SET -> amount;
            case REMOVE -> Math.max(0.0, current - amount);
        };
    }

    private static void sendTargetOutOfRange(CommandSender sender, Player target,
                                             double value, double max) {
        String message = MessagesManager.getString("radiation.target_out_of_range",
                "<red>Target radiation value <white>%value%</white> for <yellow>%player%</yellow> "
                        + "is out of range (max <white>%max%</white>)!</red>");
        message = message
                .replace("%value%", formatValue(value))
                .replace("%player%", target.getName())
                .replace("%max%", formatValue(max));
        CommandErrors.custom(sender, ERR_TARGET_OUT_OF_RANGE, message);
    }

    private static boolean hasPermission(CommandSender sender, String node) {
        return sender.hasPermission(node) || sender.hasPermission(Permissions.CMD_RADIATION);
    }

    private static boolean isAll(String raw) {
        return raw != null && raw.equalsIgnoreCase("all");
    }

    /**
     * Resolves a {@code <player|all>} argument. Sends the matching error and
     * returns {@code null} when the target cannot be resolved.
     */
    private static List<Player> resolveTargets(CommandSender sender, String raw, boolean all) {
        if (all) {
            List<Player> online = new ArrayList<>(Bukkit.getOnlinePlayers());
            if (online.isEmpty()) {
                send(sender, "no_players_online",
                        "<dark_red>❌ <red>There are no online players.");
                return null;
            }
            return online;
        }
        Player target = Bukkit.getPlayerExact(raw);
        if (target == null) {
            send(sender, "player_not_found",
                    "<dark_red>❌ <red>Player <yellow>%player%<red> is offline or does not exist!",
                    "%player%", raw);
            return null;
        }
        return List.of(target);
    }

    private static Boolean parseOnOff(String raw) {
        if (raw == null) return null;
        return switch (raw.toLowerCase(Locale.ROOT)) {
            case "on", "true" -> Boolean.TRUE;
            case "off", "false" -> Boolean.FALSE;
            default -> null;
        };
    }

    /** Parses and validates a radiation amount against {@code [radiation.command]}. */
    private static Double parseAmount(CommandSender sender, String raw) {
        FileConfiguration cfg = Main.getInstance().getConfig();
        double min = cfg.getDouble("radiation.command.min_amount", 0.0);
        double max = cfg.getDouble("radiation.command.max_amount", -1.0);

        double value;
        try {
            value = Double.parseDouble(raw);
        } catch (NumberFormatException e) {
            send(sender, "invalid_number",
                    "<dark_red>❌ <red>Incorrect value: <white>%value%",
                    "%value%", raw);
            return null;
        }
        if (!Double.isFinite(value) || value < min || (max >= 0.0 && value > max)) {
            String def = max >= 0.0
                    ? "<dark_red>❌ <red>Radiation amount must be between <white>%min%</white> and <white>%max%</white>!"
                    : "<dark_red>❌ <red>Radiation amount must be at least <white>%min%</white>!";
            send(sender, "amount_out_of_range", def,
                    "%min%", formatValue(min),
                    "%max%", formatValue(max),
                    "%value%", raw);
            return null;
        }
        return value;
    }

    private static int displayDecimals() {
        int decimals = Main.getInstance().getConfig().getInt("radiation.command.display_decimals", 2);
        return Math.max(0, Math.min(6, decimals));
    }

    private static String formatValue(double value) {
        return String.format(Locale.US, "%." + displayDecimals() + "f", value);
    }

    private static String formatRoentgen(double value) {
        double unitsPerRoentgen = Main.getInstance().getConfig()
                .getDouble("radiation.command.units_per_roentgen", 100.0);
        if (!Double.isFinite(unitsPerRoentgen) || unitsPerRoentgen <= 0.0) {
            unitsPerRoentgen = 100.0;
        }
        int decimals = Math.max(2, displayDecimals());
        return String.format(Locale.US, "%." + decimals + "f", value / unitsPerRoentgen);
    }

    private static List<String> targetSuggestions() {
        List<String> names = new ArrayList<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            names.add(player.getName());
        }
        names.add("all");
        return names;
    }

    private static void sendUsage(CommandSender sender) {
        send(sender, "usage", DEFAULT_USAGE);
    }

    private static void send(CommandSender sender, String key, String def, String... replacements) {
        String message = MessagesManager.getString("radiation." + key, def);
        for (int i = 0; i + 1 < replacements.length; i += 2) {
            message = message.replace(replacements[i], replacements[i + 1]);
        }
        sender.sendMessage(MessageUtil.parse(message));
    }
}
