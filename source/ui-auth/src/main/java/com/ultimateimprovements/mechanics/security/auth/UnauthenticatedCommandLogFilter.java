package com.ultimateimprovements.mechanics.security.auth;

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
 * Log4J filter — keeps blocked commands of unauthenticated players out of the
 * server log.
 * <p>
 * Paper logs every player command before {@code PlayerCommandPreprocessEvent}
 * fires: {@code <player> issued server command: /<command>}. UI-Auth cancels
 * those commands, but an unauthenticated player can keep sending them and flood
 * the console with lines that were never executed. This filter denies the line
 * while the sender is still pending authentication, except for commands on the
 * pre-login allow-list ({@link AuthCommandAllowlist}: {@code /ui auth},
 * {@code /ui auth login …}), which are legitimate and stay in the log.
 * <p>
 * Controlled by {@code auth.hide_unauthenticated_command_logs} in
 * {@code UI-Auth.toml} (default: on). The flag is re-read on every event, so
 * {@code /ui reload} applies instantly.
 */
public final class UnauthenticatedCommandLogFilter extends AbstractFilter {

    /** Config key in UI-Auth.toml. */
    public static final String CONFIG_KEY = "auth.hide_unauthenticated_command_logs";

    private static final Pattern COMMAND_LOG = Pattern.compile(
            "issued server command: (/.*)$");

    private static UnauthenticatedCommandLogFilter registered;

    private UnauthenticatedCommandLogFilter() {
    }

    /** True when the feature is enabled in the config (default: on). */
    static boolean isEnabled() {
        return AuthConfig.isHideUnauthenticatedCommandLogsEnabled();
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
    static boolean shouldHide(String logLine, boolean pendingAuth) {
        if (!pendingAuth) return false;
        CommandLogLine parsed = parseCommandLog(logLine);
        if (parsed == null) return false;
        return !AuthCommandAllowlist.isAllowed(parsed.command());
    }

    @Override
    public Result filter(LogEvent event) {
        if (event == null || !isEnabled()) return Result.NEUTRAL;

        Message msg = event.getMessage();
        if (msg == null) return Result.NEUTRAL;

        String logLine = msg.getFormattedMessage();
        CommandLogLine parsed = parseCommandLog(logLine);
        if (parsed == null) return Result.NEUTRAL;
        if (AuthCommandAllowlist.isAllowed(parsed.command())) return Result.NEUTRAL;

        AuthPlayerState state = AuthPlayerState.getInstance();
        if (state == null) return Result.NEUTRAL;

        Player player = Bukkit.getPlayerExact(parsed.playerName());
        if (player == null || !state.needsAuth(player)) return Result.NEUTRAL;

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

        registered = new UnauthenticatedCommandLogFilter();
        ctx.getConfiguration().getRootLogger().addFilter(registered);
        ctx.updateLoggers();

        ConsoleLogger.info("[Auth] UnauthenticatedCommandLogFilter registered — unauthenticated command logs hidden");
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
