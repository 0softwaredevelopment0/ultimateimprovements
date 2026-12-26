package com.ultimateimprovements.mechanics.benchmark;

import com.ultimateimprovements.config.MessagesManager;
import com.ultimateimprovements.core.Main;
import com.ultimateimprovements.core.UIGuard;
import com.ultimateimprovements.database.StateStore;
import com.ultimateimprovements.server.OverloadMeter;
import com.ultimateimprovements.server.SustainWindow;
import com.ultimateimprovements.util.AlertBroadcast;
import com.ultimateimprovements.util.ConsoleLogger;
import com.ultimateimprovements.util.MessageUtil;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * StressTestManager — the engine behind {@code /ui stresstest start|stop}.
 * <p>
 * A run has these phases:
 * <ul>
 *   <li><b>WARMUP</b> ({@code stresstest.warmup_seconds}) — the load generator
 *       is validated but not ticking yet and has NOT modified the world;
 *       MSPT/TPS/RAM samples taken here form the baseline;</li>
 *   <li><b>RUNNING</b> — a 1-tick repeating task drives
 *       {@link StressLoad#tick()} every {@code stresstest.interval_ticks} and
 *       samples the server every second. The run stops on the command, on
 *       {@code stresstest.max_duration_seconds}, when the server stays above
 *       {@code stresstest.abort_mspt} for {@code stresstest.abort_after_seconds}
 *       (reason {@code overload}), on a generator error, or on reload/shutdown;</li>
 *   <li><b>STOPPING</b> — cleanup runs in per-tick slices
 *       ({@link StressLoad#stopSlice(int)}, budget from
 *       {@code stresstest.cleanup_blocks_per_tick} /
 *       {@code cleanup_entities_per_tick} / {@code cleanup_chunks_per_tick})
 *       and the report is delivered when cleanup finishes. Module disable /
 *       plugin shutdown uses the immediate synchronous fallback.</li>
 * </ul>
 * Starting is refused while the server is already overloaded
 * ({@code stresstest.refuse_when_overloaded}, MSPT above
 * {@code server_overload_warning.high_mspt}). All overload decisions use the
 * shared {@link OverloadMeter}.
 */
public final class StressTestManager {

    /** Prefix used for every console line this manager logs. */
    private static final String LOG_PREFIX = "[StressTest] ";

    /** Why a run ended — mapped to {@code stresstest.reason.<id>} messages. */
    public enum Reason {
        /** {@code /ui stresstest stop} */
        MANUAL("manual"),
        /** {@code stresstest.max_duration_seconds} elapsed */
        DURATION("duration"),
        /** Server stayed above {@code stresstest.abort_mspt} for {@code abort_after_seconds} */
        OVERLOAD("overload"),
        /** Plugin/module disabled (server shutdown, {@code /ui reload}) */
        DISABLE("disable"),
        /** The load generator threw or failed to prepare */
        ERROR("error");

        private final String id;

        Reason(String id) {
            this.id = id;
        }

        public String id() {
            return id;
        }
    }

    private enum Phase { IDLE, WARMUP, RUNNING, STOPPING }

    /** One per-second server sample. */
    private record Sample(double mspt, double tps, double ram, int entities) {}

    private static StressTestManager instance;

    private Phase phase = Phase.IDLE;
    private StressTestType type;
    private StressPower power;
    private StressLoad load;
    private CommandSender initiator;
    private Location anchor;

    private BukkitTask task;
    private int tickCounter;
    private int warmupLeft;
    private int intervalTicks;
    private long maxDurationMillis;
    private long runStartedAt;
    private long loadStartedAt;

    // Overload circuit breaker (RUNNING).
    private double abortMspt;
    private int abortAfterSeconds;
    private final SustainWindow abortSustain = new SustainWindow();

    // STOPPING-phase bookkeeping.
    private Reason stopReason;
    private boolean stopConsoleOnly;
    private CommandSender stopExtra;
    private int stopEndEntities;
    private long stopWork;
    private int stopBudget;

    private final List<Sample> baseline = new ArrayList<>();
    private final List<Sample> running = new ArrayList<>();

    private static BukkitTask leftoverTask;

    private StressTestManager() {}

    // ============================================================
    // LIFECYCLE (module hooks)
    // ============================================================

    /** Called by the {@code StressTest} module on init. */
    public static void init() {
        cancelLeftoverSweep();
        instance = new StressTestManager();
        instance.scheduleLeftoverSweep();
    }

    public static StressTestManager getInstance() {
        return instance;
    }

    /**
     * Called by the {@code StressTest} module on disable/reload. Stops an active
     * run and performs the cleanup synchronously (the plugin may be going away,
     * so the sliced STOPPING phase cannot be relied on).
     */
    public static void shutdown() {
        cancelLeftoverSweep();
        StressTestManager current = instance;
        instance = null;
        if (current != null) {
            current.forceStopImmediate();
        }
    }

    // ============================================================
    // PUBLIC API
    // ============================================================

    /** @return true while a run is warming up, running or stopping */
    public boolean isActive() {
        return phase != Phase.IDLE;
    }

    /**
     * Starts a new run: validates the load generator, collects the baseline
     * during the warmup and then starts producing load.
     *
     * @return true when the run was accepted (already-running/refused/failed
     *         starts report their own message to the sender)
     */
    public boolean start(CommandSender sender, StressTestType newType, StressPower newPower) {
        if (phase != Phase.IDLE) {
            send(sender, "stresstest.already_running",
                    "<yellow>⚠</yellow> <white>A stress test is already running (</white><yellow>"
                            + "%type% / %power%" + "</yellow><white>). Stop it first: </white>"
                            + "<white>/ui stresstest stop</white>",
                    "%type%", typeId(), "%power%", powerId());
            return false;
        }

        FileConfiguration cfg = cfg();
        if (cfg.getBoolean("stresstest.refuse_when_overloaded", true)) {
            double current = OverloadMeter.currentMspt();
            double high = cfg.getDouble("server_overload_warning.high_mspt", 40.0);
            if (current > high) {
                send(sender, "stresstest.refused_overloaded",
                        "<red>❌</red> <white>Stress test refused: the server is already overloaded</white>"
                                + " <gray>(MSPT %mspt% &gt; %limit%)</gray>",
                        "%mspt%", String.format(Locale.ROOT, "%.1f", current),
                        "%limit%", String.format(Locale.ROOT, "%.1f", high));
                return false;
            }
        }

        Location newAnchor = resolveAnchor(sender);
        if (newAnchor == null) {
            send(sender, "stresstest.start_failed",
                    "<red>❌</red> <white>Could not start the stress test: </white><gray>%error%</gray>",
                    "%error%", "no world loaded");
            return false;
        }

        StressLoad newLoad = newType == StressTestType.ENTITY ? new EntityLoad(newPower)
                : newType == StressTestType.BLOCK ? new BlockLoad(newPower)
                : newType == StressTestType.CHUNK ? new ChunkLoad(newPower)
                : new SelectorLoad(newPower);
        try {
            // Validation only — the generator must not touch the world until begin().
            newLoad.start(newAnchor);
        } catch (Throwable t) {
            try {
                newLoad.stop();
            } catch (Throwable ignored) {
                // Best-effort rollback of a half-prepared generator.
            }
            ConsoleLogger.error(LOG_PREFIX + "Failed to start " + newType.id() + "/" + newPower.id()
                    + ": " + t);
            send(sender, "stresstest.start_failed",
                    "<red>❌</red> <white>Could not start the stress test: </white><gray>%error%</gray>",
                    "%error%", String.valueOf(t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage()));
            return false;
        }

        this.type = newType;
        this.power = newPower;
        this.load = newLoad;
        this.initiator = sender;
        this.anchor = newAnchor;
        this.tickCounter = 0;
        this.runStartedAt = System.currentTimeMillis();
        this.intervalTicks = clamp(cfg.getInt("stresstest.interval_ticks", 1), 1, 20);
        int warmupSeconds = clamp(cfg.getInt("stresstest.warmup_seconds", 3), 0, 60);
        this.warmupLeft = warmupSeconds * 20;
        this.maxDurationMillis = clamp(cfg.getInt("stresstest.max_duration_seconds", 300), 1, 86400) * 1000L;
        this.abortMspt = Math.max(0.0D, cfg.getDouble("stresstest.abort_mspt", 100.0));
        this.abortAfterSeconds = clamp(cfg.getInt("stresstest.abort_after_seconds", 5), 1, 300);
        this.abortSustain.reset();
        this.baseline.clear();
        this.running.clear();
        this.stopReason = null;
        this.stopExtra = null;
        this.stopConsoleOnly = false;

        JavaPlugin plugin = ownerPlugin();
        if (plugin == null) {
            newLoad.stop();
            resetAfterFailedStart();
            send(sender, "stresstest.start_failed",
                    "<red>❌</red> <white>Could not start the stress test: </white><gray>%error%</gray>",
                    "%error%", "UI-Guard is not loaded");
            return false;
        }

        try {
            task = new BukkitRunnable() {
                @Override
                public void run() {
                    onTick();
                }
            }.runTaskTimer(plugin, 1L, 1L);
        } catch (Throwable t) {
            // The scheduler refused the task (plugin disabling) — roll the
            // whole run back, otherwise the generator would leak un-stopped.
            ConsoleLogger.error(LOG_PREFIX + "Scheduler rejected the run task: " + t);
            try {
                newLoad.stop();
            } catch (Throwable ignored) {
                // Best-effort rollback.
            }
            resetAfterFailedStart();
            send(sender, "stresstest.start_failed",
                    "<red>❌</red> <white>Could not start the stress test: </white><gray>%error%</gray>",
                    "%error%", "scheduler rejected the run task");
            return false;
        }

        if (warmupLeft <= 0) {
            beginLoad();
        } else {
            phase = Phase.WARMUP;
            send(sender, "stresstest.warmup",
                    "<yellow>⏳</yellow> <white>Stress test </white><yellow>%type% / %power%"
                            + "</white><gray>: measuring the baseline for </gray><yellow>%seconds%s</yellow><gray>…</gray>",
                    "%type%", type.id(), "%power%", power.id(), "%seconds%", String.valueOf(warmupSeconds));
        }

        alertStarted(sender);
        return true;
    }

    /**
     * Stops the active run and reports the outcome to the original initiator
     * and to {@code caller} (when it is a different sender). Cleanup is tick-
     * sliced; the report arrives once the cleanup is complete.
     */
    public void stop(CommandSender caller) {
        finish(Reason.MANUAL, false, caller);
    }

    /** Stops the active run (no-op when nothing is running). */
    public void stop() {
        finish(Reason.MANUAL, false, null);
    }

    /** Reports the outcome of a stop attempt to the given sender. */
    public void reportNotRunning(CommandSender sender) {
        send(sender, "stresstest.not_running",
                "<yellow>⚠</yellow> <white>No stress test is running.</white>");
    }

    // ============================================================
    // TICK DRIVING
    // ============================================================

    private void onTick() {
        if (phase == Phase.IDLE) {
            return;
        }
        tickCounter++;

        if (phase == Phase.STOPPING) {
            StressLoad currentLoad = load;
            if (currentLoad == null || currentLoad.isStopped()) {
                finalizeStopped();
                return;
            }
            try {
                currentLoad.stopSlice(stopBudget);
            } catch (Throwable t) {
                ConsoleLogger.error(LOG_PREFIX + "Cleanup slice failed: " + t);
                try {
                    currentLoad.stop();
                } catch (Throwable ignored) {
                    // Fall through to the report; nothing more can be done.
                }
            }
            if (currentLoad.isStopped()) {
                finalizeStopped();
            }
            return;
        }

        if (tickCounter % 20 == 0) {
            sample();
        }

        if (phase == Phase.WARMUP) {
            if (--warmupLeft <= 0) {
                beginLoad();
            }
            return;
        }

        // RUNNING
        String failure = load.failure();
        if (failure != null) {
            ConsoleLogger.error(LOG_PREFIX + "Load preparation failed: " + failure);
            finish(Reason.ERROR, false, null);
            return;
        }

        if (load.isReady() && (intervalTicks <= 1 || tickCounter % intervalTicks == 0)) {
            try {
                load.tick();
            } catch (Throwable t) {
                ConsoleLogger.error(LOG_PREFIX + "Load generator failed: " + t);
                // consoleOnly=false: the initiator must learn the run died.
                finish(Reason.ERROR, false, null);
                return;
            }
        }

        // Circuit breaker: stop when the server stays overloaded.
        if (abortMspt > 0.0D) {
            boolean condition = OverloadMeter.currentMspt() >= abortMspt;
            if (abortSustain.check(condition, System.nanoTime(),
                    abortAfterSeconds * 1_000_000_000L)) {
                ConsoleLogger.warn(LOG_PREFIX + "Auto-stopped: server overloaded (MSPT >= "
                        + abortMspt + " ms for " + abortAfterSeconds + "s).");
                finish(Reason.OVERLOAD, false, null);
                return;
            }
        }

        if (maxDurationMillis > 0 && System.currentTimeMillis() - loadStartedAt >= maxDurationMillis) {
            ConsoleLogger.warn(LOG_PREFIX + "Auto-stopped after reaching stresstest.max_duration_seconds.");
            finish(Reason.DURATION, false, null);
        }
    }

    /** Warmup is over — the load generator starts producing/preparing work. */
    private void beginLoad() {
        phase = Phase.RUNNING;
        loadStartedAt = System.currentTimeMillis();
        abortSustain.reset();
        try {
            load.begin();
        } catch (Throwable t) {
            ConsoleLogger.error(LOG_PREFIX + "Load begin failed: " + t);
            finish(Reason.ERROR, false, null);
            return;
        }
        String failure = load.failure();
        if (failure != null) {
            ConsoleLogger.error(LOG_PREFIX + "Load preparation failed: " + failure);
            finish(Reason.ERROR, false, null);
            return;
        }
        send(initiator, "stresstest.started",
                "<green>🔥</green> <white>Stress test </white><yellow>%type% / %power%"
                        + "</white> <green>is producing load</green><gray> — stop it with </gray>"
                        + "<white>/ui stresstest stop</white>",
                "%type%", type.id(), "%power%", power.id());
    }

    /** Takes one per-second sample of the current phase. */
    private void sample() {
        double tps = 20.0D;
        double[] all = Bukkit.getTPS();
        if (all != null && all.length > 0) {
            tps = Math.min(all[0], 20.0D);
        }
        double mspt = Bukkit.getAverageTickTime();
        Runtime runtime = Runtime.getRuntime();
        double ram = (runtime.totalMemory() - runtime.freeMemory()) * 100.0D / runtime.maxMemory();
        Sample s = new Sample(mspt, tps, ram, countEntities());
        (phase == Phase.WARMUP ? baseline : running).add(s);
    }

    // ============================================================
    // FINISH + REPORT
    // ============================================================

    /**
     * Starts stopping the current run: captures the final sample, the entity
     * count and the work counter BEFORE cleanup, then lets the next ticks run
     * the sliced cleanup ({@link #onTick()} STOPPING branch) and deliver the
     * report when done.
     */
    private void finish(Reason reason, boolean consoleOnly, CommandSender extra) {
        if (phase == Phase.IDLE || phase == Phase.STOPPING) {
            return;
        }
        Phase endedPhase = phase;
        if (endedPhase == Phase.RUNNING) {
            sample();
        }
        // Entity count must be captured BEFORE the generator removes its own
        // entities, otherwise the report's "Entities" column is meaningless.
        int endEntities = countEntities();

        StressLoad finishing = load;
        long work = 0;
        if (finishing != null) {
            try {
                work = finishing.work();
            } catch (Throwable ignored) {
                // A broken counter must not hide the cleanup below.
            }
        }

        stopReason = reason;
        stopConsoleOnly = consoleOnly;
        stopExtra = extra;
        stopEndEntities = endEntities;
        stopWork = work;
        stopBudget = cleanupBudgetFor(type);
        phase = Phase.STOPPING;

        if (finishing == null || finishing.isStopped()) {
            finalizeStopped();
        }
    }

    /** Called once the generator's sliced cleanup reports {@link StressLoad#isStopped()} */
    private void finalizeStopped() {
        StressLoad finished = load;
        load = null;
        if (finished != null && !finished.isStopped()) {
            try {
                finished.stop();
            } catch (Throwable t) {
                ConsoleLogger.error(LOG_PREFIX + "Cleanup failed: " + t);
            }
        }

        boolean reportEnabled = cfg().getBoolean("stresstest.log_report", true);
        List<String> lines = buildReport(stopReason == null ? Reason.MANUAL : stopReason,
                stopWork, stopEndEntities);
        if (reportEnabled) {
            for (String line : lines) {
                ConsoleLogger.info(LOG_PREFIX + stripMini(line));
            }
        }
        if (!stopConsoleOnly) {
            deliverReport(initiator, lines);
            if (stopExtra != null && stopExtra != initiator) {
                deliverReport(stopExtra, lines);
            }
        }
        resetRunState();
    }

    /**
     * Immediate synchronous stop (module disable / plugin shutdown): cancels
     * the task, runs the full cleanup right now and writes the report to the
     * console only.
     */
    private void forceStopImmediate() {
        if (phase == Phase.IDLE) {
            resetRunState();
            return;
        }
        Phase endedPhase = phase;
        if (endedPhase == Phase.RUNNING) {
            try {
                sample();
            } catch (Throwable ignored) {
                // Reporting only.
            }
        }
        int endEntities = 0;
        try {
            endEntities = endEntitiesForReport();
        } catch (Throwable ignored) {
            // Reporting only.
        }
        StressLoad finishing = load;
        load = null;
        long work = 0;
        if (finishing != null) {
            try {
                work = finishing.work();
            } catch (Throwable ignored) {
                // Reporting only.
            }
            try {
                finishing.stop();
            } catch (Throwable t) {
                ConsoleLogger.error(LOG_PREFIX + "Cleanup failed: " + t);
            }
        }
        List<String> lines = buildReport(Reason.DISABLE, work, endEntities);
        if (cfg().getBoolean("stresstest.log_report", true)) {
            for (String line : lines) {
                ConsoleLogger.info(LOG_PREFIX + stripMini(line));
            }
        }
        resetRunState();
    }

    /** Counts entities but tolerates a half-disabled server. */
    private static int endEntitiesForReport() {
        return countEntities();
    }

    /** Resets every per-run field and cancels the task. */
    private void resetRunState() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        phase = Phase.IDLE;
        type = null;
        power = null;
        load = null;
        initiator = null;
        anchor = null;
        tickCounter = 0;
        warmupLeft = 0;
        intervalTicks = 1;
        maxDurationMillis = 0;
        runStartedAt = 0L;
        loadStartedAt = 0L;
        abortMspt = 0.0D;
        abortAfterSeconds = 1;
        abortSustain.reset();
        stopReason = null;
        stopConsoleOnly = false;
        stopExtra = null;
        stopEndEntities = 0;
        stopWork = 0;
        stopBudget = 1;
        baseline.clear();
        running.clear();
    }

    /** Rolls every run field back after a start that never began ticking. */
    private void resetAfterFailedStart() {
        resetRunState();
    }

    /** Cleanup work units allowed per tick while STOPPING for the given generator. */
    private static int cleanupBudgetFor(StressTestType type) {
        if (type == null) return 64;
        FileConfiguration cfg = cfg();
        return switch (type) {
            case BLOCK -> Math.max(1, cfg.getInt("stresstest.cleanup_blocks_per_tick", 128));
            case ENTITY -> Math.max(1, cfg.getInt("stresstest.cleanup_entities_per_tick", 128));
            case CHUNK -> Math.max(1, cfg.getInt("stresstest.cleanup_chunks_per_tick", 8));
            case SELECTOR -> Integer.MAX_VALUE;
        };
    }

    /** Sends the report lines to one recipient, tolerating a gone recipient. */
    private static void deliverReport(CommandSender to, List<String> lines) {
        if (to == null) return;
        for (String line : lines) {
            try {
                to.sendMessage(MessageUtil.parse(line));
            } catch (Throwable ignored) {
                // The recipient may have disconnected between stop and report.
            }
        }
    }

    /** Assembles the benchmark report as a list of MiniMessage lines. */
    private List<String> buildReport(Reason reason, long work, int endEntities) {
        String typeLabel = typeId();
        String powerLabel = powerId();
        // Load duration when the load phase was reached, total run duration
        // otherwise (a stop during the warmup must not report 0.0s).
        long startedAt = loadStartedAt > 0 ? loadStartedAt : runStartedAt;
        double durationSeconds = startedAt > 0
                ? (System.currentTimeMillis() - startedAt) / 1000.0D
                : 0.0D;
        String reasonText = msg("stresstest.reason." + reason.id(), "<gray>" + reason.id() + "</gray>");

        List<String> lines = new ArrayList<>();
        lines.add(msg("stresstest.report_header",
                "<gray>══ Stress test: </gray><yellow>%type% / %power%</yellow>"
                        + "<gray> — </gray><yellow>%duration%s</yellow><gray> (</gray>%reason%<gray>) ══</gray>",
                "%type%", typeLabel, "%power%", powerLabel,
                "%duration%", String.format(Locale.ROOT, "%.1f", durationSeconds),
                "%reason%", reasonText));

        lines.add(msg("stresstest.report_stats",
                "<gray>MSPT:</gray> <white>%mspt_base%</white> <dark_gray>→</dark_gray> <yellow>%mspt_avg%"
                        + "</yellow><gray> avg / </gray><red>%mspt_max%</red><gray> max"
                        + "</gray>   <gray>TPS:</gray> <white>%tps_base%</white> <dark_gray>→</dark_gray>"
                        + " <yellow>%tps_avg%</yellow><gray> avg / </gray><red>%tps_min%</red><gray> min</gray>",
                "%mspt_base%", stat(baseline, Field.MSPT, Stat.AVG, Format.DECIMAL),
                "%mspt_avg%", stat(running, Field.MSPT, Stat.AVG, Format.DECIMAL),
                "%mspt_max%", stat(running, Field.MSPT, Stat.MAX, Format.DECIMAL),
                "%tps_base%", stat(baseline, Field.TPS, Stat.AVG, Format.DECIMAL),
                "%tps_avg%", stat(running, Field.TPS, Stat.AVG, Format.DECIMAL),
                "%tps_min%", stat(running, Field.TPS, Stat.MIN, Format.DECIMAL)));

        lines.add(msg("stresstest.report_memory",
                "<gray>RAM:</gray> <white>%ram_base%</white> <dark_gray>→</dark_gray> <yellow>%ram_avg%"
                        + "</yellow><gray> avg / </gray><red>%ram_max%</red><gray> max</gray>"
                        + "   <gray>Entities:</gray> <white>%entities%</white>",
                "%ram_base%", stat(baseline, Field.RAM, Stat.AVG, Format.PERCENT),
                "%ram_avg%", stat(running, Field.RAM, Stat.AVG, Format.PERCENT),
                "%ram_max%", stat(running, Field.RAM, Stat.MAX, Format.PERCENT),
                "%entities%", String.valueOf(endEntities)));

        String unit = msg("stresstest.units." + typeLabel, "<white>work units</white>");
        lines.add(msg("stresstest.report_work",
                "<gray>Work:</gray> <yellow>%work%</yellow> <white>%unit%</white>",
                "%work%", String.valueOf(work), "%unit%", unit));

        return lines;
    }

    /** Which server metric a statistic is computed over. */
    private enum Field { MSPT, TPS, RAM }

    /** Which statistic of a metric to compute. */
    private enum Stat { AVG, MIN, MAX }

    /** How to render a formatted value. */
    private enum Format { DECIMAL, PERCENT }

    /**
     * Formats one statistic of a sample list.
     *
     * @return the formatted value, or {@code "n/a"} when there is no sample
     *         (a run stopped during the warmup has no baseline, a run stopped
     *         before the first second has no running samples)
     */
    private static String stat(List<Sample> samples, Field field, Stat stat, Format format) {
        if (samples.isEmpty()) return "n/a";
        double sum = 0.0D;
        double min = Double.MAX_VALUE;
        double max = -Double.MAX_VALUE;
        for (Sample sample : samples) {
            double value = value(sample, field);
            sum += value;
            min = Math.min(min, value);
            max = Math.max(max, value);
        }
        double result = switch (stat) {
            case AVG -> sum / samples.size();
            case MIN -> min;
            case MAX -> max;
        };
        if (format == Format.PERCENT) {
            return String.format(Locale.ROOT, "%.0f%%", result);
        }
        return String.format(Locale.ROOT, "%.2f", result);
    }

    private static double value(Sample sample, Field field) {
        return switch (field) {
            case MSPT -> sample.mspt();
            case TPS -> sample.tps();
            case RAM -> sample.ram();
        };
    }

    // ============================================================
    // HELPERS
    // ============================================================

    /** The composite (per-addon TOML routed) configuration. */
    public static FileConfiguration cfg() {
        return Main.getInstance().getConfig();
    }

    /** Plugin that owns the scheduler tasks and chunk tickets of a run. */
    public static JavaPlugin ownerPlugin() {
        JavaPlugin guard = UIGuard.getInstance();
        return guard != null ? guard : Main.getInstance();
    }

    /**
     * Message helper: reads {@code path} from the composite config (RU/EN with
     * fallback) and applies {@code %placeholder%} replacements.
     */
    public static String msg(String path, String def, String... pairs) {
        String value = MessagesManager.getString(path, def);
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            value = value.replace(pairs[i], pairs[i + 1]);
        }
        return value;
    }

    /** Parses a config message and sends it to the given sender. */
    public static void send(CommandSender to, String path, String def, String... pairs) {
        if (to == null) return;
        to.sendMessage(MessageUtil.parse(msg(path, def, pairs)));
    }

    /** Notifies {@code ui.alerts} holders that a stress test has begun. */
    private void alertStarted(CommandSender sender) {
        if (!cfg().getBoolean("stresstest.alert_on_start", true)) return;
        String name = sender instanceof Player player ? player.getName() : "console";
        AlertBroadcast.send(msg("stresstest.alert_started",
                "<red>⚠</red> <white>Stress test </white><yellow>%type% / %power%"
                        + "</white> <white>started by </white><yellow>%player%</yellow>",
                "%player%", name, "%type%", typeId(), "%power%", powerId()));
    }

    /** Location the load is anchored to: the sender, else any player, else spawn. */
    private static Location resolveAnchor(CommandSender sender) {
        if (sender instanceof Player player) {
            return player.getLocation();
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            return player.getLocation();
        }
        List<World> worlds = Bukkit.getWorlds();
        return worlds.isEmpty() ? null : worlds.get(0).getSpawnLocation();
    }

    private static int countEntities() {
        int total = 0;
        for (World world : Bukkit.getWorlds()) {
            total += world.getEntities().size();
        }
        return total;
    }

    private String typeId() {
        return type != null ? type.id() : "-";
    }

    private String powerId() {
        return power != null ? power.id() : "-";
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    /** Removes MiniMessage tags so the console report stays readable. */
    private static String stripMini(String input) {
        return input.replaceAll("<[^>]*>", "");
    }

    // ============================================================
    // LEFTOVER SWEEP (startup, after a crashed run)
    // ============================================================

    private void scheduleLeftoverSweep() {
        JavaPlugin plugin = ownerPlugin();
        if (plugin == null) return;
        if (!cfg().getBoolean("stresstest.enabled", true)) {
            return; // disabled feature: do not touch anything at startup
        }
        final int blockBudget = Math.max(1, cfg().getInt("stresstest.cleanup_blocks_per_tick", 128));
        final int entityBudget = Math.max(1, cfg().getInt("stresstest.cleanup_entities_per_tick", 128));
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            StressTestManager current = instance;
            if (current == null || current.isActive()) return;
            // Read the leftover block record asynchronously, then run the sweep
            // in per-tick slices.
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                String record;
                try {
                    record = StateStore.get("stresstest", "block_region");
                } catch (Throwable t) {
                    ConsoleLogger.warn(LOG_PREFIX + "Could not read the leftover block-region record: " + t);
                    record = null;
                }
                final String payload = record;
                try {
                    Bukkit.getScheduler().runTask(plugin, () ->
                            runLeftoverSweep(plugin, payload, entityBudget, blockBudget));
                } catch (Throwable ignored) {
                    // Plugin disabled before the sweep could start.
                }
            });
        }, 40L);
    }

    private void runLeftoverSweep(JavaPlugin plugin, String blockRecord,
                                  int entityBudget, int blockBudget) {
        if (instance == null || instance.isActive()) return;
        if (!plugin.isEnabled()) return;

        BukkitRunnable sweep = new BukkitRunnable() {
            private final List<World> worlds = new ArrayList<>(Bukkit.getWorlds());
            private int worldIndex = 0;
            private List<Entity> pendingEntities = null;
            private int entityIndex = 0;
            private int removed = 0;
            private boolean entitiesDone = false;
            private boolean restorePrepared = false;
            private BlockLoad.LeftoverRestore restore;

            @Override
            public void run() {
                if (instance == null) {
                    cancel();
                    return;
                }
                if (!entitiesDone) {
                    int budget = entityBudget;
                    while (budget > 0 && !entitiesDone) {
                        if (pendingEntities == null || entityIndex >= pendingEntities.size()) {
                            if (worldIndex >= worlds.size()) {
                                entitiesDone = true;
                                break;
                            }
                            World world = worlds.get(worldIndex++);
                            pendingEntities = new ArrayList<>(world.getEntities());
                            entityIndex = 0;
                        }
                        while (budget > 0 && entityIndex < pendingEntities.size()) {
                            Entity entity = pendingEntities.get(entityIndex++);
                            budget--;
                            try {
                                if (entity.getPersistentDataContainer().has(EntityLoad.MARKER,
                                        PersistentDataType.BYTE)) {
                                    entity.remove();
                                    removed++;
                                }
                            } catch (Throwable ignored) {
                                // Exotic entity implementations may not expose a PDC.
                            }
                        }
                    }
                    if (removed > 0 && entitiesDone) {
                        ConsoleLogger.info(LOG_PREFIX + "Removed " + removed
                                + " leftover stress-test entity(ies) from a previous run.");
                    }
                }

                if (entitiesDone && !restorePrepared) {
                    restorePrepared = true;
                    restore = BlockLoad.parseLeftoverRestore(blockRecord);
                }
                boolean restoreDone = true;
                if (restore != null && !restore.done) {
                    restoreDone = BlockLoad.stepLeftoverRestore(restore, blockBudget);
                }
                if (entitiesDone && restoreDone) {
                    cancel();
                }
            }
        };
        leftoverTask = sweep.runTaskTimer(plugin, 1L, 1L);
    }

    private static void cancelLeftoverSweep() {
        if (leftoverTask != null) {
            try {
                leftoverTask.cancel();
            } catch (Throwable ignored) {
                // Task already cancelled / plugin disabled.
            }
            leftoverTask = null;
        }
    }
}
