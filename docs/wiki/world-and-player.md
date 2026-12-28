# World and player systems

UltimateImprovements includes player utilities, chat/display systems, environmental mechanics and world automation.

## Radiation

Radiation is measured in internal units (100 units = 1 R/h). Below the first
threshold (500 units, 5 R/h) the player is safe. Above it, eight severity
levels apply escalating potion effects: 500, 1000, 2000, 3000, 4000, 5000,
6000 and 7000 units (5 to 70+ R/h). The highest level starts at 7000 units and
adds instant damage on top of the escalating potion effects. Thresholds and the
effect list of every level (`level_thresholds`, `level_effects_1` …
`level_effects_8`, `effect_duration_ticks`) are configured in `UI-Shared.toml`
under `[radiation]`.

Documented exposure sources include:

- ancient debris carried in a player's inventory;
- basalt deltas and the End;
- selected weapons/equipment such as mace, trident and elytra;
- the reactor and other configured environmental sources.

### Protection and measurement

- Hazmat protection is a custom armor trim registered by the plugin (no
  datapack): trim material `ui:hazmat` (netherite palette) combined with trim
  pattern `ui:hazmat` (silence shape). Only armor pieces carrying BOTH give
  protection.
- The Hazmat smithing template is crafted in a Crafter only (7 diamonds, 1
  Lead Ingot in the center, 1 iron block) and applied at a smithing table with
  any trimmable armor + a Lead Ingot as the addition item.
- Each enabled armor-trim piece reduces all incoming radiation by 24% (max 96%
  for a full set, so players still take some radiation). The armor trim scan
  runs every 20 ticks by default (`hazmat.scan_interval_ticks`); per-piece
  protection is `hazmat.protection_per_piece` (default 0.24).
- All positive radiation sources go through `RadiationApi`; protection is
  applied to the incoming amount only (stored dose is not multiplied again).
- The main radiation tick, effect pulse and dosimeter refresh are
  configurable in `[radiation]` (`tick_interval_ticks`, `effects_interval_ticks`,
  `dosimeter_interval_ticks`). Defaults: radiation tick, effect pulse and
  dosimeter refresh all run every 20 ticks (1 s), with a 21-tick effect
  duration (continuous, no gap, minimal lingering). Space radiation
  (`space_radiation`, default 10)
  is applied every main radiation tick while the player is in the space
  dimension.
- **Natural decay formula**: base natural decay each main tick is computed by
  `radiation.natural_decay_formula` (default `natural_decay * rad / 1000`,
  matching the proportional behavior where 100 units decay by 1 per second).
  The expression has `rad` (current radiation) and `natural_decay` variables,
  arithmetic and comparison operators, `&&`/`||`/`!`, ternary
  `condition ? a : b`, and `abs`, `sqrt`, `min`, `max`, `clamp`, `floor`,
  `ceil`, `round`, `pow` functions. Invalid formulas warn and fall back to the
  default; non-finite or negative results decay nothing. Sneak/water bonuses
  are applied after the formula.
- **Sneak decay window**: while sneaking with radiation at or above the first
  level threshold, natural decay uses a multiplier that starts at
  `radiation.sneak_decay_multiplier` (default 2x) and falls linearly to 1x over
  `radiation.sneak_window_ticks` (default 200 ticks / 10 s). The bonus applies
  only while actually sneaking; stopping and re-sneaking during the active
  window restores it with the remaining time (no reset), and holding sneak
  past the window ends it. Sneak state is checked every
  `radiation.sneak_check_interval_ticks` (default 20).
- **Water decay bonus**: feet or head block in water gives
  `radiation.water_decay_multiplier` (default 2x); both in water gives
  `radiation.water_full_decay_multiplier` (default 3x). Checked every
  `radiation.water_check_interval_ticks` (default 20). Water and sneak bonuses
  stack additively (2x + 2x = 3x total).
- A Dosimeter reports radiation level in the action bar; the R rate is signed
  (`+0.10` increasing, `-0.10` decreasing, `0.00` at zero) and includes all
  radiation factors tracked by the API.
- Eating lowers radiation by `(nutrition + saturation) × radiation.food_reduction_multiplier` when the player's radiation is at or above the first level threshold (default 500). Nutrition and saturation come from the consumed item's `minecraft:food` component; the multiplier defaults to 1.0 and fractional reductions are kept.
- **Soft and hard limits**: `radiation.soft_limit` (default 10000) reduces every normal increase (all sources through `RadiationApi`) based on the current radiation: the incoming amount is multiplied by `clamp((2 × soft_limit − current) / soft_limit, 0, 1)`. At the soft limit 100% passes, at 1.5× the soft limit 50% passes, at 1.75× 25% passes and at 2× no increase passes. Admin commands bypass the soft limit. `radiation.hard_limit` (default 20000, must be ≥ `soft_limit`) clamps stored radiation everywhere, and `/ui radiation add|set|remove` refuses any target above it with error `031` ("target value out of range", showing the max); for `all` the whole command is refused before mutating anyone. The Dosimeter shows the real stored dose and the real post-reduction rate.
- Administrators can enable a persistent overlay with **/ui radiation show on <player|all>** and disable it with **/ui radiation show off <player|all>**. The overlay state is saved per player in SQLite (`player_settings.radiation_view_enabled`) and survives restarts, quits and `/ui reload`. The same command tree administers radiation levels: `/ui radiation add|set|remove <amount> <player|all>`, `/ui radiation reset <player|all>` and `/ui radiation check <player|all>`.

The overlay uses the Dosimeter-style readout. Command access uses the OP-by-default permission tree `ui.command.radiation` (umbrella) and `ui.command.radiation.show|add|set|remove|reset|check`.

Radiation-related values and sources are configured in the relevant shared/structure TOML files. Player-facing radiation texts (food reduction, dosimeter readout, Hazmat template name/lore, and all `/ui radiation` responses) live under `[messages.radiation]` and `[messages_ru.radiation]` in `UI-Shared.toml`; radiation limit keys (`soft_limit`, `hard_limit`) live under `[radiation]`, and command parameter limits (`min_amount`, `max_amount`, `display_decimals`, `units_per_roentgen`) live under `[radiation.command]` in the same file.

## Homes and teleportation

The suite documents:

- personal homes: **/ui home teleport [name]**, **/ui home set [name]**, **/ui home delete [name]**, **/ui listhomes** (**/ui sethome** and **/ui delhome** remain aliases; a bare **/ui home** only prints usage);
- other players' homes: **/ui home list &lt;player&gt;** requires **ui.command.home.list.other** and prints a warning before the list; **/ui home delete &lt;player&gt; &lt;name&gt;** requires **ui.command.home.delete.other** and must be confirmed with **confirm** within the configured timeout;
- console home administration: **/ui home teleport &lt;player&gt; [name]** and **/ui home set &lt;player&gt; [name]** act on the named player's body/location; console deletion of another player's home runs directly without the pending-confirmation step;
- server spawn: **/ui spawn teleport**, **/ui spawn set**, **/ui spawn delete** (**/ui setspawn** remains an alias; delete is OP-only; a bare **/ui spawn** only prints usage);
- random teleport: **/ui rtp**;
- dimension/world menu: **/ui changedimmension**;
- nearby-player and coordinate utilities: **/ui near**, **/ui getpos**, **/ui askpos**, **/ui uuid**.

Player homes and related settings are persistent. Random teleport and cross-dimension operations may have cooldowns, world filters or permission checks.

## Chat and communication

UI-Chat provides configurable chat formatting, per-group/per-world formats, player mentions and filtering.

Documented behavior includes:

- mentions such as **@everyone** and **@player**;
- configurable ping notifications and sound preferences;
- wildcard and regular-expression chat filtering;
- Cyrillic-aware filtering;
- chat channels, including local, global, world, private and admin-oriented channels;
- Markdown formatting in player messages (`chat.player_markdown`, default `true`): bold, italic, strikethrough, code, code blocks, headings, lists, quotes, links and tables are converted to MiniMessage; raw MiniMessage tags from players stay escaped when `chat.player_minimessage` is `false`;
- clear-chat and broadcast operations.

Permission bypass nodes exist for selected chat filtering and channel features. Do not grant bypasses to users who should be subject to moderation filters.

## Tab, scoreboard, bossbar and MOTD

UI-Display provides configurable presentation systems:

- tab list;
- scoreboard with MiniMessage gradients/rainbows and placeholders;
- bossbar;
- server MOTD.

Players can toggle some of these displays through commands such as **/ui scoreboard on|off** and **/ui bossbar on|off**. Group/world-specific formatting and placeholders are configured in the owning TOML files.

See [Built-in placeholders](placeholders.md).

## Player state and equipment effects

The player-oriented addons include:

- armor-material and armor-trim potion effects;
- configurable effect, amplifier, duration and update intervals;
- item integrity (0–100%) with anvil repair/combination and XP-based mending;
- charged totem mechanics (vanilla totems count as 1 charge; anvil-charged totems spend one charge per death and revert to vanilla at 1; controlled via `/ui totemcharge`);
- elytra wear;
- vanish system;
- minecart speed and related effects;
- player action utilities such as heal, feed, fly, god mode and suicide countdown.

Most equipment effects are controlled through **UI-Player.toml** or the appropriate addon TOML. Inspect the bundled defaults for exact effect names and intervals.

## Sculk growth and contact hazards

The world feature set includes two related but independently configurable systems.

### Persistent sculk growth

The growth system periodically pulses loaded sculk catalysts so vanilla sculk spreading can continue. It follows vanilla replaceability behavior rather than replacing arbitrary blocks. It supports world allow/deny lists and has a persisted enable/disable switch.

- **/ui sculk status**
- **/ui sculk start**
- **/ui sculk stop**
- **/ui sculk purge [-l &lt;limit&gt;]**

The [sculk] section in **UI-World.toml** controls pulse intervals, per-pulse catalyst limits, performance thresholds and world filters.

**/ui sculk purge** is maintenance, not a switch: it clears the vanilla charge cursors that every loaded catalyst block entity is ticking, so a lag spike caused by already-accumulated charges stops immediately instead of waiting for them to decay. Without `-l` every charged catalyst in the loaded chunks is purged; `-l <limit>` caps one run at N catalysts (run the command again for the next batch), which keeps a large world responsive. It also clears catalysts the plugin does not track (vanilla mob deaths, generated ancient cities) and works while growth is disabled. The command requires **ui.command.sculk.purge** (OP by default), reports how many charges were removed from how many catalysts, and warns when nothing was found.

> **Do not use large `charge_per_pulse` values (50, 100, ...).** Each pulse adds a
> new charge cursor to the catalyst's block entity; cursors do not merge, and
> every cursor probes all six neighbouring faces on every server tick until its
> charge decays. A large charge therefore becomes permanent per-tick load in
> `Level.tickBlockEntities` (`SculkSpreader.updateCursors`) and shows up as lag
> minutes after the pulse, even though the pulse itself was cheap. Keep
> `charge_per_pulse` in the 3-10 range and keep `interval_ticks` at least
> `2 x charge_per_pulse`, so cursors decay before the next bloom is added.
> Prefer a shorter `interval_ticks` (or more catalysts per pulse) when growth
> feels too slow - growing "wider" is cheap, growing "harder" is not.

### Sculk contact hazards

A separate hazard module can apply effects when a player stands near/on configured sculk blocks. Documented rules include wither, evoker fangs, slowness and mining fatigue. Each hazard rule has its own enable switch, block list, offset/radius, effect duration/amplifier and visual settings.

Important details:

- creative and spectator players are skipped;
- the hazard bypass requires an explicitly granted **ui.sculk.hazards.bypass** node;
- Wildcard nodes such as ui.* and * and ordinary OP status do not satisfy that exact-grant check;
- the hazard module is independent from the sculk-growth start/stop switch.

The [sculk.hazards.*] sections in UI-World.toml provide per-rule settings.

## Nether portal breaking

The portal feature can break a Nether portal naturally when a matching player or entity enters it. The obsidian frame remains.

Settings in [nether_portal] within **UI-World.toml** include:

- master enable;
- scan interval;
- target mode (players or entities);
- world mode (all, whitelist or blacklist);
- allowed world/dimension identifiers;
- portal delay gamerule enforcement and its interval.

Commands:

- **/ui netherportal status**
- **/ui netherportal on**
- **/ui netherportal off**
- **/ui netherportal mode player**
- **/ui netherportal mode entity**

The status action is documented as public; changing state or mode is permission-controlled.

## Meteors

The Meteor module periodically spawns a meteor near a random player in configured worlds. A meteor is represented by a falling block-display sphere, creates an impact/explosion and leaves a meteorite deposit/crater.

The shell of the meteorite is built from the weighted `[meteor.blocks]` table (default: deepslate, cobbled deepslate, basalt and magma block, all equally likely). Its single center block is chosen by the weighted `[meteor.types]` table: `wet` (water), `hot` (lava), `basic` (blackstone), `ore` (a random entry of `[meteor.core_ores]`) and `ancient` (ancient debris). Every type has the same chance except `ancient`, which is five times rarer by default (`0.2`).

`[meteor.size]` picks the sphere radius (default `range` `1-8`) using the same `static`/`list`/`range` modes as the cooldown. The explosion scales with the radius through `[meteor.explosion]`: `power = base + per_size * size`, defaulting to `2 + 3 × size` with a hard cap of `30` (radius 2 still gives power 8). `[meteor.cooldown]` controls the spawn timer (`static`, `list` or `range` mode, time values with `s`/`m`/`h`/`d` suffixes, default `40m-50m`). The `/ui meteor spawn [count]` command can force a spawn (OP by default); `/ui meteor status` shows the time until the next meteor for everyone, while `skip`, `unskip` and `reset` control the timer (OP). A skipped meteor does not spawn and the timer starts over.

## Additional world and utility features

Other documented features include:

- void protection;
- wireless redstone — same-dimension links only, limited by `wireless_redstone.max_distance` (default 64 blocks) and to at most `wireless_redstone.max_connections` devices per block (default 64, shown as `X/Y` in the status; excess links are pruned farthest-first on startup/reload); the custom **WR Binder** item (wooden spear base, 128 durability by default) opens a chat menu with ON/OFF/STATUS buttons on Shift+RMB and is the only way for a player to enable/disable their binding mode; using the item unlocks `/ui wirelessbind` for that player for `wireless_binder.unlock_window` (default `1m`, units `s`/`m`/`h`/`d`) and openings are rate-limited by `wireless_binder.cooldown` (default `1s`; during the cooldown the item silently refuses and shows a `%remaining%`/`%total%` action bar; `0` with any unit disables the cooldown); `/ui wirelessbind [player] status` lists the devices linked to the block the player looks at and offers per-device and disconnect-all buttons; console must name the player and the lookup/ray-trace runs from that player's eyes. Status reach follows the player's `block_interaction_range` attribute (soft limit) and is capped by `wireless_redstone.status_hard_limit` (hard limit, default 64);
- block friction and collapse mechanics;
- dragon-egg mechanics;
- magnet attraction;
- unbreakable-block breaker;
- death logger and death bell;
- glass breaking;
- boosted cobweb;
- shield slowness;
- terracotta speed;
- entity locator;
- meteor showers;
- world clock/timeline behavior.

These features are modular. Check **/ui modules** and the relevant TOML file before assuming a feature is enabled.
