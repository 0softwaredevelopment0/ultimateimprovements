package com.ultimateimprovements.punish;

import com.ultimateimprovements.core.Main;
import com.ultimateimprovements.util.ConsoleLogger;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.filter.AbstractFilter;
import org.apache.logging.log4j.message.Message;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Log4J filter — keeps blocked players' commands out of the server log.
 * <p>
 * Paper logs every player command before {@code PlayerCommandPreprocessEvent}
 * fires: {@code <player> issued server command: /<command>}. {@link BlockEnforcer}
 * cancels those commands, but a blocked player can keep sending them and flood
 * the console with lines that were never executed (exactly like the
 * unauthenticated player filter in UI-Auth). This filter denies the line while
 * the sender is currently under an active BLOCK punishment.
 * <p>
 * Controlled by {@code punish.block.hide_command_logs} in {@code UI-Punish.toml}
 * (default: on). The flag is re-read on every event, so {@code /ui reload}
 * applies instantly.
 */
public final class BlockedCommandLogFilter extends AbstractFilter {

    /** Config key in UI-Punish.toml. */
    public static final String CONFIG_KEY = "punish.block.hide_command_logs";

    private static final Pattern COMMAND_LOG = Pattern.compile(
            "issued server command: (/.*)$");

    private static BlockedCommandLogFilter registered;

    private BlockedCommandLogFilter() {
    }

    /** True when the feature is enabled in the config (default: on). */
    static boolean isEnabled() {
        Main main = Main.getInstance();
        return main == null || main.getConfig().getBoolean(CONFIG_KEY, true);
    }

    /** Extracted player name and command text from a vanilla command log line. */
    private record CommandLogLine(String playerName, String command) {
    }

    private static CommandLogLine parseCommandLog(String line) {
        if (line == null) return null;
        int marker = line.indexOf(" issued server command: /");
        if (marker <= 0) return null;
        Matcher matcher = COMMAND_LOG.matcher(line);
        if (!matcher.find()) return null;
        String command = matcher.group(1).strip();
        return new CommandLogLine(line.substring(0, marker), command);
    }

    /**
     * Extracts the player name from a vanilla command log line, or {@code null}
     * when the line is not a player command log.
     */
    static String playerNameFromCommandLog(String line) {
        CommandLogLine parsed = parseCommandLog(line);
        return parsed == null ? null : parsed.playerName();
    }

    /**
     * Extracts the command text (with leading {@code /}) from a vanilla command
     * log line, or {@code null} when the line is not a player command log.
     */
    static String commandFromCommandLog(String line) {
        CommandLogLine parsed = parseCommandLog(line);
        return parsed == null ? null : parsed.command();
    }

    /** True when the command log line should be kept out of the server log. */
    static boolean shouldHide(String logLine, boolean blocked) {
        if (!blocked) return false;
        return parseCommandLog(logLine) != null;
    }

    @Override
    public Result filter(LogEvent event) {
        if (event == null || !isEnabled()) return Result.NEUTRAL;

        Message msg = event.getMessage();
        if (msg == null) return Result.NEUTRAL;

        CommandLogLine parsed = parseCommandLog(msg.getFormattedMessage());
        if (parsed == null) return Result.NEUTRAL;

        Player player = Bukkit.getPlayerExact(parsed.playerName());
        if (player == null || !BlockEnforcer.isBlocked(player)) return Result.NEUTRAL;

        return Result.DENY;
    }

    /**
     * Registers the filter in Log4J's root logger. Idempotent: a second call
     * (for example after {@code /ui reload}) keeps the existing instance.
     */
    public static void register() {
        if (registered != null) return;

        LoggerContext ctx = LoggerContext.getContext(false);
        if (ctx == null || ctx.getConfiguration() == null) return;

        registered = new BlockedCommandLogFilter();
        ctx.getConfiguration().getRootLogger().addFilter(registered);
        ctx.updateLoggers();

        ConsoleLogger.info("[Punish] BlockedCommandLogFilter registered — blocked command logs hidden");
    }

    /** Removes the filter from Log4J's root logger. */
    public static void unregister() {
        if (registered == null) return;

        LoggerContext ctx = LoggerContext.getContext(false);
        if (ctx != null && ctx.getConfiguration() != null) {
            ctx.getConfiguration().getRootLogger().removeFilter(registered);
            ctx.updateLoggers();
        }
        registered = null;
    }
}
