# Server Overload Safety Audit — UltimateImprovements

**Date:** 2026-12-26
**Version reviewed:** dev `1.55.0-beta.7` (branch `main`, `fc4e19a3`)
**Scope:** the overload-detection / overload-protection / stress-test subsystem of the plugin family:

| Area | Code |
|---|---|
| Overload warning (MSPT thresholds, staff alerts) | `ui-guard/.../server/ServerOverloadWarning.java`, `ServerOverloadNotify.java` |
| Emergency entity cleanup on overload | `ui-guard/.../server/EmergencyEntitiesKill.java` |
| Redstone lag protection (permanent chunk freeze) | `ui-guard/.../server/RedstoneGuard.java`, `RedstoneGuardListener.java`, `RedstoneGuardTask.java`, `command/subcommands/RedstoneSubcommand.java` |
| Oversized-packet guard | `ui-guard/.../server/PacketGuard.java` |
| Overload / freeze / OOM / shutdown advancements | `ui-guard/.../server/ServerOverloadListener.java`, `ui-world/.../world/ServerFreezeListener.java`, `OutOfMemoryListener.java`, `ShutdownListener.java` |
| Server benchmark / load generator | `ui-guard/.../mechanics/benchmark/**`, `command/subcommands/StressTestSubcommand.java` |
| Module wiring | `ui-guard/.../core/GuardModules.java`, `ui-world/.../core/WorldModules.java` |
| Config defaults / validation | `ui-core/src/main/resources/config/UI-Guard.toml`, `ui-core/.../config/ConfigRules.java` |

**Fix plan:** `docs/Server-Overload-Safety-Fix-Plan.md` (fix types A–F, config keys, delivery sequence).

**Method:** static code review of the classes above plus their callers, scheduler registration, config validation and module lifecycle (soft reload / `/ui modules`). No live server run; findings marked *(verify in game)* need confirmation. Line numbers refer to the commit above and may drift.

**Overall:** the subsystem is feature-complete and has good safety primitives (opt-in stress-test permission, duration/entity caps, crash-recovery snapshot, PDC cleanup), but there are **5 high-severity findings** where the "safety" mechanisms themselves can cause data loss, permanent world changes, or resource leaks on reload. Recommended to fix the High items before treating the overload guard as production-ready.

---

## Summary

| ID | Severity | Finding |
|---|---|---|
| H1 | High | Emergency entity cleanup deletes the most common entity type **every second without any removal cooldown**, across all worlds, including tamed/named/persistent entities and villagers; it also scans every entity list 3–4 times on the main thread while the server is already overloaded |
| H2 | High | The `block` stress test **overwrites real world blocks** (up to 24×24×2 at anchor Y+8, default anchor = the admin or spawn) with no claim/protection check, and `stop()` restores the snapshot blindly, **erasing any player edits** made inside that region during the run |
| H3 | High | Per-tick tasks are leaked / duplicated on module disable or `/ui reload`: `ServerOverloadListener`'s timer handle is discarded, `OutOfMemory` and `ServerFreeze` register timers without `onDisable`, `PacketGuard` re-registers a listener without unregistering the old one |
| H4 | High | `lastTickNanos` / `overloadMs` are `static` and never reset when a module is disabled and re-enabled, so the gap while the module was off is counted as overload/freeze — achievements are falsely awarded right after enabling |
| H5 | High | Redstone chunk blocks are **permanent and unbounded** with no TTL, no cap and no link to why they fired; one MSPT excursion (including one caused by the plugin's own stress test) freezes a player's redstone forever until a manual `/ui redstone unlock` |
| M1 | Medium | Synchronous SQLite calls on the main thread inside the per-tick overload path (`ensureDbLoaded` retried every tick, `persistBlock`, `deleteBlock`), plus `StateStore` from `BlockLoad` |
| M2 | Medium | `ServerOverloadNotify` is global mutable static state: all alerts share one cooldown/timestamp, `EmergencyEntitiesKill` overwrites the warning cooldown, and `broadcastAll` suppresses staff alerts |
| M3 | Medium | `ServerOverloadListener` and `ShutdownListener` grant advancements directly through the Bukkit API, bypassing `Advancements` gating (`advancements.enabled`, `advancements.<id>.enabled`); the overload listener rescans all players every 5 s of continuous overload |
| M4 | Medium | Stress test has no MSPT/TPS circuit breaker: `max_duration_seconds` is only checked inside its own tick task, so a `max` run holds the server in a stall for the configured duration; `0` = unlimited is allowed |
| M5 | Medium | Stress-test `start()` / `stop()` are single-tick synchronous bursts (289 synchronous chunk loads, thousands of `isChunkGenerated` probes, 2000 entity removals, 1152 block restores in one tick) |
| M6 | Medium | `stresstest.entity_type` accepts any `EntityType` (e.g. `WITHER`, `PRIMED_TNT`, `LIGHTNING`, `ENDER_DRAGON`) and spawns it next to the anchor/players — invulnerability does not prevent explosion/block damage or mob attacks |
| M7 | Medium | `PacketGuard.max_packet_size` is dead config (never read); the guard only reacts after the encoder throws, and each oversized packet schedules a main-thread kick task that can pile up during a stall |
| L1 | Low | `server_overload_warning`: `high_mspt > critical_mspt` is not rejected, making the "high" branch unreachable; console warning lines ignore the cooldown |
| L2 | Low | `RedstoneGuard`: stale per-tick counts are carried across a disable/enable and can block a chunk on old data |
| L3 | Low | Blocked chunks still fire `BlockRedstoneEvent` (event not cancelled, only forced to 0) — a redstone clock in a frozen chunk still costs event dispatch |
| L4 | Low | `EmergencyEntitiesKill` counts players in `totalEntities` (limit check off by the online player count) |
| L5 | Low | Two different definitions of "overload" coexist: smoothed `getAverageTickTime()` in warning/kill/redstone guard vs raw per-tick wall-clock gap in the advancement listener |
| L6 | Low | `BlockLoad.start()` builds the test platform before warmup finishes, contaminating the baseline; leftover sweep runs even when `stresstest.enabled = false` |

---

## High-severity findings

### H1 — Emergency entity cleanup is unthrottled and overly destructive

**Where:** `ui-guard/src/main/java/com/ultimateimprovements/server/EmergencyEntitiesKill.java:63-126`, scheduled every 20 ticks in `GuardModules.java:126`.

**Evidence:**
- `run()` fires every second while `getAverageTickTime() >= mspt_threshold` and `totalEntities >= entity_limit`; **there is no cooldown on the removal itself** — `cooldownMs` only gates the chat notification (`broadcastAll(message, cooldownMs)` / `broadcast`, lines 144-149).
- Each firing finds the single most common non-player `EntityType` and executes `entity.remove()` for **every** entity of that type in **every** configured world (all worlds when `kill_worlds = []`, the default). There is no exclusion for tamed animals, named entities, villagers, armor stands, item frames, NPCs, shop/mythic entities, or `Persistent` data.
- Consequences during a sustained overload (e.g. a GC pause, a reactor event, or a stress test): cows are deleted at T+1 s, sheep at T+2 s, pigs at T+3 s, … until the server count falls below `entity_limit` or the top type is something critical (villagers, armor stands with items, player pets).
- The removal path walks `world.getEntities()` **three times** per run (size count line 72, count map line 99, removal line 118), each call copying the full entity list, **on the main thread while MSPT is above the threshold** — the mitigation makes the stall it is trying to fix worse.
- `totalEntities` counts players too (see L4), so the threshold is crossed earlier on populated servers.

**Impact:** irreversible in-game data loss (pets, villagers, named entities, item frames) from a single transient lag event; additional main-thread pressure exactly when the server cannot afford it.

**Recommendation:**
1. Add a real removal cooldown (same as, or separate from, the notification cooldown) and a per-session cap on entities removed.
2. Collect entities **once** per run into a list, count and remove from that list (or remove as you go after picking the type in one pass and a second scan restricted to the hottest chunks).
3. Skip `Player`, `Tameable#isTamed()`, entities with a custom name, `Villager`/`AbstractVillager`, `ArmorStand`, `ItemFrame`, `Painting`, `Minecart`/`Boat` carrying passengers, and anything without the type whitelist (add a config `safe_types` / `protected_types`).
4. Limit removal to the worlds in `kill_worlds` and consider a chunk-local limit instead of a global type wipe.

---

### H2 — `block` stress test overwrites real world blocks and can erase player edits

**Where:** `ui-guard/src/main/java/com/ultimateimprovements/mechanics/benchmark/BlockLoad.java:71-116, 143-166`; anchor resolution `StressTestManager.java:561-567`.

**Evidence:**
- `start()` snapshots two block layers and then writes `Material.STONE` and `Material.REDSTONE_WIRE` at `anchor + (0..side-1, 8..9, 0..side-1)` with `side` up to 24 (`MAX`). No check against protection regions, claims, world border, or nearby players/builds — the blocks may belong to a player's base.
- For a console sender the anchor is the first world's **spawn** (`resolveAnchor`), so a console-run benchmark temporarily rewrites the spawn area; for a player it is the admin's current position.
- `stop()` restores every snapshot entry whenever `!block.getBlockData().matches(saved.data())` — including blocks a player legitimately placed or broke inside the region during the run. Those edits are silently reverted (the platform layer at Y+8 and the dust layer at Y+9). Since the test pins chunks for the whole run, the region is live and editable by players.
- Crash recovery is good (snapshot persisted to `StateStore` before the first edit, restored at next startup), but `restoreLeftoverRegion` also blindly overwrites `setBlockData(data, false)` at those coordinates at startup, with the same "clobber newer player edits" property.

**Impact:** temporary griefing of real builds for the duration of a benchmark, and permanent loss of any player edits inside the 24×24 footprint while a test is running or after a crash. Protection plugins see raw block changes (may cancel/cancel-log them).

**Recommendation:**
- Refuse to run `block` at an anchor that is inside a protected region / claim / near a player base, or require an explicit `--confirm` and only allow it in a configured benchmark world.
- Prefer building the platform in air above a chosen Y where the snapshot is all air (e.g. Y ≥ 250 in the overworld) instead of on top of arbitrary terrain, so restore does not clobber player-edited blocks.
- On restore, only revert blocks that still match what the generator last placed (track placed state) rather than overwriting every snapshot entry blindly.
- Document in the wiki that the benchmark modifies the world around the executor.

---

### H3 — Task / listener leaks and duplicates on module disable or reload

**Where:**
- `ServerOverloadListener.java:80` — `Bukkit.getScheduler().runTaskTimer(plugin, ...)` return value discarded; `GuardModules.java:118-140` cancels only `overloadTask` (EmergencyEntitiesKill) and `warningTask`, never the advancement listener task.
- `OutOfMemoryListener.java:59` and `ServerFreezeListener.java:66` — timers registered with the return value discarded; the modules in `WorldModules.java:164-176` are `SimpleModule`s whose `onDisable` is a no-op.
- `PacketGuard.java:56-64, 73` — `init()` creates a new instance and registers a new listener; the `PacketGuard` module in `GuardModules.java:74-78` has no `onDisable`, so the previous listener/instance stays registered on `/ui reload` (the injected map is per-instance as well).

**Evidence:** on a soft reload `ModuleManager.register` disables and replaces the existing module (`ModuleManager.java:61-72`), calling `onDisable`, then re-runs registration → `onInit`. Any timer whose handle was not kept continues running alongside the new one. Reloading twice leaves two advancement-scan tasks, two OOM sweeps, two freeze detectors, two entity-cleanup tasks, two warning tasks (the last two are only cancelled for the previous instance). `/ui modules` disable has the same effect for the modules without `onDisable` cleanup.

**Impact:** every `/ui reload` or module toggle multiplies per-tick work; `ServerOverloadListener` keeps granting while its module is disabled; multiple PacketGuard listeners and injected entries accumulate.

**Recommendation:** store and cancel every `BukkitTask` in the owning module's `onDisable` (pass a handle back from `register`, or register the task inside the module), and give `PacketGuard` / `OutOfMemoryListener` / `ServerFreezeListener` proper unregister/disable hooks (store the listener instance and call `HandlerList.unregisterAll`; cancel the timers and zero the static state).

---

### H4 — Static timestamps are not reset across disable/enable → false overload / freeze awards

**Where:** `ServerOverloadListener.java:32-33, 53-73, 80`; `ServerFreezeListener.java:29, 45-59, 66`.

**Evidence:** both detectors keep `lastTickNanos` (and `overloadMs`) in `static` fields that are only written inside `tick()`. If the module is disabled (or the addon soft-reloaded, `/ui modules ServerOverload off`) for longer than the threshold and then enabled again, the very first tick computes `now - lastTickNanos` from the **previous run** before the disable:
- `ServerFreezeListener`: gap ≥ `freeze_seconds` → immediately awards "The server has not responding!" to every online player even though no freeze happened.
- `ServerOverloadListener`: gap > 50 ms adds that whole gap to `overloadMs` (≥ 5 s → immediate award).
- The same stale gap occurs after any scheduler hiccup where the listener was not running.

**Impact:** false achievements (and their XP rewards, 100/150 XP) to everyone online after re-enabling, and wrong overload state carried into the new run.

**Recommendation:** reset `lastTickNanos = 0` and `overloadMs = 0` in `register()` (and, ideally, in a new `disable()`/`unregister()`), and only accumulate when the gap is a plausible single-tick delay (e.g. ignore gaps above a sanity ceiling or treat them as a freeze event for a separate detector).

---

### H5 — Redstone chunk freeze is permanent, unbounded, and can be triggered by the plugin's own stress test

**Where:** `RedstoneGuard.java:126-170` (tick/block), `RedstoneGuardListener.java:19-26`, `RedstoneGuard.java:172-188` (manual unlock only).

**Evidence:**
- A chunk whose iteration counter exceeds `chunk_iterations_limit` (default 10) is blocked **forever** the moment `getAverageTickTime() > mspt_threshold` (default 50). The only release path is an admin running `/ui redstone unlock <number>`. There is no TTL, no "unblock automatically when MSPT recovers", no maximum number of blocked chunks (the `blockedChunks` map and DB table grow without bound), and no way for a player to appeal in-game.
- The trigger is purely a global MSPT average: a GC pause, a world save, a `block`/`selector` stress test, or an unrelated plugin spike that happens to coincide with a normal redstone contraption (even a door or a comparator line over the limit) freezes a legitimate player's chunk permanently.
- `notifyPlayersInChunk` only tells players currently standing in the chunk; the owner may be elsewhere and learns about it later.
- Blocking still lets `BlockRedstoneEvent` fire for every update in that chunk at `LOWEST` (only `setNewCurrent(0)`), so a redstone clock keeps costing event dispatch forever (see L3).

**Impact:** permanent, hard-to-reverse gameplay change to players' builds from a single transient load event; a player redstone machine is disabled across restarts forever (state persisted in `redstone_blocks`) unless staff finds and unlocks it.

**Recommendation:**
- Make the block temporary by default: auto-unblock when MSPT has been below the threshold for N seconds (or with a configurable TTL / max block duration), keep permanent blocks only behind an explicit config option or staff action.
- Add a cap on simultaneous blocked chunks and a cooldown between blocks.
- Reserve the "forever" mode for chunks that re-trigger after a cool-down, and notify the chunk owner / log the triggering iteration count so staff can judge.
- Never block chunks while a stress test is running (let the benchmark finish first, or exclude the stress test's own activity).

---

## Medium-severity findings

### M1 — Synchronous SQLite on the main thread in the overload path

**Where:** `RedstoneGuard.java:131, 166, 180, 254-324` (`ensureDbLoaded`, `persistBlock`, `deleteBlock`); `BlockLoad.java:205-219` (`StateStore.put`/`remove`).

**Evidence:** `tick()` calls `ensureDbLoaded()` on every tick; while the DB is not connected it retries, and once connected it runs a blocking `SELECT` over the whole `redstone_blocks` table and clears/reloads the maps. If the DB connection fails or the table is locked, every tick re-runs the query. `persistBlock` (on block) and `deleteBlock` (on unlock) execute synchronous `INSERT`/`DELETE` inside the main-thread tick/unlock handler — i.e. the block decision and the DB write both happen while the server is already over the MSPT threshold. `StateStore` is also synchronous on the main thread from `BlockLoad`.

**Impact:** main-thread stalls under load, retry storms when the DB is unhealthy, and a feedback loop (overload → DB write → longer tick → more overload).

**Recommendation:** run DB load/persist/delete asynchronously (the decision to block must stay synchronous; the write can be queued and flushed async, with an in-memory source of truth), back off `ensureDbLoaded` retries (e.g. every 5 s) and don't retry while MSPT is above the threshold. Cache nothing that requires a query inside `tick()`.

---

### M2 — Shared mutable notification state drops alerts

**Where:** `ServerOverloadNotify.java:10-52`; usages `ServerOverloadWarning.java:39, 60, 76`, `EmergencyEntitiesKill.java:144-149`, `RedstoneGuard.java:182, 224`.

**Evidence:** `lastBroadcastTime`, `cooldownMs`, and `cooldownEnabled` are static and shared by every caller. `EmergencyEntitiesKill.run()` calls `ServerOverloadNotify.setCooldownMs(cooldownMs)` on **every removal** (line 147), overwriting the cooldown configured for `server_overload_warning` (line 39) — and that overwrite happens before the `broadcast(message)` that uses it. `broadcastAll(message, cooldownMillis)` shares `lastBroadcastTime` with `broadcast(...)`, so an emergency-kill broadcast to all suppresses the next staff warning/critical alert (and vice versa); an unlock notification can be swallowed by an unrelated warning.

**Impact:** critical overload alerts silently disappear during exactly the events where staff need them; config knobs interact unpredictably.

**Recommendation:** make cooldown per notification channel (enum + per-channel timestamps), and remove the `setCooldownMs` side effect from `EmergencyEntitiesKill` (pass the cooldown per call, like `broadcastAll` already does).

---

### M3 — Overload/shutdown advancements bypass achievement gating

**Where:** `ServerOverloadListener.java:38-50`; `ShutdownListener.java:24-38`; compare `Advancements.grant` (`ui-core/.../advancement/Advancements.java`).

**Evidence:** `ServerOverloadListener.grant` and `ShutdownListener.grantToAllOnline` resolve `Bukkit.getAdvancement(...)` and call `awardCriteria("1")` directly, so `advancements.enabled = false` and `advancements.server_overload.enabled = false` / `advancements.halt_the_plugin.enabled = false` are ignored (unlike `OutOfMemoryListener`/`ServerFreezeListener`, which go through `Advancements.grant` and respect the gate). `ServerOverloadListener.tick()` loops over all online players and calls `getAdvancementProgress` every 5 s of continuous overload, even after the achievement is already done for everyone (idempotent, but repeated work during lag).

**Impact:** config toggles for those achievements do not work; inconsistency across the four overload advancements; minor extra work during the worst moment.

**Recommendation:** route both through `Advancements.grant(player, "server_overload" / "halt_the_plugin")` (it already checks `isEnabled` and advancement null), and break out of the overload-loop early if no player still needs it (e.g. remember that all online players were granted / cache a flag until a join).

---

### M4 — No load circuit breaker in the stress test

**Where:** `StressTestManager.java:262-288` (onTick), `ConfigRules.java:791` (`0..86400`).

**Evidence:** the only automatic stop is `max_duration_seconds`, compared against wall-clock inside the 1-tick task. If a `max` run stalls the server in a long tick, the test keeps running until the tick returns and the next `onTick` notices the elapsed time; while it is stalled the server is unresponsive for the configured duration (default 300 s, allowed up to 86 400 s or unlimited via `0`). There is no MSPT/TPS threshold that aborts the run, no warning when the server is already overloaded before the run starts, and no "cooldown" after an aborted run.

**Impact:** an administrator can freeze the server for minutes, and the stress test interacts badly with the overload guard (it can trigger H1/H5 against real players' entities/redstone while the benchmark is the actual load source).

**Recommendation:** add `stresstest.abort_mspt` (e.g. 100 ms sustained for N samples) that finishes the run with a dedicated reason; refuse to start when current MSPT already exceeds a guard threshold (unless overridden); disallow or penalize `max_duration_seconds = 0`; suppress EmergencyEntitiesKill and RedstoneGuard decisions while a stress test is active.

---

### M5 — Stress-test start/stop are synchronous single-tick bursts

**Where:** `ChunkLoad.java:97-139, 171-198`; `EntityLoad.java:90-103`; `BlockLoad.java:143-166`; `SelectorLoad.java:42-62`.

**Evidence:**
- `ChunkLoad`: at `MAX`, one cycle moves 17×17 = 289 chunks synchronously (`world.getChunkAt(x, z, true)` loads on the main thread). `stop()` synchronously calls `getChunkAt(..., true)` for every previously loaded chunk that the run unloaded, in one tick. `collectRing` calls `world.isChunkGenerated` on every boundary candidate — up to a few thousand calls in `start()` (may touch region files).
- `EntityLoad.stop()` removes up to `max_entities` (default 2000, allowed up to 100 000 in config validation) in a single tick.
- `BlockLoad.stop()` restores up to 24×24×2 = 1152 blocks synchronously (each with a data compare and possibly `setBlockData`).
- `SelectorLoad.tick()` copies the global entity list `BASE_ITERATIONS * multiplier` (up to 64) times per cycle at `MAX`.

**Impact:** the "stop" command is itself a load spike; with high config values (especially `max_entities` at 100 000) the cleanup tick can stall the server.

**Recommendation:** clamp `max_entities` to a sane upper bound in `ConfigRules` (e.g. 10 000); spread cleanup over ticks (restore N blocks / remove N entities / reload M chunks per tick) with the run marked as `STOPPING`; throttle `ChunkLoad` loads per tick at high power; cache `isChunkGenerated` results or limit the scan.

---

### M6 — `stresstest.entity_type` accepts dangerous entity types

**Where:** `EntityLoad.java:49-53, 77-98`; `ConfigRules.java:794` (only `notBlank`, max 32 chars).

**Evidence:** any Bukkit `EntityType` name is accepted. `spawnEntity(spot, entityType)` is called at the anchor ±2.5 blocks (default anchor: the executing player / spawn). `setInvulnerable(true)` protects the spawned entity from damage, but does **not** stop:
- `PRIMED_TNT` / `MINECART_TNT` fuses and explosions,
- `LIGHTNING_BOLT` strikes and fire,
- `WITHER` / `ENDER_DRAGON` block destruction and attacks,
- hostile mobs attacking nearby players (the mob itself is invulnerable, players are not),
- `FALLING_BLOCK`, `FIREWORK_ROCKET`, etc.

**Impact:** an admin-configured or typo'd benchmark can grief terrain or damage players around the anchor; the "benchmark" turns into a live hazard.

**Recommendation:** restrict `entity_type` to a safe allow-list (e.g. passive mobs / armor stands / item entities), validate it in `ConfigRules` or at config load, and fall back to `COW` with a warning otherwise. Optionally exclude `Mob` AI targeting players by using non-hostile defaults.

---

### M7 — `PacketGuard.max_packet_size` is dead config and kick scheduling can pile up

**Where:** `PacketGuard.java:74-81` (reloadConfig), `PacketGuard.java:219-229` (kick).

**Evidence:** `UI-Guard.toml` ships `[packet_guard] max_packet_size = 7000000`, but `reloadConfig()` never reads it; the guard only catches `PacketTooLargeException` raised by the server's encoder (8 MB protocol limit). It is therefore a friendlier error message, not a size limit. On each caught exception it schedules `Bukkit.getScheduler().runTask(...)` to kick the player on the main thread; a client that repeatedly triggers the encoder error queues kick tasks on a thread that may already be stalled by the overload.

**Impact:** operators believe a 7 MB limit is enforced when it is not; repeated oversized packets can queue work on the main thread during lag.

**Recommendation:** either implement the configured limit (e.g. disconnect / cancel the oversized write before encoding, or document it as informational) or remove the dead key. Coalesce kicks per player (one pending kick per UUID) and use the player's own scheduler handle/channel close rather than unbounded main-thread tasks.

---

## Low-severity findings

- **L1 — Threshold ordering and console spam** (`ServerOverloadWarning.java:36-39, 50-82`; `ConfigRules.java:622-625`). `high_mspt > critical_mspt` is accepted and makes the "high" branch unreachable. The two `ConsoleLogger.log` calls are not cooldown-gated, so MSPT oscillating around a threshold logs once per second. Validate `critical >= high` in `ConfigRules` and route console lines through the same per-channel cooldown as the chat alerts.
- **L2 — Stale iteration counts across disable/enable** (`RedstoneGuard.java:95-100, 126-138`). `recordIteration` returns early when disabled and `tick()` returns before draining `currentTickCounts`; counts accumulated before a disable survive and are evaluated by the first tick after re-enabling. Clear the map when disabled or at the start of `tick()` when `!enabled`.
- **L3 — Frozen chunks still generate redstone events** (`RedstoneGuardListener.java:19-26`). The handler sets `newCurrent = 0` but does not cancel the event; a redstone clock inside a blocked chunk still runs through the event pipeline every update. Consider cancelling the event (`event.setNewCurrent(0)` plus `event.setCancelled(true)` where applicable) or throttling.
- **L4 — Entity limit counts players** (`EmergencyEntitiesKill.java:70-74, 99, 119`). `world.getEntities()` includes players, so the count used against `entity_limit` is inflated by the online player count before players are skipped later.
- **L5 — Inconsistent overload metric** (`ServerOverloadWarning.java:50`, `EmergencyEntitiesKill.java:65`, `RedstoneGuard.java:140` vs `ServerOverloadListener.java:56-60`). `Bukkit.getServer().getAverageTickTime()` is a smoothed server average, while the advancement listener measures raw per-tick wall-clock gaps (including GC pauses and scheduling jitter). The two can disagree about whether the server is "overloaded"; document the metric or share a single MSPT provider.
- **L6 — Warmup baseline and leftover sweep details** (`StressTestManager.java:190-225, 262-273`, `scheduleLeftoverSweep` at `:603-621`; `BlockLoad.java:71-116`). `BlockLoad.start()` modifies the world before the warmup ends, so the baseline samples can include platform setup. The startup leftover sweep runs 40 ticks after every module init regardless of `stresstest.enabled` and scans all entities / may restore blocks synchronously. Defer `BlockLoad` world changes until `beginLoad()`, gate the sweep on `stresstest.enabled`, and keep the sweep cheap.

---

## What is already done well

- `/ui stresstest` is guarded by `ui.command.stresstest`, default `FALSE`, and deliberately excluded from wildcard implications (`Permissions.java:789`).
- Stress-test runs have warmup, duration limit, an entity cap, PDC markers + startup sweep for leftover entities, a persisted block-region snapshot taken **before** the first modification, plugin chunk tickets for the block region, and cleanup on explicit stop, timeout, error, module disable and reload.
- `BlockLoad` restore uses `applyPhysics = false`, avoiding a final neighbor-update storm; crash restore is retried if any block fails.
- `EntityLoad` uses `isDead()` (not `isValid()`) when pruning, so entities in unloaded chunks are not leaked out of the cap.
- Config rules validate ranges for the overload thresholds, entity limit, redstone iteration limit, warmup/interval/duration and `max_entities`.
- `OutOfMemoryListener` and `ServerFreezeListener` use `Advancements.grant` (gated + idempotent); `ShutdownListener` is wired through `CoreHooks.setShutdownGranter` from `WorldModules`.
- The server-overload module properly cancels its emergency-kill and warning tasks on disable (the advancement listener task is the exception — H3).

---

## Suggested fix order

1. **H1** (entity cleanup): removal cooldown + single-pass collection + protected-type exclusions.
2. **H4** + **H3** (static state reset, task handle storage/unregister on disable).
3. **H2** (block test anchor/claim safety and non-clobbering restore) and **H5** (temporary redstone blocks + cap/cooldown; exclude stress-test activity).
4. **M4**, **M6**, **M5** (stress-test circuit breaker, entity-type allow-list, tick-sliced cleanup/clamps).
5. **M1**, **M2**, **M3** (async DB, per-channel notification cooldown, advancement gating).
6. **M7** and the Low items.

## Verification checklist (in game, after fixes)

- [ ] Sustained overload (e.g. `block` benchmark) removes at most one batch per cooldown and never touches tamed/named entities.
- [ ] Running `block` near a built-up area is refused or confined to a safe location; edits made in the region during the run survive `stop()`.
- [ ] Toggle `ServerOverload` / `OutOfMemory` / `ServerFreeze` modules off and on after >10 s idle: no advancement awarded on the first tick, no duplicate scan tasks in `/ui modules`/timings.
- [ ] `/ui reload` twice: packet-guard handler present once per channel, one warning/kill/advancement task each.
- [ ] Redstone chunk blocked by a transient spike auto-recovers when configured to do so; `/ui redstone list` reflects state.
- [ ] `stresstest.entity_type = WITHER` is rejected/falls back to COW.
- [ ] `stresstest.max_entities` above the clamp is rejected by config validation; `stop` during a `MAX` run does not stall for seconds.
- [ ] `advancements.enabled = false` suppresses `server_overload` and `halt_the_plugin`.
- [ ] `server_overload_warning` cooldown setting is not overwritten by an emergency entity cleanup; both alerts arrive.
