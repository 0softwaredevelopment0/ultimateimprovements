package com.ultimateimprovements.command.subcommands;

import com.ultimateimprovements.command.CommandErrors;
import com.ultimateimprovements.command.SubCommand;
import com.ultimateimprovements.core.Permissions;
import com.ultimateimprovements.core.SubCommandInfo;
import com.ultimateimprovements.util.MessageUtil;
import com.ultimateimprovements.util.SoundUtil;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * {@code /ui msg <player> <text>} and {@code /ui msg reply <text>} — private
 * messages with a custom MiniMessage format:
 *
 * <ul>
 *   <li>Sender sees: {@code [You » <target>] <message>}</li>
 *   <li>Receiver sees: {@code [<sender> » You] <message>}</li>
 * </ul>
 *
 * Vanilla {@code /msg}, {@code /tell}, {@code /w}, {@code /reply} and
 * {@code /r} stay available (not overridden) and print a deprecation notice
 * via {@link com.ultimateimprovements.listener.MsgCommandWatcher}.
 */
@SubCommandInfo(name = "msg")
public final class MsgSubcommand implements SubCommand {

    private static final MiniMessage MM = MiniMessage.miniMessage();

    /** Tracks the last message partner per player so {@code reply} keeps working. */
    private static final Map<UUID, UUID> LAST_MESSAGED = new ConcurrentHashMap<>();

    /** Drops the player's reply-target entry (call on quit to avoid a slow leak). */
    public static void cleanup(UUID uuid) {
        LAST_MESSAGED.remove(uuid);
    }

    @Override
    public String getName() {
        return "msg";
    }

    @Override
    public boolean execute(CommandSender sender, String[] args) {
        if (!sender.hasPermission(Permissions.CMD_MSG)) {
            CommandErrors.noPermission(sender, Permissions.CMD_MSG);
            return true;
        }
        if (!(sender instanceof Player player)) {
            CommandErrors.playerOnly(sender);
            return true;
        }

        if (args.length >= 2 && args[1].equalsIgnoreCase("reply")) {
            return executeReply(player, args);
        }

        if (args.length < 3) {
            player.sendMessage(MessageUtil.parse(
                    "<red>Usage: </red><white>/ui msg <player> <message></white>"));
            return true;
        }

        Player target = findPlayer(args[1]);
        if (target == null) {
            player.sendMessage(MessageUtil.parse(
                    "<red>Player not found: </red><white>" + args[1] + "</white>"));
            return true;
        }
        if (target.equals(player)) {
            player.sendMessage(MessageUtil.parse(
                    "<red>You can't send a private message to yourself!</red>"));
            return true;
        }

        sendMessage(player, target, join(args, 2));
        return true;
    }

    private boolean executeReply(Player player, String[] args) {
        UUID targetId = LAST_MESSAGED.get(player.getUniqueId());
        if (targetId == null) {
            player.sendMessage(MessageUtil.parse("<red>You have no one to reply to.</red>"));
            return true;
        }
        Player target = Bukkit.getPlayer(targetId);
        if (target == null || !target.isOnline()) {
            player.sendMessage(MessageUtil.parse("<red>That player is offline.</red>"));
            return true;
        }
        if (args.length < 3) {
            player.sendMessage(MessageUtil.parse(
                    "<red>Usage: </red><white>/ui msg reply <message></white>"));
            return true;
        }
        sendMessage(player, target, join(args, 2));
        return true;
    }

    private void sendMessage(Player sender, Player target, String message) {
        String escaped = escape(message);

        // Sender: [You » target] ; Receiver: [sender » You]
        String senderView = "<white>[<gray>You <yellow>» <gray>" + target.getName() + "<white>] <reset>" + escaped;
        String targetView = "<white>[<gray>" + sender.getName() + " <yellow>» <gray>You<white>] <reset>" + escaped;

        sender.sendMessage(MM.deserialize(senderView));
        target.sendMessage(MM.deserialize(targetView));

        // Ping sound so the recipient notices the incoming message
        SoundUtil.playSound(target, Sound.BLOCK_NOTE_BLOCK_PLING, 1.0f, 1.5f);

        // Remember the partner for reply in both directions
        LAST_MESSAGED.put(sender.getUniqueId(), target.getUniqueId());
        LAST_MESSAGED.put(target.getUniqueId(), sender.getUniqueId());
    }

    /**
     * Makes the player's message safe for MiniMessage:
     * escapes tags and strips legacy {@code §}-codes (MiniMessage throws on them).
     */
    private String escape(String message) {
        if (message == null) return "";
        return message.replace("<", "\\<")
                .replace(">", "\\>")
                .replaceAll("\u00A7[0-9a-fk-orx]", "")
                .replace("\u00A7", "");
    }

    private Player findPlayer(String name) {
        Player exact = Bukkit.getPlayerExact(name);
        if (exact != null) return exact;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getName().equalsIgnoreCase(name)) return p;
        }
        return null;
    }

    private String join(String[] args, int from) {
        return String.join(" ", Arrays.copyOfRange(args, from, args.length));
    }

    @Override
    public List<String> tabComplete(CommandSender sender, String[] args) {
        if (args.length == 2) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            List<String> result = new ArrayList<>();
            if ("reply".startsWith(prefix)) {
                result.add("reply");
            }
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (p.getName().toLowerCase(Locale.ROOT).startsWith(prefix)) {
                    result.add(p.getName());
                }
            }
            return result;
        }
        return Collections.emptyList();
    }
}
