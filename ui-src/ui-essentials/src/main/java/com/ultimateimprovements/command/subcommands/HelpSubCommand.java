package com.ultimateimprovements.command.subcommands;

import com.ultimateimprovements.command.SubCommand;
import com.ultimateimprovements.command.SubCommandRegistry;
import com.ultimateimprovements.util.MessageUtil;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;

/**
 * /ui help — paginated list of ALL plugin commands with a per-command detail view.
 * <p>
 * Two levels:
 * <ul>
 *   <li><b>/ui help [page]</b> — pages of {@code /ui <cmd> — <short usage>} rows.
 *       The command name is clickable (LEFT CLICK) → opens
 *       {@code /ui help <cmd>} — the detail view.</li>
 *   <li><b>/ui help &lt;cmd&gt; [sub]</b> — detailed card: description, full usage
 *       lines (one per subcommand / flag variant), permission node. Every usage
 *       line is clickable → puts the command into the chat input.</li>
 * </ul>
 * Non-registered names fall back to the detail view too (graceful "unknown").
 */
public class HelpSubCommand implements SubCommand {

    /** How many command rows fit on one list page. */
    private static final int PER_PAGE = 8;

    // =========================================================================
    // COMMAND DATABASE: canonical name → {short usage, description, detailed
    // usage lines, subcommands with their own usage/description}
    // =========================================================================

    /** One usage line: the args part after "/ui <name> " (may be empty). */
    record Usage(String args, String note) {
        String full(String cmd) {
            return args == null || args.isEmpty() ? "/ui " + cmd : "/ui " + cmd + " " + args;
        }
    }

    /** A subcommand row shown on the detail screen (clickable). */
    record Sub(String name, String args, String desc) {}

    static final class Cmd {
        final String desc;
        final List<Usage> usages = new ArrayList<>();
        final List<Sub> subs = new ArrayList<>();
        final List<String> permissions = new ArrayList<>();
        Cmd(String desc) { this.desc = desc; }
        Cmd u(String args, String note) { usages.add(new Usage(args, note)); return this; }
        Cmd sub(String name, String args, String desc) { subs.add(new Sub(name, args, desc)); return this; }
        Cmd perm(String... nodes) { permissions.addAll(Arrays.asList(nodes)); return this; }
    }

    private static final Map<String, Cmd> COMMANDS = new LinkedHashMap<>();

    private static Cmd cmd(String name, String desc) {
        Cmd c = new Cmd(desc);
        COMMANDS.put(name, c);
        return c;
    }

    static {
        // ── Core ──
        cmd("help", "List of all plugin commands (this screen)")
                .u("[page]", "open a specific page")
                .u("<command>", "detailed help for a command")
                .u("<command> <subcommand>", "detailed help for a subcommand");
        cmd("reload", "Reload the plugin configuration")
                .u("", "reload the per-addon TOML configs, messages and modules");
        cmd("config", "Config management (backup & regenerate / reset)")
                .u("regen UI-<Addon>.toml", "back up the live config as configs/UI-<Addon>-broken-<N>.toml and regenerate it from the bundled template (confirmed; gated by ui.command.configregen + config.commands.enabled)")
                .u("reset <addon|all>", "reset config(s) to the bundled defaults — backed up first (confirmed; gated by ui.command.configreset + config.commands.enabled)")
                .u("confirm | cancel", "confirm or cancel a pending action");
        cmd("uninstall", "Remove every UI plugin JAR from the server")
                .u("", "deletes plugins/UI-*.jar and staged update JARs (restart required; disabled by default — error 018; whitelist/blacklist in UI-Other.toml; requires sudo mode)")
                .perm("ui.command.uninstall");
        cmd("modules", "Manage modules")
                .u("list", "show all modules and their state")
                .u("enable <module>", "enable a module")
                .u("disable <module>", "disable a module");
        cmd("auth", "Auth management")
                .u("2fa [setup|disable]", "GitHub 2FA status and setup")
                .u("logout", "confirm in a dialog, then the session is reset and you are kicked")
                .u("changepassword", "change your password in a dialog (old + new)")
                .u("forcelogin <player>", "log the player in server-side")
                .u("forceloginrequest <on|off>", "mute/unmute force-login request alerts (ui.alerts holders)")
                .u("resetauth <player>", "delete the player's registration")
                .u("delsession <player>", "reset the player's stored session")
                .u("chgpass [player] [new]", "password reset: dialog for players, arguments for the console");
        cmd("changedimmension", "Teleport between dimensions (menu)")
                .u("", "opens the dimension picker menu")
                .u("<world> [player]", "text form; console must name the player")
                .perm("ui.command.changedimmension");
        cmd("dont_run_this_command", "Get the impossible achievement (don't run it!)")
                .u("", "seriously, don't");
        cmd("advancement", "Timed advancement challenges")
                .u("start <woodcutter|teleport>", "start a challenge")
                .u("stop", "stop the active challenge");
        cmd("cmdblock", "Command-block control tool")
                .u("list [page]", "active blocks (#, world, coordinates — click the coordinates to run /tp)")
                .u("breaker <on|off|on-temp|off-temp> [-t <time>]", "block command blocks now/after a delay, or for a duration")
                .u("breaker status", "current state and pending breaker action")
                .u("delete <#number|all> [-t <time>] [-w <world,...>] [-confirm]", "break the selected command block(s), now or later")
                .u("status", "active count, breaker state and pending deletions")
                .perm("ui.command.cmdblock.list", "ui.command.cmdblock.status",
                        "ui.command.cmdblock.breaker", "ui.command.cmdblock.delete.one",
                        "ui.command.cmdblock.delete.all");

        // ── Essentials: homes / teleport ──
        cmd("home", "Home management")
                .u("", "teleport to your home")
                .u("sethome", "set your home point")
                .u("delhome", "delete your home point")
                .u("listhomes", "list your homes")
                .u("list [player]", "list your homes, or another player's homes (permission)")
                .u("delete <name>", "delete one of your homes")
                .u("delete <player> <name> [confirm]", "delete another player's home (permission + confirmation)")
                .u("teleport <player> [name]", "console: teleport a player to their home")
                .u("set <player> [name]", "console: save a home at that player's location")
                .sub("sethome", "", "set your home point")
                .sub("delhome", "", "delete your home point")
                .sub("listhomes", "", "list your homes")
                .sub("list", "[player]", "list your homes or another player's homes")
                .sub("delete", "<name>|<player> <name>", "delete your home, or another player's home with confirmation")
                .sub("teleport", "[player] [name]", "teleport yourself, or a named player from console")
                .sub("set", "[player] [name]", "save your home, or a named player's location from console");
        cmd("sethome", "Set your home point").u("", "one home per player");
        cmd("delhome", "Delete your home point").u("", "");
        cmd("listhomes", "List your homes").u("", "");
        cmd("warp", "Named shared warp points (MiniMessage names)")
                .u("create \"<name>\"", "create/update your warp at your position")
                .u("create \"<name>\" <world> <x> <y> <z> [confirm]", "console: create a warp at explicit coordinates")
                .u("delete <name|all> [own] [confirm]", "delete a warp or mass-delete (confirmation)")
                .u("rename <name> \"<new name>\" [confirm]", "rename a warp")
                .u("teleport <name> [confirm]", "teleport to a warp (confirmation when unsafe)")
                .u("teleport <name> <player> [confirm]", "console: teleport a player to a warp")
                .u("info <name>", "show owner, world, coordinates and safety")
                .u("list", "list warps (O = yours, X = someone else's)")
                .sub("create", "\"<name>\"", "create/update your warp")
                .sub("delete", "<name|all>", "delete a warp or mass-delete")
                .sub("rename", "<name> \"<new name>\"", "rename a warp")
                .sub("teleport", "<name> [player]", "teleport to a warp")
                .sub("info", "<name>", "show warp info")
                .sub("list", "", "list warps");
        cmd("spawn", "Teleport to spawn")
                .u("", "warps you to the server spawn")
                .u("teleport [player]", "console: teleport a named player to spawn")
                .u("set [player] [confirm]", "console: set spawn from a named player's location")
                .u("delete", "remove the server spawn point");
        cmd("setspawn", "Set the server spawn").u("", "spawn = your current position");
        cmd("rtp", "Random teleport").u("", "random safe location in the wild (console: /ui rtp <player>)");
        cmd("near", "Find nearby players").u("[radius]", "lists players within the radius (console: /ui near <player> [radius])");
        cmd("getpos", "Get a player's coordinates").u("<player>", "prints the world and coordinates (dialog without an argument for players)");
        cmd("uuid", "Get a player's UUID").u("[player]", "defaults to yourself");
        cmd("askpos", "Request a player's coordinates")
                .u("<player>", "sends a dialog; the player decides to share or not");
        cmd("changedimmension", null); // duplicate guard — remove below
        COMMANDS.remove("changedimmension"); // keep the core entry only
        cmd("kit", "Kits — named 27-slot item sets (shulker-box layout)")
                .u("list [page]", "paginated list of kits with their display names")
                .u("give [-f]", "give a kit to yourself or to another player (dialog); -f overwrites occupied slots")
                .u("create", "create a kit — name + description (dialog, MiniMessage allowed)")
                .u("rename", "rename a kit — current + new name (dialog)")
                .u("delete", "delete a kit — name + confirmation checkbox (dialog)")
                .u("import", "copy the shulker box from your main hand into a kit (dialog)")
                .u("export [-f]", "write a kit into a shulker box in your main hand (dialog)")
                .u("cooldown", "set a kit's per-recipient cooldown in seconds (dialog, 0 = off)")
                .u("globalcd", "set a kit's server-wide cooldown in seconds (dialog, 0 = off)")
                .u("resetcd", "reset a player's kit cooldowns — nickname + confirmation (dialog)")
                .u("resetglobalcd", "reset a kit's running global cooldown — kit name + confirmation (dialog)")
                .u("console: give <kit> <player> [-f]", "console form of give")
                .u("console: create <name> [description]", "console form of create")
                .u("console: rename <old> <new>", "console form of rename")
                .u("console: delete <kit> [-y]", "console form of delete (-y confirms)")
                .u("console: import <kit> <player>", "console form of import")
                .u("console: export <kit> <player> [-f]", "console form of export")
                .u("console: cooldown <kit> <seconds>", "console form of cooldown")
                .u("console: globalcd <kit> <seconds>", "console form of globalcd")
                .u("console: resetcd <player> -c", "console form of resetcd (-c confirms)")
                .u("console: resetglobalcd <kit> -c", "console form of resetglobalcd (-c confirms)");

        // ── Essentials: player state ──
        cmd("heal", "Heal a player").u("[player]", "defaults to yourself");
        cmd("feed", "Feed a player").u("<hunger|saturation|all> <player|all>", "restores hunger, saturation or both");
        cmd("fly", "Toggle fly").u("[player]", "");
        cmd("flyspeed", "Set fly speed").u("<0-10>", "0.1 steps, 1 = normal");
        cmd("god", "Toggle god mode").u("<on|off> [player|all]", "");
        cmd("suicide", "Commit suicide").u("", "kills your character");
        cmd("forcesuicide", "Force-suicide a player").u("<player>", "");
        cmd("expsplit", "Split experience")
                .u("[-l <lvl>] [-t <player|all>]", "packs XP into experience bottles (-l caps the levels split, -t targets others, -t all asks for confirmation)")
                .perm("ui.command.expsplit", "ui.command.expsplit.maxlevel",
                        "ui.command.expsplit.others", "ui.command.expsplit.others.all");
        cmd("showspeed", "Minecart speed display").u("<on|off>", "");
        cmd("bossbar", "Toggle the BossBar").u("<on|off>", "");
        cmd("vanish", "Vanish a player").u("[player]", "");
        cmd("notes", "Open your notes").u("", "personal notepad GUI");

        // ── Items / enchant / PDC ──
        cmd("enchant", "Enchant manager (incl. custom AoE)")
                .u("give <player|all> <enchant> <level> [slot]", "add an enchantment to a player or everyone")
                .u("take <player|all> <enchant> <level> [slot]", "remove an enchantment")
                .u("check <player> [page]", "list a player's enchantments")
                .u("confirm | cancel", "apply or drop a pending high-level give");
        cmd("pdc", "PDC manager")
                .u("list", "show PDC keys on the held item")
                .u("add <key> <type> <value>", "add a key")
                .u("modify <key> <type> <value>", "change a key")
                .u("remove <key>", "remove a key")
                .u("clear", "remove all keys")
                .u("container", "inspect the container PDC");
        cmd("showcraft", "Show how a recipe is made")
                .u("<namespace:key|item>", "station, ingredients and parameters; asks which recipe when the item has several")
                .perm("ui.command.showcraft");
        cmd("item", "Item data tools (durability, NBT editing, read-only viewer)")
                .u("durability", "show the held item's current vanilla durability")
                .u("durability multiply|divide <value>", "scale the remaining durability (with gates)")
                .u("durability raw multiply|divide <value>", "scale without unbreakable/unbreaking gates")
                .u("nbt <…>", "edit item data components (name, lore, equipment, food, …)")
                .u("view <player> [slot]", "print the full item data: name, enchants, components, PDC tags and NBT")
                .sub("durability", "[player] [raw] multiply|divide <value>", "scale a player's held item durability (console must name the player)")
                .sub("nbt", "[player] <…>", "edit a player's main-hand item data components / NBT (console must name the player)")
                .sub("view", "<player> [slot]", "read-only full item data viewer")
                .perm("ui.command.item", "ui.command.item.durability", "ui.command.item.nbt", "ui.command.item.view");
        cmd("ctplog", "Creative-tab (CT) packet logger")
                .u("on|off", "runtime switch (starts off; the config switch is separate)")
                .u("status", "current target, watch list size and packet statistics")
                .u("list [page]", "players whose CT packets are currently recorded")
                .u("target <console|admins|both>", "where recorded packets are delivered")
                .u("add <all|player>", "add to the watch list")
                .u("remove <all|player>", "remove from the watch list")
                .sub("on", "", "enable the runtime logger")
                .sub("off", "", "disable the runtime logger")
                .sub("status", "", "show target and statistics")
                .sub("list", "[page]", "show the current watch list")
                .sub("target", "<console|admins|both>", "set the log destination")
                .sub("add", "<all|player>", "add a player (or all online players)")
                .sub("remove", "<all|player>", "remove a player (or clear the list)")
                .perm("ui.command.ctplog", "ui.command.ctplog.toggle", "ui.command.ctplog.status",
                        "ui.command.ctplog.list", "ui.command.ctplog.target",
                        "ui.command.ctplog.add.self", "ui.command.ctplog.add.other",
                        "ui.command.ctplog.add.all", "ui.command.ctplog.remove.self",
                        "ui.command.ctplog.remove.other", "ui.command.ctplog.remove.all");
        cmd("cmdlog", "Player command logger")
                .u("on|off", "runtime switch (persisted across restarts)")
                .u("status", "current target, watch list size and command statistics")
                .u("list [page]", "players whose commands are currently recorded")
                .u("target <console|admins|both>", "where recorded commands are delivered")
                .u("add <all|player>", "add to the watch list")
                .u("remove <all|player>", "remove from the watch list")
                .sub("on", "", "enable the runtime logger")
                .sub("off", "", "disable the runtime logger")
                .sub("status", "", "show target and statistics")
                .sub("list", "[page]", "show the current watch list")
                .sub("target", "<console|admins|both>", "set the log destination")
                .sub("add", "<all|player>", "add a player (or all online players)")
                .sub("remove", "<all|player>", "remove a player (or clear the list)")
                .perm("ui.command.cmdlog", "ui.command.cmdlog.toggle", "ui.command.cmdlog.status",
                        "ui.command.cmdlog.list", "ui.command.cmdlog.target",
                        "ui.command.cmdlog.add.self", "ui.command.cmdlog.add.other",
                        "ui.command.cmdlog.add.all", "ui.command.cmdlog.remove.self",
                        "ui.command.cmdlog.remove.other", "ui.command.cmdlog.remove.all");
        cmd("deathlog", "Watched-player death logger")
                .u("on|off", "runtime switch (starts off; the config switch is separate)")
                .u("status", "current target, watch list size and death statistics")
                .u("list [page]", "players whose deaths are currently recorded")
                .u("target <console|admins|both>", "where recorded deaths are delivered")
                .u("add <all|player>", "add to the watch list")
                .u("remove <all|player>", "remove from the watch list")
                .sub("on", "", "enable the runtime logger")
                .sub("off", "", "disable the runtime logger")
                .sub("status", "", "show target and statistics")
                .sub("list", "[page]", "show the current watch list")
                .sub("target", "<console|admins|both>", "set the log destination")
                .sub("add", "<all|player>", "add a player (or all online players)")
                .sub("remove", "<all|player>", "remove a player (or clear the list)")
                .perm("ui.command.deathlog", "ui.command.deathlog.toggle", "ui.command.deathlog.status",
                        "ui.command.deathlog.list", "ui.command.deathlog.target",
                        "ui.command.deathlog.add.self", "ui.command.deathlog.add.other",
                        "ui.command.deathlog.add.all", "ui.command.deathlog.remove.self",
                        "ui.command.deathlog.remove.other", "ui.command.deathlog.remove.all");
        cmd("log", "Unified logger entry point")
                .u("ctp <on|off|status|list|target|add|remove>", "creative-tab packet logger (same as /ui ctplog)")
                .u("cmd <on|off|status|list|target|add|remove>", "player command logger (same as /ui cmdlog)")
                .u("death <on|off|status|list|target|add|remove>", "watched-player death logger (same as /ui deathlog)")
                .sub("ctp", "<…>", "creative-tab packet logger")
                .sub("cmd", "<…>", "player command logger")
                .sub("death", "<…>", "watched-player death logger");
        cmd("unlock", "Unlockables")
                .u("book", "unlock the book crafting")
                .u("sign", "unlock the sign crafting");

        // ── Admin / moderation ──
        cmd("rep", "Reputation: numeric scale + Discord Account Standing (staff-issued)")
                .u("[player]", "view your or another player's reputation and status")
                .u("give <player> <±N> [reason]", "change reputation (staff)")
                .u("set <player> <N>", "set an absolute value (admin)")
                .u("status <player> <allgood|limited|verylimited|atrisk|suspended|none>", "issue a Discord Account Standing (moderator)")
                .u("top [limit]", "top players by reputation")
                .u("history [player]", "last reputation changes")
                .sub("give", "<player> <±N> [reason]", "change reputation (staff)")
                .sub("set", "<player> <N>", "set an absolute value (admin)")
                .sub("status", "<player> <allgood|limited|verylimited|atrisk|suspended|none>", "issue a Discord Account Standing")
                .sub("top", "[limit]", "top players by reputation")
                .sub("history", "[player]", "last reputation changes");
        cmd("punish", "Punishment system")
                .u("ban <player> <reason> [-time:<N>s|m|h|d] [-permanent] [-ip] [-hw]", "ban a player")
                .u("mute <player> <reason> [-time:...] [-permanent] [-ip] [-hw]", "mute a player")
                .u("kick <player> <reason> [-ip] [-hw]", "kick a player")
                .u("warn <player> <reason> [-time:...] [-permanent]", "warn a player")
                .u("block <player> <reason> [-time:...] [-permanent] [-ip] [-hw]", "lock a player behind a modal dialog")
                .u("listwarns [player]", "list warns")
                .u("unban <player>", "remove a ban")
                .u("unblock <player>", "remove a block")
                .u("unmute <player>", "remove a mute")
                .u("unwarn <player> <warnId>", "remove a warn")
                .u("actionlist <player>", "punishment history")
                .u("crash <effect> <player>", "troll-crash effect")
                .sub("ban", "<player> <reason> [-time:<N>s|m|h|d] [-permanent] [-ip] [-hw]", "ban a player")
                .sub("mute", "<player> <reason> [-time:<N>s|m|h|d] [-permanent] [-ip] [-hw]", "mute a player")
                .sub("kick", "<player> <reason> [-ip] [-hw]", "kick a player")
                .sub("warn", "<player> <reason> [-time:<N>s|m|h|d] [-permanent]", "warn a player")
                .sub("block", "<player> <reason> [-time:<N>s|m|h|d] [-permanent] [-ip] [-hw]", "lock a player behind a modal dialog (the player stays online and cannot move/interact)")
                .sub("listwarns", "[player]", "list warnings")
                .sub("unban", "<player>", "remove a ban")
                .sub("unblock", "<player>", "remove a block")
                .sub("unmute", "<player>", "remove a mute")
                .sub("unwarn", "<player> <warnId>", "remove a warning")
                .sub("actionlist", "<player>", "full punishment history")
                .sub("crash", "<particle|entity|bossbar|chat|scoreboard|team|chunk|explosion|title> <player>", "fake crash effect");
        cmd("whitelist", "Custom whitelist management")
                .u("on [-t <time>]", "enable the whitelist (after a delay)")
                .u("off [-t <time>]", "disable the whitelist (after a delay)")
                .u("add <player> [-t <time>]", "add a player (after a delay)")
                .u("remove <player> [-t <time>]", "remove a player (after a delay)")
                .u("add-temp <player> -t <time>", "add a player for a time")
                .u("remove-temp <player> -t <time>", "remove a player for a time")
                .u("on-temp -t <time>", "enable the whitelist for a time")
                .u("off-temp -t <time>", "disable the whitelist for a time")
                .u("list", "show whitelisted players with pending timers")
                .sub("on", "[-t <time>]", "enable the whitelist (after a delay)")
                .sub("off", "[-t <time>]", "disable the whitelist (after a delay)")
                .sub("add", "<player> [-t <time>]", "add a player (after a delay)")
                .sub("remove", "<player> [-t <time>]", "remove a player (after a delay)")
                .sub("add-temp", "<player> -t <time>", "add a player for a time")
                .sub("remove-temp", "<player> -t <time>", "remove a player for a time")
                .sub("on-temp", "-t <time>", "enable the whitelist for a time")
                .sub("off-temp", "-t <time>", "disable the whitelist for a time")
                .sub("list", "", "show the list with pending timers");
        cmd("blacklist", "Blacklist management")
                .u("on [-t <time>]", "enable the blacklist (after a delay)")
                .u("off [-t <time>]", "disable the blacklist (after a delay)")
                .u("add <player> [-t <time>]", "blacklist a player (after a delay)")
                .u("remove <player> [-t <time>]", "remove from the blacklist (after a delay)")
                .u("add-temp <player> -t <time>", "blacklist a player for a time")
                .u("remove-temp <player> -t <time>", "remove from the blacklist for a time")
                .u("on-temp -t <time>", "enable the blacklist for a time")
                .u("off-temp -t <time>", "disable the blacklist for a time")
                .u("list", "show blacklisted players with pending timers")
                .sub("on", "[-t <time>]", "enable the blacklist (after a delay)")
                .sub("off", "[-t <time>]", "disable the blacklist (after a delay)")
                .sub("add", "<player> [-t <time>]", "blacklist a player (after a delay)")
                .sub("remove", "<player> [-t <time>]", "remove from the blacklist (after a delay)")
                .sub("add-temp", "<player> -t <time>", "blacklist a player for a time")
                .sub("remove-temp", "<player> -t <time>", "remove from the blacklist for a time")
                .sub("on-temp", "-t <time>", "enable the blacklist for a time")
                .sub("off-temp", "-t <time>", "disable the blacklist for a time")
                .sub("list", "", "show the list with pending timers");
        cmd("liststatus", "Access-list status for a player")
                .u("<all|whitelist|blacklist> [player]", "membership and pending timers")
                .sub("all", "[player]", "whitelist and blacklist status")
                .sub("whitelist", "[player]", "whitelist status")
                .sub("blacklist", "[player]", "blacklist status");
        cmd("opliststatus", "Operator-list status for a player")
                .u("<all|opwhitelist|opblacklist> [player]", "membership and pending timers")
                .sub("all", "[player]", "OP whitelist and OP blacklist status")
                .sub("opwhitelist", "[player]", "OP whitelist status")
                .sub("opblacklist", "[player]", "OP blacklist status");
        cmd("opwhitelist", "OP whitelist management")
                .u("on [-t <time>]", "only OP-whitelisted players can be OP (after a delay)")
                .u("off [-t <time>]", "disable the OP whitelist (after a delay)")
                .u("add <player> [-t <time>]", "allow a player to be OP (after a delay)")
                .u("remove <player> [-t <time>]", "disallow a player (after a delay)")
                .u("add-temp <player> -t <time>", "allow a player to be OP for a time")
                .u("remove-temp <player> -t <time>", "disallow a player for a time")
                .u("on-temp -t <time>", "enable the OP whitelist for a time")
                .u("off-temp -t <time>", "disable the OP whitelist for a time")
                .u("list", "show the OP whitelist with pending timers")
                .sub("on", "[-t <time>]", "enable (after a delay)")
                .sub("off", "[-t <time>]", "disable (after a delay)")
                .sub("add", "<player> [-t <time>]", "add a player (after a delay)")
                .sub("remove", "<player> [-t <time>]", "remove a player (after a delay)")
                .sub("add-temp", "<player> -t <time>", "add a player for a time")
                .sub("remove-temp", "<player> -t <time>", "remove a player for a time")
                .sub("on-temp", "-t <time>", "enable for a time")
                .sub("off-temp", "-t <time>", "disable for a time")
                .sub("list", "", "show the list with pending timers");
        cmd("opblacklist", "OP blacklist management (listed operators lose OP automatically)")
                .u("on [-t <time>]", "enable the OP blacklist (after a delay)")
                .u("off [-t <time>]", "disable the OP blacklist (after a delay)")
                .u("add <player> [-t <time>]", "blacklist a player (after a delay)")
                .u("remove <player> [-t <time>]", "remove from the OP blacklist (after a delay)")
                .u("add-temp <player> -t <time>", "blacklist a player for a time")
                .u("remove-temp <player> -t <time>", "remove from the OP blacklist for a time")
                .u("on-temp -t <time>", "enable the OP blacklist for a time")
                .u("off-temp -t <time>", "disable the OP blacklist for a time")
                .u("list", "show the OP blacklist with pending timers")
                .sub("on", "[-t <time>]", "enable (after a delay)")
                .sub("off", "[-t <time>]", "disable (after a delay)")
                .sub("add", "<player> [-t <time>]", "add a player (after a delay)")
                .sub("remove", "<player> [-t <time>]", "remove a player (after a delay)")
                .sub("add-temp", "<player> -t <time>", "add a player for a time")
                .sub("remove-temp", "<player> -t <time>", "remove a player for a time")
                .sub("on-temp", "-t <time>", "enable for a time")
                .sub("off-temp", "-t <time>", "disable for a time")
                .sub("list", "", "show the list with pending timers");
        cmd("check", "Anti-cheat check on a player").u("<player>", "freezes and flags for a moderator (console acts as the inspector)");
        cmd("uncheck", "End an anti-cheat check").u("<player>", "console must name the checked player");
        cmd("anticheat", "Anti-cheat stats").u("[player]", "")
                .perm("ui.command.anticheat", "ui.anticheat.notify");
        cmd("sudo", "Sudo mode (dangerous)").u("", "execute as console after confirm");
        cmd("execchat", "Execute a chat command as another").u("<player> <text>", "");
        cmd("op", "Grant operator (with confirmation)").u("<player>", "");
        cmd("deop", "Revoke operator (with confirmation)").u("<player>", "");
        cmd("oplist", "View the operator list").u("[page]", "");
        cmd("maintenance", "Maintenance mode")
                .u("on", "only the maintenance whitelist can join")
                .u("off", "open the server back")
                .u("add <player>", "whitelist for maintenance")
                .u("remove <player>", "");
        cmd("lockdown", "Server lockdown (anti-bot-attack)")
                .u("status [blocked|grace] [page]", "summary / paginated section lists")
                .u("on [-t 10s|5m|2h|1d]", "refuse new connections (online players stay)")
                .u("off [-t 10s|5m|2h|1d]", "allow new connections again")
                .u("timed <10s|5m|2h|1d>", "enable, auto-disable after the duration")
                .sub("status", "[blocked|grace] [page]", "summary / blocked joins / players in grace")
                .sub("on", "[-t 10s|5m|2h|1d]", "enable now (or after the delay)")
                .sub("off", "[-t 10s|5m|2h|1d]", "disable now (or after the delay)")
                .sub("timed", "<10s|5m|2h|1d>", "enable with auto-disable")
                .perm("ui.command.lockdown");
        cmd("console", "Console lockdown (anti-tamper)")
                .u("status", "show the console lockdown state")
                .u("on [-t 10s|5m|2h|1d]", "cancel every console/RCON command")
                .u("off [-t 10s|5m|2h|1d]", "console commands work again")
                .u("timed <10s|5m|2h|1d>", "enable, auto-disable after the duration")
                .sub("on", "[-t 10s|5m|2h|1d]", "enable now (or after the delay)")
                .sub("off", "[-t 10s|5m|2h|1d]", "disable now (or after the delay)")
                .sub("timed", "<10s|5m|2h|1d>", "enable with auto-disable");
        cmd("stresstest", "Server benchmark (real load)")
                .u("start <type> <power>", "type: entity|block|chunk|selector, power: minimal..max")
                .u("stop", "stop the run and print the report");
        cmd("protection", "Protection block admin ops")
                .u("give <player> [amount]", "")
                .u("list", "")
                .u("info <x> <y> <z>", "player: target block or coords")
                .u("info <world> <x> <y> <z>", "console: target a block by world + coords")
                .u("delete <x> <y> <z>", "player: target block or coords")
                .u("delete <world> <x> <y> <z>", "console: delete by world + coords")
                .u("reload", "");
        cmd("plugin", "Plugin management (other plugins)")
                .u("status <name>", "full plugin info (API, load, depends, libraries)")
                .u("enable <name>", "enable a plugin (confirmed)")
                .u("disable <name>", "disable a plugin (confirmed)")
                .u("restart <name>", "restart a plugin (confirmed)");
        cmd("addon", "UltimateImprovements addon management")
                .u("list [page]", "paginated addon list (10 per page) with load errors")
                .u("status <addon>", "addon details: version, modules, load errors")
                .u("enable <addon>", "enable an addon (real onEnable, confirmed)")
                .u("disable <addon>", "disable an addon (real onDisable, confirmed)")
                .u("restart <addon>", "restart an addon (confirmed)");
        cmd("language", "View or switch the UI language")
                .u("status", "show the current language")
                .u("set <en|ru>", "change the language in the core config");
        cmd("menu", "Open the admin menu").u("", "");

        // ── Chat / social ──
        cmd("broadcast", "Broadcast a message").u("<text> [-clean]", "-clean = without the plugin prefix");
        cmd("clear", "Unified cleanup")
                .u("chat <player|all>", "clear the chat window")
                .u("attributes <player|UUID|all>", "reset entity attributes to vanilla defaults")
                .perm("ui.command.clear.chat", "ui.command.clear.attributes");
        cmd("chatchnl", "Switch your chat channel")
                .u("<local|global|world|private|admin|check|console|terminal>", "");
        cmd("report", "Report a player").u("<player> <reason>", "");
        cmd("reports", "List reports").u("[page]", "");
        cmd("modreport", "Moderate reports").u("<id> accept|decline", "");
        cmd("repstatus", "Report status").u("[player]", "your active report, or a player's report (ui.command.reports)");
        cmd("money", "Economy management")
                .u("give <player> <amount>", "")
                .u("take <player> <amount>", "")
                .u("set <player> <amount>", "")
                .u("balance [player]", "");
        cmd("vote", "Voting system")
                .u("create <name> <option1> <option2> [...]", "create a vote")
                .u("vote <name> <option>", "cast a vote")
                .u("view <name>", "live results")
                .u("stats <name>", "final stats")
                .u("change <name> <add|remove> <option>", "edit options")
                .u("delete <name>", "delete a vote");
        cmd("msg", "Private message (overrides /msg)").u("<player> <text>", "");

        // ── Toggles / UI ──
        cmd("bossbar", "Show or hide the bossbar").u("<on|off>", "");
        cmd("scoreboard", "Show or hide the scoreboard").u("<on|off>", "");
        cmd("scoreboardnick", "Set your protected scoreboard nickname")
                .u("\"<text>\"", "MiniMessage allowed, shown via %player_scoreboard_nick%")
                .u("on|off", "switch the stored nickname on or off")
                .u("<player> <text|on|off>", "the same for another player (ui.scoreboardnick.others; console must name one)");
        cmd("pingsound", "Toggle the chat ping sound").u("<on|off>", "");
        cmd("wirelessbind", "Wireless redstone bind mode and link status")
                .u("[player] <on|off>", "default: off; console must name the player")
                .u("[player] status", "list the devices connected to the block the player looks at, with disconnect buttons");
        cmd("craftrecipe", "Free-craft any recipe (admin)")
                .u("<namespace:key|item>", "result goes to your inventory, no resources; asks which recipe when the item has several")
                .u("<namespace:key|item> <player>", "console: put the result into a named player's inventory");
        cmd("radview", "Admin radiation view").u("on|off", "overrides the dosimeter readout, marks it with *");

        // ── World / structures ──
        cmd("redstone", "Blocked redstone chunks").u("list|clear", "lagged chunks management");
        cmd("turret", "End-crystal turret config").u("", "shift+RMB on a crystal");
        cmd("meteor", "Meteor module")
                .u("spawn [count]", "force-spawn meteors")
                .u("status", "time until the next meteor")
                .u("skip|unskip", "skip / un-skip the next meteor")
                .u("reset", "restart the spawn timer")
                .perm("ui.command.meteor.spawn", "ui.command.meteor.status",
                        "ui.command.meteor.skip", "ui.command.meteor.unskip",
                        "ui.command.meteor.reset");
        cmd("space", "Space dimension").u("enter|exit", "");

        // ── Misc ──
        cmd("codepane", "Code panel keys")
                .u("give <player> <key> [flags]", "issue a key")
                .u("list", "list issued keys");
        cmd("power", "Server power management").u("off|reboot|schedule|...", "shutdown, restart or next scheduled restart");
        cmd("autorestart", "Automatic restart schedule")
                .u("on|off|status|skip|undoskip|reset", "control the scheduled restart")
                .perm("ui.command.autorestart.toggle", "ui.command.autorestart.status",
                        "ui.command.autorestart.skip", "ui.command.autorestart.undoskip",
                        "ui.command.autorestart.reset");
        cmd("netherportal", "Break nether portals when players/entities enter them")
                .u("on|off", "toggle the mechanic (writes nether_portal.enabled)")
                .u("mode player|entity", "choose who is scanned (writes nether_portal.target)")
                .u("status", "show the state, target and world filter")
                .perm("ui.command.netherportal.toggle", "ui.command.netherportal.mode",
                        "ui.command.netherportal.status");
        cmd("setrad", "Set a player's radiation").u("<player> <mSv>", "debug tool");
    }

    // =========================================================================
    // EXECUTE
    // =========================================================================

    @Override
    public String getName() {
        return "help";
    }

    @Override
    public boolean execute(CommandSender sender, String[] args) {
        // /ui help [<page>]  |  /ui help <command> [subcommand]
        if (args.length >= 2) {
            String first = args[1];
            // Pure number → page
            try {
                int page = Integer.parseInt(first);
                return showPage(sender, page);
            } catch (NumberFormatException ignored) {
                // fall through → command detail
            }
            String sub = args.length >= 3 ? args[2] : null;
            return showDetail(sender, first.toLowerCase(), sub == null ? null : sub.toLowerCase());
        }
        return showPage(sender, 1);
    }

    // =========================================================================
    // LIST: /ui help [page]
    // =========================================================================

    private static boolean showPage(CommandSender sender, int requestedPage) {
        SubCommandRegistry registry = SubCommandRegistry.getInstance();

        // Only canonical names, sorted — aliases are NOT separate rows.
        List<String> all = new ArrayList<>(registry.getAllCommandNames());
        Collections.sort(all, String.CASE_INSENSITIVE_ORDER);
        // Dedup aliases → canonical
        List<String> canonical = new ArrayList<>();
        for (String n : all) {
            String c = registry.resolveName(n);
            String cn = c != null ? c : n;
            if (!canonical.contains(cn)) canonical.add(cn);
        }
        all = canonical;

        int totalPages = Math.max(1, (all.size() + PER_PAGE - 1) / PER_PAGE);
        int page = Math.max(1, Math.min(requestedPage, totalPages));

        int from = (page - 1) * PER_PAGE;
        int to = Math.min(from + PER_PAGE, all.size());

        // ─── Header ───
        sender.sendMessage(MessageUtil.parse("<dark_gray>┏━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━┓"));
        sender.sendMessage(MessageUtil.parse("<dark_gray>┃ <gold>✦ <white>UltimateImprovements <gray>— Help <dark_gray>("
                + page + "/" + totalPages + ")"));
        sender.sendMessage(MessageUtil.parse("<dark_gray>┣━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━┫"));

        // ─── Rows: /ui cmd — short usage ───
        for (String name : all.subList(from, to)) {
            Cmd info = COMMANDS.get(name);
            String desc = info != null ? info.desc : "Manage " + name;
            // Short usage: the first usage line, or the first subcommand
            String shortUsage;
            if (info != null && !info.usages.isEmpty()) {
                Usage u = info.usages.get(0);
                shortUsage = u.args == null || u.args.isEmpty() ? "" : " " + u.args;
            } else if (info != null && !info.subs.isEmpty()) {
                shortUsage = " <" + info.subs.get(0).name + "> ...";
            } else {
                shortUsage = "";
            }
            boolean access = hasAccess(sender, name, info);

            Component cmdPart = Component.text("/ui " + name)
                    .color(access ? NamedTextColor.WHITE : NamedTextColor.RED)
                    .clickEvent(ClickEvent.runCommand("/ui help " + name))
                    .hoverEvent(HoverEvent.showText(MessageUtil.parse(
                            "<gray>Click for details")));

            Component line = MessageUtil.parse("<dark_gray>┃ ")
                    .append(cmdPart)
                    .append(MessageUtil.parse("<white>" + shortUsage))
                    .append(MessageUtil.parse(" <dark_gray>— <gray>" + desc
                            + (access ? "" : " <red>(no permission)")));
            sender.sendMessage(line);
        }

        // ─── Footer: page indicator + [<] / [>] ───
        sender.sendMessage(MessageUtil.parse("<dark_gray>┣━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━┫"));

        Component footer = MessageUtil.parse(
                "<dark_gray>┃ <gray>Page <yellow>" + page + "<gray>/" + totalPages + "   ");

        if (page > 1) {
            footer = footer.append(Component.text("[<]")
                    .color(NamedTextColor.YELLOW)
                    .clickEvent(ClickEvent.runCommand("/ui help " + (page - 1)))
                    .hoverEvent(HoverEvent.showText(MessageUtil.parse("<gray>Previous page"))));
        } else {
            footer = footer.append(MessageUtil.parse("<dark_gray>[<]"));
        }
        footer = footer.append(MessageUtil.parse("  "));
        if (page < totalPages) {
            footer = footer.append(Component.text("[>]")
                    .color(NamedTextColor.YELLOW)
                    .clickEvent(ClickEvent.runCommand("/ui help " + (page + 1)))
                    .hoverEvent(HoverEvent.showText(MessageUtil.parse("<gray>Next page"))));
        } else {
            footer = footer.append(MessageUtil.parse("<dark_gray>[>]"));
        }
        sender.sendMessage(footer);
        sender.sendMessage(MessageUtil.parse("<dark_gray>┗━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━┛"));
        return true;
    }

    // =========================================================================
    // DETAIL: /ui help <command> [subcommand]
    // =========================================================================

    private static boolean showDetail(CommandSender sender, String name, String sub) {
        SubCommandRegistry registry = SubCommandRegistry.getInstance();
        String canonical = registry.resolveName(name);
        String cmdName = canonical != null ? canonical : name;
        Cmd info = COMMANDS.get(cmdName);

        String title = "/ui " + cmdName + (sub != null ? " " + sub : "");
        sender.sendMessage(MessageUtil.parse("<dark_gray>┏━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━┓"));
        sender.sendMessage(MessageUtil.parse("<dark_gray>┃ <gold>✦ <white>" + title));
        sender.sendMessage(MessageUtil.parse("<dark_gray>┣━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━┫"));

        if (sub != null && info != null) {
            // ── Subcommand detail ──
            Sub s = info.subs.stream()
                    .filter(x -> x.name.equalsIgnoreCase(sub))
                    .findFirst().orElse(null);
            if (s == null) {
                // Try the usage list
                Usage u = info.usages.stream()
                        .filter(x -> x.args != null && x.args.toLowerCase().startsWith(sub))
                        .findFirst().orElse(null);
                sender.sendMessage(MessageUtil.parse("<dark_gray>┃ <gray>Description: <white>"
                        + (info.desc != null ? info.desc : "Manage " + cmdName)));
                if (u != null) {
                    sendClickableUsage(sender, cmdName, u);
                } else {
                    sender.sendMessage(MessageUtil.parse("<dark_gray>┃ <red>Unknown subcommand: <white>"
                            + sub + "<red> — showing the command overview."));
                }
                sendUsageList(sender, cmdName, info);
                sender.sendMessage(MessageUtil.parse("<dark_gray>┗━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━┛"));
                return true;
            }

            sender.sendMessage(MessageUtil.parse("<dark_gray>┃ <gray>Description: <white>"
                    + (s.desc == null || s.desc.isEmpty() ? info.desc : s.desc)));
            Usage su = new Usage(s.name + (s.args.isEmpty() ? "" : " " + s.args), "");
            sendClickableUsage(sender, cmdName, su);
            // Suggest related subcommands
            sendUsageList(sender, cmdName, info);
            sender.sendMessage(MessageUtil.parse("<dark_gray>┗━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━┛"));
            return true;
        }

        // ── Command detail ──
        String desc = info != null && info.desc != null ? info.desc : "Manage " + cmdName;
        sender.sendMessage(MessageUtil.parse("<dark_gray>┃ <gray>Description: <white>" + desc));

        if (info != null) {
            if (!info.usages.isEmpty()) {
                sender.sendMessage(MessageUtil.parse("<dark_gray>┃ <gray>Usage:"));
                for (Usage u : info.usages) {
                    sendClickableUsage(sender, cmdName, u);
                }
            }
            if (!info.subs.isEmpty()) {
                sender.sendMessage(MessageUtil.parse("<dark_gray>┃ <gray>Subcommands <dark_gray>(click for details)"));
                for (Sub s : info.subs) {
                    Component subPart = Component.text("┃   " + s.name
                                    + (s.args.isEmpty() ? "" : " " + s.args))
                            .color(NamedTextColor.WHITE)
                            .clickEvent(ClickEvent.runCommand("/ui help " + cmdName + " " + s.name))
                            .hoverEvent(HoverEvent.showText(MessageUtil.parse(
                                    "<gray>Click for details")));
                    sender.sendMessage(MessageUtil.parse("<dark_gray>")
                            .append(subPart)
                            .append(MessageUtil.parse(" <dark_gray>— <gray>" + s.desc)));
                }
            }
            if (info.usages.isEmpty() && info.subs.isEmpty()) {
                sender.sendMessage(MessageUtil.parse("<dark_gray>┃ <gray>Usage: <white>/ui " + cmdName));
            }
        } else {
            // Unknown to the database — generic card
            sender.sendMessage(MessageUtil.parse(
                    "<dark_gray>┃ <red>No detailed info recorded for this command."));
            sender.sendMessage(MessageUtil.parse(
                    "<dark_gray>┃ <gray>Try: <white>/ui " + cmdName + " <gray>— or ask the developer."));
        }

        // Permission + back link
        if (info != null && !info.permissions.isEmpty()) {
            for (String permission : info.permissions) {
                sender.sendMessage(MessageUtil.parse("<dark_gray>┃ <gray>Permission: <white>"
                        + permission + (sender.hasPermission(permission)
                        ? " <green>(you have it)" : " <red>(missing)")));
            }
        } else {
            sender.sendMessage(MessageUtil.parse("<dark_gray>┃ <gray>Permission: <white>ui.command."
                    + cmdName + (hasAccess(sender, cmdName, info) ? " <green>(you have it)" : " <red>(missing)")));
        }
        Component back = Component.text("┃ [< Back to the list]")
                .color(NamedTextColor.YELLOW)
                .clickEvent(ClickEvent.runCommand("/ui help"))
                .hoverEvent(HoverEvent.showText(MessageUtil.parse("<gray>Back")));
        sender.sendMessage(MessageUtil.parse("<dark_gray>").append(back));
        sender.sendMessage(MessageUtil.parse("<dark_gray>┗━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━┛"));
        return true;
    }

    /** One usage row; clicking suggests the command in the chat input. */
    private static void sendClickableUsage(CommandSender sender, String cmdName, Usage u) {
        String full = u.full(cmdName);
        Component usagePart = Component.text(full)
                .color(NamedTextColor.WHITE)
                .clickEvent(ClickEvent.suggestCommand(full))
                .hoverEvent(HoverEvent.showText(MessageUtil.parse(
                        "<gray>Click to put into chat input"
                                + (u.note == null || u.note.isEmpty() ? "" : "\\n<dark_gray>" + u.note))));
        sender.sendMessage(MessageUtil.parse("<dark_gray>┃   ")
                .append(usagePart)
                .append(u.note == null || u.note.isEmpty()
                        ? Component.empty()
                        : MessageUtil.parse(" <dark_gray>— <gray>" + u.note)));
    }

    /** Compact overview of all usage lines (used in subcommand detail). */
    private static void sendUsageList(CommandSender sender, String cmdName, Cmd info) {
        if (info.usages.isEmpty() && info.subs.isEmpty()) return;
        sender.sendMessage(MessageUtil.parse("<dark_gray>┃ <gray>All usage:"));
        for (Usage u : info.usages) {
            sendClickableUsage(sender, cmdName, u);
        }
    }

    /**
     * Whether the sender has access to the command.
     * Console and OP see everything; for players we check the command's
     * declared permission nodes first (most commands are split across
     * sub-permissions) and fall back to {@code ui.command.<name>}.
     */
    private static boolean hasAccess(CommandSender sender, String name, Cmd info) {
        if (!(sender instanceof Player)) return true; // console — full access
        if (info != null) {
            for (String permission : info.permissions) {
                if (sender.hasPermission(permission)) return true;
            }
        }
        if (sender.hasPermission("ui.command." + name)) return true;
        if (sender.hasPermission("ui.command.*")) return true;
        if (sender.hasPermission("ui.*")) return true;
        return sender.isOp();
    }

    // =========================================================================
    // TAB COMPLETE
    // =========================================================================

    @Override
    public List<String> tabComplete(CommandSender sender, String[] args) {
        if (args.length == 2) {
            List<String> names = new ArrayList<>(COMMANDS.keySet());
            Collections.sort(names);
            return names;
        }
        if (args.length == 3) {
            Cmd info = COMMANDS.get(args[1].toLowerCase());
            if (info == null) return List.of();
            List<String> subs = new ArrayList<>();
            for (Sub s : info.subs) subs.add(s.name);
            for (Usage u : info.usages) {
                if (u.args != null && !u.args.isEmpty()) {
                    String first = u.args.split(" ")[0];
                    if (first.startsWith("<") || first.startsWith("[")) continue;
                    if (!subs.contains(first)) subs.add(first);
                }
            }
            Collections.sort(subs);
            return subs;
        }
        return List.of();
    }
}
