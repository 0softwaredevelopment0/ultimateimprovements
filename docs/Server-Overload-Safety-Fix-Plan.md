# Server Overload Safety — Fix Plan

**Companion to:** `docs/Server-Overload-Safety-Audit.md` (finding IDs H1–H5, M1–M7, L1–L6).
**Date:** 2026-12-26
**Status:** plan only — nothing implemented yet.

The fixes are grouped into **types** so they can be delivered and reviewed independently: pure logic + tests first, then in-place behavior fixes, then additive config, then persistence/slicing, then world safety, then docs. Each group maps to its own branch / PR-sized batch and can ship without the others (no cross-group compile dependency except where noted).

---

## Fix types overview

| Type | What it is | Findings | Risk | Size |
|---|---|---|---|---|
| **A. Pure policy + unit tests** | Extract decision logic (cooldowns, policies, meters) into Bukkit-free classes with JUnit 5 tests; wire them in afterwards | H1, H4, H5, M2, M4, M6, L1, L2 | low | M |
| **B. In-place behavior fixes** | Correctness fixes with no new config keys and no new files unless needed | H1, H3, H4, M2, M3, L3, L4 | medium | M |
| **C. Additive config + validation** | New `UI-Guard.toml` keys with safe defaults, `ConfigRules` validation, templates | H1, H5, M2, M4, M6, L1 | low | M |
| **D. Persistence / async / tick slicing** | Move DB work off the main thread, back off retries, spread start/stop bursts across ticks | M1, M5 | medium-high | L |
| **E. Stress-test world safety** | Anchor policy, ownership-aware restore, defer world edits to load phase | H2, H5, M6, L6 | medium | M |
| **F. Docs + verification** | Wiki/CHANGELOG updates, in-game checklist, optional timing check | all | low | S |

Order of delivery: **A → B (+C minimal) → E → D → remaining C → F**. A and B together close the 5 High findings except the stress-test world side of H2/H5, which E closes. C/D can trail once defaults are decided.

---

## Type A — pure policy classes + tests

Goal: make every overload decision unit-testable without a running server; Bukkit classes become thin adapters.

**Location:** `ui-guard/.../mechanics/benchmark/`, `ui-guard/.../server/` for the adapter, new package `ui-guard/.../server/policy/` for pure classes. Tests in `ui-guard/src/test/java/com/ultimateimprovements/...` (JUnit 5 is already configured in `ui-guard/build.gradle`).

| New class | Purpose | Unit tests |
|---|---|---|
| `OverloadMeter` | Accumulates raw tick gap; `reset()`; ignores first tick and implausible gaps; returns `isOverloaded()`. Used by `ServerOverloadListener` (H4, L5) | first tick ignored; reset clears gap; gap above sanity ceiling does not accumulate; continuous >50 ms reaches 5000 ms; a normal tick resets |
| `NotificationThrottle` | Per-channel cooldown map (`enum Channel { WARNING, CRITICAL, ENTITY_KILL, REDSTONE, UNLOCK }`), `tryAcquire(channel, now, cooldownMs)` returns boolean. Replaces static `lastBroadcastTime`/`cooldownMs` (M2) | channels are independent; cooldown 0 always passes; timestamp only advances on acquire |
| `EntityCleanupPolicy` | Given entity descriptors (`type`, tamed, named, player, persistent…) and config, returns the type to remove and whether it is allowed; protects a configured set of types (H1, L4) | players never counted; tamed/named/villager/armor-stand excluded; protected-type list respected; empty result when nothing eligible |
| `RedstoneBlockPolicy` | Decides whether a chunk may be blocked: min iterations, global cooldown, max blocked chunks, suspend-while-stress-test; tracks auto-unblock deadlines (H5, L2) | iteration threshold; cap reached → refused; cooldown blocks immediate re-block; expired entries returned for unblocking; stale-count clear |
| `StressTestSafetyPolicy` | Given last N MSPT samples + elapsed time + config, returns `CONTINUE` / `ABORT_MS` / `ABORT_DURATION` (M4) | sustained threshold triggers abort; single spike below window does not; duration 0 handling; samples window |
| `EntityTypeAllowlist` | Parses config string → safe `EntityType` set (cow/sheep/pig/chicken/…/armor stand/item); falls back to `COW` and reports invalid (M6) | known safe accepted; `WITHER`/`PRIMED_TNT`/`LIGHTNING`/`ENDER_DRAGON` rejected; unknown → fallback |

Wiring in **Type B**: adapters construct the policy from config on reload (`GuardModules.onReloadConfig`), keep instances in the module, no statics with cross-lifecycle state.

**Acceptance:** all new tests pass; existing `ui-guard` tests unchanged; no behavior change yet (classes unused until B/C).

---

## Type B — in-place behavior fixes (no new config)

These close most High findings using existing config keys and safe hard-coded defaults.

### B1 — Entity cleanup rework (H1, L4) — *`EmergencyEntitiesKill.java`*
- One collection pass per run: build `List<Entity>` (skipping `Player` before counting), compute counts and pick the type from the same list.
- Apply `EntityCleanupPolicy` (Type A) with a hard-coded default protected set (tamed, named, villager, armor stand, item frame/painting, vehicles with passengers).
- Add a **removal cooldown** equal to `notification_cooldown_ms` (or new key in C) — no second removal until the cooldown expires; one removal per run.
- Remove only from the collected list, not a fresh `world.getEntities()`.
- Skip the whole run while a stress test is active (`StressTestManager.getInstance().isActive()`), so the benchmark's own load is not blamed on players' entities.

### B2 — Task handle ownership (H3) — *`GuardModules.java`, `ServerOverloadListener.java`, `OutOfMemoryListener.java`, `ServerFreezeListener.java`, `PacketGuard.java`, `WorldModules.java`*
- `ServerOverloadListener.register` returns the `BukkitTask`; `GuardModules` stores it and cancels on `onDisable`.
- Add `unregister()` (or store the task in the module) for `OutOfMemory`, `ServerFreeze`: cancel timer, null the static state; override `onDisable` in `WorldModules` for both modules.
- Give `PacketGuard` an instance field/static `shutdown()` that unregisters the listener (`HandlerList.unregisterAll(instance)`), clears the injected map and removes the Netty handler from online players; call from module `onDisable`.
- Guard against double registration in `PacketGuard.init` (reuse/disable existing instance first).

### B3 — State reset on enable/disable (H4) — *`ServerOverloadListener.java`, `ServerFreezeListener.java`*
- `register()` calls `OverloadMeter.reset()` / sets `lastTickNanos = 0` before scheduling.
- `ServerFreezeListener`: same reset; optionally ignore the first tick after start.

### B4 — Notification channels (M2) — *`ServerOverloadNotify.java`, callers*
- Replace static `cooldownMs`/`lastBroadcastTime` with `NotificationThrottle` channels.
- `broadcast(channel, message)`, `broadcastAll(channel, message, cooldownMs)`; `ServerOverloadWarning` uses `WARNING`/`CRITICAL` channels, `EmergencyEntitiesKill` uses `ENTITY_KILL`, `RedstoneGuard` uses `REDSTONE`/`UNLOCK`.
- Remove `EmergencyEntitiesKill`'s `setCooldownMs` call; the warning cooldown set on reload no longer gets overwritten.

### B5 — Achievement gating (M3) — *`ServerOverloadListener.java`, `ShutdownListener.java`*
- Route through `Advancements.grant(player, "server_overload")` / `Advancements.grant(player, "halt_the_plugin")`; delete the local `awardCriteria` duplication.
- In the overload loop, break early once all currently online players are granted (track granted UUIDs or stop when no progress changed); clear that set on join.

### B6 — Small correctness fixes (L2, L3, L4)
- `RedstoneGuard.tick()`: if `!enabled` clear+drain `currentTickCounts` before returning (L2).
- `RedstoneGuardListener`: cancel the event after `setNewCurrent(0)` where the event supports it, or document why not; at minimum count only non-cancelled events (L3).
- Player exclusion before counting (part of B1).

### B7 — Threshold validation (L1) — *`ConfigRules.java`* (part of C's validation work, but the rule itself is behavior)
- Add a cross-field rule or clamp: if `high_mspt > critical_mspt`, log a validation warning and use `critical` as both thresholds (or reject with existing config-validation error mechanism).

**Acceptance:** in-game check of H1 (kill list respects exclusions + cooldown), H3/H4 (toggle module on/off after idle → no duplicate tasks, no false awards), M2 (alerts independent), M3 (`advancements.enabled=false` suppresses the two).

---

## Type C — additive config keys + validation

All keys go in `[redstone_guard]`, `[emergency_entity_kill]`, `[server_overload_warning]`, `[stresstest]` of `ui-core/src/main/resources/config/UI-Guard.toml`, with `ConfigRules` entries and comment headers in the same style as existing keys. Existing installs get defaults through the normal config-repair path (no migration block needed; keys are additive).

### C0 — Alert firing thresholds: current state and target model

**What fires today** (all values are defaults; line refs in the audit):

| Signal | Metric | Threshold | Sustain window | Cooldown / reset | Where configured |
|---|---|---|---|---|---|
| Overload high warning | `Bukkit.getAverageTickTime()` (smoothed) | `>= 40 ms` | none — edge on next 1 s check | re-alerts on re-crossing; chat cooldown `30 s` (shared static, overwritten by entity kill) | `[server_overload_warning] high_mspt` |
| Overload critical warning | same | `>= 50 ms` | none — edge | same shared cooldown | `critical_mspt`, `notify_cooldown_seconds` |
| Emergency entity kill | same | `>= 50 ms` and `totalEntities >= 1000` | none — fires every second while true | **no removal cooldown**; notification `30 s` | `[emergency_entity_kill] mspt_threshold`, `entity_limit` |
| Redstone chunk block | same | `> 50 ms` and chunk iterations `> 10` in that tick | none — 1 chunk per tick | permanent, no cooldown, no cap | `[redstone_guard] mspt_threshold`, `chunk_iterations_limit` |
| `server_overload` achievement | raw wall-clock tick gap | `> 50 ms` per tick | continuous accumulated `5000 ms`; one normal tick resets | re-arms after award (idempotent) | hard-coded (`ServerOverloadListener`) |
| `server_not_responding` achievement | raw tick gap | `>= 10 s` single gap | single event | none | `[advancements] server_not_responding.freeze_seconds` |
| `out_of_memory` achievement | heap used / max heap | `>= 95 %` | single 1 s sweep | none | `advancements.out_of_memory.threshold_percent` |
| Stress-test abort | — | **none today** | — | duration only (`300 s`) | — |

Problems this creates (ties to L1, L5, M2, H1, H5, M4): two different definitions of "MSPT" (smoothed server average vs raw per-tick gap), destructive actions have **no sustain window** (one 1 s average sample fires a kill/block/abort), alerts have no recovery hysteresis (flap/re-alert), thresholds live in 4 places and partially hard-coded, and the advancement threshold cannot be configured at all.

**Target model — one meter, one meaning, explicit per-action gates:**

1. **Single MSPT source** (`OverloadMeter`, Type A): sample the wall-clock gap between consecutive scheduler ticks, keep a ring buffer of the last `sample_window_ticks` (default `100` = 5 s — same meaning as Paper's average tick time), expose `averageMspt()`, `peakMspt()`, and `sustainedAbove(thresholdMs, seconds)`. Replace every `Bukkit.getAverageTickTime()` call (warning, emergency kill, redstone guard, stress test) and the raw-gap logic of `ServerOverloadListener` with this meter, so "MSPT" means the same thing everywhere (fixes L5).
2. **Two kinds of thresholds, different firing rules:**
   - **Advisory alerts** (high / critical warnings) — fire on the **first** sample that crosses the threshold (fast, what staff wants), but use **recovery hysteresis** before they can re-fire: consider the alert cleared only after `averageMspt() < threshold - recovery_hysteresis_mspt` (default `5 ms`) for `recovery_seconds` (default `10 s`). This replaces the current `warnedHigh = false` edge reset, which re-alerts on every oscillation. Per-channel cooldowns (M2) still deduplicate chat output.
   - **Remediation actions** (entity kill, redstone block, stress-test abort) — require the threshold to be held for a **sustain window** (`sustain_seconds`, default `5 s`), so a single spike or a garbage-collection pause never triggers a destructive action. After acting, each action respects its own cooldown (`removal_cooldown_ms`, `block_cooldown_seconds`, abort ends the run).
3. **Consistent, explicit keys** (existing keys keep their names and meaning; only new keys are listed):

| New key | Default | Range | Applies to |
|---|---|---|---|
| `server_overload_warning.recovery_hysteresis_mspt` | `5.0` | `0..1000` | high + critical warning clearing |
| `server_overload_warning.recovery_seconds` | `10` | `0..600` | high + critical warning clearing |
| `server_overload_warning.metric` | `"average"` | `"average"` / `"raw"` | switch the meter to raw per-tick gaps (debug/compat) |
| `emergency_entity_kill.sustain_seconds` | `5` | `0..600` | must hold `mspt_threshold` this long before cleanup |
| `redstone_guard.sustain_seconds` | `5` | `0..600` | must hold `mspt_threshold` this long before a chunk is blocked |
| `advancements.server_overload.threshold_mspt` | `50.0` | `0..10000` | `server_overload` achievement (replaces hard-coded 50) |
| `advancements.server_overload.sustain_seconds` | `5` | `0..600` | continuous overload required for the achievement (replaces hard-coded 5000 ms) |

4. **Validation rules** (`ConfigRules` + reload-time cross-field check):
   - `critical_mspt >= high_mspt` (B7/L1).
   - `recovery_hysteresis_mspt < high_mspt` (so the hysteresis never reaches 0).
   - `emergency_entity_kill.mspt_threshold >= server_overload_warning.high_mspt` (optional warning if a remediation fires below the warning level).
   - `stresstest.abort_mspt == 0` or `>= high_mspt`.
   - `redstone_guard.mspt_threshold` and `emergency_entity_kill.mspt_threshold` remain independent keys (operators may tune them separately) but defaults stay aligned at 50 ms.
5. **Alert vs. action during a stress test:** warnings keep firing (operators should see the load they asked for), remediation actions do not (`suspend_during_stresstest`, default true) — the stress test's own `abort_mspt` (default `100 ms` sustained `5 s`) is the only automatic stop.
6. **Documentation:** units are milliseconds of the 5 s average unless `metric = "raw"`; the in-game `/ui modules`/wiki text and the audit checklist should state the exact thresholds. Recommend a small startup log line summarising the active thresholds on `/ui reload`.

**Default firing timeline (recommended defaults):**

| Condition (5 s average) | When it fires |
|---|---|
| `>= 40 ms` | high warning immediately (re-arms only after `< 35 ms` for `10 s`) |
| `>= 50 ms` for `5 s` | critical warning (immediately on crossing) + redstone block allowed + emergency entity kill eligible (its own `30 s` removal cooldown, capped batch) |
| `>= 100 ms` for `5 s` | stress test aborts with reason `overload` |
| raw tick gap `> 50 ms` accumulated `5 s` | `server_overload` achievement (kept on the raw meter to preserve its "5 continuous seconds of laggy ticks" meaning, now configurable) |
| raw tick gap `>= 10 s` | `server_not_responding` achievement |
| heap `>= 95 %` | `out_of_memory` achievement |

Open question for the owner: should the `server_overload` achievement stay on raw per-tick gaps (current behavior, more sensitive) or switch to the same 5 s average `>= 50 ms` used by the warnings? Keeping raw + configurable is the default proposal.

| Key | Default | Type / range | Finding |
|---|---|---|---|
| `emergency_entity_kill.removal_cooldown_ms` | `30000` | int, `0..3600000` | H1 |
| `emergency_entity_kill.max_removed_per_run` | `500` (0 = unlimited) | int, `0..100000` | H1 |
| `emergency_entity_kill.protected_types` | `["VILLAGER","WANDERING_TRADER","ARMOR_STAND","ITEM_FRAME","PAINTING"]` | string list | H1 |
| `emergency_entity_kill.suspend_during_stresstest` | `true` | bool | H1/H5 |
| `redstone_guard.auto_unblock_after_seconds` | `0` (0 = current forever behavior, opt-in temporary) | int, `0..86400` | H5 |
| `redstone_guard.max_blocked_chunks` | `64` | int, `1..10000` | H5 |
| `redstone_guard.block_cooldown_seconds` | `5` | int, `0..3600` | H5 |
| `redstone_guard.suspend_during_stresstest` | `true` | bool | H5 |
| `server_overload_warning.console_log` | `true` | bool | L1 |
| `stresstest.abort_mspt` | `100.0` (0 = disabled) | double, `0..10000` | M4 |
| `stresstest.abort_after_seconds` | `5` | int, `1..300` | M4 |
| `stresstest.refuse_when_overloaded` | `true` | bool | M4 |
| `stresstest.allowed_entity_types` | `["COW","SHEEP","PIG","CHICKEN","ZOMBIE","SKELETON","ARMOR_STAND"]` | string list | M6 |
| `stresstest.max_entities` | tighten validation to `1..10000` (was `0..100000`) | int | M5 |

Decisions needed from the owner:
1. Should `auto_unblock_after_seconds` default to `0` (preserve current behavior) or to e.g. `300` (change default to temporary)? Recommended: `300`, with `0` as the escape hatch — but it changes current behavior.
2. Is the default `protected_types` set acceptable, or should it be empty and leave protection to the operator?
3. Should the stress test default `max_duration_seconds` remain 300 and refuse `0` unless an explicit `allow_unlimited = true`?
4. Alert threshold defaults (C0): keep `high = 40 ms`, `critical = 50 ms` on the 5 s average, with `recovery_hysteresis_mspt = 5`, `recovery_seconds = 10`, and `sustain_seconds = 5` for kill/block/abort? Should the `server_overload` achievement stay on raw per-tick gaps (configurable) or also move to the 5 s average?

Also **ConfigRules / template tests** (ui-core): extend `ConfigRepairTest` or add a focused `GuardConfigTemplateTest` asserting every new key exists in `UI-Guard.toml` with the same default as `ConfigRules` / runtime default.

**Acceptance:** `/ui reload` after editing each new key takes effect; invalid values are clamped/reported by the existing config validation path; old configs keep working with defaults.

---

## Type D — persistence, async, tick slicing

### D1 — RedstoneGuard DB off the main thread (M1) — *`RedstoneGuard.java`*
- Keep `blockedChunks`/`blockedKeys` as the synchronous source of truth; DB load (`SELECT`) and writes (`INSERT`/`DELETE`) run on an async executor (Paper async scheduler or a single-thread executor owned by the module).
- `tick()` never queries: if not loaded yet, schedule one async load attempt and back off (e.g. retry no sooner than every 5 s and not while MSPT > threshold). Log the load result on the main thread.
- On `unlock()` remove in-memory immediately and enqueue the DB delete.
- Lock/order: a small `ConcurrentLinkedQueue` of pending writes or a synchronized DAO; guard against out-of-order insert/delete for the same number (delete after insert).
- Shutdown: flush/close executor in module `onDisable`; if the DB is unavailable, the in-memory state still blocks this session (current behavior on failure is retry every tick — replace with backoff).

### D2 — BlockLoad StateStore async/off-tick (M1, part of B/E)
- `persistRegionRecord()` moves to async before the first world edit; the start sequence becomes: snapshot → persist async → on completion begin edits. If persist fails, abort the run with a clear message (never modify without a recovery record).
- `clearRegionRecord()` async fire-and-forget after successful restore.

### D3 — Tick-sliced start/stop for stress tests (M5) — *`StressTestManager.java`, `StressLoad` implementations*
- Introduce a `STOPPING` phase: `finish()` cancels the load task immediately (no new load), then runs cleanup in slices of work per tick (e.g. `stresstest.cleanup_blocks_per_tick = 128`, `cleanup_entities_per_tick = 128`, `cleanup_chunks_per_tick = 8`) until each generator reports `isStopped()`; only then print the report and clear state.
- Keep `stop()` contract: load stops immediately; the report may arrive a few ticks later. Module disable/shutdown gets a bounded synchronous fallback (or runs the slices within the remaining tick budget) because the plugin may be going away.
- `ChunkLoad`: cap synchronous loads per tick at MAX power (or spread the cycle), and cache/limit `isChunkGenerated` probes; Optionally precompute eligible coords once at start with a scan cap.
- `EntityLoad.stop()` / `BlockLoad.stop()` become incremental iterators (`stopSlice(budget)`), idempotent.
- `SelectorLoad.stop()` already trivial.

**Acceptance:** with `MAX` power, `/ui stresstest stop` does not create a >100 ms tick (measure via `/ui stresstest` report or Paper timings); no leftover entities/blocks/chunk-ticket when the sliced cleanup completes; `/ui modules StressTest off` still cleans up.

---

## Type E — stress-test world safety (H2, H5, M6, L6)

### E1 — BlockLoad world safety — *`BlockLoad.java`, `StressTestManager.java`, `StressTestSubcommand.java`*
- **Defer** snapshot/edits to `beginLoad()` phase (fixes warmup baseline contamination L6): start only validates and reserves; first edit happens after warmup, and the warmup baseline samples reflect pre-test server state.
- **Ownership-aware restore:** record per-block the data the generator wrote; on `stop()` only restore blocks whose current data matches what the generator last placed or the original snapshot (i.e. untouched by players); blocks changed by players since the snapshot are left alone and logged. Startup leftover restore likewise only reverts cells that look like test blocks (stone at platform layer / redstone dust at dust layer) instead of writing blindly.
- **Anchor policy:** add `stresstest.block.require_air` (default true — snapshot must be all air at the target layers, otherwise refuse with a clear message) OR prefer a high Y (e.g. `min_height + 8` only if air). For players/console, default anchor for `block` = a clear column above the anchor if air, else refuse. Document the footprint (side² × 2) in the refusal message.
- Optional: config `stresstest.world` whitelist for the benchmark, or `stresstest.block.allow_occupied_region = false` default.

### E2 — Stress-test safety policy wiring (M4, M6, L6) — *`StressTestManager.java`, `EntityLoad.java`, `StressTestSubcommand.java`, `GuardModules.java`*
- Before `start`: if `refuse_when_overloaded` and current MSPT > `abort_mspt`, refuse with a distinct error code/message.
- In `onTick`: feed MSPT samples to `StressTestSafetyPolicy` (Type A); on abort call `finish(Reason.OVERLOAD, ...)` and add a `reason.overload` message (RU/EN) + error code if needed.
- `EntityLoad`: use `EntityTypeAllowlist`; only spawn allowed types; warn + fall back to `COW` on invalid config.
- `scheduleLeftoverSweep`: run only if `stresstest.enabled`; wrap in the sliced cleanup path.
- Suppress `EmergencyEntitiesKill` / `RedstoneGuard` blocking while `StressTestManager.isActive()` (covered in B1/C keys, but centralize via a small `OverloadGuardState`/`StressTestManager.isActive()` check).

### E3 — PacketGuard limit (M7) — *`PacketGuard.java`*
- Decide: implement `max_packet_size` (e.g. inspect outbound packet size before encoder / cancel + kick) or remove the dead key from template and docs. Recommended: remove the key from the template and document that the guard only replaces the encoder's 8 MB error message; keep `log`, `log_inject`, `bypass_permission`, `kick_message`.
- Coalesce kicks: `Set<UUID> kickScheduled` — only one `runTask` per player; clear on quit/after kick. Avoid scheduling a new task per exception.

**Acceptance:** `block` benchmark on occupied ground is refused (or leaves player edits intact and reports what it skipped); `stresstest.entity_type = WITHER` falls back to COW with a warning; overload during a stress test stops the run and posts `stresstest.reason.overload`; no duplicate kicks.

---

## Type F — docs + verification

- `docs/wiki/configuration.md`: document new keys + defaults and the "what the stress test touches" section (anchor, footprint, protection implications, block restore ownership rule).
- `docs/wiki/commands.md` / `module-reference.md`: `/ui stresstest` safety behavior, new error codes (overloaded refuse, occupied region).
- `CHANGELOG.md` entry per branch/series.
- Vault journal entry + `Overview.md` key facts when shipped.
- Run the in-game verification checklist from `docs/Server-Overload-Safety-Audit.md` (extended with new keys) on TestServer before promoting channel (`alpha` → `beta` per workspace workflow; these are fixes on the current dev line, so bump patch per batch).

---

## Suggested delivery sequence (branches)

| Step | Branch | Contents | Findings closed | Est. effort |
|---|---|---|---|---|
| 1 | `fix/overload-guard-lifecycle` | A (OverloadMeter, NotificationThrottle, EntityCleanupPolicy, RedstoneBlockPolicy minimal) + B1–B4, B6 | H1, H3, H4, M2, L2, L4 | M |
| 2 | `fix/overload-advancements-config` | B5, B7, Type C keys/policies + template/ConfigRules tests | M3, L1 + config side of H1/H5/M2/M4 | M |
| 3 | `fix/stresstest-safety` | StressTestSafetyPolicy + EntityTypeAllowlist (A), E1–E3, L6 | H2, M4, M6, M7, L6 | M |
| 4 | `fix/overload-persistence-slicing` | D1–D3 | M1, M5 | L |
| 5 | `docs/server-overload-wiki` | F | — (docs) | S |

Steps 1 and 2 are independent of 4; step 3 depends on step 2 only for the new config keys (can land defaults hard-coded first if you want 3 before 2). Each step runs `gradlew build` (includes JUnit tests), bumps the version, and is merged via a merge commit like the existing history.

### Risk notes / open decisions
- **D3 (sliced cleanup)** is the largest change: `StressLoad.stop()` contract becomes two-phase (`stopSlice()` + `isStopped()`). Keep the old synchronous `stop()` as a `default` method used by shutdown fallback so any external/forgotten implementation still compiles and cleans up.
- **E1 ownership restore** must not leave duplicate/lost blocks if a player edits mid-test; the rule "restore only cells still matching the generator's own state or the original snapshot" is conservative but leaves test remnants if a player touched them — log those coordinates and keep the DB record for staff cleanup.
- **H5 default change** (auto-unblock) changes existing behavior; call out in CHANGELOG and wiki. If the operator wants the old "forever" behavior, set `auto_unblock_after_seconds = 0`.
- All new config keys are additive; `ConfigRepair` fills defaults on existing installs, no migration block required. Tests in `ui-core` must be updated to keep template defaults and runtime defaults in sync.

## Test plan summary

- **Unit (JUnit 5, `ui-guard`):** `OverloadMeterTest`, `NotificationThrottleTest`, `EntityCleanupPolicyTest`, `RedstoneBlockPolicyTest`, `StressTestSafetyPolicyTest`, `EntityTypeAllowlistTest`; add slice-cleanup tests only if the slicing is extracted into a pure iterator/policy.
- **Config (`ui-core`):** template/default consistency for every new `UI-Guard.toml` key; `ConfigRules` bounds for new keys.
- **Build:** `gradlew build` (includes existing tests) — green before each commit/merge.
- **In-game (TestServer):** checklist from the audit, plus: `/ui stresstest start block max` near a build → refused/clean; `stop` tick time; entity cleanup with a tamed cow + named cow present → survivors; module toggle ×3 then timings check; redstone auto-unblock after the configured time; `advancements.server_overload.enabled=false`; `stresstest.entity_type=WITHER` → COW warning.
