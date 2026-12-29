package com.ultimateimprovements.core;

import com.ultimateimprovements.util.ConsoleLogger;

import org.bukkit.Bukkit;
import org.bukkit.permissions.Permissible;
import org.bukkit.permissions.Permission;
import org.bukkit.permissions.PermissionDefault;
import org.bukkit.plugin.PluginManager;

import java.util.List;

/**
 * Canonical permission list of UltimateImprovements (previously declared in plugin.yml,
 * the {@code permissions:} section — now all in code).
 *
 * <p>Hierarchy:
 * <ul>
 *   <li>{@code ui.*} — all permissions (top wildcard)</li>
 *   <li>{@code ui.command.*} — all /ui command permissions</li>
 *   <li>{@code ui.command.<name>} — permission for a specific command</li>
 * </ul>
 *
 * <p>Registration is idempotent: {@code addPermission} is only called if the permission
 * is not yet in the server registry, so repeated starts (PlugMan, {@code /ui reload})
 * do not fail with "already defined".
 */
public final class Permissions {

    private Permissions() {}

    // ═══════════ Root ═══════════
    public static final String UI = "ui";
    public static final String UI_ALL = "ui.*";
    // NOTE: this is a Bukkit wildcard node ("ui.command.*"), not a literal
    // "ui.command.all". Bukkit expands it over every registered "ui.command." node,
    // so granting it really does hand out all /ui commands — no children map needed.
    public static final String UI_COMMAND_ALL = "ui.command.*";

    // ═══════════ Commands: utilities ═══════════
    public static final String CMD_RELOAD = "ui.command.reload";
    /** /ui uninstall — remove every UI-* plugin JAR (destructive, sudo-gated). */
    public static final String CMD_UNINSTALL = "ui.command.uninstall";
    public static final String CMD_PLUGIN = "ui.command.plugin";
    public static final String CMD_PLUGINS = "ui.command.plugins";
    public static final String CMD_ADDONS = "ui.command.addons";
    public static final String CMD_HELP = "ui.command.help";
    public static final String CMD_CONFIG_REGEN = "ui.command.configregen";
    public static final String CMD_CONFIG_RESET = "ui.command.configreset";
    public static final String CMD_LANGUAGE = "ui.command.language";

    // ═══════════ Commands: player ═══════════
    public static final String CMD_HOME = "ui.command.home";
    public static final String CMD_SETHOME = "ui.command.sethome";
    public static final String CMD_DELHOME = "ui.command.delhome";
    public static final String CMD_LISTHOMES = "ui.command.listhomes";
    /** /ui home list <player> — list another player's homes (prints a warning). */
    public static final String CMD_HOME_LIST_OTHER = "ui.command.home.list.other";
    /** /ui home delete <player> <name> — delete another player's home (with confirmation). */
    public static final String CMD_HOME_DELETE_OTHER = "ui.command.home.delete.other";
    /** /ui warp — umbrella node for the warp command tree. */
    public static final String CMD_WARP = "ui.command.warp";
    /** /ui warp create — create your own warps. */
    public static final String CMD_WARP_CREATE = "ui.command.warp.create";
    /** /ui warp create on a warp owned by somebody else (with confirmation). */
    public static final String CMD_WARP_CREATE_OTHER = "ui.command.warp.create.other";
    /** /ui warp delete/rename/teleport your own warps. */
    public static final String CMD_WARP_DELETE = "ui.command.warp.delete";
    /** Delete a warp owned by somebody else (with confirmation). */
    public static final String CMD_WARP_DELETE_OTHER = "ui.command.warp.delete.other";
    /** Delete every warp on the server (with confirmation). */
    public static final String CMD_WARP_DELETE_ALL = "ui.command.warp.delete.all";
    public static final String CMD_WARP_RENAME = "ui.command.warp.rename";
    /** Rename a warp owned by somebody else (with confirmation). */
    public static final String CMD_WARP_RENAME_OTHER = "ui.command.warp.rename.other";
    public static final String CMD_WARP_TELEPORT = "ui.command.warp.teleport";
    public static final String CMD_WARP_TELEPORT_OTHER = "ui.command.warp.teleport.other";
    public static final String CMD_WARP_INFO = "ui.command.warp.info";
    public static final String CMD_WARP_INFO_OTHER = "ui.command.warp.info.other";
    public static final String CMD_WARP_LIST = "ui.command.warp.list";
    public static final String CMD_WARP_LIST_OTHER = "ui.command.warp.list.other";
    public static final String CMD_SPAWN = "ui.command.spawn";
    public static final String CMD_SETSPAWN = "ui.command.setspawn";
    /** /ui spawn delete — remove the server spawn point. */
    public static final String CMD_SPAWN_DELETE = "ui.command.spawn.delete";
    public static final String CMD_FLY = "ui.command.fly";
    public static final String CMD_FLY_OTHER = "ui.command.fly.other";
    public static final String CMD_FLYSPEED = "ui.command.flyspeed";
    public static final String CMD_GOD = "ui.command.god";
    public static final String CMD_GOD_OTHER = "ui.command.god.other";
    public static final String CMD_HEAL = "ui.command.heal";
    public static final String CMD_FEED = "ui.command.feed";
    public static final String CMD_SHOWSPEED = "ui.command.showspeed";
    public static final String CMD_BOSSBAR = "ui.command.bossbar";
    public static final String CMD_SCOREBOARD = "ui.command.scoreboard";
    /** /ui scoreboardnick — set/inspect your custom scoreboard nickname (cosmetic, TRUE by default). */
    public static final String CMD_SCOREBOARDNICK = "ui.command.scoreboardnick";
    /** /ui scoreboardnick on|off — switch the stored nickname on or off. */
    public static final String SCOREBOARDNICK_TOGGLE = "ui.scoreboardnick.toggle";
    /** /ui scoreboardnick <player> <text> — set another player's nickname. */
    public static final String SCOREBOARDNICK_OTHERS = "ui.scoreboardnick.others";
    /** Bypass the whole forbidden-syntax filter (wildcard + regex sections). */
    public static final String SCOREBOARDNICK_BYPASS_FILTER = "ui.scoreboardnick.bypass.filter";
    /** Bypass only the wildcard rule section of the filter. */
    public static final String SCOREBOARDNICK_BYPASS_WILDCARD = "ui.scoreboardnick.bypass.wildcard";
    /** Bypass only the regex rule section of the filter. */
    public static final String SCOREBOARDNICK_BYPASS_REGEX = "ui.scoreboardnick.bypass.regex";
    /** Bypass both nickname length limits (min and max). */
    public static final String SCOREBOARDNICK_BYPASS_LENGTH = "ui.scoreboardnick.bypass.length";
    /** Bypass only the minimum nickname length. */
    public static final String SCOREBOARDNICK_BYPASS_LENGTH_MIN = "ui.scoreboardnick.bypass.length.min";
    /** Bypass only the maximum nickname length. */
    public static final String SCOREBOARDNICK_BYPASS_LENGTH_MAX = "ui.scoreboardnick.bypass.length.max";
    public static final String CMD_PINGSOUND = "ui.command.pingsound";
    /** Unbreakable breaker: may damage/break ANY configured unbreakable block. */
    public static final String BREAKER_USE = "ui.breaker.use";
    /** Unbreakable breaker: per-block use — ui.breaker.use.<material> (lowercase, e.g. ui.breaker.use.bedrock). */
    public static final String BREAKER_USE_BLOCK = "ui.breaker.use.";
    /** Unbreakable breaker: ignores the min_tool_tier gate (any tool incl. hand deals full damage). */
    public static final String BREAKER_BYPASS_TIER = "ui.breaker.bypasstier";
    /** Vanilla Fire Charge: right-click in the air shoots a fireball. */
    public static final String FIREBALL_USE = "ui.fireball.use";
    public static final String CMD_WIRELESSBIND = "ui.command.wirelessbind";
    public static final String CMD_CRAFTRECIPE = "ui.command.craftrecipe";
    public static final String CMD_VANISH = "ui.command.vanish";
    public static final String CMD_UNLOCK = "ui.command.unlock";
    public static final String CMD_SUICIDE = "ui.command.suicide";
    public static final String CMD_FORCESUICIDE = "ui.command.forcesuicide";
    public static final String CMD_FORCEOP = "ui.command.forceop";
    public static final String CMD_CRASH = "ui.command.crash";
    public static final String CMD_EXPSPLIT = "ui.command.expsplit";
    /** /ui expsplit -l <lvl> — split at most the given number of levels. */
    public static final String CMD_EXPSPLIT_MAXLEVEL = "ui.command.expsplit.maxlevel";
    /** /ui expsplit -t <player> — split another player's XP (into their inventory). */
    public static final String CMD_EXPSPLIT_OTHERS = "ui.command.expsplit.others";
    /** /ui expsplit -t all — split every online player's XP (into their inventories). */
    public static final String CMD_EXPSPLIT_OTHERS_ALL = "ui.command.expsplit.others.all";
    public static final String CMD_NEAR = "ui.command.near";
    public static final String CMD_RTP = "ui.command.rtp";
    public static final String CMD_RTP_OTHER = "ui.command.rtp.other";
    public static final String CMD_RTP_BYPASSCOOLDOWN = "ui.command.rtp.bypasscooldown";
    public static final String CMD_ASKPOS = "ui.command.askpos";
    public static final String CMD_GETPOS = "ui.command.getpos";
    public static final String CMD_SHAREPOS = "ui.command.sharepos";
    public static final String CMD_MSG = "ui.command.msg";
    public static final String CMD_TURRET = "ui.command.turret";

    // ═══════════ Commands: moderation ═══════════
    public static final String CMD_PUNISH = "ui.command.punish";
    public static final String CMD_PUNISH_KICK = "ui.command.punish.kick";
    public static final String CMD_PUNISH_BAN = "ui.command.punish.ban";
    public static final String CMD_PUNISH_MUTE = "ui.command.punish.mute";
    public static final String CMD_PUNISH_WARN = "ui.command.punish.warn";
    public static final String CMD_PUNISH_BLOCK = "ui.command.punish.block";
    public static final String CMD_PUNISH_CRASH = "ui.command.punish.crash";
    public static final String CMD_PUNISH_LISTWARNS_SELF = "ui.command.punish.listwarns.self";
    public static final String CMD_PUNISH_LISTWARNS_OTHER = "ui.command.punish.listwarns.other";
    // ═══════════ Commands: unified logs (/ui logs) ═══════════
    /** /ui logs — view, export and purge the DB-backed action logs. */
    public static final String CMD_LOGS = "ui.command.logs";
    /** Confirm/cancel a pending purge (/ui logs confirm|cancel). */
    public static final String CMD_LOGS_CONFIRM = "ui.command.logs.confirm";
    public static final String CMD_LOGS_CANCEL = "ui.command.logs.cancel";
    public static final String CMD_LOGS_CMD_VIEW = "ui.command.logs.cmd.view";
    public static final String CMD_LOGS_CMD_EXPORT = "ui.command.logs.cmd.export";
    public static final String CMD_LOGS_CMD_PURGE = "ui.command.logs.cmd.purge";
    public static final String CMD_LOGS_CTP_VIEW = "ui.command.logs.ctp.view";
    public static final String CMD_LOGS_CTP_EXPORT = "ui.command.logs.ctp.export";
    public static final String CMD_LOGS_CTP_PURGE = "ui.command.logs.ctp.purge";
    public static final String CMD_LOGS_DEATH_VIEW = "ui.command.logs.death.view";
    public static final String CMD_LOGS_DEATH_EXPORT = "ui.command.logs.death.export";
    public static final String CMD_LOGS_DEATH_PURGE = "ui.command.logs.death.purge";
    public static final String CMD_LOGS_XRAY_VIEW = "ui.command.logs.xray.view";
    public static final String CMD_LOGS_XRAY_EXPORT = "ui.command.logs.xray.export";
    public static final String CMD_LOGS_XRAY_PURGE = "ui.command.logs.xray.purge";
    public static final String CMD_LOGS_PUNISH_VIEW = "ui.command.logs.punish.view";
    public static final String CMD_LOGS_PUNISH_EXPORT = "ui.command.logs.punish.export";
    public static final String CMD_LOGS_PUNISH_PURGE = "ui.command.logs.punish.purge";
    /** /ui punish pardon — base node of the unified pardon command (never granted by default). */
    public static final String CMD_PUNISH_PARDON = "ui.command.punish.pardon";
    /** /ui punish pardon ban — lift bans. */
    public static final String CMD_PUNISH_PARDON_UNBAN = "ui.command.punish.pardon.unban";
    /** /ui punish pardon mute — lift mutes. */
    public static final String CMD_PUNISH_PARDON_UNMUTE = "ui.command.punish.pardon.unmute";
    /** /ui punish pardon block — lift blocks (modal dialog lock). */
    public static final String CMD_PUNISH_PARDON_UNBLOCK = "ui.command.punish.pardon.unblock";
    /** /ui punish pardon warn — lift warnings. */
    public static final String CMD_PUNISH_PARDON_UNWARN = "ui.command.punish.pardon.unwarn";
    /** /ui punish pardon … all — mass pardon of every online player. */
    public static final String CMD_PUNISH_PARDON_MASS = "ui.command.punish.pardon.mass";
    /** /ui punish pardon … -confirm — confirm a batch above the configured threshold. */
    public static final String CMD_PUNISH_PARDON_CONFIRM = "ui.command.punish.pardon.confirm";
    public static final String CMD_INVSEE = "ui.command.invsee";
    public static final String CMD_ENDERSEE = "ui.command.endersee";
    public static final String CMD_INV_EDIT = "ui.command.inv.edit";
    public static final String CMD_OPLIST = "ui.command.oplist";
    public static final String CMD_OP = "ui.command.op";
    public static final String CMD_DEOP = "ui.command.deop";
    /** /ui opself — request operator status for yourself. TRUE by default: the request is harmless until the console confirms it (/ui opself confirm). */
    public static final String CMD_OPSELF = "ui.command.opself";
    /** /ui opself — bypass the request cooldown. */
    public static final String CMD_OPSELF_BYPASSCOOLDOWN = "ui.command.opself.bypasscooldown";
    public static final String CMD_BROADCAST = "ui.command.broadcast";
    /** /ui clear chat <player|all> — clears the chat window. */
    public static final String CMD_CLEAR_CHAT = "ui.command.clear.chat";
    /** /ui clear attributes <player|UUID|all> — resets entity attributes to base values. */
    public static final String CMD_CLEAR_ATTRIBUTES = "ui.command.clear.attributes";
    public static final String CMD_EXECCHAT = "ui.command.execchat";
    public static final String CMD_BLACKLIST = "ui.command.blacklist";
    public static final String CMD_OPWHITELIST = "ui.command.opwhitelist";
    public static final String CMD_OPBLACKLIST = "ui.command.opblacklist";
    public static final String CMD_WHITELIST = "ui.command.whitelist";
    /** /ui liststatus — view your own whitelist/blacklist status and pending timers. */
    public static final String CMD_LISTSTATUS = "ui.command.liststatus";
    /** /ui liststatus <list> <player> — view another player's status. */
    public static final String CMD_LISTSTATUS_OTHER = "ui.command.liststatus.other";
    /** /ui opliststatus — view your own OP whitelist/blacklist status and pending timers. */
    public static final String CMD_OPLISTSTATUS = "ui.command.opliststatus";
    /** /ui opliststatus <list> <player> — view another player's OP list status. */
    public static final String CMD_OPLISTSTATUS_OTHER = "ui.command.opliststatus.other";
    public static final String CMD_MAINTENANCE = "ui.command.maintenance";
    /** /ui console lockdown — console lockout control. NEVER granted by default (not a child of ui.* / ui.command.*). */
    public static final String CMD_CONSOLE = "ui.command.console";
    /** /ui lockdown — new-connections lockout control. NEVER granted by default (not a child of ui.* / ui.command.*). */
    public static final String CMD_LOCKDOWN = "ui.command.lockdown";
    /** /ui stresstest start|stop — benchmark run control. NEVER granted by default (not a child of ui.* / ui.command.*). */
    public static final String CMD_STRESSTEST = "ui.command.stresstest";
    public static final String CMD_CHECK = "ui.command.check";
    public static final String CMD_ANTICHEAT = "ui.command.anticheat";
    public static final String CMD_PROTECTION = "ui.command.protection";
    /** /ui logs cmd — player command logger (main command). */
    public static final String CMD_CMDLOG = "ui.command.cmdlog";
    /** /ui logs cmd on|off — runtime logger switch. */
    public static final String CMD_CMDLOG_TOGGLE = "ui.command.cmdlog.toggle";
    /** /ui logs cmd status — state, target and statistics. */
    public static final String CMD_CMDLOG_STATUS = "ui.command.cmdlog.status";
    /** /ui logs cmd list — show the current watch list. */
    public static final String CMD_CMDLOG_LIST = "ui.command.cmdlog.list";
    /** /ui logs cmd target — console|admins|both. */
    public static final String CMD_CMDLOG_TARGET = "ui.command.cmdlog.target";
    /** /ui logs cmd mode — whitelist|blacklist. */
    public static final String CMD_CMDLOG_MODE = "ui.command.cmdlog.mode";
    /** /ui logs cmd add — watch-list add (umbrella). */
    public static final String CMD_CMDLOG_ADD = "ui.command.cmdlog.add";
    /** /ui logs cmd add <self>. */
    public static final String CMD_CMDLOG_ADD_SELF = "ui.command.cmdlog.add.self";
    /** /ui logs cmd add <other-player>. */
    public static final String CMD_CMDLOG_ADD_OTHER = "ui.command.cmdlog.add.other";
    /** /ui logs cmd add all. */
    public static final String CMD_CMDLOG_ADD_ALL = "ui.command.cmdlog.add.all";
    /** /ui logs cmd remove — watch-list remove (umbrella). */
    public static final String CMD_CMDLOG_REMOVE = "ui.command.cmdlog.remove";
    /** /ui logs cmd remove <self>. */
    public static final String CMD_CMDLOG_REMOVE_SELF = "ui.command.cmdlog.remove.self";
    /** /ui logs cmd remove <other-player>. */
    public static final String CMD_CMDLOG_REMOVE_OTHER = "ui.command.cmdlog.remove.other";
    /** /ui logs cmd remove all. */
    public static final String CMD_CMDLOG_REMOVE_ALL = "ui.command.cmdlog.remove.all";
    /** Receive command log lines when the target is admins/both (default: OP). */
    public static final String CMDLOG_RECEIVE = "ui.cmdlog.receive";
    /** /ui logs death — watched-player death logger (main command). */
    public static final String CMD_DEATHLOG = "ui.command.deathlog";
    /** /ui logs death on|off — runtime logger switch. */
    public static final String CMD_DEATHLOG_TOGGLE = "ui.command.deathlog.toggle";
    /** /ui logs death status — state, target and statistics. */
    public static final String CMD_DEATHLOG_STATUS = "ui.command.deathlog.status";
    /** /ui logs death list — show the current watch list. */
    public static final String CMD_DEATHLOG_LIST = "ui.command.deathlog.list";
    /** /ui logs death target — console|admins|both. */
    public static final String CMD_DEATHLOG_TARGET = "ui.command.deathlog.target";
    /** /ui logs death mode — whitelist|blacklist. */
    public static final String CMD_DEATHLOG_MODE = "ui.command.deathlog.mode";
    /** /ui logs death add — watch-list add (umbrella). */
    public static final String CMD_DEATHLOG_ADD = "ui.command.deathlog.add";
    /** /ui logs death add <self>. */
    public static final String CMD_DEATHLOG_ADD_SELF = "ui.command.deathlog.add.self";
    /** /ui logs death add <other-player>. */
    public static final String CMD_DEATHLOG_ADD_OTHER = "ui.command.deathlog.add.other";
    /** /ui logs death add all. */
    public static final String CMD_DEATHLOG_ADD_ALL = "ui.command.deathlog.add.all";
    /** /ui logs death remove — watch-list remove (umbrella). */
    public static final String CMD_DEATHLOG_REMOVE = "ui.command.deathlog.remove";
    /** /ui logs death remove <self>. */
    public static final String CMD_DEATHLOG_REMOVE_SELF = "ui.command.deathlog.remove.self";
    /** /ui logs death remove <other-player>. */
    public static final String CMD_DEATHLOG_REMOVE_OTHER = "ui.command.deathlog.remove.other";
    /** /ui logs death remove all. */
    public static final String CMD_DEATHLOG_REMOVE_ALL = "ui.command.deathlog.remove.all";
    /** Receive death log lines when the target is admins/both (default: OP). */
    public static final String DEATHLOG_RECEIVE = "ui.deathlog.receive";
    /** /ui logs xray — ore mining (xray) logger (main command). */
    public static final String CMD_XRAYLOG = "ui.command.xraylog";
    /** /ui logs xray on|off — runtime logger switch. */
    public static final String CMD_XRAYLOG_TOGGLE = "ui.command.xraylog.toggle";
    /** /ui logs xray status — state, target and statistics. */
    public static final String CMD_XRAYLOG_STATUS = "ui.command.xraylog.status";
    /** /ui logs xray list — show the current watch list. */
    public static final String CMD_XRAYLOG_LIST = "ui.command.xraylog.list";
    /** /ui logs xray target — console|admins|both. */
    public static final String CMD_XRAYLOG_TARGET = "ui.command.xraylog.target";
    /** /ui logs xray mode — whitelist|blacklist. */
    public static final String CMD_XRAYLOG_MODE = "ui.command.xraylog.mode";
    /** /ui logs xray add — watch-list add (umbrella). */
    public static final String CMD_XRAYLOG_ADD = "ui.command.xraylog.add";
    /** /ui logs xray add <self>. */
    public static final String CMD_XRAYLOG_ADD_SELF = "ui.command.xraylog.add.self";
    /** /ui logs xray add <other-player>. */
    public static final String CMD_XRAYLOG_ADD_OTHER = "ui.command.xraylog.add.other";
    /** /ui logs xray add all. */
    public static final String CMD_XRAYLOG_ADD_ALL = "ui.command.xraylog.add.all";
    /** /ui logs xray remove — watch-list remove (umbrella). */
    public static final String CMD_XRAYLOG_REMOVE = "ui.command.xraylog.remove";
    /** /ui logs xray remove <self>. */
    public static final String CMD_XRAYLOG_REMOVE_SELF = "ui.command.xraylog.remove.self";
    /** /ui logs xray remove <other-player>. */
    public static final String CMD_XRAYLOG_REMOVE_OTHER = "ui.command.xraylog.remove.other";
    /** /ui logs xray remove all. */
    public static final String CMD_XRAYLOG_REMOVE_ALL = "ui.command.xraylog.remove.all";
    /** Receive xray mining log lines when the target is admins/both (default: OP). */
    public static final String XRAYLOG_RECEIVE = "ui.xraylog.receive";
    /** /ui cmdblock — command-block control tool (umbrella node, OP by default). */
    public static final String CMD_CMDBLOCK = "ui.command.cmdblock";
    /** /ui cmdblock list — show active command blocks with clickable coordinates. */
    public static final String CMD_CMDBLOCK_LIST = "ui.command.cmdblock.list";
    /** /ui cmdblock status — breaker state, pending action and pending deletions. */
    public static final String CMD_CMDBLOCK_STATUS = "ui.command.cmdblock.status";
    /** /ui cmdblock breaker — turn the command-block breaker on/off, now or on a timer. */
    public static final String CMD_CMDBLOCK_BREAKER = "ui.command.cmdblock.breaker";
    /** /ui cmdblock delete #N — delete one command block from the active list. */
    public static final String CMD_CMDBLOCK_DELETE_ONE = "ui.command.cmdblock.delete.one";
    /** /ui cmdblock delete all — delete every active command block (with confirmation). */
    public static final String CMD_CMDBLOCK_DELETE_ALL = "ui.command.cmdblock.delete.all";
    /** /ui holograms — hologram manager (umbrella node, OP by default). */
    public static final String CMD_HOLOGRAMS = "ui.command.holograms";
    /** /ui holograms create — create a hologram at your location. */
    public static final String CMD_HOLOGRAMS_CREATE = "ui.command.holograms.create";
    /** /ui holograms list — list holograms with clickable teleport. */
    public static final String CMD_HOLOGRAMS_LIST = "ui.command.holograms.list";
    /** /ui holograms remove — remove a hologram. */
    public static final String CMD_HOLOGRAMS_REMOVE = "ui.command.holograms.remove";
    /** /ui holograms modify — edit a hologram's lines, parameters or location. */
    public static final String CMD_HOLOGRAMS_MODIFY = "ui.command.holograms.modify";
    /** /ui logs ctp — creative-tab packet logger (main command). */
    public static final String CMD_CTPLOG = "ui.command.ctplog";
    /** /ui logs ctp on|off — runtime logger switch. */
    public static final String CMD_CTPLOG_TOGGLE = "ui.command.ctplog.toggle";
    /** /ui logs ctp status — state, target and statistics. */
    public static final String CMD_CTPLOG_STATUS = "ui.command.ctplog.status";
    /** /ui logs ctp list — show the current watch list. */
    public static final String CMD_CTPLOG_LIST = "ui.command.ctplog.list";
    /** /ui logs ctp target — console|admins|both. */
    public static final String CMD_CTPLOG_TARGET = "ui.command.ctplog.target";
    /** /ui logs ctp mode — whitelist|blacklist. */
    public static final String CMD_CTPLOG_MODE = "ui.command.ctplog.mode";
    /** /ui logs ctp add — watch-list add (umbrella). */
    public static final String CMD_CTPLOG_ADD = "ui.command.ctplog.add";
    /** /ui logs ctp add <self>. */
    public static final String CMD_CTPLOG_ADD_SELF = "ui.command.ctplog.add.self";
    /** /ui logs ctp add <other-player>. */
    public static final String CMD_CTPLOG_ADD_OTHER = "ui.command.ctplog.add.other";
    /** /ui logs ctp add all. */
    public static final String CMD_CTPLOG_ADD_ALL = "ui.command.ctplog.add.all";
    /** /ui logs ctp remove — watch-list remove (umbrella). */
    public static final String CMD_CTPLOG_REMOVE = "ui.command.ctplog.remove";
    /** /ui logs ctp remove <self>. */
    public static final String CMD_CTPLOG_REMOVE_SELF = "ui.command.ctplog.remove.self";
    /** /ui logs ctp remove <other-player>. */
    public static final String CMD_CTPLOG_REMOVE_OTHER = "ui.command.ctplog.remove.other";
    /** /ui logs ctp remove all. */
    public static final String CMD_CTPLOG_REMOVE_ALL = "ui.command.ctplog.remove.all";
    /** Receive CT packet log lines when the target is admins/both (default: OP). */
    public static final String CTPLOG_RECEIVE = "ui.ctplog.receive";
    /** /ui logs punish — punishment logger (main command). */
    public static final String CMD_PUNISHLOG = "ui.command.punishlog";
    /** /ui logs punish on|off — runtime logger switch. */
    public static final String CMD_PUNISHLOG_TOGGLE = "ui.command.punishlog.toggle";
    /** /ui logs punish status — state, target, mode and statistics. */
    public static final String CMD_PUNISHLOG_STATUS = "ui.command.punishlog.status";
    /** /ui logs punish list — show the current watch list. */
    public static final String CMD_PUNISHLOG_LIST = "ui.command.punishlog.list";
    /** /ui logs punish target — console|admins|both. */
    public static final String CMD_PUNISHLOG_TARGET = "ui.command.punishlog.target";
    /** /ui logs punish mode — whitelist|blacklist. */
    public static final String CMD_PUNISHLOG_MODE = "ui.command.punishlog.mode";
    /** /ui logs punish add — watch-list add (umbrella). */
    public static final String CMD_PUNISHLOG_ADD = "ui.command.punishlog.add";
    /** /ui logs punish add <self>. */
    public static final String CMD_PUNISHLOG_ADD_SELF = "ui.command.punishlog.add.self";
    /** /ui logs punish add <other-player>. */
    public static final String CMD_PUNISHLOG_ADD_OTHER = "ui.command.punishlog.add.other";
    /** /ui logs punish add all. */
    public static final String CMD_PUNISHLOG_ADD_ALL = "ui.command.punishlog.add.all";
    /** /ui logs punish remove — watch-list remove (umbrella). */
    public static final String CMD_PUNISHLOG_REMOVE = "ui.command.punishlog.remove";
    /** /ui logs punish remove <self>. */
    public static final String CMD_PUNISHLOG_REMOVE_SELF = "ui.command.punishlog.remove.self";
    /** /ui logs punish remove <other-player>. */
    public static final String CMD_PUNISHLOG_REMOVE_OTHER = "ui.command.punishlog.remove.other";
    /** /ui logs punish remove all. */
    public static final String CMD_PUNISHLOG_REMOVE_ALL = "ui.command.punishlog.remove.all";
    /** Receive punishment log lines when the target is admins/both (default: OP). */
    public static final String PUNISHLOG_RECEIVE = "ui.punishlog.receive";
    public static final String CMD_MENU = "ui.command.menu";
    public static final String CMD_REPORT = "ui.command.report";
    public static final String CMD_REPORTS = "ui.command.reports";
    public static final String CMD_REPSTATUS = "ui.command.repstatus";
    public static final String CMD_MODREPORT = "ui.command.modreport";

    // ═══════════ Commands: AI assistant ═══════════
    /** /ui ai — umbrella node for the AI assistant command tree. */
    public static final String CMD_AI = "ui.command.ai";
    /** /ui ai trigger [message] — ask the assistant, or answer the latest chat. */
    public static final String CMD_AI_TRIGGER = "ui.command.ai.trigger";
    /** /ui ai private <message> — ask the assistant with a private request. */
    public static final String CMD_AI_PRIVATE = "ui.command.ai.private";
    /** /ui ai breaker status|on|on-temp|off|off-temp — AI kill switch. */
    public static final String CMD_AI_BREAKER = "ui.command.ai.breaker";
    /** /ui ai status [list [page]] — AI limits, player cooldowns and breaker state. */
    public static final String CMD_AI_STATUS = "ui.command.ai.status";
    /** /ui ai block list|unblock — manage AI usage blocks. */
    public static final String CMD_AI_BLOCK = "ui.command.ai.block";
    /** /ui ai trusted list|add|remove|clear — manage the AI trusted players list. */
    public static final String CMD_AI_TRUSTED = "ui.command.ai.trusted";
    /** /ui ai block appeal — appeal an active AI usage block (default TRUE for blocked players). */
    public static final String CMD_AI_APPEAL = "ui.command.ai.appeal";
    /** Receive AI error messages when error_permission is set in UI-AI.toml. */
    public static final String AI_ERRORS = "ui.ai.errors";
    /** Talk to the AI from public chat by starting a message with a trigger word. */
    public static final String AI_CHAT = "ui.ai.chat";
    /** Allow the AI to run console commands on behalf of this sender. */
    public static final String CMD_AI_CONSOLE = "ui.ai.console";
    /** Allow the AI to run host terminal commands on behalf of this sender (whitelist also required for players). */
    public static final String CMD_AI_TERMINAL = "ui.ai.terminal";

    // ═══════════ Commands: economy and system ═══════════
    public static final String CMD_MONEY = "ui.command.money";
    public static final String CMD_AUTH = "ui.command.auth";
    public static final String CMD_AUTH_FORCELOGIN = "ui.command.auth.forcelogin";
    public static final String CMD_AUTH_RESETAUTH = "ui.command.auth.resetauth";
    public static final String CMD_AUTH_DELSESSION = "ui.command.auth.delsession";
    public static final String CMD_AUTH_CHANGEPASSWORD_SELF = "ui.command.auth.changepassword.self";
    public static final String CMD_AUTH_CHANGEPASSWORD_OTHER = "ui.command.auth.changepassword.other";
    public static final String CMD_AUTH_WHITELIST = "ui.command.auth.whitelist";
    public static final String CMD_CODEPANE = "ui.command.codepane";
    public static final String CMD_CODEPANE_KEY = "ui.command.codepane.key";
    public static final String CMD_CODEPANE_KEY_ADD = "ui.command.codepane.key.add";
    public static final String CMD_CODEPANE_KEY_LIST = "ui.command.codepane.key.list";
    public static final String CMD_CODEPANE_KEY_REMOVE = "ui.command.codepane.key.remove";
    public static final String CMD_CODEPANE_KEY_MODIFY = "ui.command.codepane.key.modify";
    public static final String CMD_CHANGEDIMMENSION = "ui.command.changedimmension";
    public static final String CMD_CHANGEDIMMENSION_ALL = "ui.command.changedimmension.*";
    /** Umbrella node for the whole /ui item command tree. */
    public static final String CMD_ITEM = "ui.command.item";
    /** /ui item durability — held-item durability scaling. */
    public static final String CMD_ITEM_DURABILITY = "ui.command.item.durability";
    /** /ui item nbt — edit item data components (NBT-level). */
    public static final String CMD_ITEM_NBT = "ui.command.item.nbt";
    /** /ui item view — read-only full item data viewer (open to everyone by default). */
    public static final String CMD_ITEM_VIEW = "ui.command.item.view";
    public static final String CMD_ENCHANT = "ui.command.enchant";
    /** /ui totemcharge view — inspect totem charges. */
    public static final String CMD_TOTEMCHARGE_VIEW = "ui.command.totemcharge.view";
    /** /ui totemcharge add — add charge to totems. */
    public static final String CMD_TOTEMCHARGE_ADD = "ui.command.totemcharge.add";
    /** /ui totemcharge set — set a totem's charge. */
    public static final String CMD_TOTEMCHARGE_SET = "ui.command.totemcharge.set";
    /** /ui totemcharge remove — remove charge from totems. */
    public static final String CMD_TOTEMCHARGE_REMOVE = "ui.command.totemcharge.remove";
    /** /ui radiation — umbrella node for the radiation command tree. */
    public static final String CMD_RADIATION = "ui.command.radiation";
    /** /ui radiation show <on|off> <player|all> — admin radiation overlay. */
    public static final String CMD_RADIATION_SHOW = "ui.command.radiation.show";
    /** /ui radiation add <amount> <player|all> — add radiation. */
    public static final String CMD_RADIATION_ADD = "ui.command.radiation.add";
    /** /ui radiation set <amount> <player|all> — override radiation. */
    public static final String CMD_RADIATION_SET = "ui.command.radiation.set";
    /** /ui radiation remove <amount> <player|all> — remove radiation. */
    public static final String CMD_RADIATION_REMOVE = "ui.command.radiation.remove";
    /** /ui radiation reset <player|all> — reset radiation to zero. */
    public static final String CMD_RADIATION_RESET = "ui.command.radiation.reset";
    /** /ui radiation check <player|all> — inspect radiation values. */
    public static final String CMD_RADIATION_CHECK = "ui.command.radiation.check";
    public static final String CMD_METEOR_SPAWN = "ui.command.meteor.spawn";
    /** /ui meteor status — time until the next meteor (everyone by default). */
    public static final String CMD_METEOR_STATUS = "ui.command.meteor.status";
    /** /ui meteor skip — skip the next due meteor. */
    public static final String CMD_METEOR_SKIP = "ui.command.meteor.skip";
    /** /ui meteor unskip — cancel a pending skip. */
    public static final String CMD_METEOR_UNSKIP = "ui.command.meteor.unskip";
    /** /ui meteor reset — restart the spawn timer from now. */
    public static final String CMD_METEOR_RESET = "ui.command.meteor.reset";
    /** /ui sculk status — growth state, active catalyst count, world filter. */
    public static final String CMD_SCULK_STATUS = "ui.command.sculk.status";
    /** /ui sculk start — enable growth and persist the switch in the DB. */
    public static final String CMD_SCULK_START = "ui.command.sculk.start";
    /** /ui sculk stop — disable growth and persist the switch in the DB. */
    public static final String CMD_SCULK_STOP = "ui.command.sculk.stop";
    /** /ui sculk purge — drop every pending vanilla sculk charge cursor. */
    public static final String CMD_SCULK_PURGE = "ui.command.sculk.purge";
    public static final String CMD_REDSTONE_LIST = "ui.command.redstone.list";
    public static final String CMD_POWER_OFF = "ui.command.power.off";
    public static final String CMD_POWER_REBOOT = "ui.command.power.reboot";
    public static final String CMD_POWER_UNDO = "ui.command.power.undo";
    public static final String CMD_AUTORESTART_TOGGLE = "ui.command.autorestart.toggle";
    public static final String CMD_AUTORESTART_STATUS = "ui.command.autorestart.status";
    public static final String CMD_AUTORESTART_SKIP = "ui.command.autorestart.skip";
    public static final String CMD_AUTORESTART_UNDOSKIP = "ui.command.autorestart.undoskip";
    public static final String CMD_AUTORESTART_RESET = "ui.command.autorestart.reset";
    /** /ui netherportal on|off — toggle the portal-breaking mechanic. */
    public static final String CMD_NETHERPORTAL_TOGGLE = "ui.command.netherportal.toggle";
    /** /ui netherportal mode — choose players or all entities. */
    public static final String CMD_NETHERPORTAL_MODE = "ui.command.netherportal.mode";
    /** /ui netherportal status — read-only state and mode. */
    public static final String CMD_NETHERPORTAL_STATUS = "ui.command.netherportal.status";
    public static final String CMD_SUDO = "ui.command.sudo";
    public static final String CMD_UUID = "ui.command.uuid";
    public static final String CMD_SHOWCRAFT = "ui.command.showcraft";
    public static final String CMD_VOTE = "ui.command.vote";
    public static final String CMD_VOTE_CREATE = "ui.command.vote.create";
    public static final String CMD_VOTE_CHANGE = "ui.command.vote.change";
    public static final String CMD_VOTE_CHANGE_OTHER = "ui.command.vote.change.other";
    public static final String CMD_VOTE_DELETE_OTHER = "ui.command.vote.delete.other";
    public static final String CMD_VOTE_STATS = "ui.command.vote.stats";
    public static final String CMD_VOTE_BYPASS = "ui.command.vote.bypass";
    public static final String CMD_PDC = "ui.command.pdc";
    public static final String CMD_CLAN = "ui.command.clan";
    public static final String CMD_SPACE = "ui.command.space";
    public static final String CMD_CLAN_REMOVE = "ui.command.clan.remove";
    public static final String CMD_CLAN_HOME_BYPASS = "ui.command.clan.home.bypasscooldown";

    // ═══════════ Commands: kits (/ui kit) ═══════════
    /** /ui kit — base access (kit list). */
    public static final String CMD_KIT = "ui.command.kit";
    /** /ui kit give — give a kit to yourself. */
    public static final String CMD_KIT_GIVE = "ui.command.kit.give";
    /** /ui kit give — give a kit to another player (non-empty recipient field). */
    public static final String CMD_KIT_GIVE_OTHER = "ui.command.kit.give.other";
    /** /ui kit give -f | export -f — overwrite occupied slots instead of failing. */
    public static final String CMD_KIT_GIVE_FORCE = "ui.command.kit.give.force";
    /** /ui kit create — create a new kit. */
    public static final String CMD_KIT_CREATE = "ui.command.kit.create";
    /** /ui kit rename — rename an existing kit. */
    public static final String CMD_KIT_RENAME = "ui.command.kit.rename";
    /** /ui kit delete — delete a kit. */
    public static final String CMD_KIT_DELETE = "ui.command.kit.delete";
    /** /ui kit import — copy a shulker box from the main hand into a kit. */
    public static final String CMD_KIT_IMPORT = "ui.command.kit.import";
    /** /ui kit export — write a kit into a shulker box. */
    public static final String CMD_KIT_EXPORT = "ui.command.kit.export";
    /** /ui kit cooldown — set/clear a kit's per-recipient cooldown. */
    public static final String CMD_KIT_COOLDOWN = "ui.command.kit.cooldown";
    /** Ignores kit cooldowns when receiving a kit. */
    public static final String CMD_KIT_COOLDOWN_BYPASS = "ui.command.kit.cooldown.bypass";
    /** /ui kit globalcd — set/clear a kit's server-wide cooldown. */
    public static final String CMD_KIT_GLOBALCD = "ui.command.kit.globalcd";
    /** Ignores the server-wide kit cooldown when receiving a kit. */
    public static final String CMD_KIT_GLOBALCD_BYPASS = "ui.command.kit.globalcd.bypass";
    /** /ui kit resetcd — reset a player's kit cooldowns. */
    public static final String CMD_KIT_RESETCD = "ui.command.kit.resetcd";
    /** /ui kit resetglobalcd — reset a kit's running global cooldown. */
    public static final String CMD_KIT_RESETGLOBALCD = "ui.command.kit.resetglobalcd";

    // ═══════════ Features and modifiers ═══════════
    public static final String UI_ALERTS = "ui.alerts";
    public static final String UI_SHOW_BRAND = "ui.show.brand";
    public static final String UI_SUDO = "ui.sudo";
    public static final String UI_ANTICHEAT_BYPASS = "ui.anticheat.bypass";
    public static final String UI_ANTICHEAT_NOTIFY = "ui.anticheat.notify";
    public static final String UI_CHAT_CUSTOM_BYPASS = "ui.chat.custom.bypass";
    public static final String UI_CHAT_FILTER_BYPASS = "ui.chat.filter.bypass";
    public static final String CMD_CHATCHNL = "ui.command.chatchnl";
    public static final String UI_CHAT_CHANNEL_LOCAL = "ui.chat.channel.local";
    public static final String UI_CHAT_CHANNEL_GLOBAL = "ui.chat.channel.global";
    public static final String UI_CHAT_CHANNEL_WORLD = "ui.chat.channel.world";
    public static final String UI_CHAT_CHANNEL_PRIVATE = "ui.chat.channel.private";
    public static final String UI_CHAT_CHANNEL_ADMIN = "ui.chat.channel.admin";
    public static final String UI_CHAT_CHANNEL_CHECK = "ui.chat.channel.check";
    public static final String UI_GMPROTECT_BYPASS = "ui.gmprotect.bypass";
    public static final String UI_CREATIVE_BYPASS = "ui.creative.bypass";
    public static final String UI_PACKETGUARD_BYPASS = "ui.packetguard.bypass";
    /**
     * See vanilla version/help output ({@code /version}, {@code /ver},
     * {@code /icanhasbukkit}, {@code /help}, {@code /bukkit:*}) while the
     * plugin-hide filter is active. Default: false — those commands are hidden
     * from everyone without the node.
     */
    public static final String UI_PLUGIN_HIDE_BYPASS = "ui.bypass.pluginhide";
    /**
     * GSit /spin guard (mode 1): allows {@code /spin} while the protection
     * against the GSit version-mismatch invisibility bug is active.
     */
    public static final String UI_GSIT_SPIN = "ui.gsit.spin";
    /** Boat seat guard: enter a boat even when a non-soft block is directly above it. */
    public static final String UI_BOAT_GUARD_BYPASS = "ui.boatguard.bypass";
    public static final String UI_ENCHANT_AOE_BYPASS = "ui.enchant.aoe.bypass";
    /** Immunity to sculk contact hazards (wither, fangs, slowness, mining fatigue). */
    public static final String UI_SCULK_HAZARDS_BYPASS = "ui.sculk.hazards.bypass";
    public static final String UI_OVERLOAD_LOGS = "ui.overload.logs";
    public static final String UI_PUNISH_NOTIFY = "ui.punish.notify";
    public static final String UI_PROXY_SERVER = "ui.proxy.server";
    /**
     * See spectators in the tab list. Viewers without this node never get the
     * spectator's player-info entry, so they cannot tell who is spectating.
     */
    public static final String UI_TAB_SEE_SPECTATORS = "ui.tab.see_spectators";
    public static final String UI_SERVERLOCKDOWN_BYPASS = "ui.serverlockdown.bypass";

    // ═══════════ REGISTRATION ═══════════

    /**
     * Whether a node is granted <b>explicitly</b> to this player — a direct or
     * group grant of that exact node — as opposed to being implied by a default
     * or by a wildcard.
     * <p>
     * Use this for "bypass" nodes: {@link Permissible#hasPermission(String)}
     * alone also answers {@code true} for an OP player on a server that hands
     * out {@code *} / {@code ui.*} (the usual LuckPerms setup for admins), so an
     * admin testing a mechanic would silently bypass it. {@link
     * Permissible#isPermissionSet(String)} only matches a node that was really
     * set, so a wildcard does not count; the pair therefore reads "granted, and
     * granted on purpose".
     * <p>
     * Caveat: permission plugins implement {@code isPermissionSet} themselves;
     * the big ones (LuckPerms, PermissionsEx, GroupManager) treat wildcards as
     * non-explicit, which is exactly the wanted behaviour. Vanilla Bukkit
     * returns {@code false} for every node whose default is FALSE, so OP alone
     * never satisfies this check.
     *
     * @param permissible the player (or any permissible) to test
     * @param node        the permission node, e.g. {@link #UI_SCULK_HAZARDS_BYPASS}
     * @return true only when the exact node is set for this permissible
     */
    public static boolean isExplicitlyGranted(Permissible permissible, String node) {
        if (permissible == null || node == null || node.isEmpty()) return false;
        return permissible.isPermissionSet(node) && permissible.hasPermission(node);
    }

    /**
     * Registers all plugin permissions in the {@link PluginManager}.
     * Called once at startup (see {@link PluginStartup}).
     * Idempotent: if the permission is already in the registry — it is skipped.
     */
    public static void registerAll() {
        PluginManager pm = Bukkit.getPluginManager();
        List<Permission> permissions = buildPermissions();

        int registered = 0;
        for (Permission permission : permissions) {
            if (pm.getPermission(permission.getName()) == null) {
                pm.addPermission(permission);
                registered++;
            }
        }
        ConsoleLogger.info("[Permissions] Registered " + registered + "/" + permissions.size()
                + " permissions (idempotent).");
    }

    /**
     * Every permission node with its default value. Pure data — no Bukkit server access —
     * so {@code PermissionDefaultsTest} can assert that privileged nodes stay closed and
     * that only allow-listed nodes are open to every player.
     */
    static List<Permission> buildPermissions() {
        return List.of(
                // ── Root ──
                new Permission(UI, "Base access to UltimateImprovements commands", PermissionDefault.FALSE),
                new Permission(UI_ALL, "All UltimateImprovements permissions", PermissionDefault.FALSE),
                new Permission(UI_COMMAND_ALL, "All /ui command permissions", PermissionDefault.FALSE),

                // ── Commands: utilities ──
                new Permission(CMD_RELOAD, "Reload plugin configuration", PermissionDefault.FALSE),
                new Permission(CMD_UNINSTALL, "Remove every UI-* plugin JAR (/ui uninstall) — destructive, also gated by the uninstall access list and sudo mode", PermissionDefault.FALSE),
                new Permission(CMD_PLUGIN, "Manage other plugins", PermissionDefault.FALSE),
                new Permission(CMD_PLUGINS, "List plugins", PermissionDefault.FALSE),
                new Permission(CMD_ADDONS, "Manage UltimateImprovements addons (/ui addon)", PermissionDefault.FALSE),
                new Permission(CMD_HELP, "Show command help", PermissionDefault.TRUE),
                new Permission(CMD_CONFIG_REGEN, "Regenerate per-addon configs (/ui config regen) — destructive, also gated by config.commands.enabled", PermissionDefault.FALSE),
                new Permission(CMD_CONFIG_RESET, "Reset per-addon configs to bundled defaults (/ui config reset <addon|all>) — destructive, also gated by config.commands.enabled", PermissionDefault.FALSE),
                new Permission(CMD_LANGUAGE, "View or switch the UI language (/ui language status|set)", PermissionDefault.TRUE),

                // ── Commands: player ──
                new Permission(CMD_HOME, "Teleport to your home", PermissionDefault.FALSE),
                new Permission(CMD_SETHOME, "Set your home", PermissionDefault.FALSE),
                new Permission(CMD_DELHOME, "Delete your home", PermissionDefault.FALSE),
                new Permission(CMD_LISTHOMES, "List your homes", PermissionDefault.FALSE),
                new Permission(CMD_HOME_LIST_OTHER, "List other players' homes (/ui home list <player>, with a warning)", PermissionDefault.FALSE),
                new Permission(CMD_HOME_DELETE_OTHER, "Delete other players' homes (/ui home delete <player> <name>, with confirmation)", PermissionDefault.FALSE),
                new Permission(CMD_WARP, "Use the /ui warp command tree", PermissionDefault.TRUE),
                new Permission(CMD_WARP_CREATE, "Create and update your own warps (/ui warp create)", PermissionDefault.TRUE),
                new Permission(CMD_WARP_CREATE_OTHER, "Override a warp owned by another player (/ui warp create, with confirmation)", PermissionDefault.FALSE),
                new Permission(CMD_WARP_DELETE, "Delete your own warps (/ui warp delete)", PermissionDefault.TRUE),
                new Permission(CMD_WARP_DELETE_OTHER, "Delete another player's warp (/ui warp delete, with confirmation)", PermissionDefault.FALSE),
                new Permission(CMD_WARP_DELETE_ALL, "Delete every warp on the server (/ui warp delete all, with confirmation)", PermissionDefault.FALSE),
                new Permission(CMD_WARP_RENAME, "Rename your own warps (/ui warp rename)", PermissionDefault.TRUE),
                new Permission(CMD_WARP_RENAME_OTHER, "Rename another player's warp (/ui warp rename, with confirmation)", PermissionDefault.FALSE),
                new Permission(CMD_WARP_TELEPORT, "Teleport to your own warps (/ui warp teleport)", PermissionDefault.TRUE),
                new Permission(CMD_WARP_TELEPORT_OTHER, "Teleport to another player's warp (/ui warp teleport)", PermissionDefault.FALSE),
                new Permission(CMD_WARP_INFO, "View info of your own warps (/ui warp info)", PermissionDefault.TRUE),
                new Permission(CMD_WARP_INFO_OTHER, "View info of another player's warps (/ui warp info)", PermissionDefault.FALSE),
                new Permission(CMD_WARP_LIST, "List your own warps (/ui warp list)", PermissionDefault.TRUE),
                new Permission(CMD_WARP_LIST_OTHER, "List other players' warps in /ui warp list", PermissionDefault.FALSE),
                new Permission(CMD_SPAWN, "Teleport to spawn", PermissionDefault.FALSE),
                new Permission(CMD_SETSPAWN, "Set the spawn point", PermissionDefault.FALSE),
                new Permission(CMD_SPAWN_DELETE, "Delete the server spawn point (/ui spawn delete)", PermissionDefault.OP),
                new Permission(CMD_FLY, "Toggle flight for yourself", PermissionDefault.FALSE),
                new Permission(CMD_FLY_OTHER, "Toggle flight for other players", PermissionDefault.FALSE),
                new Permission(CMD_FLYSPEED, "Set fly speed", PermissionDefault.FALSE),
                new Permission(CMD_GOD, "Toggle god mode for yourself", PermissionDefault.FALSE),
                new Permission(CMD_GOD_OTHER, "Toggle god mode for other players", PermissionDefault.FALSE),
                new Permission(CMD_HEAL, "Heal yourself", PermissionDefault.FALSE),
                new Permission(CMD_FEED, "Feed yourself", PermissionDefault.FALSE),
                new Permission(CMD_SHOWSPEED, "Toggle the minecart speed display (/ui showspeed <on|off>)", PermissionDefault.FALSE),
                new Permission(CMD_BOSSBAR, "Show or hide your BossBar (/ui bossbar <on|off>)", PermissionDefault.TRUE),
                new Permission(CMD_SCOREBOARD, "Show or hide your scoreboard (/ui scoreboard <on|off>)", PermissionDefault.TRUE),
                new Permission(CMD_SCOREBOARDNICK, "Set your custom scoreboard nickname (/ui scoreboardnick <text>)", PermissionDefault.TRUE),
                new Permission(SCOREBOARDNICK_TOGGLE, "Switch your scoreboard nickname on or off (/ui scoreboardnick on|off)", PermissionDefault.TRUE),
                new Permission(SCOREBOARDNICK_OTHERS, "Set or toggle another player's scoreboard nickname", PermissionDefault.FALSE),
                new Permission(SCOREBOARDNICK_BYPASS_FILTER, "Bypass the whole scoreboard-nickname forbidden-syntax filter (wildcard + regex)", PermissionDefault.FALSE),
                new Permission(SCOREBOARDNICK_BYPASS_WILDCARD, "Bypass only the wildcard section of the scoreboard-nickname filter", PermissionDefault.FALSE),
                new Permission(SCOREBOARDNICK_BYPASS_REGEX, "Bypass only the regex section of the scoreboard-nickname filter", PermissionDefault.FALSE),
                new Permission(SCOREBOARDNICK_BYPASS_LENGTH, "Bypass both scoreboard-nickname length limits (min and max)", PermissionDefault.FALSE),
                new Permission(SCOREBOARDNICK_BYPASS_LENGTH_MIN, "Bypass only the minimum scoreboard-nickname length", PermissionDefault.FALSE),
                new Permission(SCOREBOARDNICK_BYPASS_LENGTH_MAX, "Bypass only the maximum scoreboard-nickname length", PermissionDefault.FALSE),
                new Permission(CMD_PINGSOUND, "Toggle the chat ping sound (/ui pingsound <on|off>)", PermissionDefault.TRUE),
                new Permission(BREAKER_USE, "Damage and break ANY configured unbreakable block", PermissionDefault.FALSE),
                new Permission(BREAKER_USE_BLOCK + "<material>", "Damage and break ONLY this configured unbreakable block (e.g. ui.breaker.use.bedrock)", PermissionDefault.FALSE),
                new Permission(BREAKER_BYPASS_TIER, "Ignore the unbreakable breaker min_tool_tier gate (any tool incl. hand deals full damage)", PermissionDefault.FALSE),
                new Permission(FIREBALL_USE, "Shoot a fireball with a vanilla Fire Charge (right-click in the air)", PermissionDefault.FALSE),
                new Permission(CMD_WIRELESSBIND, "Wireless redstone bind mode and link status (/ui wirelessbind on|off|status)", PermissionDefault.FALSE),
                new Permission(CMD_CRAFTRECIPE, "Free-craft any recipe without resources (/ui craftrecipe)", PermissionDefault.OP),
                new Permission(CMD_VANISH, "Vanish players", PermissionDefault.FALSE),
                new Permission(CMD_UNLOCK, "Unlock books and signs", PermissionDefault.FALSE),
                new Permission(CMD_SUICIDE, "Kill yourself (with confirmation)", PermissionDefault.FALSE),
                new Permission(CMD_FORCESUICIDE, "Force another player to suicide", PermissionDefault.FALSE),
                new Permission(CMD_FORCEOP, "Use the fake /forceop troll command (cosmetic op grant; harmless unless troll.forceop.grant_real_op is on, then it is a privilege escalation)", PermissionDefault.OP),
                new Permission(CMD_CRASH, "Use the fake /crash troll command (packet blackout + kick; takes the server down when troll.crash.real_shutdown is on)", PermissionDefault.OP),
                new Permission(CMD_EXPSPLIT, "Split your XP into an XP bottle (/ui expsplit)", PermissionDefault.TRUE),
                new Permission(CMD_EXPSPLIT_MAXLEVEL, "Limit /ui expsplit to a maximum number of levels (-l <lvl>)", PermissionDefault.TRUE),
                new Permission(CMD_EXPSPLIT_OTHERS, "Split another player's XP into their inventory (/ui expsplit -t <player>)", PermissionDefault.OP),
                new Permission(CMD_EXPSPLIT_OTHERS_ALL, "Split every online player's XP into their inventories (/ui expsplit -t all)", PermissionDefault.OP),
                new Permission(CMD_NEAR, "List players nearby", PermissionDefault.OP),
                new Permission(CMD_RTP, "Random teleport", PermissionDefault.OP),
                new Permission(CMD_RTP_OTHER, "Random teleport another player", PermissionDefault.OP),
                new Permission(CMD_RTP_BYPASSCOOLDOWN, "Bypass random teleport cooldown", PermissionDefault.OP),
                new Permission(CMD_ASKPOS, "Request player coordinates", PermissionDefault.FALSE),
                new Permission(CMD_GETPOS, "Get a player's coordinates", PermissionDefault.FALSE),
                new Permission(CMD_SHAREPOS, "Share your coordinates in chat (confirmation dialog)", PermissionDefault.TRUE),
                new Permission(CMD_MSG, "Send private messages (/ui msg)", PermissionDefault.TRUE),
                new Permission(CMD_TURRET, "Configure end crystal turrets", PermissionDefault.TRUE),

                // ── Commands: moderation ──
                new Permission(CMD_PUNISH, "Use punish commands", PermissionDefault.FALSE),
                new Permission(CMD_PUNISH_KICK, "Kick players", PermissionDefault.FALSE),
                new Permission(CMD_PUNISH_BAN, "Ban players", PermissionDefault.FALSE),
                new Permission(CMD_PUNISH_MUTE, "Mute players", PermissionDefault.FALSE),
                new Permission(CMD_PUNISH_WARN, "Warn players", PermissionDefault.FALSE),
                new Permission(CMD_PUNISH_BLOCK, "Block players (modal dialog lock, also granted by ui.command.punish.ban)", PermissionDefault.FALSE),
                new Permission(CMD_PUNISH_CRASH, "Crash a player's client", PermissionDefault.FALSE),
                new Permission(CMD_PUNISH_LISTWARNS_SELF, "View your own warnings", PermissionDefault.FALSE),
                new Permission(CMD_PUNISH_LISTWARNS_OTHER, "View other players' warnings", PermissionDefault.FALSE),
                new Permission(CMD_LOGS, "Use the unified /ui logs command", PermissionDefault.OP),
                new Permission(CMD_LOGS_CONFIRM, "Confirm a pending /ui logs purge", PermissionDefault.OP),
                new Permission(CMD_LOGS_CANCEL, "Cancel a pending /ui logs purge", PermissionDefault.OP),
                new Permission(CMD_LOGS_CMD_VIEW, "View command logs (/ui logs cmd view)", PermissionDefault.OP),
                new Permission(CMD_LOGS_CMD_EXPORT, "Export command logs (/ui logs cmd export)", PermissionDefault.OP),
                new Permission(CMD_LOGS_CMD_PURGE, "Purge command logs (/ui logs cmd purge)", PermissionDefault.OP),
                new Permission(CMD_LOGS_CTP_VIEW, "View creative-tab logs (/ui logs ctp view)", PermissionDefault.OP),
                new Permission(CMD_LOGS_CTP_EXPORT, "Export creative-tab logs (/ui logs ctp export)", PermissionDefault.OP),
                new Permission(CMD_LOGS_CTP_PURGE, "Purge creative-tab logs (/ui logs ctp purge)", PermissionDefault.OP),
                new Permission(CMD_LOGS_DEATH_VIEW, "View death logs (/ui logs death view)", PermissionDefault.OP),
                new Permission(CMD_LOGS_DEATH_EXPORT, "Export death logs (/ui logs death export)", PermissionDefault.OP),
                new Permission(CMD_LOGS_DEATH_PURGE, "Purge death logs (/ui logs death purge)", PermissionDefault.OP),
                new Permission(CMD_LOGS_XRAY_VIEW, "View xray logs (/ui logs xray view)", PermissionDefault.OP),
                new Permission(CMD_LOGS_XRAY_EXPORT, "Export xray logs (/ui logs xray export)", PermissionDefault.OP),
                new Permission(CMD_LOGS_XRAY_PURGE, "Purge xray logs (/ui logs xray purge)", PermissionDefault.OP),
                new Permission(CMD_LOGS_PUNISH_VIEW, "View punishment logs (/ui logs punish view)", PermissionDefault.OP),
                new Permission(CMD_LOGS_PUNISH_EXPORT, "Export punishment logs (/ui logs punish export)", PermissionDefault.OP),
                new Permission(CMD_LOGS_PUNISH_PURGE, "Purge punishment logs (/ui logs punish purge)", PermissionDefault.OP),
                new Permission(CMD_PUNISH_PARDON, "Use the unified pardon command (/ui punish pardon)", PermissionDefault.FALSE),
                new Permission(CMD_PUNISH_PARDON_UNBAN, "Pardon bans (/ui punish pardon ban)", PermissionDefault.FALSE),
                new Permission(CMD_PUNISH_PARDON_UNMUTE, "Pardon mutes (/ui punish pardon mute)", PermissionDefault.FALSE),
                new Permission(CMD_PUNISH_PARDON_UNBLOCK, "Pardon blocks (/ui punish pardon block)", PermissionDefault.FALSE),
                new Permission(CMD_PUNISH_PARDON_UNWARN, "Pardon warnings (/ui punish pardon warn)", PermissionDefault.FALSE),
                new Permission(CMD_PUNISH_PARDON_MASS, "Pardon every online player at once (/ui punish pardon <type> all)", PermissionDefault.FALSE),
                new Permission(CMD_PUNISH_PARDON_CONFIRM, "Confirm batches above punish.pardon.confirm_threshold", PermissionDefault.FALSE),
                new Permission(CMD_INVSEE, "View player inventories (online and offline)", PermissionDefault.OP),
                new Permission(CMD_ENDERSEE, "View player ender chests (online and offline)", PermissionDefault.OP),
                new Permission(CMD_INV_EDIT, "Edit offline player inventories (with backup)", PermissionDefault.FALSE),
                new Permission(CMD_OPLIST, "View the operator list (paginated)", PermissionDefault.FALSE),
                new Permission(CMD_OP, "Grant operator status (/ui op; also the sudo gate for vanilla /op, which itself uses minecraft.command.op)", PermissionDefault.OP),
                new Permission(CMD_DEOP, "Revoke operator status (/ui deop; also the sudo gate for vanilla /deop, which itself uses minecraft.command.deop)", PermissionDefault.OP),
                new Permission(CMD_OPSELF, "Request operator status for yourself (/ui opself) — safe by default: OP is only granted after the console confirms the request (/ui opself confirm)", PermissionDefault.TRUE),
                new Permission(CMD_OPSELF_BYPASSCOOLDOWN, "Bypass the /ui opself request cooldown", PermissionDefault.FALSE),
                new Permission(CMD_BROADCAST, "Broadcast a message to the server", PermissionDefault.FALSE),
                new Permission(CMD_CLEAR_CHAT, "Clear the chat window (/ui clear chat <player|all>)", PermissionDefault.FALSE),
                new Permission(CMD_CLEAR_ATTRIBUTES, "Reset entity attributes to base values (/ui clear attributes)", PermissionDefault.FALSE),
                new Permission(CMD_EXECCHAT, "Send a chat message or run a command as another player", PermissionDefault.FALSE),
                new Permission(CMD_BLACKLIST, "Manage the blacklist", PermissionDefault.FALSE),
                new Permission(CMD_OPWHITELIST, "Manage the operator whitelist", PermissionDefault.FALSE),
                new Permission(CMD_OPBLACKLIST, "Manage the operator blacklist", PermissionDefault.FALSE),
                new Permission(CMD_WHITELIST, "Manage the whitelist", PermissionDefault.FALSE),
                new Permission(CMD_LISTSTATUS, "View your own whitelist/blacklist status and pending timers (/ui liststatus)", PermissionDefault.TRUE),
                new Permission(CMD_LISTSTATUS_OTHER, "View another player's whitelist/blacklist status (/ui liststatus <list> <player>)", PermissionDefault.OP),
                new Permission(CMD_OPLISTSTATUS, "View your own OP whitelist/blacklist status and pending timers (/ui opliststatus)", PermissionDefault.TRUE),
                new Permission(CMD_OPLISTSTATUS_OTHER, "View another player's OP whitelist/blacklist status (/ui opliststatus <list> <player>)", PermissionDefault.OP),
                new Permission(CMD_MAINTENANCE, "Toggle maintenance mode", PermissionDefault.FALSE),
                new Permission(CMD_CONSOLE, "Control the console lockdown (/ui console lockdown) — emergency console lockout; deliberately NOT granted by default (no OP, no wildcard implication)", PermissionDefault.FALSE),
                new Permission(CMD_LOCKDOWN, "Control the server lockdown (/ui lockdown) — emergency new-connections lockout; deliberately NOT granted by default (no OP, no wildcard implication)", PermissionDefault.FALSE),
                new Permission(CMD_STRESSTEST, "Run server benchmarks (/ui stresstest start|stop) — generates real load, run only when the server may tolerate it; deliberately NOT granted by default (no OP, no wildcard implication)", PermissionDefault.FALSE),
                new Permission(CMD_CHECK, "Check players", PermissionDefault.FALSE),
                new Permission(CMD_ANTICHEAT, "View anti-cheat statistics (/ui anticheat)", PermissionDefault.FALSE),
                new Permission(CMD_PROTECTION, "Manage protection blocks", PermissionDefault.FALSE),
                new Permission(CMD_CMDLOG, "Use the player command logger (/ui logs cmd …)", PermissionDefault.OP),
                new Permission(CMD_CMDLOG_TOGGLE, "Switch the command logger on/off at runtime (/ui logs cmd on|off)", PermissionDefault.OP),
                new Permission(CMD_CMDLOG_STATUS, "Show command logger state and statistics (/ui logs cmd status)", PermissionDefault.OP),
                new Permission(CMD_CMDLOG_LIST, "Show the command logger watch list (/ui logs cmd list)", PermissionDefault.OP),
                new Permission(CMD_CMDLOG_TARGET, "Choose where command logs go (/ui logs cmd target console|admins|both)", PermissionDefault.OP),
                new Permission(CMD_CMDLOG_MODE, "Choose the command logger list mode (/ui logs cmd mode whitelist|blacklist)", PermissionDefault.OP),
                new Permission(CMD_CMDLOG_ADD, "Add players to the command logger watch list (/ui logs cmd add)", PermissionDefault.OP),
                new Permission(CMD_CMDLOG_ADD_SELF, "Watch your own commands (/ui logs cmd add <yourself>)", PermissionDefault.OP),
                new Permission(CMD_CMDLOG_ADD_OTHER, "Watch another player's commands (/ui logs cmd add <player>)", PermissionDefault.OP),
                new Permission(CMD_CMDLOG_ADD_ALL, "Watch every online player's commands (/ui logs cmd add all)", PermissionDefault.OP),
                new Permission(CMD_CMDLOG_REMOVE, "Remove players from the command logger watch list (/ui logs cmd remove)", PermissionDefault.OP),
                new Permission(CMD_CMDLOG_REMOVE_SELF, "Stop watching your own commands (/ui logs cmd remove <yourself>)", PermissionDefault.OP),
                new Permission(CMD_CMDLOG_REMOVE_OTHER, "Stop watching another player's commands (/ui logs cmd remove <player>)", PermissionDefault.OP),
                new Permission(CMD_CMDLOG_REMOVE_ALL, "Clear the command logger watch list (/ui logs cmd remove all)", PermissionDefault.OP),
                new Permission(CMDLOG_RECEIVE, "Receive command logs when the target is admins or both", PermissionDefault.OP),
                new Permission(CMD_DEATHLOG, "Use the watched-player death logger (/ui logs death …)", PermissionDefault.OP),
                new Permission(CMD_DEATHLOG_TOGGLE, "Switch the death logger on/off at runtime (/ui logs death on|off)", PermissionDefault.OP),
                new Permission(CMD_DEATHLOG_STATUS, "Show death logger state and statistics (/ui logs death status)", PermissionDefault.OP),
                new Permission(CMD_DEATHLOG_LIST, "Show the death logger watch list (/ui logs death list)", PermissionDefault.OP),
                new Permission(CMD_DEATHLOG_TARGET, "Choose where death logs go (/ui logs death target console|admins|both)", PermissionDefault.OP),
                new Permission(CMD_DEATHLOG_MODE, "Choose the death logger list mode (/ui logs death mode whitelist|blacklist)", PermissionDefault.OP),
                new Permission(CMD_DEATHLOG_ADD, "Add players to the death logger watch list (/ui logs death add)", PermissionDefault.OP),
                new Permission(CMD_DEATHLOG_ADD_SELF, "Watch your own deaths (/ui logs death add <yourself>)", PermissionDefault.OP),
                new Permission(CMD_DEATHLOG_ADD_OTHER, "Watch another player's deaths (/ui logs death add <player>)", PermissionDefault.OP),
                new Permission(CMD_DEATHLOG_ADD_ALL, "Watch every online player's deaths (/ui logs death add all)", PermissionDefault.OP),
                new Permission(CMD_DEATHLOG_REMOVE, "Remove players from the death logger watch list (/ui logs death remove)", PermissionDefault.OP),
                new Permission(CMD_DEATHLOG_REMOVE_SELF, "Stop watching your own deaths (/ui logs death remove <yourself>)", PermissionDefault.OP),
                new Permission(CMD_DEATHLOG_REMOVE_OTHER, "Stop watching another player's deaths (/ui logs death remove <player>)", PermissionDefault.OP),
                new Permission(CMD_DEATHLOG_REMOVE_ALL, "Clear the death logger watch list (/ui logs death remove all)", PermissionDefault.OP),
                new Permission(DEATHLOG_RECEIVE, "Receive death logs when the target is admins or both", PermissionDefault.OP),
                new Permission(CMD_XRAYLOG, "Use the xray ore mining logger (/ui logs xray …)", PermissionDefault.OP),
                new Permission(CMD_XRAYLOG_TOGGLE, "Switch the xray mining logger on/off at runtime (/ui logs xray on|off)", PermissionDefault.OP),
                new Permission(CMD_XRAYLOG_STATUS, "Show xray mining logger state and statistics (/ui logs xray status)", PermissionDefault.OP),
                new Permission(CMD_XRAYLOG_LIST, "Show the xray mining logger watch list (/ui logs xray list)", PermissionDefault.OP),
                new Permission(CMD_XRAYLOG_TARGET, "Choose where xray mining logs go (/ui logs xray target console|admins|both)", PermissionDefault.OP),
                new Permission(CMD_XRAYLOG_MODE, "Choose the xray mining logger list mode (/ui logs xray mode whitelist|blacklist)", PermissionDefault.OP),
                new Permission(CMD_XRAYLOG_ADD, "Add players to the xray mining logger watch list (/ui logs xray add)", PermissionDefault.OP),
                new Permission(CMD_XRAYLOG_ADD_SELF, "Watch your own ore mining sessions (/ui logs xray add <yourself>)", PermissionDefault.OP),
                new Permission(CMD_XRAYLOG_ADD_OTHER, "Watch another player's ore mining sessions (/ui logs xray add <player>)", PermissionDefault.OP),
                new Permission(CMD_XRAYLOG_ADD_ALL, "Watch every online player's ore mining sessions (/ui logs xray add all)", PermissionDefault.OP),
                new Permission(CMD_XRAYLOG_REMOVE, "Remove players from the xray mining logger watch list (/ui logs xray remove)", PermissionDefault.OP),
                new Permission(CMD_XRAYLOG_REMOVE_SELF, "Stop watching your own ore mining sessions (/ui logs xray remove <yourself>)", PermissionDefault.OP),
                new Permission(CMD_XRAYLOG_REMOVE_OTHER, "Stop watching another player's ore mining sessions (/ui logs xray remove <player>)", PermissionDefault.OP),
                new Permission(CMD_XRAYLOG_REMOVE_ALL, "Clear the xray mining logger watch list (/ui logs xray remove all)", PermissionDefault.OP),
                new Permission(XRAYLOG_RECEIVE, "Receive xray mining logs when the target is admins or both", PermissionDefault.OP),
                new Permission(CMD_CMDBLOCK, "Use the command-block control tool (/ui cmdblock)", PermissionDefault.OP),
                new Permission(CMD_CMDBLOCK_LIST, "List active command blocks (/ui cmdblock list)", PermissionDefault.OP),
                new Permission(CMD_CMDBLOCK_STATUS, "Show command-block breaker and pending-deletion status (/ui cmdblock status)", PermissionDefault.OP),
                new Permission(CMD_CMDBLOCK_BREAKER, "Turn the command-block breaker on/off, now or on a timer (/ui cmdblock breaker)", PermissionDefault.OP),
                new Permission(CMD_CMDBLOCK_DELETE_ONE, "Delete one command block from the active list (/ui cmdblock delete #N)", PermissionDefault.OP),
                new Permission(CMD_CMDBLOCK_DELETE_ALL, "Delete every active command block, with confirmation (/ui cmdblock delete all)", PermissionDefault.OP),
                new Permission(CMD_HOLOGRAMS, "Use the hologram manager (/ui holograms)", PermissionDefault.OP),
                new Permission(CMD_HOLOGRAMS_CREATE, "Create holograms (/ui holograms create)", PermissionDefault.OP),
                new Permission(CMD_HOLOGRAMS_LIST, "List holograms with clickable teleport (/ui holograms list)", PermissionDefault.OP),
                new Permission(CMD_HOLOGRAMS_REMOVE, "Remove holograms (/ui holograms remove)", PermissionDefault.OP),
                new Permission(CMD_HOLOGRAMS_MODIFY, "Modify hologram lines, parameters and location (/ui holograms modify)", PermissionDefault.OP),
                new Permission(CMD_CTPLOG, "Use the creative-tab packet logger (/ui logs ctp …)", PermissionDefault.OP),
                new Permission(CMD_CTPLOG_TOGGLE, "Switch the creative-tab packet logger on/off at runtime (/ui logs ctp on|off)", PermissionDefault.OP),
                new Permission(CMD_CTPLOG_STATUS, "Show creative-tab packet logger state and statistics (/ui logs ctp status)", PermissionDefault.OP),
                new Permission(CMD_CTPLOG_LIST, "Show the creative-tab packet logger watch list (/ui logs ctp list)", PermissionDefault.OP),
                new Permission(CMD_CTPLOG_TARGET, "Choose where creative-tab packet logs go (/ui logs ctp target console|admins|both)", PermissionDefault.OP),
                new Permission(CMD_CTPLOG_MODE, "Choose the creative-tab packet logger list mode (/ui logs ctp mode whitelist|blacklist)", PermissionDefault.OP),
                new Permission(CMD_CTPLOG_ADD, "Add players to the creative-tab packet logger watch list (/ui logs ctp add)", PermissionDefault.OP),
                new Permission(CMD_CTPLOG_ADD_SELF, "Watch your own creative-tab packets (/ui logs ctp add <yourself>)", PermissionDefault.OP),
                new Permission(CMD_CTPLOG_ADD_OTHER, "Watch another player's creative-tab packets (/ui logs ctp add <player>)", PermissionDefault.OP),
                new Permission(CMD_CTPLOG_ADD_ALL, "Watch every online player's creative-tab packets (/ui logs ctp add all)", PermissionDefault.OP),
                new Permission(CMD_CTPLOG_REMOVE, "Remove players from the creative-tab packet logger watch list (/ui logs ctp remove)", PermissionDefault.OP),
                new Permission(CMD_CTPLOG_REMOVE_SELF, "Stop watching your own creative-tab packets (/ui logs ctp remove <yourself>)", PermissionDefault.OP),
                new Permission(CMD_CTPLOG_REMOVE_OTHER, "Stop watching another player's creative-tab packets (/ui logs ctp remove <player>)", PermissionDefault.OP),
                new Permission(CMD_CTPLOG_REMOVE_ALL, "Clear the creative-tab packet logger watch list (/ui logs ctp remove all)", PermissionDefault.OP),
                new Permission(CTPLOG_RECEIVE, "Receive creative-tab packet logs when the target is admins or both", PermissionDefault.OP),
                new Permission(CMD_PUNISHLOG, "Use the punishment logger (/ui logs punish …)", PermissionDefault.OP),
                new Permission(CMD_PUNISHLOG_TOGGLE, "Switch the punishment logger on/off at runtime (/ui logs punish on|off)", PermissionDefault.OP),
                new Permission(CMD_PUNISHLOG_STATUS, "Show punishment logger state and statistics (/ui logs punish status)", PermissionDefault.OP),
                new Permission(CMD_PUNISHLOG_LIST, "Show the punishment logger watch list (/ui logs punish list)", PermissionDefault.OP),
                new Permission(CMD_PUNISHLOG_TARGET, "Choose where punishment logs go (/ui logs punish target console|admins|both)", PermissionDefault.OP),
                new Permission(CMD_PUNISHLOG_MODE, "Choose the punishment logger list mode (/ui logs punish mode whitelist|blacklist)", PermissionDefault.OP),
                new Permission(CMD_PUNISHLOG_ADD, "Add players to the punishment logger watch list (/ui logs punish add)", PermissionDefault.OP),
                new Permission(CMD_PUNISHLOG_ADD_SELF, "Add yourself to the punishment logger watch list (/ui logs punish add <yourself>)", PermissionDefault.OP),
                new Permission(CMD_PUNISHLOG_ADD_OTHER, "Add another player to the punishment logger watch list (/ui logs punish add <player>)", PermissionDefault.OP),
                new Permission(CMD_PUNISHLOG_ADD_ALL, "Add every online player to the punishment logger watch list (/ui logs punish add all)", PermissionDefault.OP),
                new Permission(CMD_PUNISHLOG_REMOVE, "Remove players from the punishment logger watch list (/ui logs punish remove)", PermissionDefault.OP),
                new Permission(CMD_PUNISHLOG_REMOVE_SELF, "Remove yourself from the punishment logger watch list (/ui logs punish remove <yourself>)", PermissionDefault.OP),
                new Permission(CMD_PUNISHLOG_REMOVE_OTHER, "Remove another player from the punishment logger watch list (/ui logs punish remove <player>)", PermissionDefault.OP),
                new Permission(CMD_PUNISHLOG_REMOVE_ALL, "Clear the punishment logger watch list (/ui logs punish remove all)", PermissionDefault.OP),
                new Permission(PUNISHLOG_RECEIVE, "Receive punishment logs when the target is admins or both", PermissionDefault.OP),
                new Permission(CMD_MENU, "Open the admin menu", PermissionDefault.FALSE),
                new Permission(CMD_REPORT, "Report a player", PermissionDefault.FALSE),
                new Permission(CMD_REPORTS, "View reports", PermissionDefault.FALSE),
                new Permission(CMD_REPSTATUS, "Check your report status", PermissionDefault.FALSE),
                new Permission(CMD_MODREPORT, "File a mod report", PermissionDefault.FALSE),
                new Permission(CMD_AI, "Use the AI assistant command tree (/ui ai)", PermissionDefault.FALSE),
                new Permission(CMD_AI_TRIGGER, "Trigger an AI server inspection (/ui ai trigger)", PermissionDefault.FALSE),
                new Permission(CMD_AI_PRIVATE, "Send a private request to the AI assistant (/ui ai private <message>)", PermissionDefault.FALSE),
                new Permission(CMD_AI_BREAKER, "Control the AI kill switch (/ui ai breaker status|on|off|on-temp|off-temp)", PermissionDefault.FALSE),
                new Permission(CMD_AI_STATUS, "Inspect AI limits, player cooldowns and breaker state (/ui ai status)", PermissionDefault.FALSE),
                new Permission(CMD_AI_BLOCK, "Manage AI usage blocks (/ui ai block list|unblock)", PermissionDefault.FALSE),
                new Permission(CMD_AI_TRUSTED, "Manage the AI trusted players list (/ui ai trusted list|add|remove|clear)", PermissionDefault.FALSE),
                new Permission(CMD_AI_APPEAL, "Appeal an active AI usage block (/ui ai block appeal <message>)", PermissionDefault.TRUE),
                new Permission(AI_ERRORS, "Receive AI error messages", PermissionDefault.OP),
                new Permission(AI_CHAT, "Talk to the AI assistant from public chat using a trigger word", PermissionDefault.TRUE),
                new Permission(CMD_AI_CONSOLE, "Allow the AI assistant to run console commands for this sender", PermissionDefault.OP),
                new Permission(CMD_AI_TERMINAL, "Allow the AI assistant to run host terminal commands for this sender", PermissionDefault.FALSE),

                // ── Commands: economy and system ──
                new Permission(CMD_MONEY, "Manage player balances", PermissionDefault.FALSE),
                new Permission(CMD_AUTH, "Authentication commands", PermissionDefault.FALSE),
                new Permission(CMD_AUTH_FORCELOGIN, "Force a player to log in", PermissionDefault.FALSE),
                new Permission(CMD_AUTH_RESETAUTH, "Reset a player's authentication", PermissionDefault.FALSE),
                new Permission(CMD_AUTH_DELSESSION, "Delete a player's session", PermissionDefault.FALSE),
                new Permission(CMD_AUTH_CHANGEPASSWORD_SELF, "Change your own password (/ui auth changepassword self)", PermissionDefault.TRUE),
                new Permission(CMD_AUTH_CHANGEPASSWORD_OTHER, "Change another player's password (/ui auth changepassword other)", PermissionDefault.OP),
                new Permission(CMD_AUTH_WHITELIST, "View the commands allowed before login (/ui auth whitelist)", PermissionDefault.TRUE),
                new Permission(CMD_CODEPANE, "Use the code panel", PermissionDefault.FALSE),
                new Permission(CMD_CODEPANE_KEY, "Manage code panel keys", PermissionDefault.FALSE),
                new Permission(CMD_CODEPANE_KEY_ADD, "Add code panel keys", PermissionDefault.FALSE),
                new Permission(CMD_CODEPANE_KEY_LIST, "List code panel keys", PermissionDefault.FALSE),
                new Permission(CMD_CODEPANE_KEY_REMOVE, "Remove code panel keys", PermissionDefault.FALSE),
                new Permission(CMD_CODEPANE_KEY_MODIFY, "Modify code panel keys", PermissionDefault.FALSE),
                new Permission(CMD_CHANGEDIMMENSION, "Teleport between dimensions (/ui changedimmension)", PermissionDefault.FALSE),
                new Permission(CMD_CHANGEDIMMENSION_ALL, "Teleport to any dimension world (/ui changedimmension)", PermissionDefault.FALSE),
                new Permission(CMD_KIT, "Use the kit system (/ui kit list)", PermissionDefault.FALSE),
                new Permission(CMD_KIT_GIVE, "Give kits to yourself (/ui kit give)", PermissionDefault.FALSE),
                new Permission(CMD_KIT_GIVE_OTHER, "Give kits to other players (non-empty recipient field)", PermissionDefault.FALSE),
                new Permission(CMD_KIT_GIVE_FORCE, "Force-give/export kits, overwriting occupied slots (-f)", PermissionDefault.FALSE),
                new Permission(CMD_KIT_CREATE, "Create kits (/ui kit create)", PermissionDefault.FALSE),
                new Permission(CMD_KIT_RENAME, "Rename kits (/ui kit rename)", PermissionDefault.FALSE),
                new Permission(CMD_KIT_DELETE, "Delete kits (/ui kit delete)", PermissionDefault.FALSE),
                new Permission(CMD_KIT_IMPORT, "Import a shulker box into a kit (/ui kit import)", PermissionDefault.FALSE),
                new Permission(CMD_KIT_EXPORT, "Export a kit into a shulker box (/ui kit export)", PermissionDefault.FALSE),
                new Permission(CMD_KIT_COOLDOWN, "Set a kit's cooldown (/ui kit cooldown)", PermissionDefault.FALSE),
                new Permission(CMD_KIT_COOLDOWN_BYPASS, "Ignore kit cooldowns when receiving a kit", PermissionDefault.FALSE),
                new Permission(CMD_KIT_GLOBALCD, "Set a kit's server-wide cooldown (/ui kit globalcd)", PermissionDefault.FALSE),
                new Permission(CMD_KIT_GLOBALCD_BYPASS, "Ignore the server-wide kit cooldown when receiving a kit", PermissionDefault.FALSE),
                new Permission(CMD_KIT_RESETCD, "Reset a player's kit cooldowns (/ui kit resetcd)", PermissionDefault.FALSE),
                new Permission(CMD_KIT_RESETGLOBALCD, "Reset a kit's running global cooldown (/ui kit resetglobalcd)", PermissionDefault.FALSE),
                new Permission(CMD_ITEM, "Use the whole /ui item command tree (umbrella for durability, nbt and view)", PermissionDefault.FALSE),
                new Permission(CMD_ITEM_DURABILITY, "Scale the held item's durability (/ui item durability multiply|divide [raw])", PermissionDefault.FALSE),
                new Permission(CMD_ITEM_NBT, "Edit item data components / NBT (/ui item nbt …)", PermissionDefault.FALSE),
                new Permission(CMD_ITEM_VIEW, "View the full data/NBT of an item (/ui item view <player> [slot]) — read-only, open to everyone", PermissionDefault.TRUE),
                new Permission(CMD_ENCHANT, "Enchant items", PermissionDefault.FALSE),
                new Permission(CMD_TOTEMCHARGE_VIEW, "View totem charges (/ui totemcharge view)", PermissionDefault.OP),
                new Permission(CMD_TOTEMCHARGE_ADD, "Add charge to totems (/ui totemcharge add)", PermissionDefault.OP),
                new Permission(CMD_TOTEMCHARGE_SET, "Set totem charge (/ui totemcharge set)", PermissionDefault.OP),
                new Permission(CMD_TOTEMCHARGE_REMOVE, "Remove charge from totems (/ui totemcharge remove)", PermissionDefault.OP),
                new Permission(CMD_RADIATION, "Use the whole /ui radiation command tree (umbrella for show, add, set, remove, reset and check)", PermissionDefault.OP),
                new Permission(CMD_RADIATION_SHOW, "Enable/disable the admin radiation overlay (/ui radiation show <on|off> <player|all>)", PermissionDefault.OP),
                new Permission(CMD_RADIATION_ADD, "Add radiation to players (/ui radiation add <amount> <player|all>)", PermissionDefault.OP),
                new Permission(CMD_RADIATION_SET, "Override player radiation (/ui radiation set <amount> <player|all>)", PermissionDefault.OP),
                new Permission(CMD_RADIATION_REMOVE, "Remove radiation from players (/ui radiation remove <amount> <player|all>)", PermissionDefault.OP),
                new Permission(CMD_RADIATION_RESET, "Reset player radiation to zero (/ui radiation reset <player|all>)", PermissionDefault.OP),
                new Permission(CMD_RADIATION_CHECK, "Check player radiation (/ui radiation check <player|all>)", PermissionDefault.OP),
                new Permission(CMD_METEOR_SPAWN, "Spawn meteors (/ui meteor spawn)", PermissionDefault.OP),
                new Permission(CMD_METEOR_STATUS, "Show the time until the next meteor (/ui meteor status)", PermissionDefault.TRUE),
                new Permission(CMD_METEOR_SKIP, "Skip the next meteor (/ui meteor skip)", PermissionDefault.OP),
                new Permission(CMD_METEOR_UNSKIP, "Cancel a pending meteor skip (/ui meteor unskip)", PermissionDefault.OP),
                new Permission(CMD_METEOR_RESET, "Reset the meteor spawn timer (/ui meteor reset)", PermissionDefault.OP),
                new Permission(CMD_SCULK_STATUS, "Show sculk growth status (/ui sculk status) — active catalyst count, growth state and world filter", PermissionDefault.FALSE),
                new Permission(CMD_SCULK_START, "Enable sculk growth (/ui sculk start) — the switch is persisted in the database", PermissionDefault.FALSE),
                new Permission(CMD_SCULK_STOP, "Disable sculk growth (/ui sculk stop) — the switch is persisted in the database", PermissionDefault.FALSE),
                new Permission(CMD_SCULK_PURGE, "Purge every pending sculk charge cursor (/ui sculk purge [-l <limit>]) — clears the block-entity load behind a sculk lag spike", PermissionDefault.OP),
                new Permission(CMD_REDSTONE_LIST, "List blocked redstone chunks", PermissionDefault.FALSE),
                new Permission(CMD_POWER_OFF, "Request a server shutdown (/ui stop; also gates vanilla /stop)", PermissionDefault.OP),
                new Permission(CMD_POWER_REBOOT, "Request a server restart (/ui restart; also gates vanilla /restart)", PermissionDefault.OP),
                new Permission(CMD_POWER_UNDO, "Cancel a pending or counting-down shutdown/restart started by another player", PermissionDefault.FALSE),
                new Permission(CMD_AUTORESTART_TOGGLE, "Toggle the automatic scheduled restart (/ui autorestart on|off)", PermissionDefault.OP),
                new Permission(CMD_AUTORESTART_STATUS, "Show the next automatic restart (/ui autorestart status)", PermissionDefault.TRUE),
                new Permission(CMD_AUTORESTART_SKIP, "Skip the next automatic restart (/ui autorestart skip)", PermissionDefault.OP),
                new Permission(CMD_AUTORESTART_UNDOSKIP, "Cancel a pending automatic-restart skip (/ui autorestart undoskip)", PermissionDefault.OP),
                new Permission(CMD_AUTORESTART_RESET, "Reset the automatic-restart timer (/ui autorestart reset)", PermissionDefault.OP),
                new Permission(CMD_NETHERPORTAL_TOGGLE, "Toggle nether portal breaking (/ui netherportal on|off)", PermissionDefault.OP),
                new Permission(CMD_NETHERPORTAL_MODE, "Change the nether portal breaking target (/ui netherportal mode)", PermissionDefault.OP),
                new Permission(CMD_NETHERPORTAL_STATUS, "Show nether portal breaking status (/ui netherportal status)", PermissionDefault.TRUE),
                new Permission(CMD_SUDO, "Use sudo mode commands", PermissionDefault.FALSE),
                new Permission(CMD_UUID, "Look up player UUIDs", PermissionDefault.FALSE),
                new Permission(CMD_SHOWCRAFT, "Show how a recipe is crafted (/ui showcraft <namespace:key>) — ingredients, station and cook parameters", PermissionDefault.OP),
                new Permission(CMD_VOTE, "Use vote commands", PermissionDefault.FALSE),
                new Permission(CMD_VOTE_CREATE, "Create votes", PermissionDefault.FALSE),
                new Permission(CMD_VOTE_CHANGE, "Change votes", PermissionDefault.FALSE),
                new Permission(CMD_VOTE_CHANGE_OTHER, "Change other players' votes", PermissionDefault.FALSE),
                new Permission(CMD_VOTE_DELETE_OTHER, "Delete other players' votes", PermissionDefault.FALSE),
                new Permission(CMD_VOTE_STATS, "View vote statistics", PermissionDefault.FALSE),
                new Permission(CMD_VOTE_BYPASS, "Bypass vote restrictions", PermissionDefault.FALSE),
                new Permission(CMD_PDC, "Manage PersistentDataContainer on items (add/modify/remove/list/clear/container)", PermissionDefault.FALSE),
                new Permission(CMD_CLAN, "Use the clan system (create/disband/manage/home/requests)", PermissionDefault.TRUE),
                new Permission(CMD_CLAN_REMOVE, "Remove any clan by name (admin)", PermissionDefault.FALSE),
                new Permission(CMD_CLAN_HOME_BYPASS, "Bypass the clan home teleport cooldown", PermissionDefault.FALSE),
                new Permission(CMD_SPACE, "Use the space dimension (teleport enter/exit) — OP-only by default: leaving it open to every player was a privilege-abuse vector", PermissionDefault.OP),

                // ── Features and modifiers ──
                new Permission(UI_ALERTS, "Receive server alerts", PermissionDefault.FALSE),
                new Permission(UI_SHOW_BRAND, "Show the server brand", PermissionDefault.FALSE),
                new Permission(UI_SUDO, "Protected by sudo mode (dangerous commands require sudo)", PermissionDefault.FALSE),
                new Permission(UI_ANTICHEAT_BYPASS, "Bypass anti-cheat checks", PermissionDefault.FALSE),
                new Permission(UI_ANTICHEAT_NOTIFY, "Receive anti-cheat notifications", PermissionDefault.FALSE),
                new Permission(UI_CHAT_CUSTOM_BYPASS, "Bypass custom chat formatting", PermissionDefault.FALSE),
                new Permission(UI_CHAT_FILTER_BYPASS, "Bypass the chat filter", PermissionDefault.FALSE),
                new Permission(UI_GMPROTECT_BYPASS, "Bypass game-mode protection", PermissionDefault.FALSE),
                new Permission(UI_CREATIVE_BYPASS, "Bypass creative item validation", PermissionDefault.FALSE),
                new Permission(UI_PACKETGUARD_BYPASS, "Bypass packet guard", PermissionDefault.FALSE),
                new Permission(UI_PLUGIN_HIDE_BYPASS, "See vanilla /version and /help output while the plugin-hide filter is active", PermissionDefault.FALSE),
                new Permission(UI_GSIT_SPIN, "Use /spin while the GSit version-mismatch guard is active (gsit_spin_guard mode 1)", PermissionDefault.FALSE),
                new Permission(UI_BOAT_GUARD_BYPASS, "Enter a boat even when a non-soft block is directly above it (boat seat guard)", PermissionDefault.FALSE),
                new Permission(UI_ENCHANT_AOE_BYPASS, "Bypass AOE enchantment restrictions", PermissionDefault.FALSE),
                new Permission(UI_SCULK_HAZARDS_BYPASS, "Ignore the sculk contact hazards (wither, evoker fangs, slowness, mining fatigue)", PermissionDefault.FALSE),
                new Permission(UI_OVERLOAD_LOGS, "Receive overload logs", PermissionDefault.FALSE),
                new Permission(UI_PUNISH_NOTIFY, "Receive punish notifications", PermissionDefault.FALSE),
                new Permission(UI_PROXY_SERVER, "Access proxy server features", PermissionDefault.FALSE),
                new Permission(UI_TAB_SEE_SPECTATORS, "See spectators in the tab list (within tab.spectator_view_radius)", PermissionDefault.OP),
                new Permission(UI_SERVERLOCKDOWN_BYPASS, "Join while the server lockdown (/ui server lockdown) is active", PermissionDefault.FALSE)
        );
    }
}
