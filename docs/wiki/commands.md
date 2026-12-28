# Commands reference

All primary commands use the \`/ui\` root (also available as \`/ultimateimprovements\`). The current implementation registers a large command tree with dynamic suggestions.

> **Always use \`/ui help\` on the running server as the final authority.** This page groups the main command families, but command availability and arguments can change between releases and may be permission-gated.

## Help and management

| Command | Purpose |
|---|---|
| \`/ui help\` | Paginated command list |
| \`/ui help <page>\` | Open a help page |
| \`/ui help <command>\` | Detailed usage for a command |
| \`/ui help <command> <subcommand>\` | Detailed help for a subcommand |
| \`/ui reload\` | Reload the family's configs, messages and reloadable modules |
| \`/ui modules list\` | Show the hierarchical module tree and current states |
| \`/ui modules enable <path>\` | Enable a registered module by path or name |
| \`/ui modules disable <path>\` | Disable a non-essential module by path or name |
| \`/ui addon list\` | List addon presence/status |
| \`/ui language status\` | Show the current UI language |
| \`/ui language set <lang>\` | Change the UI language (any configured code, e.g. \`en\`, \`ru\`, \`cn\`) |
| \`/ui config regen <UI-Addon.toml>\` | Back up and regenerate a config |
| \`/ui config reset <addon\|all>\` | Back up and reset an addon config |

Module mutations are restricted to operators or senders with the literal \`*\` permission. Essential modules cannot be disabled. Module toggles are runtime actions; they do not edit TOML settings or save a persistent enabled/disabled preference. Use [Runtime module reference](module-reference.md) for path matching, module groups and datapack gates.

## AI assistant

The AI feature lives in the separate **UI-AI** addon and is configured in \`UI-AI.toml\`. It uses an OpenAI-compatible chat-completions endpoint (DeepSeek by default, model \`deepseek-flash\`). The kill switch is **ON by default**, which means the AI is offline until an administrator runs \`/ui ai breaker off\`.

| Command | Purpose |
|---|---|
| \`/ui ai trigger\` | Answer the latest chat message addressed to the assistant (no server audit unless asked) |
| \`/ui ai trigger <message>\` | Ask the assistant a question; the answer is public |
| \`/ui ai private <message>\` | Send a private request from the command sender to the assistant |
| \`/ui ai status\` | Overview: state, API key presence (never the key), API URL and model, global chat limit usage, per-player cooldown, running request, statistics and the breaker's current/pending action |
| \`/ui ai status list [page]\` | Paginated per-player chat cooldowns (5 per page, clickable arrows); each row shows remaining cooldown / full cooldown |
| \`/ui ai breaker status\` | Show the kill switch, the pending timed change and whether the API key/URL are set |
| \`/ui ai breaker on\|off\` | Turn the AI offline/online immediately |
| \`/ui ai breaker on-temp\|off-temp -t <time>\` | Apply the switch for a duration (for example \`10m\`) |
| \`/ui ai breaker on\|off -t <time>\` | Apply the switch after a delay |
| \`/ui ai block list [-p <page>]\` | Paginated list of players blocked from AI usage (5 per page, clickable arrows); each row shows name, remaining time or permanent, and an Unblock button |
| \`/ui ai block unblock -t <target> -r "<reason>"\` | Lift a player's AI usage block; records the unblock and reason in the punishment log |

The assistant also answers public chat without a command: every accepted chat message is scanned for the configured trigger words (\`ai.chat_triggers\`, default \`["ai", "agent", "assistant", "chatai", "minecraftai", "mcai"]\`). A trigger anywhere in the message starts one reply when it is a whole word — \`test ai test\` and \`@agent\` trigger, \`testaitest\` does not. UI-Chat cancels the raw chat event and re-broadcasts accepted lines itself, so UI-Chat reports each accepted line to UI-AI through the core chat bridge; the trigger works with and without the custom chat. Abuse guards are \`ai.chat_permission\` (default \`ui.ai.chat\`, granted by default), the per-player \`ai.chat_cooldown_sec\` (10 s), the global \`ai.chat_max_per_minute\` (6), \`ai.chat_max_message_length\` (400) and one request at a time. Console access is on by default for public requests (\`ai.chat_allow_console\`: trigger-word chat and \`/ui ai trigger\`) and for \`/ui ai private\` (\`ai.private_allow_console\`); the requester still needs \`ai.console_permission\` (default \`ui.ai.console\`, OP only), so a regular player can never run a command through the AI.

The agent can call seven tools, each switchable under \`[ai.tools]\` in \`UI-AI.toml\` (all default \`true\` except \`execute_terminal\`): \`server_status\` (live TPS/MSPT, uptime, players, worlds and recent warnings/errors — only when asked about server health), \`read_chat\`, \`read_logs\`, \`execute_console\`, \`reply\`, \`execute_terminal\` and \`block_ai\`. \`block_ai\` blocks a player's AI usage for \`<N>s|m|h|d\` or \`inf\` (permanent). Its reason parameter is required, accepts MiniMessage tags like the other punishment commands, and is recorded with the block in the punishment log as a \`block\` event (visible in \`/ui logs punish view\` and export); the agent is instructed to warn the player first and to confirm when the player asks to be blocked. The tool description, parameter descriptions and block/unblock log templates are configurable in \`UI-AI.toml\` (\`ai.block_ai_*\`, \`ai.block_unblock_log_*\`). Blocked players get every AI request refused (chat trigger words, \`/ui ai trigger\`, \`/ui ai private\`) with the configurable messages \`ai.block_message_timed\` / \`ai.block_message_permanent\`. \`execute_terminal\` runs host shell commands (PowerShell on Windows, \`/bin/sh -c\` elsewhere) instead of Minecraft console commands; it requires \`ai.tools.execute_terminal = true\`, the matching per-request console switch, \`ai.terminal_permission\` (default \`ui.ai.terminal\`, FALSE), and for players a name in \`ai.tools.execute_terminal_whitelist\` (default empty = nobody). Its command length is capped by \`ai.execute_terminal_limit\` and it is killed after \`ai.execute_terminal_timeout_sec\` (default 15 s). The answer channel follows the request: a public chat trigger answers publicly, a private request answers privately. When the user explicitly asks for a different channel or for both (\`"send it privately"\`, \`"tps me and global"\`), the model calls \`reply\` with \`target\` = \`public\`, \`private\` or \`both\`; a successful \`reply\` suppresses the final message so the same answer is never posted twice. These channel rules are built into UI-AI and also apply to an older \`UI-AI.toml\`.

The final answer is broadcast to online players and the console according to \`ai.broadcast_players\`/\`ai.broadcast_console\`; \`ai.response_permission\` can restrict which players receive it. A private answer goes only to the requester and the console. Errors go to the sender, the console and holders of \`ai.error_permission\` (default \`ui.ai.errors\`).

The public output format is \`<plugin prefix> <ai prefix> <message>\`; private answers use the separate \`ai.private_prefix\` with \`%target%\`. The model's text — the final answer and the \`reply\` tool — may use either Minecraft MiniMessage tags or Markdown; Markdown (bold, italic, strikethrough, code, code blocks, headings, lists, quotes, links, tables) is converted to MiniMessage automatically while existing MiniMessage tags are preserved. Interactive click/hover tags are rendered by default and stripped when \`ai.allow_interactive_tags\` is \`false\`. \`ai.write_chat_limit\` and \`ai.write_private_limit\` cap the text sent by \`reply\`. All prompts and messages are English-only and stored as multi-line values in \`UI-AI.toml\`. Command permissions are \`ui.command.ai.trigger\`, \`ui.command.ai.private\`, \`ui.command.ai.status\` and \`ui.command.ai.breaker\`.

Thinking mode is on by default (\`ai.thinking = true\`, \`ai.thinking_effort = "low"\`). While it is enabled the API ignores \`ai.temperature\` (default \`1.0\`). The model's finished reasoning can be printed with \`ai.thinking_show_console\` (default \`true\`) and \`ai.thinking_show_players\` (default \`false\`); executed tool calls are printed with \`ai.tool_show_console\` and \`ai.tool_show_players\` (both default \`true\`). A public request prints these lines globally, \`/ui ai private\` prints them only to the requester, and both use the normal public/private AI prefixes.

Config regeneration/reset requires the relevant permission, the config-command feature gate and a confirmation step. See [Configuration](configuration.md).

## Plugin management

| Command | Purpose |
|---|---|
| \`/ui uninstall\` | Delete every \`UI-*.jar\` from the plugins directory |
| \`/ui plugin\` | Manage other installed plugins |

\`/ui uninstall\` is disabled by default (\`uninstall.enabled = false\` in \`UI-Other.toml\`) and answers with error \`018\` while off. It needs the special \`ui.command.uninstall\` permission (default \`FALSE\` — neither players nor OPs get it without an explicit permissions-plugin grant) and the \`uninstall.mode\`/\`uninstall.players\` nickname list (whitelist by default). Because \`ui uninstall\` is in \`sudo.dangerous_commands\`, players also need an active sudo session. A restart finishes the removal; on Windows running JARs are locked and are listed for manual deletion after the server stops.

## Authentication

| Command | Purpose |
|---|---|
| \`/ui auth login\` | Re-open the authorization dialog (allowed before login) |
| \`/ui auth whitelist [page]\` | Chat menu of commands allowed before login (allowed before login; \`ui.command.auth.whitelist\`, default everyone) |
| \`/ui auth 2fa\` | Show/setup 2FA status |
| \`/ui auth 2fa setup\` | Start GitHub 2FA setup |
| \`/ui auth 2fa disable\` | Disable 2FA |
| \`/ui auth logout\` | Confirm logout and reset the session |
| \`/ui auth changepassword self\` | Open the dialog to change your own password (old + new; \`ui.command.auth.changepassword.self\`, default everyone) |
| \`/ui auth changepassword other\` | Open the dialog to reset another player's password, with confirmation (\`ui.command.auth.changepassword.other\`, default OP, sudo-gated); console: \`/ui auth changepassword other <player> <new_password>\` |
| \`/ui auth forcelogin <player>\` | Force a player's authenticated state |
| \`/ui auth forceloginrequest <on\|off>\` | Mute/re-enable force-login request alerts (alerts holders) |
| \`/ui auth resetauth <player>\` | Reset a player's registration |
| \`/ui auth delsession <player>\` | Delete a player's saved session |

Passwords are entered using the plugin's dialog flow, not in public chat. Do not put passwords into command logs, chat or screenshots.

The login dialog also has a **Request force login** button (registered players, on the login form only). It never logs anybody in by itself — it asks staff for a manual `/ui auth forcelogin <player>` and is rate-limited (`[auth.forcelogin_request]`). The request is printed to the console and sent in chat to `ui.alerts` / OP holders as a clickable line; those holders can mute the chat copy with `/ui auth forceloginrequest <on|off>`.

## Moderation and server protection

| Command | Purpose |
|---|---|
| \`/ui punish <player> <ban\|mute\|kick\|warn> <reason> [options]\` | Issue a punishment |
| \`/ui punish actionlist\` | List active punishments |
| \`/ui punish unban\|unmute\|unwarn <player>\` | Pardon a player |
| \`/ui whitelist ...\` | Manage the plugin's custom whitelist |
| \`/ui blacklist ...\` | Manage the plugin's custom blacklist |
| \`/ui whitelist list\` / \`/ui blacklist list\` | List entries with pending timers (red = will be removed, gray = will be added) |
| \`/ui liststatus <all\|whitelist\|blacklist> [player]\` | Show a player's membership and pending timers (`ui.command.liststatus`; other players need `ui.command.liststatus.other`) |
| \`/ui opwhitelist ...\` | Manage the OP whitelist |
| \`/ui opblacklist ...\` | Manage the OP blacklist |
| \`/ui opwhitelist list\` / \`/ui opblacklist list\` | OP-list entries with pending timers (red = will be removed, gray = will be added) |
| \`/ui opliststatus <all\|opwhitelist\|opblacklist> [player]\` | Show a player's OP-list membership and pending timers (\`ui.command.opliststatus\`; other players need \`ui.command.opliststatus.other\`) |
| \`/ui check <player>\` | Start a player check/freeze; console acts as an inspector without a body |
| \`/ui uncheck <player>\` | End a player check; console must name the player |
| \`/ui anticheat [player]\` | Anti-cheat status |
| \`/ui report <player> <reason>\` | Submit a report |
| \`/ui reports [page]\` | List reports |
| \`/ui modreport <id> accept\|decline\` | Moderate a report |
| \`/ui repstatus <id>\` | Check report status |
| \`/ui lockdown ...\` | Server lockdown controls |
| \`/ui console ...\` | Console lockdown controls |
| \`/ui stresstest ...\` | Run a controlled benchmark |

Punishment durations accept forms such as \`30s\`, \`5m\`, \`2h\` and \`7d\`; the command also supports permanent and optional IP/hardware scopes. Verify the running help for the exact flag syntax.

## Player and inventory utilities

| Command | Purpose |
|---|---|
| \`/ui home teleport [name]\`, \`/ui home set [name]\`, \`/ui home delete [name]\`, \`/ui listhomes\` | Personal homes; bare \`/ui home\` prints usage (\`/ui sethome\` / \`/ui delhome\` remain as aliases) |
| \`/ui home list <player>\`, \`/ui home delete <player> <name>\` | Another player's homes; list warns and needs \`ui.command.home.list.other\`, delete needs \`ui.command.home.delete.other\` and a \`confirm\` token |
| \`/ui home teleport <player> [name]\`, \`/ui home set <player> [name]\` | Console forms: teleport a player to their home / save a home at that player's current location |
| \`/ui warp create\|delete\|rename\|teleport\|info\|list\` | Named shared warp points with MiniMessage names, ownership and safety checks |
| \`/ui warp create "<name>" <world> <x> <y> <z> [confirm]\` | Console form: create/override a warp at explicit coordinates |
| \`/ui warp teleport <name> <player> [confirm]\` | Console form: teleport a named player to a warp |
| \`/ui spawn teleport [player]\`, \`/ui spawn set [player]\`, \`/ui spawn delete\` | Server spawn; bare \`/ui spawn\` prints usage (\`/ui setspawn\` remains as an alias; delete is OP-only). Console must pass \`<player>\` for teleport/set |
| \`/ui rtp [player]\` | Random safe teleport (console must name the player) |
| \`/ui near [player] [radius]\` | Nearby players (console must name the player) |
| \`/ui getpos <player>\`, \`/ui askpos <player>\` | Player coordinates/request; \`getpos\` prints text for console |
| \`/ui uuid [player]\` | Player UUID |
| \`/ui invsee <player>\` | View/edit inventory (players get the live GUI; console gets a text dump, including offline snapshots) |
| \`/ui endersee <player>\` | View/edit ender chest (same GUI/text rule) |
| \`/ui vanish [player]\` | Vanish toggle/target |
| \`/ui heal [player]\`, \`/ui feed [player]\` | Restore health/hunger |
| \`/ui fly [player]\`, \`/ui flyspeed <0-10>\` | Flight controls |
| \`/ui god [player]\` | God mode |
| \`/ui suicide\` | Confirmed suicide action |
| \`/ui forcesuicide <player>\` | Force-suicide action |
| \`/ui expsplit [-l <lvl>] [-t <player\|all>]\` | Pack XP into a bottle; \`-l\` caps the levels split, \`-t\` targets others (OP), \`-t all\` asks for dialog confirmation |

Offline \`invsee\`/ \`endersee\` edits touch the player data file and make a backup. See [Security and moderation](security-and-moderation.md).

## Gameplay, items and world systems

| Command | Purpose |
|---|---|
| \`/ui enchant give <player\|all> <enchantment> <level> [slot]\` | Apply an enchantment to a player or everyone |
| \`/ui enchant take <player\|all> <enchantment> <level> [slot]\` | Remove an enchantment |
| \`/ui enchant check <player> [page]\` | Inspect item enchantments |
| \`/ui showcraft <namespace:key\|item name>\` | Show the station, ingredients and parameters of a recipe (asks which recipe when the item has several) |
| \`/ui craftrecipe <namespace:key\|item name>\` | Free-craft a recipe without resources; asks which recipe when the item has several |
| \`/ui item durability [player] [raw] multiply\|divide <value>\` | Scale a player's held item vanilla durability (console must name the player) |
| \`/ui item nbt ... [player] [slot]\` | Edit a player's item data components (NBT-level); nickname and slot are last (slot defaults to `mainhand`, player to yourself), console must name the player |
| \`/ui item view <player> [slot]\` | Read-only item viewer; prints only the SNBT dump (id, count, set/removed components) |
| \`/ui totemcharge view [player] [slot]\` | Show totem charges (vanilla totem = 1, empty/wrong-item slots reported individually); permissions \`ui.command.totemcharge.view\` |
| \`/ui totemcharge add <points> [player] [slot]\` | Add charge to all totems in the selected slots; permission \`ui.command.totemcharge.add\` |
| \`/ui totemcharge set <points> [player] [slot]\` | Set charge (1 turns it into a vanilla totem; < 1 / NaN / Inf / negative refused); permission \`ui.command.totemcharge.set\` |
| \`/ui totemcharge remove <points> [player] [slot]\` | Remove charge (refused if the result would go below 1); permission \`ui.command.totemcharge.remove\` |
| \`/ui logs ctp <on\|off>\` | Runtime on/off switch for creative-tab (CT) packet logging (starts off) |
| \`/ui logs ctp status\` | Target, mode (whitelist/blacklist), watch-list size, packet count and last packet |
| \`/ui logs ctp list [page]\` | Players on the watch list |
| \`/ui logs ctp target <console\|admins\|both>\` | Where recorded packets are delivered |
| \`/ui logs ctp mode <whitelist\|blacklist>\` | Only listed players (whitelist) or everyone except listed players (blacklist); default whitelist |
| \`/ui logs ctp add <all\|player>\` | Add a player (or all online players) to the watch list |
| \`/ui logs ctp remove <all\|player>\` | Remove a player / clear the watch list |
| \`/ui logs cmd <on\|off>\` | Runtime on/off switch for player command logging (persisted, starts off) |
| \`/ui logs cmd status\` | Target, mode (whitelist/blacklist), watch-list size, command count and last command |
| \`/ui logs cmd list [page]\` | Players on the watch list |
| \`/ui logs cmd target <console\|admins\|both>\` | Where recorded commands are delivered |
| \`/ui logs cmd mode <whitelist\|blacklist>\` | Only listed players (whitelist) or everyone except listed players (blacklist); default whitelist |
| \`/ui logs cmd add <all\|player>\` | Add a player (or all online players) to the watch list |
| \`/ui logs cmd remove <all\|player>\` | Remove a player / clear the watch list |
| \`/ui logs death <on\|off>\` | Runtime on/off switch for watched-player death logging (starts off) |
| \`/ui logs death status\` | Target, mode (whitelist/blacklist), watch-list size, death count and last death |
| \`/ui logs death list [page]\` | Players on the watch list |
| \`/ui logs death target <console\|admins\|both>\` | Where recorded deaths are delivered |
| \`/ui logs death mode <whitelist\|blacklist>\` | Only listed players (whitelist) or everyone except listed players (blacklist); default whitelist |
| \`/ui logs death add <all\|player>\` | Add a player (or all online players) to the watch list |
| \`/ui logs death remove <all\|player>\` | Remove a player / clear the watch list |
| \`/ui logs xray <on\|off>\` | Runtime on/off switch for watched-player ore mining (xray) logging (starts off) |
| \`/ui logs xray status\` | Target, mode (whitelist/blacklist), watch-list size, countdown window, session count and last session |
| \`/ui logs xray list [page]\` | Players on the watch list |
| \`/ui logs xray target <console\|admins\|both>\` | Where mining session reports are delivered |
| \`/ui logs xray mode <whitelist\|blacklist>\` | Only listed players (whitelist) or everyone except listed players (blacklist); default whitelist |
| \`/ui logs xray add <all\|player>\` | Add a player (or all online players) to the watch list |
| \`/ui logs xray remove <all\|player>\` | Remove a player / clear the watch list |
| \`/ui logs punish <on\|off>\` | Runtime on/off switch for punishment logging (enabled by default) |
| \`/ui logs punish status\` | Target, mode (whitelist/blacklist), watch-list size, event count and last event |
| \`/ui logs punish list [page]\` | Players on the watch list |
| \`/ui logs punish target <console\|admins\|both>\` | Where punishment logs are delivered (default both) |
| \`/ui logs punish mode <whitelist\|blacklist>\` | Only listed players (whitelist) or everyone except listed players (blacklist); default blacklist |
| \`/ui logs punish add <all\|player>\` | Add a player (or all online players) to the watch list |
| \`/ui logs punish remove <all\|player>\` | Remove a player / clear the watch list |
| \`/ui pdc ...\` | Inspect/edit item PersistentDataContainer |
| \`/ui protection info|delete <world> <x> <y> <z>\` | Console form for protection blocks (players may aim or pass local coords) |
| \`/ui advancement start <woodcutter\|teleport>\` | Start a timed challenge |
| \`/ui advancement stop\` | Stop the active challenge |
| \`/ui turret ...\` | Configure end-crystal turrets |
| \`/ui str dfc assemble\|stats\` | Dark Fusion Reactor |
| \`/ui str magnet assemble\|stats\` | Magnet structure |
| \`/ui str lightning ...\` | Lightning structure |
| \`/ui redstone list\|clear\` | Manage guarded redstone chunks |
| \`/ui sculk status\|start\|stop\` | Inspect/control sculk growth |
| \`/ui sculk purge [-l N]\` | Drop all pending sculk charge cursors (OP by default) |
| \`/ui cmdblock list [page]\` | Active command blocks; click the coordinates to `/tp` there |
| \`/ui cmdblock breaker on\|off\|on-temp\|off-temp [-t T]\` | Block command blocks now, after a delay, or for a duration (OP by default) |
| \`/ui cmdblock delete <#N\|all> [-t T] [-w world,...]\` | Delete active command block(s), now or later (OP by default; `all` asks for confirmation) |
| \`/ui cmdblock status\` | Active count, breaker state/pending action and pending deletions (OP by default) |
| \`/ui netherportal status\|on\|off\|mode player\|entity\` | Nether portal breaking |
| \`/ui radiation show <on\|off> <player\|all>\` | Enable/disable the admin radiation overlay |
| \`/ui radiation add <amount> <player\|all>\` | Add radiation |
| \`/ui radiation set <amount> <player\|all>\` | Override radiation |
| \`/ui radiation remove <amount> <player\|all>\` | Remove radiation |
| \`/ui radiation add\|set\|remove\` hard limit | These commands refuse a target above \`radiation.hard_limit\` with error \`031\` (target value out of range, shows the max); admin commands bypass the soft limit |
| \`/ui radiation reset <player\|all>\` | Reset radiation to 0 |
| \`/ui radiation check <player\|all>\` | Show radiation values in chat |
| \`/ui meteor spawn [count]\` | Spawn meteor(s) (OP by default) |
| \`/ui meteor status\` | Time until the next meteor (everyone) |
| \`/ui meteor skip\` \| \`unskip\` | Skip the next meteor / cancel that skip |
| \`/ui meteor reset\` | Restart the meteor spawn timer from now |

### Creative-tab packet logging

\`/ui logs ctp\` records every creative-mode slot packet that belongs to a watched player. The feature has two separate switches: \`features.creative_tab_log.enabled\` in \`UI-Other.toml\` (on by default; when off every \`/ui logs ctp\` action answers with error \`014\`) and the in-game \`/ui logs ctp on|off\` switch (off on a fresh install). The runtime switch, delivery target override, list mode (whitelist by default), watch list and all-player exclusions are saved to SQLite and restored after restart.

Every record is written to the configured target (\`console\` by default, \`admins\` for holders of \`ui.ctplog.receive\` — OP by default — or \`both\`) as [SNBT](https://minecraft.wiki/w/NBT_format). The log contains only a compact diff — \`new\`, \`changed\` and \`removed\` item tags — instead of the full NBT dump printed by \`/ui item view\`. Each record is a single message — the header and the whole SNBT diff never split across lines; the diff is capped at `max_diff_chars` characters (`features.creative_tab_log.max_diff_chars`, default `16000`, clamped to `100`–`100000`) and a longer one ends with `… (truncated)`.

### Player command logging

\`/ui logs cmd\` records every command typed by a watched player and has the same control surface as \`/ui logs ctp\`: \`on|off\`, \`status\`, \`list\`, \`target\`, \`mode\`, \`add\` and \`remove\`. The config-side master switch is \`features.command_log.enabled\` in \`UI-Other.toml\` (on by default; when off every action answers with error \`018\`); the in-game switch, delivery target override, list mode (whitelist by default), watch list and all-player exclusions are persisted in SQLite and survive restarts (off on a fresh install). Existing installations migrate the previous \`cmdlog_meta.enabled\` value automatically. Each watched command is delivered to the configured target (\`console\` by default, \`admins\` for holders of \`ui.cmdlog.receive\` — OP by default — or \`both\`) as \`[CMD] <player> uses /<command>\`. For \`/ui\` commands a failed dispatch adds the real outcome line ("but don't have permission" or "with error: …").

### Death logging

\`/ui logs death\` records the deaths of watched players with the same control surface as the other loggers: \`on|off\`, \`status\`, \`list\`, \`target\`, \`mode\`, \`add\` and \`remove\`. The config-side master switch is \`death_logger.enabled\` in \`UI-Other.toml\` (on by default in the bundled template; when off every action answers with error \`018\`); the in-game switch starts off on a fresh install; its state, delivery target override, list mode (whitelist by default), watch list and all-player exclusions are persisted in SQLite. Each watched death is delivered to the configured target (\`console\` by default, \`admins\` for holders of \`ui.deathlog.receive\` — OP by default — or \`both\`) as a \`[DEATH]\` line with the death message, cause, final damage, fall distance, world, coordinates and attacker. When \`death_logger.log_to_file\` is on, the technical record is also appended to \`deaths.log\` in the shared family folder.

### X-ray ore mining logging

\`/ui logs xray\` records ore mining bursts of watched players with the same control surface as the other loggers: \`on|off\`, \`status\`, \`list\`, \`target\`, \`mode\`, \`add\` and \`remove\`. The config-side master switch is \`xray_logger.enabled\` in \`UI-Other.toml\` (on by default; when off every action answers with error \`018\`); the in-game switch starts off on a fresh install; its state, delivery target override, list mode (whitelist by default), watch list and all-player exclusions are persisted in SQLite. When a watched player in an allowed gamemode (\`xray_logger.allowed_gamemodes\`, default \`["survival"]\`) breaks any ore, a countdown window starts (\`xray_logger.duration_seconds\`, default \`5\`). Additional ores broken during the window are counted by type, and when the window ends the total and per-type breakdown are delivered to the configured target (\`console\` by default, \`admins\` for holders of \`ui.xraylog.receive\` — OP by default — or \`both\`) as a \`[XRAY]\` line with world and coordinates. When \`xray_logger.log_to_file\` is on, the record is also appended to \`xray.log\` in the shared family folder.

### Punishment logging

\`/ui logs punish\` records punishment events (ban, mute, kick, warn, block, pardon, automatic expiry) with the same control surface as the other loggers: \`on|off\`, \`status\`, \`list\`, \`target\`, \`mode\`, \`add\` and \`remove\`. Unlike the other loggers it is **enabled by default**, targets **both** console and admins (\`ui.punishlog.receive\`, OP by default), and uses **blacklist** mode with an empty list — so every player is logged until configured otherwise. Setting mode to \`whitelist\` logs only listed players; in \`blacklist\` mode a newly joined player is logged automatically unless listed. The config-side master switch is \`punish_logger.enabled\` in \`UI-Other.toml\` (on by default; when off every action answers with error \`018\`). State, target override, mode and watch list persist in SQLite; \`punish_logger.target\` and \`punish_logger.receive_permission\` set the config defaults. Staff chat alerts for punishment commands are replaced by these \`[PUNISH]\` log lines delivered to console and/or admins.

## Economy, chat and displays

| Command | Purpose |
|---|---|
| \`/ui money ...\` | Economy management |
| \`/ui vote ...\` | Voting system |
| \`/ui rep ...\` | Reputation system |
| \`/ui msg <player> <text>\` | Private message |
| \`/ui msg reply <text>\` | Reply to the last player you messaged |
| \`/ui chatchnl ...\` | Change chat channel |
| \`/ui broadcast <text> [-clean]\` | Server announcement |
| \`/ui clear chat <player\|all>\` | Clear the chat window |
| \`/ui clear attributes <player\|UUID\|all>\` | Reset entity attributes to vanilla defaults |
| \`/ui bossbar on\|off\` | Toggle bossbar |
| \`/ui scoreboard on\|off\` | Toggle scoreboard |
| \`/ui repstatus [player]\` | Check report status; console must name the player |
| \`/ui scoreboardnick ...\` | Change scoreboard nickname; console form \`/ui scoreboardnick <player> [text|on|off]\` |
| \`/ui changedimmension [world] [player]\` | Dimension teleport; players get the menu, console uses the text form |
| \`/ui craftrecipe <recipe|item> [player]\` | Free-craft; console must name the recipient |
| \`/ui pingsound on\|off\` | Toggle ping sound |
| \`/ui wirelessbind [player] on\|off\` | Wireless redstone bind mode; a player acting on themselves must activate the WR Binder first (Shift+RMB opens its menu; window `wireless_binder.unlock_window`, default `1m`); console must name the player |
| \`/ui wirelessbind [player] status\` | List devices linked to the block the player looks at, with per-device and disconnect-all buttons |

## Server power and restart schedule

| Command | Purpose |
|---|---|
| \`/ui stop\` | Request a shutdown (players get clickable buttons, console gets a text prompt) |
| \`/ui stop confirm\` \| \`cancel\` \| \`undo\` | Confirm the pending action / cancel it |
| \`/ui restart\` | Request a restart (players get clickable buttons, console gets a text prompt) |
| \`/ui restart confirm\` \| \`cancel\` \| \`undo\` | Confirm the pending action / cancel it |
| \`/ui autorestart status\` | Show automatic restart status |
| \`/ui autorestart on\|off\` | Toggle automatic restarts |
| \`/ui autorestart skip\` | Skip next scheduled run |
| \`/ui autorestart undoskip\` | Clear skip |
| \`/ui autorestart reset\` | Reset the timer |

The scheduled restart system is configured in \`UI-Essentials.toml\`. See [Configuration](configuration.md). When the module is disabled in the config, \`/ui autorestart\` stays registered but every action except \`on\` answers with error \`018\` ("the command belongs to a disabled module").

\`/ui stop\` and \`/ui restart\` send a player a clickable confirmation prompt; the button runs the matching \`confirm\` command, and the prompt also names the text fallback. Confirming starts the configured BossBar/ActionBar countdown, and \`undo\`/\`cancel\` cancels either a pending request or an active countdown. The console and RCON get a plain-text prompt instead (no clickable buttons) telling them to run \`/ui <restart|stop> confirm\` or \`/ui <restart|stop> cancel\`; the request expires after \`power.request_timeout\` seconds (default 30), and a console \`confirm\` performs the action directly. A second request while one is pending answers with error \`034\`; confirming or undoing when nothing is pending answers with error \`035\`.

## Console versus player execution

Most `/ui` commands work from both a player and the console. Where an action needs a player's body or inventory, the console form takes the player as an argument instead of using the sender:

- teleports/state changes: `/ui home teleport <player> [name]`, `/ui home set <player> [name]`, `/ui warp teleport <name> <player> [confirm]`, `/ui spawn teleport <player>`, `/ui spawn set <player> [confirm]`, `/ui rtp <player>`, `/ui near <player> [radius]`, `/ui changedimmension <world> <player>`;
- GUI/dialog renders become text: `/ui invsee`/`/ui endersee` print the inventory (online and offline snapshots), `/ui getpos <player>` prints coordinates, `/ui protection info|delete <world> <x> <y> <z>` works without aiming, and `/ui repstatus <player>` prints the report;
- administration: `/ui home list <player>`, `/ui home delete <player> <name> [confirm]`, `/ui scoreboardnick <player> <text|on|off>`, `/ui craftrecipe <recipe|item> <player>`, `/ui clan clanlist [page]`, `/ui clan claninfo <clan>`, `/ui radiation show|add|set|remove|reset|check ...`;
- player-body editors and inspectors: `/ui item durability [player] ...`, `/ui item nbt ... [player] [slot]` (online inventory or offline `.dat`; slots `mainhand`, `offhand`, `bothhand`, `cursor`, `hotbar`, `armor`, `inventory`, `all`), `/ui wirelessbind [player] on|off|status` (status ray-traces from the named player's eyes), `/ui check <player>` (console becomes the inspector — no teleport, suspect sees "Console") and `/ui uncheck <player>` (may end any check; a still-online player inspector is teleported back).

Destructive console actions run directly when the command's own syntax already includes a `confirm` token (for example `/ui warp delete all confirm`); console/RCON is treated as a trusted sender and does not use the player pending-confirmation map.

Genuinely personal features stay player-only and answer with error `004`: personal dialogs and menus (auth login/2FA/logout/password change, admin menu, share/ask-position dialogs, mod-report input), held-item editors that need the sender's own inventory (`unlock`), own display toggles (`bossbar`, `scoreboard`, `showspeed`, `pingsound`), self actions (`suicide`, `space`, `advancement`, `vote`, `askpos`), `turret`, and the membership half of `/ui clan`. `item durability`, `item nbt`, `check`/`uncheck` and `wirelessbind` now have console forms (see above).

## Permissions

A command can exist but remain inaccessible to a sender without its permission. See [Permissions](permissions.md). The live \`/ui help\` output is the best way to discover current commands and argument suggestions.
