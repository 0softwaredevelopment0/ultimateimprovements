# Configuration

## Where configuration is stored

All family members share one folder:

\`plugins/UltimateImprovements/configs/\`

The configuration system uses **one TOML file per logical addon/config owner**. Each file contains that owner's settings and message templates:

- \`messages.*\` — default (English) message set; also holds \`messages.lang\` and \`messages.fallback\`.
- \`messages_ru.*\` — Russian message set.
- \`messages_<code>.*\` — any language added by hand, for example \`messages_cn.*\`.

The global UI language is selected in \`UI-Core.toml\` with \`messages.lang\` (\`"en"\` by default, \`"ru"\`, or a code such as \`"cn"\` when that section exists). \`messages.fallback\` (default \`"en"\`) selects the section used when a key is missing from the active language.

## Config files

The current AddonCatalog defines the following logical files:

| File | Main configuration areas |
|---|---|
| \`UI-Core.toml\` | Shared/global settings, config controls, version check, language, global messages |
| \`UI-Shared.toml\` | Shared gameplay systems, radiation and related common mechanics |
| \`UI-MBS.toml\` | Multiblock structures, Dark Fusion Reactor and compact energy reactor |
| \`UI-Datapack.toml\` | Code-side content switches, advancement language and content parts (zero-pack mode) |
| \`UI-Advancements.toml\` | Achievement master switch, per-achievement switches and thresholds |
| \`UI-Enchantments.toml\` | Custom enchantment registry settings and level/cost values |
| \`UI-Chat.toml\` | Chat formatting, filters, channels, pings and auto-broadcast |
| \`UI-AI.toml\` | AI assistant API settings, breaker, tool limits, prefixes and English prompts |
| \`UI-Clans.toml\` | Clan system |
| \`UI-Combat.toml\` | Combat and turret settings |
| \`UI-Punish.toml\` | Punishments, lists, moderation messages |
| \`UI-Essentials.toml\` | Homes, reports, scheduled restart and general utilities |
| \`UI-Energy.toml\` | Energy transfer, batteries, generators and consumers |
| \`UI-Anticheat.toml\` | Anti-cheat settings |
| \`UI-Enchant.toml\` | Enchantment mechanics |
| \`UI-Auth.toml\` | Authentication, password policy, lockouts and 2FA |
| \`UI-Protection.toml\` | Protection and void protection |
| \`UI-Display.toml\` | Tab, scoreboard and bossbar |
| \`UI-Admin.toml\` | Economy and OP-related settings |
| \`UI-Player.toml\` | Player-state and equipment effects |
| \`UI-Guard.toml\` | Packet/proxy/redstone/bot/lockdown guards |
| \`UI-World.toml\` | World mechanics, sculk, meteor and portal behavior |
| \`UI-Items.toml\` | Item mechanics and item-related features |
| \`UI-Other.toml\` | Additional features and mechanics |

**Important:** this is a list of config owners, not a list of JARs. \`UI-Advancements.toml\` and \`UI-Enchantments.toml\` are logical config files; they are not extra plugin projects.

## Editing workflow

1. Stop and back up the server before making risky changes.
2. Edit the appropriate file in a text editor that preserves UTF-8.
3. Preserve TOML syntax, types and section names.
4. For ordinary live-reloadable settings, run \`/ui reload\`.
5. Check the console for parse errors, validation warnings and module reload results.
6. Restart when the setting controls startup-time plugin loading, datapack discovery or registry registration.

Do not rename config files unless a migration or release note explicitly instructs you to do so.

## Automatic repair and recovery

On startup the config manager creates missing files from templates bundled in the plugin family. Missing keys are repaired from the defaults. If a TOML file cannot be parsed, the broken file is backed up using a numbered name such as:

\`UI-Addon-broken-1.toml\`

The plugin then recreates the config from its bundled template. Do not delete a broken backup until you have recovered any custom values from it.

The manager also contains migrations for settings moved between addon files. Those migrations are intended to preserve existing values and remove the old duplicate section.

## Useful UI-Core settings

The bundled core template currently documents:

| Key | Default | Purpose |
|---|---:|---|
| \`config.commands_enabled\` | \`false\` | Master gate for in-game config regeneration/reset commands |
| \`config.read_timeout_sec\` | \`5\` | Maximum read/parse time per TOML file; validated/clamped to 1–300 seconds |
| \`debug.startup_scans\` | \`false\` | Enables extra startup/structure/energy scan logs |
| \`version_check.enabled\` | \`true\` | Enables the server API compatibility check |
| \`version_check.min_api_version\` | \`"26.3"\` | Minimum runtime API version checked by the core |

The version check reads the actual running server version. Editing the JAR's \`api-version\` metadata does not bypass the runtime check.

## Language and messages

- Set \`messages.lang\` in UI-Core.toml to a language code: \`"en"\` (default), \`"ru"\`, or a code such as \`"cn"\` backed by a \`messages_cn\` section.
- Set \`messages.fallback\` (default \`"en"\`) to the section consulted when the active language is missing a key.
- Message text is stored alongside the settings in each owner's file. English lives in \`messages.*\`, other languages in \`messages_<code>.*\`.
- Messages use MiniMessage formatting, for example \`<red>\`, \`<yellow>\`, \`<gradient:...>\` and clickable components where supported.
- A few addon-local settings also document their own language fallback. Follow the comments in the generated file.

## Reload versus restart

Usually reloadable through \`/ui reload\`:

- ordinary TOML values;
- messages and formatting;
- settings explicitly handled by the owning module's reload implementation.

Restart required:

- datapack content switches/language changes that affect startup registry injection;
- custom enchantment registry settings;
- custom advancement/datapack registration changes;
- changes to the installed plugin JAR family or Paper dependency graph.

A reload command cannot retroactively repeat Paper's bootstrap phase. When in doubt, follow the comment next to the setting in the generated TOML file.

## Config recovery commands

The command tree includes:

\`\`\`text
/ui config regen <UI-Addon.toml>
/ui config reset <addon|all>
/ui config confirm
/ui config cancel
\`\`\`

These operations are deliberately protected:

- the relevant config permission must be granted;
- \`config.commands_enabled\` must be enabled;
- the request must be confirmed through the plugin's confirmation flow.

A reset/regeneration backs up the affected live config before replacing it. Use a filesystem backup for large changes; do not rely exclusively on the in-game recovery command.

## Selected addon examples

### Datapack (zero-pack content)

\`UI-Datapack.toml\` controls the former datapack content, now registered from code. The current template defaults are:

| Key | Default | Effect |
|---|---:|---|
| \`datapack.enabled\` | \`true\` | Master switch; when false, no worldgen/loot/advancement content is injected. |
| \`datapack.lang\` | \`auto\` | \`en\`, \`ru\` or \`auto\` (follows \`messages.lang\`); picks the advancement message section. |
| \`datapack.position\` | \`top\` | Legacy compatibility key; no pack is registered any more. |
| \`datapack.modules.loot_tables\` | \`true\` | Loot-table overrides. |
| \`datapack.modules.structures\` | \`true\` | Custom structures, their templates and loot tables. |
| \`datapack.modules.worldgen\` | \`true\` | Biomes, features, structure sets and noise settings; affects new chunks only. |
| \`datapack.modules.dimension_limits\` | \`true\` | Dimension build-height/type data; applies to worlds using that dimension type. |
| \`datapack.modules.vanilla_tags\` | \`true\` | Overrides vanilla item/block tags (registered through Paper's tag API). |

These options are consumed during startup registry injection. Restart after changing the master switch, language or any part switch. Custom enchantments and achievements are intentionally configured separately in \`UI-Enchantments.toml\` and \`UI-Advancements.toml\`; they are not toggled by the datapack part switches.

#### Targeted worldgen overrides

Full copies of vanilla worldgen JSON files are no longer shipped. \`[datapack.worldgen_overrides]\` holds lists of targeted patches per registry category: \`noise_settings\`, \`feature\`, \`placed_feature\`, \`structure_set\`, \`structure\`, \`template_pool\`, \`biome\`, \`density_function\` and \`dimension_type\`. At startup the live registry entry is encoded with the server's current codec, only the listed JSON paths are changed, and the result is decoded and injected back. A schema change in a future Minecraft version therefore only affects the exact paths listed in the config.

Each list entry has the form \`"<id> <json.path>=<value>"\`, for example:
\`\`\`toml
[datapack.worldgen_overrides]
noise_settings = [
    "minecraft:overworld sea_level = -64",
]
placed_feature = []
\`\`\`
The id namespace defaults to \`minecraft\`; the path uses dots for object keys and \`[index]\` for arrays (\`placement[0].count\`); \`[+index]\` inserts before the existing array element (for example \`placement[+1]\` adds a step after the first one); the value is parsed as a JSON literal when it looks like one (number, boolean, quoted string, array, object) and otherwise used as a plain string. Missing object keys are created, array entries can be replaced, appended at the end or inserted. Restart after editing; worldgen changes affect newly generated chunks unless the value also applies to existing worlds.

The bundled defaults also restore the former datapack tuning: overworld/caves noise settings use `default_fluid = "minecraft:air"`, overworld uses `sea_level = -64` (intentional setting for now) and caves `sea_level = 0`, nether uses `sea_level = 127`, and all three set `legacy_random_source = false`; every vanilla \`ore_*\` placed feature gets a \`rarity_filter\` with chance \`3\` (or a tripled existing chance: \`6 -> 18\`, \`9 -> 27\`), so ore generation is 3x rarer; every \`ore_*\` configured feature has its vein \`size\` reduced by 30%; end cities and trial chambers use \`spacing = 80\`, \`separation = 1\`; and the \`overworld\`, \`overworld_caves\`, \`the_nether\` and \`the_end\` dimension types use the tall world height (\`height = 4064\`, \`logical_height = 4064\`, \`min_y = -2032\`, overworld \`cloud_height = 4063\`). Removing the tall height on a world that already has chunks saved at that height causes heightmap size mismatches and chunk load errors; keep it enabled for existing worlds.

### Crafting recipes

Recipes are registered by UI-Items through the Paper recipe API, not shipped as datapack JSON. The definitions live in one class, \`BasicRecipes.java\`, under \`ui-items/mechanics/crafting\`. \`UI-Items.toml\` has a \`[crafting]\` section:

| Key | Default | Effect |
|---|---:|---|
| \`crafting.custom_recipes\` | \`true\` | Extra recipes in the \`ui:\` namespace (blaze rod, bone, cobweb, quartz, chainmail, honey, netherite, totem, trident, uncrafting recipes, ...). |
| \`crafting.vanilla_overrides\` | \`true\` | Replacements for vanilla recipes in the \`minecraft:\` namespace (book, bookshelf, beehive, enchanting table, ender chest, mace, fireball, honey block/bottle, netherite smelting, ...). Ancient debris → netherite scrap is blast-furnace-only: the vanilla furnace recipe is removed and only the blasting recipe remains. |

Both switches are read at startup; restart after changing them. They replace the former \`datapack.modules.custom_recipes\` and \`datapack.modules.vanilla_recipes\` keys. Custom-item recipes registered by the per-item craft listeners use the same \`ui:\` namespace as \`BasicRecipes.java\`; the recipe key is visible in \`/ui showcraft\`, the recipe book and the logs.

### Totem charge

\`UI-Items.toml\` has a \`[totem_charge]\` section:

| Key | Default | Effect |
|---|---:|---|
| \`totem_charge.charge_limit\` | \`1024\` | Maximum charge of a charged totem (a vanilla totem counts as 1). \`-1\` removes the configured limit, but the charge is still a 32-bit integer capped at \`2147483647\`. Anvil charging consumes only the scrap needed to reach the limit; command \`add\`/\`set\` refuse results above it with error \`038\`. |

A vanilla totem behaves like vanilla and counts as charge 1. Charging it in an anvil consumes a stack of netherite scrap, adding +1 charge per scrap. A charged totem (charge >= 2) spends one charge per death and turns back into a plain vanilla totem when its charge reaches 1. Legacy totems with PDC charge <= 1 are converted back to plain vanilla totems automatically.

### Advancements

\`UI-Advancements.toml\` controls the master switch and individual achievement nodes. Tunables include challenge goals/time limits and selected server-event thresholds. Restart after changing the content that is installed into the achievement tree.

### Enchantments

\`UI-Enchantments.toml\` stores the master switch, per-enchantment \`enabled\` flags, display names, maximum levels, anvil cost, equipment slots and enchanting cost/weight behavior. Registry entries are filled during startup; restart after changing them.

### Warps

\`UI-Essentials.toml\` has a \`[warp]\` section for \`/ui warp\`. Warp names are stored as raw MiniMessage and rendered on output; command targets are matched by the plain visible name (tags stripped), so \`"<white>home"\` and \`home\` address the same warp. \`enabled\` (default \`true\`) is the master switch, \`mode\` is \`legit\` (default: teleport prints the warp info and asks the player to travel manually) or \`standard\` (real teleportation). \`name_min_length\`/\`name_max_length\` count visible characters only, \`confirm_timeout_seconds\` controls the appended \`confirm\` token and \`safety_cache_seconds\` (default \`10\`, \`0\` = no cache) controls the in-memory safety scan. \`dangerous_blocks\` defaults to \`["LAVA", "WATER", "COBWEB", "TNT"]\`. A warp is unsafe when the floor below the teleport spot is not solid, the feet/head positions are obstructed, or a dangerous block is at the floor/feet/head position.

### Scheduled restart

\`UI-Essentials.toml\` has a \`[scheduled_restart]\` section. The documented modes are daily fixed times (\`mode = "times"\`, \`times = ["04:00"]\`, timezone) or an interval (\`mode = "timer"\`, for example \`timer = "48h"\`). The action can be restart or shutdown; warning, countdown and online-player gates are configurable. Announcements are \`warning_times\` (time values with \`s\`/\`m\`/\`h\`/\`d\` units, default \`["1h", "30m", "15m", "5m", "1m", "45s", "30s", "15s"]\`), and \`second_report_from\` (default \`"10s"\`) starts a per-second report; both use the \`power.scheduled_announce\` template with \`%time%\` and \`%unit%\` (unit words are \`power.unit_seconds|minutes|hours|days\`). Announcements are written to chat and to the console with the \`[UI]\` prefix. \`delay\` (time value, default \`"0s"\`) is the gap between the scheduled moment and the action — \`0s\` restarts immediately because the announcements already counted down; a positive value (\`"60s"\`) runs the usual BossBar countdown first. \`/ui autorestart\` stays registered when the module is off and answers with error \`018\` instead. The timer deadline and skip state are persisted.

### Uninstall access

\`UI-Other.toml\` has an \`[uninstall]\` section for \`/ui uninstall\`. \`enabled\` (default \`false\`) is the master switch; while it is off the command answers with error \`018\`. \`mode\` is \`whitelist\` (default: only the nicknames in \`players\` may run it) or \`blacklist\` (every player except those nicknames). Nicknames are matched case-insensitively and the console is always exempt from the list. The special permission \`ui.command.uninstall\` is required in both modes and defaults to \`FALSE\` (not even OPs get it). The command is also listed in \`sudo.dangerous_commands\` in \`UI-Guard.toml\`, so players must have an active sudo session.

### Creative-tab packet logging

`UI-Other.toml` has a `[features.creative_tab_log]` section. `enabled` (default `true`) is the config-side master switch; when off, every `/ui logs ctp` action answers with error `014`. `target` (default `"console"`) accepts `console`, `admins` or `both`, and `receive_permission` (default `"ui.ctplog.receive"`) is the node required to receive logs when the target includes admins. `max_diff_chars` (default `16000`, clamped to `100`–`100000`) caps the SNBT diff sent with one record; a longer diff is cut and ends with `… (truncated)`. The in-game switch (`/ui logs ctp on|off`, off on a fresh install), delivery target override, list mode (`/ui logs ctp mode whitelist|blacklist`, whitelist by default and persisted on first use), watch list and all-player exclusions are persisted in the shared SQLite database and restored after restart. In blacklist mode every player not on the list is logged, including newly joined players; in whitelist mode only listed players are logged.

### Player command logging

`UI-Other.toml` has a `[features.command_log]` section for `/ui logs cmd`. `enabled` (default `true`) is the config-side master switch; when off, every `/ui logs cmd` action answers with error `018`. `target` (default `"console"`) accepts `console`, `admins` or `both`, and `receive_permission` (default `"ui.cmdlog.receive"`) is the node required to receive logs when the target includes admins. The in-game switch (`/ui logs cmd on|off`, off on a fresh install), delivery target override, list mode (`/ui logs cmd mode whitelist|blacklist`, whitelist by default and persisted on first use), watch list and all-player exclusions are persisted in the shared SQLite database and restored after restart. Existing installations migrate the previous `cmdlog_meta.enabled` value automatically.

### Death logging

`UI-Other.toml` has a `[death_logger]` section for `/ui logs death`. `enabled` (default `true` in the bundled template; older configs may still have `false`) is the config-side master switch; when off, every `/ui logs death` action answers with error `018`. `target` (default `"console"`) accepts `console`, `admins` or `both`, and `receive_permission` (default `"ui.deathlog.receive"`) is the node required to receive logs when the target includes admins. `log_to_file` (default `true`) appends each watched death to `deaths.log`. The in-game switch (`/ui logs death on|off`, off on a fresh install), delivery target override, list mode (`/ui logs death mode whitelist|blacklist`, whitelist by default and persisted on first use), watch list and all-player exclusions are persisted in the shared SQLite database and restored after restart. The obsolete `log_to_console` key is ignored; use `target` instead.

### X-ray ore mining logging

`UI-Other.toml` has a `[xray_logger]` section for `/ui logs xray`. `enabled` (default `true` in the bundled template) is the config-side master switch; when off, every `/ui logs xray` action answers with error `018`. `target` (default `"console"`) accepts `console`, `admins` or `both`, and `receive_permission` (default `"ui.xraylog.receive"`) is the node required to receive logs when the target includes admins. `log_to_file` (default `true`) appends each mining session report to `xray.log`. `duration_seconds` (default `5`, range `1..3600`) is the countdown window after the first ore break. `allowed_gamemodes` (default `["survival"]`) lists the gamemodes whose ore breaks are recorded (`survival`, `creative`, `adventure`, `spectator`; unknown names are ignored and an empty/invalid list falls back to survival). The in-game switch (`/ui logs xray on|off`, off on a fresh install), delivery target override, list mode (`/ui logs xray mode whitelist|blacklist`, whitelist by default and persisted on first use), watch list and all-player exclusions are persisted in the shared SQLite database and restored after restart.

### Punishment logging

`UI-Other.toml` has a `[punish_logger]` section for `/ui logs punish`. `enabled` (default `true`) is the config-side master switch; when off, every `/ui logs punish` action answers with error `018`. `target` (default `"both"`) accepts `console`, `admins` or `both`, and `receive_permission` (default `"ui.punishlog.receive"`) is the node required to receive logs when the target includes admins. The runtime logger is enabled by default, targets `both` and uses `blacklist` mode with an empty list, so every punishment event is logged until configured otherwise; list mode, list, switch and target override persist in the shared SQLite database and are restored after restart. Punishment command staff chat alerts are delivered through this logger as `[PUNISH]` lines instead of the old alerts-only broadcast.

### Experience split confirmation

\`UI-Other.toml\` has an \`[expsplit]\` section. \`confirm_timeout_seconds\` (default \`15\`, range \`1..3600\`) is the lifetime of the \`/ui expsplit -t all\` confirmation dialog: an unanswered dialog is closed and the mass split is aborted, with a chat notification. The \`-l\` cap is preserved through the confirmation, so \`/ui expsplit -l 5 -t all\` asks once and then splits up to five levels for every online player. The console has no dialog and executes directly.

### Meteor cooldown

`UI-World.toml` has a `[meteor.cooldown]` section that controls the spawn timer. `mode` is `static` (always `static`), `list` (a random entry of `list`) or `range` (a random number of seconds between the two bounds of `range`). Every time value is a number plus one suffix — `s` seconds, `m` minutes, `h` hours, `d` days — e.g. `30m`, `2h`, `1d`; a range is written `40m-50m`. The bundled defaults are `mode = "range"`, `static = "30m"`, `list = ["15m", "10m", "5m", "20m"]` and `range = "40m-50m"`. Invalid entries are reported in the console and replaced by the defaults. The timer starts over after every meteor and after every skipped meteor; `/ui meteor status|skip|unskip|reset` reads and controls it at runtime.

### Meteor size, blocks and types

`UI-World.toml` has `[meteor.size]` for the sphere radius. `mode` is `static` (always `static`), `list` (a random entry of `list`) or `range` (a random integer between the two bounds of `range`, written `1-8`). Sizes are clamped to `1..12`; the bundled defaults are `mode = "range"`, `static = 2`, `list = [1, 2, 3, 4]` and `range = "1-8"`. The explosion scales with the radius through `[meteor.explosion]`: `power = base + per_size * size`, capped by `max` (defaults `2.0`, `3.0` and `30.0`, so radius 2 keeps the old power of 8).

`[meteor.blocks]` lists the shell materials with relative weights (default: `DEEPSLATE`, `COBBLED_DEEPSLATE`, `BASALT`, `MAGMA_BLOCK`, all `1.0`). `[meteor.types]` lists the center-block types with relative weights: `wet` (water), `hot` (lava), `basic` (blackstone), `ore` (random entry of `[meteor.core_ores]`) and `ancient` (ancient debris). Defaults are `1.0` for every type and `0.2` for `ancient`, which makes it five times rarer. The obsolete `meteor.sphere_radius`, `meteor.explosion_power` and `meteor.display_blocks` keys are ignored (a console notice is printed once).

### Punishment messages

\`UI-Punish.toml\` stores Russian and English MiniMessage templates. Documented placeholders include \`%player%\`, \`%punisher%\`, \`%reason%\`, \`%duration%\` and \`%discord_url%\`.

### Whitelist removal warnings

\`UI-Punish.toml\` has an \`[access_control.warnings]\` section for every scheduled list change: any pending add or remove on the whitelist, blacklist, OP whitelist or OP blacklist (\`-t <time>\` on add/remove, or an expiring \`*-temp\` entry). The player is told the action, the list and the time left, for example “you will be added to the OP whitelist in 5 minutes”. OP-list warnings respect the \`[op_lists.whitelist]\` / \`[op_lists.blacklist]\` feature switches. \`enabled\` (default \`true\`) is the master switch. \`warning_times\` is a list of countdown thresholds with \`s\`/\`m\`/\`h\`/\`d\` units (default \`["1h", "30m", "15m", "5m", "1m", "45s", "30s", "15s"]\`); \`second_report_from\` (default \`"10s"\`, or \`0\`/\`off\`) starts a per-second report at the end. The action messages are \`messages[_en].punishment.timed.addition_warning\` and \`removal_warning\` in \`UI-Core.toml\`, with \`%list%\`, \`%time%\` and \`%unit%\` placeholders (unit words are \`unit_seconds|minutes|hours|days\` in the same section). The whitelist-only \`removal_kick\` and \`readded_notice\` texts live in the same section. A pending whitelist addition or blacklist removal is also appended to that player's login kick reason, since chat warnings cannot reach a player whose join is denied.

## Source of truth

The templates are bundled under \`source/ui-core/src/main/resources/config/\`. For the precise accepted keys and defaults of a release, inspect the TOML template in that release rather than copying a config example from an older guide.
