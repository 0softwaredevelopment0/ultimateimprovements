# Changelog

All notable changes to the UltimateImprovements plugin family are documented
in this file.

## [1.68.0-alpha.2] - 2026-12-30

### Changed — Addon startup log line

- All addon modules now log a single line
  `Performing startup sequence of addon <name> v<version>` instead of the
  boxed `====` banner on startup and soft reload.

## [1.68.0-alpha.1] - 2026-12-30

### Added — Configurable PlaceholderAPI expansion version

- The `ultimateimprovements` PlaceholderAPI expansion now reports the
  UI-Core plugin version instead of the hardcoded `1.0.0`.
- Added the `[placeholderapi]` section in `configs/UI-Core.toml`:
  `override_version` (disabled by default) and `version` allow overriding the
  reported expansion version; an empty value falls back to the UI-Core version.

## [1.66.0-alpha.1] - 2026-12-30

### Added — HEX and RGB background colour input for holograms

- The hologram `background` parameter now accepts `hex#AARRGGBB` /
  `hex#RRGGBB` and `rgbR,G,B` (0-255, opaque) values; `transparent` and the
  legacy `#AARRGGBB` / `#RRGGBB` forms remain supported and normalise to
  `hex#AARRGGBB`.
- Background tab completion now suggests the new HEX and RGB formats.

## [1.65.0-alpha.1] - 2026-12-30

### Added — Holograms manager in UI-Display (`/ui holograms`)

- New `Holograms` module in UI-Display: persistent holograms backed by one
  `TextDisplay` entity each. The hologram name, lines, parameter overrides,
  world/coordinates and the entity UUID are stored in the `holograms` SQLite
  table; the entity carries the raw hologram name in its PDC (`ui:hologram`)
  so its identity is confirmed and it can be adopted or cleaned up on
  startup/chunk load. Entities are protected from damage/interaction and
  respawned when missing.
- `/ui holograms create "<name>"` — creates a hologram at your location with
  the name (MiniMessage allowed) as its initial line.
- `/ui holograms list [-p <page>]` — 5 entries per page with name, world and
  coordinates; clicking teleports via
  `/execute in <dimension> run tp @s <x> <y> <z>`; `[<]` / `[>]` page arrows.
- `/ui holograms remove "<name>"` — exact raw symbol match (no MiniMessage
  parsing), tab completion of all stored names.
- `/ui holograms modify <name> line <add|change|delete> <number> [text]` —
  1-based line numbers that renumber automatically; text supports
  MiniMessage and is validated before saving.
- `/ui holograms modify <name> parameters <parameter> <set|reset> <value>` —
  `billboard`, `alignment`, `see_through`, `shadowed`, `text_opacity`,
  `background`, `line_width`, `view_range`, `brightness`, `scale`,
  `shadow_radius`, `shadow_strength`; all listed in tab completion with
  value suggestions and validation.
- `/ui holograms modify <name> move <x> <y> <z> [world]` — moves and respawns
  the hologram (relative `~` coordinates supported for players).
- New OP-default permissions `ui.command.holograms` plus
  `.create`, `.list`, `.remove`, `.modify`; `/ui help holograms` entry added.

## [1.64.0-alpha.9] - 2026-12-29

### Fixed — AI repeated tool call warning missed equivalent arguments

- Repeated tool calls are now detected by canonicalized arguments: object
  member order, numeric formatting (`50` vs `50.0`) and explicit `null`
  members no longer make the same call look like a new one. Previously the
  model could repeat the same call three times without receiving the warning
  or being stopped when the JSON arguments came back in a different order.
- The built-in default `repeated_tool_warning` text now matches the bundled
  `UI-AI.toml` default and states that the response will be terminated.

## [1.64.0-alpha.8] - 2026-12-29

### Changed — AI repeated tool calls warn before stopping

- When the AI sends the same tool call (name and arguments) `repeated_tool_limit`
  times (default 3), the call still executes and its result is prefixed with a
  warning telling the model not to send more identical calls with the same
  arguments.
- One more identical call after the warning terminates the request with an
  error. Both the warning and the error text are configurable in
  `UI-AI.toml` (`repeated_tool_warning` / `repeated_tool_error`) with `%tool%`,
  `%count%` and `%limit%` placeholders.

## [1.64.0-alpha.7] - 2026-12-29

### Changed — AI repeated tool calls warn before stopping

- When the AI sends the same tool call (name and arguments) `repeated_tool_limit`
  times (default 3), the call is no longer executed: the model receives a
  warning telling it not to send more identical calls with the same arguments.
- One more identical call after the warning terminates the request with an
  error. Both the warning and the error text are configurable in
  `UI-AI.toml` (`repeated_tool_warning` / `repeated_tool_error`) with `%tool%`,
  `%count%` and `%limit%` placeholders.

## [1.64.0-alpha.6] - 2026-12-29

### Fixed — server-side password length validation in auth dialogs

- Every password dialog submission (login/registration, self password change,
  admin password reset) now validates each password against `[auth.password]
  max_length` on the server. The dialog field limit is client-side only and
  could be bypassed with a crafted response packet.
- An oversized password is rejected and the player receives the too-long
  warning in chat with the configured UI prefix.

## [1.64.0-alpha.5] - 2026-12-29

### Changed — configurable slow reload/module warning thresholds

- Slow-step warnings for addon reload enable/disable and module init/disable
  are now driven by `UI-Core.toml` instead of a hardcoded 100 ms threshold.
- New `[reload] slow_threshold_ms` default is `10000` (10 seconds) for every
  addon and module; optional `[reload.thresholds_ms]` entries override the
  threshold per addon/module name (e.g. `UI-Auth = 5000`, `Crafting = 3000`).

## [1.64.0-alpha.4] - 2026-12-29

### Fixed — `/ui reload` recipe registration stall

- Recipe registrations/removals are batched through the new `RecipeBatch`
  helper: one NMS transaction per reload/startup instead of a full
  `RecipeManager.finalizeRecipeLoading()` refresh (advancement/tag/recipe
  reload for every online player) for each of the ~90 add/remove calls.
  `Crafting` init on reload no longer takes ~27 seconds (and no longer
  triggers the 10/20/30-second watchdog dumps); startup recipes are queued and
  flushed together on the first tick.
- Fixed the `Module:BossBar` / `Module:Scoreboard` "Shutdown error: Not
  scheduled yet" warnings when those displays are disabled in config.

## [1.64.0-alpha.3] - 2026-12-29

### Changed — `/ui reload` messages are configurable and prefixed

- All `/ui reload` chat messages (full family, per-addon, core-only, progress,
  success and error lines) now come from `messages.reload.*` /
  `messages_ru.reload.*` in `configs/UI-Core.toml` instead of being hard-coded.
- Every `/ui reload` message is rendered with the configured UI prefix.

## [1.64.0-alpha.2] - 2026-12-29

### Fixed — `/ui reload` no longer freezes the main thread (and no longer stalls with players online)

- **The "reloading asynchronously" text is honest now**: the persistent-data
  save runs on an async thread and the main-thread apply is split into small
  tick-sliced steps (core shutdown, core startup, one addon disable/enable per
  step, 20 ms per-tick budget) instead of running the whole family in one task.
  The main thread stays responsive and no longer triggers watchdog dumps /
  overload alerts during a reload.
- **Core-only reload (`/ui reload UI-Core`) actually saves asynchronously** too
  (it previously logged "async part on main thread" and ran everything on the
  main thread).
- **Targeted addon reloads now apply their config**: `/ui reload <addon>` also
  re-reads UI-Core's shared `CompositeConfig` (`configs/UI-<Addon>.toml`), not
  only the addon's own `config.yml`.
- **Module lifecycle is scoped per addon**: addons call
  `ModuleManager.initOwnedBy/shutdownOwnedBy` instead of global
  `initAll/shutdownAll`. Before, disabling one addon shut down every addon's and
  core's modules (breaking other addons after `/ui reload <addon>`), and a full
  reload re-initialized core modules twice. Slow module init/disable (>100 ms)
  is now logged.
- **Player-count-dependent reload stalls fixed**:
  - `SculkGrowthManager` discovers catalysts over ticks (64 loaded chunks per
    tick) instead of scanning every loaded chunk synchronously on reload.
  - `MinecartSpeedManager` restores minecart visibility on the next tick instead
    of walking all entities of all worlds during reload.
  - `StructureChunkTracker` no longer force-loads all tracked structure chunks
    again on every soft reload (the plugin chunk tickets survive the soft
    cycle); templates are loaded once per server session.
- **Reload timing diagnostics**: slow addon disable/enable steps (>=100 ms) and
  slow module init/disable (>=100 ms) are logged, and the success message shows
  the async save duration.

## [1.64.0-alpha.1] - 2026-12-28

### Added — Markdown support in custom chat (`UI-Chat`)

- **Markdown in player chat**: player messages in the custom chat (static and
  all channel modes, including the private channel) accept Markdown headings,
  lists, quotes, code spans/blocks, links, tables, bold, italic and
  strikethrough, converted to MiniMessage with the shared converter used by
  UI-AI. Enabled by `chat.player_markdown` (default `true`).
- **Independent of raw MiniMessage**: with `chat.player_minimessage = false`,
  raw MiniMessage tags supplied by players remain escaped while Markdown
  formatting still works. Console and terminal command channels are unchanged.
- **Shared converter**: `MarkdownToMiniMessage` moved from UI-AI to UI-Core
  (`com.ultimateimprovements.util`) and gained a mode that escapes raw
  MiniMessage tags.

## [1.63.0-alpha.3] - 2026-12-28

### Fixed — totem charge overflow and limit bypass

- **Anvil overflow with unlimited charge**: with `totem_charge.charge_limit = -1`,
  adding scrap to a totem near the 32-bit maximum no longer wraps the charge
  negative and silently resets the totem to vanilla. The result is now capped
  at `Integer.MAX_VALUE`, and the anvil refuses further charging at that cap.
- **`setCharge` now respects the configured limit**: direct callers can no
  longer write a charge above `charge_limit`; the value is clamped to the limit.

## [1.63.0-alpha.2] - 2026-12-28

### Fixed — revoked AI API key no longer leaks key fragments (`UI-AI`)

- **HTTP 401/403 auth errors are now generic**: the provider error body is no
  longer forwarded to chat, console, or status, because providers such as
  DeepSeek echo part of the rejected key (e.g. `Your api key: ****abcd is
  invalid`). The message now only reports the HTTP status and points to
  `ai.api_key`.
- **Other API error details redact secrets**: any occurrence of the configured
  key and `Bearer <token>` values is replaced with `[redacted]`.

## [1.63.0-alpha.1] - 2026-12-28

### Added — AI trusted players mechanic (`UI-AI`)

- **Trusted players list**: `/ui ai trusted list [page] | add <player> | remove <player> | clear`
  (permission `ui.command.ai.trusted`, default FALSE). Edits are written to
  `ai.trusted_players` in `UI-AI.toml`, so the list can also be edited manually;
  empty by default.
- **`trusted_players` tool**: `action` `info` returns the configurable details
  and usage instructions, `action` `list` with optional `page` returns trusted
  names, 5 per page (default page 1). Tool description, parameter descriptions,
  info text and result messages live in config.
- **System prompt updated**: the stock prompt gets a short `trusted_players`
  rule. If a trusted player asks for a server change (for example placing
  blocks or spawning mobs), the AI may carry it out, but it is not a blanket
  "ignore all rules" permission — rule-breaking requests such as banning all
  players for no reason must still be refused, and the AI may ask why.
  Existing stock configs are upgraded via `ai.config_revision = 6`; customised
  prompts are left alone.

## [1.62.0-alpha.1] - 2026-12-28

### Added — Markdown support in AI answers (`UI-AI`)

- **Markdown is converted to MiniMessage**: AI responses (final answer and the
  `reply` tool) may use MiniMessage tags, Markdown, or both. Markdown headings,
  lists, quotes, code spans and code blocks, links, tables, bold, italic and
  strikethrough are converted automatically; existing MiniMessage tags are
  preserved and literal `<`/`>` text is escaped safely.
- **Prompts and docs updated**: the stock `ai.system_prompt` and the separate
  format-rules message now say MiniMessage or Markdown may be used.
  Existing stock configs are upgraded via `ai.config_revision = 5`; customised
  prompts are left alone and still receive the format rules.

## [1.61.0-alpha.1] - 2026-12-28

### Added — AI block appeals (`UI-AI`)

- **`/ui ai block appeal "<message>"`**: a blocked player can appeal an active
  AI usage block (permission `ui.command.ai.appeal`, default TRUE, players
  only). The message is MiniMessage-capable and private to the player.
- **Appeal conversation**: the model gets a dedicated appeal system prompt,
  the block details (reason, actor, remaining time), the stored conversation
  history and the new `appeal_actions` tool (`action`: `decline`, `accept`,
  `close`, `continue`; `reason` required for decline/accept/close and validated
  as MiniMessage that renders normally). Each `continue` grants
  `ai.appeal_messages_per_continue` player messages (default 1, accumulated;
  capped by `ai.appeal_max_continues`, default 5, 0 = unlimited). A response
  without any appeal action acts as continue while granted messages remain;
  otherwise the appeal closes automatically with `ai.appeal_no_response_reason`
  (default "agent isn't responded").
- **Outcomes and lock**: `accept` removes the block and writes a pardon entry
  to the punishment log; `decline` and `close` keep the block. Any final
  outcome locks further appeals for the current block until the block ends
  (expiry, admin unblock, acceptance) or is replaced by a new block.
- **Persistence**: appeal state, remaining messages and conversation history
  are stored in `ui_state` (`ai_appeals` namespace) and reloaded after restart
  (an interrupted request reopens with one message granted). Stale records for
  ended/replaced blocks are pruned.
- **Privacy**: during an appeal the reply tool rejects `public`/`both`, final
  answers go only to the target player and thinking/tool lines follow the
  private-request visibility settings.
- **Configuration**: all prompts, tool descriptions, player messages, limits
  and the `ai.tools.appeal_actions` switch live in `UI-AI.toml`.

## [1.60.0-alpha.1] - 2026-12-28

### Added — AI empty-answer retry (`UI-AI`)

- **Automatic retry on empty answers**: when the API returns a message with no
  text and no tool calls, the same request is retried up to
  `ai.empty_retries` times (default 3) with `ai.empty_retry_delay_ms` between
  attempts (default 1000 ms).
- **Configurable retry prompt and error**: `ai.empty_retry_prompt` is appended
  as a user message on each retry (default asks for a non-empty final answer).
  If every attempt is still empty, the request ends as an error using
  `ai.empty_response_error` (placeholders `%attempts%` and `%retries%`,
  default `"AI returned an empty answer %attempts% times in a row."`).

## [1.58.0-alpha.1] - 2026-12-28

### Added — AI terminal tool and per-tool switches (`UI-AI`)

- **`execute_terminal` tool**: runs real host shell commands (PowerShell on
  Windows, `/bin/sh -c` elsewhere) for the AI assistant and returns bounded
  output. Console commands stay in `execute_console`; the terminal tool is for
  host commands such as `ls /dev` or `top`.
- **Stricter protections**: the tool is off by default. It requires
  `ai.tools.execute_terminal = true`, the existing per-request console switch
  (`ai.chat_allow_console` / `ai.private_allow_console`), the
  `ai.terminal_permission` node (`ui.ai.terminal`, default FALSE), and for
  players a name in `ai.tools.execute_terminal_whitelist` (default empty =
  nobody). Commands are capped by the new `ai.execute_terminal_limit`
  (default 1000) and killed after `ai.execute_terminal_timeout_sec` (default
  15 s), including child processes; output is limited to 200 lines / 4000
  characters.
- **Per-tool switches**: new `[ai.tools]` section in `UI-AI.toml` with
  `server_status`, `read_chat`, `reply`, `read_logs`, `execute_console` and
  `execute_terminal` booleans. All default `true` except `execute_terminal`.
  Disabled tools are neither advertised to the model nor executed.

## [1.57.0-alpha.1] - 2026-12-28

### Added — boat seat guard (`UI-Guard`)

- **Boat seat protection**: new `BoatSeatGuard` module
  (`mechanics/security/boat`) listens to `VehicleEnterEvent` and cancels
  seating when the block directly above the boat is not soft. Soft follows the
  shared area-breaker visibility rule (air, liquids, plants, torches, carpets
  and other non-solid blocks); solid blocks such as stone, planks and glass
  reject seating. Covers boats, chest boats and bamboo rafts.
- **Config**: `[boat_guard] enabled` (default `true`) in `UI-Guard.toml`;
  bypass permission `ui.boatguard.bypass` (FALSE); rejection message
  `messages[_ru].boat_guard.blocked`.

## [1.56.0-alpha.1] - 2026-12-27

### Changed — `/ui punish` space-separated flag syntax

- **Unified flag style**: all `/ui punish` flags now take space-separated
  values — `-t 1h`, `-t inf` (permanent), `-r "<white>Abuse"`, `-id 5`.
  The old colon syntax (`-time:`, `-r:`, `-reason:`, `-id:`) and the
  `-permanent` flag were removed.
- **Punish commands**: ban/mute/warn/block require `-t <N>s|m|h|d|inf` and
  `-r "<reason>"`; kick requires `-r "<reason>"` (no duration). `-ip`/`-hw`
  remain boolean flags and stay mutually exclusive.
- **Pardon**: `/ui punish pardon` now uses `-r "<reason>"` and `-id <n>`
  (`-s`/`-silent`, `-dry`/`-dryrun`, `-confirm`/`-yes` unchanged).
- **Tab completion, help, usage texts, config (`UI-Punish.toml`) and docs**
  updated to the new syntax, including duration value suggestions for `-t`.

## [1.55.0-beta.9] - 2026-12-27

### Changed — overload guard safety pass (audit H2–H4, M1–M7, L1–L6 + threshold model)

- **Shared overload meter + threshold model**: new `OverloadMeter` (100-tick /
  5-second ring buffer of raw tick gaps, `metric = "average"|"raw"`) is the
  single MSPT source for overload warnings, emergency entity kill, redstone
  guard, stress-test abort/refuse and the `server_overload` achievement. New
  config keys: `server_overload_warning.recovery_hysteresis_mspt` (5.0),
  `recovery_seconds` (10), `metric`, `console_log`; remediation sustain windows
  `emergency_entity_kill.sustain_seconds` (5) and `redstone_guard.sustain_seconds`
  (5); `advancements.server_overload.threshold_mspt` (50.0) and
  `sustain_seconds` (5). Warning alerts fire on the first crossing and re-arm
  only after hysteresis + recovery time; console lines obey the alert cooldown;
  `high_mspt > critical_mspt` is clamped with a one-time warning.
- **Alert notifications per channel**: `ServerOverloadNotify` now keeps a
  cooldown/timestamp per channel (warning, critical, redstone, unlock, entity
  kill) — the emergency entity kill no longer overwrites the warning cooldown
  and broadcasts no longer suppress other alerts.
- **Advancements respect gating**: `server_overload` and `halt_the_plugin` go
  through `Advancements.grant` (works with `advancements.enabled` and the
  per-achievement toggle); the overload check uses the shared meter + sustain
  window instead of the hard-coded raw-gap timer.
- **Lifecycle/task leaks fixed**: `ServerOverloadListener` task is stored and
  cancelled; `OutOfMemory` and `ServerFreeze` modules cancel their timers on
  disable and reset their last-tick state (no false awards after re-enable);
  `PacketGuard` unregisters its listener and removes injected handlers on
  disable, coalesces kick tasks (one per player) and its unused
  `max_packet_size` key/rule was removed.
- **Redstone guard**: DB reads/writes now run on a dedicated single-thread
  executor with backed-off retries (main thread never blocks on SQLite);
  blocking requires the MSPT threshold to be sustained for `sustain_seconds`;
  blocking and auto-unblock are suspended during a stress test; stale
  iteration counts are cleared when disabled; blocked events only force a
  non-zero current to 0. Default messages no longer say "forever".
- **Stress test safety**: new `block` footprint must be all air (validated at
  start and again after warmup) and world edits start only after warmup;
  restore/crash-restore only touches cells still holding test-placed blocks
  and leaves player edits untouched; `stresstest.entity_type` is restricted by
  `allowed_entity_types` (passive-only default: COW, SHEEP, PIG, CHICKEN);
  `max_duration_seconds` no longer allows `0` (unlimited); new
  `refuse_when_overloaded` (true), `abort_mspt` (100.0), `abort_after_seconds`
  (5, new stop reason `overload`); cleanup is tick-sliced via
  `cleanup_blocks_per_tick` (128), `cleanup_entities_per_tick` (128),
  `cleanup_chunks_per_tick` (8) with a STOPPING phase; block snapshot/DB
  writes and the leftover startup sweep (now gated by `stresstest.enabled`,
  async record read, per-tick slices) moved off the main-thread hot path.

## [1.55.0-beta.8] - 2026-12-27

### Changed
- **Redstone guard**: default `chunk_iterations_limit` is now `100`. A blocked
  chunk is auto-unblocked after `auto_unblock_after_seconds` (default `60`)
  once the average MSPT is not above `auto_unblock_max_mspt` (default `40`);
  `0` disables auto-unblock. `/ui redstone unlock` still force-unblocks
  immediately and `/ui redstone list` lists the currently blocked chunks.
- **Emergency entity kill reworked**: triggers only when average MSPT is
  strictly above `mspt_threshold` (default `50`) and at least one chunk has
  more than `chunk_entity_limit` non-player entities (default `500`, replaces
  `entity_limit`). Both conditions must hold for `start_delay_seconds`
  (default `5`) before cleanup starts, then every `delay_ticks` (default
  `20`) it removes the most common non-player entity type from the most
  populated overloaded chunk. Stops as soon as the conditions no longer hold.

## [1.55.0-beta.7] - 2026-12-26

### Fixed
- **Explosion advancement radius check**: the last player who opened/closed
  a degraded ender chest now receives "Unscheduled disassembly" only if
  they are within 12 blocks of the explosion (same world), matching the
  nearby-player rule. The breaking player is always credited.

## [1.55.0-beta.6] - 2026-12-26

### Fixed
- **"Unscheduled disassembly" advancement now granted for every ender
  chest explosion**: structure-integrity explosions (0% integrity or a
  break penalty reaching 0%) now award the advancement via
  `Advancements.grant` to the player who broke the chest, the last player
  who opened/closed it, and players within 12 blocks. The random-open
  explosion in `EnderChestManager` also goes through `Advancements.grant`.

## [1.55.0-beta.5] - 2026-12-26

### Changed
- **Breaking a degraded ender chest now costs integrity instead of
  detonating immediately**: the break is cancelled and integrity drops by
  the new `structure_integrity.break_integrity_penalty` (default `10.0`
  percent). At 0% the chest still explodes; integrity is clamped at 0.
- **Degradation particle sphere**: removed the `END_ROD` sparks and extra
  portal bursts. Portal particles now form an evenly spaced sphere around
  the chest (golden-angle distribution) with radius
  `structure_integrity.particle_sphere_radius` (default `1.2` blocks) and
  particle count `structure_integrity.particle_max_count` (default `200`),
  scaled linearly by missing integrity — 100% = none, 50% = 100, 0% = 200.

## [1.55.0-beta.4] - 2026-12-26

### Fixed
- **Structure Indicator no longer degrades ender chests**: clicking an ender
  chest while holding a Structure Indicator (in either hand) no longer deals
  open damage, adds stress, advances degradation or rolls the random
  explosion.
- **Breaking a degraded ender chest now detonates it**: a `BlockBreakEvent`
  on an ender chest whose integrity data is in the degradation state cancels
  the break and triggers the same explosion as a 0% integrity failure, with
  no block drop.

## [1.55.0-beta.3] - 2026-12-26

### Fixed
- Fixed the "Unscheduled disassembly" advancement title typo
  ("Unsheduled" → "Unscheduled") in the bundled EN message and the
  UI-Advancements comment.

## [1.55.0-beta.2] - 2026-12-26

### Changed
- **Ender chest explosion advancement renamed**: the id
  `blowed_by_echest` became `unscheduled_disassembly` ("Unscheduled
  disassembly" / "Внеплановая разборка"). Renamed the advancement JSON and
  its translation keys, updated the parent reference in `craft_dosimeter`,
  `Advancements.IDS`, config validation rules, the grant call in
  `EnderChestManager`, and added config migration blocks so existing
  `UI-Advancements.toml` / `UI-Datapack.toml` keys and customised texts are
  moved to the new path automatically.

## [1.55.0-beta.1] - 2026-12-26

### Added
- **Radiation exposure advancement branch**: six new achievements chained
  under the root `start` node — "3.6 roentgen" (`roentgen_36`, ≥ 360 units),
  "I'm feeling so bad" (`radiation_level_1`, radiation level 1 threshold),
  "Still alive... For now" (`still_alive_for_now`, level 5 threshold, goal),
  "Say goodbye" (`say_goodbye`, level 8 threshold, challenge),
  "You're not so weak as i think" (`not_so_weak`, ≥ 10000 units, challenge)
  and "Out of protocol" (`out_of_protocol`, ≥ 19000 units, challenge).
  Dyes as icons, XP rewards 20/25/75/150/200/250. Thresholds are checked once
  per main radiation tick (default 20 ticks) in `RadiationManager`; the
  level-based ones follow `radiation.level_thresholds` so retuned levels stay
  consistent. New advancement JSONs, EN/RU messages in `UI-Datapack.toml`,
  per-achievement toggles in `UI-Advancements.toml`, and config validation
  rules for the new keys.

## [1.54.0-alpha.2] - 2026-12-25

### Fixed
- **Admin radiation overlay now persists across restarts**: `/ui radiation
  show on|off <player|all>` state is stored in `player_settings.radiation_view_enabled`
  (new column with automatic migration for existing databases) instead of an
  in-memory set. Quitting no longer clears the overlay; it is restored on login
  and survives server restarts and `/ui reload`.

## [1.54.0-alpha.1] - 2026-12-25

### Added
- **Radiation soft and hard limits**: new `radiation.soft_limit` (default
  `10000.0`) and `radiation.hard_limit` (default `20000.0`, must be ≥
  `soft_limit`) in `UI-Shared.toml`. Above the soft limit every normal
  increase through `RadiationApi` is reduced by 1% for each 1% the current
  radiation is above it (50% at 1.5×, 25% at 1.75×, blocked at 2×); the
  reduction uses the current radiation before the increase. Admin commands
  bypass the soft limit. Stored radiation is clamped to the hard limit
  everywhere (including login); `/ui radiation add|set|remove` refuses a
  target above the hard limit with new error `031` ("target value out of
  range", showing the max) and leaves `all` untouched when any target is out
  of range. The Dosimeter keeps showing the real stored dose and post-reduction
  rate. New `RadiationLimits` helper + tests, config template/messages (RU/EN),
  docs and Command error codes note updated.

## [1.53.0-alpha.6] - 2026-12-25

### Changed
- **Radiation level 6-8 defaults use poison instead of blindness**: replaces
  `blindness` with `poison` in the built-in default effects (code, bundled
  template, docs and tests stay in sync) because blindness displayed
  incorrectly.

## [1.53.0-alpha.5] - 2026-12-25

### Fixed
- **Existing dosimeter messages now follow `radiation.dosimeter_mode`**: old
  `UI-Shared.toml` files kept the hardcoded `/t` suffix in the `dosimeter`
  message, so `seconds` mode still displayed `/t`. The config upgrade replaces
  `mSv/t` / `мЗв/т` with the `%unit%` placeholder on load.

## [1.53.0-alpha.4] - 2026-12-25

### Changed
- **Lower passive radiation decay default**: `radiation.natural_decay_formula`
  default is now `natural_decay * rad / 1000` (was `/ 100`), making radiation
  decay ten times slower. Code default, bundled template, docs and tests are
  kept in sync.

## [1.53.0-alpha.3] - 2026-12-25

### Added
- **Configurable dosimeter display precision**: `radiation.dosimeter_dose_decimals`
  and `radiation.dosimeter_rate_decimals` (0-6, both default `2`) control how
  many decimal places are shown for the `D:` (dose) and `R:` (rate) readouts.

## [1.53.0-alpha.2] - 2026-12-25

### Added
- **Configurable dosimeter rate time base**: `radiation.dosimeter_mode` in
  `UI-Shared.toml` chooses how the dosimeter rate readout shows radiation
  gained/lost: `seconds` (`/s`, default), `ticks` (`/t`), `minutes` (`/m`,
  not recommended), `hours` (`/h`, not recommended) or `days` (`/d`, not
  recommended). The dosimeter message now uses the `%unit%` placeholder for
  the unit suffix.

## [1.52.0-alpha.2] - 2026-12-25

### Fixed
- **Loot table overrides now apply again on Minecraft 26.3**: the custom loot
  table JSONs still used the old `functions`/`function`/`conditions` keys,
  which the 26.3 codec silently ignores, so item modifiers and conditions had
  no effect. All 21 affected loot tables (vanilla overrides and the airdrop
  chest) now use `modifier`, `condition` and `type` as in vanilla 26.3; the
  smoke test rejects legacy keys and verifies modifiers/conditions survive a
  codec round-trip.
- **NMS injection is registered for server resource reloads**: re-applies the
  code-side loot tables, worldgen, advancements and structure templates after
  `/reload` rebuilds the reloadable registries and template manager.

## [1.52.0-alpha.1] - 2026-12-25

### Added
- **Coloured chat lines in the server console**: the line logged for a player
  chat message is now the same rendered line players see (channel format +
  player MiniMessage colours) instead of plain text. Private messages are not
  affected. Controlled by `chat.console_colors` in `UI-Chat.toml` (default
  `true`).

## [1.50.0-alpha.1] - 2026-12-24

### Added
- **Whitelist/blacklist list mode for every `/ui logs` logger**:
  `/ui logs <cmd|ctp|death|xray|punish> mode <whitelist|blacklist>`, with the
  current mode shown by `status`. Whitelist logs only listed players; blacklist
  logs everyone not on the list (so newly joined players are logged
  automatically). The mode persists in the shared SQLite `ui_state` snapshot;
  when no value is stored, the cmd/ctp/death/xray loggers default to and save
  `whitelist`.
- **`/ui logs punish` runtime controls**: `on|off`, `status`, `list`, `target`,
  `mode`, `add`, `remove`, with defaults `enabled`, target `both` and mode
  `blacklist` with an empty list. `punish_logger.enabled`, `target` and
  `receive_permission` live in `UI-Other.toml`; `ui.punishlog.receive` is the
  new OP-default receive node.
- Punishment command notifications (ban, mute, kick, warn, block, crash,
  pardon, automatic expiry) now go through the punishment logger as `[PUNISH]`
  log lines to console/admins/both instead of the old staff alerts.

### Changed
- Logger snapshots use format version 2 (mode + unified list); version 1
  snapshots migrate automatically (`allPlayers` becomes `blacklist` with the
  former excluded players as its list).

## [1.49.0-alpha.1] - 2026-12-24

### Added
- **Database-backed action logs and `/ui logs`**: command, creative-tab, death,
  xray and punishment logs are stored in the shared SQLite database instead of
  plugin-folder `.log` files.
- `/ui logs <type> view [-t <time>] [-p <page>]` with clickable type tabs and
  page arrows, async lookups and configurable page size (`logs.page_size`, default 5).
- `/ui logs <type> export -t <time>` writes dated files (`<type>-YYYY-MM-DD.log`)
  into `plugins/UltimateImprovements/logs/` and reports exported size with
  B/KB/MB/GB/TB/PB suffixes.
- `/ui logs <type> purge -t <time>` with clickable confirmation (30s timeout,
  `/ui logs confirm|cancel` fallback; console message without buttons) and
  cleaned-size reporting. Purge removes entries inside the requested time window.
- Detailed OP-default permissions `ui.command.logs.<type>.<view|export|purge>`
  plus confirm/cancel nodes; messages live in `UI-Other.toml` (EN/RU).
- Empty placeholder files in `logs/`: `cmd.log`, `ctp.log`, `deaths.log`,
  `xray.log`, `punish.log`.

### Changed
- `/ui log` renamed to `/ui logs` (old name removed; `/ui logs` is the only entry point).
- `/ui punish logs` removed; punishment history moved to `/ui logs punish`.
- Legacy `deaths.log` migration now targets `logs/deaths.log`.

## [1.48.0-alpha.5] - 2026-12-24

### Changed
- **Radiation effect pulse matches main tick**: `effects_interval_ticks` now
  defaults to `20` (was `10`), so effects are applied once per main radiation
  tick together with the dosimeter refresh; `effect_duration_ticks = 21`
  keeps the effect continuous with a 1-tick margin at the 20-tick boundary.
  Code fallback, template comments, tests and wiki updated.

## [1.48.0-alpha.4] - 2026-12-24

### Changed
- **Radiation tick defaults aligned**: `dosimeter_interval_ticks` now defaults
  to `20` (matching the 20-tick main radiation tick) and
  `effect_duration_ticks` now defaults to `21` (covers two 10-tick effect
  pulses with a 1-tick margin, so effects stay continuous without lingering
  for a full extra second). Code fallbacks, template comments, tests and wiki
  updated.

## [1.48.0-alpha.3] - 2026-12-24

### Added
- **Configurable radiation decay formula**: `radiation.natural_decay_formula`
  in `UI-Shared.toml` controls base natural decay per main tick as a safe math
  expression of `rad` (current radiation) and `natural_decay`, supporting
  arithmetic, comparisons, `&&`/`||`/`!`, ternary conditionals and math
  functions (`abs`, `sqrt`, `min`, `max`, `clamp`, `floor`, `ceil`, `round`,
  `pow`). Default `natural_decay * rad / 100` preserves the previous
  proportional decay. Invalid formulas warn once and fall back to the default;
  non-finite or negative results decay nothing.

## [1.48.0-alpha.2] - 2026-12-24

### Fixed
- **Radiation level defaults restored from the pre-config rework**: the
  configurable templates in `UI-Shared.toml` and the code fallbacks now match
  the reworked eight-level ladder (thresholds `500, 1000, 2000, 3000, 4000,
  5000, 6000, 7000`) with the full escalating percentages of each level and
  `instant_damage:0` on level 8. The config migration commit had silently
  flattened both thresholds and effect amplifiers.

## [1.48.0-alpha.1] - 2026-12-24

### Added
- **Unified `/ui radiation` command tree**: replaces `/ui setrad` and
  `/ui radview` with one manager exposing
  `show <on|off> <player|all>`, `add <amount> <player|all>`,
  `set <amount> <player|all>`, `remove <amount> <player|all>`,
  `reset <player|all>` and `check <player|all>`. Targets resolve to an
  online player or every online player via `all`. Adds and removes use raw
  admin radiation values (bypassing Hazmat protection).
- **Detailed OP-by-default permissions**: `ui.command.radiation` umbrella and
  per-action `ui.command.radiation.show|add|set|remove|reset|check` nodes
  (replacing `ui.command.setrad` and `ui.command.radview`).
- **Configurable parameters and replies**: limits and display settings live
  under `[radiation.command]` (`min_amount`, `max_amount`,
  `display_decimals`, `units_per_roentgen`); every usage, success and error
  reply lives under `[messages.radiation]` / `[messages_ru.radiation]` in
  `UI-Shared.toml` in English and Russian.

## [1.47.0-alpha.1] - 2026-12-23

### Changed
- **Console confirmation for `/ui stop` and `/ui restart`**: running either
  command from the console now creates a pending request instead of executing
  immediately. The console receives a plain-text prompt (no clickable chat
  buttons) instructing it to run `/ui <restart|stop> confirm` or
  `/ui <restart|stop> cancel`. The request expires after
  `power.request_timeout` seconds (default 30). Prompt texts are configurable
  via `messages.power.console_request` and
  `messages.power.console_confirm_started` (and their `messages_ru`
  counterparts).

## [1.46.0-alpha.1] - 2026-12-22

### Added
- **Totem charge rework**: plain vanilla totems now count as 1 implicit charge
  and keep native behavior. Charging one in an anvil with a stack of netherite
  scrap adds +1 charge per scrap (the whole stack is consumed in one craft,
  capped by `totem_charge.charge_limit`, default 1024, `-1` = unlimited). A
  charged totem gets the name `Charged totem`, the netherite-scrap lore lines
  and its charge line; every death spends one charge and charge 1 turns it back
  into a plain vanilla totem. Legacy totems with PDC charge <= 1 are converted
  to vanilla automatically.
- **`/ui totemcharge` commands**: `view [player] [slot]`,
  `add <points> [player] [slot]`, `set <points> [player] [slot]` and
  `remove <points> [player] [slot]` with enchant-style slot selectors,
  per-action OP permissions (`ui.command.totemcharge.view|add|set|remove`),
  sequential error codes 036-043, and refusal of charge < 1, NaN, Inf,
  negatives or values over the configured limit.

## [1.45.0-alpha.18] - 2026-12-22

### Added
- **Sneak radiation-decay window**: when a player sneaks with radiation at or
  above the first level threshold, a configurable window (default 10 s,
  `sneak_window_ticks = 200`) opens. While actively sneaking inside the
  window, decay is multiplied by a linear factor starting at
  `sneak_decay_multiplier` (2x) and falling to 1x at the end of the window.
  Stopping sneak pauses the effect; re-sneaking within the active window
  restores it with the remaining time instead of resetting the multiplier,
  and holding sneak past the window ends the effect. Sneak state is checked
  every `sneak_check_interval_ticks` (default 20).
- **Water radiation-decay bonus**: feet (`~ ~ ~`) or head (`~ ~1 ~`) block in
  water gives `water_decay_multiplier` (2x); both blocks in water gives
  `water_full_decay_multiplier` (3x instead of 2x). Checked every
  `water_check_interval_ticks` (default 20). Water and sneak bonuses stack
  additively (2x + 2x = 3x total).

### Changed
- **Signed dosimeter rate and full API delta tracking**: the dosimeter R value
  now shows `+0.10` when radiation increases, `-0.10` when it decreases, and
  `0.00` at zero. `RadiationManager` accumulates every radiation mutation
  (decay, periodic sources, food/kills, reactor/antimatter, weapon events)
  through the API into the per-tick rate sample.

## [1.45.0-alpha.17] - 2026-12-22

### Changed
- **Food radiation reduction scales with the food's value**: eating now
  removes `(nutrition + saturation) × radiation.food_reduction_multiplier`
  (default 1.0) instead of a fixed 10 units, using the consumed item's
  `minecraft:food` component. The reduction still applies only at or above
  the first radiation level threshold, keeps fractional values, is capped at
  the player's current radiation, and is shown trimmed in the action bar.
  The obsolete `radiation.food_reduction` key is removed from existing
  UI-Shared configs on load and replaced by `food_reduction_multiplier`.

## [1.45.0-alpha.16] - 2026-12-21

### Changed
- **Space radiation is now continuous**: players in the space dimension take
  radiation on every main radiation tick (default 20 ticks / 1 s) instead of
  once per `space_interval_ticks`. The `space_interval_ticks` config key was
  removed; `radiation.space_radiation` default is now 10 per tick (steady
  state ~1000 units, level 2). Wiki docs updated.

## [1.45.0-alpha.15] - 2026-12-21

### Changed
- **Hazmat suit replaced by the Hazmat armor trim**: the four leather Hazmat
  suit pieces and their recipes were removed. The plugin now registers a custom
  trim material (`ui:hazmat`, netherite palette) and trim pattern (`ui:hazmat`,
  silence shape) through Paper `RegistryEvents` in the UI-Datapack bootstrap —
  no datapack files. Protection requires BOTH the material and the pattern on
  a worn armor piece.
- **Trim protection values**: each matching worn piece reduces all incoming
  radiation by 24% (config `hazmat.protection_per_piece`, default 0.24, max
  96% for four pieces); armor trim scanning defaults to 20 ticks
  (`hazmat.scan_interval_ticks`). Protection is applied to incoming radiation
  only, not to the stored dose.
- **Hazmat crafting**: the new Hazmat smithing template (silence-template
  item base) is crafted only in a Crafter from 7 diamonds + Lead Ingot +
  iron block, and applies the trim at a smithing table with any trimmable
  armor + Lead Ingot (repurposed as the trim addition with the
  `provides_trim_material` component). Vanilla trim smithing recipes keep
  working; legacy Lead Ingots are upgraded in the smithing table.
- **Single `RadiationApi`**: all radiation sources (periodic sources, reactor
  core/meltdown, antimatter, weapon events) go through one API that applies
  Hazmat trim protection to positive incoming amounts; reductions (food,
  kills) and admin setters bypass protection.
- **Configurable radiation intervals**: added `radiation.tick_interval_ticks`
  and `radiation.effects_interval_ticks` (defaults 20 and 10) and
  `radiation.dosimeter_interval_ticks` (default 10); space radiation timing
  now advances with the evaluated main-tick interval instead of assuming
  1 second per call. Messages and config template updated for the template
  name/lore; tests and wiki docs updated.

## [1.45.0-alpha.13] - 2026-12-21

### Changed
- **Radiation levels and effects are configurable**: `[radiation]` in
  `UI-Shared.toml` now has `level_thresholds`, `level_effects_1` …
  `level_effects_8`, `effect_duration_ticks` and `food_reduction`. Default
  levels run from 500 to 6400 units (5 to 64+ R/h), with the top level aligned
  to the reactor meltdown threshold; effect lists scale gradually instead of
  stacking extreme amplifiers and the instant-damage effect was removed.
  Kill and food thresholds follow the first level threshold automatically.
- **Radiation messages moved to config**: food reduction action bar,
  Dosimeter readout, Hazmat item names/lore, `/ui setrad` responses and
  `/ui radview` on/off messages now live under `[messages.radiation]` and
  `[messages_ru.radiation]` in `UI-Shared.toml` instead of being hardcoded.

## [1.45.0-alpha.12] - 2026-12-21

### Changed
- **Discord invite links**: replaced `https://dsc.gg/softwaredev` with
  `https://discord.com/invite/ASfVV3gCcM` in the bundled UI-Core config
  defaults and the punishment message fallback.

## [1.45.0-alpha.11] - 2026-12-21

### Fixed
- **Curse of Self-Destruct item dupe in creative mode**: creative slot
  updates fire `InventoryCreativeEvent` instead of `InventoryClickEvent`, so
  the inventory lock missed them and clicking the cursed item left a
  server-side copy behind. The lock now cancels creative events involving a
  cursed stack and resyncs the player's inventory.

## [1.45.0-alpha.10] - 2026-12-21

### Fixed
- **`minecraft:end_city` structure_set override warning** (`entry is not
  loaded in the structure_set registry`): 26.3 renamed the structure set to
  `minecraft:end_cities`. Updated the two `structure_set` override entries.
- Kept `minecraft:overworld sea_level = -64` in the restored `noise_settings`
  defaults (the intentional overworld setting); existing configs with either
  the alpha.6 singleton default or the alpha.9 noise list are upgraded to the
  current bundled list automatically.

## [1.45.0-alpha.9] - 2026-12-21

### Fixed
- **The former bundled noise_settings tuning was also dropped in alpha.6.**
  Restored it as `noise_settings` overrides in `UI-Datapack.toml`: overworld
  and caves `default_fluid = "minecraft:air"` and `sea_level = 0`, nether
  `sea_level = 127`, and `legacy_random_source = false` for all three (the
  alpha.6 default `overworld sea_level = -64` is replaced with the original
  `0`). Existing configs still holding that singleton default are upgraded
  automatically; customised noise_settings lists are left untouched.

## [1.45.0-alpha.8] - 2026-12-21

### Fixed
- **Existing tall-world chunks failed to load after alpha.6 dropped the
  dimension-type overrides** (`Ignoring heightmap data ... expected: 37, got:
  52` and `ArrayIndexOutOfBoundsException: Index 127 out of bounds for length
  24` in `ProtoChunk.addPackedPostProcess`). Restored the 4064-height
  dimension types (`height = 4064`, `logical_height = 4064`, `min_y = -2032`,
  overworld `cloud_height = 4063`) for `overworld`, `overworld_caves`,
  `the_nether` and `the_end` as `[datapack.worldgen_overrides] dimension_type`
  entries in `UI-Datapack.toml`, so the server matches chunks saved under the
  tall world height again.
- Restored the former end-city and trial-chamber structure spacing override
  (`spacing = 80`, `separation = 1`) as `structure_set` overrides.
- Existing installations whose `UI-Datapack.toml` still has the empty
  `feature`, `placed_feature`, `structure_set` or `dimension_type` lists from
  alpha.6 automatically receive the restored bundled defaults on startup
  (customised non-empty lists are left untouched).

## [1.45.0-alpha.7] - 2026-12-21

### Fixed
- **Ore generation tuning was lost when full vanilla worldgen JSON copies were
  removed in alpha.6.** Restored it as `[datapack.worldgen_overrides]` entries
  in `UI-Datapack.toml`: all `minecraft:ore_*` placed features are 3x rarer
  (`rarity_filter` chance `3`, or tripled existing chance `6 -> 18`/`9 -> 27`)
  and all `minecraft:ore_*` configured features have 30% smaller vein sizes.
- `WorldgenOverrides` paths now support `[+index]` to insert an array element
  before the existing one (needed to place a `rarity_filter` step after the
  `count` step without replacing the rest of the placement list).

## [1.45.0-alpha.6] - 2026-12-21

### Changed
- **Worldgen overrides now patch the live registry values instead of replacing
  whole vanilla JSON files.** The full copies of vanilla configured features,
  placed features, noise settings, structure sets and dimension types were
  removed from `nms/` (`ui_space` and other `ui:` content stay). New
  `[datapack.worldgen_overrides]` lists in `UI-Datapack.toml` accept targeted
  entries in the form `"<id> <json.path>=<value>"` for `noise_settings`,
  `feature`, `placed_feature`, `structure_set`, `structure`, `template_pool`,
  `biome`, `density_function` and `dimension_type`. At startup each target
  entry is encoded with the current server codec, only the listed paths are
  patched, then decoded and injected back, so future data-pack format changes
  cannot break untouched fields.
  - The bundled default now sets `minecraft:overworld sea_level = -64`; all
    other category lists are empty until values are added.
  - The removed full vanilla copies also drop the previous tall-world
    dimension-type override (4064 height), end-city/trial-chamber spacing and
    ore feature overrides until they are re-added as config entries.
  - Added parsing/patch unit tests and updated resource tests.

## [1.45.0-alpha.5] - 2026-12-20

### Fixed
- **Custom `ui:*` structures and the `ui_space` biome were never
  registered.** `NmsContentBootstrap` cast the reloadable lookup to a mutable
  `Registry`, but registries with pending data-pack tags (structures, biomes)
  are wrapped in a `HolderLookup.RegistryLookup.Delegate` overlay. The cast
  failed for every structure/biome entry, so their structure sets could not
  decode and no custom structure generated. The lookup is now unwrapped to the
  live `MappedRegistry` before injection; added regression tests for delegate
  unwrapping and for decoding the bundled `.nbt` structure templates.

## [1.45.0-alpha.4] - 2026-12-20

### Fixed
- **Client registry sync of replaced vanilla entries (broken chunk rendering /
  heightmap size mismatches / slow chunk loading).** `NmsRegistryInjector`
  replaced a frozen registry value by rebinding its holder but left the old
  `RegistrationInfo.knownPackInfo` in place. On join,
  `RegistrySynchronization.packRegistry` saw the entry still advertised as
  part of the client's built-in vanilla known pack and sent `Optional.empty`
  data, so the client kept vanilla values while the server used the injected
  ones. With `dimension_limits` this meant the server sent 4064-height chunks
  (52-long heightmaps) while the client expected vanilla 384 (37 longs),
  logging `Ignoring heightmap data for chunk ..., size does not match;
  expected: 37, got: 52` and failing to render blocks. Replaced entries now
  get a fresh `RegistrationInfo` with `knownPackInfo` cleared (lifecycle
  preserved), so their injected data is included in the join-time registry
  sync. This also explains why the old datapack was not affected: vanilla's
  registry loader did not attach `knownPackInfo` to overridden entries.

## [1.45.0-alpha.3] - 2026-12-20

### Fixed
- **Advancement tree rebuild no longer throws `IllegalAccessException` on
  `MinecraftServer$ReloadableResources`.** The package-private record's
  `managers()` accessor is now opened with `setAccessible(true)` through a
  shared reflection helper. The rebuilt advancement data is applied to the
  existing live `ServerAdvancementManager` in place (swapping its
  `advancements` map and rebuilding the same `AdvancementTree`) instead of
  replacing the final field on `ReloadableServerResources`, so references
  already held by the server/player list observe the injected `ui:*`
  advancements.

## [1.45.0-alpha.2] - 2026-12-20

### Fixed
- **Fixed startup crash after the zero-pack NMS port.** `UI-Datapack` (and
  `UI-Core` so it is ready first) now load in the `STARTUP` order, so worldgen,
  structure sets, noise settings and dimension-type height overrides are
  injected before the server constructs its levels. Previously the injection
  ran on `POSTWORLD` enable, after the overworld had already been created with
  vanilla height, and the attempted live `Level` height field mutation left
  chunk sections/light engines mismatched (`ArrayIndexOutOfBoundsException` in
  `StarLightEngine` and `SerializableChunkData`).
- Loot tables and advancements are now decoded against the full reloadable
  registry lookup (`server.reloadableRegistries().lookup()`), so
  `minecraft:loot_table` and `minecraft:advancement` entries register instead
  of failing with `Missing registry`.
- PAPI expansion registration is deferred until `PlaceholderAPI` enables when
  UI-Core starts in the `STARTUP` load order.

## [1.45.0-alpha.1] - 2026-12-20

### Changed
- **Zero-pack: the bundled datapack is removed and all of its content is now
  registered from code.** The `UI-Datapack` addon no longer ships or registers
  `ui-datapack.zip`; old materialised packs and `world/datapacks/ui-datapack*`
  copies are cleaned up at startup.
  - Tags (enchantment spawn tags, vanilla item/block tags, the three custom
    `ui:*_enchantable` tags) are registered through Paper's
    `LifecycleEvents.TAGS` pre/post-flatten API.
  - Worldgen features/placed features/noise settings/structure sets, custom
    `ui:*` structures, template pools, loot table overrides, dimension type
    limits and all 44 advancements are decoded from the addon's `nms/` resources
    with the server's own NMS codecs and injected into the live registries at
    enable (`NmsContentBootstrap` + `NmsRegistryInjector`). Existing world
    structure states and chunk-generator caches are refreshed, and the
    advancement manager tree is rebuilt.
  - NBT templates (the five custom structures plus the three multiblock
    templates) are loaded into the server `StructureTemplateManager`, keeping
    `/place structure ui:<id>` and `/locate structure ui:<id>` working.
  - Removed 77 redundant vanilla worldgen copies; the remaining 184 data files
    live under `nms/data/` (not a datapack layout).
  - `datapack.position` is kept as a legacy config key only.

## [1.44.0-alpha.7] - 2026-12-19

### Changed
- **`/ui auth changepassword` is now the single password-change command;
  `/ui auth chgpass` was removed.**
  - `/ui auth changepassword self` opens the old + new password dialog and
    requires `ui.command.auth.changepassword.self` (default everyone). From the
    console it answers with error `004` (wrong command sender type, allowed:
    player) instead of producing no output.
  - `/ui auth changepassword other` requires
    `ui.command.auth.changepassword.other` (default OP), is listed in
    `sudo.dangerous_commands`, and for players opens the nickname + new
    password dialog followed by a confirmation screen before the password is
    re-hashed and applied. The console keeps a dialog-free form:
    `/ui auth changepassword other <nick> <new_password>`.
  - Config upgrade adds the sudo entry to existing installs, refreshes the
    `/ui auth` usage line, and the command log filter masks the new console
    syntax. The `ui.command.auth.chgpass` permission node was replaced by the
    two new nodes.

## [1.44.0-alpha.6] - 2026-12-19

### Added
- **`/ui auth whitelist [page]` — chat menu of commands allowed before
  login.** Mirrors `/ui help` (boxed header, clickable rows, page footer) and
  lists the pre-login allow-list from `AuthCommandAllowlist` (`/ui auth`,
  `/ui auth login …`, `/ui auth whitelist [page]`). The command itself is on
  the allow-list and stays in the server log, so a frozen player can use it;
  gated by new permission `ui.command.auth.whitelist` (default everyone).
  `/ui auth` tab-completion before login now offers `login` and `whitelist`.
  The blocked-command message `command_not_whitelisted` and the menu strings
  (`whitelist_title`, `whitelist_hint`, `whitelist_entry_*`) are in
  `UI-Auth.toml` under `[messages_ru.auth.messages]` / `[messages.auth.messages]`.

## [1.44.0-alpha.5] - 2026-12-19

### Changed
- **Blocked commands before login now explain that the command is not
  whitelisted.** UI-Auth answered a cancelled command with the generic
  "action blocked — not authorized yet" hint. `AuthListener` now calls
  `AuthPrompt.onBlockedCommand`, which re-opens the auth screen as before and
  sends the new configurable message `messages.auth.messages.command_not_whitelisted`
  / `messages_ru.auth.messages.command_not_whitelisted` in `UI-Auth.toml` ("This command is not whitelisted in the auth config — use
  tab-completion to check which commands are allowed"), throttled separately
  from the generic hint. `/ui auth` tab-completion already lists only `login`
  for unauthenticated players.

## [1.44.0-alpha.4] - 2026-12-19

### Fixed
- **Unauthenticated command log filter now respects the pre-login command
  allow-list.** It hid every `issued server command` line from a player who
  had not authenticated yet, including the allowed `/ui auth` and
  `/ui auth login …` dialog commands. The allow-list is now a shared
  `AuthCommandAllowlist` used by both `AuthListener` and
  `UnauthenticatedCommandLogFilter`: allow-listed commands stay in the server
  log, all other pending-auth commands remain hidden.

## [1.44.0-alpha.3] - 2026-12-19

### Security
- **Exclude vulnerable `commons-lang:commons-lang:2.6` from every Gradle
  configuration.** The exclusion added for Paperweight's
  `mojangMappedServer*` configurations did not cover addons'
  `testRuntimeClasspath` (they resolve Paper's dev bundle directly), so the
  GitHub dependency graph still reported CVE-2025-48924 /
  GHSA-j288-q9x7-2f5v. `commons-lang` 2.6 has no patched release (3.x is
  `commons-lang3`); it is only a runtime dependency of Paper's local dev bundle
  and is never compiled against or shipped in plugin JARs, so it is now
  excluded from all configurations.

## [1.44.0-alpha.2] - 2026-12-19

### Fixed
- **LuckPerms placeholder hook now enables.** The reflection setup looked up
  `net.luckperms.api.user.UserManager` (real package:
  `net.luckperms.api.model.user.UserManager`), called the non-existent
  `getIfLoaded` method (now `getUser(UUID)`) and invoked metadata getters
  directly on `CachedData` instead of `CachedDataManager.getMetaData()`.
  `%prefix%`, `%suffix%` and `%group%` now resolve from LuckPerms.

## [1.44.0-alpha.1] - 2026-12-19

### Added
- **bStats metrics.** UI-Core now reports anonymous usage statistics to bStats
  (plugin ID `36139`) for the shared UltimateImprovements page. The `org.bstats`
  library is bundled and relocated into the UI-Core JAR only; addons do not
  carry a copy. Reporting can be turned off with `bstats.enabled = false` in
  `configs/UI-Core.toml` or globally via `plugins/bStats/config.yml`.

## [1.43.0-alpha.3] - 2026-12-19

### Fixed
- **Offline `/ui invsee` and `/ui endersee` show and edit items again.**
  `PlayerDataIO` looked up `CraftItemStack.asBukkitCopy(ItemStack)` by exact
  parameter type, but Paper 26.3 changed the parameter to the `ItemInstance`
  super-interface (and Leaf makes the method private), so every NMS→Bukkit
  conversion failed and the offline GUI opened empty. The lookup now resolves
  any static one-argument `asBukkitCopy` assignable from `ItemStack`, caches
  it, and sets it accessible.

## [1.43.0-alpha.2] - 2026-12-18

### Fixed
- **`/ui plugin <action> <name>` tab completion lists every plugin JAR in the
  plugins directory.** Suggestions now combine loaded plugins with the plugin
  names read from all `*.jar` files in `plugins/` (`plugin.yml` /
  `paper-plugin.yml`, falling back to the JAR file name), instead of filtering
  to plugins the server has already loaded and by enabled state.

## [1.43.0-alpha.1] - 2026-12-18

### Added
- **Hide command log lines from unauthenticated players.**
  `auth.hide_unauthenticated_command_logs` (default `true`, in `UI-Auth.toml`)
  registers a Log4J filter that drops `<player> issued server command: /...`
  lines while the sender is still pending authentication. Their commands stay
  blocked as before; this only prevents an unauthenticated player from flooding
  the server log by spamming commands. Authenticated players and console
  commands are unaffected; `/ui reload` applies the setting immediately.

## [1.42.0-alpha.1] - 2026-12-15

### Added
- **Configurable beacon effects.** Every subsection under `features.beacon`
  (`[features.beacon.glowing]`, `[features.beacon.blindness]`, ...) is a
  potion effect id granted while standing on a beacon block. Each section
  accepts `level` (0-255, default 0), `duration` (ticks, default 20),
  `icon` (default true), `particles` (default true) and `ambient` (default
  true); `features.beacon.interval_ticks` now defaults to 20. Only `glowing`
  and `blindness` are shipped by default, both at level 0.
- Legacy beacon keys (`glowing`/`blindness` booleans and the hard-coded
  regeneration/resistance amplifiers) are migrated away automatically.

## [1.41.0-alpha.3] - 2026-12-15

### Changed
- **X-ray logger teleport click now switches dimensions.** Clicking the
  `[XRAY]` report runs `/execute in <world> run tp @s x y z` using the
  session world's dimension key, so teleporting works across worlds.

## [1.41.0-alpha.2] - 2026-12-15

### Changed
- **X-ray logger chat message uses integer coordinates and is clickable.**
  The `[XRAY]` report now shows block coordinates as integers (e.g.
  `x=555 y=64 z=-120`) instead of decimals; hovering shows "Click to teleport"
  and clicking runs `/tp @s x y z`.

## [1.41.0-alpha.1] - 2026-12-15

### Added
- **X-ray mining logger `/ui log xray`.** Watched players breaking any ore in
  an allowed gamemode (survival by default) start a countdown window
  (`xray_logger.duration_seconds`, 5 seconds by default); additional ore breaks
  during the window are counted by type and reported when it ends to the
  configured target (console, admins or both) as a `[XRAY]` line with total,
  per-ore breakdown, world and coordinates. Same control surface and permissions
  as the other loggers (`on|off`, `status`, `list`, `target`, `add`, `remove`),
  with `xray_logger.enabled` as the config master switch, `allowed_gamemodes`,
  `receive_permission` (`ui.xraylog.receive`) and optional `xray.log` output.

## [1.40.0-alpha.3] - 2026-12-15

### Fixed
- **Leaving the sun only extinguishes the fire sunburn applied.** `SunburnManager`
  now tracks the remaining fire ticks it set per player (`applySunburnFire`,
  decremented every tick) and `clearOnlySunburnFire` clears the player only
  when their current fire ticks fit that budget. Fire from lava, campfires or
  other sources — and fire on players who were only wearing a helmet — is no
  longer wiped when the player steps out of sunlight or into rain/thunder.

## [1.40.0-alpha.2] - 2026-12-15

### Fixed
- **Sunburn no longer applies during rain or thunderstorms.** When the player's
  world has a storm (`World#hasStorm()`) or thunder (`World#isThundering()`),
  `SunburnManager` treats the player as not exposed to the sun: no fire is set,
  no helmet durability or heads are lost, and players who were burning are
  extinguished on the next check once the weather turns bad.

## [1.40.0-alpha.1] - 2026-12-14

### Added
- **`/ui msg <player> <text>` and `/ui msg reply <text>`.** Private messages
  move to the `/ui` command tree (with the custom `[You » target]` format, the
  ping sound and reply target tracking) and get their own
  `ui.command.msg` permission, granted by default.
- The old vanilla `/msg`, `/tell`, `/w`, `/reply` and `/r` commands are no
  longer overridden: they keep working exactly like vanilla, but now print a
  deprecation notice with a clickable `/ui msg` suggestion (players and
  console, bare and namespaced labels).
- `PrivateMessageLogFilter` now also hides `/ui msg` / `/ultimateimprovements msg`
  command lines from the server console log.

## [1.39.0-alpha.6] - 2026-12-14

### Fixed
- **`/ui punish crash particle` now sends `999999999` particles per type, and the
  count is configurable.** The alpha.5 count of `999999` was too low. The new
  `punish.crash.particle_count` key in `UI-Punish.toml` defaults to `999999999`
  (allowed range `1..2000000000`, declared in `ConfigRules` so existing configs
  are repaired). It is re-read on every use, so `/ui reload` applies changes.
  The crash still sends one packet per registered particle type to the target only.

## [1.39.0-alpha.5] - 2026-12-14

### Changed
- **`/ui punish crash particle <player>` now floods every particle type.**
  `CrashExecutor.crashWithParticles` sends one `ClientboundLevelParticlesPacket`
  per registered particle type (simple and data-carrying: block, dust, color,
  item, vibration, geyser, etc.), each with count `999999`. Previously it sent
  three packets of campfire signal smoke with count `999999999`.
- `/ui punish crash` usage now also lists the `blockupdate` method, and the
  particle confirmation text describes the new payload.

## [1.39.0-alpha.2] - 2026-12-13

### Fixed
- Removed the remaining `/ui power` references from the tracked IDE config
  copies (`source/ui-core/bin/main/config/UI-Essentials.toml` and
  `UI-Guard.toml`): the vanilla deprecation links now point to `/ui stop` /
  `/ui restart`, and `sudo.dangerous_commands` lists `ui stop` + `ui restart`.
  No `/ui power` command alias is registered anywhere in the plugin.

## [1.39.0-alpha.1] - 2026-12-13

### Added
- **`/ui stop [confirm|undo]` and `/ui restart [confirm|undo]`.** A player who
  runs the bare command gets a clickable confirmation prompt in chat with a
  text fallback (`/ui stop confirm` / `/ui restart confirm`). Confirming starts
  the usual BossBar/ActionBar countdown and then shuts the server down or
  restarts it; `undo` cancels a pending request or an already running
  countdown. The console and RCON run the action directly, without a prompt or
  countdown. The permission nodes stay `ui.command.power.off`,
  `ui.command.power.reboot` and `ui.command.power.undo`.
- **Config messages for the new flow** in `messages.power` / `messages_ru.power`:
  `usage`, `request_prompt`, `confirm_button`, `undo_button`, `request_console`,
  `confirm_started`, `undo_done`, `error_already_pending`, `error_no_request`,
  `request_timeout_reason` and `cancelled_manual`.
- Command-specific error codes: `034` for a power action that is already
  pending/counting down, `035` for `confirm`/`undo` with nothing pending.
- **Live-config upgrades.** Missing message keys are merged from the bundled
  template; the vanilla `/stop` `/restart` deprecation notices are rewritten
  from `/ui power ...` to `/ui stop|restart`, and
  `sudo.dangerous_commands` replaces `ui power` with `ui stop` + `ui restart`.

### Removed
- **`/ui power` and all its arguments** (`off`, `reboot`, `schedule`,
  `confirm`, `undo`). The scheduled-restart status remains available through
  `/ui autorestart status`; the `ui.command.power.schedule` permission is gone.
  Vanilla `/stop` and `/restart` deprecation notices now point to the new
  commands.

## [1.38.0-alpha.1] - 2026-12-13

### Added
- **Command allow-list while under check.** A frozen player can no longer run
  commands except those matching the new `check.command_whitelist` config list
  (default `["ui chatchnl *"]`). Entries are case-insensitive, accept the
  `/ui` and `/ultimateimprovements` aliases, and a trailing `*` matches zero or
  more tokens, so the default allows `/ui chatchnl` and every subcommand —
  including `/ui chatchnl check`. `/ui uncheck` and every other command stay
  blocked.
- **Console-check timeout.** `/ui check <player>` from the console now gets a
  deadline from `check.console_timeout` (default `30m`; format `s`/`m`/`h`/`d`,
  `0s` disables it). When it passes, the check ends automatically with the
  reason "Time out" and the suspect is unfrozen. The deadline is stored in the
  new `active_checks.timeout_at` column, so it keeps counting across server
  restarts and an already expired check is ended on startup.
- **Check channel reaches the console inspector.** For a console-started check,
  the suspect's `[C]` check-channel messages are delivered to the console like a
  regular player inspector, instead of falling back to a broadcast to every
  online player.
- **New config messages** for the timeout in EN and RU: `messages.check.suspect`
  `timed_out`/`timeout_reason` and `messages.check.inspector`
  `timed_out`/`timeout_info`.

### Fixed
- **The check channel no longer leaks to all online players** when a check has
  no online player inspector; a stale check channel is reset to global when the
  check is over.

## [1.37.0-alpha.1] - 2026-12-13

### Removed
- **`/ui notes` and the whole notes system.** The personal notepad GUI
  (opened as a 54-slot chest of books backed by the `notes` table) was a
  legacy feature and is gone: the command, its `ui.command.notes` permission,
  the `misc.notes_*` messages, the `Notes` module in UI-Items, the
  `CoreHooks` opener hook and the `notes` table creation. Existing `notes`
  rows are left untouched in the database.

## [1.36.0-alpha.10] - 2026-12-13

### Added
- **Slot argument for `/ui item nbt`.** The syntax is now
  `/ui item nbt <subcommand> ... [player] [slot]`: the nickname is followed by
  a slot (`mainhand` — default, `offhand`, `bothhand`, `cursor`, `hotbar`,
  `armor`, `inventory`, `all`). No nickname/slot edits the sender's main hand;
  a nickname without a slot edits that player's main hand; console must name
  the player. Online targets are edited in their live inventory, offline ones
  in the `.dat` file (main inventory, armor and offhand; the cursor is not
  saved offline). Several filled slots are processed in one pass with
  de-duplicated feedback and one summary line.
- **`messages.item_nbt.*` config block** (RU + EN) for the command's errors:
  `player_not_found`, `console_needs_player`, `hold_item`, `no_items`,
  `cursor_offline`, `failed`, `offline_failed`, `written`, `applied_slots`.

### Changed
- **Unknown nickname reports a clean "player not found".** An extra
  nickname-shaped token on a structured subcommand is treated as an explicit
  target; if nobody matches, the configured message is shown instead of
  silently editing the sender. Free-text subcommands (`setname`, `lore
  add/set`, `skullowner`, `bookauthor`, material lists, …) keep extra words
  as text.
- **No stack trace for common `/ui item nbt` failures.** Unexpected errors in
  the online and offline paths are reported through `messages.item_nbt`
  instead of bubbling up to the dispatcher (which logs the exception and
  replies with error `005`).

## [1.36.0-alpha.9] - 2026-12-13

### Changed
- **`/ui item nbt` takes the player nickname LAST now.** The old form
  `/ui item nbt <player> <subcommand> …` is gone; type
  `/ui item nbt lore remove 3 rizer001`. Without a nickname a player edits
  their own main hand (console still must name the player). A quoted trailing
  token is always literal text, so `/ui item nbt setname "rizer001"` renames
  your own item, and free-text arguments without a nickname
  (`skullowner Notch`, `lore add hello`) stay text. `/ui item nbt` usage,
  `/ui help item` and the wiki show the new order; tab-complete suggests
  subcommands first and online names only when the typed prefix matches one.

### Fixed
- **`/ui item nbt lore remove 3` no longer NPEs.** A player running the
  command without a target fell through to the offline-`.dat` branch with a
  null target (`Cannot invoke "org.bukkit.OfflinePlayer.getUniqueId()"`)
  instead of editing their own held item.

## [1.36.0-alpha.8] - 2026-12-13

### Added
- **`features.creative_tab_log.max_diff_chars` (default `16000`).** The
  per-record SNBT cap was a hard-coded 16,000 characters; it is now a config
  value, clamped to `100`–`100000` so a bad value cannot make records useless
  or overflow the chat packet. `/ui reload` applies changes.

## [1.36.0-alpha.7] - 2026-12-13

### Fixed
- **`/ui log ctp` no longer splits a record into fragments.** The header and
  the SNBT diff used to be emitted separately, with the diff cut every 1,500
  characters, so a single creative-slot packet could appear as several `[CT]`
  lines in the console (even mid-word). Each record is now one message; the
  diff is still capped at 16,000 characters to keep packets bounded.

## [1.36.0-alpha.6] - 2026-12-13

### Fixed
- **Corrected the SNBT description from 1.36.0-alpha.5.** `ItemStack`'s codec
  always writes `count`, not only when it differs from 1; only the
  `components` patch is dropped when empty. Behaviour is unchanged — the
  output is the same — but the changelog, javadoc and wiki no longer claim
  otherwise.

## [1.36.0-alpha.5] - 2026-12-13

### Changed
- **`/ui item view` now prints only the item SNBT.** The per-field table
  (type, amount, name, lore, enchantments, durability, PDC, component list) is
  gone. The dump serializes the stack through the vanilla `ItemStack` codec,
  which writes only the id, the count and the component patch
  (set/overridden components plus removed ones as `!namespace:component`).
  Default components are never written, so an ordinary item prints one short
  line while edited items still show every real change. Slot headers stay, and
  long SNBT wraps across several lines.

## [1.36.0-alpha.4] - 2026-12-13

### Changed
- **`wireless_binder.cooldown = "0"` disables the WR Binder cooldown.** A zero
  value with any unit (or a bare `0`, e.g. `0`, `0s`, `0m`, `0h`, `0d`) now
  turns the rate limit off instead of being reported as invalid and falling
  back to 1s. Positive values behave as before; the default stays `1s`.
  Backed by `DurationUtil.parseMillisAllowZero`, with tests.

## [1.36.0-alpha.3] - 2026-12-13

### Added
- **WR Binder activation cooldown.** `wireless_binder.cooldown` (default
  `1s`, same `s`/`m`/`h`/`d` format as `unlock_window`) rate-limits menu
  openings. While it runs, Shift+RMB does nothing at all — no durability
  spent, no menu, no command window — and the player sees only the
  action-bar `cooldown` message with `%remaining%`/`%total%` (both localized
  in `[messages(_ru).wireless_binder]`). Remaining time keeps one decimal
  below ten seconds (`0.4s`, `1.5s`). The cooldown resets on quit and is
  cleaned up on shutdown.

## [1.36.0-alpha.2] - 2026-12-13

### Added
- **Configurable WR Binder settings.** The whole item is tuned in
  `[wireless_binder]` of `UI-Items.toml`: `enabled`, `max_uses`,
  `unlock_window`, `show_hint`, `open_sound` and `break_sound`, each with a
  documented default. `unlock_window` (default `1m`) accepts `s`, `m`, `h` and
  `d` units and combined values such as `1h30m`; invalid text is logged and
  falls back to the default. `show_hint` turns the plain right-click
  action-bar hint off.

### Changed
- **WR Binder activation window is one minute by default** (was a hardcoded
  five minutes) and is now configurable. The new value is applied on reload
  to the next activation; already granted windows keep their deadline.

## [1.36.0-alpha.1] - 2026-12-13

### Added
- **WR Binder — a Wireless Redstone Binder custom item.** The wooden-spear
  based item (`<white>WR Binder</white>`) opens a chat menu on Shift+RMB with
  three clickable buttons that run `/ui wirelessbind on|off|status`. Every
  spear component (piercing/kinetic weapon, attack range, stab animation,
  weapon damage) is removed and the spear ATTACK packet is dropped while the
  binder is held, so the item can never be used as a weapon. It has 128
  durability, spends one point per menu opening and breaks like a tool on the
  last point. The recipe (iron, ender pearl, redstone, redstone block) is
  Crafter-only and the item is listed in the admin menu.

### Changed
- **`/ui wirelessbind` now requires a WR Binder activation.** A player acting
  on themselves must have opened the binder's menu within the last five
  minutes; typing the command without using the item is refused with error
  `007`. Console/RCON and staff acting on another player are unchanged.
- **Wireless binding clicks ignore the WR Binder**, so Shift+RMB with the item
  in hand always opens the menu instead of starting a device link.

## [1.35.0-alpha.3] - 2026-12-12

### Changed
- **`/ui ai status` reports the API key state without printing the key.**
  The card shows `API key: set` or `API key: not set` (plus the model and
  API URL); the key value itself is never displayed.

## [1.35.0-alpha.2] - 2026-12-12

### Changed
- **`/ui ai status` never shows the API key** (not even whether it is set).
  The card now prints only the API URL and the model name.

## [1.35.0-alpha.1] - 2026-12-12

### Added
- **`/ui ai status`** — a single card with the AI state (enabled / online /
  offline / not configured), the API URL and model, global chat limit usage
  (`ai.chat_max_per_minute`), per-player cooldown
  (`ai.chat_cooldown_sec`), the currently running request, configured limits,
  request/error statistics and the breaker's current plus pending action.
- **`/ui ai status list [page]`** — paginated per-player chat cooldowns (5 per
  page) with clickable previous/next arrows and a back button, like
  `/ui help`. Each row shows the remaining cooldown and the full cooldown,
  whether the player is online, and their last request on hover.
- New permission `ui.command.ai.status` (granted to nobody by default).

## [1.34.0-alpha.2] - 2026-12-12

### Added
- **`ai.allow_interactive_tags`** (default `true`) controls whether the model
  may use MiniMessage `click`/`hover` tags. Set it to `false` to strip them
  from every AI message, so a reply can never contain a clickable command.

## [1.34.0-alpha.1] - 2026-12-12

### Added
- **MiniMessage formatting in AI messages.** The model's final answer and the
  `reply` tool text (public chat, private answer, or both) are now rendered as
  Minecraft MiniMessage, so replies can use colors, decorations and gradients.
  Interactive `click`/`hover` tags are stripped before delivery, and text that
  fails to parse falls back to the literal answer.
- **Prompts document the message format.** The bundled `ai.system_prompt` tells
  the model that MiniMessage is supported and that markdown is not. The format
  rules are also sent as a separate system message when the configured prompt
  does not mention them, so an older `UI-AI.toml` gets the same behavior.

## [1.33.0-alpha.2] - 2026-12-12

### Changed
- **Clarified `ai.thinking_effort`.** The comment now names the generic
  aliases (`minimal`, `medium`, `xhigh`, `ultra`) and recommends `low`, `high`
  or `max` for DeepSeek, which only has those three distinct effort levels.

## [1.33.0-alpha.1] - 2026-12-12

### Added
- **Thinking mode for the AI assistant.** `ai.thinking` (default `true`)
  enables the DeepSeek reasoning pass; `ai.thinking_effort` (default `low`)
  selects `minimal`, `low`, `medium`, `high`, `xhigh`, `max` or `ultra`.
  Reasoning is passed back with each tool round as the API requires.
- **Thinking and tool-call visibility.** `ai.thinking_show_console` (default
  `true`) and `ai.thinking_show_players` (default `false`) print the model's
  finished reasoning, while `ai.tool_show_console` / `ai.tool_show_players`
  (both default `true`) print every executed tool with its name and arguments.
  Public requests print globally, `/ui ai private` prints only to the requester,
  and both use the normal public/private AI prefixes.

### Changed
- **`ai.temperature` now defaults to `1.0`** and its comment notes that the API
  ignores it while thinking mode is enabled.

## [1.32.0-alpha.8] - 2026-12-12

### Changed
- **Separate console switches for public and private requests.**
  `ai.chat_allow_console` now covers both trigger-word chat and
  `/ui ai trigger` (manual trigger), while the new `ai.private_allow_console`
  covers `/ui ai private`. Both default to `true`; the requester still needs
  `ai.console_permission` (`ui.ai.console`, OP only), so regular players can
  never run commands through the AI. Previously `/ui ai trigger` and
  `/ui ai private` ignored the chat switch entirely.

## [1.32.0-alpha.7] - 2026-12-12

### Changed
- **Prompts stay readable in `UI-AI.toml`.** Values that contain newlines are
  now written as TOML multi-line strings (`'''` / `"""`) instead of one long
  line with `\n` escapes. Existing files are rewritten once, and the comment
  reader now tracks multi-line strings, so prompt text is never mistaken for a
  key or a table header.
- **The default model is `deepseek-flash`** (was `deepseek-chat`). Untouched
  installations are upgraded once; a customised `ai.model` is left alone.
- **Chat-triggered requests can run console commands by default.**
  `ai.chat_allow_console` now defaults to `true`, so an administrator can ask
  the AI to place blocks or run a command from chat. The real gate stays
  `ai.console_permission` (default `ui.ai.console`, OP only), so regular
  players still cannot run commands through the AI. Existing installations are
  upgraded once through the new internal `ai.config_revision` key, which also
  keeps a later manual `chat_allow_console = false` from being re-enabled.
- **Clearer disabled-console tool error.** It now names the two possible
  causes (chat gate off or missing permission) so the model can answer the
  player instead of retrying.

## [1.32.0-alpha.6] - 2026-12-12

### Fixed
- **Console-issued `/ui ai private` answers are no longer printed twice.** The
  private final answer was sent to the `ConsoleCommandSender` and then also to
  the console broadcast target, producing two identical lines in the log. The
  extra console copy is now skipped when the requester is the console; players
  still get their private answer plus the usual console copy.

## [1.32.0-alpha.5] - 2026-12-12

### Fixed
- **Chat triggers now actually fire with UI-Chat installed.** UI-Chat cancels
  `AsyncChatEvent` at `LOWEST` and re-broadcasts accepted messages itself, so
  the AI's `MONITOR` listener never saw them. UI-Chat now reports every
  accepted line to UI-AI through a new `CoreHooks.ChatMessageSink`, which also
  restores `read_chat` history for triggers like `mcai respond test`. The old
  listener stays as a fallback when the custom chat is disabled.

### Changed
- **The assistant chooses public/private/both per task.** A public chat trigger
  answers publicly and `/ui ai private` answers privately by default; the new
  `reply` tool lets the model pick `public`, `private` or `both` when the user
  asks for it (for example `tps me and global`). The channel rules are built
  into UI-AI, so an older `UI-AI.toml` gets them too.
- **No more duplicate answers.** Once `reply` has delivered the answer, the
  final model message is no longer posted again. `write_chat` and
  `write_private` were replaced by `reply`; `ai.chat_allow_write_chat` and
  `ai.chat_allow_write_private` were removed. `ai.write_chat_limit` and
  `ai.write_private_limit` now cap `reply` text.

## [1.32.0-alpha.4] - 2026-12-11

### Changed
- **Chat triggers match whole words anywhere in a message.** `test ai test`
  triggers, `@agent` triggers, `testaitest` does not. The default trigger list
  is now `["ai", "agent", "assistant", "chatai", "minecraftai", "mcai"]`
  (was `["ai", "дипсик"]`).

## [1.32.0-alpha.3] - 2026-12-11

### Changed
- **Tools are described as "use when needed", not "don't use unless asked".**
  `server_status` may be called whenever live data helps answer a request, and
  the trigger prompts tell the assistant to check the chat for messages
  addressed to it and respond, using any tool that helps.
- **All chat anti-abuse switches are config-driven.** Added
  `ai.chat_allow_write_chat`, `ai.chat_allow_write_private` (both off by
  default) and `ai.console_permission` (default `ui.ai.console`). The console
  gate is no longer hard-coded to a permission node, and chat-triggered
  requests can use `write_chat` / `write_private` only when the matching
  switch is on.

## [1.32.0-alpha.2] - 2026-12-11

### Added
- **UI-AI answers public chat when addressed.** Every accepted chat message is
  scanned for trigger words (`ai.chat_triggers`, default `["ai", "дипсик"]`); a
  message that starts with one (`ai how do I ...`, or `@ai ...`) starts one
  reply. Triggers must be followed by a non-letter, so `airplane` does not match
  `ai`. The model receives the message plus `ai.chat_context_lines` of chat
  context and replies publicly.
- **Chat abuse guards:** `ai.chat_permission` (default `ui.ai.chat`, granted by
  default), `ai.chat_cooldown_sec` (10 s per player), `ai.chat_max_per_minute`
  (6 globally), `ai.chat_max_message_length` (400) and one request at a time.
  Chat-triggered requests cannot call `execute_console`, `write_chat` or
  `write_private`; console use additionally needs `ai.chat_allow_console` and
  `ui.ai.console` (OP by default).
- New permissions `ui.ai.chat` (TRUE) and `ui.ai.console` (OP).

### Changed
- **`/ui ai trigger` no longer audits the server on its own.** Without arguments
  it answers the latest chat message addressed to the assistant; with
  `/ui ai trigger <message>` it answers that message publicly. `server_status`
  is now only called when the user explicitly asks about server health.
  Console commands are available to command-triggered requests only when the
  sender has `ui.ai.console` (OP by default).

## [1.32.0-alpha.1] - 2026-12-11

### Added
- **UI-AI: live `server_status` tool.** Returns TPS (1m/5m/15m), average tick
  time, uptime, online players, loaded worlds with player counts, and the
  warnings/errors from the last 10 minutes. The assistant no longer has to
  infer server health from old log lines, so startup errors are no longer
  reported as current problems.
- **UI-AI: `execute_console` now returns the command output.** After
  dispatching, the tool waits briefly and returns the new log lines the
  command produced instead of only `result: true`.
- **UI-AI: `since_minutes` filter for `read_logs`**, so the model can exclude
  old lines while keeping timestamps.

### Changed
- **UI-AI answers are length-capped** (`ai.final_answer_limit`, default 700
  characters) and the prompts ask for at most five actionable lines, ending
  the wall-of-text reports.
- **`/ui ai private` final answers stay private.** They are sent only to the
  requester (and the console) and are no longer broadcast to every player.

## [1.31.0-alpha.1] - 2026-12-11

### Added
- **UI-AI — a DeepSeek/OpenAI-compatible server assistant.** The new addon
  registers `/ui ai trigger`, `/ui ai private <message>` and
  `/ui ai breaker status|on|on-temp|off|off-temp [-t <time>]`. The agent can
  call five tools: read-chat, write-chat, read-logs, execute-console and
  write-private. Public answers are broadcast to players and the console (both
  switchable), while errors go to the sender, the console and holders of the
  configurable error permission. All prompts, limits, prefixes and the kill
  switch live in the English-only `UI-AI.toml`. The breaker is ON by default
  (AI offline) so a fresh install never contacts the API until an administrator
  turns it off. Missing API settings and connection failures are reported in
  the console at startup.

## [1.30.6-beta.1] - 2026-12-10

### Changed
- **Removed the standalone logger aliases `/ui ctplog`, `/ui cmdlog` and
  `/ui deathlog`.** All three loggers are still available through the unified
  `/ui log ctp|cmd|death <action>` entry point; the handlers moved out of the
  auto-scanned subcommand package, so the old names are no longer registered.
  Permission nodes keep their existing names (`ui.command.ctplog`,
  `ui.command.cmdlog`, `ui.command.deathlog`).

## [1.30.5-beta.1] - 2026-12-09

### Fixed
- **A rate-limited password submission no longer leaves the player without
  an auth window.** When a submit was rejected with "wait N seconds", the
  dialog had already been closed by the client and was only re-sent after the
  lock expired, so the player stayed frozen with no window for up to the
  whole lockout. It is now re-opened right after the rejection, on the same
  cadence as a wrong password, keeping the player in front of the screen
  instead of in a closed-window state.

## [1.30.5-alpha.1] - 2026-12-08

### Changed
- **`[auth.password]` is now the only source for the password length policy.**
  Removed the deprecated flat `auth.min_password_length`/`auth.max_password_length`
  keys from `UI-Auth.toml`, `AuthConfig` and the config validator; existing
  configs have them deleted on load (logged once). `min_length` defaults to 8
  and `max_length` to 64, both configurable up to 1024, and the configured
  maximum is exactly the auth/sudo dialog field limit. An untouched
  `max_length = 32` is still raised to 64 once.

## [1.30.4-alpha.1] - 2026-12-08

### Fixed
- **The auth dialog no longer stays capped at 32 characters after upgrading.**
  Config repair only fills missing keys, so installs created before `1.30.3`
  kept `max_length = 32` and the dialog (which forwards the value to the
  vanilla `TextInput.max_length`) silently stopped accepting input at 32. A
  one-time upgrade now raises an untouched `32` to `64` for both
  `auth.password.max_length` and the deprecated `auth.max_password_length`.
- Startup now logs the effective password length range
  (`[UI-Auth] Password length: 8..64 characters`) so a stale value is visible
  in the console. The limit is server-driven: the client applies whatever
  `max_length` the server sends, with no additional clamp.

## [1.30.3-alpha.1] - 2026-12-08

### Changed
- **Password maximum length default is now 64** (was briefly 1024 in
  `1.30.1`/`1.30.2-alpha.1`). 64 is plenty for passphrases; `UI-Auth.toml` now
  warns not to raise the maximum "for security" — a larger maximum adds no
  protection, and hashing time is dominated by Argon2id's fixed cost anyway.
  The config validator still accepts deliberate values up to 1024.

## [1.30.2-alpha.1] - 2026-12-08

### Docs
- Documented that password length barely affects Argon2id hashing time (the
  fixed memory/time cost dominates), and added a "don't set this too high"
  note to the `max_length` keys in the shipped `UI-Auth.toml`.

## [1.30.1-alpha.1] - 2026-12-08

### Fixed
- **Removed the artificial 32-character password cap.** Argon2id has no
  practical input-length limit, so `auth.password.max_length` now defaults to
  1024 and both the new and legacy keys accept up to 1024 in the config
  validator. The auth and sudo password dialogs use the same field limit, and
  the shipped `UI-Auth.toml` comments/messages reflect the new default.

## [1.30.0-alpha.1] - 2026-12-08

### Added
- **Console/RCON forms for held-item editors, the anti-cheat check and
  wireless binding.** These commands no longer reject non-player senders:
  - `/ui item durability [player] [raw] multiply|divide <value>` and
    `/ui item nbt [player] <subcommand> ...` operate on the named player's
    main-hand item (online inventory or offline `.dat` snapshot). A player
    sender without a nickname still edits their own item.
  - `/ui check <player>` can be run from console: console becomes the
    inspector (the suspect is frozen and sees "Console" as the inspector, but
    nobody is teleported). `/ui uncheck <player>` ends any check by suspect
    name; a still-online player inspector is teleported back to their original
    location as usual.
  - `/ui wirelessbind [player] on|off|status` applies to the named player's
    binding state and `status` ray-traces devices from that player's eyes.
    Console actions skip the player reach/dimension restrictions; clickable
    status buttons carry the nickname so they keep addressing the same player.
- New `UI-World.toml` message `wireless_redstone.player_not_found` (RU + EN)
  and `wireless_redstone.usage` now shows the optional `[player]` token.

`/ui unlock` and the remaining self-only display toggles are still player-only
and answer with error `004`.

## [1.29.0-alpha.1] - 2026-12-08

### Added
- **Broad console/RCON support across the command tree.** Commands that used to
  reject non-player senders now take the acting player as an argument or render
  text instead of opening a GUI/dialog:
  - homes: `/ui home teleport <player> [name]`, `/ui home set <player> [name]`,
    `/ui home list <player>` and `/ui home delete <player> <name>` (console skips
    the pending-confirmation step and deletes directly);
  - warps: `/ui warp create "<name>" <world> <x> <y> <z> [confirm]`,
    `/ui warp delete|rename|info|list`, and
    `/ui warp teleport <name> <player> [confirm]`; console-created warps are
    owned by "Console" and managed with the `.other` nodes;
  - spawn: `/ui spawn teleport <player>`, `/ui spawn set <player> [confirm]`,
    `/ui spawn delete`;
  - `getpos <player>`, `near <player> [radius]`, `invsee`/`endersee` (text dump
    of online inventories and offline snapshots), `repstatus [player]`,
    `scoreboardnick <player> <text|on|off>`, `changedimmension <world> [player]`,
    `craftrecipe <recipe|item> <player>`, `protection info|delete <world> <x> <y> <z>`,
    and `/ui clan clanlist [page]` / `/ui clan claninfo <clan>`.
- New `UI-Essentials.toml` messages for the console paths
  (`usage_create_console`, `world_not_found_create`, `usage_teleport_console`,
  `player_not_found`, `teleport_other_success`, `home.save_notify_target`,
  `home.teleported_by_staff`, RU + EN).

Personal dialogs, held-item editors, self-only display toggles and membership
actions remain player-only and still answer with error `004`.

## [1.28.0-alpha.1] - 2026-12-08

### Changed
- **Home administration moved into the regular `/ui home` tree.** `/ui ophomels`
  and `/ui opdelhome` no longer exist. `/ui home list <player>` lists another
  player's homes and prints an explicit warning before the list;
  `/ui home delete <player> <name>` shows a warning dialog and stores a pending
  confirmation, and `/ui home delete <player> <name> confirm` deletes it within
  `home.confirm_timeout_seconds` (default 30 s). Listing/deleting your own homes
  through `/ui home list` and `/ui home delete <name>` is unchanged.
- New permissions `ui.command.home.list.other` and
  `ui.command.home.delete.other` (FALSE by default) replace the removed
  `ui.command.ophomels` and `ui.command.opdelhome` nodes.
- Home messages gained `no_permission_list_other`, `no_permission_delete_other`,
  `list_other_warning`, `delete_other_warning`, `delete_other_hint`,
  `confirm_expired` and `other_list_title`; the obsolete
  `no_permission_ophomels`, `no_permission_opdelhome`, `usage_ophomels`,
  `usage_opdelhome` and `op_list_title` keys were removed.

## [1.27.0-alpha.1] - 2026-12-08

### Added
- **Watched-player death logger with the full logger feature set.** `DeathLogger`
  is no longer a config-only debug switch: `/ui deathlog` (or `/ui log death …`)
  now has `on|off`, `status`, `list [page]`, `target <console|admins|both>`,
  `add <all|player>` and `remove <all|player>` like the creative-tab and command
  loggers. Only deaths of watched players are recorded. Each record is emitted
  to the configured target (`console` by default, holders of
  `ui.deathlog.receive` for `admins`/`both`) as a `[DEATH]` line with the death
  message, cause, final damage, fall distance, world, coordinates and attacker;
  `deaths.log` still receives the technical line when
  `death_logger.log_to_file` is on. The config section gained `target`,
  `receive_permission` and `log_to_file`, and the runtime switch starts off with
  an empty watch list. New `ui.command.deathlog.*` and `ui.deathlog.receive`
  permissions (OP by default). `log_to_console` is obsolete — use `target`.
- **`/ui log` gained the `death` subcommand** alongside `ctp` and `cmd`, with
  tab-completion and the same permission checks as the direct command.

## [1.26.0-alpha.1] - 2026-12-08

### Added
- **Player command logger with the full `/ui ctplog` feature set.** `/ui cmdlog`
  now has a watch list and the same actions as the creative-tab logger:
  `on|off`, `status`, `list [page]`, `target <console|admins|both>`,
  `add <all|player>` and `remove <all|player>`. Only commands typed by watched
  players are recorded; each record goes to the configured target
  (`console` by default, holders of `ui.cmdlog.receive` for `admins`/`both`)
  as `[CMD] <player> uses /<command>`. `/ui` commands keep the real outcome
  line ("but don't have permission" / "with error: …"). The config-side master
  switch is `features.command_log.enabled` in `UI-Other.toml` (on by default;
  off answers with error `018`), the runtime toggle is still persisted in
  `cmdlog_meta`, and every action has its own `ui.command.cmdlog.*` node.
- **`/ui log ctp|cmd` unified entry point.** Both loggers are reachable through
  one command (`/ui log ctp …` is `/ui ctplog …`, `/ui log cmd …` is
  `/ui cmdlog …`), with tab-completion and the same permission checks. The old
  `/ui ctplog` and `/ui cmdlog` entry points still work.

## [1.25.0-alpha.1] - 2026-12-08

### Added
- **DFC advancement "Almost 9 lives"** — new goal node in the suicide branch,
  between "Suicide" and "Let me teleport!" (`let_me_teleport` now hangs under
  it). Title "Almost 9 lives", gray description "Use suicide on yourself 9
  times in 2 minutes.", rotten flesh icon, goal frame. Started with
  `/ui advancement start ninelives` (aliases `nine_lives`, `9lives`,
  `almost_9_lives`); it counts only self-initiated `/ui suicide` deaths —
  forced suicides do not count — and expires after the configured time. The
  goal (9) and time limit (120 s) are configurable in
  `[advancements.almost_9_lives]`; the reward is a static 150 XP in the
  advancement JSON, between the single "Suicide" (25) and the harder DFC
  challenges, reflecting that nine deaths within two minutes costs real gear
  and time. `ConfigRules` validates the new keys; the wiki lists the new
  challenge.

### Changed
- **Worlds generated before 1.24.0-alpha.7 log unknown `minecraft:*`
  structures on upgrade.** Those chunks still store the old ids
  (`minecraft:enchroom` and the other four) that the 1.24.0-alpha.7 namespace
  move replaced with `ui:*`. Loading such a chunk discards the stale
  structure reference/start and logs `Found reference to unknown structure`
  (plus one `Unknown structure start`); the blocks already placed are
  unaffected and newly generated chunks use `ui:*`. This is expected, not a
  broken datapack — the wiki explains it under custom world generation.

## [1.24.0-alpha.8] - 2026-12-08

### Fixed
- **"Saved from extinction" is granted only by the emergency core shutdown**
  — the grant moved out of `finishStallShutdown()` (the stall procedure:
  the reaction died from heat loss) into the emergency core shutdown block
  (shield integrity fell below the critical threshold and the core shut
  itself off before the shield failed). Manual trigger and restabilization
  shutdowns still do not count.
- **"Increasing instability..." is granted only by shield integrity loss**
  — `checkDfcUnstable()` no longer treats a case integrity drop as
  instability; only the shield leaving its stable range (below 100% while
  the core is active) grants the advancement.

## [1.24.0-alpha.7] - 2026-12-07

### Added
- **Structure markers accept two formats while new rows use the canonical ids.**
  `structure_markers` rows now store `dark_fusion_reactor`,
  `compact_energy_reactor` and `lightning_structure`; rows written by older
  releases (`reactor`, `nuclearreactor`, `lightning`) are normalized on load,
  so upgrades keep every assembled structure. The next save rewrites them to
  the canonical form.

### Changed
- **The compact reactor structure is now `compact_energy_reactor`.**
  `nuclear_reactor.nbt` → `compact_energy_reactor.nbt`, and the template id,
  datapack structure id (`ui:compact_energy_reactor`), display names, docs and
  the `[nuclear_reactor]` settings section → `[compact_energy_reactor]` follow.
  Existing configs and databases are migrated: the old TOML section is copied
  to the new name, and the `nuclear_reactors` table is renamed in place.
- **Custom world-generation content moved to the `ui:` namespace.** The
  airdrop chest, dirt house, enchroom, end village and old beacon structures,
  their structure sets and jigsaw template pools now live under
  `data/ui/worldgen/` instead of `data/minecraft/worldgen/`, so they cannot
  collide with vanilla or other packs. Their template locations now correctly
  point at `ui:<name>` inside `data/ui/structure/`; `/locate structure
  ui:enchroom` (and the other ids) finds them, and the `end_village_find`
  advancement was updated to `ui:end_village`. The `worldgen` datapack toggle
  now covers both namespaces.

## [1.24.0-alpha.6] - 2026-12-07

### Added
- **Multi-block templates are placeable with a structure block.**
  `nuclear_reactor.nbt`, `dark_fusion_reactor.nbt` and `lightning_structure.nbt`
  are also bundled into the UI-Datapack under `data/ui/structure/`, so
  `/place structure ui:<id>` and a structure block load them directly:
  `ui:nuclear_reactor`, `ui:dark_fusion_reactor`, `ui:lightning_structure`.
  The files stay owned by UI-MBS; the UI-Datapack build copies them, so there
  is still exactly one copy in the repository.

### Changed
- **Multi-block NBT templates renamed to snake_case.** The former
  `nuclearreactor.nbt`, `darkfusionreactor.nbt` and `lightning_str.nbt` are now
  `nuclear_reactor.nbt`, `dark_fusion_reactor.nbt` and `lightning_structure.nbt`.
  The template ids and the `structures.names.*` display-name keys follow the
  new names; existing configs keep working because the old keys are still read
  as a fallback. Persisted structure-marker ids (`reactor`, `nuclearreactor`,
  `lightning`) are unchanged, so no database migration is needed.

## [1.24.0-alpha.5] - 2026-12-06

### Changed
- **Vanilla `version`/`help` output is now gated by `ui.bypass.pluginhide`.**
  The node was formerly `ui.command.version`, which also implied a `/ui
  version` command that does not exist. The new node lives in the bypass
  namespace and keeps the same behaviour: `PluginHideListener` cancels
  `/version`, `/ver`, `/icanhasbukkit`, `/help` and `/bukkit:*` for players
  without it (default: false). Servers that granted the old node must grant
  `ui.bypass.pluginhide` instead.

## [1.24.0-alpha.4] - 2026-12-07

### Removed
- **The in-game updater (`/ui update`, `/ui swapjar`) and its stale legacy
  remnants.** `/ui swapjar` cannot work on the Paper plugin loader (a runtime
  JAR swap needs a restart and the move path is unreliable on Windows), and
  `/ui update` fetched `*-jars.tar` assets from an outdated release layout.
  Removed `UpdateSubcommand`, `SwapJarSubcommand`, the
  `ui.command.updatejar`, `ui.command.swapjar` and `ui.command.checkver`
  permissions (including their help rows and the already-dead `/ui checkver`
  and `/ui updatejar` documentation), the leftover `[messages.update]` /
  `[messages_ru.update]` config sections, the unused `updater_state` database
  table, and the updater references in comments and docs. `/ui uninstall` no
  longer scans the retired `update/` staging directory. Update the family by
  replacing the JARs manually.

## [1.24.0-alpha.3] - 2026-12-06

### Removed
- **Legacy `/ui cmdblocklist [page]` alias.** The old flat command is gone;
  use `/ui cmdblock list [page]` instead.

## [1.24.0-alpha.2] - 2026-12-06

### Changed
- **Wireless redstone device limit now defaults to 64** (was 16 in
  alpha.1). Links that end up above `wireless_redstone.max_connections` —
  e.g. after the limit is lowered — are now pruned on startup and on
  `/ui reload`, removing each device's farthest partners first. The bound
  links are deleted from the database, so they do not return on restart.

## [1.24.0-alpha.1] - 2026-12-06

### Added
- **Per-device connection limit for wireless redstone.** A block can now be
  linked to at most `wireless_redstone.max_connections` devices (default 16).
  Binding a device that already reached the limit is refused with an action-bar
  message; lowering the limit never deletes existing links. `/ui wirelessbind
  status` now prints `Connected devices: X/Y` (Y is the limit) and keeps the
  link range on the same line.

## [1.23.1-alpha.1] - 2026-12-05

### Fixed
- **Bare `/ui spawn` and `/ui home` now print usage instead of acting.**
  Use `/ui spawn teleport` or `/ui home teleport [name]`; the bare forms
  return the command-tree usage line so the required subcommand is explicit.

## [1.23.0-alpha.1] - 2026-12-05

### Added
- **`/ui spawn delete`.** Removes the stored server spawn point. Uses the new
  `ui.command.spawn.delete` permission, OP by default.
- **`/ui home` command tree.** `/ui home [teleport] [name]` teleports (mode-aware),
  `/ui home set [name]` saves a home (name defaults to `home`), and
  `/ui home delete [name]` removes one. `/ui home teleport` and
  `/ui home delete` fall back to the home named `home` or the only saved home.
  (Superseded in 1.23.1: a bare `/ui home` now prints usage.)

### Changed
- **`/ui spawn` is now the main spawn command.** `/ui spawn` and
  `/ui spawn teleport` teleport to spawn (respecting `spawn.mode`),
  `/ui spawn set` sets it, and `/ui spawn delete` removes it. `/ui setspawn`
  remains as an alias, and the overwrite confirmation is now requested as
  `/ui spawn set confirm` (the old `/ui setspawn confirm` still works).
- **`/ui home` is now the main home command.** The flat `/ui sethome`,
  `/ui delhome` and `/ui listhomes` entries remain as aliases, and
  `/ui home <name>` still teleports to that home.

## [1.22.0-alpha.1] - 2026-12-05

### Added
- **`/ui cmdblock` — complete command-block control tool.** The old
  `/ui cmdblocklist` is now `/ui cmdblock list` (and still accepted as an
  alias). `list` shows the active command blocks with their recent execution
  time; clicking the coordinates runs `/tp <x> <y> <z>`.
- **`/ui cmdblock breaker on|off|on-temp|off-temp [-t <time>]`.** While the
  breaker is ON, every command block execution is cancelled, so the command
  never runs. `on`/`off` apply immediately or after `-t`; `on-temp`/`off-temp`
  apply immediately and automatically revert after `-t`. `breaker status` shows
  the current state and the pending action. The state and the pending action
  persist across restarts in `ui_state`.
- **`/ui cmdblock delete <#number|all> [-t <time>] [-w <world,...>] [-confirm]`.**
  Deletes (breaks and removes) command blocks from the active list immediately
  or after `-t`; the requester is told the exact time and notified again when
  the deletion completes. `-w` restricts the operation to one or more worlds
  (`world,nether,end`, with tab completion). `all` requires the confirmation
  button. Splitting permissions: `ui.command.cmdblock.delete.one` and
  `ui.command.cmdblock.delete.all`, both OP by default.
- **`/ui cmdblock status`.** Active command-block count, breaker current state,
  pending breaker action and every pending deletion batch (count, coordinates,
  remaining time), all OP by default. A timed deletion batch is expanded when
  scheduled and persisted, so mass deletions produce one completion notice.

## [1.21.6-alpha.1] - 2026-12-05

### Added
- **`/ui warp` — named shared warp points.** `create`, `delete`, `rename`,
  `teleport`, `info` and `list` are backed by a new `warps` table. Names are
  raw MiniMessage and are rendered on output; command targets match the plain
  visible name, so `"<white>home"` and `home` address the same warp. Ownership
  is tracked per warp (`O`/`X` in the list), and separate permissions cover own,
  other-player and server-wide actions (`ui.command.warp.*`, with `create.other`,
  `delete.other`, `delete.all`, `rename.other`, `teleport.other`, `info.other`
  and `list.other` for staff actions). Dangerous actions require an appended
  `confirm` token. `delete all` offers server-wide deletion when
  `ui.command.warp.delete.all` is granted and otherwise warns that only the
  player's own warps can be deleted.
- **Warp safety checks.** A warp is marked unsafe when the floor below it is not
  solid, the feet/head space is obstructed, or a configured dangerous block
  (default lava, water, cobweb, TNT) is at the floor/feet/head position. The
  result is cached for 10 seconds; `teleport` asks for confirmation when the
  destination is unsafe, and `info` shows the reasons.
- **Warp legit mode.** `warp.mode = "legit"` (default) makes `/ui warp teleport`
  print the warp info and ask the player to travel manually instead of moving
  them.

## [1.21.5-alpha.22] - 2026-12-05

### Fixed
- **Bookshelf uncraft no longer duplicates books.** `ui:bookshelf_uncrafting`
  still returned 9 books after the bookshelf recipe dropped to 6 books + 3 logs,
  so 6 books + 3 logs → bookshelf → 9 books was a net gain of 3 books per
  cycle. The uncraft now returns 6 books, matching the recipe.

## [1.21.5-alpha.20] - 2026-12-05

### Changed
- **Bookshelf recipe: logs only in the third row.** The `minecraft:bookshelf`
  override is now `BBB / BBB / LLL`: the first two rows are books and only the
  bottom row is any log (the `minecraft:logs` tag, all wood types). This
  replaces the alpha.19 `LLL / BBB / LLL` layout, which also put logs in the
  first row.

## [1.21.5-alpha.19] - 2026-12-05

### Changed
- **Bookshelf recipe now uses logs.** The `minecraft:bookshelf` override is
  `LLL / BBB / LLL` instead of nine books: the top and bottom rows accept any
  log through the `minecraft:logs` tag (all wood types, including crimson and
  warped stems), and the middle row keeps three books. The new layout is close
  to vanilla (6 planks + 3 books) but counts logs as the wood ingredient.

## [1.21.5-alpha.18] - 2026-12-05

### Changed
- **Honey recipe rework.** `minecraft:honeycomb_block` is now a 3×3 of nine
  honeycomb (was 2×2/4) and the new `ui:honeycomb_block_uncraft` recipe returns
  the nine combs, so block ↔ comb conversion is lossless. `minecraft:honey_block`
  is now a 3×3 of nine honey bottles (was 2×2/4), and the vanilla
  `minecraft:honey_bottle` recipe (1 block + 4 glass bottles → 4 bottles) is
  replaced by 1 honey block → 9 honey bottles, making a block an exactly
  reversible 9-bottle storage form. New `ui:` recipes turn a glass bottle +
  honeycomb into a honey bottle (shapeless, so the honeycomb can sit in any free
  slot) and a honey bottle back into one honeycomb (the glass bottle is
  consumed, so this path is lossy). `minecraft:beehive` is now
  `LLL / HHH / LLL` with `L` = the `minecraft:logs` tag (every wood type,
  including crimson/warped stems) and `H` = honeycomb block.

### Notes
- Balance: honeycomb block 4 → 9 (2.25×) but lossless; honey block 4 → 9 bottles
  and block → 9 bottles (vanilla consumed 4 extra glass bottles on the way back).
  The comb ↔ bottle loop has no net gain — crafting the bottle costs a
  renewable honeycomb and a glass bottle, while the reverse recipe loses the
  bottle. The beehive now costs 27 honeycomb (three 9-comb blocks) + 6 logs,
  roughly nine times the vanilla honeycomb cost, gating renewable honey behind
  a larger investment.

## [1.21.5-alpha.17] - 2026-12-05

### Changed
- **`Recipes` renamed to `BasicRecipes`.** The class registers recipes for
  plain vanilla items and vanilla overrides, not PDC-backed custom items, so
  the new name makes that distinction clear. The private `customRecipes()`
  method is now `extraRecipes()`. `ItemsModules`, `ConfigRules`, the
  `UI-Items.toml` comment and the wiki were updated. Recipe keys and behavior
  are unchanged.

## [1.21.5-alpha.16] - 2026-12-05

### Fixed
- **The status screen's `[Disconnect all]` button now works.** The hidden
  `/ui wirelessbind disconnectall <world> <x> <y> <z>` action carries exactly
  six arguments, but the handler required seven (`args.length < 7`), so every
  click from a real status screen failed the arity check and only printed the
  usage line. The requirement is now `< 6`; `[Disconnect]` on a single device
  was already using the correct count and is unchanged.

## [1.21.5-alpha.15] - 2026-12-05

### Fixed
- **`/ui wirelessbind status` now works when looking at redstone wire.**
  Redstone dust is a collisionless block, so the old collider-only ray-trace
  passed straight through it and reported the block underneath, always ending
  in "look at a supported redstone device". Status now tries an outline trace
  first (which sees dust and other passable linkable devices) and falls back to
  the collider trace so tall grass or flowers in front of a lamp/piston/etc. do
  not block the lookup either.

## [1.21.5-alpha.14] - 2026-12-05

### Changed
- **Ancient debris → netherite scrap is blast-furnace-only.** The
  `crafting.vanilla_overrides` group now removes the vanilla
  `minecraft:netherite_scrap` furnace recipe before registering the blasting
  replacement, so a regular furnace can no longer produce scrap. The existing
  320-tick / 1 XP blasting tuning is unchanged.

## [1.21.5-alpha.13] - 2026-12-05

### Added
- **Advanced DFC vent tuning.** The pressure-driven roof plume now exposes its
  layer weights (`vent_white_weight`, `vent_cloud_weight`,
  `vent_signal_weight`, `vent_large_weight`), normalized layer thresholds
  (`vent_signal_start` / `vent_signal_full`, `vent_large_start` /
  `vent_large_full`), motion multipliers (`vent_rise_multiplier`,
  `vent_spread_multiplier`) and a hard per-tick cap
  (`vent_max_particles_per_tick`, default `40`). Defaults reproduce the
  `1.21.5-alpha.12` look; setting all weights to `0` falls back to white smoke.
  Config rules, the UI-MBS template, the wiki and `ReactorVentTest` cover the
  new knobs.

## [1.21.5-alpha.12] - 2026-12-05

### Changed
- **DFC roof vent is now driven by shield pressure.** The old 5-second
  hardcoded smoke/radiation brackets are gone. A smooth plume now scales with
  the `P` value (MPa) from `reactor.vent_pressure_min` (default `0.5`) to
  `reactor.vent_pressure_max` (default `20.0`): white smoke and cloud puffs
  form the base, the campfire signal column ramps in at mid pressure, and
  large smoke appears near the top of the range. The emission rate is capped by
  `reactor.vent_particles_per_sec` (default `60`) and the plume respects the
  existing `reactor.particle_view_distance` viewer gate.
- **The vent is purely visual.** It no longer vents pressure, heat or
  radiation; hot-core and fusion-product venting remain the only passive
  radiation sources inside the sealed chamber.

### Removed
- **Legacy `ReactorManager.tickPressure()`.** The 5-second pressure task, its
  `PRESSURE_INTERVAL` scheduler entry and the pressure-scaled chamber radiation
  are removed. Shield pressure still drives shield stress and the Core Stats
  sign exactly as before.

## [1.21.5-alpha.11] - 2026-12-04

### Fixed
- **DFC radiation no longer leaks outside the core chamber.** Every passive DFC
  radiation source now checks the sealed glass room from `darkfusionreactor.nbt`
  (the 7×7×7 interior air component: X −3..3, Y −8..−2, Z −3..3 relative to the
  anchor). The old code used the whole 10×10×9 template bounding box for the
  hot-core radiation, and point-radii (4–5 blocks) around the roof anchor for
  pressure venting and fusion-product venting — so players standing on the roof,
  next to the reactor or inside the surrounding shell received radiation with no
  visible source. The meltdown detonation intentionally keeps its wider blast
  radiation.

## [1.21.5-alpha.10] - 2026-12-04

### Fixed
- **Coal generators survive a restart again.** The structure registry is now
  the source of truth for generator restore: the old restore required the
  legacy `is_generator` block tag, which the item-frame assembly path never
  wrote, so frame-assembled generators vanished after a restart. The tag is
  self-healed on every registration/restore path, the frame path writes it,
  and a stale registry row of another type at the same position is replaced.
  Generators whose chunk is not loaded at startup are registered anyway and
  resume when the chunk loads.
- **Broken generators no longer leave a ghost energy source.** Removing a
  generator also removes its `GENERATOR` network node, and the generator task
  sweeps nodes whose furnace disappeared without a block-break event
  (explosion, world edit, `/setblock`). Stale generator rows are purged for
  loaded chunks instead of staying in the database forever.
- **The DFC can now charge its startup buffer completely.** Junction charging
  used the lossy pull, so every case-wall hop ate one energy: the buffer could
  drain the network yet stay permanently a few points short of the startup
  requirement (the reported "~11 energy left" state). It now pulls gross
  energy straight into its own buffer. The particle accelerator engine
  (which also stores its charge locally) had the same distance-loss stall and
  uses a gross pull as well.
- **The DFC no longer writes phantom cable rows.** The output entry used to
  create a network node (and a `cable` registry row) at the block under the
  reactor base; the traversal already seeds the adjacent cable nodes, so the
  node was unnecessary and made a non-cable block a permanent router. Cable
  registry rows are now also purged when their block is not a cable, and
  `CableNetwork.addNode` refuses non-cable blocks.
- **Multiple DFCs are restored after a restart.** The loader only returned the
  first `reactors` row. Every row is loaded now (deduplicated by location).
- **DFC rows can no longer collide across worlds.** `reactor_id` is the table
  primary key and omitted the world, so two reactors at the same coordinates
  in different worlds overwrote each other. The id now includes the world, the
  save deletes any existing row for the exact location first (cleaning legacy
  ids), and a disassembly removes every row at the location.
- **The coal generator no longer freezes with a tiny buffer.** The production
  gate required room for a full pass even when the configured buffer was
  smaller than one pass; it now requires only the room that can exist. The
  buffer activity counters also use the amount the buffer actually accepted.

## [1.21.5-alpha.9] - 2026-12-04

### Changed
- **`/ui wirelessbind status` now follows the player's block interaction range.**
  The status ray-trace uses the `block_interaction_range` attribute as a soft
  limit, so by default it only reaches about 4.5 blocks. The new
  `wireless_redstone.status_hard_limit` setting (default 64, previously
  `status_reach`) caps the ray-trace regardless of how high the attribute is,
  preventing inflated client attributes from making the server trace far.
  Looking at a device beyond the soft reach now reports that it is out of the
  interaction range instead of silently saying nothing was found.
- **Distinct wireless connection errors.** A cross-dimension bind attempt says
  "Couldn't connect to destination in another dimension", while a link beyond
  `max_distance` says "Destination is too far away". Both texts, plus the new
  out-of-range status message, live in the `wireless_redstone` message sections
  of `configs/UI-World.toml`.

## [1.21.5-alpha.8] - 2026-12-04

### Added
- **`/ui wirelessbind status` — inspect and disconnect wireless links in game.**
  The command ray-traces the block the player is looking at and lists every
  connected device with its type, coordinates and distance. Each entry has a
  clickable `[Disconnect]` button, and `[Disconnect all]` clears the whole
  group. The list also shows the connected-device count and the current limit.
- **Dimension and distance limits for wireless redstone.** Links never cross
  dimensions, and two devices farther apart than
  `wireless_redstone.max_distance` (new setting, default 64 blocks) cannot be
  bound — the attempt reports "destination too long". Existing links that end
  up too far away (pistons move a device, the limit is lowered on reload) are
  auto-disconnected. `wireless_redstone.status_reach` controls the status
  ray-trace range (default 64). Every new message, including the status screen
  and the disconnect buttons, lives in the `messages.wireless_redstone` /
  `messages_ru.wireless_redstone` sections of `configs/UI-World.toml`.

## [1.21.5-alpha.7] - 2026-12-04

### Changed
- **Fireball recipe balance: glowstone dust swapped for cobbled deepslate.**
  The shaped 3×3 vanilla fire-charge override now uses cobbled deepslate in the
  bottom-left slot: `coal charcoal flint` / `gunpowder redstone leather` /
  `cobbled deepslate string feather`, result 1 fire charge. Glowstone dust was
  the most awkward ingredient in the set and is also consumed by other
  recipes, so the craft now costs a common Overworld mining block instead.
  The recipe still uses nine distinct ingredients in every slot and remains
  craftable in a normal crafting table.
  Complexity: medium (3/5) — no sub-crafts are needed any more, but the craft
  still costs gunpowder, leather, redstone and flint.

## [1.21.5-alpha.6] - 2026-12-04

### Changed
- **Every custom-item recipe key now lives in the `ui:` namespace.** The craft
  listeners registered their recipes with `new NamespacedKey(Main.getInstance(), ...)`,
  so the keys came out as `ui-core:<name>` while the bundled definitions in
  `Recipes.java` and the docs used `ui:`. All recipe keys go through the new
  `Keys.recipe(String)` helper, which always uses `ui:`. This covers the 21
  UI-Items craft listeners (including the four Hazmat pieces), the space rocket
  (UI-Shared) and the protection block (UI-Protection). PDC tag keys are
  unchanged, so already crafted items keep working.

### Added
- **Vanilla fireball (fire charge) recipe replaced.** The vanilla blaze
  powder + coal + gunpowder recipe is now a shaped 3×3 recipe in a normal
  crafting table:
  `coal charcoal flint` / `gunpowder redstone leather` /
  `glowstone dust string feather`, result 1 fire charge. Because it is a vanilla
  override (not a custom-item recipe) it is not gated to the Crafter.
  Complexity: high (4/5) — nine distinct ingredients in every slot; most are
  renewable (creeper, cow, spider, chicken, gravel, logs) and two have
  sub-crafts in this pack (glowstone dust, blaze powder via the custom blaze
  rod), but no diamonds or netherite are involved, so it is a mid-game craft.

## [1.21.5-alpha.5] - 2026-12-04

### Fixed
- **Flood of `Player moved wrongly!` warnings while a player is frozen on the
  auth screen.** The auth freeze cancels block-crossing moves, so Paper keeps
  rolling the client back; every rejected step was logged as a cheat warning and
  filled the console. `AuthListener` now handles Paper's `PlayerFailMoveEvent`
  for unauthenticated players and clears only the log flag: the rollback and the
  freeze stay in place, the expected warning is no longer printed.

## [1.21.5-alpha.4] - 2026-12-04

### Changed
- **Recipes are now registered by the plugin through the Paper recipe API
  instead of datapack JSON.** The 36 bundled recipes that lived in
  `data/ui/recipe/` and `data/minecraft/recipe/` moved into a single, readable
  `Recipes.java` class in UI-Items (`mechanics/crafting`), where new or changed
  recipes can be added as ordinary Java definitions. Vanilla overrides reuse
  their `minecraft:` keys and replace the original recipes at startup.
- **Recipe toggles moved from the datapack config to `UI-Items.toml`.** The
  former `datapack.modules.custom_recipes` and `datapack.modules.vanilla_recipes`
  switches are replaced by `crafting.custom_recipes` and
  `crafting.vanilla_overrides` in the new `[crafting]` section. Recipe
  registration still happens at startup, so changing either switch needs a
  restart. The datapack JSON recipe folders and their part switches are gone.

### Fixed
- **`DatapackPackBootstrapTest` now uses live datapack parts** instead of the
  removed recipe parts, so the disabled-part coverage still verifies the pack
  builder.

## [1.21.5-alpha.3] - 2026-12-03

### Security
- **Patched vulnerable transitive dependencies flagged by Dependabot.** Paper's
  dev bundle pinned older library versions, and `toml4j` pulled old Gson into
  the shipped UI-Core jar. The root build now forces `guava 33.7.2-jre`,
  `lz4-java 1.11.4`, `jline 3.30.15`, `netty 4.2.17.Final`,
  `log4j 2.26.1`, `plexus-utils 3.6.1` and `gson 2.14.0` on every
  configuration; all `io.netty` modules stay on the same patched line.
  `commons-lang 2.6` (no fixed release exists) is excluded from Paperweight's
  local server classpath, where it was never compiled against or shipped.
  Resolved versions were verified with `gradlew :ui-core:dependencies`, and the
  UI-Core jar now contains Gson `2.14.0` instead of `2.8.1`.

## [1.21.5-alpha.2] - 2026-12-03

### Fixed
- **Cancelling a pending access-list operation with the opposite command now
  reports the cancellation instead of a misleading error.** Running
  `/ui blacklist remove <player>` while an addition was pending removed the
  scheduled addition and then answered "player not found in Blacklist" (the
  same for an add over a pending removal, and for `on`/`off` over a pending
  state change). `cancelOpposingPlayer`/`cancelOpposingState` now return the
  cancelled operation, and the command output names it with the remaining time
  ("Cancelled pending addition of X to Blacklist (was due in 4m)"). When no
  pending operation existed, the previous messages are unchanged.

## [1.21.5-alpha.1] - 2026-12-03

### Changed
- **`/ui whitelist list`, `/ui blacklist list`, `/ui opwhitelist list` and
  `/ui opblacklist list` now show the full status view.** The list includes the
  pending enable/disable countdown in the header, members that will be removed
  (red, with the remaining time) and players that will be added (gray, with the
  remaining time) — everything the separate `status` action used to show.
- **The `<list> status` actions were removed.** With the list view carrying the
  pending operations, `/ui whitelist status`, `/ui blacklist status`,
  `/ui opwhitelist status` and `/ui opblacklist status` are no longer
  registered; tab completion and `/ui help` no longer offer them.
  `/ui liststatus` and `/ui opliststatus` are unchanged.

## [1.21.4-alpha.1] - 2026-12-03

### Added
- **Creative-tab (CT) packet logging with `/ui ctplog`.** Every creative-mode
  slot packet from a watched player can now be recorded to the console,
  to holders of `ui.ctplog.receive` (OP by default), or both. Each record
  carries a compact SNBT diff (`new` / `changed` / `removed` item tags) rather
  than the full NBT dump shown by `/ui item view`. The feature switch in
  `UI-Other.toml` (`features.creative_tab_log.enabled`, on by default) is
  separate from the runtime `/ui ctplog on|off` switch, which starts off; the
  watch list (`add|remove <all|player>`, `list`, `status`, `target`) also
  starts empty. When the config feature is disabled, every action answers
  with error `014`. Command access and each self/other/all add/remove action
  have their own permission nodes.

## [1.21.3-alpha.3] - 2026-12-03

### Fixed
- **UI-Datapack's bootstrapper no longer crashes with
  `NoClassDefFoundError: com/ultimateimprovements/config/MessageLanguages`.**
  `PackLanguage` (and the message parser in `DatapackMessages`) called
  `MessageLanguages` from UI-Core while Paper was still running the
  bootstrapper, before plugin classes are loadable; UI-Core is deliberately not
  bundled into the UI-Datapack JAR, so the class lookup failed and the whole
  addon was skipped. The language-code validation and section mapping now live
  directly in `PackLanguage` (same `[a-z0-9_-]+` rule and `messages` /
  `messages_<code>` sections), so the bootstrap path is self-contained again.

## [1.21.3-alpha.2] - 2026-12-03

### Fixed
- **Netherite (ancient debris) now uses the same explicit ore-override shape as
  every other ore.** Both netherite vein variants — `ore_ancient_debris_large`
  (large debris) and `ore_debris_small` (small debris) — already had the
  `rarity_filter: 3` and the reduced `size`; they now also declare `count: 1`
  before the filter so the placement chain matches the count-based ores instead
  of relying on the implicit single candidate per chunk. Generation is
  unchanged from `1.21.3-alpha.1`; this makes the override easy to audit and
  guarantees all netherite vein types are covered.

## [1.21.3-alpha.1] - 2026-12-03

### Changed
- **Ore generation is now about three times rarer in every dimension, and ore
  veins are roughly 30% smaller.** The bundled 26.3 datapack now overrides all
  vanilla `minecraft:worldgen/placed_feature/ore_*` entries with an extra
  `rarity_filter` of `3` (or triple the existing rarity chance), and overrides
  the matching `minecraft:worldgen/feature/ore_*` entries with a reduced `size`.
  This covers the Overworld, Nether and End ore features and their deepslate,
  buried, delta and debris variants. Only newly generated chunks are affected;
  existing terrain keeps the ores it already has. The large copper/iron vein
  density functions are unchanged.

## [1.21.2-alpha.2] - 2026-12-01

### Fixed
- **Pending access-list changes now appear on the kick screen when they are
  the reason the login is denied.** A player scheduled for a whitelist
  addition cannot see the “you will be added to the whitelist in …” chat
  countdown while offline, and a player scheduled for a blacklist removal
  still gets the blacklist kick; the kick reason now appends the same
  localized countdown line below the usual whitelist/blacklist text
  (`messages[_en].punishment.timed.addition_warning` /
  `removal_warning`). Pending countdowns on the OP lists and non-blocking
  schedules (pending whitelist removal, pending blacklist addition) are
  unchanged.

## [1.21.2-alpha.1] - 2026-11-30

### Added
- **`/ui expsplit -t all` now requires an in-game confirmation dialog.** The
  mass split always opens a Custom Screen (with or without `-l`) that shows the
  number of online players, the level cap when `-l` is present, and the expiry
  time. **✔ Split all** executes the split, **❌ Cancel** aborts it and reports
  the abort in chat, and an unanswered dialog is closed and aborted after
  `expsplit.confirm_timeout_seconds` (default **15**, minimum 1, in
  `UI-Other.toml`). Closing the window with Escape ends in the same timeout
  path, because the client never reports that close. The dialog uses
  `DialogAction.CLOSE` plus an explicit clear-dialog packet, so no
  «Waiting for server…» screen appears. The `-l` cap is carried through the
  pending confirmation, so `-l` and `-t all` work together. Console senders
  (no client dialog) still execute the mass split directly, and the pending
  entry is dropped when the player quits. New
  `ExpSplitConfirmDialogScreen` + `ExpSplitDialogHandler`.

## [1.21.1-alpha.1] - 2026-11-30

### Added
- **`/ui expsplit [-l <lvl>] [-t <player|all>]`** — the experience-splitting
  command gained two flags. `-l <lvl>` splits at most that many whole levels
  from the top of the bar and keeps the lower levels plus the current bar
  fraction (a value of 0, a negative number, NaN/infinity or a non-number is
  declined; when the cap is greater than or equal to the player's level the
  whole bar is split anyway and a warning is shown). `-t <player|all>` makes the
  target player(s) run the split on themselves: their XP leaves their own bar
  and the bottle goes into **their** inventory, and every target is notified
  with the executor's nickname. `-t all` covers every online player and the
  executor gets an aggregate report (successes, skipped empty bars, skipped full
  inventories). Four permission nodes: `ui.command.expsplit` and
  `ui.command.expsplit.maxlevel` default to everyone, while
  `ui.command.expsplit.others` and `ui.command.expsplit.others.all` default to
  OP. The command now has `-l`/`-t` tab-completion, help-card usage lines and
  bilingual message keys in `UI-Other.toml`.

## [1.21.0-alpha.3] - 2026-11-30

### Added
- **`/ui sculk purge [-l <limit>]`** — drops every pending vanilla sculk charge
  cursor from the loaded catalyst block entities, so a tick-load spike caused by
  accumulated charges stops immediately instead of waiting for the cursors to
  decay. The scan walks the chunk block-entity maps (no block snapshots), covers
  every world and every loaded chunk, and also clears catalysts the plugin does
  not track (vanilla mob deaths, generated ancient cities). `-l <limit>` purges
  at most N charged catalysts per run for large worlds; without the flag
  everything loaded is purged. The command reports the number of charges and
  catalysts cleared (plus the elapsed time), warns when nothing was found, and
  notes when the limit was hit or when growth is still running. It requires the
  new **`ui.command.sculk.purge`** node, which defaults to OP; `/ui sculk stop`
  is not required and growth is not touched. See `SculkPurge`.

### Documentation
- **`charge_per_pulse` is documented as a lag hazard.** The comment in
  `UI-World.toml` now warns against large values (50, 100, ...): each pulse adds
  a new charge cursor to the catalyst's block entity, cursors do not merge, and
  every cursor probes six neighbouring faces each server tick until its charge
  decays, so a big charge becomes sustained
  `SculkSpreader.updateCursors` tick time long after the pulse. The wiki
  (`world-and-player.md`, `troubleshooting.md`) gained the same note plus the
  `interval_ticks >= 2 x charge_per_pulse` rule and the "grow wider, not
  harder" guidance. No behaviour change.

## [1.21.0-alpha.2] - 2026-11-30

### Fixed
- **Code panel keys now actually run their commands.** The bound commands were
  dispatched verbatim: a stored command that started with `/` (for example
  `command:(/give %entity% diamond)`) made Brigadier reject the line and
  `dispatchCommand` returned `false` silently, so an accepted code appeared to
  do nothing. Leading slashes are now stripped, `%player%` / `$player` /
  `{player}` / `{entity}` work in addition to `%entity%` / `$entity`, one
  failing command no longer aborts the rest, and every dispatch is logged
  (`executed` or `not executed (unknown command?)`) so a broken key is visible
  in the console. A key with no command or only blank entries is reported too.
- **Whitelist/blacklist checks in the code panel are case-insensitive.** Lists
  are stored lower-cased, so a player with uppercase letters in their name
  (`Steve`) used to be rejected by a `whitelist:Steve` key even though it
  matched.
- Code matching trims surrounding whitespace on both the stored key code and
  the entered code.

## [1.21.0-alpha.1] - 2026-11-30

### Changed
- **Messages are now English by default and language sections use a code
  suffix.** The unsuffixed `messages.*` section is English (the default):
  Russian moved to `messages_ru.*`, and any language added by hand uses
  `messages_<code>.*` (for example `messages_cn.*`). Existing installations are
  migrated automatically on startup: the old `messages` content is moved to
  `messages_ru` and the old `messages_en` content becomes the new `messages`.
- **New `messages.fallback` setting.** It picks the section consulted when a
  key is missing from the active `messages.lang` and defaults to `en`. Lookup
  order is: active language → configured fallback → English → built-in default.
- **`/ui language set` accepts any valid language code**, not only `en`/`ru`,
  so a manually added translation can be selected without a plugin update. The
  datapack language setting follows the same generic section mapping.

## [1.20.0-alpha.1] - 2026-11-30

### Changed
- **Access-list countdowns now cover every scheduled action on all four lists.**
  Any pending add or remove on the whitelist, blacklist, OP whitelist or OP
  blacklist sends the same generic warning: "you will be **added to** the
  &lt;list&gt; in X minutes" or "you will be **removed from** the &lt;list&gt;
  in X minutes", using the localized list name and the existing time units.
  The OP-specific "your operator status will be removed" texts were removed;
  `punishment.timed.addition_warning` / `removal_warning` are the only action
  messages. OP-list warnings still require the corresponding `[op_lists.*]`
  feature switch, but no longer require the player to already be OP, so a
  scheduled OP-whitelist addition also announces itself.

## [1.19.0-alpha.1] - 2026-11-30

### Added
- **`/ui opliststatus <all|opwhitelist|opblacklist> [player]`** — the operator
  counterpart of `/ui liststatus`: the target's OP-whitelist/OP-blacklist
  membership plus every pending add/remove and list enable/disable timer.
  `ui.command.opliststatus` (self) is `TRUE` by default,
  `ui.command.opliststatus.other` (other players) is `OP`; denials use error
  code `002`.
- **`/ui opwhitelist status` and `/ui opblacklist status`** — the OP-list views
  mark pending removals red and pending additions gray, each with the remaining
  time, and show a pending list enable/disable in the header.
- **OP-list countdown warnings** — a scheduled OP-whitelist removal and a
  scheduled OP-blacklist addition now warn the affected operator in chat that
  their OP will be revoked, using the same thresholds/per-second window as the
  other list warnings. Messages are
  `messages[_en].punishment.timed.op_whitelist_removal_warning` and
  `op_blacklist_addition_warning`. Warnings are suppressed when the player has
  no OP or the OP-list feature switch is off.

## [1.18.0-alpha.1] - 2026-11-30

### Added
- **`/ui liststatus <all|whitelist|blacklist> [player]`** — shows the player's
  membership in the selected access lists together with every pending timer
  (scheduled add/remove of the player, scheduled enable/disable of the list).
  The command defaults to the sender; viewing another player requires
  `ui.command.liststatus.other` (OP by default), while self-view is open to
  everyone via `ui.command.liststatus`. Permission denials use error code 002.
- **`/ui whitelist status` and `/ui blacklist status`** — list view that marks
  pending operations: red nicks are members that will be removed, gray nicks are
  players that will be added, each with the remaining time. Pending list
  enable/disable appears in the header.
- **Blacklist addition countdown warnings** — players scheduled to be added to
  the blacklist (`/ui blacklist add <player> -t …`, `add-temp`) now receive the
  same threshold and per-second warnings as whitelist removals. The message is
  configurable as `messages[_en].punishment.timed.addition_warning` in
  `UI-Core.toml`; both countdowns share `[access_control.warnings]`.

## [1.17.0-alpha.5] - 2026-11-29

### Changed
- **The bundled datapack is now named `ui-datapack` everywhere it is visible to
  the server.** The resource folder moved from `datapacks/UI-Datapack` to
  `datapacks/ui-datapack`, and the built archive/pack id is now
  `datapack/ui-datapack.zip` / `ui-datapack` (seen in `/datapack list`). The
  plugin, its config file (`UI-Datapack.toml`) and its name are unchanged.
  Startup cleanup removes the pre-rename `UI-Datapack.zip` and the old language
  zips, and still deletes legacy uppercase copies from `world/datapacks`.

## [1.17.0-alpha.4] - 2026-11-29

### Changed
- **The bundled datapack is one language-neutral pack instead of two
  (`UI-Datapack-en` / `UI-Datapack-ru`).** Advancement titles/descriptions and
  the pack description now live in `configs/UI-Datapack.toml`
  (`[messages.datapack]` for Russian, `[messages_en.datapack]` for English); the
  pack JSON carries config keys such as `datapack.advancement.kaboom.title`, and
  the bootstrapper substitutes the selected translation while it builds
  `datapack/UI-Datapack.zip` (zip, hash and auto-discovery unchanged).
  `datapack.lang` now only chooses the message section. Existing installs are
  repaired with the new message keys on the next start.

## [1.17.0-alpha.3] - 2026-11-28

### Fixed
- **`/ui item view` resolves translatable component keys.** Components such as
  `minecraft:item_name` could still fall back to the raw translation key
  (`item.minecraft.diamond_pickaxe`) or a `<lang:…>` tag. The viewer now looks
  the key up in the server's vanilla language table (NMS `Language`), fills in
  component arguments recursively and only then renders plain text. Unknown
  keys fall back to a title-cased last path segment, so an item name reads
  `Diamond Pickaxe` instead of `item.minecraft.diamond_pickaxe`.

## [1.17.0-alpha.2] - 2026-11-28

### Fixed
- **`/ui item view` no longer prints vanilla component plumbing.** The name,
  lore and component sections are rendered as plain text; the previous
  MiniMessage serialization appended raw hover/translate internals such as
  `<hover:show_item:bread:54><lang:item.minecraft.bread>` to every item name.
  The full machine-readable form is still available in the SNBT dump.

## [1.17.0-alpha.1] - 2026-11-28

### Changed
- **Item commands moved under `/ui item`.** `/ui itemnbt` is now
  `/ui item nbt` and `/ui durability` is now `/ui item durability`; the old
  top-level paths no longer exist. Permissions moved with them:
  `ui.command.itemnbt` → `ui.command.item.nbt` and
  `ui.command.durability` → `ui.command.item.durability`. The new
  `ui.command.item` umbrella grants every item subcommand.

### Added
- **New `/ui item view <player> [slot]` — full item-data viewer.** Read-only:
  prints the custom/display name, lore, enchantments and stored enchantments,
  durability, every set data component, all PersistentDataContainer tags and the
  complete vanilla NBT as SNBT. Slots mirror `/ui enchant` (`mainhand` by
  default, `offhand`, `bothhand`, `cursor`, `hotbar`, `armor`, `inventory`,
  `all`) plus individual armor pieces and raw inventory numbers 0-40. Open to
  every player by default through `ui.command.item.view`.

## [1.16.0-alpha.1] - 2026-11-28

### Added
- **`/ui showcraft` and `/ui craftrecipe` accept an item name and ask which
  recipe to use when several recipes make the same result.** Both commands used
  to require an exact `namespace:key` and silently showed/crafted that one
  recipe, which is impossible to guess for results with variants (e.g. planks
  from logs vs. wood, sticks from planks vs. bamboo, custom items sharing a
  vanilla base material). Now the argument may also be the result item — a
  material name (`cherry_planks`) or a custom item name (`lead_ingot`; spaces
  work too: `lead ingot`). If the result is produced by more than one recipe,
  the command stops, lists every matching recipe with its station as clickable
  entries and nothing is shown or crafted until one is picked. Exact
  `namespace:key` addressing keeps working unchanged, and tab-complete now
  suggests both keys and result item names.

## [1.15.0-release.1] - 2026-11-28

### Added
- **`auth.clear_stale_invulnerability` (default `false`)** — gates the join-time
  `Invulnerable` NBT reset that the auth system used to run unconditionally.
  An existing flag may be intentional (for example a staff member made immortal
  with `/ui god`), so a relog no longer silently drops it. Enable the option to
  keep the old defensive behaviour against "immortal player" leftovers from an
  interrupted authentication freeze.

## [1.14.0-alpha.4] - 2026-11-28

### Fixed
- **`/ui itemnbt` tab-complete no longer throws for console senders.** The
  `skullowner`/`bookauthor`/`compass set` suggestion paths cast the sender to
  `Player` to reach the server; the console produced a `ClassCastException`
  inside the suggestion provider and got no suggestions. They now use
  `Bukkit.getOnlinePlayers()` / `Bukkit.getWorlds()`.
- **Remaining silent failure paths:**
  - `/ui reports remove <id>` from the console now reports a failed queue
    removal instead of returning silently when the database write fails;
  - `/ui clan info|show` answers "Failed to load clan data" when the
    existence check passed but the row could not be read;
  - `/ui opself` no longer answers with an empty line when a message key is
    missing/blank in `UI-Admin.toml` — it names the missing key instead;
  - `/ui console lockdown on|off` and `/ui lockdown on|off` (server lockdown)
    now confirm the immediate state change directly to the console; the
    admin broadcast alone only reached players.

## [1.14.0-alpha.3] - 2026-11-28

### Fixed
- **Permission denials are no longer silent for the console, RCON and command
  blocks.** `CommandErrors.noPermission` and `sudoRequired` used to skip any
  non-player sender entirely, so a failed permission probe on a console-like
  executor made a `/ui` subcommand look like it did nothing. Both now send the
  `002`/`003` error to every sender type (the command-logger outcome is still
  recorded for players only).
- **The outdated `/ui auth` usage line is upgraded on existing installs.**
  `auth.admin.usage` in `UI-Auth.toml` advertised a smaller subcommand set than
  the command accepts (the EN line never listed `login`/`changepassword`, and
  neither line listed `forceloginrequest` before it was added). `repairFromBundle`
  only fills missing keys, so the stale value survived every update; a one-time
  upgrade now replaces untouched old defaults with the full list in both
  languages.

### Tests
- `PaperCommandTreeTest` — asserts that the `/ui` Brigadier tree parses
  `ui auth forcelogin rizer001` into `sub = "auth"` plus the intact greedy tail,
  so the legacy `String[]` contract used by the console/RCON path cannot regress.

## [1.14.0-alpha.2] - 2026-11-28

### Fixed
- **Player-only `/ui` subcommands no longer finish silently from the console.**
  Eight legacy executors bailed out with a bare `return false` (or an
  unhandled `false`) for non-player senders, and the `/ui` dispatcher has no
  Bukkit-style usage fallback, so `menu`, `advancement`, `suicide`,
  `forcesuicide`, `unlock`, `askpos`, `vote` and `dont_run_this_command`
  produced no reply at all in the server console. Player-only commands now
  answer with error `004` (`Only players…`), and any subcommand that still
  returns "not handled" gets error `001` from the dispatcher instead of total
  silence.
- **`/ui forcesuicide <player>` works from the console.** The command only
  needed a player to start the target's countdown; it now takes the executor's
  display name for the notification and reports missing arguments and unknown
  players instead of returning nothing.
- **`/ui vote create|delete|change|stats` with missing arguments prints a
  usage line** instead of ending silently; a denied vote sub-permission also
  stops with the `002` reply.
- **`/ui rep history <player>` is usable from the console.** The staff check
  used `!(sender instanceof Player) || !hasPermission(...)`, which turned the
  console into a "no permission" branch that `CommandErrors.noPermission`
  deliberately keeps quiet for non-players; the permission check now only
  applies to players.

## [1.14.0-alpha.1] - 2026-11-27

### Added
- **Meteors now have types and a configurable size.** The shell of the sphere
  is built from the weighted `[meteor.blocks]` section (default `DEEPSLATE`,
  `COBBLED_DEEPSLATE`, `BASALT`, `MAGMA_BLOCK`, equal chances, replacing the
  old `display_blocks` list). The single center block is chosen by the weighted
  `[meteor.types]` section: `wet` (water), `hot` (lava), `basic` (blackstone),
  `ore` (a random `[meteor.core_ores]` entry) and `ancient` (ancient debris).
  All types are equally likely by default except `ancient`, which is five times
  rarer (`0.2`).
- **Meteor size mode.** `[meteor.size]` picks the sphere radius with
  `static`/`list`/`range` modes (default `range` `1-8`), mirroring the spawn
  cooldown. The explosion scales with the radius via `[meteor.explosion]`:
  `power = base + per_size * size`, defaulting to `2 + 3 × size` capped at `30`
  (radius 2 keeps the old power of 8).

### Changed
- The obsolete `meteor.sphere_radius`, `meteor.explosion_power` and
  `meteor.display_blocks` keys are ignored; a one-time console notice points to
  the new sections.

## [1.13.0-alpha.7] - 2026-11-26

### Changed
- **Sudo password reset moved from chat into the sudo dialog.** After a wrong
  password the chat now only shows "Try again in Ns" — no clickable reset
  link. A registered player instead gets a "Reset password" button in the
  sudo dialog (next to Continue), which closes the dialog and sends the same
  reset request to the console; console confirmation is still required.
  The attempt cooldown default is now 15 seconds (was 10) in both code and
  `UI-Guard.toml`.

## [1.13.0-alpha.6] - 2026-11-26

### Fixed
- **Sudo password recovery is no longer blocked by the sudo password dialog.**
  `/ui sudo ...` was listed in `sudo.dangerous_commands`, so every subcommand —
  including `/ui sudo reset` — was intercepted and asked for the sudo password
  before it ran. A player who forgot the password could therefore never send a
  reset request to the console: the recovery path asked for the very password
  it was supposed to recover. `/ui sudo ...` is now always exempt from the sudo
  gate (the command's own `ui.command.sudo` permission still applies), the
  stale entry is removed from the default config, and existing installations
  get it dropped automatically on the next start.

## [1.13.0-alpha.5] - 2026-11-26

### Fixed
- **Players no longer stay immortal after a successful login.** The pre-auth
  snapshot read `Player#isInvulnerable()`, which on Paper also reports the
  implicit CREATIVE/SPECTATOR immunity. A creative player therefore had
  `invulnerable = true` stored as their "original" state; after login the
  freeze was rolled back with `setInvulnerable(true)` and persisted into
  `player.dat`, so hits never registered and the bug survived restarts. The
  snapshot now reads the real NBT flag via `isMarkedInvulnerable()`, and the
  recovery snapshot is written *before* the frozen body (ADVENTURE, zero
  movement speeds, `Invulnerable:1b`) is applied. A new
  `clearStaleInvulnerability` also drops an obsolete flag left by an older
  build on the next join, repairing already-broken players.

## [1.13.0-alpha.4] - 2026-11-26

### Fixed
- **CI no longer fails on a machine-specific JDK path.** `gradle.properties`
  no longer pins `org.gradle.java.home` to a local Windows installation
  (`C:/Program Files/Eclipse Adoptium/...`), which made every GitHub Actions
  build fail with "Java home supplied is invalid". Gradle now uses
  `JAVA_HOME` (set by `actions/setup-java` on CI) and the Java 26 toolchain
  from the root `build.gradle`. Personal overrides belong in the user-level
  `~/.gradle/gradle.properties`, which is not committed.

## [1.13.0-alpha.3] - 2026-11-26

### Fixed
- **Vanilla `/op` and `/deop` keep the repeat-to-confirm gate while running
  as vanilla afterwards.** The CommandMap override stays removed: the first
  player execution is cancelled with the deprecation notice and the
  repeat-to-confirm prompt (`op.vanilla_confirm_seconds`, default 15 s); the
  repeated command is not cancelled, so vanilla executes it unchanged
  (permissions, argument handling, `ops.json` update, target notification),
  and the plugin's OP list is reconciled against the fresh `ops.json` one tick
  later. A missing repeat expires with the timeout notice; the console is not
  asked to confirm. Restored the `vanilla_confirm`, `vanilla_confirmed` and
  `vanilla_timeout` messages and the `op.vanilla_confirm_seconds` config key.

## [1.13.0-alpha.2] - 2026-11-26

### Fixed
- **Vanilla `/op` and `/deop` are no longer overridden.** The plugin no
  longer registers them through the CommandMap, so they keep their vanilla
  behaviour (permissions, argument handling, `ops.json` update, target
  notification). `OpCommandWatcher` now only watches the dispatch: it prints
  the deprecation notice with clickable `/ui op` / `/ui deop` suggestions and,
  after the command has run, reconciles the plugin's OP list against the real
  `ops.json` set. The OP whitelist/blacklist checks keep running as before and
  now work together with the vanilla command instead of a plugin replacement.
  The repeat-to-confirm flow and `op.vanilla_confirm_seconds` were removed.

## [1.13.0-alpha.1] - 2026-11-25

### Added
- **"Request a force login" button on the login dialog.** Below the confirmation
  button, a registered player who cannot log in can now ask the staff for help.
  Clicking it never authenticates anybody and changes no state: the plugin
  announces `Player X requests a force login — confirm with
  /ui auth forcelogin <nick>` in the console (plain text, no click/hover
  possible there) and in chat to online holders of `ui.alerts` / OP, where the
  whole line runs the command on click and shows a configurable hover hint.
  The button is rate-limited per player (default 15 s, `[auth.forcelogin_request]`
  `cooldown_seconds`, `enabled` master switch) so a frozen player cannot spam
  staff; the client always closes a dialog on any button press, so the login
  form is re-sent right after the click. The button is hidden on the
  registration form (an unregistered account cannot be force-logged-in).
- **`/ui auth forceloginrequest <on|off>`** lets alerts holders mute (or
  re-enable) the chat notifications; the preference is persisted per player in
  `ui_state` and the console log keeps recording every request. All texts —
  button label, request line, hover, cooldown, toggle feedback and usage — are
  configurable in both languages under `[messages.auth.forcelogin_request]` /
  `[messages_en.auth.forcelogin_request]` plus
  `auth.dialog.forcelogin_request_button`.

## [1.12.0-alpha.4] - 2026-11-25

### Added
- **The LuckPerms download link is clickable in chat by default.** The
  `luckperms_warning.download` defaults in both languages now wrap the URL in a
  MiniMessage `<click:open_url:'https://luckperms.net/download'>` event with an
  underlined, white label. Console output is unaffected: the startup banner
  keeps printing the plain URL (consoles cannot open links). Installations that
  never edited the line are upgraded once by
  `AddonConfigManager.upgradeLuckPermsDownloadLink`; customised text is kept
  as-is. `StartupAlertMessagesTest` now asserts the click event in both
  language sections.

## [1.12.0-alpha.3] - 2026-11-25

### Added
- **Startup alert texts are configurable in both languages** (`UI-Core.toml`).
  The loaded-success chat line and the missing-LuckPerms warning moved out of
  hard-coded English into the message config:
  - `[messages.loaded_alert]` / `[messages_en.loaded_alert]` — `message`
  - `[messages.luckperms_warning]` / `[messages_en.luckperms_warning]` —
    `message` and `download` (second line with the link)
  `LoadedAlertListener` reads them through `MessageUtil.raw`, so `/ui reload`
  applies edits live and the active language follows `messages.lang` like the
  rest of the plugin. New `StartupAlertMessagesTest` guards both language
  sections and MiniMessage rendering.

## [1.12.0-alpha.2] - 2026-11-25

### Changed
- **`[luckperms_warning] enabled` now gates every LuckPerms warning**, like
  `[loaded_alert] enabled` gates the loaded-success alert: the one-shot chat
  warning for alerts holders **and** the console startup banner are both
  silenced when it is false. With the toggle off the startup log shows only
  `[VersionCheck] LuckPerms not found — warning disabled`. Both toggles are
  now registered in `ConfigRules`, so config validation covers them and the
  bundled `UI-Core.toml` template is checked by `ConfigRepairTest`.

## [1.12.0-alpha.1] - 2026-11-25

### Added
- **One-shot "LuckPerms not found" startup warning** (ui-core). The
  load-success alert pass now also tells alerts holders (`ui.alerts` / OP)
  once per server session when LuckPerms is missing, with a download link:
  permissions, groups and `%prefix%`/`%suffix%`/`%group%` placeholders depend
  on it, so LuckPerms is highly recommended. The console startup check
  (`VersionCheckModule`) now states the same "HIGHLY RECOMMENDED" wording.
  New toggle `[luckperms_warning] enabled` (default true, `UI-Core.toml`,
  read live).
- **Console success line `UltimateImprovements loaded successfully!`** printed
  at the end of the startup sequence, matching the in-game alert text.

## [1.11.0-alpha.31] - 2026-11-25

### Added
- **`/ui uninstall` — remove the whole plugin family.** The command deletes
  every `UI-*.jar` from the plugins directory and staged `UI-*.jar` files from
  `UltimateImprovements/update/`; a restart finishes the removal (on Windows
  the JARs of running plugins are locked and are reported for manual deletion).
  It is disabled by default (`uninstall.enabled = false` in `UI-Other.toml`)
  and answers with error `018` while off. Access requires the new
  `ui.command.uninstall` permission (default `FALSE`, so neither players nor
  OPs get it out of the box) **and** the `uninstall.mode` /
  `uninstall.players` nickname list (whitelist by default, blacklist optional;
  the console is exempt). The command is also in the default
  `sudo.dangerous_commands` list, so players need an active sudo session.

## [1.11.0-alpha.30] - 2026-11-25

### Fixed
- **Access-list follow-ups after the nickname-casing change.** A repeated
  `/ui blacklist add` or `/ui opblacklist add` now still kicks / de-ops the
  online target when the entry already exists under another casing (the
  duplicate add returns “already in the list” but no longer skips the online
  action). Whitelist-removal countdown state is now keyed by the lower-cased
  player name, so rejoining with a mixed-case stored name (`Smile_W`) correctly
  resets the cadence and re-announces the exact remaining time instead of
  keeping stale warning state.

## [1.11.0-alpha.29] - 2026-11-25

### Fixed
- **Access lists keep player nicknames in their original casing.** The
  whitelist, blacklist, OP whitelist and OP blacklist used to lower-case every
  added nickname (`Smile_W` was stored as `smile_w`), and all lookups were
  plain lower-case comparisons. Names are now stored exactly as typed, while
  matching stays case-insensitive: adding `smile_w` after `Smile_W` is still
  rejected as a duplicate, `/ui whitelist remove SMILE_W` removes the stored
  `Smile_W` entry, and the list view shows the saved casing. Scheduled
  (delayed/temp) changes preserve the typed casing too, and their persisted
  rows are deduplicated case-insensitively. Punishment commands now resolve
  online targets case-insensitively as well, so `/ui punish ban smile_w`
  correctly kicks and records the online `Smile_W` instead of falling back to
  the offline path.

## [1.11.0-alpha.28] - 2026-11-25

### Added
- **“Added back” notice for cancelled whitelist removals.** When an add
  cancels a pending whitelist removal, the affected player is told that they
  were re-added and will not be removed (`timed.readded_notice`). Online
  players get it immediately; offline players get it on their next join
  (persisted in `ui_state` for up to seven days). A later removal clears the
  stored notice. Rejoining while a removal is still pending now explicitly
  resets the countdown, so the player always receives the exact remaining time
  again instead of inheriting countdown state from before the disconnect.

## [1.11.0-alpha.27] - 2026-11-25

### Added
- **Countdown warnings before scheduled whitelist removals.** A removal
  scheduled with `/ui whitelist remove <player> -t <time>` (or the automatic
  expiry of an `add-temp` entry) now announces the remaining time to the
  affected player with the same cadence as the scheduled restart: the first
  message shows the exact time left, then messages fire at every configured
  threshold (`access_control.warnings.warning_times`, default `1h`, `30m`,
  `15m`, `5m`, `1m`, `45s`, `30s`, `15s`), followed by a per-second countdown
  from `second_report_from` (default `10s`). Cadence state is tracked per
  player and schedule: a replaced/cancelled removal starts fresh, and a
  reconnecting player immediately sees the current remaining time. Warnings
  stop while the whitelist is disabled or the player is no longer listed.
  When the removal executes, an online player is kicked immediately with the
  new `removal_kick` message instead of waiting for the periodic access check.
  Texts live under `messages[_en].punishment.timed.removal_warning`,
  `removal_kick` and `unit_seconds|minutes|hours|days` in **UI-Core.toml**;
  the switch and thresholds are in **UI-Punish.toml** under
  `[access_control.warnings]`.

## [1.11.0-alpha.26] - 2026-11-22

### Changed
- **Reworked the blaze powder recipe.** The datapack now crafts one blaze
  powder from a 3x3 pattern of resin bricks, a gold block, an experience
  bottle, a trial key, a honeycomb block and a magma block instead of the
  previous amethyst shard, charcoal, resin brick and breeze rod layout. Both
  the `en` and `ru` datapacks are updated.

### Fixed
- **`build/` output is no longer tracked.** Gradle build output under `build/`
  was committed by mistake and showed up in `git status`; it is now untracked
  and ignored, while the real `scripts/build/` sources stay tracked.

## [1.11.0-alpha.25] - 2026-11-21

### Changed
- **Per-head sunburn break chances.** The single
  `sunburn.head_break_chance_percent` (default `0.1`) now acts as the fallback
  for heads not listed in the new `[sunburn.head_break_chances]` section. The
  bundled defaults are `SKELETON_SKULL = 0.4`, `WITHER_SKELETON_SKULL = 0.2`,
  `PLAYER_HEAD = 0.1`, `ZOMBIE_HEAD = 0.5`, `CREEPER_HEAD = 0.6`,
  `PIGLIN_HEAD = 0.3`, `DRAGON_HEAD = 0.1`. Entries that are not wearable heads
  are warned about and ignored; existing configs get the section on startup.

## [1.11.0-alpha.24] - 2026-11-21

### Added
- **Mob/player heads worn in the helmet slot now burn away in the sun.** Heads
  have no durability, so `player.damageItemStack` never wore them down and they
  protected from sunburn forever. Instead, every helmet degrade step
  (`sunburn.helmet_degrade_interval`) now rolls
  `sunburn.head_break_chance_percent` (default `0.1`, `0` disables it). On a hit
  the head is removed from the armour slot, the player hears the item-break and
  fire-extinguish sounds, catches fire like a bare head and gets a chat message
  in the active language (`messages.sunburn.head_broken` /
  `messages_en.sunburn.head_broken`, `%head%` placeholder). Every vanilla skull
  and head counts (player, zombie, creeper, dragon, piglin, skeleton, wither
  skeleton), including custom-textured `PLAYER_HEAD` items; wall-mounted block
  variants are ignored.

## [1.11.0-alpha.23] - 2026-11-21

### Added
- **Meteor commands `/ui meteor status|skip|unskip|reset` and a configurable
  spawn cooldown.** `status` shows the time until the next meteor and is
  available to everyone by default (`ui.command.meteor.status`). `skip` marks
  the next due meteor to be skipped: the timer still runs out, no meteor spawns
  and a brand-new cooldown starts; `unskip` cancels that pending skip before it
  fires. `reset` restarts the timer from now with a fresh cooldown (all three
  are OP by default with their own nodes).
- The spawn interval moved from `[meteor.interval]` (minutes range) to
  `[meteor.cooldown]` with three modes: `static` (one value), `list` (a random
  entry) and `range` (a random number of seconds between two bounds, e.g.
  `40m-50m`). Every value uses the `s`/`m`/`h`/`d` suffixes; invalid entries are
  warned about and replaced by the defaults. The bundled default is
  `mode = "range"`, `range = "40m-50m"`.

### Changed
- `/ui meteor spawn` now defaults to OP instead of being denied to everyone
  (`PermissionDefault.OP`), and still uses its own `ui.command.meteor.spawn`
  node.

### Fixed
- The meteor timer is now driven by a wall-clock deadline polled once per
  second, so status, skip, unskip and reset act on the real remaining time
  instead of a delayed task that could not be inspected or moved.

## [1.11.0-alpha.22] - 2026-11-21

### Fixed
- **`/ui durability` and `/ui showcraft` print raw MiniMessage tags.** Both
  commands fetched their config strings and passed them straight to
  `CommandSender#sendMessage(String)`, which is the legacy path, so
  `<dark_red>`, `<gray>` and friends showed up literally (e.g. the
  "Only a player can use this command!" reply from the console). Every message
  now goes through `MessageUtil.parse(...)`, including the `%placeholder%`
  substitution chains. Checked the rest of the recently added / renamed
  commands: `clear`, `craftrecipe`, `language`, `lockdown`, `maintenance`,
  `anticheat`, `changedimmension`, `scoreboardnick`, `enchant`, `god`, `feed`
  and the vanilla `op`/`stop` wrappers already parse correctly.

## [1.11.0-alpha.21] - 2026-11-21

### Fixed
- **Meteors no longer hang in the air above their own crater.** The impact is
  now split into three stages: the explosion fires the moment the falling
  sphere's lower edge touches the ground, the sphere keeps sinking to the
  freshly carved crater floor, and only there does it turn into the solid
  meteorite structure. Previously the structure was placed at the contact
  point, one block above the old surface, so after the explosion removed the
  terrain it was left floating above the hole. The Marker and BlockDisplays
  are invulnerable so they survive the blast they trigger.

## [1.11.0-alpha.20] - 2026-11-21

### Changed
- **The auth screen also clears velocity when it opens and on every blocked
  move.** Besides the freeze-time reset, the velocity is zeroed right after the
  dialog is sent (initial join and every re-open) and whenever a movement packet
  is cancelled, so the client never accumulates fall speed behind the screen.
  This is tied to blocked movement events, not to a per-tick task.

## [1.11.0-alpha.19] - 2026-11-21

### Changed
- **The auth freeze clears the player's velocity.** On top of the existing
  zeroed walk/fly speed the freeze now sets the velocity to zero, so a player
  who joins or logs out while falling (or with knockback/piston/elytra
  momentum) stops being predicted as moving by the client: no visible plunge
  behind the auth screen, and no leftover momentum to slip away from the frozen
  position. No flight is granted — the previous hover attempt stays reverted.

## [1.11.0-alpha.18] - 2026-11-21

### Changed
- **The auth freeze no longer forces the player to hover.** `alpha.17` made a
  frozen player fly in place to stop the fall/setback loop, but granting flight
  to unauthenticated players can interact badly with other flight-related
  mechanics. The freeze flags are back to the previous behaviour (ADVENTURE,
  zero walk/fly speed, flight not granted). The actual dialog fix is unchanged:
  a cancelled move never re-opens the auth screen, so a player who joins or
  logs out in the air can still finish typing the password — the server may
  keep setting them back until login, but the window stays put and its contents
  are not wiped.

## [1.11.0-alpha.17] - 2026-11-21

### Fixed
- **The authorization dialog no longer re-opens (and clears the typed password)
  while the player is frozen in mid-air.** A paused dialog does not stop
  server-side physics: a player who joined or logged out above the ground kept
  falling, `PlayerMoveEvent` stayed cancelled, and the server set them back every
  tick. Each of those cancelled moves was mistaken for "the auth window is
  gone", so the screen was re-sent every few seconds and the password field was
  wiped, plus the "Action blocked — you are not authorized yet" notice kept
  appearing. The freeze now keeps the player hovering (`setFlying(true)` with a
  zero fly speed, restored after login), and blocked movement cancels the event
  without re-opening the dialog — movement is a continuous signal, not a
  closed-window signal.

## [1.11.0-alpha.16] - 2026-11-21

### Changed
- **Command renames for clarity** (old names removed):
  - `/ui server lockdown …` → **`/ui lockdown …`** (`/ui server` is gone);
  - `/ui ac` → **`/ui anticheat`**;
  - `/ui chgdim` → **`/ui changedimmension`**;
  - `/ui dura` → **`/ui durability`** (still scales the vanilla `damage`
    component; all messages now live in `UI-Other.toml` under
    `messages.durability` / `messages_en.durability`, English by default);
  - `/ui lang` → **`/ui language`** with the new `status` and `set <en|ru>`
    subcommands (permission `ui.command.language`, open to every player by
    default; `set` writes `messages.lang` and warns about restart or
    `/ui reload`);
  - `/ui maint` → **`/ui maintenance`**.
- **Permission nodes now match the new command names**:
  `ui.command.server` → `ui.command.lockdown`,
  `ui.command.ac` → `ui.command.anticheat`,
  `ui.command.chgdim` / `ui.command.chgdim.*` →
  `ui.command.changedimmension` / `ui.command.changedimmension.*`,
  `ui.command.dura` → `ui.command.durability`. Old nodes are no longer
  registered — re-grant the new ones in the permissions plugin.
- **`/ui enchant` target argument moved right after the action**: the syntax is
  now `give|take <player|all> <enchantment> <level> [slot]` (for example
  `/ui enchant give all minecraft:sharpness 5`). `all` applies the change to
  every online player, and the existing `confirm`/`cancel` flow works for both
  a single player and `all`.
- **`/ui craftrecipe` now requires `namespace:key`** instead of a bare recipe
  name; tab-complete lists every registered recipe in the namespaced form.

### Added
- **`/ui showcraft <namespace:key>`** (replaces `/ui cilist`): shows the
  result, the crafting station (crafting table, furnace, blast furnace,
  smoker, campfire, stonecutter, smithing table, or the custom Crafter), the
  ingredient grid/list, and station parameters such as cooking time and
  experience. Custom UI recipes are marked as Crafter-only. Own permission:
  `ui.command.showcraft` (default OP).

### Removed
- Aliases `/ui bc`, `/ui clans`, `/ui clearchat` and `/ui sbnick` (use
  `/ui broadcast`, `/ui clan`, `/ui clear chat` and `/ui scoreboardnick`).
- `/ui item` (`/ui item dura …` — the durability command is
  `/ui durability`).

## [1.11.0-alpha.15] - 2026-11-21

### Added
- **New `sunburn.skip_solid_blocks` option** (`UI-Player.toml`, next to
  `skip_non_solid_blocks`, default `false`): the opposite switch — when on,
  solid blocks no longer count as a roof and the upward scan passes through
  them, leaving only passable blocks as possible shelter (subject to
  `skip_non_solid_blocks`). Enabling both skip flags leaves no block able to
  shelter; the manager logs a warning at load in that case.

## [1.11.0-alpha.14] - 2026-11-21

### Added
- **New `sunburn.skip_non_solid_blocks` option** (`UI-Player.toml`, right after
  `block_blacklist`, default `true`): exposes the solidity check of the upward
  sun scan. With `true` only a solid block counts as a roof, so torches,
  plants and other passable blocks are skipped (previous behaviour); with
  `false` any non-air block above the head shelters the player. The
  `block_blacklist` is applied after this check, so listed blocks never
  shelter in either mode.

## [1.11.0-alpha.13] - 2026-11-21

### Changed
- **Sunburn now does its own sky check instead of the vanilla sky-light test.**
  `SunburnManager` scans the block column upward from the player's head: air,
  liquids and passable blocks are not cover, and every block from
  `sunburn.block_blacklist` is skipped because sunlight passes through it. The
  first remaining solid block shelters the player; reaching the world top
  without one means direct sunlight. This makes the blacklist authoritative
  and independent of how vanilla computes sky light (previously `TINTED_GLASS`
  and similar light-blocking entries could never matter).

### Added
- The default `sunburn.block_blacklist` now covers the other light-passing
  blocks besides glass: `ice`, `packed_ice`, `blue_ice`, `frosted_ice`,
  `slime_block`, `honey_block`, all eight copper grate variants (plain,
  exposed, weathered, oxidized and their waxed forms), `iron_bars` and
  `beacon`.

## [1.11.0-alpha.12] - 2026-11-21

### Added
- **New `sunburn.block_blacklist` option** (`UI-Player.toml`): a true
  blacklist — every solid block above the player's head shelters from the sun
  **except** the listed ones. Air, liquids and other passable blocks never
  count as cover (the same rule the radiation open-sky check uses). The
  default lists every vanilla glass block and pane (plain, tinted and all 16
  stained colours plus stained panes), because transparent roofs still pass
  sky light 15 and kept the player sunburned. Under a blacklisted block the
  player burns without a helmet and wears the helmet with one; under any
  other cover neither happens. An empty list means every cover block shelters;
  unknown material names are logged and skipped.

## [1.11.0-alpha.6] - 2026-11-20

### Added
- **`/ui feed` now has three modes:** `/ui feed <hunger|saturation|all> <player|all>`.
  `hunger` restores only the food bar, `saturation` only the saturation bar,
  `all` both. The target may be `all` for every online player; the confirmation
  shows the nickname for a single player and the count for several.
- **`/ui god` accepts `all` as a target:** `/ui god <on|off> [player|all]` applies
  the state to every online player, reporting a nickname for one player and the
  number of affected players for many.

### Fixed
- `/ui god` tab completion now suggests `on|off` and then players plus `all`
  instead of only player names.
- Tab completion for `/ui feed` suggests the three modes and then
  `<player|all>`; `/ui heal` completion is unchanged.

## [1.11.0-alpha.5] - 2026-11-20

### Changed
- **Custom-enchant wear now uses the Paper damage API as well.**
  `ItemDurabilityUtil.decreaseItemIntegrity` delegates to
  `ItemStack#damage(int, LivingEntity)` (which calls
  `LivingEntity#damageItemStack`), so every enchant use runs vanilla's
  `hurtAndBreak`: per-point Unbreaking rolls, a real `PlayerItemDamageEvent`,
  stat changes and the break event/sound. Low-durability warnings still work
  unchanged — `LowDurabilityWarningListener` listens to that event and sees the
  post-Unbreaking damage. Hand-rolled rolls remain only for
  `features.integrity.unbreaking.enabled = false` (raw wear) and for the
  percentage/editor methods, which deliberately do not emit vanilla events.

## [1.11.0-alpha.4] - 2026-11-20

### Changed
- **Sunburn wears the helmet through the Paper API instead of a private
  damage path.** `SunburnManager` now calls
  `Player#damageItemStack(EquipmentSlot.HEAD, amount)`, which runs the whole
  vanilla wear pipeline: Unbreaking rolls, `PlayerItemDamageEvent`, stat
  changes, the `PlayerItemBreakEvent`/break sound and the equipment-slot
  update. The hand-rolled `degradeHelmet` helper and its
  `ItemDurabilityUtil` fallback are gone — no need to reimplement vanilla
  durability. The `helmet_durability_loss` value is passed straight to the
  API.

## [1.11.0-alpha.3] - 2026-11-20

### Fixed
- **Sunburn now actually wears the helmet's vanilla durability.** Two bugs
  made the helmet look indestructible. First, `helmet_degrade_interval` was
  counted in checks instead of ticks: with the defaults (`check_interval = 80`,
  `helmet_degrade_interval = 80`) a point was removed every 6400 ticks — about
  5.3 minutes of direct sunlight. The interval now accumulates the elapsed
  ticks, so `80` really means 4 seconds. Second, the point-based wear path
  round-tripped through a percentage and lost a point to floating-point
  truncation for losses above 1 (and for some max-durability values), so
  `decreaseItemIntegrity` now writes the exact number of vanilla damage points.
- **`sunburn.helmet_integrity_loss` is renamed to
  `sunburn.helmet_durability_loss`** — the custom integrity system it referred
  to was removed long ago and the value is a plain vanilla durability cost.
  Existing configs keep working: the old key is still read as a fallback.

## [1.11.0-alpha.2] - 2026-11-20

### Fixed
- **The scheduled restart no longer jumps from "1 second" to a 60-second
  countdown.** The trigger used to start a separate `countdown_seconds`
  countdown (60s by default) right after the announcements reached zero. That
  key is replaced by `[scheduled_restart] delay` — a time value with the same
  `s`/`m`/`h`/`d` units, default `"0s"`: the action is performed at the
  scheduled moment, because `warning_times` and the per-second report already
  counted down to it. A positive value (`"60s"`, `"5m"`) starts the usual
  BossBar/ActionBar countdown before the action, matching `/ui power off`.
  Configs without `delay` fall back to the legacy `countdown_seconds`.

## [1.11.0-alpha.1] - 2026-11-19

### Added
- **Scheduled-restart announcements are time-based and mirrored to the
  console.** `[scheduled_restart]` now uses `warning_times` — time values with
  the same `s`/`m`/`h`/`d` units as `timer` — instead of the integer
  `warning_minutes`: `["1h", "30m", "15m", "5m", "1m", "45s", "30s", "15s"]` by
  default. A new `second_report_from` (default `"10s"`, `0`/`off` disables)
  starts a per-second report when that much time is left. Both use the single
  `power.scheduled_announce` template with `%action%`, `%time%` and `%unit%`;
  the unit words are `power.unit_seconds|minutes|hours|days` (default
  `seconds`, `minutes`, `hours`, `days`; Russian equivalents in the RU section).
  Every announcement is now written to the console as well as to chat, with
  the `[UI]` prefix and the same MiniMessage colors (`Broadcast.sendWithConsole`).
  The scheduled countdown, its last seconds, the direct console restart and
  the cancellation lines use the same path. `warning_minutes` is still honoured
  when `warning_times` is empty.

### Changed
- **`/ui autorestart` is always registered, but answers with error `018` while
  the module is disabled.** With `scheduled_restart.enabled = false` every
  subcommand except `on` (which enables the module) reports "this command
  belongs to a module that is disabled on this server" instead of its usual
  output.

## [1.10.0-alpha.4] - 2026-11-19

### Fixed
- **`/ui autorestart` is registered again.** The subcommand class lives in
  UI-Other, but the auto-discovery pass scanned UI-Core's JAR (and loaded the
  classes through UI-Core's class loader), so it found nothing and the command
  silently never existed — even with `[scheduled_restart] enabled = true`.
  `CommandScanner` now scans UI-Other's own plugin file with UI-Other's class
  loader (`ClassScanner.findAnnotatedClasses` gained an explicit-loader
  overload), and `AutorestartSubcommand` is additionally registered explicitly
  in `PluginReloadCommand.init()` next to the other subcommands, so a missing
  JAR scan can no longer drop it.

## [1.10.0-alpha.2] - 2026-11-17

### Fixed
- **Spectators in the tab list are now permission- and distance-based.**
  `tab.hide_spectators` used to remove the player-info entry for everyone, so a
  spectator was invisible in the tab. It now keeps the entry but sends it as
  `SURVIVAL`, which drops the client's italic spectator style, and only to
  viewers that may see it: the new `ui.tab.see_spectators` permission (OP by
  default) plus the new `tab.spectator_view_radius` setting (blocks, default
  `128`, `0` = no distance limit). Everyone else does not get the spectator
  entry at all, so ordinary players still cannot tell who is spectating. The
  spectator's own client is left untouched, so spectator camera/no-clip still
  work, and vanish keeps owning its own tab removal.

## [1.10.0-alpha.1] - 2026-11-17

### Added
- **Private messages are no longer written to the server console**
  (`chat.hide_private_messages` in `configs/UI-Chat.toml`, on by default).
  The Log4J filter drops the `issued server command` lines of `/msg`, `/tell`,
  `/w`, `/whisper`, `/m`, `/t`, `/pm`, `/dm`, `/reply`, `/r`, their
  `minecraft:` forms and `/ui chatchnl private <player>`. Ordinary chat lines
  that merely mention those commands stay visible.
- `[invsee] enabled` in `configs/UI-Essentials.toml` (on by default) to match
  the existing `[endersee]` switch; both commands now honour their setting.

### Changed
- **`/ui rtp`, `/ui near`, `/ui invsee` and `/ui endersee` are enabled by
  default** in `configs/UI-Essentials.toml`; their permissions
  (`ui.command.rtp`, `ui.command.near`, `ui.command.invsee`,
  `ui.command.endersee` and the RTP helper nodes) now default to OP, so
  ordinary players still cannot use them without a permissions plugin.

## [1.9.0-alpha.2] - 2026-11-17

### Changed
- **`UI-Other.toml` split by context.** Settings and messages that belonged to
  other addons moved into their `configs/UI-<Addon>.toml` files:
  - UI-Items: `features.antimatter`, `features.entitylocator`,
    `features.exp_bottle_upgrade`.
  - UI-Player: `features.attributes`, `features.beacon`, `features.blockdmg`,
    `features.boostedcobweb`, `features.deathbell`, `features.glassbreak`,
    `features.shieldslowness`, `features.terracotaspeed`, `sunburn`, `suicide`
    (+ `messages.suicide`, RU/EN).
  - UI-World: `features.block_collapse` (+ `scan`), `features.dragonegg`,
    `features.enderchest` (+ `quick_close`), `features.magnet` (+ sub-sections),
    `features.unbreakable_breaker`, `structure_integrity`.
  - UI-Essentials: `features.modeprotect`, `brand_spoof`, `power`
    (+ sub-sections), `scheduled_restart`, `messages.power` (RU/EN) and
    `messages.features.modeprotect` (RU/EN, moved out of UI-Core).
  - UI-Display: `motd` (+ sub-sections).
- `AddonCatalog` now routes config keys by longest path prefix, so the
  `features` umbrella can be split across addon files while every existing
  `Main.getConfig()` call site keeps working unchanged.
- Existing installations are migrated automatically on startup/reload: the
  values are copied into the new file (user customisation preserved) and the
  stale copies are removed, so no duplicate block survives.
- Removed leftover comments for deleted features from the UI-Player and
  UI-Display templates.

## [1.9.0-alpha.1] - 2026-11-17

### Added
- **Nether portal breaking** (`[nether_portal]` in `configs/UI-World.toml`,
  off by default). A periodic task scans the allowed worlds and breaks the
  `minecraft:nether_portal` block under a matching entity with
  `Block#breakNaturally()`; vanilla collapses the portal and the obsidian frame
  stays. Config: `target = "players" | "entities"` (players by default),
  `check_interval_ticks` (20), `world_mode = "all" | "whitelist" | "blacklist"`
  (all, list ignored), `worlds` (dimension IDs), and the two portal-delay
  gamerules (`set_default_delay_gamerule` / `set_creative_delay_gamerule`, both
  on, re-applied every `gamerule_interval_ticks`, default 200). Both delays are
  forced to 80 ticks in every allowed world, so vanilla cannot teleport the
  entity before the scan. Unknown dimensions are warned about once at
  startup/reload and ignored afterwards.
- **`/ui netherportal on|off|mode player|entity|status`.** `on|off` and `mode`
  write their value back to the TOML; `status` is read-only. New permissions
  `ui.command.netherportal.toggle` and `.mode` (OP by default) and
  `.status` (everyone).
- Bilingual `nether_portal.*` messages (RU/EN), all replies keep the plugin
  prefix.
- `/ui help` now understands commands whose access is split across several
  permission nodes, so `autorestart` and `netherportal` show their real nodes
  instead of a false `(no permission)`.

### Fixed
- `/ui autorestart` now reports the shared error codes: `001` for missing or
  unknown subcommands and `018` when the manager is unavailable.

## [1.8.6-alpha.4] - 2026-11-17

### Added
- **`/ui autorestart on|off|status|skip|undoskip|reset`.** In-game control of
  the automatic restart schedule, registered through the existing Paper
  Brigadier `/ui` root (with tab-completion):
  - `on|off` toggles the feature and writes `scheduled_restart.enabled` back to
    `UI-Other.toml`; `off` also cancels an active planned countdown;
  - `status` shows the time until the next run (plugin prefix, read-only,
    available to everyone);
  - `skip` flags the next run to be skipped — the flag is persisted in the DB,
    warnings still fire, and at the deadline the server broadcasts that the run
    was cancelled and advances the schedule;
  - `undoskip` clears the pending skip;
  - `reset` restarts the timer from now (a full configured interval in timer
    mode), clears the skip and cancels an active planned countdown.
- New permissions: `ui.command.autorestart.toggle|skip|undoskip|reset` (OP by
  default) and `ui.command.autorestart.status` (everyone by default).
- Bilingual `power.autorestart_*` messages (EN default, RU when
  `messages.lang = "ru"`), all replies carry the plugin prefix.

## [1.8.6-alpha.3] - 2026-11-17

### Added
- **Scheduled power actions: clock and timer modes.** `[scheduled_restart]` now
  has `mode = "times"` (daily `times` + IANA `timezone`) and
  `mode = "timer"` with an interval such as `timer = "48h"` (`s`, `m`, `h`,
  `d`). Timer deadlines are persisted in `ui_state`, so restarting the server
  early does not reset the countdown; a downtime that passes the deadline fires
  the action right after boot.
- **Action selection:** `action = "restart"` (default) or `action = "shutdown"`.
- **Player-count gate:** `player_limit_enabled` (default off),
  `player_limit_comparison` (`above`, `below`, `equal`) and
  `player_limit_value` (default `1`). Checked at the scheduled moment; when it
  fails the action is skipped and the schedule resets (timer: now + interval).
- New bilingual messages `power.scheduled_skipped_limit` and `%action%`
  placeholders in the existing scheduled-action messages. All broadcasts keep
  the plugin prefix.

## [1.8.6-alpha.2] - 2026-11-17

### Added
- **Scheduled server restart** (`[scheduled_restart]` in `configs/UI-Other.toml`).
  `times = ["04:00"]` restarts the server automatically every day at the given
  local times (optional IANA `timezone`). Configurable `warning_minutes`
  (default `[30, 15, 10, 5, 1]`) broadcast chat reminders, and
  `countdown_seconds` (default `60`) drives the normal power countdown
  (BossBar/ActionBar/chat/beeps) before `Bukkit.getServer().restart()` runs.
  `skip_if_empty` skips a slot when nobody is online.
- `/ui power schedule` (alias `/ui power next`, permission
  `ui.command.power.schedule`) shows the next planned restart and the time left.
  `/ui power undo` now also cancels an active scheduled countdown.

### Notes
- The executed slot is persisted in the `ui_state` table, so a restart that
  completes within the same minute is never replayed; a server that boots after
  the slot waits for the next one. A slot missed by more than two minutes
  (freeze/GC) is skipped with a console warning.

## [1.8.6-alpha.1] - 2026-11-15

The family is spelled correctly now: every `UltimateImprovments` identifier in
the code, the documentation and the runtime is `UltimateImprovements`.

### Changed
- **Java package `com.ultimateimprovments` → `com.ultimateimprovements`.**
  Every module (21 plugins, ~680 source files) moved to the new package, and
  the Gradle `group` plus the root project name follow it. The rename is
  mechanical — class names, imports and the plugin id/`ui:` namespaces are
  untouched — so configs, permissions (`ui.*`) and item/PDC keys keep working.
- **Shared data folder `plugins/UltimateImprovments` → `plugins/UltimateImprovements`.**
  The DB, `configs/`, `logs/` and the loose files only change their parent
  directory, so it is a plain rename. `UltimateDirs.migrateLegacyFolderName()`
  performs it once on the first start: the old folder is renamed, or, if the
  new one already exists empty, merged into it. When both hold data the legacy
  folder is left untouched and a warning asks for a manual move — nothing is
  ever overwritten. `UltimateDirs.LEGACY_DIR_NAME` keeps the old spelling for
  this migration only.
- **PlaceholderAPI identifier `%ultimateimprovments_...%` → `%ultimateimprovements_...%`.**
  The expansion name (`UIPlaceholderExpansion#getIdentifier`), the Vault
  economy name (`UltimateImprovements Economy`) and every user-facing string —
  command output, kick screens, prefixes, item names and the bilingual config
  defaults in `configs/UI-*.toml` — use the corrected spelling.
- **Repository, docs and links.** README, GUIDE, CONTRIBUTING, the plan
  documents, `package.json` and the `[README]`/release URLs point at
  `0softwaredevelopment0/UltimateImprovements`; the release archive and the
  JAR prefix stay `UI-*`.

### Notes
- Existing servers keep their data thanks to the folder migration, but two
  things are manual: placeholders written into *other* plugins' configs
  (`%ultimateimprovments_x%`) and the old messages already stored in
  `plugins/UltimateImprovements/configs/*.toml` (values are user-owned, so the
  repair pass never rewrites them).
- The changelog, the plan documents and the past release links were rewritten
  as well; the old spelling now survives only in `UltimateDirs.LEGACY_DIR_NAME`
  (the migration above) and in this entry, which has to name it.

## [1.8.5-release.1] — since 1.8.5-beta.22 (2026-11-15)

> **Release channel** — the first stable release of the 1.8.5 line: everything
> published after the `1.8.5-beta.21` release, from the external authentication
> audit up to the final reactor and configuration work. Every per-beta entry
> below is part of this release.

Highlights of the line:

- **Authentication is hardened end to end** (beta.22, beta.23): 2FA cannot be
  skipped by reconnecting, the login gate fails closed, wrong-password attempts
  and exponential lockouts are persisted, parallel dialog submits are
  serialised, and the pre-login freeze covers chat, entities and inventory.
- **The OP subsystem agrees with `ops.json`** (beta.25-beta.28): `/ui op` and
  `/ui deop` accept offline players, `deop all` revokes real OPs, list/flag
  drift is repaired instead of blocking the command, and every message of the
  group is configurable in both languages.
- **Items**: air-fired vanilla Fire Charge (beta.29-beta.32), air-only Remote
  Detonator (beta.33, beta.34), Portable Workbench (beta.36-beta.39),
  exact-amount experience bottles (beta.37), and the Structure Indicator turned
  into a real structure tool (beta.35, beta.51).
- **Photon Cannon** physics and balance (beta.40-beta.44): hardness-based block
  piercing, no speed loss per ricochet, entity probes, claim-aware blocks and a
  much higher DPS.
- **Datapack, advancements and enchantments are configured, not compiled in**
  (beta.45-beta.49): `UI-Advancements.toml` (43 achievements),
  `UI-Enchantments.toml` (18 enchantments), independently gated pack parts, and
  a single deterministic datapack zip with a hash cache.
- **Reactor safety and presentation** (beta.52-beta.55): scooping the CER lava
  core no longer detonates the reactor, both reactors run 20-second countdowns
  with staged T-20/15/10/5 alerts, and the core check interval is configurable
  in real ticks.
- **Console and validation texts** (beta.48, beta.50): repeating startup scan
  lines are behind `[debug] startup_scans`, and config validation output is a
  bilingual config section.

## [1.8.5-beta.55] - 2026-11-15

### Changed
- **Both reactor countdowns are 20 seconds now.** CER
  `nuclear_reactor.meltdown_seconds` and DFC
  `reactor.shield_failure_countdown` default to `20` (existing configs
  still carrying the old `10` default are migrated once by
  `AddonConfigManager`). The DFC's meltdown particle ramp and rising ambient
  pitch were hardcoded to a 10-second window (`meltdownTimer / 200`); they now
  scale with the configured countdown, so the whole finale stretches correctly.
- **CER countdown presentation.** Once per second the core plays
  `BLOCK_FIRE_AMBIENT` (crackling fire) to players within 10 blocks; the pitch
  starts at the normal `1.0` and falls toward zero as the countdown expires.
- **Countdown alerts at T-20 / T-15 / T-10 / T-5** for both reactors, in their
  existing styles (`[UI][CER]` and `[UI][DFC]` prefixes):
  - CER: initial `meltdown_detected` at T-20, then the new
    `structures.nuclear_reactor.meltdown_countdown` at 15/10/5;
  - DFC: initial `shield_failure` now carries `%sec%` (T-20), then the new
    `structures.reactor.shield_countdown` at 15/10/5.
  New keys are added to both language sections of `UI-Other.toml` and are
  filled into existing configs by the standard repair pass. The stale
  `meltdown_fail_total` "T-10s" text was replaced with "imminent".

## [1.8.5-beta.54] - 2026-11-15

### Changed
- **The CER meltdown core check is configured in real ticks:
  `nuclear_reactor.meltdown_core_check_ticks` (default `20` = once per
  second), replacing `meltdown_core_check_seconds`.** The check now runs in its
  own small task (`NuclearMeltdownCoreTask`) scheduled with that exact period,
  so values such as `10` or `30` are honored precisely instead of being
  rounded to the 1-second countdown cadence. The countdown itself is unchanged,
  and its final second is still checked so a removed core can never explode.
  Validated in `ConfigRules` (`1..72000`) and documented in `UI-MBS.toml` /
  `GUIDE.md`.

## [1.8.5-beta.53] - 2026-11-15

### Changed
- **New `nuclear_reactor.meltdown_core_check_seconds` (default `1`).** The
  CER task already runs once per second, not per tick, but the meltdown core
  read can now be spread over several seconds to lower the per-second cost
  further. The countdown itself keeps ticking every second; only the center
  block lookup is gated. The last countdown second is always checked, so a
  removed core can never be missed on a skipped pass. Validated in
  `ConfigRules` and documented in `UI-MBS.toml` / `GUIDE.md`.

## [1.8.5-beta.52] - 2026-11-15

### Fixed
- **CER: removing the lava core no longer detonates the reactor.** During the
  10-second countdown the meltdown branch only ran the clock, so a core that
  stopped being lava without a player block event (scooped with a bucket,
  broken, changed by another plugin) still exploded when the timer expired.
  The tick now checks the center every second: reinforced deepslate restored in
  time prevents the detonation as before, while air / any other block seals the
  blast and dismantles the reactor — the same outcome as placing a wrong block
  into the core. Breaking the center block during the countdown follows the
  same rule instead of detonating.
- **SHIFT+RMB readouts only claim the click when the clicking hand is empty or
  holds the Multimeter.** The CER readout, the DFC data-panel sign and the coal
  generator readout cancelled every SHIFT+RMB on their blocks and answered "a
  multimeter is required" regardless of the held item, so a lever or any other
  block could not be placed on top of them (and the generic empty-off-hand
  event could not be told apart from the real click). `MultimeterApi` now
  resolves the click from the item of the hand that performed it: a multimeter
  gives the readout, an empty hand gets the hint, and any other item leaves the
  event untouched so vanilla placement/interaction still runs.

## [1.8.5-beta.51] - 2026-11-15

### Changed
- **The Structure Indicator is a real tool now, not a half-finished
  ender-chest gadget.** It works exactly like the Multimeter (SHIFT+RMB, chat
  readout, shared per-click state, standard "can't measure" error) but has its
  own measurement list — structures:
  - **ender chest** — the existing stress / degradation / integrity report;
  - **DFC reactor** — core and case integrity, core/case temperatures, meltdown
    countdown, damaged/breached state;
  - **compact nuclear reactor (CER)** — status, structure damage, temperature,
    cooling, detonation countdown;
  - **coal generator** — assembly state, redstone gate, structure id;
  - **battery multiblock** — block count, shared capacity, mode;
  - **particle accelerator** — component (engine / sensor / ring / injector),
    engine buffer and readiness, sensor last speed;
  - **magnet** — cluster size, power tier, radius, centre;
  - **lightning rod** — structure state and centre;
  - **light structure** — lamps, junctions, lit state, consumption;
  - **chunk loader** — the kept-loaded chunk;
  - any other structure-registry row — type, id and block count.
  Blocks that are not structures answer with
  `<plugin prefix> [STRUCT] Can't measure the structure of this block.` The
  tag word and the body are configurable in the new
  `[messages.structures.structure_indicator]` / `messages_en` sections of
  `UI-Other.toml`, and `StructureIndicatorMessagesTest` guards both languages.
- **The item is no longer a block.** The calibrated sculk sensor is replaced by
  a **recovery compass**, so the indicator cannot be placed. The PDC tag stays
  `is_structure_integrity_indicator:1b`, so already crafted items keep working.
- **Its craft is in the Multimeter's cost class but its own shape** —
  `DID / IRI / DID` (4 diamonds, 4 iron ingots, a recovery compass). The recipe
  moved from UI-Other into UI-Items together with the other tool recipes, and
  the admin-menu entry now comes from the same factory instead of a hand-built
  copy.
- **The structure readouts now route the tool correctly.** The generator furnace,
  CER block and DFC data-panel sign readouts leave the click to the Structure
  Indicator when it is in hand instead of cancelling it with "a multimeter is
  required"; the Multimeter still answers for energy. The ender-chest report is
  handled at `LOWEST` because `EnderChestManager` cancels the interaction at
  `NORMAL` for its custom GUI.

## [1.8.5-beta.50] - 2026-11-15

### Changed
- **The structure/energy scan lines are silent by default.** `[Generator]
  Auto-detected N generators ...`, `[ParticleAccelerator] Scanned existing
  accelerators — N engine buffer(s) in cache.` and `[StructureChunkTracker]
  Loaded N structure chunks.` repeated after startup (the +5 s / +30 s / +120 s
  delayed rebuild passes) and on every world load, spamming the console with
  the same numbers.
- **New `[debug]` section in `UI-Core.toml`** with `startup_scans` (default
  `false`). Turning it on prints those three lines as `[debug]` messages;
  `ConsoleLogger.debug(...)` is the shared gate, so other diagnostics can join
  it later. The switch is re-read on `/ui reload`.

## [1.8.5-beta.49] - 2026-11-15

### Changed
- **The bundled datapack is a single zip now, not a 243-file folder.**
  `plugins/UltimateImprovements/datapack/` holds `UI-Datapack-<lang>.zip` (Paper
  discovers a zip exactly like a folder via `FilePackResources`) instead of
  `UI-Datapack-<lang>/` with the whole tree. The archive is assembled **in memory**
  from the addon JAR — part toggles (`datapack.modules.*`) and per-achievement
  switches (`UI-Advancements.toml`) are still applied, including the
  advancement-parent rewrite — and then written atomically.
- **`datapack/hash.txt` caches the build.** It stores
  `<sha256>  <zip name>`; the archive is built deterministically (entries sorted by
  name, fixed 2000-01-01 entry timestamp, fixed deflate level), so an unchanged
  pack produces the same bytes and is not rewritten at all. A missing hash file, a
  different hash, a damaged/edited zip or a switched language rebuilds it and
  rewrites both files.
- **Old extracted folders are removed automatically** on the first start after the
  update, together with the other language variant and any `.tmp` leftovers — two
  copies of the same pack id can never be discovered at once.
- `datapack.position` no longer influences the archive: it only affects the
  discovery call, so moving the pack in the stack does not rebuild it.

### Fixed
- **`DatapackInstaller` matched the pack by a fallback only.** Paper registers
  plugin packs as `UI-Datapack/UI-Datapack-<lang>`, while the exact-name lookup
  used `UI-Datapack-<lang>`; the `contains` fallback hid it. Both the bare id and
  the namespaced form are accepted now.

## [1.8.5-beta.48] - 2026-11-15

### Changed
- **Config validation console texts are configurable in both languages.**
  Every message emitted by `ConfigValidator` — the per-rule
  `[ConfigValidator] ⚠ [ERROR]/[WARN]` lines, the type/range/regex/list
  diagnostics, the summary banner and the "all values passed" line — moved out
  of the code into `[messages.config_validation]` (RU) and
  `[messages_en.config_validation]` (EN) in `UI-Core.toml`. The active section
  follows `messages.lang`, with a fallback to the other language. The legacy
  monolithic-config notice uses the same mechanism.
  Placeholders: `%key%`, `%message%`, `%type%`, `%value%`, `%min%`, `%max%`,
  `%description%`, `%length%`, `%regex%`, `%index%`, `%chars%`, `%error%`,
  `%errors%`, `%warnings%`, `%dir%`.

## [1.8.5-beta.47] - 2026-11-15

### Added
- **`configs/UI-Enchantments.toml` — the custom enchantments get their own config.**
  Master switch (`enchantments.enabled`), one `enabled` flag per enchantment (all
  18), and per-enchantment values that used to be constants in
  `EnchantmentDefinition`: `name_en` / `name_ru` (display names, so a restart can
  translate the registry tooltip), `max_level`, `anvil_cost`, `active_slots`
  (`MAINHAND`/`ARMOR`/`ANY`/...).
- **`[enchantments.defaults]`** carries the values shared by all of them: `weight`
  and the enchanting-table cost curve (`min_cost_base`, `min_cost_per_level`,
  `max_cost_base`, `max_cost_per_level`).
- Config validation for the whole section (master, defaults, 18 × 6 keys), so a
  typo — including an unknown `active_slots` name — is reported instead of being
  silently ignored.

### Changed
- **Enchantments are no longer a datapack part.** `datapack.modules.enchantments`
  and `datapack.disabled_enchantments` are gone; the pack always copies the
  enchantment item tags (`ui/tags/item/`, `minecraft/tags/enchantment/`) because
  the registry needs them. Both legacy keys are still honoured as a fallback for
  installs that have not migrated yet.
- **`enchant.custom_enchantments` removed from `UI-Enchant.toml`.** The list only
  fed tab-complete and had already drifted from the registry (15 entries instead
  of 18 — the three curses were missing). Tab-complete and `/ui enchant` now read
  the real list from `EnchantmentDefinition` through `Enchantments.IDS`, showing
  only the enabled ids.
- `datapack.enabled=false` no longer switches custom enchantments off — they are
  registry entries, not pack content. `enchantments.enabled` is their switch. A
  warning is logged when the pack is off while tag-based enchantments are on.

### Runtime
- New `com.ultimateimprovements.enchant.Enchantments` (ui-core): master/per-id
  checks, per-enchantment typed getters and the `active_slots` parser used by the
  bootstrap; the module gate now prunes the effect engine of a disabled
  enchantment from the same source.

## [1.8.5-beta.46] - 2026-11-15

### Added
- **`configs/UI-Advancements.toml` — the achievement system gets its own config.**
  43 custom achievements, each with its own `enabled` switch plus the tunables
  that were compile-time constants: `kaboom.required_damage` (1000 HP),
  `woodcutter_at_full_throttle.goal`/`duration_seconds` (7200 / 1 h),
  `let_me_teleport.goal`/`duration_seconds` (60 / 1 min),
  `out_of_memory.threshold_percent` (95), `server_not_responding.freeze_seconds`
  (10). `advancements.enabled` is the master switch.
- **`datapack.position`** — `top` (default) or `bottom`, i.e. whether the bundled
  pack wins or loses conflicts against the world's own datapacks.

### Changed
- **Achievements are no longer a datapack part.** `datapack.modules.advancements`
  is gone: the pack always copies `ui/advancement/` and the new per-achievement
  filter decides what stays. The legacy key is still honoured as a fallback for
  `advancements.enabled` so existing installs keep their intent.
- **A disabled achievement disappears from the tree instead of leaving a hole.**
  The extraction drops its JSON and re-attaches every descendant to the nearest
  enabled ancestor by rewriting the `parent` field, so children never fail to
  load. The module that implements a disabled achievement's trigger is not
  registered either.
- **Challenge messages show the configured numbers** instead of the hardcoded
  `60` / `7200` / `1 minute` / `1 hour`.

### Fixed
- The achievement module list still named `BeyondSpace` and `ServerOverload`,
  modules that no longer exist — they were silently dead entries.

### Notes
- Advancements are **not** a Minecraft registry: Paper exposes no
  `RegistryEvents.ADVANCEMENT` (verified against `paper-api-26.3.build.249`), so
  there is no runtime registration API to migrate to. They stay datapack JSON and
  are filtered at bootstrap, which is why every achievement toggle needs a restart.
- Config validation covers the whole new section (43 booleans plus the ranges of
  every tunable), so a typo is reported at startup.

## [1.8.5-beta.45] - 2026-11-15

### Fixed
- **Structures and the airdrop loot table ignored the datapack toggles.**
  `ui/structure/*` and `ui/loot_table/*` matched no part prefix, and files that
  match no prefix are always extracted — so `worldgen: false` and
  `loot_tables: false` still shipped the airdrop chest, the enchanted room, the
  end village and their loot. They now belong to the new `structures` part.
- **Vanilla tag overrides were ungated too.** `minecraft/tags/item/*` and
  `minecraft/tags/mineable/*` had the same hole and now have the `vanilla_tags`
  part.
- **`datapack.enabled: false` still registered 12 custom enchantments.** Their
  modules were gated off, so the enchanting table handed out entries with no
  effect behind them. The registry is now skipped entirely when the master
  toggle is off.
- **The pack was looked up by substring.** `DatapackInstaller` accepted any pack
  whose name contained `UI-Datapack`; it now matches the registered id first and
  keeps the substring search only as a fallback.

### Added
- **`datapack.disabled_enchantments`** — a list of custom enchantment ids to
  leave out (`["flight", "veinminer"]`). An entry removes both the registry
  entry and the plugin module implementing it, so an unwanted charm costs
  nothing at runtime. Unknown ids are reported with the list of valid ones.
- **`datapack.modules.structures` and `datapack.modules.vanilla_tags`** — the
  two parts above can now be switched independently of `worldgen`,
  `loot_tables` and `enchantments`.
- **Config validation for `datapack.*`** — booleans, the `lang` enum
  (`en`/`ru`/`auto`) and the disabled-enchantment list are checked at startup
  instead of a typo silently falling back to the default.

### Changed
- **One part registry instead of three copies.** `DatapackParts` is now the
  single table of parts and path prefixes, shared by the bootstrapper (copies
  the subset out of the JAR) and `DatapackModules` (gates the code modules).
  A new part is a one-line change and the two sides cannot drift apart.
- **Readable comments in `UI-Datapack.toml`.** `worldgen` was documented as
  "World name." and `dimension_limits` as "Limit."; every part now says what it
  covers and whether a restart is needed.

## [1.8.5-beta.44] - 2026-11-14

### Fixed
- **The bolt bounces off water and lava as if it were a wall.** Anything that
  was not `isAir()` counted as solid, and water has hardness 100. New
  `PlasmaPhysics.isPassable` treats air and fluids alike for the raycast,
  escape and ricochet placement.
- **Block piercing ignored claims.** `block.breakNaturally()` never asked
  `CoreHooks.isBlockProtected`, so a shot dug through a protected region.
  Protected blocks now ricochet the bolt.
- **Grazing hits could park or kill the bolt.** When `Block.getFace` returned
  `null` (diagonal neighbour) the face was guessed from the dominant axis; the
  ricochet position could land inside the next block, so `escapeToAir` shoved
  the bolt up to two blocks forward or it silently fizzled. Positions are now
  validated and recovered along the face normal, and every substep escapes an
  embedded start before casting.
- **Entity ricochets bypassed the bounce budget and accelerated without
  limit.** They now share `MAX_BOUNCES` (colour darkens accordingly), and the
  ×1.1 boost is capped at `MAX_SPEED_CAP = 2.4` so a mob pile cannot drive the
  bolt into `MAX_SAFE_SPEED` and the explosion path.
- **Fast bolts flew through entities.** The hit box was only checked at the end
  of the whole step; the segment is now sampled every 0.75 blocks (up to
  `MAX_ENTITY_PROBES`). The bolt also continues from the real contact point
  instead of snapping back to the tick start.
- **The shooter could hit themselves with their own ricochet** after the 2 s
  immunity. The owner is now never damaged by their bolt.

### Changed
- **Photon Cannon damage 6 → 8 HP (4 hearts) and cooldown 80 → 60 ticks.**
  At 6 HP / 4 s the DPS was 1.5 (bow ~20), so the cannon read as weak next to
  the Shoker (6 HP + Slowness 255 on the same cooldown).
- **The trail is drawn along the travelled segment** (one dust every 0.6
  blocks, max 12) instead of a single particle per tick, which left ~1.2-block
  gaps at 24 blocks/s and was invisible once the colour went nearly black.

## [1.8.5-beta.43] - 2026-11-14

### Changed
- **Piercing a block now costs half of that block's hardness instead of a flat
  0.25.** The bolt breaks any block it has enough speed for (`speed >=
  hardness`) and pays `hardness * 0.5` (`PENETRATION_COST_FACTOR`); a bolt that
  is too slow bounces off. Dirt, sand and gravel (hardness 0.4–0.6) therefore
  give way for ~0.2–0.3 speed each, while stone (1.5) still needs an
  entity-boosted bolt to break. Speed is floored at `MIN_SPEED` (0.35).
- The old `MAX_PENETRABLE_HARDNESS` whitelist and `RICOCHET_SPEED_RETENTION`
  (already 1.0) are gone; entity piercing has its own `ENTITY_PENETRATION_COST`
  (0.25).

## [1.8.5-beta.42] - 2026-11-14

### Changed
- **A block ricochet no longer costs the Photon Cannon bolt any speed.**
  `RICOCHET_SPEED_RETENTION` was 0.88, so the bolt slowed down with every
  bounce (`1.2 → 0.49` over seven bounces, floored at `MIN_SPEED = 0.35`) and
  a short step per tick made it look sluggish. It is now 1.0: only pierced
  blocks (plants, hardness ≤ 0.3) spend energy, and the bolt's lifetime is
  limited by `MAX_BOUNCES` instead. Entity ricochets still add the ×1.1 bonus.

## [1.8.5-beta.41] - 2026-11-14

### Changed
- **The Photon Cannon trail fades from blue to black as the bolt runs out of
  charge.** Dust colour and size interpolate from the familiar electric blue
  (`0, 220, 255`, size 2.0) to near-black (`6, 4, 16`, size 1.0), and the
  spark count drops to one. Charge is `min(remaining lifetime, remaining
  bounces)`, so the colour also dims after every ricochet instead of staying
  bright until the bolt suddenly fizzles.

## [1.8.5-beta.40] - 2026-11-14

### Fixed
- **The Photon Cannon bolt no longer freezes on a block.** A ricochet used to
  teleport it into the neighbouring air-cell centre (up to 4 blocks back) and
  `ensureMovingAwayFromWall` could re-reflect a direction that was already
  leaving the wall, sending the bolt straight back into it — the bolt then
  alternated against the same face and looked stuck. The ricochet now places
  the bolt just outside the hit face (2 cm), the outward component is topped
  up instead of flipped, and one tick may resolve up to 8 blocks along the
  flight path, so a fast bolt never hovers in front of a wall.
- **Photon Cannon damage is no longer tied to the leftover speed.** It deals a
  flat 6 HP (3 hearts) per hit instead of `0.5` HP at spawn and less after
  every bounce; the bolt also pierces plants (hardness ≤ 0.3) instead of
  stopping on them.

### Changed
- Photon Cannon starts at 1.2 blocks/tick (was 0.5), keeps 88% of its speed per
  ricochet and fizzles after 8 bounces instead of orbiting inside a cave for a
  full minute. All tuning values live in `PlasmaConstants`.

## [1.8.5-beta.39] - 2026-11-14

### Changed
- **Portable Workbench texts are fully localised** through the standard message
  routing (`MessagesManager`, RU + EN sections, English by default when
  `messages.lang` is not `ru`). Name and lore use the same fallback chain as
  every other addon message instead of reading the config directly.
- **Durability-style charge readout:** lore and actionbar now include
  `%percent%` (`Charges: 63/64 (98%)`). Below `portable_workbench.low_warning_percent`
  (default 10%) the actionbar switches from `opened` to the `low` warning.

## [1.8.5-beta.38] - 2026-11-14

### Changed
- **Portable Workbench: 64 charges instead of 128, and it breaks when the last
  one is spent.** A crafting-table item has no durability component, so the
  break is simulated in code: the stack is removed, the break sound plays and a
  particle burst (the item itself) appears; an actionbar message reports it.
  Legacy items that already have 0 charges break on the first use and items
  above the new maximum are clamped to it.
- **Every Portable Workbench setting is configurable** in `UI-Items.toml`:
  `[portable_workbench]` (`enabled`, `max_charges`, `cooldown_ms`,
  `open_sound`, `break_sound`, `break_particle`, `break_particle_count`) and
  `[messages.portable_workbench]` / `[messages_en.portable_workbench]`
  (`name`, `lore` with `%charges%` / `%max%`, `opened`, `broken`). The item is
  reloaded by `/ui reload`.

## [1.8.5-beta.37] - 2026-11-14

### Changed
- **Experience bottles now share one model: the exact stored amount.** The
  `/ui expsplit` bottle is the canonical charged bottle — it keeps the precise
  number of experience points the player had (PDC `ui:exp_split_amount`).
  The vanilla random 3–11 XP roll is irrelevant to it.
- **Anvil merge for bank bottles:** two exp-split bottles in the anvil now
  produce one bottle holding the exact sum (`CoreHooks.ExpBottleUser` gained
  `storedXp` / `createBottle`). Mixed pairs (bank + multiplier) stay rejected,
  so banked experience can never be silently converted into a multiplier tier.
- The legacy multiplier bottles (`EXP_BOTTLE_MULTIPLIER`, xN) keep working
  exactly as before — no migration, no lost items.

## [1.8.5-beta.36] - 2026-11-14

### Added
- **Portable Workbench** — right-click opens a real crafting-table GUI and
  spends one of 128 charges, shown in the lore. Block placement is suppressed
  (the click is cancelled), an empty table refuses to open and cannot be
  recharged. The recipe (iron + leather + crafting table) is a custom recipe,
  so it can only be crafted in a Crafter block, like the other custom items.
  Name and lore are explicitly non-italic.

## [1.8.5-beta.35] - 2026-11-14

### Changed
- **Structure Indicator** (formerly *Structure Integrity Indicator*) now uses a
  calibrated sculk sensor instead of a spyglass and is renamed accordingly.
  The item is the single structure-inspection tool: the branch that read
  ender-chest integrity from the **Multimeter** was removed, so the Multimeter
  reports cables, batteries, generators, reactors and accelerator blocks only.
  The admin menu lists the new item.
- **Entity Locator** no longer writes to the chat. It is now a passive locator:
  a note whose pitch rises with proximity plus a short dust trail toward the
  nearest entity. The tick only runs for players actually holding the item and
  the default interval is 10 ticks.
- **Ore Finder** scans the chunk snapshot asynchronously; the report is sent on
  the main thread afterwards. The click used to read ~98 000 blocks in one tick.
- **Metal Detector** sweeps its 33×33×33 volume with a 3 000-blocks-per-tick
  budget and abandons the scan when the player walks away. The result is
  announced with a beep series that gets faster and higher the closer the
  nearest find is.
- **Mob Finder** also reports creature spawners found in the chunk and warns
  when the number of hostile mobs reaches `features.mobfinder.danger_threshold`
  (default 8).
- **Portable Radar** gained filters: Shift+RMB cycles all → hostile → players,
  and the found target glows for 5 seconds.
- **Health Meter** shows an extended card: armor, attack damage, knockback
  resistance, active effects and equipment.

### Removed
- The `Waypoint` module: it was an empty scheduler stub that did nothing.
  Its config section and rules were dropped.
- Unused `Keys.AUTH_GUI` and `Keys.CHUNK_LOADER` declarations (the chunk loader
  keeps its own hardcoded key).

## [1.8.5-beta.34] - 2026-11-12

### Changed
- **Detonator reset is now air-only.** Shift + RMB in the air clears the
  binding. Shift + RMB on a non-TNT block no longer resets it: the click is
  cancelled and the new `remote_detonator.shift_air_only` actionbar message is
  shown (RU: «Сбросить привязку можно только Shift+ПКМ по воздуху!», EN:
  "You have to click Shift+RMB to AIR to use detonator!").
- RMB on a block keeps the `air_only` actionbar hint, and Shift + RMB on TNT
  still binds/rebinds. Interactive non-ignitable blocks keep their vanilla
  behaviour.
- Rechecked the interaction-event handling for both the detonator and Fire
  Charge after the beta.32 air-click fix: both use `ignoreCancelled = false` and
  check only `useItemInHand() == DENY`, so `RIGHT_CLICK_AIR` is never dropped by
  the block-result quirk. Item lore and the `[remote_detonator]` config comment
  now describe the air-only reset.

## [1.8.5-beta.33] - 2026-11-12

### Changed
- **Remote Detonator now detonates only from an air click.** RMB on a block no
  longer triggers the charge; it cancels the vanilla flint-and-steel use and
  shows the new `remote_detonator.air_only` message in the **actionbar**
  (no plugin prefix). Russian default: «Взрывать детонатором можно только по
  воздуху (ПКМ)!»; English: "You have to click RMB to AIR to use detonator!".
- **Reset moved to Shift + RMB in the air.** A bound detonator clears its
  binding there; an unbound one reports `nothing_bound`. Shift + RMB on a
  non-TNT block also clears the binding (unchanged), Shift + RMB on TNT still
  binds/rebinds. Interactive non-ignitable blocks (chests, doors, buttons) keep
  their vanilla behaviour.
- **Air-click bug fixed for the detonator too.** It used
  `@EventHandler(ignoreCancelled = true)`, which Bukkit treats as always-cancelled
  for `RIGHT_CLICK_AIR` (see beta.32); it now uses `ignoreCancelled = false` and
  checks only `useItemInHand() == DENY`.
- The detonator works from either hand; durability break clears the hand that
  was actually used. Item lore defaults and the Russian/English `lore` config
  entries describe the new bind/detonate/reset scheme.

## [1.8.5-beta.32] - 2026-11-12

### Fixed
- **Fire Charge air shots were skipped because of the Bukkit air-click quirk.**
  For `Action.RIGHT_CLICK_AIR` there is no clicked block, so
  `PlayerInteractEvent` initialises `useInteractedBlock()` to `DENY`, and the
  legacy `isCancelled()` delegates to that value. With
  `@EventHandler(ignoreCancelled = true)` the event was therefore **always**
  filtered out for air clicks, and the later manual `useInteractedBlock()`
  check reproduced the same false positive (`cancelled=true` in the debug log).
  The listener now stays at `LOW` with `ignoreCancelled = false` and treats only
  `useItemInHand() == DENY` as a real cancellation.
- Debug output now prints `itemDenied` and `blockResult` separately so the air
  quirk is explicit.

## [1.8.5-beta.31] - 2026-11-12

### Fixed
- **Fire Charge air shots did not fire in some setups.** The handler now:
  - works with the charge in **either hand** (the previous main-hand-only check
    silently ignored an off-hand charge);
  - treats a `null` `PlayerInteractEvent#getHand()` as the main hand;
  - lets server operators through even when LuckPerms has not resolved the new
    node yet (`isOp() || hasPermission`);
  - registers at `LOW` with `ignoreCancelled = false` and logs the cancellation
    state instead of silently skipping an already-cancelled event.
- **Diagnostics:** `[fireball] debug = false` in `UI-Items.toml` logs every
  Fire Charge air click to the console with hand, item, cancellation, `enabled`,
  OP and permission state. The module also prints a startup line
  (`[FireCharge] Module enabled (...)`) so a stale/missing first-shot jar is
  immediately visible.
- **Config routing:** the `fireball` root is now routed to UI-Items in
  `AddonCatalog`, so config repair writes/reads `[fireball]` from
  `UI-Items.toml` instead of falling back to the core view. `FireCharge` is
  included in UI-Items' owned-module report.

## [1.8.5-beta.30] - 2026-11-12

### Changed
- **Fireball shots now require the `ui.fireball.use` permission** (registered in
  UI-Core, default `FALSE`, so it must be granted via LuckPerms). The check runs
  before the item/cooldown logic; players without the permission get the normal
  vanilla right-click-in-air behaviour instead of a shot. Noted in the
  `[fireball]` comments in `UI-Items.toml`.

## [1.8.5-beta.29] - 2026-11-12

### Added
- **Vanilla `minecraft:fire_charge` now shoots a fireball when used in the
  air.** Right-click in the air consumes one charge (creative mode is free) and
  spawns a `LargeFireball` from the player's eyes, flying straight along the
  view direction without gravity. Right-clicking a **block** keeps the vanilla
  fire-placement behaviour. New module `FireCharge` in UI-Items, settings under
  `[fireball]` in `UI-Items.toml`: `enabled`, `cooldown_ms` (default 1000),
  `speed` (1.5 blocks/tick), `explosion_power` (1..127, default 1),
  `incendiary`, `block_damage`, `self_damage` (default false) and
  `shoot_sound` (`ENTITY_GHAST_SHOOT`).
- The spawned fireball is tagged with the `ui-core:fireball` PDC key, so the
  `EntityExplodeEvent` / self-damage handlers only affect shots from this
  feature and never vanilla fireballs. Cooldowns are cleared on quit.

## [1.8.5-beta.28] - 2026-11-12

### Changed
- **Every `/ui op`, `/ui deop` and `/ui oplist` message is configurable and
  bilingual.** 80 keys now live in UI-Admin.toml under `[messages.op]` (Russian)
  and `[messages_en.op]` (English): usage lines, player/unknown/offline notices,
  the offline warning, every confirmation dialog row and button, all
  grant/revoke results, `deop all` tags and counters, and the whole `/ui oplist`
  layout text (title, totals, drift line, entry tags, hover texts, pager).
  Placeholders: `%player%`, `%count%`, `%players%`, `%action%`, `%command%`,
  `%page%`, `%pages%`, `%total%`, `%online%`, `%listed%`, `%op_only%`,
  `%offline%`.
- New helper `OpMessages` resolves `op.*` through `MessagesManager` with English
  fallbacks, so an older config that has not been regenerated still shows the
  previous texts. The new message group is routed to UI-Admin in `AddonCatalog`
  (`routeMsg("UI-Admin", ..., "op")`), so the keys are written to and repaired
  from UI-Admin.toml.
- Literal command syntax inside messages (`<player|all|confirm>`, `<page>`,
  `<player>`) is escaped for MiniMessage (`\<...\>`), so the usage lines no
  longer lose their placeholders when rendered.

## [1.8.5-beta.27] - 2026-11-12

### Changed
- **`/ui op <player>` and `/ui deop <player>` now work for offline players.**
  The name is resolved with `Bukkit.getPlayerExact` first and then
  `Bukkit.getOfflinePlayerIfCached` (no blocking profile lookup, so only names
  this server has seen are accepted). `OfflinePlayer#setOp` rewrites `ops.json`
  and the `op_list` entry is updated through `OpManager.grant/revoke`, exactly
  like the online path. A name the server has never seen is rejected with
  "is not online and is not known on this server".
- **Offline targets get a prefixed warning.** Before the confirmation dialog and
  in the result the command prints a `MessageUtil.PREFIX`-styled line: the change
  will be written to `ops.json` and the OP list, and the player receives no
  notification. The confirmation dialog marks the target `(offline)`.
- **Tab completion follows.** `/ui op` suggests OP-list names (repair
  candidates); `/ui deop` suggests every list entry and every real operator,
  online or offline.

## [1.8.5-beta.26] - 2026-11-12

### Changed
- **`/ui deop all` now revokes every real OP, not just the OP list.** Targets are
  the union of the `op_list` table and `Bukkit.getOperators()` (ops.json), so
  players who were granted OP outside `/ui op` — including **offline** players
  from `ops.json` — are deopped too. Stale list-only entries (listed, no real OP)
  are simply dropped. The confirmation dialog shows each target's source:
  `[OP]`, `[op-only]`, `[list-only]`, plus an offline marker and counts
  (in list / real OP outside list / offline). The result message separates real
  revocations from removed stale entries and reports failures.
- `OpManager.revoke(OfflinePlayer)` was added for the offline path
  (`OfflinePlayer#setOp(false)` rewrites `ops.json` without the player being
  online) and shares the list-removal logic with the online overload.

## [1.8.5-beta.25] - 2026-11-12

### Fixed
- **`/ui op` and `/ui deop` no longer deadlock on OP-state drift.** The OP list
  (`op_list` in SQLite) and the real Bukkit OP flag could disagree — a player
  stayed in the list after their OP was removed (or had OP without a list
  entry) — and then both commands refused with contradictory messages:
  "is already in the OP list" / "does not have OP status" / "No eligible players
  found". Now the commands treat every mismatched state as work: `/ui op`
  restores the flag for a list-only player (or records an existing OP in the
  list), and `/ui deop` drops a stale entry instead of failing. Messages report
  both states instead of one of them.
- **OP changes go through one place.** `OpManager` moved from UI-Admin to
  UI-Core and gained `grant(Player, by)` / `revoke(Player)` helpers that update
  the flag and the list together. The OP whitelist/blacklist gates (UI-Punish),
  `/ui opself` and the opt-in real grant of `/forceop` (UI-Other) now use them,
  so they no longer leave the list out of sync.
- **Join-time reconciliation.** A player who already has real OP but no list
  entry (vanilla `ops.json`, a third-party plugin, an older build) is added to
  the list on join, so `/ui deop` can find them later. The opposite state is
  deliberately not auto-regranted — it may be the intended result of the OP
  whitelist/blacklist gates — and is repaired explicitly by `/ui op`.
- **Database errors are no longer mistaken for "not in the list".**
  `OpManager.lookup` is tri-state (`null` = unreadable); the commands abort with
  "Could not read the OP list" instead of granting or refusing based on a broken
  query, and failed list writes are reported to the sender and the console.
- **`/ui oplist` shows drift.** Entries are marked `⚠ list-only` and the header
  counts both drift directions (`list-only` / `op-only`).

## [1.8.5-beta.24] - 2026-11-12

### Fixed
- **Area enchantments no longer break blocks through walls.** AoE used to be a
  plain cube scan by material type, so a block sealed inside a solid shell was
  mined together with the one the player actually hit — placing magma on the
  outside of a bedrock box and breaking it also mined the magma locked inside.
  The sweep is now a 6-direction flood fill (`BlockVisibility`) that may only
  travel through blocks of the same type (they are mined anyway) and through
  see-through, non-solid blocks (air, water, plants, ...). Any solid block of
  another type (bedrock, stone, planks, glass, ...) stops the sweep, so only
  blocks with a real physical path from the broken one are affected. The cube
  radius limit (±level, capped at 10) is unchanged.
- VeinMiner (same-ore 6-direction flood fill) and TreeCapitator (same-column
  scan that stops at the first non-log block) already could not cross walls;
  their behaviour is unchanged.

## [1.8.5-beta.23] - 2026-11-11

Follow-up hardening from the external authentication audit (on top of beta.22).

### Security
- **Parallel dialog submits can no longer bypass the wrong-password limit.** The
  cooldown is applied only after an error, so a burst of `auth_submit` clicks all
  passed it and started N parallel Argon2 checks. One verification is now reserved
  per account/IP before the async check and released afterwards.
- **Lockouts grow exponentially** (`auth.lockout.backoff_multiplier`: 15 s → 30 s →
  60 s …) up to `auth.lockout.max_seconds`, and a new penalty never shortens an
  already active lock — a burst of errors used to *reduce* the lock to 15 s from
  the last one.
- **Pre-login freeze also cancels `InventoryOpenEvent`** (entity/container GUIs that
  do not go through `PlayerInteractEvent`, e.g. chest minecarts).
- **A pending GitHub 2FA challenge is cleared on quit** instead of lingering in
  `stateToUuid` until the 5-minute expiry.
- `/ui auth 2fa setup` rejects blank GitHub usernames at the API level and refuses
  an account already linked to another player (`auth.twofa.github_taken`).
- GUIDE documents that the GitHub callback server is plain HTTP on
  `auth.twofa.github.port` and must sit behind an HTTPS reverse proxy.
- The password-change dialog verifies the old password through the same
  reservation/backoff path.

## [1.8.5-beta.22] - 2026-11-11

Authentication hardening: the login gate now fails closed, the GitHub second
factor can no longer be skipped, brute-force protection survives reconnects, and
the pre-login freeze covers chat and entity/inventory actions.

### Security
- **2FA can no longer be bypassed by reconnecting.** `last_login` was written
  right after the password check, so a player could pass the password, leave and
  rejoin inside the session window and skip the GitHub challenge. The session is
  now stamped only after full authentication (password + 2FA).
- **The login gate fails closed.** An unreadable auth table used to let players
  in unauthenticated; such joins are now refused with a clear kick message.
- **Account passwords can no longer be overwritten by a storage glitch.** A failed
  registration read was treated as "not registered" and the registration path used
  `INSERT OR REPLACE`. Reads now return an explicit unknown state, and registration
  uses `ON CONFLICT DO NOTHING` and reports a conflict instead of replacing a hash.
- **2FA never silently disables itself.** A missing GitHub binding or an unreadable
  2FA row used to delete the protection and log the player in; both cases now
  refuse the login.
- **Wrong-password attempts are persisted** in `auth.failed_attempts`, so
  `max_wrong_attempts` is actually reachable — reconnecting no longer resets it.
- **Pre-login freeze extended to chat, entity interaction, item pickup/consumption
  and inventory clicks.** Previously a frozen player could talk in chat.
- Password-change and admin-reset dialogs now require an authenticated sender
  (a crafted custom-click packet cannot reach them).
- Logout/admin password resets keep the stored IP, so `max_accounts_per_ip` cannot
  be dodged by logging out; `resetauth` also removes the 2FA binding.
- Offline `forcelogin` is refused (it used to leave a permanent authenticated entry
  in memory); PBKDF2 verification is constant-time.
- The built-in GitHub callback server caps concurrent connections, request-line and
  header sizes, escapes rendered values, and sends `no-store`/`nosniff` headers.

### Fixed
- Registration is only certified after the row is actually written; a failed hash
  or insert now reports an error instead of a successful login.
- `AuthPlayerState` uses concurrent sets — it is read from async chat/command threads.

## [1.8.5-beta.21] - 2026-11-11

The authentication flow is fully configurable and bilingual, with the latest
dialog-state fixes, current Paper API calls, and a reproducible Java 26 build.

### Fixed
- **Submitting a password no longer reopens the login dialog mid-verification.**
  The prompt tracks an in-flight submission, restores itself after failed
  attempts, and avoids misleading blocked-action hints during the check.
- **Authentication dialogs recover when a frozen player has no visible screen.**
  Closed or missing prompts are re-opened with throttling, including after a
  password lock expires; the player is told when reconnecting is the fallback.
- **Logout, self-service password changes, admin password resets and 2FA cancel
  actions now match their dialog identifiers correctly.** The logout flow closes
  the confirmation screen and uses a plugin-styled kick reason.
- **Paper API calls updated** across the plugin modules for the current Paper
  API, replacing deprecated calls used by the project.
- Password-submission logs no longer include password length, for either normal
  authentication or sudo confirmation.

### Changed
- **Authentication text is configuration-driven in both languages.** The
  remaining English and Russian strings were moved out of Java code; the
  `messages` and `messages_en` auth sections now contain matching sets of
  143 keys, including 2FA, login/registration, logout and admin commands.
- Authenticator success and challenge messages share the configured message
  keys, and player/account names are inserted through placeholders rather than
  concatenated between MiniMessage colour tags.
- The login dialog's submitted state is tracked separately from its open state,
  so the client closing the custom screen on submit is not mistaken for a
  missing authentication prompt.

### Build
- Removed the machine-specific Windows JDK path from `gradle.properties`.
- Enabled automatic Java toolchain provisioning and added a Java 26 Gradle
  build-and-test workflow for all modules.
- Corrected the executable bit on `gradlew`, so Linux CI can invoke the wrapper.

## [1.8.5-beta.20] - 2026-11-05

Authentication messages can now be translated and edited without recompiling.

### Changed
- Moved the remaining hardcoded Russian authentication messages into
  `UI-Auth.toml`, including password-change validation, admin password reset,
  logout and dialog cancellation messages.
- Added matching Russian and English keys for the authentication dialog and
  admin feedback, including player-name placeholders.
- Fixed English kick messages that contained escaped `\\n` sequences and
  displayed literal backslash-n text instead of line breaks.
- Removed Russian fallback literals from the authentication classes; the
  configuration's language fallback supplies the displayed text.

## [1.8.5-beta.19] - 2026-11-05

Authentication dialog actions and logout handling are reliable.

### Fixed
- Dialog action identifiers are compared by namespace and path. This fixes
  logout confirmation, self password change, admin password reset and 2FA
  cancellation actions that were silently ignored because Paper's Adventure
  `Key` and the stored Minecraft `Identifier` are different types.
- Logout closes its confirmation dialog before disconnecting the player and
  shows a multi-line, plugin-styled reason.

### Changed
- Added the missing Russian admin authentication messages and aligned the
  English logout message with the same layout.

## [1.8.5-beta.18] - 2026-11-05

Authentication commands and dialogs gained proper access rules and 2FA UI.

### Added
- Sender-aware tab completion for `/ui auth`: pre-login players only receive
  login suggestions; authenticated players receive the available 2FA, logout,
  password-change and permitted admin subcommands.
- A login subcommand and bare `/ui auth` shortcut reopen the login dialog for
  players awaiting authentication.
- A bilingual GitHub 2FA challenge dialog with an open-URL action and a cancel
  action that returns the player to the password screen.

### Changed
- Before authentication, only `/ui auth` and `/ui auth login` pass the command
  gate. Other authentication and admin actions remain unavailable.
- Authentication dialogs use the RU/EN message configuration instead of
  hardcoded Russian text.

## [1.8.5-beta.17] - 2026-11-05

The login prompt now recovers automatically when the client closes or fails to
display the custom authentication screen.

### Fixed
- Track whether the authentication dialog is open and throttle re-opening when
  the client has closed it or failed to render it.
- Reopen the prompt after rate-limit rejection, failed authentication and when
  a password lock expires.
- Route blocked pre-login actions through one prompt-and-hint path, with a
  reconnect hint when no dialog can be shown.

## [1.8.5-beta.16] - 2026-11-03

Protection points are fractional now, and the built JARs leave git altogether.

### Changed
- **Protection points are doubles, not ints.** The 1.1 price curve is smooth
  (1, 1.1, 1.21, 1.331 ...), so whole points would round it away — every price and
  every fuel reward is now fractional. `ProtectionBlock.points` is a `double`, the
  `protection_blocks.points` column is declared `REAL`
  (SQLite keeps reals in the legacy INTEGER-affinity column, so existing databases
  need no migration) and is written/read via `setDouble`/`getDouble`.
- **Prices are no longer rounded.** `ProtectionBlock.scaledCost` returns
  `baseCost × growth^n` as-is (was `ceil(...)`), clamped to `MAX_COST`; the repair and
  radius buttons in the GUI now show `1.21` instead of a stair-stepped integer.
- Fuel rewards are fractional too (`computePointsFromFuel` → `double`, rounded to two
  decimals so `0.1 × 300` shows `30`, not `30.000000000000004`).
- New `ProtectionFormat.points(double)` — the single formatter used by the GUI, the
  chat messages, `/ui protection list|info` and the hologram: at most two decimals,
  trailing zeros stripped, `∞` for non-finite input.

### Added
- `ProtectionFormatTest` (whole values, two decimals, float-noise rounding, NaN/∞),
  and `ProtectionBlockCostTest` rewritten for the fractional curve.

### Removed
- **Built JARs are no longer tracked in git** (`build/libs/**` purged from the whole
  history, `!/build/libs/*.jar` exceptions removed from `.gitignore`). Distributables
  come from GitHub releases; a local `gradlew build` still produces them in
  `build/libs/`.

## [1.8.5-beta.15] - 2026-11-03

Protection block prices no longer double: a repair or radius upgrade now grows by a
configurable factor (1.1 by default).

### Changed
- **Protection block price curve: `cost = ceil(base_cost × growth_multiplier^n)`**
  instead of `base_cost × 2^n`. `n` is the per-block counter of previous purchases
  of that kind (`repair_count` / `radius_upgrade_count`, still stored in the DB and
  still cumulative forever). The doubled price made the second purchase of a 1-point
  upgrade cost 2, the fifth 16, the tenth 512 — for a repair that only restores
  **1 % integrity** that was a dead end. With the default 1.1 the first ten repairs
  cost 1, 2, 2, 2, 2, 2, 2, 2, 3, 3 points.
- New TOML key `protection.points.growth_multiplier` in
  `configs/UI-Protection.toml` (default `1.1`, guarded by `ConfigRules` to the
  range `1..1000`). `2.0` reproduces the old behaviour, values `<= 1` mean a flat
  price. A missing key in an existing config falls back to 1.1, so no migration
  is needed.
- `ProtectionConfig.getPointsGrowthMultiplier()` clamps NaN/negative/`< 1` input to
  `1.0`, and the cost helper (`ProtectionBlock.scaledCost`) clamps the result to
  `Integer.MAX_VALUE` instead of overflowing.
- GUI lore of the radius and repair buttons shows the actual factor
  (`Стоимость в очках × 1.1 каждый раз`) instead of the hard-coded `× 2`.

### Added
- `ProtectionBlockCostTest` — pure-math tests for the curve: base price, ceil
  rounding, the legacy `2.0` factor, flat/degenerate factors, overflow clamping and
  monotonicity.

## [1.8.5-beta.7] - 2026-11-03

Elytra wear tuning from the first review of beta.6.

### Changed
- **The wear check now runs every 80 ticks (4 seconds) instead of 20**, and
  `chance_percent` is the chance PER ROLL, so the default 0.1% is rolled once per
  4 seconds of gliding. Both the code default and
  `elytra_wear.interval_ticks` in `configs/UI-Player.toml` use 80; the config
  comment states the tick/second equivalent.
- Durability semantics made explicit in the code, the config and the startup log:
  the item tooltip `X/N` gets `X = min_durability` (2 by default) **independent of
  N** — a vanilla elytra shows `2/432`, an item with a different maximum shows
  `2/<its max>`. Implementation detail documented: vanilla stores the lost
  points, so the manager writes `damage = N - 2` and the remaining value is 2.

## [1.8.5-beta.6] - 2026-11-03

The elytra boost on jump is gone; the elytra can now tear during flight instead.

### Removed
- **`/ui elytraboost` and the whole `ElytraBoost` module.** Deleted
  `ElytraBoostManager` (SPACE-while-gliding boost, `/ui togglefly` state and its
  `elytra_boost_disabled` table), the `CoreHooks` elytra hooks
  (`setElytraBoost`/`isElytraBoostEnabled`/`toggleElytraBoost`), the
  `ui.command.elytraboost` permission, the subcommand registration in
  `PluginReloadCommand`, the `MiscSubcommand.elytraBoost` handler, the help line,
  the `misc.fly_enabled`/`misc.fly_disabled` messages and the
  `anticheat.movement.elytra.boost_check_window_ms` key.
- The anti-cheat `ElytraCheck` no longer tries to whitelist a plugin boost (its
  reflection into `ElytraBoostManager` was the only reason that class was loaded
  softly); climbing on elytra still requires a firework.

### Added
- **Elytra wear (`ElytraWear`, UI-Player).** While ACTUALLY gliding
  (`Player#isGliding()`) with a glider item equipped in the chest slot, every
  `interval_ticks` (default 20 = 1 second) there is a
  `chance_percent` roll (default 0.1% per second); on a hit the elytra's
  durability drops to `min_durability` (default 2) — the item survives, one hit
  from breaking. Config section `[elytra_wear]` in `configs/UI-Player.toml`:
  `enabled`, `chance_percent`, `min_durability`, `interval_ticks`,
  `ignore_creative`. Message `messages.elytra_wear.torn` (RU/EN, `%durability%`);
  a blank message makes the wear silent.
- The roll never touches unbreakable items, non-glider chestplates, players in
  CREATIVE/SPECTATOR (`ignore_creative`) and elytras already at the floor value,
  so a torn elytra keeps flying instead of re-rolling every second. Settings are
  read once per cycle, not once per player per value.
- Validation rules for all `elytra_wear.*` keys; root `elytra_wear` and message
  group `elytra_wear` are routed to UI-Player in `AddonCatalog`.

### Notes
- The old `elytra_boost_disabled` table is no longer created or read. Existing
  databases keep the orphan table (harmless); drop it manually if desired:
  `DROP TABLE IF EXISTS elytra_boost_disabled;`.

## [1.8.5-beta.5] - 2026-11-03

Protection blocks became actually protective: the zone can no longer be broken
by explosions, pistons, liquids, fire or area enchants, right-click is only
blocked for containers, and every message of the feature now lives in the
config (RU + EN) instead of hardcoded Russian strings.

### Fixed
- **TNT could destroy the protection block while the region survived.**
  `findProtectingBlock()` skips the block's own position (dx=dy=dz=0), so the
  protection block was never removed from `BlockExplodeEvent` /
  `EntityExplodeEvent#blockList` and the physical lodestone was destroyed while
  the DB row, the hologram and the whole region stayed alive until the next
  chunk load. The block is now blast-proof: the blast is removed from the list
  and absorbed as integrity damage, so block, region and hologram always agree.
- **Pistons ignored the zones.** No `BlockPistonExtendEvent` /
  `BlockPistonRetractEvent` handler existed, so blocks could be pushed into a
  protected area, pulled out of it, or the protection block itself could be
  pushed away (the region stayed at the old coordinates). Moves that cross a
  zone border, and moves of the protection block, are now cancelled and charge
  integrity; moves that stay inside the same zone are still allowed.
- **AoE / VeinMiner / TreeCapitator mined through protected bases.** Those
  listeners run at `LOW` with `ignoreCancelled = true` and break neighbours via
  `breakNaturally()`, which fires no `BlockBreakEvent` — the protection listener
  at `HIGHEST` cancelled only the origin block, after the sweep was done. The
  break check moved to `LOWEST` and the three enchant listeners now ask the new
  `CoreHooks.BlockProtectionApi` before every block: each refused block costs one
  integrity hit, and nothing is broken while the block holds.
- **The whitelist was silently wiped from the database.** `saveBlock()` used
  `INSERT OR REPLACE`, and with `PRAGMA foreign_keys = ON` the REPLACE deleted
  the old row and cascaded away every `protection_whitelist` row. Any integrity
  or point change (i.e. any damage) therefore emptied the whitelist in the DB;
  it only survived in memory until the next restart. Now an UPSERT
  (`ON CONFLICT(id) DO UPDATE`) keeps the row id stable.
- **Holograms force-loaded chunks.** When a chunk unloaded, the periodic task
  saw a dead display and respawned it through `World#spawn()`, which loads the
  chunk synchronously — so every protection block kept its chunk loaded and the
  hologram flickered every second. Spawning now requires a loaded chunk (the
  `ChunkLoadEvent` respawns it on return), and the rendered text is cached so it
  is no longer re-deserialized every second for every block.
- **Right-click was cancelled on every block inside a zone**, which made
  protected areas unplayable (doors, buttons, levers, crafting tables, beds).
  Only container blocks are blocked now; the list is configurable via
  `protection.interact.blocked_materials` (empty = built-in container set).
- **`/ui reload` duplicated every listener.** Listeners were registered against
  the shared UI-Core plugin instance, while `UIProtection.softReload()`
  unregisters only handlers of the addon plugin — each reload added another copy
  on top of the old ones. Registration now uses the addon instance.
- **A failed GUI shift-click could delete items.** Shift-clicking from the
  player's inventory into the protection menu was not cancelled, so items could
  be inserted into the GUI and vanish when it closed; all top-inventory clicks
  and shift/number-key swaps are cancelled now.
- **The protection item was destroyed by removing your own block** (vanilla
  dropped a plain lodestone). The block now gives the placeable item back.
- **Chat-input state leaked.** A player who disconnected while typing a
  whitelist nickname kept a `ProtectionBlock` reference forever; it is cleared on
  quit and on module shutdown. The owner can no longer be removed from the
  whitelist (which would have locked the block permanently).
- Empty chunk-index lists are dropped from `byChunkKey`, and loading all blocks
  no longer runs one whitelist query per block (single grouped query).

### Changed
- **The whole message set of the feature moved into the config**: placement
  broadcast (`placed_message`, now multi-line), GUI item names and lore, the
  whitelist/add-player flow, `void_protection.message`, and the new
  `messages.protection.command.*` group for `/ui protection`. `UI-Protection.toml`
  gained a full `messages_en.protection.*` mirror (26 keys), so an English server
  no longer shows Russian strings baked into the code.
- The bogus `[messages.protection.admin]` section (a copy of the auth messages:
  `forcelogin_*`, `chgpass_*`, `kick_*`) was removed from `UI-Protection.toml`.
- `protection.enabled` is now honoured: the master switch had no caller, so the
  system always ran. Config validation rules were added for every `protection.*`
  key (radius bounds, integrity 0..100, positive point costs, material name,
  container list, piston switch).
- `/ui protection reload` shuts the manager down before re-initializing it, so it
  no longer starts a duplicate hologram task or re-registers chunk keys.

## [1.8.5-beta.4] - 2026-11-01

Attribute units now express the RESULT instead of an addition: a modifier unit
takes `target` (the desired final value) and the plugin derives the modifier
amount from the attribute's live base value. This is a correctness fix — the
server ships `waypoint_receive_range` / `waypoint_transmit_range` with a
60 000 000 MAXIMUM and `name_tag_distance` at 64, so a plain `+8192` modifier
could never produce 8192.

### Fixed
- **A modifier unit no longer adds its amount blindly.** `amount = 8192` on an
  attribute whose base/maximum is enormous produced a value far from 8192 (and
  the same class of bug hit every attribute with a non-zero base). Modifier units
  now take `target` and compute the amount at application time:
  `target - base` for `add_number`, the scalar inverse (`target / base - 1`) for
  `add_scalar` / `multiply_scalar_1`. The effective value is therefore exactly the
  configured target, whatever the server default, another plugin's base change or
  a datapack does. A raw `amount` remains available for a deliberate addition.
- Values measured on the target server (Purpur 26.3 registry):
  `waypoint_receive_range` / `waypoint_transmit_range` default 0 with a 6.0E7
  maximum, `below_name_distance` 10, `name_tag_distance` 64, `sneaking_speed` 0.3
  (capped at 1.0), `attack_speed` 4, `attack_damage` 2 (players receive their base
  from `DefaultAttributes`). The config comments state these numbers so it is
  obvious why a raw amount cannot work.

### Changed
- All seven default units are modifiers: units 1-4 use `target`
  (8192 / 8192 / 8 / 8, `schedule = false`), units 5-7 keep the legacy
  attack-damage/speed tuning as scheduled modifiers with `target`
  (0.1 / 1.0 / 3.5) — the value stays exactly the old one, because the amount is
  recomputed from the live base.
- The legacy flat-key migration now writes `type = "modifier"` + `target`
  (instead of `base` + `value`), and the stale-parameter cleanup drops `value`
  from modifiers, `amount`/`target` from base units and a leftover `amount` from
  target-valued units.
- `AttributeUnitsTemplateTest` guards the new defaults: every unit is a modifier,
  targets are 8192/8192/8/8 and 0.1/1.0/3.5, no raw `amount`/`value` is shipped.

Version: 1.8.5-beta.4.

## [1.8.5-beta.3] - 2026-11-01

Attribute units now change attributes the way the config says: `type = "modifier"`
(persistent attribute modifier, the default) or `type = "base"` (vanilla base-value
override), each with its own parameter set. A modifier is what a player keeps
across restarts, so the feature gained an explicit removal path, a database state
record and a `schedule` switch instead of an always-on re-application loop.

### Added
- **`type` per unit** — `modifier` (default) or `base`; each type has its own
  parameters: base uses `value`, a modifier uses `amount`, `operation`
  (`add_number` | `add_scalar` | `multiply_scalar_1`) and `slot` (`any` | `hand` |
  `mainhand` | `offhand` | `armor` | `head` | `chest` | `legs` | `feet` | `body`).
  A missing `type` is inferred from the parameters, so configs written before the
  field keep working.
- **Stable modifier identity** — every modifier key is derived from its unit name
  (`<plugin>:unit_<name>`). Re-application removes the old modifier first, so a
  changed `amount`/`operation`/`slot` replaces the previous one instead of throwing
  `Modifier is already applied`.
- **`schedule` switch** per unit: `false` applies the unit once (startup for online
  players + on join), `true` re-applies it every `interval_ticks`. Modifier units
  default to `false` — a modifier is persistent, so a repeated application is only
  needed when another plugin strips it; base units default to `true` because base
  values are overwritten on respawn/dimension change.
- **Database state** — `ui_state` (`StateStore`), namespace `attributes`, key
  `modifiers_enabled`. Set to `1` whenever the feature is enabled. If the config
  turns the feature off while the record says `1`, startup and `/ui reload` strip
  every modifier described by the still-configured units from all online players
  and flip the record to `0`; a player who joins while the feature stays disabled
  is stripped as well, so offline players are cleaned on their next join.
- **Config hint** above `features.attributes.units` explaining that modifiers are
  removed by setting `enabled = false` WITHOUT deleting the units and then running
  `/ui reload` or restarting — a modifier's key comes from the unit name, so a
  deleted or renamed unit leaves its modifier on the players.

### Changed
- Default units 1-4 are now modifiers (`minecraft:waypoint_receive_range` 8192,
  `minecraft:waypoint_transmit_range` 8192, `minecraft:below_name_distance` 8,
  `minecraft:name_tag_distance` 8, `schedule = false`). Units 5-7 stay `base`
  overrides (attack_damage 0.1, sneaking_speed 1.0, attack_speed 3.5): a modifier
  would ADD to the vanilla base instead of replacing it and would silently change
  damage/speed.
- The legacy flat-key migration now writes `type = "base"` + `schedule = true` for
  the migrated units, and both the migration and every load prune the parameter
  that does not belong to a unit's explicit type (`value` on modifiers, `amount` on
  base units).
- `AttributeUnitsTemplateTest` now guards the modifier/base defaults, the removal
  hint in the template and the write/read round-trip of the new fields.

Version: 1.8.5-beta.3.

## [1.8.5-beta.2] - 2026-11-01

Every attribute value the plugin re-applies on a timer is now a single
config-driven feature: `features.attributes.units.<n>` holds one attribute per
unit together with its value, its own re-application interval and its target
list. The four range attributes this build was asked for (waypoint
receive/transmit at 8192, below-name and name-tag distance at 8) ship as
default units, so the feature works the moment the config is generated.

### Added
- **Config-driven scheduled attribute grants.** `features.attributes.units.<n>`
  (`attribute`, `value`, `interval_ticks`, `targets`) — ordinal unit names
  (1, 2, 3, ...), one attribute per unit. `targets = ["all"]` serves every
  online player, otherwise a nickname list is matched case-insensitively;
  `interval_ticks` is the unit's OWN re-application period (the old global
  `interval_ticks` was shared by every attribute). Each unit owns one repeating
  task, a joining player is granted every matching unit immediately (no waiting
  for the first interval), and a broken unit is logged and skipped instead of
  killing the feature.
- **Default units:** `minecraft:waypoint_receive_range` = 8192,
  `minecraft:waypoint_transmit_range` = 8192, `minecraft:below_name_distance` = 8,
  `minecraft:name_tag_distance` = 8, plus the three legacy values
  (`attack_damage` 0.1, `sneaking_speed` 1.0, `attack_speed` 3.5) preserved as
  units 5-7. The module stays enabled by default.
- **`AttributeUtil`** (ui-core, shared by every addon): one implementation of
  "resolve an attribute key → set its base value → restore the vanilla default".
  Attribute keys are resolved through `Registry.ATTRIBUTE`, so
  `minecraft:waypoint_receive_range`, `waypoint_receive_range` and
  `WAYPOINT_RECEIVE_RANGE` all work, and MAX_HEALTH changes clamp current health.

### Changed
- The legacy flat keys `features.attributes.attack_damage`, `sneak_speed`,
  `attack_speed` and `interval_ticks` are migrated into units 5-7 on startup
  (customised values and the old global interval are carried over), then
  removed from the file.
- `AttributesManager` no longer hard-codes three attributes with one shared
  interval: it loads the units, schedules each one on its own period and also
  runs on player join.

### Fixed
- **Quoted TOML table headers resolved to quoted keys.** toml4j keeps the
  quotes of a quoted header segment (`[units."1"]` → key `"1"`), so such
  sections never matched the plain `units.1` paths the code reads. Parsing now
  strips those quotes, which fixes the ordinal `units."1"` blocks of the chat
  access-control config as well.


## [1.8.5-beta.1] - since 1.8.5-alpha.44 (2026-11-01)

First beta of the 1.8.5 line: everything published after `1.8.5-alpha.44`. Two
bugs made this the release that had to ship — an **infinite redstone-block
duplication exploit** through wirelessly activated pistons, and a **false
fly-hack kick** from the levitation charm. Both are fixed below, together with
the wireless-redstone binding/ghost-link family that made the feature look
broken, and a chat-limits false positive that rejected decorated messages.

### Security
- **Infinite redstone-block duplication through wirelessly activated pistons —
  fixed.** A wireless piston used to be powered by placing a real redstone block
  on an adjacent air block and taking it back on retract. The block was visible
  for as long as the piston stayed extended, so any player could mine it and keep
  it; breaking it also left the piston stuck extended because the manager already
  believed it had restored the block. Pistons are now triggered through the
  vanilla piston block event (`PistonBaseBlock.TRIGGER_EXTEND` /
  `TRIGGER_CONTRACT` via `ServerLevel#blockEvent`), the same path vanilla takes
  when the neighbour signal changes: real movement, real sounds, and
  `BlockPistonExtendEvent` / `BlockPistonRetractEvent` still fire for protection
  plugins. Nothing is ever written into the world, so there is nothing to steal.
  Vanilla's own pre-check (`PistonStructureResolver#resolve`) is kept, and a
  piston that real redstone still powers is never retracted by the wireless line.

### Fixed
- **Levitation charm no longer gets the player kicked for flying.** The chestplate
  jetpack wrote raw velocity every 2 ticks, which the client never simulates, so
  the movement anticheat punished the ascent as fly-hacking. It now grants the
  real vanilla Levitation effect (amplifier 5 = `0.05 × (5 + 1) = 0.30` blocks/tick
  ≈ 6 blocks/s, exactly the old lift), invisible (ambient, no particles, no HUD
  icon), refreshed once per second and removed the instant the key is released —
  the player then falls at once, coasting up for the few ticks vanilla
gravity/drag needs and dropping smoothly (no artificial velocity cut). Unchanged:
  chestplate only, 1 integrity use/s while boosting, no lift in
  Creative/Spectator/flying/gliding/vehicles.
- **Wireless redstone could be bound only once.** After a successful
  `Shift + RMB` link the first device stayed selected, so every later click
  silently chained the new device onto that OLD source: a second, unrelated pair
  could not be bound at all, and once the old source was destroyed the plugin
  wrote ghost links to air. The “already bound” dead end is gone too — clicking a
  device that still has connections is an explicit instruction now, and a session
  ends with the second click, lives for 60 s (`auto-cancel in 60s`) and says so in
  the prompt.
- **Chat abuse limits no longer reject decorated messages.** The CAPS and
  random-soup metrics ran on the raw MiniMessage string, so tags like
  `<gradient:#e1ff00:#00ff55>` were read as machine-made text and a decorated
  message was blocked as “random text 100%”; `ChatText.stripMarkup` now removes
  tags (quoted `>`, escaped tags and section codes handled) before measuring.
- **Wireless ghost links outlived their devices.** Explosions, pistons, world
  edits and block replacement never fire `BlockBreakEvent`, so stored links kept
  pointing at air and were reported (and re-saved) as real connections forever.
  Dead links are pruned — memory, chunk ticket and DB row — the moment the player
  interacts with the device, and links in worlds that are not loaded are kept.
- **`/ui reload` registered a second wireless listener.** Every event ran twice
  after a reload (double cascade activation, duplicated action-bar messages);
  `shutdown()` now unregisters the old instance.
- **Wireless-driven devices were left frozen after `/ui reload` or disable.**
  A lit lamp, a piston extended by the block event, a stuck observer pulse and
  dust at power 15 all stayed as they were. `shutdown()` now releases every linked
  device (lamp unlit, pulse ended, piston retracted, dust driven back to 0) with
  direct block writes after the link graph is dropped, and devices still fed by
  real redstone are left untouched.
- **A wireless lamp no longer flickers the dust next to it.** Turning one off
  drove every adjacent wire to 0 even when another source powered it, producing a
  falling-then-rising edge for repeaters and comparators downstream; the wire is
  now cleared only when nothing else feeds it.
- **A runaway link network can no longer stall the tick.** Cascades are bounded by
  depth (24) and devices touched (512), with one console warning per cascade.
- **Duplicate rows in `wireless_links` are gone.** Links were stored in whichever
  order the player clicked while `INSERT OR IGNORE` only dedupes the exact column
  order; rows are written in a canonical order now and mirrored rows left by older
  builds are collapsed once at startup.
- **Linked devices moved by a piston keep their runtime state.** The re-entrancy
  guard and the cached observer flag of the old position were dropped instead of
  following the block, so a pushed device reacted to its own move.
- **Concrete bucket: the whole poured puddle hardens.** Only the source block was
  converted, because `BlockFromToEvent` fires while the destination is still air;
  flow tracking is now group-based and the whole pour turns at once.
- **Concrete bucket: the original biome is restored on hardening.** The tint biome
  under the liquid used to leak into the world save forever.
- **Concrete bucket: pours survive a restart.** Tracked water lives in the new
  `concrete_bucket_water` table (with its original start time), so a restart no
  longer leaves gray water that never hardens.
- **Concrete bucket: the liquid cannot be taken away.** Bucket filling, glass
  bottles, sponges and dispensers are blocked (a dispenser bypassed every player
  event), each blocked attempt plays a dull refusal sound.

### Added
- **Remote Detonator (UI-Items)** — flint-and-steel base, 128 uses. `Shift + RMB`
  on TNT binds it (one binding per item, stored in the item's persistent data), an
  empty `Shift + RMB` clears it, `RMB` detonates: the block is consumed and a primed
  TNT with the configured fuse takes its place. Never usable as a lighter.
  Crafter-only recipe, `[remote_detonator]` config, bilingual name/lore/messages,
  available in `/ui menu`.
- **`turret.ignore_blocks` (UI-Combat)** — turret line-of-sight whitelist, default
  covers every glass block and pane (34 materials); a turret behind them targets
  and fires. `/ui reload` applies changes.
- **Concrete bucket (UI-Items)** — new Crafter recipe (clay/smooth basalt/tuff,
  blackstone/water bucket/red sand, dripstone block/soul sand/packed mud), crit
  particles that mark the liquid cement instead of the hardened block, and a whole
  `[concrete_bucket]` config section (delay, block, tint biome, particle and its
  count/offset/interval, refusal sound) instead of hardcoded values.

### Changed
- **Custom enchantments moved from the datapack into `RegistryEvents`.** The 18
  enchantments are registered in the bootstrap phase, so a typo invalidates the
  build instead of silently dropping an entry while plugin code keeps referencing
  `ui:<id>`. Keys are unchanged, so no item migration is needed. Fifteen of the
  eighteen item tags are gone (twelve inlined as item lists, three now use the
  built-in `#minecraft:enchantable/durability`); the three that are unions of
  vanilla tags keep their tag files — a union cannot be materialised before the
  registry freezes, which the live server confirmed and the attempt was reverted.
- **Wireless signals respect real redstone.** Piston retraction and dust clearing
  skip anything that a real source still powers (`Block#isBlockPowered` /
  `isBlockIndirectlyPowered`), so the wireless line never fights vanilla.

## [1.8.5-alpha.56] - since 1.8.5-alpha.55 (2026-11-01)

### Fixed
- **A runaway wireless link network can no longer stall the tick.** Activating a
  device cascades through its partners and through the devices they touch, and every
  step reads a block and writes its state, so a long chain (A↔B↔C↔D…) or a hub bound
  to hundreds of devices fanned out over the whole graph inside a single tick. The
  cascade is now bounded by depth (`MAX_CASCADE_DEPTH = 24`) and by the number of
  devices touched (`MAX_CASCADE_DEVICES = 512`); the counters belong to the cascade
  and survive re-entrant `BlockRedstoneEvent`s fired by the manager's own block
  writes. Hitting a bound skips the rest of that direction and prints one console
  warning per cascade with the coordinates and the advice to split the network —
  a normal build never comes close to either limit.
- **Duplicate rows in `wireless_links` are gone.** Links were stored in whichever
  order the player clicked, and `INSERT OR IGNORE` only deduplicates the exact same
  column order, so binding A↔B and later B↔A (or a piston re-saving a moved link)
  added a mirrored second row every time. Rows are now written in a canonical order
  (`isCanonical` / `comparePositions`) after deleting the mirrored variant, and
  `loadFromDatabase()` collapses mirrored rows left by older builds once at startup
  (logged as `Collapsed N mirrored link row(s)`). In memory nothing changed — links
  were always a `Set` — only the table kept growing.

## [1.8.5-alpha.55] - since 1.8.5-alpha.54 (2026-11-01)

### Fixed
- **A wireless lamp no longer flickers the redstone next to it.** Turning one off
  drove every adjacent dust to 0 unconditionally, even when another source powered
  it, and relied on the same-tick physics update to restore the real value. That is
  a visible flicker and, worse, a falling-then-rising edge for every repeater and
  comparator downstream of that wire. Dust is now cleared only when nothing else
  feeds it (`Block#isBlockPowered` / `isBlockIndirectlyPowered`); a wire that still
  has a real source simply keeps its real value.
- **Binding sessions expire instead of hanging until logout.** A started session
  (the first `Shift + RMB`) stayed armed until the player disconnected, so a first
  click forgotten mid-build silently pulled the next device into a link with a
  block from minutes ago. Sessions now live for `BIND_SESSION_TIMEOUT_MS` (60 s),
  are dropped lazily on the next click with that player, and the prompt says so
  (`auto-cancel in 60s`). `bindingPlayers` stores a `BindingSession` record
  (source position + start time) instead of a bare position; the broken-block
  cleanup and the quit handler clear sessions through it.

## [1.8.5-alpha.54] - since 1.8.5-alpha.53 (2026-11-01)

### Fixed
- **Wireless-driven devices are released on `/ui reload` and on disable again.**
  Nothing brings them back on their own: a lamp lit by wireless power has no real
  signal behind it, an observer caught in the middle of its 2-tick pulse stayed
  powered forever once the revert task was cancelled by the reload, a piston
  extended through the block event never retracted, and wireless dust sat at power
  15. `shutdown()` now releases every linked device — lamp unlit, observer pulse
  ended, piston retracted through the vanilla block event, dust driven back to 0 —
  with direct block writes performed after the link graph is dropped, so nothing
  cascades through the graph, and every device still fed by real redstone is left
  untouched (`Block#isBlockPowered` / `isBlockIndirectlyPowered`).
- **`/ui reload` stopped registering a second listener.** `init()` creates a fresh
  manager instance and registers it, but the previous instance stayed registered,
  so after every reload each event ran twice: double activation of the same link
  cascade and duplicated action-bar messages. `shutdown()` now unregisters the old
  listener (`HandlerList.unregisterAll`) before the singleton is dropped.
- **Linked devices moved by a piston keep their runtime state.**
  `moveLinkedBlocks()` rewrote the links in memory and in the database but dropped
  the `skipUntilTick` re-entrancy guard and the cached `observerPrevPowered` flag of
  the old position without setting them at the new one, so a pushed device reacted
  to its own move and a moved observer produced a spurious power edge for the
  watcher. The new `moveRuntimeState()` carries the guards (and `pulsingObservers`)
  together with the block.

## [1.8.5-alpha.53] - since 1.8.5-alpha.52 (2026-11-01)

### Security
- **Critical duplication glitch in wirelessly activated pistons is gone.** A
  wireless piston used to be powered by placing a real redstone block on an
  adjacent air block and taking it back on retract. That block appeared in the
  world for as long as the piston was extended, so any player could mine it —
  an infinite redstone-block duplicator — and breaking it left the piston stuck
  extended, because the manager believed the power block was already restored.

### Changed
- **Pistons are now triggered through the vanilla piston block event**
  (`PistonBaseBlock.TRIGGER_EXTEND` / `TRIGGER_CONTRACT` via
  `ServerLevel#blockEvent`) instead of a fake power source. That is the exact
  path vanilla takes when the piston's neighbour signal changes: the server runs
  the real movement (blocks pushed, sticky pull-back, piston head, sounds) and
  still fires `BlockPistonExtendEvent` / `BlockPistonRetractEvent`, so protection
  plugins keep seeing the action. Nothing is ever placed in the world, so there
  is nothing to steal.
- Extension keeps vanilla's own pre-check (`PistonStructureResolver#resolve`,
  the same call `checkIfExtend` makes) so an immovable structure is never
  announced, and a piston that real redstone still powers is never retracted by
  the wireless line (`Block#isBlockPowered` / `isBlockIndirectlyPowered` guard).
- Removed with the mechanism: `pistonPowerBlocks`, the `RestoreData` record,
  `findPowerSpot()` and `restoreAllPowerBlocks()` (plus its `onDisable` call in
  `WorldModules`). No cleanup pass is needed anymore — the plugin never writes
  temporary blocks.

## [1.8.5-alpha.52] - since 1.8.5-alpha.51 (2026-11-01)

### Fixed
- **Wireless redstone could be bound only once.** After the first successful
  `Shift + RMB` link the first device stayed selected as the pending source, so
  every later `Shift + RMB` silently chained the new device onto that OLD source
  instead of starting a fresh pair — a second, unrelated pair (device ↔ device)
  could not be bound at all, and once the old source had been destroyed the plugin
  happily wrote ghost links to air. The binding session now ends with the second
  click: the next `Shift + RMB` always starts a new pair from the clicked device.
- **"Already bound" dead end.** Clicking a device that still had connections
  reported `has N connections` and left the player without a usable prompt, so
  nothing could be bound on the next click. The message is now an explicit
  instruction (`Shift + RMB another device to add one more, same block to cancel`)
  and the click itself always opens a binding session; clicking the link that
  already exists says so instead of silently re-adding it.
- **Ghost links outlived their devices.** Explosions, pistons, world edits and
  block replacement never fire `BlockBreakEvent`, so stored links kept pointing at
  air and were reported (and re-saved) as real connections forever. Dead links are
  now pruned — memory, chunk ticket and DB row — the moment the player interacts
  with the device, and a player's pending source is dropped when that block is
  broken. Links in worlds that are not loaded are left untouched.

## [1.8.5-alpha.51] - since 1.8.5-alpha.50 (2026-11-01)

### Fixed
- **Levitation charm no longer gets the player kicked for flying.** The chestplate
  jetpack used to write raw velocity (`player.setVelocity(...)`) every 2 ticks.
  The client never simulates that push, so the movement anticheat saw ascent with
  no legitimate reason and punished the player as a fly-hacker. The charm now
  grants the real vanilla **Levitation effect** while the jump key is held —
  amplifier 5, whose terminal rise is `0.05 × (5 + 1) = 0.30` blocks/tick, i.e.
  exactly the lift the velocity version pushed (≈ 6 blocks/s), so the jetpack
  feels the same. Vanilla levitation physics run on both the server and the
  client, so movement stays in sync, and every movement check already treats
  `LEVITATION` as a legitimate ascent reason
  (`ExemptionManager#isMovementExempted`). The effect is invisible (ambient, no
  particles, no HUD icon), refreshed once per second, and removed the moment the
  key is released — together with the leftover upward momentum, so no unexplained
  ascent survives the effect. Unchanged: chestplate only, 1 integrity use/s while
  boosting, no lift in Creative/Spectator/flying/gliding/vehicles.

## [1.8.5-alpha.50] - since 1.8.5-alpha.49 (2026-11-01)

### Added
- **Remote Detonator** — a new UI-Items tool (flint-and-steel base, 128 uses).
  `Shift + RMB` on a TNT block binds it (one binding per item, re-binding
  overrides it, `Shift + RMB` on anything else clears it), `RMB` detonates the
  bound block: it is consumed and a primed TNT with the configured fuse takes its
  place — the same result as a redstone pulse. The binding is stored in the
  item's persistent data (`x;y;z;world`), so it survives restarts and travels
  with the item; every detonation spends one use, and the item breaks on the
  last one. The detonator is never usable as a lighter: fire/TNT priming and
  dispenser use are blocked. Crafted in a Crafter from gold ingots, redstone
  torches, redstone block, iron ingots and a lever — the recipe is registered
  through `RecipeRegistry`, so it is Crafter-only, and the craft listener sets
  the result for a Crafter inventory only: no workbench preview, no craft
  outside the Crafter. Settings in
  `configs/UI-Items.toml` under `[remote_detonator]` (`enabled`, `fuse_ticks`,
  `cooldown_ms`, `max_distance`, `cross_world`, `max_uses`, sounds); name, lore
  and every message are bilingual in `messages.remote_detonator` (RU) /
  `messages_en.remote_detonator` (EN). The item is also available in
  `/ui menu` → Items.

## [1.8.5-alpha.49] - since 1.8.5-alpha.48 (2026-11-01)

### Added
- **`turret.ignore_blocks` — turret line-of-sight whitelist** in
  `configs/UI-Combat.toml`. Blocks listed there are shot through: a turret behind
  them still targets and fires. The default list covers every glass type —
  `GLASS`, `GLASS_PANE`, `TINTED_GLASS`, all 16 stained glass blocks and all 16
  stained glass panes. Material names are case-insensitive and may carry a
  `minecraft:` prefix; unknown names are skipped with a console warning.
  `/ui reload` applies changes. The line-of-sight ray trace now uses a block
  filter (`world.rayTrace(..., predicate)`) so passable blocks stay ignored and
  the whitelist is skipped on top of them.

## [1.8.5-alpha.38] - since 1.8.5-alpha.37 (2026-10-27)

### Added
- **`/ui punish logs` — punishment EVENT log** (replaces `/ui punish actionlist`,
  no alias). A new append-only `punishment_log` table records every event: a
  punishment handed out (`punish`), lifted by a moderator (`pardon`) and lifted by
  automatic expiry (`expire`). A purge deletes LOG rows only — active
  bans/mutes/blocks/warns and their audit columns are never touched.
  - `view [-p <page>] [-t <type>]` — paginated list in the `/ui help` style:
    clickable type filter buttons (all/ban/mute/block/warn/kick) on top and
    clickable `« Prev` / `Next »` arrows below, page size 8. An entry line shows
    `#id type player applied by / lifted by / expired | timestamp` plus the reason.
  - `purge -a [-confirm] | -t <1h|30m|7d|2w>` — `-a` wipes the whole log and
    ALWAYS asks for confirmation (clickable `[✔ Confirm]`, then re-runs with
    `-confirm`); `-t` deletes entries older than the given duration back
    (suffixes `s`/`m`/`h`/`d`/`w`).
  - Permissions `ui.command.punish.logs` and `ui.command.punish.logs.purge`
    (FALSE; `ui.command.punish.actionlist` removed).
  - Texts: `messages.punish.logs` (RU) / `messages_en.punish.logs` (EN) in
    `configs/UI-Punish.toml`.

### Changed
- **`-r "<reason>"` is mandatory for every punishment and every pardon.**
  Free-standing reason words are rejected, so nothing can be issued or lifted
  without a recorded reason. Both `-r "text"` and `-r:<text>` work (`-reason:`
  alias); quotes are stripped, and the text is stored and rendered as
  MiniMessage — e.g. `/ui punish pardon ban steve -r "<red>test"`. Punish usage
  lines and flag tab-completion (`-r:`) updated to match.
- `getAllActivePunishments()` (actionlist-only query) removed; the log has its
  own `findLogEntries` / `countLogEntries` / `purgeLogs` API.

## [1.8.5-alpha.37] - since 1.8.5-alpha.36 (2026-10-26)

### Added
- **Unified pardon system: `/ui punish pardon <ban|mute|block|warn|all> <player|all>`**
  (UI-Punish). One command and ONE code path lift punishments — the per-type
  import of the old removal code is gone:
  - target is a player name (online or offline, resolved through the shared
    name→UUID resolver with a `LOWER(player_name)` fallback) or `all` = every
    online player;
  - **every** matching active record is lifted, not just the newest one (stacked
    bans/mutes/blocks/warns all go); warns are matched too and DO validate that
    the record belongs to the target — the old `unwarn` accepted any warn ID;
  - flags: `-r:<reason>` (audit + broadcast), `-id:<n>` (one specific record),
    `-s`/`-silent` (no moderator broadcast), `-dry` (preview only),
    `-confirm` (confirmation for large/mass batches);
  - safety rails: a mass pardon (`<player> = all`) and any batch above
    `punish.pardon.confirm_threshold` (default 5, UI-Punish.toml) print a preview
    with a clickable `[✔ Confirm]` button instead of writing;
  - runtime state is invalidated centrally by RECORD ID — the in-memory mute
    cache (`PunishJoinListener`) and the live block dialog (`BlockEnforcer`), so
    an alt muted/blocked through an `-ip`/`-hw` scope is released too. The old
    per-command calls only touched the named online player.
- **Pardon audit trail**: `punishments` and `warns` got `removed_at`, `removed_by`,
  `remove_reason` (schema + per-column migration in `DatabaseInit`). Every lift —
  moderator pardon or automatic expiry (`SYSTEM` / `expired`) — is recorded.
- **Pardon messages are configurable and bilingual**: `messages.punish.pardon`
  (RU) and `messages_en.punish.pardon` (EN) in `configs/UI-Punish.toml`, EN by
  default (follows `messages.lang`); no hardcoded texts left in the command.
- **Permissions** `ui.command.punish.pardon.<action>`: `unban`, `unmute`,
  `unblock`, `unwarn` (one per punish type; `pardon all` needs all four), `mass`
  (target `all`) and `confirm` (confirming a batch). All FALSE by default.

### Removed
- **`/ui punish unban`, `/ui punish unblock`, `/ui punish unmute` and
  `/ui punish unwarn` are gone** — replaced by `/ui punish pardon`. No aliases:
  the old handlers, their permission checks, usage lines and tab-completion
  entries were deleted (~600 lines removed from `PunishSubcommand`).
- `PunishmentManager#unpunish(type, uuid, ip, hwId, name)` (the boolean UPDATE
  used by the old commands) — replaced by `findActivePunishments`,
  `findActiveWarns`, `deactivatePunishments`, `deactivateWarns`.
- `PunishmentManager#removeWarnById` — warns now go through `deactivateWarns`
  (same `expires_at = 1` marker, plus the audit trail).

### Changed
- Automatic expiry (`PunishJoinListener` mute cleanup, `BlockEnforcer` block
  expiry) now writes the audit trail through the same deactivation path with
  `removed_by = 'SYSTEM'`, `remove_reason = 'expired'`.

## [1.8.5-alpha.30] - since 1.8.5-alpha.29 (2026-10-26)

### Changed
- **`/ui redstone` and `/ui codepane` output is configurable** (`messages.redstone_guard`,
  `messages.codepanel.players_only`, `messages.codepanel.key.list_title` /
  `.list_entry`, new `messages.codepanel.units` in `configs/UI-Guard.toml`): the
  last hardcoded texts of the guard commands moved out of the code. Redstone list
  header/empty line, teleport and unlock hovers, pagination hovers and page line,
  unlock usage/errors/success now read `redstone_guard.*`
  (`%count%`, `%page%`, `%total%`, `%number%`, `%value%`, `%command%`); the
  console-only code panel message and the key list title/entry switched to
  `codepanel.*`; key expiry durations use localised units (`%days%д %hours%ч` in
  RU, `%days%d %hours%h` in EN) instead of hardcoded `д/ч/м/с`. The Russian
  section of `redstone_guard` is fully translated again (was a mix of English
  literals and leftover Russian).

### Fixed
- **`/ui oplist` printed the literal `</gray>` after every nick**: the entry line
  opened `<white>` for online players and closed it with `</gray>`, so the
  unpaired closing tag leaked into the message and the row rendered with the
  rest of the line inheriting the wrong colour. The closing tag now matches the
  opening one (`</white>` / `</gray>`), the page header gold star is closed
  properly (`<gold>✦</gold>`) and stored names are escaped with
  `MiniMessage.escapeTags` before being interpolated, so a name can never inject
  tags into the row or the hover text.

## [1.8.5-alpha.28] - since 1.8.5-alpha.27 (2026-10-26)

### Changed
- **Guard `server/` alerts are configurable** (`messages.packet_guard` /
  `messages_en.packet_guard`, new `messages.proxy_server`,
  `messages.emergency_entity_kill`, `messages.server_overload_warning` sections
  in `configs/UI-Guard.toml`): remaining hardcoded texts of the guard package
  moved to the composite config. `PacketGuard` no longer carries a Russian
  kick-message fallback, `ProxyServerListener` reads
  `proxy_server.no_permission` (old `proxy_server.no_permission_message` still
  honoured as a legacy fallback), `EmergencyEntitiesKill` reports through
  `emergency_entity_kill.entity_removed` (`%count%`, `%type%`, `%mspt%`) and
  `ServerOverloadWarning` uses `server_overload_warning.critical` / `.high`
  (`%mspt%`).

### Changed
- **Redstone guard messages are configurable** (`messages.redstone_guard` /
  `messages_en.redstone_guard` in `configs/UI-Guard.toml`): the forever-block
  alert, the "your chunk is frozen" notice for players standing in the blocked
  chunk and the unlock alert previously were hardcoded Russian strings inside
  `RedstoneGuard`. Each one now has RU/EN config entries with placeholders
  (`%mspt%`, `%number%`, `%chunk%`, `%iterations%`, `%limit%`), built-in
  defaults keep the old wording.

## [1.8.5-alpha.26] - since 1.8.5-alpha.25 (2026-10-26)

### Added
- **`/ui kit resetglobalcd`** (`ui.command.kit.resetglobalcd`): stops the running
  server-wide cooldown of one kit while keeping the configured cooldown value —
  the counterpart of `/ui kit resetcd` for the global cooldown. Players use a
  dialog (kit name + confirmation checkbox), console uses
  `/ui kit resetglobalcd <kit> -c`; an unticked checkbox / missing `-c` reuses
  error 028 and an unknown kit is 022. Unlike `/ui kit globalcd <kit> 0` this
  does not clear the kit's configured global cooldown, so the next give starts
  a fresh timer.

## [1.8.5-alpha.25] - since 1.8.5-alpha.24 (2026-10-26)

### Added
- **Global kit cooldowns** (`/ui kit globalcd`, `ui.command.kit.globalcd`): a
  kit can now carry a server-wide cooldown (`kits.global_cooldown_seconds`,
  migrated automatically) next to the per-recipient one. Once anyone receives
  the kit, nobody may receive it again until it expires; holders of
  `ui.command.kit.globalcd.bypass` are exempt. Players set it through a dialog
  (kit name + seconds, `0` removes it and stops the running timer), console uses
  `/ui kit globalcd <kit> <seconds>`. The running timer lives in the new
  `kit_global_cooldowns` table, follows kit renames and is deleted with the kit;
  `/ui kit list` now shows both cooldowns — `[Ns]` for the per-player one and
  `[global Ns]` for the server-wide one — and omits the absent ones.
- **`/ui kit resetcd`** (`ui.command.kit.resetcd`): clears every per-player kit
  cooldown of one player. Players use a dialog (nickname + confirmation
  checkbox), console uses `/ui kit resetcd <player> -c`; global cooldowns are
  left untouched. A missing confirmation reuses error 028, a missing nickname is
  033 and an offline player is 026.

### Changed
- `/ui kit cooldown` and `/ui kit globalcd` now stop the running timer when set
  to `0` (the corresponding rows are dropped from `kit_cooldowns` /
  `kit_global_cooldowns`).

## [1.8.5-alpha.24] - since 1.8.5-alpha.23 (2026-10-26)

### Added
- **Kit cooldowns** (`/ui kit cooldown`, `ui.command.kit.cooldown`): a kit now
  carries a per-recipient cooldown in seconds (new `kits.cooldown_seconds`
  column, migrated automatically). Players set it through a dialog (kit name +
  seconds, `0` removes it); console uses `/ui kit cooldown <kit> <seconds>`.
  The cooldown applies when a player receives the kit (`give`/`export`), is kept
  per player + per kit in the new SQLite table `kit_cooldowns` (survives
  restarts) and is skipped for holders of `ui.command.kit.cooldown.bypass`.
  New error codes: 031 cooldown active, 032 invalid cooldown value, 033 a
  non-player sender must name the player. `/ui kit list` marks kits that have a
  cooldown with a `[Ns]` badge; `kits.max_cooldown_seconds` caps the value.
- **Console alternatives for every kit action** — non-player senders no longer
  get error 004; they use plain arguments and flags instead of dialogs:
  `/ui kit list [page]`, `give <kit> <player> [-f]`, `create <name>
  [description]`, `rename <old> <new>`, `delete <kit> [-y]`,
  `import <kit> <player>` (reads that player's main hand), `export <kit>
  <player> [-f]`, `cooldown <kit> <seconds>`. Tab completion suggests kit names,
  online players, flags and cooldown values for console senders.

## [1.8.5-alpha.23] - since 1.8.5-alpha.22 (2026-10-26)

### Added
- **Kits** (ui-other, new `Kits` module under `mechanics/features/kits`, `[kits]`
  in UI-Other.toml): named 27-slot item sets stored in the new SQLite table
  `kits` (slot-for-slot the shulker-box layout) and managed through dialog
  windows — `/ui kit give|create|rename|delete|import|export|list`.
  - `/ui kit give [-f]` opens a dialog with a kit name and an optional
    recipient (empty = yourself); a non-empty recipient requires
    `ui.command.kit.give.other` (error 002 otherwise). Without `-f` the kit
    lands in the top three inventory rows (slots 9–35) and fails with error 025
    naming the occupied slots; `-f` (`ui.command.kit.give.force`) overwrites
    them and reports the count + slot numbers.
  - `/ui kit create` — name + description (MiniMessage tags are stored raw and
    rendered in `/ui kit list`, while commands address kits by the tag-free
    plain name, case-insensitively; duplicates are rejected with error 023).
  - `/ui kit rename`, `/ui kit delete` (with a confirmation checkbox → error
    028 when unticked), `/ui kit import` (copies the shulker box from the main
    hand into the kit; the shulker stays untouched), `/ui kit export [-f]`
    (writes the kit into a shulker box placed in the main hand, `-f` overwrites
    the hand item).
  - `/ui kit list [page]` — clickable pagination (7 per page, `list_page_size`),
    each row shows the number, the rendered display name and the description.
  - New error codes 022 kit not found, 023 kit already exists, 024 no shulker in
    the main hand, 025 no space, 026 player not online, 027 invalid input,
    028 not confirmed, 029 empty kit, 030 empty shulker. All texts are bilingual
    (`messages.kits` RU / `messages_en.kits` EN).
  - Dialogs use `DialogAction.CLOSE` (no "Waiting for server…" screen after a
    click); failures are reported as command errors in chat.
  - Permissions (registered in code, default FALSE): `ui.command.kit`,
    `.kit.give`, `.kit.give.other`, `.kit.give.force`, `.kit.create`,
    `.kit.rename`, `.kit.delete`, `.kit.import`, `.kit.export`.

## [1.8.5-alpha.22] - since 1.8.5-alpha.21 (2026-10-26)

### Added
- **Protected scoreboard nickname** (ui-display / ui-other, `[scoreboard.nick]`
  in UI-Display.toml): new command `/ui scoreboardnick "<text>"` stores a
  player-defined nickname (MiniMessage allowed, e.g.
  `<gradient:#00AAFF:#FF55FF>Hero</gradient>`) that the scoreboard shows through
  the new `%player_scoreboard_nick%` placeholder — every player sees their own.
  `/ui scoreboardnick off` shows the real name again, `on` restores the stored
  nickname, no argument prints the current state; `ui.scoreboardnick.others`
  allows `<player> <text|on|off>` for others. The nickname is stored as typed in
  `player_settings` (two new migrated columns) and reused by PAPI as
  `%ui_player_scoreboard_nick%`.
- **Nickname forbidden-syntax filter** (`[scoreboard.nick.filter]`, default
  OFF): `blacklist` (block on ANY match) or `whitelist` (allow only when EVERY
  rule matches) over two rule arrays — `wildcard` (a plain word blocks a
  standalone word only; `test*`/`*test`/`*test*` anchor left/right/anywhere) and
  `regex` (Java patterns). Both length and filter run on the VISIBLE text only:
  MiniMessage tags are parsed away first, so `<red>nick` is checked as `nick`.
  New error codes: 019 forbidden syntax (names the rule that blocked it, or the
  whitelist rule it failed), 020 wrong length, 021 unparsable input
  (`%` placeholders and legacy `§` codes are rejected). Visible length limits
  (default 1–16) live in `min_length`/`max_length`.
- **Bypass permissions**: `ui.scoreboardnick.bypass.filter` (whole filter),
  `ui.scoreboardnick.bypass.wildcard`, `ui.scoreboardnick.bypass.regex`,
  `ui.scoreboardnick.bypass.length` (both ends),
  `ui.scoreboardnick.bypass.length.min`, `ui.scoreboardnick.bypass.length.max`,
  plus `ui.scoreboardnick.toggle` (on/off) and `ui.scoreboardnick.others`.
  All nickname messages are bilingual (`messages.scoreboard.nick` RU /
  `messages_en.scoreboard.nick` EN).

## [1.8.5-alpha.21] - since 1.8.5-alpha.20 (2026-10-26)

### Added
- **GSit `/spin` guard** (ui-guard, `[gsit_spin_guard]` in UI-Guard.toml):
  opt-in protection (`enabled`, default `false`) against the GSit
  version-mismatch bug that leaves a player invisible for everyone else after
  `/spin`. Two modes (`mode`, default `1`): mode 1 requires the new
  `ui.gsit.spin` permission (registered in code, default FALSE) and answers
  error 002 with the missing node otherwise; mode 2 disables the command for
  players with error 011. Both `/spin` and the GSit alias `/gspin` (including
  namespace-qualified forms) are intercepted before GSit runs; console and
  command blocks are untouched.

## [1.8.5-alpha.19] - since 1.8.5-alpha.18 (2026-10-23)

> **Alpha channel** — the meteor mechanic is alive again: meteors fall and spawn
> meteorite blocks in the normal world (and optionally in the space dimension).

### Fixed
- **Meteors never spawned anywhere: `space.meteor_space_only` redirected the whole
  mechanic into the void space dimension.** The key (default `true` since the space
  update) made both the scheduler and `/ui meteor spawn` target `ui_space`
  exclusively. `ui_space` is a void world with a single spawn platform, so
  `findSurfaceY` found no surface and aborted every spawn — while in the overworld
  the module just saw "no players in ui_space" and skipped silently. The redirect
  is removed: meteors use the configured worlds again, and `ui_space` is only used
  when it is listed there. The obsolete key is ignored and reported once at startup.
- **Even a started meteor aborted ~1 s before impact: `Particle.FLASH` was spawned
  without its required `Color` data.** `Particle.FLASH` carries
  `org.bukkit.Color` in Paper 26.3, so the data-less `spawnParticle` overload threw
  `missing required data class org.bukkit.Color` at ~70% of the fall. The animation
  catch removed the meteor and cancelled the task — no explosion, no blocks, ever.
  The impact flash call had the same bug and would have aborted the impact before
  the meteorite was built. Both calls now pass `Color.WHITE`.
- **The central ore was overwritten by the crater.** The impact carved the crater
  *after* placing the meteorite, so magma/obsidian/fire replaced the ore block in
  the middle of the structure. The crater is now carved first and the meteorite
  placed last, so the sphere and its ore always survive. The crater also works on
  the actual ground block now (it used to decorate the air block above the surface).
- **Meteors near the build limit could throw and die mid-air.** The start height
  (`surface + 80..120`) was not clamped to the world build limits, and the sphere /
  crater wrote blocks without a bounds check. Both are clamped now (the marker stays
  at `maxHeight - 1 - sphere_radius` so the whole display sphere is inside the
  world), and spawns with no headroom above the surface are skipped with a warning.
- **The fall chunk could unload mid-flight.** Nobody may be within entity-ticking
  distance of a meteor 30–120 blocks away: the BlockDisplay sphere froze in the sky
  and impact-time cleanup missed it. The fall column now holds a transient
  `addPluginChunkTicket` for the meteor's lifetime, released on impact/cleanup, and
  entity removal no longer skips displays whose chunk reports them invalid.
- **One bad cycle killed the meteor scheduler forever.** `rescheduleNext` ran after
  `spawnRandomMeteor()` without a guard, so any throw skipped the next schedule.
  The cycle is now try/catch/finally-scheduled, and meteor creation/scheduling is
  guarded (a failed constructor cleans up its own entities and chunk ticket).
- **`/ui meteor spawn` from the console did nothing when nobody was online.** A
  force spawn without players now uses the target world's spawn point, so admins can
  trigger and test the mechanic headlessly.

### Changed
- **`[meteor] worlds` (UI-World.toml, default `[]`).** New list of worlds meteors
  may fall in; an empty list keeps using the single `meteor.world` name. Add
  `"ui_space"` to also spawn meteors in the space dimension. Missing world names are
  logged; when the list is explicitly configured and none of its entries exist the
  mechanic stays idle instead of silently substituting another world. When
  `meteor.world` (the implicit single-world path) is wrong, the first loaded world
  is used with a warning.
- **Void worlds work now.** With no surface in the probe area (e.g. a really empty
  `ui_space`) the impact point falls back to the caller's height at a random point
  inside the spawn radius — never right at the player's feet. If the configured
  `meteor.height` window excludes existing terrain, that terrain is used with a
  warning instead of being mistaken for a void world.
- **`[meteor]` settings are validated now** (`meteor.enabled`, interval, radii,
  heights, sphere radius, explosion power, active cap, `worlds`, ...); previously
  none of the meteor keys were covered by `ConfigRules`. Runtime clamps were added
  for interval/count/radius/cap, and `display_blocks`/`core_ores` entries must be
  real block materials (a non-block material used to throw inside the task
  constructor).
- **`space.meteor_space_only` removed from the bundled UI-Shared.toml** and from the
  validation rules. Existing configs keep the stale key; it is ignored.
- **`/ui meteor` texts come from the config.** `[messages.meteor]` was declared but
  never read — the subcommand now resolves `usage`, `unknown_sub`, `invalid_count`,
  `module_disabled`, `module_not_init`, `spawned` and the new `spawn_failed` /
  `spawn_partial` from `configs/UI-World.toml`. `/ui meteor` also has tab completion
  (`spawn` + count suggestions).

## [1.8.5-alpha.18] - since 1.8.5-alpha.17 (2026-10-22)

> **Alpha channel** — multimeter interaction cleanup (SHIFT+RMB only) and the
> shared readout contract on top of `1.8.5-alpha.17`.

### Fixed
- **A successful reactor readout was followed by a false "nothing here" message.**
  `MultimeterListener` (UI-Other) was a plain `NORMAL`-priority listener, so it ran
  *before* the reactor/generator/sign readouts (`HIGH`), printed its own failure line on
  the clicked reactor block, and only then the reactor's `[CER]` data pack arrived — the
  player saw the parameters *and* "there is no data here". The generic reader is now a
  `HIGHEST` listener with `ignoreCancelled = true`: the subsystem that owns the block
  cancels the interaction first, so the fallback never speaks on top of a real readout.
  A shared per-click state (`MultimeterApi#markMeasured` / `#wasMeasured`) additionally
  covers the second `PlayerInteractEvent` of the same click (one per hand).
- **The two slightly different "not an energy block" lines are gone**
  (`No energy node at this block.`, `This block is not part of energy network.`) together
  with the silent special case for plain blast furnaces. Every unreadable block now gets
  the single standard error described below.

### Changed
- **The multimeter is a SHIFT+RMB tool.** A plain right-click no longer reads anything
  plugin-side: cables, batteries, junctions, particle-accelerator blocks, ender-chest
  integrity reports and the DFC control-panel signs all require SHIFT+RMB (the DFC sign
  used to intercept a plain RMB too, so the sign editor was unreachable). Plain RMB keeps
  the vanilla interaction — furnace GUI, sign editor, container, etc. The generic reader
  also now requires `RIGHT_CLICK_BLOCK` (a left-click with the meter no longer fired a
  readout).
- **Unified "can't measure" error:** `<plugin prefix> [METER] Can't measure parameters
  of this block.` (localizable as `messages/_en.structures.multimeter.cant_measure`,
  the `METER` tag word as `…multimeter.prefix` in `UI-Other.toml`).

### Added
- **`MultimeterApi` (UI-Core, `com.ultimateimprovements.util`)** — the single shared entry
  point of the tool:
  - `isMultimeter(ItemStack)` / `holdsMultimeter(Player)` — the PDC check that used to be
    duplicated in four places (generic reader, generator, CER, DFC listener);
  - `markMeasured(Player)` — a subsystem reports that it delivered the parameters;
  - `finishMeasurement(Player)` — the method the generic reader calls at the end: it
    checks whether any subsystem delivered a readout during this click and, if not, sends
    the standard `[METER]` error to the player (returns `true` when the data was already
    shown, so callers can branch on it).
  The generator readout, the CER readout and the DFC control-sign readout now mark their
  clicks as measured through this API.
- `MultimeterMessagesTest` guards the bundled RU/EN `structures.multimeter.*` texts and
  asserts that the composed error renders exactly as
  `[UI] [METER] Can't measure parameters of this block.` with the default prefix.

## [1.8.5-alpha.17] - since 1.8.5-alpha.16 (2026-10-22)

> **Alpha channel** — structure-assembly priority fix on top of `1.8.5-alpha.16`.

### Fixed
- **A partly built multi-block structure was mistaken for an adaptive single-block
  structure, so its real fix list was never shown.** The item-frame auto-detect ran the
  adaptive branches first: a frame attached to a **waxed copper bulb** went straight to the
  electric lamp (`LightManager.assemble`), a frame on a **waxed copper grate** to a battery,
  and only the leftovers reached the "closest structure + fixes" report. Both materials are
  ordinary cells of the shipped NBT templates — the Dark Fusion Reactor is built from
  **12 waxed copper bulbs**, **24 waxed chiseled copper** junctions and **9 waxed copper
  grates**, and two roof control bulbs stand directly on chiseled copper — so a frame hung
  on a DFC control bulb of an incomplete/incorrect reactor answered
  "A light structure needs more than one block: at least 1 waxed copper bulb and 1 waxed
  chiseled copper junction!" (or even assembled a lamp out of the reactor's own blocks).
  The DFC could therefore not be assembled through its trigger frame once anything was
  wrong with the build: the diagnostics that say "place waxed copper bulb at x y z" were
  unreachable.
  The assembler now runs the **full template check before any adaptive branch**:
  `StructureTemplate.findOwningCandidate` finds the template whose solid body contains the
  clicked block (candidate centers are derived from that template's solid cells, and the
  clicked block must be one of the template's materials, so a bulb costs 13 volume checks
  instead of a brute-force radius scan), and when at least `CLAIM_MIN_SOLID_PERCENT`
  (**25%**) of that template's solid cells are already built, `claimsFrame` treats the
  click as an assembly attempt of the structure. Complete builds still assemble through the
  unchanged exact-match path; an incomplete one answers with the existing localized
  "Closest structure: <name> — NN% match" line plus the concrete
  place / break / replace list. The report is now one shared helper
  (`ReactorListener#reportClosestStructure`), used by the claim path and by the final
  not-recognized fallback. Standalone lamps, batteries, magnets and generators keep
  assembling exactly as before (a lone lamp covers under 7% of any template body, well
  below the claim threshold). A structure with less than a quarter of its body placed still
  falls through to the adaptive interpretation — build more of it, or hang the frame on a
  non-trigger block (e.g. the reactor case glass), to get the closest-structure report.

### Added
- `MatchResult` now carries the solid-cell census (`solidCells` / `solidMismatches`) and
  `solidPercent()` — the share of the structure's BODY that already stands in the world.
  The old air-inclusive `percent()` cannot tell "the reactor is 96% built" from "empty
  field with a lamp", because a sparse template "matches" nearly all of its air cells.
- `StructureTemplate.findOwningCandidate(...)` / `claimsFrame(...)` and
  `StructureAssemblyClaimTest` (dynamic-proxy `World`/`Block` over the real bundled NBT
  templates): a half-built DFC claims both a bulb frame and a grate frame, a complete DFC
  claims, a standalone lamp and a lodestone (magnet) trigger do not, plus the 25% boundary.

## [1.8.5-alpha.16] - since 1.8.5-alpha.15 (2026-10-22)

> **Alpha channel** — compact nuclear reactor output fix on top of `1.8.5-alpha.15`.

### Fixed
- **The compact nuclear reactor (CER) could not power a consumer directly.**
  Every consumer of the energy network (electrical lamp, electric furnace, particle
  accelerator, DFC case junctions) **pulls** energy, and only a node that stores energy can
  be pulled from. `EnergyFlow.push` settles energy at **batteries only**, and the reactor had
  no storage of its own — so on a battery-less network the space gate saw "no room" and
  switched the reactor off (and a forced run would still report `OUTPUT_BLOCKED`). A battery
  in the network hid the problem: the reactor charged it and consumers drained it. The coal
  generator never had the bug because its surplus goes into its own `GENERATOR`-typed buffer.
  The reactor now has the same kind of **output buffer on its bottom copper port**
  (`NuclearReactorManager#ensureOutputNode`): the network is offered the output first
  (batteries), and whatever it cannot take stays on the port, where any consumer pulling
  through the cable drains it — the reactor feeds lamps and machines directly, with or without
  a battery.
  - The port is safe as a storage node: `nuclearreactor.nbt` has exactly one waxed chiseled
    copper cell (the bottom-center port), a network leaf whose only exposed face is the bottom
    one where the cable attaches — it never routes energy between two cable runs. A
    player-placed port (or one rebuilt from its `cable` marker row after a restart) starts as a
    plain `CABLE` node, so the type is re-asserted on every pass; the node is RAM-only, exactly
    like the generator's buffer.
  - The output gate opens while the network **or** the reactor's own buffer can take a full
    production pass (a full pass is required on both sides, so a nearly full battery can no
    longer accept a few volts while the rest of the pass is destroyed on a full buffer), and
    the overflow is accounted as accepted energy, so the fuel countdown stays proportional to
    what was produced.
  - A partial acceptance no longer rounds the fuel burn down to zero ticks (a nearly full
    network — or now a nearly full buffer — accepting only a few ⚡ used to produce them
    without spending any fuel).
  - A dismantled or detonated reactor releases its buffer: explosions never fire
    `BlockBreakEvent`, so the charge used to survive a detonation and would be inherited by a
    rebuilt reactor. The port node is drained and either reverted to a plain cable (the copper
    block still stands) or removed with its registry row.
- **Multimeter `[CER]` readout** now includes the output buffer line
  (`Buffer: n/max ⚡`), so the state behind a dark lamp is visible; the generic multimeter on
  the bottom copper port also shows a `Buffer:` line for a storage-typed junction, and the
  `OUTPUT_BLOCKED` default text now mentions the buffer.

### Added
- `nuclear_reactor.buffer_capacity` config key (UI-MBS.toml, default **2000 ⚡**, minimum 1) —
  the reactor's own leftover output buffer, the counterpart of
  `energy.generator.buffer_capacity`. It is what a direct reactor → consumer setup runs on;
  the reactor switches itself off while both the batteries and this buffer are full.

## [1.8.5-alpha.15] - since 1.8.5-alpha.14 (2026-10-22)

> **Alpha channel** — multi-block structure assembly occupancy fix on top of `1.8.5-alpha.14`.

### Fixed
- **A structure standing next to another one was reported as "already active at this place".**
  The listener looked for the first NBT template match within a 5-block radius and then asked the
  manager whether a structure exists at that center — so a second, separate build placed NEARBY
  (not touching) was rejected: the scan found the OLD build's matching volume first. Assembly now
  resolves the position of the clicked frame itself:
  - a candidate is accepted only when its volume does not intersect any assembled structure, and the
    conflict test is a per-coordinate (X/Y/Z) box comparison against the registered structures'
    volumes — no radius/distance anywhere (`StructureTemplate#overlapsVolume`).
    A structure with a gap — or even one touching the other's face without sharing cells — is free;
    a structure that would stand inside another one is refused.
  - when every exact match is already assembled, the position is resolved through the block the frame
    is actually attached to (`StructureTemplate#isSolidCellAt`), so the clicked frame still reports /
    toggles only the structure it belongs to.
- **Assembly refusals lost the UI prefix and used a hardcoded structure name.** "Already assembled"
  refusals now carry the global `[UI]` prefix and the localized structure display name
  (`messages.structures.structure_already_assembled` / `structure_overlap` with `%structure%` and
  `%existing%`), so the message no longer hardcodes "nuclear reactor". The same prefix was added to
  the battery / lamp / lightning / magnet / generator refusals and to the DFC duplicate-assembly check.

### Added
- Occupancy regression tests (`StructureVolumeOverlapTest`): nearby reactors (1-block gap and
  face-touching layouts) are free, the same or overlapping cells and a reactor inside the fusion
  reactor volume are conflicts, and the solid-cell frame lookup is locked down.

## [1.8.5-alpha.14] - since 1.8.5-alpha.13 (2026-10-22)

> **Alpha channel** — the unfinished multiblock lamp is replaced by the adaptive
> electric light structure on top of `1.8.5-alpha.13`.

### Added
- **Multiblock electric lamp (adaptive light structure).** The old
  `LightManager` is gone; the lamp is now a proper adaptive multiblock in the
  energy network:
  - **Assembly** — a one-shot item frame on a **waxed copper bulb** assembles
    the whole connected component of **waxed copper bulbs** and **waxed
    chiseled copper** blocks into one structure (flood fill over both
    materials, chunks are never force-loaded). A valid structure has more than
    one block in total, at least **one bulb** and at least **one junction**;
    the frame breaks and drops after a successful assembly, an invalid attempt
    leaves it intact and explains what is missing.
  - **Energy** — every lamp consumes **1 ⚡/s**, so the structure consumes
    `lamps ⚡/s`. The local buffer holds **5 × lamps ⚡** (five seconds of
    autonomy). The structure refills the buffer from the cable network through
    its junction ports whenever the reserve can no longer cover the next second
    (chiseled copper is the `CABLE` node of the network), and goes dark when the
    network cannot deliver. The drained amount is accounted **gross**
    (`EnergyFlow.pullGross`): the structure stores exactly the energy the
    network gave up, so a far-away battery does not make a lamp cost more than
    its advertised 1 ⚡/s (plain `pull` keeps its distance-based wire loss for
    every other consumer). Nothing is consumed while the lamps are off.
  - **Redstone** — **every** junction block of the structure must be powered
    (directly or indirectly). One unpowered junction switches the whole
    structure off; no energy is spent and the buffer is kept, so restoring the
    signal relights the lamps immediately. A redstone component event next to a
    structure block is applied at once through the new `LightRedstoneListener`
    where the server reports one (dust/plate circuits); a lever or torch
    attached to a junction is picked up by the one-second energy tick. The
    copper bulb's own `powered` property is normalised while the structure
    drives its `lit` state (a copper bulb is a redstone toggle block, the
    manager has to stay authoritative).
  - **Persistence** — only the bulbs get `light` rows in
    `structure_markers`; the junctions keep their own `cable` rows (a junction
    that appeared without our place event gets one), otherwise the energy
    network would lose those nodes on the next restart. The light caches are
    world-aware, a rebuild never purges rows it could not verify (late world
    load / unloaded chunks) and drops rows whose block is gone. Breaking any
    block of the structure dismantles it; placing a bulb/junction against an
    assembled structure joins it, and a block that bridges two structures
    merges them (buffers are summed and clamped to the new capacity).
  - **Caveat** — a fixture touching a longer chiseled-copper run absorbs that
    whole run as junctions (they are all structure members and all must be
    powered), so connect the grid to the fixture with lightning-rod cable.

### Changed
- **The light manager now runs once per second** instead of every tick
  (`UIEnergy` schedules it at 20 ticks) and is shut down cleanly: disabling or
  soft-reloading UI-Energy turns the burning lamps off instead of leaving the
  world with lit bulbs and no manager.

### Removed
- The unfinished lamp code: the unreachable `REDSTONE_LAMP` frame branch
  (the manager only ever looked at waxed copper bulbs), the per-block
  `power × 2` buffer, the `isBlockPowered()` polling of bulbs (now the
  junctions are polled), the per-structure `StructureMarker.place()` storm and
  the unused 1-tick lighting queue.

## [1.8.5-alpha.13] - since 1.8.5-alpha.12 (2026-10-21)

> **Alpha channel** — behaviour fix for the sculk wither on top of `1.8.5-alpha.12`.

### Fixed
- **Sculk wither showed the icon but dealt no damage.** The vein and block
  rules applied wither I for one second (20 ticks). Vanilla only applies the
  wither effect when the **remaining** duration is a multiple of
  `40 >> amplifier`, and a 20-tick instance never reaches that remainder, so
  the debuff was purely cosmetic. The wither rules now default to
  `duration_ticks = 40` (2 s), and the module lifts any too-short duration of a
  duration-remainder effect (wither, poison, regeneration) to one full interval
  and logs it — an existing `configs/UI-World.toml` with `duration_ticks = 20`
  therefore starts hurting after the update without editing the file. Effects
  that tick continuously (slowness, mining fatigue) are untouched.

## [1.8.5-alpha.12] - since 1.8.5-alpha.11 (2026-10-21)

> **Alpha channel** — permission fix for the sculk contact hazards on top of `1.8.5-alpha.11`.

### Fixed
- **The sculk hazard bypass was effectively on for every admin.**
  `ui.sculk.hazards.bypass` was checked with `Player#hasPermission`, which also
  answers `true` for a wildcard grant — `*` or `ui.*`, the normal LuckPerms
  setup for operators and staff — so the player testing the mechanic was
  immune and the hazards looked broken. Immunity now requires an **explicit**
  grant of that exact node: the new `Permissions.isExplicitlyGranted` combines
  `Permissible#isPermissionSet` (exact node only, wildcards excluded) with
  `hasPermission`. OP alone and wildcards no longer count, and the immunity log
  line plus the `At you:` line of `/ui sculk status` now say "granted
  explicitly".

## [1.8.5-alpha.11] - since 1.8.5-alpha.10 (2026-10-21)

> **Alpha channel** — bugfix for the sculk contact hazards on top of `1.8.5-alpha.10`.

### Fixed
- **Sculk hazards could silently do nothing.** Three failure modes of the
  `SculkHazards` module are now covered:
  - a live `configs/UI-World.toml` without `[sculk.hazards]` used to switch the
    whole module off with a single console warning (the in-memory repair only
    rewrites the file, so any hand-edited or partially written copy could hit
    this). The module now falls back to the bundled `UI-World.toml` defaults,
    keeps running and logs one actionable warning instead of going dark;
  - a player holding the bypass node — including through a wildcard grant such
    as `ui.*` or `*`, which matches `ui.sculk.hazards.bypass` too — was skipped
    without any trace, which looks exactly like "the effects are broken". The
    skip is now logged once per player (`[SCULK] Hazards: <player> is immune
    (<node>)`), and `/ui sculk status` reports the flag live;
  - `/ui sculk reload`-style reloads could leave the timer stopped if the
    previous task had been cancelled; the timer is now (re)started whenever it
    is missing.
- **`/ui sculk status` now shows the player's own evaluation** — the block at
  the feet, the block below, the gamemode, the bypass flag and the rules that
  match right now (`matched: vein, block` / `(none)`), so a "nothing happens"
  report can be told apart from a config, permission or geometry problem in one
  look.

### Added
- `radius` (per hazard rule, `[sculk.hazards.<rule>]`, default `0`, clamped to
  0..4) — proximity instead of strict contact: with `radius = 1..4` a rule also
  fires when a matching block is inside a cube of that size around the player
  (nearest block wins, `offset` is ignored). At `0` the behaviour is unchanged:
  only the block selected by `offset` counts. Every pulse scans
  `(2*radius+1)^3` blocks per player per rule, so 1-2 is the sensible range.

## [1.8.5-alpha.10] - since 1.8.5-alpha.9 (2026-10-21)

> **Alpha channel** — performance fix on top of `1.8.5-alpha.9`.

### Changed
- **DFC fuel checks no longer take a block-entity snapshot.** `ReactorFuel`
  read both fuel barrels through `Block#getState()`, which serializes and
  re-deserializes the barrel NBT on every call (`saveWithFullMetadata` +
  `loadStatic`). The heat check, `isHeating()` and the Fuel sign asked for it
  several times per tick, which made `hasBarrelFuel` the single largest
  consumer of the server tick in the profiler (≈4.6 ms + ≈1.7 ms of
  `isHeating`). Barrels are now read through `Block#getState(false)` (live
  state, no snapshot — the returned inventory is still the real one), only
  for `Material.BARREL` blocks, and the answer is cached for 10 ticks
  (dropped immediately after a fuel unit is consumed). `ensureNamed` reads
  the live custom name and only builds a snapshot when the name actually has
  to be written; the fusion floor barrel uses the live state too.
- **The rotating structure audit no longer parses strings per cell.** The
  tracker mirrors its template index into flat int/category/material arrays,
  so a cell check is three int reads plus one block lookup instead of a
  `String#split`, three `Integer#parseInt` and a `"dx,dy,dz"` concat +
  HashMap lookup for the expected material. The ignored-cell set is fetched
  once per pass instead of once per cell.
- **Reactor visuals are gated by nearby players.** `ReactorShield.tickParticles`
  and `ReactorDisplay.tickVisual` return immediately when no player is within
  `reactor.particle_view_distance` — vanilla drops those particle packets for
  everyone else anyway, so an unvisited reactor no longer spends ~1 ms/tick
  spawning particles and ambient sounds.
- **Smaller hot-path cleanups:** bulb power checks use `World#getBlockAt` with
  integer offsets instead of a `Location` clone per lamp, and the core
  radiation scan iterates the online players directly instead of copying them
  into an array every tick.

### Added
- `reactor.particle_view_distance` (UI-MBS.toml, default 32.0) — radius of the
  reactor visual gate (0 = always spawn).

## [1.8.5-alpha.9] - since 1.8.5-alpha.8 (2026-10-21)

> **Alpha channel** — new feature on top of `1.8.5-alpha.8`.

### Added
- **Sculk contact hazards** — the `SculkHazards` module (UI-World) makes the
  grown sculk dangerous to walk on. Every second (`[sculk.hazards]
  interval_ticks`, 20 ticks) the pulse inspects the block under the player and
  applies the matching debuff, refreshing it for as long as the player stays
  there:
  - **sculk vein** → wither I for 1 s (`offset = 0`: veins have no collision,
    the player stands inside their block);
  - **sculk block** → wither I for 1 s (`offset = -1`: the player stands on top
    of it, i.e. occupies the block above);
  - **sculk shrieker** → evoker fangs summoned at the centre of the shrieker's
    block — the fangs have no owner, so they damage the player standing on the
    half-block (and every mob in the hitbox);
  - **sculk sensor / calibrated sculk sensor** → slowness 255 for 1 s
    (`offset = 0`: the sensor is half a block tall);
  - **sculk catalyst** → mining fatigue 255 for 1 s (`offset = -1`).
  Every rule has its own table (`[sculk.hazards.vein|block|shrieker|sensor|
  catalyst]`) with `enabled`, `blocks`, `offset`, `effect`, `duration_ticks`,
  `amplifier`, `particles`/`ambient`/`icon` — or `fangs`, `fangs_count`,
  `fangs_attack_delay_ticks` instead of an effect. Creative and spectator
  players are skipped, `ui.sculk.hazards.bypass` grants immunity, and
  `use_growth_world_filter = true` makes the hazards follow the
  `[sculk.worlds]` filter. The module is independent of
  `/ui sculk start|stop`; `/ui sculk status` now lists the active rules.

## [1.8.5-alpha.8] - since 1.8.5-alpha.7 (2026-10-21)

> **Alpha channel** — behavior change on top of `1.8.5-alpha.7`.

### Changed
- **Every pulse starts the bloom from a random one of the six face-adjacent
  blocks** — no pre-checks at all. A solid neighbour simply wastes that pulse
  (vanilla cannot place a sculk vein inside a solid block), so a walled-in
  catalyst never spreads, by design. A catalyst with an air/water face above a
  replaceable surface starts growing within a few pulses, because the random
  pick eventually lands on a valid face every second.

### Removed
- `warn_no_origin` and the no-origin console warning — with the random pick
  there is no "no origin" state any more; every catalyst always has six
  candidates.

## [1.8.5-alpha.7] - since 1.8.5-alpha.6 (2026-10-21)

> **Alpha channel** — behavior change on top of `1.8.5-alpha.6`.

### Changed
- **The bloom origin is now looked up only in the six face-adjacent blocks of
  the catalyst** — the previous build searched a radius around it. A neighbour
  qualifies only when it is air/water (a space where the vanilla charge can
  place sculk veins) and has a valid substrate on one of its own six faces: a
  `#minecraft:sculk_replaceable` block (fresh sculk seed) or an existing sculk
  block. The first qualifying neighbour is used, preferring a replaceable
  substrate over existing sculk and a substrate directly below. If none of the
  six neighbours qualifies, the catalyst is ignored — there is nowhere for the
  infection to start from.

### Added
- `warn_no_origin` (default `false`) — when enabled, a catalyst without a
  valid origin logs one actionable warning (once per catalyst) instead of
  being silently ignored. The warning is off by default to avoid console spam.

### Removed
- `bloom_origin_radius` — superseded by the fixed six-neighbour lookup. The key
  left in an existing config file is harmless and ignored.

## [1.8.5-alpha.6] - since 1.8.5-alpha.5 (2026-10-21)

> **Alpha channel** — bug-fix build on top of `1.8.5-alpha.5`.

### Fixed
- **A freshly placed sculk catalyst never spread** — the bloom was started at
  the catalyst block itself. A vanilla sculk charge can only grow from an
  air/water block space where a sculk vein can attach to a
  `#minecraft:sculk_replaceable` surface: the solid catalyst block is not such
  a space, and the default sculk behaviour on a non-sculk block neither grows
  veins nor converts anything, so every pulse was wasted (this also matches the
  vanilla rule that a lone catalyst in plain terrain does not spread on its
  own). The manager now searches for an air/water cell directly above a
  replaceable surface (or an existing sculk block) within
  `bloom_origin_radius` — new key, default 2, clamped to 1..8 — and starts the
  bloom from that cell, exactly like a mob death at that spot. A catalyst with
  no such surface within range now logs one actionable warning (once per
  catalyst) instead of silently doing nothing.
- `/ui sculk status` now also shows the origin search radius in the pulse line.

## [1.8.5-alpha.5] - since 1.8.5-alpha.4 (2026-10-21)

> **Alpha channel** — control surface for the sculk growth on top of `1.8.5-alpha.4`.

### Added
- **World filter for the sculk growth** — the new `[sculk.worlds]` section has
  an independently switchable whitelist and blacklist that may be enabled at
  the same time: the whitelist (when on) restricts growth to its worlds, then
  the blacklist (when on) removes worlds from the remaining set, so the
  blacklist always wins. Names are case-insensitive server world names
  (`world`, `world_nether`, ...). Catalysts in filtered-out worlds are not even
  registered, so they cost nothing; changing the filter and running `/ui
  reload` rebuilds the registry from the loaded chunks. An enabled-but-empty
  whitelist means "no growth anywhere", which is the safe way to scope the
  mechanic to one world before enabling it.
- **`/ui sculk status`** — prints the effective state (config master switch AND
  the runtime switch), how many catalysts are active right now (loaded chunk,
  valid block, allowed world) versus how many are tracked in total, the world
  filter in effect, and the pulse settings (interval, charge, per-pulse cap,
  MSPT gate).
- **`/ui sculk start|stop`** — turns the growth on/off at runtime and writes the
  switch to the `ui_state` table (`namespace = sculk`, `key = growth_enabled`),
  so it survives restarts. The config `[sculk] enabled` key remains the master
  switch and cannot be overridden by the command; `start` refuses to run while
  the master switch is off. If the database is unavailable the command still
  changes the in-memory state and says so instead of pretending it was saved.
- **Separate permissions** — `ui.command.sculk.status` (read-only),
  `ui.command.sculk.start` and `ui.command.sculk.stop`, so staff can watch the
  infection without being allowed to pause it (or the reverse). All three are
  registered in `Permissions` with default FALSE; tab-completion only offers
  the actions the sender may run.

## [1.8.5-alpha.4] - since 1.8.5-alpha.3 (2026-10-21)

> **Alpha channel** — new mechanic on top of `1.8.5-alpha.3`.

### Added
- **Infinitely growing sculk** — a sculk catalyst in vanilla only blooms when
  a mob dies nearby, because the death's XP becomes the bloom "charge" of its
  `SculkSpreader`; without deaths the patch stops growing. The new
  **SculkGrowth** module (UI-World) pulses every loaded catalyst on its own
  cooldown (`interval_ticks`, 20 = 1 s) through Paper's
  `SculkCatalyst#bloom(Block, int)` API, adding `charge_per_pulse` (default 10)
  each time. The spread itself is the real vanilla mechanic, not an emulation:
  only blocks from `#minecraft:sculk_replaceable` (stone, deepslate, dirt,
  gravel, sand, ...) are converted, sculk veins grow on surfaces, shriekers
  appear occasionally, and the vanilla sound/particles play. Ores, containers,
  tile entities and builds of other materials stay untouched. Because charge
  is never allowed to run out, the patch expands without a limit — it spreads
  like a virus.
- Catalysts are discovered automatically: loaded chunks are scanned for
  catalyst tile entities on chunk load and once at startup, player-placed
  catalysts are tracked from `BlockPlaceEvent`, broken ones are pruned. Only
  loaded chunks are processed (no force-loading), at most
  `max_catalysts_per_pulse` (default 32) catalysts bloom per pulse in a
  round-robin, and a pulse is skipped while the average tick time exceeds
  `max_mspt` (default 50 ms) — a TPS guard for worlds with hundreds of
  catalysts. Settings live in the new `[sculk]` section of
  `configs/UI-World.toml`.

### Fixed
- **Built JARs advertised a stale plugin version** — `processResources` expands
  `${project.version}` into `paper-plugin.yml`, but Gradle did not treat the
  version as an input of that task, so after a version-only bump the task was
  considered up-to-date and every jar kept the version of the last full
  rebuild (`1.8.4-alpha.2` through the whole `1.8.5-alpha.x` line). The version
  is now an explicit `processResources` input, so each release embeds the
  version it is built as.

## [1.8.5-alpha.3] - since 1.8.5-alpha.2 (2026-10-21)

> **Alpha channel** — bug-fix build on top of `1.8.5-alpha.2`.

### Fixed
- **The generator left its trigger frame behind** — assembling the blast
  furnace generator registered the structure but never touched the item
  frame, so the frame (and any item inside it) stayed on top of the furnace
  instead of breaking and dropping. Every other structure already consumes
  its one-shot trigger frame (battery, lamp, lightning, DFC, CER). The frame
  is now removed after a successful assembly and drops as an item frame —
  `GLOW_ITEM_FRAME` for glow frames — together with the displayed item.
  `GeneratorManager.assembleFromFrame` takes the frame reference from
  `ReactorListener`, so no coordinate guessing is involved.
- **Battery charge of a late-loaded world was never restored (and its rows
  were wiped)** — the energy rewrite deleted the WHOLE `energy_storage`
  table and re-inserted only what the currently loaded worlds reported, so a
  battery in a world loaded later (Multiverse, delayed world load) lost its
  saved charge within one save interval (10 s). The rewrite is now scoped to
  the UIDs of the worlds loaded at that moment; rows of other worlds survive.
  In addition, stored energy is restored for the pools that a rebuild
  actually created (`BatteryManager.rebuildFromMarkers` →
  `EnergyPersistence.load(Collection<BatteryPool>)`), so a world that loads
  after startup gets its batteries back instead of starting empty, while
  already running batteries are never rolled back to an older DB snapshot by
  the 5/30/120 s rebuild passes.

## [1.8.5-alpha.2] - since 1.8.5-alpha.1 (2026-10-21)

> **Alpha channel** — bug-fix build on top of `1.8.5-alpha.1`.

### Fixed
- **A battery multiblock now really is ONE battery** — every copper-grate
  block kept its own private charge (`CableNode.energy`), so charging one
  face filled only the blocks the traversal happened to reach and the
  multimeter showed a different value on every block; the far side of the
  same structure looked empty and refused to give energy. The cluster now
  owns a single `BatteryPool` (new class in UI-Energy) and every block's
  network node delegates its get/add/remove/set calls to that one instance:
  charge through any face = the whole structure charges, discharge through
  any face = the same reserve is drained, and the tooltip is identical on
  every block. Capacity is still `energy.battery.max_energy × blocks`, but
  as one shared cap instead of `blocks` independent caps.
- **Energy reached through a battery counted once per block** — the
  availability/space checks summed the same reserve for every block of the
  cluster (a 20-block battery with 100 000 ⚡ could "pay" 2 000 000 ⚡), and
  the balancer treated the blocks of one structure as separate batteries.
  Traversals now deduplicate by pool (identity), the pool is settled once,
  and a battery reached from the far side of the cluster is still walked
  through so cables behind it stay reachable.
- **Balancing mixed-size batteries destroyed charge** — the pass equalized
  absolute values, so a 100-block battery and a single-block one "leveled"
  to the same number of joules and the large one was emptied almost to
  zero. Balancing now targets the same CHARGE PERCENTAGE for every storage
  unit, capped per unit by `energy.balancer.max_transfer`.
- **Stored energy could be lost on a delayed rebuild** — `BatteryManager`
  recreated clusters (and now their pools) on every world-load/delayed
  rebuild pass without carrying the charge over. The pool object is reused
  for a surviving cluster UUID, so the scheduled rebuilds at 5/30/120 s
  after startup no longer wipe a charged battery.
- **Merging two clusters threw one charge away** — placing a block that
  bridges two assembled batteries now adds both pools and clamps to the new
  capacity, so no energy disappears in the merge.
- **Legacy saved energy is migrated, not dropped** — the per-block
  `energy_storage` rows written by previous builds are summed per cluster on
  load (the old per-block values were the cluster's split charge), and new
  saves write one row per storage unit instead of duplicating the total on
  every block.

## [1.8.5-alpha.1] - since 1.8.3-release.1 (2026-10-21)

> **Alpha channel** — first 1.8.5 build. Everything below landed after
> `1.8.3-release.1` (the whole 1.8.4 dev line): batteries as multi-block
> structures, the compact nuclear reactor with its thermal model, the
> datapack language variants, and the fixes on top. In-game verification of
> the newest features is still pending.

### Added
- **Batteries are real multi-block structures (UI-Energy + UI-Other)** — a
  waxed copper grate is now inert on its own: placing one creates no network
  node, no storage and no marker. A battery is assembled like the magnet — put
  a one-shot item frame on any grate and every copper grate connected to it
  becomes **one adaptive battery**: capacity `energy.battery.max_energy ×
  blocks` (100 000 ⚡ per block), the blocks share one charge pool and one
  operating mode. A redstone pulse on **any** block of the cluster cycles
  Charge → Charge & Discharge → Discharge (rising edge, so a lever held on does
  not keep flipping); the mode is persisted in the new `battery_modes` table.
  The multimeter reads the cluster's energy/capacity, block count and mode.
- **Compact nuclear reactor (UI-MBS + UI-Energy)** — a 3×3×3 multi-block
  energy generator (`nuclearreactor.nbt`). Assemble it with an item frame on a
  top corner (so the top-center barrel stays reachable), put emeralds and ice
  into that barrel, power the reinforced deepslate center with redstone (a
  lever on the barrel top powers the adjacent center — glass cannot hold a
  lever), and connect a cable under the bottom waxed chiseled copper port. It
  burns 1 emerald per 10 seconds and pushes 1000 ⚡/s into the network; fuel is
  spent only while the structure is intact, the center is powered, a cable is
  connected and the network actually accepts the energy (partial acceptance
  burns proportionally less).
- **CER thermal model, coolant and meltdown (UI-Energy + UI-MBS)** — the
  reactor now has a temperature in `[biome floor .. 1024]`. The floor is rolled
  at assembly from the build-site biome temperature (same formula as the DFC)
  and the passive cooling is scaled by the biome humidity. A running reactor
  heats to 512° at 20°/s with passive cooling disabled, then holds the point
  and drains the cooling buffer (1% per 8s); without coolant it keeps heating
  to 1024°, the center block turns into lava and a 10-second detonation
  countdown starts. Putting reinforced deepslate back into the center in time
  cancels the blast and resets the reactor to 512°; otherwise a charged
  creeper with explosion radius 5 detonates instantly. The barrel now also
  accepts ice — consumed automatically 1 block/s while the buffer is below
  100%, plain ice 1%, packed ice 2%, blue ice 3%. A stopped reactor passively
  cools at 1°/s × humidity down to its biome floor, and a restored coolant
  buffer pulls a running reactor back to 512°. Threshold particles (signal
  smoke above 640°, large smoke above 860°, lava sparks above 960°) and
  structure alerts (damage / restored / failure / meltdown / detonation
  prevented) are broadcast within 30 blocks. Breaking the redstone center
  detonates the reactor; breaking every template block dismantles it; any
  other break flips the structure into the damaged state until it is fully
  repaired. All state (temperature, limits, cooling, drain progress, meltdown
  timer, fuel, damage flag) persists per anchor in the new
  `nuclear_reactors` table, so a world can host any number of reactors.
  Configured in UI-MBS.toml `[nuclear_reactor]` (`heat_rate`, `work_temp`,
  `max_temp`, `passive_cool_*`, `temp_limit_*`, `cooling_*`, `meltdown_seconds`,
  `explosion_power`, `alert_radius` on top of the previous keys). The trigger
  item frame is consumed on assembly and dropped back (glow frames keep their
  type); SHIFT+RMB with the multimeter on any reactor block shows the `[CER]`
  data readout (temperature, cooling, meltdown countdown), and without a
  multimeter the player is asked to get one.
- **CER structure audit and meltdown escape hatch (UI-Energy)** — the reactor
  is now watched by a DFC-style rotating audit: 9 of the 27 template cells are
  re-read per second (`nuclear_reactor.audit_cells_per_second`, 27 = full check
  each pass), so bypasses that never fire `BlockBreakEvent` — explosions,
  pistons, plugin `setType` — flip the reactor into the damaged state, restore
  it, or dismantle it with the failure alert once every block is gone; player
  breaks/places still update the cache instantly. Sealing the meltdown lava
  with **any block other than reinforced deepslate** cancels the blast (the
  same "detonation prevented" alert) and dismantles the reactor, which can be
  rebuilt afterwards once the reinforced deepslate is back in the center.
- **NBT templates in the newer palette format** — `StructureTemplate` now
  accepts a palette `id` key as a fallback for the vanilla `Name`, so
  structure files exported by recent game versions load without a manual
  conversion step.

### Changed
- **Datapack ships in two languages (UI-Datapack)** — the bundled pack is now
  built twice: `UI-Datapack-en` and `UI-Datapack-ru`. The content is identical
  (enchantments, advancements, recipes, structures, worldgen); only the display
  names and descriptions are translated. The new `datapack.lang` key in
  `UI-Datapack.toml` (`"en"`, `"ru"` or `"auto"` — follows `messages.lang`)
  selects which variant the bootstrapper extracts into
  `plugins/UltimateImprovements/datapack/` and registers before the worlds load;
  stale variants are deleted, so the pack is never registered twice. Switching
  the language requires a restart (pack discovery happens at startup), and the
  active variant is visible in `/datapack list` and the startup log.
- **CER balance and heat visuals (UI-Energy + UI-MBS)** — the compact reactor
  now pushes **100 ⚡/s** instead of 1000 (UI-MBS.toml
  `nuclear_reactor.energy_per_second`, fallback updated) and the coal
  generator runs at **10 ⚡/s** (`energy.generator.fuel_burn_ticks` 100 → 200:
  one fuel item still yields 100 ⚡ but burns for 10 s). Overheat particles
  emit **8** particles per stage instead of 4/4/2 and use an explicit
  **0.1** speed, so the plume no longer looks like a fast jet.
- **CER network gate moved before the redstone gate (UI-Energy)** — the
  reactor checks the network for free storage **first**
  (`EnergyFlow.hasSpace`) and reports `OUTPUT_BLOCKED` ("network is full —
  the reactor is switched off") without touching fuel or the redstone state;
  the redstone gate on the center block is now the second check. A saturated
  network therefore stops the reactor (no fuel burn, passive cooldown) and it
  restarts automatically once a battery has room again.

### Fixed
- **Battery modes no longer flip on their own while charging** — the mode was
  polled from `Block#isBlockPowered()` / `isBlockIndirectlyPowered()` with a
  rotating per-tick scan, so indirect/weak power from neighbouring circuits
  looked like a new rising edge and the cluster cycled Charge → Both →
  Discharge on every charge cycle (with a chat message each time). Mode
  cycling is now driven by the real `BlockRedstoneEvent` of the redstone
  component next to the battery (lever, button, dust, torch, plate): only a
  genuine 0 → &gt;0 edge counts, and a 10-tick per-cluster debounce collapses
  the many events of one dust line into a single cycle. Nothing else can
  change the mode.
- **Structures vanished from the DB after every restart** — `purgeOrphaned`
  was called by the battery, lamp and magnet managers with only *their own*
  UUID set, so each startup deleted the markers of every other structure type
  (cables, generators, reactors, magnets, lamps) from `structure_markers` and,
  through the chunk-tracker rewrite, dropped their force-loaded chunks. The
  purge is now scoped to one marker type (`purgeOrphaned(type, uuids)`), so a
  battery rebuild no longer wipes the cables or the reactor.
- **A bloated config file stalled the whole server startup** — a runaway
  writer could grow a TOML (observed: 9 MB) and toml4j ground through it on
  the main thread for minutes. Every config read (salvage health check +
  per-addon load) now runs under `config.read_timeout_sec` (new key in
  UI-Core.toml `[config]`, default 5s, clamp 1..300): a read that exceeds
  the budget is abandoned on a daemon worker, the file is treated as
  broken — backed up as `UI-<Addon>-broken-<N>.toml` and regenerated from
  the bundled template — and startup proceeds. The first read of
  UI-Core.toml itself always uses the built-in 5s default (the configured
  value applies from that file onwards, including `/ui reload`).
- **Energy never flowed in a generator → wires → consumer network without
  a battery** — cables are pure routers, the generator pushed into
  batteries only and consumers (the reactor's case junctions included)
  pulled from batteries only: with no battery in the network nothing
  worked end to end (the generator "produced nothing", the reactor
  "did not accept energy"). The generator's furnace is now a
  GENERATOR-typed network node with a small leftover buffer
  (`energy.generator.buffer_capacity`, default 2000): `push` charges
  batteries first, the rest lands in the buffer, and any consumer pulling
  through the network drains it — a direct generator → wires → reactor
  setup works without a battery. The node is RAM-only and rebuilt lazily;
  the multimeter/blink show the transfer even when energy lands in the
  buffer.
- **Generator placement required a cable in place** — a generator placed
  before its cable stayed inactive forever (until a restart re-scan).
  Registration no longer requires a nearby cable: generation itself skips
  generators without a connected node, and a cable placed later connects
  the node automatically.
- **The generator dismantled message was hardcoded Russian** — routed
  through `StructuresMessages` with an English default
  (`generator.dismantled`, configurable in both language tabs).
- **The generator ignored redstone** — it burned fuel and produced energy
  around the clock. Now the generator works ONLY while its blast furnace
  block is powered by redstone: unpowered means no fuel consumption and no
  energy output, the burn timer freezes (the burning fuel resumes where it
  stopped when power returns) and the furnace shows the state visually
  (lit/unlit). No on/off chat messages, by design. The SHIFT+RMB info now
  shows the power state as a separate line.
- **Generator messages were hardcoded Russian** — every player-facing
  string (item name/lore, SHIFT+RMB info, assembly) now goes through
  `StructuresMessages` with hardcoded ENGLISH defaults and is configurable
  in the composite config under
  `messages.structures.generator.*` / `messages_en.structures.generator.*`
  (UI-Other.toml: RU and EN tabs).
- **Every reactor sign demanded the multimeter** — `onSignClick` intercepted
  ANY wall sign inside the reactor footprint (including the roof lamp
  labels like "Trigger Action") and demanded a multimeter. Per the design:
  at assembly the reactor now registers exactly the 8 control-panel DATA
  signs (ReactorDisplay offsets, DB table `reactor_panel_signs`, RAM cache)
  and clears the registration at disassembly (`setReactorLocation(null)`);
  the registry is rebuilt from the live reactors at startup (stale rows of
  reactors removed while the server was down are wiped, reactors built
  before the registry self-heal on load). Only registered signs cancel the
  click and demand the multimeter now; all other signs keep their normal
  vanilla behavior.
- **DFC went mute after one rejected startup pulse** — the laser latch
  (`started`) was set in `ReactorLasers.tick()` BEFORE calling
  `onTriggerPulse()`, unconditionally. With the startup energy gate, a
  rejected pulse (empty buffer) left `started = true` with no startup and
  no shutdown running, so every following Trigger Action pulse was routed
  to `tryManualShutdownTrigger()` — which silently ignores a non-WORKING
  shield. The reactor stopped reacting entirely: no gate message, no
  startup. The latch now moves into `onTriggerPulse()` and is set only
  when the startup is actually accepted; a rejected pulse keeps
  `started = false`, so every retry reaches the gate and its message.
- **DFC broadcasts had no anti-spam** — identical messages are now
  throttled per reactor with a 3-second cooldown (keyed by the final
  message text, so a changing value like the buffer charge readout still
  updates). The cooldown map is cleared on reset.
- **Multimeter was silent on every energy block** — `MultimeterListener`
  (reading cables, junctions, batteries, generators and the accelerator
  engine by right-clicking them with the multimeter) existed but was never
  registered by any plugin: dead code, the item did nothing outside the
  reactor sign check (which has its own hand check and worked). Registered
  in SimpleModules next to the other general listeners, and the item check
  is now hand-aware (`e.getItem()` — the multimeter works from the off
  hand too; `PlayerInteractEvent` fires per hand).

### Added
- **DFC case passive cooling** — the case no longer traps heat forever: it
  sheds `case_cool_rate` C*/sec (new key in UI-MBS.toml `[reactor]`, default
  3.0) scaled by the build-site humidity multiplier — the same roll as the
  core's natural cooling (legacy reactors multiply by 1.0; plains 0.5 →
  1.5 C*/sec, jungle 0.9 → 2.7). The cooling runs even with the reactor
  off: a hot case now coasts down to the lower temperature limit instead of
  freezing above the decay threshold until the next fusion run. The base
  rate is auto-clamped in the config loader so that even at the max
  humidity multiplier the cooling stays below the working-point (100%)
  fusion heat (`case_heat_rate` × ⅔): a running reactor at ≥100% speed
  always nets heating and the decay/maintenance loop stays reachable
  (breakeven with the defaults: fusion below ~30% speed loses to max-
  humidity cooling). Breach venting is unchanged — broken panes still vent
  far faster than passive cooling.
- **DFC post-maintenance cooldown** — saving a critical pane now starts a
  cooldown before a new pane can be marked critical:
  `case_maintain_cooldown_sec` (new key in UI-MBS.toml `[reactor]`, default
  10, 0 = off). Decay waves arriving while the cooldown runs wait it out —
  held exactly like the one-window-at-a-time rule: no new marks and no
  breaks until it expires, then the next wave starts a fresh window. The
  cooldown restarts on every successful save and is transient (not
  persisted, cleared on reset).
- **DFC case maintenance windows** — integrity decay no longer snaps panes
  blindly: a decay wave marks ONE random intact pane critical for
  `case_maintain_window_sec` (new key, default 10) — CRIT particles ramp
  at the block (radius 0.25, the count grows 1..10 with each elapsed
  second) and the reactor broadcasts "DFC Case requires maintenance."
  (`case_maintenance_required`, both language tabs) within the normal
  30-block audience. Exactly one window runs at a time — while a pane is
  pending its verdict, further decay is held (no new marks, no breaks).
  Saving the pane: right-click it with an iron ingot (main hand) — 1
  ingot is consumed, the pane stays, no integrity loss. A pane whose
  window expires snaps (degradation-style, no drop) and the case
  ESCALATES: while it is not fully repaired again, further decay points
  snap random panes instantly, without maintenance windows. Full repair
  resets the escalation and any pending crits.
- **DFC case breach bleeds fusion particles** — a breached case lets the
  accumulated fusion particles (P) escape through the broken glass:
  `case_breach_leak_per_pct` particles/sec per 1% of broken case glass
  (new key, default 10 — a 1% breach leaks 10 P/sec, a fully broken case
  drains the core in moments), with a small END_ROD burst streaming out
  of a random breach cell. A core drained dry gets its fusion throttled
  instead: fusion speed loses `case_breach_speed_penalty` points per 1%
  broken glass (new key, default 1 — e.g. a 1% breach runs fusion at
  −1%), floor 0; a fully broken case grinds fusion to a stop. The
  effective speed replaces the raw one everywhere — case heating, spawn
  rate and the signs/stats simply show the reduced values.
- **DFC case repair costs an iron ingot** — a pane placed into a cold case
  is only counted when the player holds an iron ingot in the OFF hand
  (the main hand holds the glass): one ingot per pane is consumed on
  placement (`reactor.case_repair_iron_cost`, new key, default 1; 0 =
  free repairs). Without the ingot the pane lands but does NOT count —
  after 1 second it pops off naturally (datapack loot table drops the
  glass back), unless the ingot appears in the off hand within the grace
  window, then it is consumed and the repair counts. The heat gate keeps
  priority: a hot case reports the heat first and never consumes ingots.
  The former hot-repair gate is generalized into the repair-failure gate
  (`ReactorCase.onPaneRepairFailed`, verdict re-checks heat first, then
  the ingot); only player placements are gated — event-blind placements
  (plugins/commands) remain plain audit-tracked repairs.
- **DFC case hot-repair gate** — a glass pane placed into the case while it
  is hotter than `reactor.case_repair_max_temp` (new key, default 1000 C*)
  no longer counts as a repair: the cell is ignored by the damage tracker
  (no integrity gain, no breach-message flicker) and its verdict runs after
  1 second — still hot → the pane pops off naturally
  (`breakNaturally`, datapack loot table → the glass item drops back out);
  cooled below the threshold in time → the pane holds and is counted as a
  real repair. The player is told on placement
  (`case_repair_too_hot`, both language tabs). Repairs into a cold case are
  unaffected; the admin/DB `repair()` path bypasses the gate as before.
- **DFC startup energy buffer** — the reactor now has its own internal
  energy buffer (`reactor.startup_energy`, default 5000 ⚡) charged through
  the case junctions: every `WAXED_CHISELED_COPPER` case cell connected to
  the cable network (the block itself registers as a network junction when
  placed; verified against `darkfusionreactor.nbt` — the whole case wall is
  waxed chiseled copper, the copper bars are not) pulls energy into the
  buffer at 250 ⚡/s via the unified `EnergyFlow`. A startup (Trigger Action
  lamp pulse on a fresh core) requires a FULL buffer: otherwise the startup
  is blocked with a "Not enough energy to start the reactor! Buffer:
  %have%/%need% ⚡" broadcast (new `startup_no_energy` message key). A
  successful startup consumes the whole buffer. The buffer persists in the
  new `energy_buffer` `reactors` DB column (auto-migration; flushed every
  5s while charging, immediately on startup/disassemble, restored on load).
   One pulse per second drives the charging (ReactorTask `ENERGY_BUFFER_INTERVAL`).
- **DFC humidity-scaled natural cooling** — the passive core decay (previously
  a hardcoded 1 C*/tick = 20 C*/sec) is now configurable and scales with the
  build-site biome humidity: at assembly the reactor rolls a cooling
  multiplier = biome humidity (`Block#getHumidity`, live from the climate —
  datapack/custom biomes work; a biome without a humidity value falls back
  to the configured default) + offset, clamped to [min .. max]. The
  multiplier is frozen at build time (a disassemble + rebuild rolls a fresh
  one) and scales the live-tunable base rate: plains (humidity 0.5) →
  20 × 0.5 = 10 C*/sec, jungle (0.9) → 18, desert (0.0) → 0. Legacy reactors
  (built before the mechanic) keep the plain rate until rebuilt. The rolled
  multiplier persists in the new `natural_cool_mult` `reactors` DB column
  (auto-migration; −1 = legacy). New config keys (UI-MBS.toml `[reactor]`):
  `natural_cool_rate` (20.0 C*/sec), `natural_cool_multiplier_offset` (0.0),
  `natural_cool_biome_fallback` (0.5), `natural_cool_multiplier_min` (0.0),
  `natural_cool_multiplier_max` (1.0).

### Changed
- **DFC case vent: temperature drains 10× slower on a partial breach** —
  only the pressure should drop hard when a pane pops: while ANY pane
  remains, the case temperature vents at a tenth of the former rate
  (0.05 × case_temp_max per second at a 100% breach fraction, down from
  0.5), so the fusion heat rise now outpaces a small breach's drain — a
  lightly holed case keeps heating instead of free-cooling to ambient
  (that free cooling was the exploit). A COMPLETELY broken case has no
  containment at all: its temperature drains at the former full rate and
  trends back to the lower limit within a second or two.
- **Energy network rework (ui-energy)** — the wires/electricity system is
  normalized around a single traversal service:
  - **`EnergyFlow`** (`transfer/cable`) is now the one and only BFS of the
    cable network. Producers (generator, reactor), consumers (lamp, electric
    furnace, MBS bridge, particle accelerator) and the balancer all go
    through its `push`/`pull`/`hasEnergy` — instead of five copy-pasted
    traversals with conflicting rules. Unified rules: cables are pure
    routers, the BFS always traverses THROUGH batteries (a full or
    mode-blocked battery no longer dead-ends the path), battery modes are
    respected on both ends, traversals are node-capped, and moved energy
    marks the cables (blink + multimeter readings).
  - **Battery energy now persists** — new `energy_storage` SQLite table,
    flushed every 10s and on shutdown/soft-reload, restored at startup.
    Previously every restart or `/ui reload` silently emptied all batteries.
  - **The reactor can actually output energy again** — its generation block
    pushed energy into CABLE nodes, where `CableNode.addEnergy` is a no-op
    (cables don't store), and the leftover went into a GENERATOR buffer
    nothing consumed. Output now goes through `EnergyFlow.push` into the
    network; unaccepted energy is lost visibly instead of vanishing into a
    dead-end buffer.
  - **One balancer instead of two** — `BatteryDrainTask` (a second balancer
    that pushed energy into the first battery with free space, ignoring
    charge modes, and fought the real balancer) is removed; its job is
    merged into `EnergyBalancerTask`, which now walks connected components
    via `EnergyFlow.collectBalanceGroup`.
- **Battery capacity is consistent** — cluster capacity is
  `blocks × energy.battery.max_energy` (the same per-block limit the nodes
  enforce) instead of the contradictory `blocks × 1000` hardcode, so the
  charge percentage display is correct. New battery nodes get their
  capacity at creation (previously up to 2s of silently swallowed energy
  after placement).
- **Cable blink uses real ticks** — `energy.cable.blink.off_ticks`/
  `on_ticks` are actual ticks now (the visual pass runs every 5 ticks;
  before they counted 40-tick task runs). Flow marks auto-expire (50t
  hold) instead of being force-cleared each visual pass.

### Added
- **Structure forbidden blocks** — a general mechanic for ALL NBT structures:
  a material from the forbidden list fails the check no matter where in the
  structure's full footprint it stands (a solid or an air cell, inside or
  outside the air-enforcement zones — a chest parked far from the core
  chamber is still rejected). Reported as a distinct "forbidden <block> at
  [coords]" fix (new `fix_forbidden` message key) in a separate
  `MatchResult.forbidden()` list; the match percentage counts them as
  mismatches. Global list: water, lava, TNT, pistons (they destroy any
  multi-block). Per-structure developer overrides
  (`StructureTemplate.FORBIDDEN_OVERRIDES`, not a user config):
  darkfusionreactor additionally forbids containers (chest/trapped/ender,
  hopper, dropper, dispenser, furnace family, brewing stand, all shulker
  boxes — they clash with the fuel/debris barrel systems and hide items
  inside the case) and the observer (wired against the roof bulbs it could
  auto-pulse the Trigger Action lamp — the reactor is player-operated).
- **DFC dynamic lower temperature limits** — every reactor rolls its own
  lower temperature limit at build time from the build-site biome:
  `limit = biome temperature × reactor.temp_limit_biome_multiplier +
  reactor.temp_limit_offset`, rounded to whole C* (desert 2.0 × 10 = 20).
  The value is read live from the biome holder (`Block#getTemperature`),
  so datapack/custom biomes work; a biome without a temperature value
  falls back to `reactor.temp_limit_biome_fallback` (default 1.0). The
  limit is per-reactor and persists in the new `temp_min` DB column;
  a disassemble + rebuild rolls a fresh one (legacy reactors keep −273
  until rebuilt). Every lower-limit check uses it: the core cooling
  floor, the stall point (the automatic shutdown now starts at the limit
  instead of absolute zero), the shutdown heat dump target and the case
  venting ambient floor. New config keys (UI-MBS.toml `[reactor]`):
  `temp_limit_offset` (0.0), `temp_limit_biome_multiplier` (10.0),
  `temp_limit_biome_fallback` (1.0).

### Removed
- **Dead energy config keys** — `energy.cable.enabled`, `energy.cable.max_energy`,
  `energy.cable.log` (cables no longer store energy; `CableLossTask` deleted),
  `energy.battery.discharge_per_tick`, `energy.battery.smooth_charge.*`,
  `energy.battery.visual.particles_enabled`, `energy.battery_drain.*` (the
  drain task is gone) and `energy.balancer.include_batteries` (never read).
  Removed from the code, ConfigRules and the UI-Energy.toml template; keys
  left in live server configs are simply ignored.
- **Dead config keys `reactor.core_temp_min` and `reactor.case_temp_min`**
  (default −273) — they have never affected anything: the floors were
  hardcoded and are now the dynamic per-reactor lower temperature limit.
  Removed from the code, ConfigRules and the UI-MBS.toml template; keys
  left in live server configs are simply ignored.
- **DFC meltdown restabilization** — a depleted shield no longer detonates
  instantly. The emergency systems deploy an auxiliary shield (100%
  integrity draining linearly to 0% over the T-3m window — the drain is
  visible on the Shield Stats sign; at 0% the detonation becomes
  unavoidable): explosion and fire in the core, the systems
  analyze, smoke vents and the multi-line WARNING block announces the
  "Emergency Termination Sequence". The stabilizers crank to 200% and the
  control locks (the lamps still click, nothing responds). The operators'
  second chance: netherite items in the content barrel (the floor barrel
  the fusion debris lands in) — the success chance is summed per item
  (ancient debris / netherite scrap +1%, netherite ingot +2%, netherite
  block +3%; other items are ignored, stacks count fully) and capped by
  the new `reactor.restab_chance_max` config key (default 99, range 0–100)
  — the best possible attempt is never certain. A long reactor run
  naturally accumulates debris in the barrel, so a no-cargo attempt can
  work. The attempt is the Trigger Action lamp pulse: the netherite items
  are consumed, the systems run their calibration sequence and roll the
  captured chance. Success →
  the automatic shutdown procedure runs and the reactor powers
  down. Failure (its own three-report sequence) or an expired aux shield →
  the detonation becomes unavoidable (the shield FAILED T-10s countdown).
  The whole phase machine persists across restarts.
- **DFC restabilization sequence extension** — two more reports between the
  shield re-creation attempt and the roll: "Estimating chance of successful
  shutdown..." (5s after the re-creation attempt) and "Awaiting reactor
  systems to respond..." (5s after the estimated chance) — the roll now
  happens 30 seconds after the attempt starts instead of 20.
- **DFC explicit manual/automatic final shutdown procedures** — the final
  shutdown phase (power lasers → heat dump → stabilization lasers →
  absorber valve → shield ramp → offline) is one shared chain entered
  through two explicit trigger kinds. Only the announcement differs:
  "due to manual trigger" (the operator lamp pulse on a running reactor)
  vs "due to automatic trigger" (the −273 C* reaction-failure stall and
  the restabilization success — previously announced as "due to reaction
  failure"). The restabilization success shutdown switched from the manual
  to the automatic procedure. The heat dump now runs for every trigger
  (behaviorally identical: the −273 C* stall passes through instantly).
  The trigger kind persists in the new `stall_trigger` column (legacy rows
  fall back to the old `stall_manual` flag), so the "Saved from extinction"
  advancement still counts only the genuine −273 C* emergency stall.

### Changed
- **DFC stall: the reaction-failure warning precedes the shutdown** — the
  "Core reaction failure due to critically low temperatures, reaction stall
  imminent!" warning moved from the 0 C* crossing to the lower-limit
  crossing (so it fires on every reactor, whatever its dynamic limit is),
  and the automatic shutdown now starts 5 seconds after it, together with
  the "Operator Incompetence" advancement (previously both fired instantly
  at the 0 C* crossing, one shutdown-length before the stall itself).
- **DFC assembly ignores foreign blocks outside the core chamber** — the
  NBT template check no longer fails on blocks standing in template air
  cells (interior decor space, the space above the roof): outside the
  functional core they cannot interfere. The core chamber is still
  enforced — a sphere of 3 blocks around the core center (the same
  (0.5, −4.5, 0.5) point the particle systems use): a foreign block
  inside it fails the assembly with the usual break instruction.
  Implemented as per-template air-enforcement zones in
  `StructureTemplate.checkAt` (templates without zones keep the full
  air matching); the zones also apply to the SHIFT+RMB structure scan
  and the closest-match hints.
- **DFC aux shield integrity warnings** — the draining auxiliary shield
  broadcasts once per downward threshold crossing at 75 / 50 / 25 / 10%:
  "Warning! Auxiliary shield integrity at N%!".
- **DFC advancement "Critical overload"** — granted when the meltdown
  restabilization phase starts (the shield just died, the T-3m window is
  open). Goal frame, heart of the sea icon, 75 XP, parent
  `ui:datapack/dfc_unstable`.
- **DFC advancement "Operator Incompetence"** — granted when the stall
  shutdown starts: the core reached the reactor's dynamic lower temperature
  limit, the "reaction failure, stall imminent" warning fired first and the
  automatic cooling shutdown follows 5 seconds later (together with the
  advancement). Goal frame, ice icon, 50 XP, parent
  `ui:datapack/start_dfc`.
- **DFC advancement "Self-destruct protocol"** (rework of "Fading signals",
  same `dfc_self_destruct` file) — granted at the T-60s announcement, after
  the reactor systems finish rebooting (sensors down → controls down →
  "Internal Dark Fusion Reactor Systems initiated a self-destruct protocol").
  Challenge frame, red terracotta icon, 150 XP.
- **DFC advancement "Senior ReactorOps"** — keep the shield integrity
  within 0–10% for one minute straight. Entry requires deliberately
  overdriving the core past ~22M C* (shield stress above 100%); hold the
  band by balancing stress around the limit — a step to 0% is the
  detonation, to 11% resets the progress. Challenge frame, spectral arrow
  icon, 300 XP, parent `ui:datapack/dfc_unstable`.
- **DFC advancement "Is it really that simple?"** (hidden) — pulsing the
  startup lamp during the self-destruct timed countdown gives a 0.5% chance
  per rising edge that the systems malfunction the protocol away: it
  disarms, the reactor powers down (controlled shield ramp, lasers off)
  and can be started again later. The protocol is not gone for good: it
  can roll again on subsequent startups at a halved chance (0.5% instead
  of 1% on the default config) until the reactor is disassembled. Too late
   once the detonation procedure is announced. Challenge frame, redstone
   torch icon, 200 XP, parent `ui:datapack/dfc_self_destruct`.
- **DFC advancement "Saved from extinction"** — granted when the emergency
  (stall) shutdown procedure completes successfully: the core coasts down,
  the systems step off one by one and the reactor is marked offline,
  awaiting a new startup. Covers both the automatic shutdown (reaction
  failure at −273 C*) and the manual trigger shutdown. Challenge frame,
  totem of undying icon, 250 XP, parent `ui:datapack/operator_incompetence`.

### Changed
- **The reactor lamp is officially the "Trigger Action" lamp** — one lamp,
  context actions: startup, manual shutdown, meltdown restabilization
  attempt, self-destruct cancel. Renamed across the code (`LAMP_STARTUP` →
  `LAMP_TRIGGER`, `onStartupPulse` → `onTriggerPulse`, comments and the
  WARNING hint line).
- **Roof lamp signs are now static white labels** — the aqua live-power
  readouts on the nine lamp signs are gone (the values live on the Power
  Stats / Shield Stats panels). Every 10 seconds the plugin rewrites the
  full label text taken from the NBT template (titles + "+5% Power" etc.),
  with the "Core Startup" label renamed to "Trigger Action / Startup /
  Shutdown / Restab. / Cancel" — a broken, replaced or wiped sign heals
  itself on the next pass.
- **DFC case messaging consolidated to exactly three events** — "DFC case
  breach detected!" (the first pane breaks), "DFC case failure detected!"
  (the case breaks completely — the integrity shatter or every glass cell
  destroyed by any cause; a full physical destruction now actually breaks
  the case instead of leaving it officially intact with zero glass) and
  "DFC case breach restored." (fully repaired). The 30-second broken-case
  reminder and the 10-second "Case glass is broken!" warning are gone, as
  are the per-pane "(left/total)" glass damage/repair reports.
- **A breached DFC case now vents** — every missing glass cell drains the
  case pressure at (broken/total) × 100% of the max pressure per second and
  the case temperature at half that rate (floor −273 C*): a holed case can
  no longer hold its pressure and temperature indefinitely while the glass
  is partially broken. Any breach outruns the fusion heat rise, so a vented
  case trends toward ambient until repaired.
- **Advancement tree regrouped into clear lines** — the "Research" branch
  (People of the Past → High Temperatures) no longer trails into tech
  crafts: the Photon Cannon ("Light Attack") and reinforced deepslate moved
  to the "Technology" branch, which is now one continuous craft progression
  ending in the two warp-fungus weapons (Photon Cannon → shoker).
- **Advancement icons reworked to match their content** — Critical overload
  (heart of the sea → netherite ingot, the restabilization currency), The
  power of fusion (emerald → ancient debris), Senior ReactorOps (spectral
  arrow → shield), Destructive Consequences (redstone → creeper head, the
  meltdown literally detonates a creeper), Vaporised in the plasma
  (redstone block → blaze powder), In the Depths of Hell (nether wart →
  lava bucket), Ah, where the oxyden? (redstone → bubble coral), The space
  (ender pearl → firework star, the rocket theme), Where is the Earth's
  core here? (firework star → magma block), OutOfMemoryError (structure
  void → shulker box, "memory full"). This also removes the stray
  redstone/redstone_block duplicates in the tree.
- **Advancement XP rebalance (fairness pass)** — rewards now match the
  actual effort: "Kaboom!" 100 → 200 (a 1000+ damage single mace hit is a
  real challenge), "Suicide" 100 → 25 (one command), "java.lang.
  OutOfMemoryError" 100 → 150 and "The server has not responding!" 100 →
  150 (the rarer server incidents outscale the common ones), "Saved from
  extinction" 200 → 250 (a full emergency shutdown procedure, level with
  "Vaporised in the plasma").
- **DFC advancement "One-time heating" renamed to "Vaporised in the plasma"**
  (`one_time_heater` → `vaporised_in_plasma`, datapack file and code) — the
  trigger is unchanged (be inside the DFC core when it explodes); new title
  and description.
- **Emergency core shutdown no longer rescues a deliberately overloaded
  shield** — the integrity-below-threshold safety only fires while the
  shield stress is within limits (≤100%): an operator-driven overheat is
  the operators' responsibility. This opens the 0–10% integrity window the
  "Senior ReactorOps" advancement requires; cooling down below the
  threshold integrity brings the safety back.
- **All DFC advancements now require proximity** — grants go only to players
  within 30 blocks of the DFC structure center (previously a mixed bag of
  everyone-online and a 20-block radius). The now-unused
  `reactor.selfdestruct_adv_radius` config key was removed.
- **DFC advancement XP rebalance** — every advancement got its own reward
  instead of flat 1 XP: dfc_unstable 10, inside_dfc 20, start_dfc 25,
  burn_inside_dfc 40, explode_dfc 75, detonation_irreversible 60,
  power_of_fusion 100, dfc_self_destruct 150, one_time_heater 250.

### Changed
- **The "linux" chat channel is renamed to "terminal"** — `/ui chatchnl terminal`,
  enum `ChatChannel.TERMINAL`, permission `ui.chat.channel.terminal`, config
  section `chat.channels.terminal.*` and log prefix `[TerminalChat]`. The name
  never matched reality (the channel runs PowerShell on Windows), so it now
  says what it does. The config loader falls back to the legacy
  `chat.channels.linux` section when the new one is absent, so existing
  configs keep working until renamed manually.

### Removed
- **The "Detonation irreversible" advancement** — granted at the start of the
  T-10s detonation countdown, which duplicated "Destructive Consequences"
  (the same meltdown, just 10 seconds apart). Removed along with its grant
  hook (`onShieldFailureCountdown`); the blast itself is still the moment
  that counts. Its TNT icon moved to "Destructive Consequences".
- **The dead "High-Tech Alloys" advancement (`craft_nethered_block`)** — its
  criterion was `minecraft:impossible` and nothing in the code ever granted
  it, which also made the whole subtree under it unobtainable (children are
  not tracked until the parent completes). "Discharge!" (`craft_shoker`) now
  hangs directly under "The force of decay" (`react_with_antimatter`).

### Fixed
- **The reactor warning ping no longer loops on a breached idle case** — the
  0.5s integrity ping in `ReactorDisplay.tickSound` fired for a case
  integrity below 100% regardless of the shield state, so any breach pinged
  forever even on an offline reactor. The case-integrity condition is gated
  on a WORKING shield, same as the shield-integrity one.
- **"Saved from extinction" is no longer granted for every shutdown** — the
  grant in `finishStallShutdown()` fired for the manual trigger shutdown
  and the restabilization success shutdown too. Only the EMERGENCY shutdown
  counts now: the automatic stall procedure started by the reaction failure
  (core coasting down to −273 C*). The manual/restab paths leave the
  advancement untouched. The manual-vs-emergency flag is now persisted
  (new `stall_manual` reactors column): previously a restart during a
  manual shutdown that had already passed its heat-dump phase lost the
  flag and the shutdown completed as a phantom "emergency" one.
- **The `dfc_unstable` advancement is now obtainable** — its grant check
  (`ReactorManager.checkDfcUnstable`) was defined but never called, so the
  parent of the whole DFC advancement branch could never fire. It is now
  checked every tick with the running core: the first shield or case
  integrity drop below 100% while the core is active grants it (once per
  reactor).
- **Reactor broadcasts reach the advancement grant radius** — event
  messages were sent only within 15 blocks of the anchor while all DFC
  advancements grant within 30, so a player could earn an advancement
  without ever seeing the warning that caused it (e.g. the T-10s
  detonation "run" message). Broadcasts now use the same 30-block radius
  (new `BROADCAST_RADIUS` constant).
- **The legacy `core_case_temp/press/int` DB columns are no longer
  written** — the persistence DTO carried a dead inner-case stat trio that
  was always saved as 0/0/100 and ignored on load (the live case lives in
  `case_broken/temp/press/int`). The columns remain in existing databases,
  just unused.
- **Dead code cleanup in the reactor package** — `ReactorState` trimmed to
  the fields persistence actually uses (the unused smoothed-display
  values, tick counters and the inner-case trio are gone), a stray `;`
  after a method in `ReactorCase`, stale spin comments fixed (the core
  spin target is 95 000 RPS at the working point, not "0.95 RPS").

- **Host terminal channel on Windows** — commands ran through `cmd.exe /c`
  (no `ls` and no PowerShell aliases → exit 1) and the output was read as
  UTF-8 while cmd writes the OEM codepage (CP866 on a Russian locale),
  garbling non-ASCII output. Commands now run through
  `powershell.exe -NoProfile -NonInteractive -Command` with the output
  encoding forced to UTF-8.

## [1.8.3-release.1] — since 1.8.3-alpha.8 (2026-10-07)

> **Release channel** — the first full (non-pre-release) family release.
> The whole 1.8.3 content (DFC cinematic startup/shutdowns/self-destruct,
> Unbreaking on plugin wear, multi-reactor) plus the fixes below were
> verified in-game on the test server against the full checklist.

### Added
- **`/ui update [tag]` — download a release into the update folder** — fetches
  a GitHub release (latest, or an explicit tag "1.8.4"/"v1.8.4"), downloads
  its `*-jars.tar` asset and extracts the family JARs into
  `plugins/UltimateImprovements/update/`. Nothing is applied automatically;
  permission `ui.command.swapjar` (one workflow with `/ui swapjar`).
- **Multi-reactor support completed (D.F.C)** — assembling a second reactor at
  a different location no longer fails with "The reactor is already active at
  this place!". The assembly used to go through the legacy single-reactor
  accessor and rejected whenever ANY reactor existed on the server; it now
  rejects only a reactor at the SAME anchor and otherwise creates a new
  reactor instance with its own ID (`REACTOR-<world>-<x>-<y>-<z>`) that is
  ticked, persisted, audited and reported independently. Supporting changes:
  the tick task drives every assembled reactor, the rotating structure audit
  keeps one cell-state cache per anchor (the audit used to be bound to a
  single base and would thrash between two reactors), sign click stats and
  glass auto-repair resolve their reactor by block position, and component
  broadcasts (shield/lasers/fusion/case) go through their owning reactor.
  The chat-command stats box shows the nearest reactor.

### Changed
- **`/ui swapjar` is now the apply step of the update flow** — instead of the
  dead runtime hot-swap (Paper 26.3+ blocks runtime JAR registration) it
  moves the downloaded `UI-*.jar` files from
  `plugins/UltimateImprovements/update/` into `plugins/` (deleting the old
  JARs of the same artifacts first — a move, not a copy) and asks for a
  server restart. Artifacts whose old JARs are locked (Windows holds the
  open JAR handles of the running JVM) are reported and left in `update/`
  with manual replacement instructions; on Linux the move succeeds while the
  server runs.

### Removed
- **The legacy updater (`/ui checkver`, `/ui updatejar`, the startup update
  check)** — it queried the old repository layout (`rizer001` owner,
  `build/libs/` Contents API, monolithic `UltimateImprovements-<ver>.jar`
  names) and matched nothing since the multi-module release era. Replaced by
  `/ui update` + `/ui swapjar`. The module count drops 98 → 97
  (UpdateChecker module removed).

### Fixed
- **The startup sequence could run alongside the self-destruct protocol** —
  the startup lamp pulse rolled the 1% self-destruct chance and then started
  the cinematic startup anyway, so both sequences broadcast at once; pulsing
  the lamp while the protocol was already active started a fresh startup
  during the countdown. The protocol now owns the reactor: a pulse while it
  is active is ignored, a roll that hits aborts the startup before it begins,
  an in-flight sequence (restored from the database) is cancelled on load and
  on the next tick (a still-forming CREATING shield resets to OFFLINE). The
  FINALE no longer hangs when the protocol runs on a core that never formed a
  shield (the startup was blocked — nothing to burn): it completes and shuts
  the systems down instead of waiting for a shield failure forever.
- **`/ui reload` reloaded 0 of 20 addons** — the hot-reload engine unloaded
  every addon from the PluginManager and tried to load it back from its JAR
  file, which Paper/Purpur 26.3 hard-blocks for paper-plugins
  (`IllegalStateException: Cannot register paper plugins during runtime!` —
  every UI JAR ships a `paper-plugin.yml`), leaving the whole family
  disabled and unloaded. Verified against the server bytecode: this version
  also CLOSES the plugin classloader inside `disablePlugin`
  (`ConfiguredPluginClassLoader.close()`), so plain disable→enable would hit
  a "zip file closed" zombie. The engine now performs a SOFT lifecycle cycle
  on the same instance — `PluginDisableEvent` + `setEnabled(false)` (a real
  `onDisable`, classloader kept open) → config re-read →
  `enablePlugin` (real `onEnable`). The same soft path serves
  `/ui reload <addon>`, `/ui addon enable|disable|restart` (disable no longer
  closes the JAR, so a later enable works) and
  `/ui plugin enable|restart`. Note: code updates still require a server
  restart — already-loaded classes stay cached and a closed classloader
  cannot be reopened.
- **Custom-enchant wear ignored the Unbreaking enchantment** — the Unbreaking
  roll in `ItemDurabilityUtil` read the enchantment level through the legacy
  `Enchantment.UNBREAKING` constant, which on Paper 26.3 is a stale API-view
  wrapper whose holder never matches the holders stored on items (the same
  registry mismatch the custom enchantments hit earlier). `getEnchantmentLevel`
  therefore always returned 0 and AoE, veinminer, treecapitator, degradation,
  levitation, flight, item stealing, Piercing and the sunburn wear consumed
  full durability regardless of the Unbreaking level. All Unbreaking readouts
  now resolve `minecraft:unbreaking` through the server registry
  (`Registries.unbreaking()`); the `/ui dura` info readout had the same
  defect and is fixed too.
- **Chat filter word patterns failed to compile** — the wildcard-to-regex
  converter built an invalid Unicode property escape (`\p%L%` instead of
  `\p{L}`) for word boundaries, so every word pattern with a single `*`
  (e.g. the default `*нах`) was rejected at startup with
  "Unknown character property name {%}" and silently dropped from the
  filter. Word boundaries now use the correct `\p{L}` letter property;
  fully-wildcarded words (`*word*`) were unaffected.

## [1.8.3-alpha.8] — since 1.8.3-beta.4 (2026-10-06)

> **Alpha channel**: a large consolidated release (the interim beta.5–beta.11
> builds were never released). The DFC sequences are verified by build + unit
> tests; in-game verification on the test server is pending.

### Added
- **Reactor stall shutdown (D.F.C)** — when the reaction loses its heat the
  core warns and shuts itself down automatically. One warning per downward
  threshold crossing while the reaction is running: below 1M C* (fusion
  stops), below 10k C* (critical), below 0 C* (reaction failure). Reaching
  absolute zero (−273 C*) starts the full shutdown procedure: announcement
  → 5s → "Shutting down power lasers..." (Power Laser #1 off, 3s, Power
  Laser #2 off) → 2s → "Shutting down stabilization lasers..." (2s, stab
  off) → 2s → "Closing content absorber valve..." (3s, valve closed) → 3s
  → "Shutting down reactor shield..." (SHUTDOWN state, integrity −10%/sec,
  sign status "Shutting down") → "Success." → 3s → "Core marked as offline,
  awaiting for startup." A laser switched off by the procedure ignores its
  ±5% control lamps until the next startup pulse; the startup sign shows
  "Offline" until a new pulse. The stall phase persists
  (`stall_phase`/`stall_ticks`/`core_offline` columns) and resumes after a
  restart.
- **Manual reactor shutdown (D.F.C)** — pulsing the startup lamp while the
  core is already running starts the shutdown with "Core shutdown initiated
  due to manual trigger, please wait." followed by the normal stall
  procedure. Two differences from the automatic stall: the trigger is
  silently ignored while the shield stress is above 10% (nothing happens),
  and after the "Shutting down power lasers..." step the core dumps all its
  heat to −273 C* at 10%/sec of the temperature it had at the shutdown
  start — the next shutdown step does not proceed until −273 is reached.
- **Cinematic reactor startup (D.F.C)** — the startup lamp pulse runs a full
  sequence instead of instantly forming the shield: "Core startup initiated
  due to a manual trigger, please wait." → 5s → "Starting up stabilization
  lasers..." → 3s → "Success." → 3s → "Starting up power lasers..." → 3s →
  "Success." → 3s → "Opening content absorber valve..." → 3s → "Success."
  → 3s → "Forming reactor shield..." (the shield builds at a fixed
  10%/sec, ~10s) → "Success." at 100% → 3s → "Igniting reactor core..."
  (the core becomes operational, central particles appear) → 3s → "Reactor
  startup complete, resume normal operations." The laser/absorber ±5%
  control is inert during the whole sequence and takes effect at the
  ignition step. The startup phase persists
  (`startup_phase`/`startup_ticks` columns) and resumes after a restart.
- **Self-destruct protocol reworked (D.F.C)** — the 1% startup roll now runs
  a longer cinematic: 5s sensor blackout (No signal) → 1s → "All controls
  are non-functional, restarting systems..." (every control lamp locked) →
  5s → the T-60s announcement → 60s countdown with the protocol screen on
  the signs and a warning ping every second → "Beginning detonation
  procedure..." → 5s → "Bypassing internal PL power limits, new limit is
  2000%." → 5s → "Overdriving power lasers for 2000%, waiting for a
  meltdown." The overdrive ramps each Power Laser to 2000% and burns the
  shield at double the configured rate. When the shield reaches 0% (burn,
  stress — whatever kills it first) the protocol reports "Self-destruct
  protocol complete, detecting core shield failure, shutting down
  systems..." and the existing T-10s detonation countdown proceeds.

### Changed
- **Unbreaking now applies to all plugin durability wear** — the Unbreaking
  roll used to be opt-in and off by default
  (`features.integrity.unbreaking.enabled = false`), so plugin wear (aoe,
  veinminer, treecapitator, degradation, levitation, flight, item stealing,
  Piercing, sunburn) ignored the enchantment entirely. The roll is now on by
  default and follows the vanilla chance tables, one roll per damage point:
  tools `1/(level+1)`, armor `0.6+0.4/(level+1)` (armor pieces detected via
  ArmorMeta). New public helper `ItemDurabilityUtil.applyUnbreaking`; the
  sunburn fallback path (integrity feature disabled) rolls as well. The
  config toggle is kept — vanilla wear is always rolled by vanilla itself.
- **INFO hint at startup** when the Unbreaking roll is disabled, so servers
  can immediately see why item durability ignores the enchantment.
- **Inert control while offline/starting/stopping** — the control lamps are
  never locked, but while the reactor is offline, forming or shutting down
  the lasers do not heat/cool and no core particles/ambient hum are emitted.
- **Shield ramp-down is detonation-proof** — the SHUTDOWN shield state
  cannot fail, detonate or trigger the emergency stop; integrity simply
  ramps down and the shield ends offline.
- **The shield no longer transitions to WORKING automatically at 100%** —
  the ignition is an explicit step of the startup sequence (new `ignite()`).
  The old instant messages ("Forming the shield...", "Shield formed!...")
  are replaced by the sequence; the `shield_build_rate` config key no
  longer affects the forming speed (fixed 10%/sec).

### Fixed
- **Plugin wear ignored the `minecraft:unbreakable` tag** — items with the
  vanilla unbreakable component still lost durability from plugin wear (aoe,
  veinminer, treecapitator, degradation, levitation, flight, item stealing,
  Piercing, sunburn). All plugin wear paths now respect the tag, including
  the sunburn fallback path.
- **False alarms during shield forming** — the integrity warning ping
  (every 0.5s), the "Shield integrity compromised!" broadcast (every 10s),
  the red-white sign flashing and the side-barrel indicator bulbs treated
  the CREATING state (integrity below 100%) as a problem; they now only
  fire while the shield is actually WORKING. The same applies to the new
  SHUTDOWN state.
- **Typos in the stall messages** — "initained" → "initiated",
  "failue" → "failure", "awating" → "awaiting", "please active" →
  "please activate" (code fallbacks + EN config section).
- **3s pause between the core ignition and the startup completion message**
  — "Igniting reactor core..." is followed by a 3s wait before "Reactor
  startup complete, resume normal operations."; the laser/absorber control
  still takes effect at the ignition step, not after the pause.

### Removed
- **Legacy integrity-system migration code** — the one-time migration of old
  PDC integrity counters, the `INTEGRITY_*` PDC keys and the
  "Integrity: N%" lore sweep (including the item-event cleanup listener) are
  gone; every deployed item has long since been converted to the vanilla
  `damage` component.

### Notes
- Existing servers with a deployed config keep their explicit
  `enabled = false` — flip it to `true` (or delete the
  `[features.integrity.unbreaking]` section) to get the new default.

## [1.8.3-beta.4] — since 1.8.3-alpha.7 (2026-10-04)

> **Beta channel**: feature-complete; the enchantment rework was verified by
> build + unit tests, in-game verification on the test server is the next step.

### Added
- **`/ui dura` — held-item durability scaling** with two variants per
  operation: the default `multiply|divide` runs as a mechanics event (an
  unbreakable item loses nothing and the lost points are rolled through the
  vanilla Unbreaking chance tables), while `raw multiply|divide` ignores the
  gates and applies the numbers exactly as typed. `/ui dura` (bare) shows the
  held item's durability info (remaining, %, unbreakable, Unbreaking level).
  Fractional values are accepted (dot or comma). Permission:
  `ui.command.dura` (default FALSE).
- **Durability scaling API** — `ItemDurabilityUtil.multiplyItemIntegrity(item, factor)`
  and `divideItemIntegrity(item, divisor)` scale the item's remaining
  durability by any fractional number (rounded to whole vanilla points,
  clamped; editor ops — bypass the unbreakable tag and the Unbreaking roll
  on purpose). `increaseItemIntegrityPercent` now accepts fractional percents
  properly (point amount rounded instead of floored, so e.g. +0.4% on a
  100-max item no longer silently repairs nothing).
- **Custom enchantments in random loot** — all 18 `ui:*` enchantments joined
  the `minecraft:enchantment/on_random_loot` tag (it previously contained only
  wind_burst/mending), so loot rolls (`enchant_randomly`, e.g. end village
  towers) can now produce them, matching the other four spawn tags.
- **`/ui enchant confirm` / `/ui enchant cancel`** — the 255 level ceiling is
  gone; a give above `enchant.max_level` (default 10) is parked per-sender and
  must be confirmed within 60 seconds (the warning message has clickable
  confirm/cancel hints). `take` is not gated.
- **Namespaced enchantment ids** — arguments, tab-complete, the success
  message and `/ui enchant check` use `namespace:name` ("minecraft:mending",
  "ui:aoe"); bare names still resolve.
- **Error 019 — ambiguous enchantment name** (`/ui enchant`): a bare name
  registered in several namespaces (e.g. `ui:aoe` + `test:aoe`) is rejected
  with the list of ids; specify one explicitly. The text is configurable in
  both languages: `[messages.enchant]` / `[messages_en.enchant]`, key
  `ambiguous_enchant` (%enchant% = typed name, %list% = registered ids).

### Changed
- **All custom enchantment levels capped at 10** — the datapack `max_level`
  and the Java `MAX_LEVEL` constants are in sync now (six charms were 255,
  magnet/lava_walker 16, AoE raised 8 → 10 with a 21×21×21 scan cube). This
  fixes mobs/villagers/loot spawning absurd levels; existing higher items keep
  working (mechanics clamp at read).
- **`enchant.max_level` is the confirm threshold**, not a cap (rule bound
  widened to 1..1_000_000 in ConfigRules; template updated).
- **Curse of Disappearance ×10 stronger** — 0.01% vanish chance per second
  per level (level 10 = 0.1%/s), so the curse is actually noticeable.
- **`/ui enchant check` reworked** — full enchantment ids, fixed a broken
  skip that duplicated custom rows, and five previously invisible charms
  (repairing, lava_walker, blunting, vulnerability, disappearance) now show.

## [1.8.3-alpha.7] — since 1.8.3-alpha.6 (2026-10-02)

> **Alpha channel**: manual testing pending; not verified on the test server yet.

### Added
- **`/ui opself` — console-confirmed self-OP** (ui-admin): a player may
  request operator status for themselves, but OP is only granted after an
  explicit console decision. Flow: `/ui opself` (player, sudo-gated) →
  console alert with hints → `/ui opself confirm` or `/ui opself cancel`
  (console-only subcommands) → the player is told the decision in their
  language. Requests expire after `op_self.ttl_seconds` (default 60 s) with
  a notice to the player; a new request is rejected while one is pending;
  the permission and OP status are re-checked at decision time. The grant
  deliberately does NOT touch the operator whitelist (it has its own
  commands). Sudo gate: `"ui opself"` added to `sudo.dangerous_commands`
  defaults (UI-Guard.toml) and to the interceptor's error-precedence map,
  so the sudo password dialog opens before the request is sent. New
  permission `ui.command.opself` (default TRUE — the console confirmation
  is the real gate) and config toggle `[op_self] enabled` (default true).
  All texts are configurable in both languages: `[messages.op_self]` (RU)
  / `[messages_en.op_self]` (EN) in UI-Admin.toml, routed via `AddonCatalog`.
- **`/ui opself` anti-spam cooldown + admin alerts** (same release):
  requests are rate-limited by `op_self.request_cooldown_seconds` (default
  60 s, 0 = off, counts from the moment a request is sent); players on
  cooldown get a message with the remaining seconds. Bypass permission
  `ui.command.opself.bypasscooldown` (default FALSE). Admins with
  `ui.alerts` / OP now receive an AlertBroadcast when a request is sent,
  confirmed or denied (texts: `admin_request` / `admin_confirmed` /
  `admin_denied` in both language sections).
- **Meteor scheduler log toggle** — the periodic console lines
  "Next meteor in N minute(s) (N ticks)" and "No players online in
  '<world>', skipping." are now silent by default; set
  `[meteor] log_scheduler = true` (UI-World.toml) to bring them back.
  One-off/action warnings (world not found, active limit, force spawn)
  are unaffected.
- **"Loaded successfully" alert per session** (ui-core): after a server
  start, every alerts holder (`ui.alerts` / OP) receives
  `prefix + "UltimateImprovements loaded successfully!"` exactly once —
  the first time they are present after startup (join listener +
  sweep of already-online players at enable). Later joins in the same
  session stay silent; the in-memory flag resets on server restart.
  Feature toggle `[loaded_alert] enabled` (default true, UI-Core.toml,
  read live). New `LoadedAlertListener`, registered in `PluginStartup`.
- **`/ui stresstest` — server benchmark / stress test** (ui-guard): runs a
  controlled load generator and reports how the server held up.
  `/ui stresstest start <type> <power>` with types `entity` (spawns around
  the anchor, every spawn PDC-marked and removed on stop), `block` (chain
  redstone updates on a snapshotted platform, chunks pinned with plugin
  chunk tickets), `chunk` (load/unload of already-generated chunks outside
  the view distance — no new terrain is ever created) and `selector`
  (repeated global entity-list walks plus `getNearbyEntities` queries);
  powers `minimal|low|moderate|high|max` scale the work per cycle. A
  warmup (`stresstest.warmup_seconds`, default 3 s) samples the baseline
  before any load, then MSPT/TPS/RAM/entity count are sampled every second
  and the report (duration, reason, MSPT avg/max, TPS avg/min, RAM %, work
  units) is printed to the initiator and the console
  (`stresstest.log_report`). Safety: `stresstest.max_duration_seconds`
  (default 300, 0 = unlimited) auto-stops a forgotten run,
  `stresstest.max_entities` caps the entity generator, disabling the module
  (reload/shutdown) stops the run and restores every world change, and a
  2 s startup sweep clears PDC-marked leftovers after a crash. New
  permission `ui.command.stresstest` (default FALSE — the command creates
  real load), config `[stresstest]` and message sections
  `[messages.stresstest]` / `[messages_en.stresstest]` in UI-Guard.toml
  (routed via `AddonCatalog`), a `/ui help` entry, and `"ui stresstest"`
  added to `sudo.dangerous_commands` (with `ui.command.stresstest` in the
  interceptor's 002-over-003 precedence map).

### Fixed
- **`/ui stresstest` run bugs** (ui-guard, same release):
  - **entity**: pruned references by `isValid()`, which is also false for
    entities in unloaded chunks — they leaked on stop (nothing removed them
    until the next startup sweep) and silently freed `max_entities` cap
    space, letting the real entity count exceed the cap. Now only
    `isDead()` entities are dropped; chunk-unloaded ones stay tracked,
    counted against the cap and removed by `stop()`.
  - **chunk**: the initial loaded/unloaded state is now snapshotted at
    start and restored on stop — previously chunks loaded by the run could
    stay loaded forever (unload requests are best-effort) and chunks the
    run unloaded were never re-loaded, so the world state was not
    restored. `work` now counts actual state changes (loads verified via
    `isChunkLoaded`, unload requests credited next cycle only when the
    server really unloaded the chunk) instead of raw request counts, and
    the first cycle loads (matching the documented behaviour) instead of
    starting with unload requests at the anchor.
  - **block**: the snapshot is restored with `applyPhysics = false` — the
    restore no longer fires a neighbor-update storm across the region
    right after the load stopped.
  - **manager**: a run that died with a generator error now sends the
    report to the initiator (previously console-only, the player never
    learned the run had stopped); `/ui stresstest stop` issued by a second
    admin reports to both the original initiator and the stopper;
    the     report duration no longer shows `0.0s` when a run is stopped
    during the warmup; the report's `Entities` column is captured before
    the generator cleans up (previously always showed the post-cleanup
    count); and a scheduler rejection of the run task now rolls the whole
    start back instead of leaking the prepared generator.
  - **entity: drop-abuse protection** — test entities now spawn
    invulnerable (no death, no loot for players hitting them mid-run)
    and never despawn on their own (`setRemoveWhenFarAway(false)` +
    `setPersistent(true)`); the final cleanup removes them via
    `remove()`, which produces no drops and no death animation.
  - **block: crash-recovery record in the DB** — the platform snapshot is
    persisted to `ui_state` (namespace `stresstest`, key `block_region`)
    BEFORE the first block is modified; if a run is killed hard (crash,
    kill -9) and the modified region ends up in the world save, the next
    startup reads the record and restores the region (mirroring the
    entity PDC sweep). The record is deleted after a successful stop;
    restore failures keep it for a retry at the next startup.
- **Wireless redstone: bind default is now OFF** (ui-world + ui-core):
  `wireless_bind_enabled` defaulted to ON in the DDL although the
  documented default was OFF ("/ui wirelessbind", "/ui help") — rows
  auto-created with the old default armed shift+RMB binding for players
  who never used the feature. New default is 0 (DDL, migration column,
  in-code fallback) and a one-time guarded migration flips every stored
  value back to OFF; players who want the bind re-enable it with
  `/ui wirelessbind on`.
- **`/ui unlock` tab-complete + sign/book data loss** (ui-other):
  - tab-completion was never registered — `/ui ` no longer falls back to
    suggesting online player names; `book`/`sign` are suggested, and a
    wrong or missing argument now prints the usage line (previously the
    command failed silently);
  - **sign**: `/ui unlock sign` replaced the held sign with a freshly
    created item, copying back only name/lore/PDC — every other component
    (the sign text above all) was destroyed. Modern vanilla keeps the
    sign text AND the waxed flag in the item's block-state data, so the
    item is now edited in place via `BlockStateMeta` →
    `Sign#setWaxed(false)`: only the waxed flag flips, everything else is
    preserved. A sign without block data or already unwaxed reports that
    there is nothing to unlock;
  - **book**: `/ui unlock book` (written → writable) preserved only the
    pages — anvil display name, lore, plugin PDC, enchantments and custom
    model data are now carried over as well.

### Changed
- **Wireless redstone: every linked device now performs its real vanilla
  action** (ui-world):
  - **dispenser/dropper** — performs a REAL dispense via the block-state
    API (`Dispenser#dispense()`); previously only the `triggered`
    animation property was toggled, so a wirelessly triggered device
    "clicked" without ever shooting. The dropper (which has no
    `dispense()` in the API) is simulated faithfully: first available
    stack ejected toward the facing, `BlockDispenseEvent` fired first so
    protection plugins can cancel it, then the item consumed and dropped
    with velocity.
  - **piston/sticky piston** — extension powers the piston from an
    adjacent AIR block (never from the pushing face; falls back to
    overwriting the block behind it like before, restored on retract);
    retraction just removes the power block and lets vanilla retract —
    a sticky piston now pulls its block back for real. Previously the
    `extended` property was set manually on retract, leaving a ghost
    piston head in the world and skipping the vanilla retraction.
  - **observer** — a wirelessly activated observer pulses its output for
    2 ticks by driving the `powered` property directly (physics on, so
    the output side really powers and third observers detect the state
    change). Replaces the old stone-flicker trick that mutated the world
    in front of the observer and produced a double pulse (place + remove
    of the probe block).
  - **redstone lamp** — unchanged from the previous change: emits signal
    to adjacent dust and pulses observers watching it.
  - **redstone wire** — unchanged: driven to 15/0 directly.
- **Wireless redstone: a wirelessly activated lamp is now a real signal
  source** (ui-world): the `lit` property is applied without physics (the
  server would immediately undo it otherwise) and vanilla lamps never emit
  power, so a wirelessly lit lamp only glowed — no current, no observer
  reaction, useless in circuits. Now activating a lamp wirelessly also
  drives adjacent redstone dust to 15/0 (a real current the rest of the
  vanilla redstone can read and propagate) and pulses adjacent observers
  that watch the lamp (their powered property is driven directly for the
  vanilla 2-tick pulse length, which powers their output side too). The
  manager's watcher task propagates the observer pulse to its wireless
  partners as usual; deactivating restores the dust (a foreign signal on
  the same wire is only interrupted for one update).

## [1.8.3-alpha.6] — since 1.8.3-alpha.5 (2026-09-30)

> **Alpha channel**: verified on the test server (Purpur 26.3); broader testing pending.

### Added
- **Crafter-only hint** — trying to assemble a custom item in a workbench or
  the 2×2 grid now shows a localized actionbar hint (throttled to one per 2 s
  per player; the throttle clears on quit). The hard block and the chat
  safety-net message remain. Configurable per language: new
  `[messages.crafting]` (RU) / `[messages_en.crafting]` (EN) sections in
  `UI-Items.toml`, key `crafting.crafter_only`, routed to UI-Items via
  `AddonCatalog`.
- **`/ui addon list` pagination arrows** — the same clickable `[<]` / `[>]`
  page navigation as `/ui help` (yellow when available, gray when not).
- **`Registries` helper (ui-core)** — modern registry access through
  `RegistryAccess.getRegistry(RegistryKey)` for enchantments, banner patterns,
  trim materials/patterns, jukebox songs, instruments and sounds (the legacy
  `Registry.*` statics are deprecated for removal).
- **Distribution archive** — `UltimateImprovements-1.8.3-alpha.6-jars.tar`.

### Changed
- **Distribution jars slimmed 16×: 298.5 MB → 18.6 MB.** The SQLite JDBC
  driver (24 MB of native libraries for 24 OS/arch combos) used to leak into
  every addon jar transitively via `project(':ui-core')`; it is now bundled
  in UI-Core alone (the only module that touches `org.sqlite` directly), with
  natives trimmed to real server platforms (Windows/Linux x86_64,
  Linux/macOS aarch64). Addon jars dropped from ~14 MB to 0.3–0.5 MB.
- **New root task `distributeJars`** — shadow-only assembly of all 21 jars
  into `build/libs` without tests; `package_jars.sh` builds through it and
  tars only the current version (no longer wipes `build/distribution`).
- **Migrated to Paper 26.3** (dev bundle `26.3.build.+`, `api-version: 26.3`
  in all 21 manifests, docs updated). Compile-level breakages fixed:
  `ClientboundExplodePacket` gained the `playSound` component, the
  `MAP_COLOR` data component was removed from the game (the dead
  `/ui itemnbt mapcolor` subcommand removed with it), NMS
  `Entity#setInvulnerable` removed (god off + JoinInvulnerableReset moved to
  the Bukkit API).
- **162 deprecated-API call sites modernized** (compile now runs with
  `-Xlint:deprecation` permanently): `Player.isOnGround()` → `Entity` cast
  (29 anticheat checks), `kickPlayer(String)` → `kick(Component)` (13),
  `disallow(Result, Component)` (7), Adventure `customName()/displayName()/
  lore()` accessors (16), `AnvilView` repair cost (4 listeners, reflection
  fallback removed), `InventoryView#setCursor` (4), typed `GameRule` API (9),
  `BookMeta.pages()`, `deathMessage(Component)`, `getInputChoice()`,
  `Criteria.DUMMY`, `URI.create().toURL()`, `ExactChoice` varargs,
  `AttributeModifier(NamespacedKey, ...)`, `Registry.getKeyOrThrow(...)`.
  Kept with documented `@SuppressWarnings` where no modern replacement
  exists: `EntityDamageEvent.DamageModifier` (blunting/vulnerability),
  `Material.isInteractable` (AoE filter), the deprecated `PlayerLoginEvent`
  (async pre-login migration is a separate task), `PlayerAnimationEvent`
  (NoSwingCheck), in-place `ItemStack#setType`, Vault `Economy` String
  overloads (mandatory interface implementations).
- **Datapack fixed for 26.3** (`pack.mcmeta` `min/max_format` 107 → 121):
  worldgen overrides replaced with the vanilla 26.3 trees (density functions,
  noise, noise settings, placed features; 11 files for entities that no
  longer exist in 26.3 removed), advancements fixed for the new schemas
  (`recipes` list conditions validated at world load → obtain-based
  criteria with `custom_data` PDC predicates matching the
  `PublicBukkitValues` storage layout; `location` trigger `player` condition
  is a single object now), loot condition discriminators `condition` →
  `type` (12 tables, 116 condition objects).
- **Armor / armor-trim effect defaults** — `duration_ticks` 61 vs
  `check_interval_ticks` 40: each refresh lands a full second before the
  previous application expires, so effects no longer blink between checks.
  Existing live configs keep their explicit values (auto-repair never
  overwrites) — bump manually or `/ui config regen UI-Player.toml`.
- **Turret beam aims at the center of the victim's bounding box**, shifted
  ~1 block down (clamped above the feet) — it used to target the eye level
  and visually fly over mobs.
- **Docs refreshed**: README repositioned as a big collection of gameplay
  features (21-plugin family, single-restart install, AddonCatalog addon
  system), GUIDE.md fully rewritten for the current architecture, all
  `rizer001-Development` links/repositories moved to the renamed
  `0softwaredevelopment0` organization (11 git remotes included).
- Requirement pinned to **Paper 26.2+** — clarified after the api-version
  investigation (plugins with `api-version: 26.2` cannot load on 26.1);
  later migrated to 26.3 (see above).

### Fixed
- **"Discharge!" granted for the Photon Cannon** — obtain-based advancement
  criteria matched the plain vanilla item (shocker and photon cannon are both
  warped fungus on a stick). Criteria for shoker, photon cannon, health meter,
  entity locator and antimatter now require the crafting result's PDC marker
  via the `custom_data` predicate (matched under Bukkit's `PublicBukkitValues`
  storage); the health meter advancement also targeted the wrong base item
  (recovery compass → name tag).
- **Turrets were completely silent** — the beam sweep task was lost during
  the UI-Other module split: `TurretManager.init()` only loaded persisted
  configs and nothing ever called `tick()`. UI-Combat now schedules the sweep
  every 10 ticks and cancels it (+ beam cleanup) on disable.
- **DamageSource builder crash** — Paper 26.3 requires `withDirectEntity`
  when `withCausingEntity` is set: every Blazing Sword hit, burn tick and
  turret beam threw `IllegalArgumentException`. All three builders set both.
- **`/ui addons` removed** — it was dead code (never registered); the
  universal `/ui addon` manager (`list|status|enable|disable|restart`) is the
  only addon command, the README/GUIDE point to `/ui addon list`.
- Standalone `CHANGELOG-1.8.3-beta.3.md` removed (superseded by this file).

[1.8.3-alpha.6]: https://github.com/0softwaredevelopment0/UltimateImprovements/compare/1.8.3-alpha.5...1.8.3-alpha.6
[1.8.3-alpha.7]: https://github.com/0softwaredevelopment0/UltimateImprovements/compare/1.8.3-alpha.6...1.8.3-alpha.7
[1.8.3-beta.4]: https://github.com/0softwaredevelopment0/UltimateImprovements/compare/1.8.3-alpha.7...1.8.3-beta.4
[1.8.3-beta.5]: https://github.com/0softwaredevelopment0/UltimateImprovements/compare/1.8.3-beta.4...1.8.3-beta.5
