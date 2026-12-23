package com.ultimateimprovements.command.subcommands;

import com.ultimateimprovements.command.CommandErrors;
import com.ultimateimprovements.command.SubCommand;
import com.ultimateimprovements.core.Main;
import com.ultimateimprovements.util.MessageUtil;
import com.ultimateimprovements.util.PlayerDataIO;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * /ui invsee &lt;player&gt; — unified inventory viewer/editor.
 *
 * <p>Online players open the live {@link InvseeCommand} GUI (Bukkit API). Offline
 * players open a snapshot GUI backed by their {@code <uuid>.dat} file
 * ({@link OfflineInvEditor}); with {@code ui.command.inv.edit} changes are written
 * back and the file is backed up to {@code <uuid>-backup.dat}.</p>
 *
 * <p>{@link EnderseeSubcommand} reuses this class for the ender chest.</p>
 */
public class InvseeSubcommand implements SubCommand {

    private final String name;
    private final String permission;
    private final boolean ender;

    public InvseeSubcommand() {
        this("invsee", "ui.command.invsee", false);
    }

    protected InvseeSubcommand(String name, String permission, boolean ender) {
        this.name = name;
        this.permission = permission;
        this.ender = ender;
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public boolean execute(CommandSender sender, String[] args) {
        if (!sender.hasPermission(permission)) {
            CommandErrors.noPermission(sender, permission);
            return true;
        }
        String configKey = ender ? "endersee.enabled" : "invsee.enabled";
        Main main = Main.getInstance();
        if (main != null && !main.getConfig().getBoolean(configKey, true)) {
            CommandErrors.moduleDisabled(sender, configKey);
            return true;
        }
        if (args.length < 2) {
            sender.sendMessage(MessageUtil.parse("<red>❌ Usage: </red><white>/ui " + name + " <player></white>"));
            return true;
        }

        Player viewer = sender instanceof Player p ? p : null;

        // ── Online: the GUI for players, a text dump for console/RCON ──
        @SuppressWarnings("deprecation")
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target != null && target.isOnline()) {
            if (viewer != null) {
                if (ender) {
                    InvseeCommand.openEnder(viewer, target);
                } else {
                    InvseeCommand.openInvsee(viewer, target);
                }
            } else if (ender) {
                InvseeCommand.printEnderChest(sender, target);
            } else {
                InvseeCommand.printInventory(sender, target);
            }
            return true;
        }

        // ── Offline: edit the .dat file (GUI) or print the snapshot ──
        // Resolve via caches + playerdata scan; getOfflinePlayer(name) would
        // fabricate a fake offline UUID for names missing from the cache, which
        // can never match a real <uuid>.dat file.
        UUID uuid = PlayerDataIO.resolveUuidByName(args[1]);
        if (uuid == null || !OfflineInvEditor.hasDataFile(uuid)) {
            sender.sendMessage(MessageUtil.parse(
                    "<red>❌ No data file found for player</red> <yellow>" + args[1] + "</yellow><red>.</red>"));
            return true;
        }

        @SuppressWarnings("deprecation")
        OfflinePlayer offline = Bukkit.getOfflinePlayerIfCached(args[1]);
        String targetName = (offline != null && offline.getName() != null) ? offline.getName() : args[1];
        if (viewer != null) {
            OfflineInvEditor.open(viewer, uuid, targetName, ender);
        } else {
            OfflineInvEditor.print(sender, uuid, targetName, ender);
        }
        return true;
    }

    @Override
    public List<String> tabComplete(CommandSender sender, String[] args) {
        if (args.length == 2) {
            List<String> result = new ArrayList<>();
            String partial = args[1].toLowerCase();
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (p.getName().toLowerCase().startsWith(partial)) {
                    result.add(p.getName());
                }
            }
            return result;
        }
        return Collections.emptyList();
    }
}
