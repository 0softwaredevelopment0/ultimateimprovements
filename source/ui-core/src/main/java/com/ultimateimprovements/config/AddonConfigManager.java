package com.ultimateimprovements.config;

import com.ultimateimprovements.core.Main;
import com.ultimateimprovements.core.UltimateDirs;
import com.ultimateimprovements.util.ConsoleLogger;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * AddonConfigManager — one TOML config per addon under {@code plugins/UltimateImprovements/configs/}.
 * <p>
 * The family shares a single data folder ({@link UltimateDirs}); each addon gets its own
 * {@code configs/UI-<Addon>.toml} that holds BOTH its settings and its messages
 * ({@code messages} EN/default + {@code messages_ru} RU, plus any
 * {@code messages_<lang>} section added by hand) so the whole addon is configured
 * in one editable file. The global language lives in {@code messages.lang} inside
 * {@code UI-Core.toml}; {@code messages.fallback} (default "en") controls the
 * lookup fallback.
 * <p>
 * The public surface of {@code Main.getConfig()} is unchanged: keys are routed to the
 * owning addon's file by their first path segment ({@link #routeKey(String)}).
 */
public final class AddonConfigManager {

    /** Internal marker used to track dirty per-addon files. */
    public static final String DIRTY_KEY = "__dirty";

    /** Sub-folder inside the shared data folder holding all per-addon TOML files. */
    public static final String CONFIGS_DIR = UltimateDirs.CONFIGS;

    private static final Map<String, FileConfiguration> loaded = new LinkedHashMap<>();
    private static final List<PerAddonFile> files = new ArrayList<>();
    private static volatile boolean initialized = false;

    private AddonConfigManager() {}

    /** Bookkeeping for one per-addon TOML file. */
    private static final class PerAddonFile {
        final String addon;
        final File toml;
        PerAddonFile(String addon, File toml) { this.addon = addon; this.toml = toml; }
    }

    // ========================================================================
    // LIFECYCLE
    // ========================================================================

    /**
     * Generates every missing {@code configs/UI-<Addon>.toml} (settings + messages
     * templates from the bundled fragments) and loads all existing files into memory.
     */
    public static synchronized void init() {
        loaded.clear();
        files.clear();

        for (String addon : AddonCatalog.catalog()) {
            File toml = UltimateDirs.addonConfigToml(addon);
            files.add(new PerAddonFile(addon, toml));
            if (!toml.exists()) {
                generateFromBundle(addon, toml);
            }
            loaded.put(addon, loadAddonToml(addon, toml));
            if (addon.equals(AddonCatalog.CORE)) {
                // The core file is loaded — its read budget applies to the rest
                applyTimeoutFromCore();
            }
        }

        ConsoleLogger.info("[Config] Addon configs in " + UltimateDirs.CONFIGS + ": "
                + files.size() + " file(s)");
        migrateMovedSections();
        initialized = true;
    }

    /** Applies {@code config.read_timeout_sec} from the core view (default 5s, clamp 1..300). */
    private static void applyTimeoutFromCore() {
        FileConfiguration core = loaded.get(AddonCatalog.CORE);
        if (core != null) {
            ConfigReadGuard.setTimeoutSec(core.getInt("config.read_timeout_sec", 5));
        }
    }

    /** Whether {@link #init()} has run (composite config layer is active). */
    public static boolean isInitialized() {
        return initialized;
    }

    // ========================================================================
    // MOVED BLOCKS (settings + messages relocated between addon files)
    // ========================================================================

    /** One config block that moved from one addon's TOML to another. */
    private record MovedBlock(String sourceAddon, String prefix, String targetAddon) {}

    /**
     * Blocks relocated out of UI-Other (and one block out of UI-Core) into the
     * addon whose context they belong to. On an existing installation the values
     * are copied to the target file (overriding the freshly repaired defaults)
     * and removed from the source, so no duplicate survives and user
     * customisation is preserved. On a fresh installation the bundled templates
     * already hold the blocks only in their new files — nothing to move.
     */
    private static final List<MovedBlock> MOVED_BLOCKS = List.of(
            // settings
            new MovedBlock("UI-Other", "features.antimatter", "UI-Items"),
            new MovedBlock("UI-Other", "features.attributes", "UI-Player"),
            new MovedBlock("UI-Other", "features.beacon", "UI-Player"),
            new MovedBlock("UI-Other", "features.blockdmg", "UI-Player"),
            new MovedBlock("UI-Other", "features.boostedcobweb", "UI-Player"),
            new MovedBlock("UI-Other", "features.block_collapse", "UI-World"),
            new MovedBlock("UI-Other", "features.deathbell", "UI-Player"),
            new MovedBlock("UI-Other", "features.dragonegg", "UI-World"),
            new MovedBlock("UI-Other", "features.enderchest", "UI-World"),
            new MovedBlock("UI-Other", "features.entitylocator", "UI-Items"),
            new MovedBlock("UI-Other", "features.exp_bottle_upgrade", "UI-Items"),
            new MovedBlock("UI-Other", "features.glassbreak", "UI-Player"),
            new MovedBlock("UI-Other", "features.magnet", "UI-World"),
            new MovedBlock("UI-Other", "features.modeprotect", "UI-Essentials"),
            new MovedBlock("UI-Other", "features.shieldslowness", "UI-Player"),
            new MovedBlock("UI-Other", "features.terracotaspeed", "UI-Player"),
            new MovedBlock("UI-Other", "features.unbreakable_breaker", "UI-World"),
            new MovedBlock("UI-Other", "brand_spoof", "UI-Essentials"),
            new MovedBlock("UI-Other", "sunburn", "UI-Player"),
            new MovedBlock("UI-Other", "power", "UI-Essentials"),
            new MovedBlock("UI-Other", "scheduled_restart", "UI-Essentials"),
            new MovedBlock("UI-Other", "suicide", "UI-Player"),
            new MovedBlock("UI-Other", "motd", "UI-Display"),
            new MovedBlock("UI-Other", "structure_integrity", "UI-World"),
            // messages
            new MovedBlock("UI-Other", "messages.power", "UI-Essentials"),
            new MovedBlock("UI-Other", "messages_ru.power", "UI-Essentials"),
            new MovedBlock("UI-Other", "messages.suicide", "UI-Player"),
            new MovedBlock("UI-Other", "messages_ru.suicide", "UI-Player"),
            new MovedBlock("UI-Other", "messages.sunburn", "UI-Player"),
            new MovedBlock("UI-Other", "messages_ru.sunburn", "UI-Player"),
            new MovedBlock("UI-Core", "messages.features.modeprotect", "UI-Essentials"),
            new MovedBlock("UI-Core", "messages_ru.features.modeprotect", "UI-Essentials")
    );

    /**
     * Copies every moved block to its new file, removes it from the old file and
     * persists both. Runs after all files are loaded (so the target view exists)
     * and is idempotent: an installation already cleaned up has no source keys.
     */
    private static void migrateMovedSections() {
        boolean any = false;
        boolean attributesMoved = false;
        for (MovedBlock block : MOVED_BLOCKS) {
            FileConfiguration source = loaded.get(block.sourceAddon());
            FileConfiguration target = loaded.get(block.targetAddon());
            if (source == null || target == null) continue;

            List<String> leaves = new ArrayList<>();
            for (String key : source.getKeys(true)) {
                if (source.isConfigurationSection(key)) continue;
                if (key.equals(block.prefix()) || key.startsWith(block.prefix() + ".")) {
                    leaves.add(key);
                }
            }
            if (leaves.isEmpty()) continue;
            if (block.targetAddon().equals("UI-Player") && block.prefix().equals("features.beacon")) {
                // Old scalar beacon keys must not overwrite the new effect subsections.
                leaves.removeIf(key -> key.equals("features.beacon.glowing")
                        || key.equals("features.beacon.blindness")
                        || key.equals("features.beacon.regeneration_amplifier")
                        || key.equals("features.beacon.resistance_amplifier"));
                if (leaves.isEmpty()) continue;
            }

            for (String key : leaves) {
                target.set(key, source.get(key));
            }
            for (String key : leaves) {
                source.set(key, null);
            }
            source.set(DIRTY_KEY, true);
            target.set(DIRTY_KEY, true);
            if (block.targetAddon().equals("UI-Player") && block.prefix().equals("features.attributes")) {
                attributesMoved = true;
            }
            ConsoleLogger.info("[Config] Moved " + block.prefix() + ": "
                    + block.sourceAddon() + ".toml → " + block.targetAddon() + ".toml");
            any = true;
        }
        if (!any) return;

        if (attributesMoved) {
            FileConfiguration player = loaded.get("UI-Player");
            if (player instanceof YamlConfiguration yaml) upgradeAttributeUnits(yaml);
        }
        saveAll();
    }

    /** Re-reads every per-addon TOML file (called by {@code /ui reload}). */
    public static synchronized void reloadAll() {
        for (PerAddonFile f : files) {
            loaded.put(f.addon, loadAddonToml(f.addon, f.toml));
            if (f.addon.equals(AddonCatalog.CORE)) {
                applyTimeoutFromCore();
            }
        }
        migrateMovedSections();
        ConsoleLogger.info("[Config] Addon configs reloaded (" + files.size() + " file(s))");
    }

    /**
     * Saves in-memory changes back to disk.
     * Only files that were actually touched are rewritten ({@link #touch(String)}).
     */
    public static synchronized void saveAll() {
        for (PerAddonFile f : files) {
            FileConfiguration cfg = loaded.get(f.addon);
            if (cfg == null || !cfg.getBoolean("__dirty", false)) continue;
            writeAddonToml(f.addon, f.toml, cfg);
            cfg.set("__dirty", null);
        }
    }

    /** Marks an addon's config as modified (persisted by the next saveAll()). */
    public static void touch(String addon) {
        FileConfiguration cfg = loaded.get(addon);
        if (cfg != null) cfg.set("__dirty", true);
    }

    /** Marks the config that owns {@code key} as modified. */
    public static void touchKey(String key) {
        touch(addonOfKey(key));
    }

    // ========================================================================
    // VIEWS (for CompositeConfig routing)
    // ========================================================================

    /** @return the in-memory view of one addon's config (never null for known addons). */
    public static synchronized FileConfiguration viewOf(String addon) {
        FileConfiguration cfg = loaded.get(addon);
        if (cfg != null) return cfg;
        // unknown addon name — create an ephemeral in-memory view (not persisted)
        YamlConfiguration fresh = new YamlConfiguration();
        loaded.put(addon, fresh);
        return fresh;
    }

    /** @return snapshot of every loaded per-addon view (including the core's). */
    public static synchronized List<FileConfiguration> allViews() {
        return new ArrayList<>(loaded.values());
    }

    // ========================================================================
    // KEY ROUTING
    // ========================================================================

    /** @return the addon owning the given config key (path-aware, longest prefix wins). */
    public static String addonOfKey(String key) {
        return AddonCatalog.addonOfPath(key);
    }

    /** @return true if the key belongs to a per-addon file (false = UI-Core). */
    public static boolean isAddonKey(String key) {
        return !addonOfKey(key).equals(AddonCatalog.CORE);
    }

    /**
     * Reads a raw value from the owning addon's config.
     * Falls back to the bundled commented TOML template when the key is missing on disk.
     */
    public static Object get(String key) {
        String addon = addonOfKey(key);
        FileConfiguration cfg = loaded.get(addon);
        if (cfg == null) return null;
        if (cfg.isSet(key)) return cfg.get(key);
        Main plugin = Main.getInstance();
        if (plugin == null) return null;
        CommentedTomlTemplate tmpl = CommentedTomlTemplate.loadResource(plugin, "config/" + addon + ".toml");
        return tmpl == null ? null : tmpl.toBukkit().get(key);
    }

    /** Set + immediate persist into the owning addon's TOML. */
    public static void set(String key, Object value) {
        String addon = addonOfKey(key);
        FileConfiguration cfg = loaded.get(addon);
        if (cfg == null) return;
        cfg.set(key, value);
        writeAddonToml(addon, UltimateDirs.addonConfigToml(addon), cfg);
    }

    // ========================================================================
    // INTERNALS
    // ========================================================================

    /**
     * Loads (or creates) the in-memory view of one addon TOML. When the file
     * is unreadable (or the read exceeds {@code config.read_timeout_sec}) its
     * contents are salvaged ({@link TomlCrashSalvage}); if it still cannot be
     * parsed the file is backed up and regenerated from the bundled commented
     * TOML template. Comments in the file are preserved on every write (see
     * {@link CommentedTomlTemplate}).
     */
    private static FileConfiguration loadAddonToml(String addon, File toml) {
        TomlCrashSalvage.salvageFile(toml, m -> logSalvage(addon, m));
        YamlConfiguration view = new YamlConfiguration();
        if (toml.exists()) {
            if (!parseIntoView(toml, view)) {
                ConsoleLogger.warn("[Config/" + addon + "] unreadable — backing up and regenerating from the commented TOML template");
                backupFile(toml);
                generateFromBundle(addon, toml);
                if (toml.exists()) {
                    parseIntoView(toml, view);
                }
            }
        }
        // Old installations still use `messages` (RU) + `messages` (EN): convert
        // them to the current `messages` (EN/default) + `messages_ru` layout before
        // the bundled defaults are merged in.
        int migrated = migrateMessageLayout(view);
        // Rename value blocks whose section/key changed name between releases.
        int renamed = renameLegacyKeys(addon, view);
        // Drop legacy scalar beacon keys so repairFromBundle can install the
        // effect-subsection layout without colliding with old leaf values.
        int beaconMigrated = migrateLegacyBeaconConfig(addon, view);
        // Repair: fill missing keys from the bundled commented TOML template so new
        // plugin versions add new settings/messages even when the file already exists.
        int repaired = repairFromBundle(addon, view);
        // Upgrades of values that ALREADY exist on disk but changed their default shape
        // in a newer version — repairFromBundle only fills MISSING keys.
        int upgraded = upgradeExistingValues(addon, view);
        if (migrated > 0 || renamed > 0 || beaconMigrated > 0 || repaired > 0 || upgraded > 0) {
            writeAddonToml(addon, toml, view);
        }
        return view;
    }

    /** One config block (section or leaf) whose path was renamed between releases. */
    private record RenamedBlock(String addon, String oldPrefix, String newPrefix) {}

    /**
     * Renames applied while loading an addon file, before the bundled defaults are
     * merged. Values already present under the new path are never overwritten;
     * the old path is removed, so the migration runs once and user customisation
     * survives the rename.
     */
    private static final List<RenamedBlock> RENAMED_BLOCKS = List.of(
            // The compact reactor structure is called compact_energy_reactor now.
            new RenamedBlock("UI-MBS", "nuclear_reactor", "compact_energy_reactor"),
            new RenamedBlock("UI-Other",
                    "messages.structures.nuclear_reactor",
                    "messages.structures.compact_energy_reactor"),
            new RenamedBlock("UI-Other",
                    "messages_ru.structures.nuclear_reactor",
                    "messages_ru.structures.compact_energy_reactor"),
            // Display-name keys: original spelling and the interim one.
            new RenamedBlock("UI-Other",
                    "messages.structures.names.nuclear_reactor",
                    "messages.structures.names.compact_energy_reactor"),
            new RenamedBlock("UI-Other",
                    "messages.structures.names.nuclearreactor",
                    "messages.structures.names.compact_energy_reactor"),
            new RenamedBlock("UI-Other",
                    "messages_ru.structures.names.nuclear_reactor",
                    "messages_ru.structures.names.compact_energy_reactor"),
            new RenamedBlock("UI-Other",
                    "messages_ru.structures.names.nuclearreactor",
                    "messages_ru.structures.names.compact_energy_reactor"),
            // The ender chest explosion advancement was renamed.
            new RenamedBlock("UI-Advancements",
                    "advancements.blowed_by_echest",
                    "advancements.unscheduled_disassembly"),
            new RenamedBlock("UI-Datapack",
                    "messages.datapack.advancement.blowed_by_echest",
                    "messages.datapack.advancement.unscheduled_disassembly"),
            new RenamedBlock("UI-Datapack",
                    "messages_ru.datapack.advancement.blowed_by_echest",
                    "messages_ru.datapack.advancement.unscheduled_disassembly"));

    /**
     * Copies every renamed block from its old path to the new one (leaving an
     * existing new value untouched) and removes the old path. Idempotent: once
     * the old keys are gone this is a no-op.
     *
     * @return number of moved leaves
     */
    private static int renameLegacyKeys(String addon, YamlConfiguration view) {
        int renamed = 0;
        for (RenamedBlock block : RENAMED_BLOCKS) {
            if (!block.addon().equals(addon)) continue;

            List<String> leaves = new ArrayList<>();
            for (String key : view.getKeys(true)) {
                if (view.isConfigurationSection(key)) continue;
                if (key.equals(block.oldPrefix()) || key.startsWith(block.oldPrefix() + ".")) {
                    leaves.add(key);
                }
            }
            if (leaves.isEmpty()) continue;

            for (String key : leaves) {
                String target = block.newPrefix() + key.substring(block.oldPrefix().length());
                if (!view.isSet(target)) view.set(target, view.get(key));
                view.set(key, null);
            }
            ConsoleLogger.info("[Config] Renamed " + block.oldPrefix()
                    + " → " + block.newPrefix() + " (" + addon + ".toml)");
            renamed += leaves.size();
        }
        return renamed;
    }

    /**
     * Migrates the legacy UI-Player beacon block to the effect-subsection layout.
     * The old keys {@code features.beacon.glowing}/{@code blindness} were scalar
     * booleans and collide with the new {@code [features.beacon.glowing]} /
     * {@code [features.beacon.blindness]} tables; the old amplifier keys are no
     * longer used. Removing them before {@link #repairFromBundle} lets the bundled
     * template add the new effect subsections. Idempotent once the old keys are gone.
     */
    private static int migrateLegacyBeaconConfig(String addon, YamlConfiguration view) {
        if (!"UI-Player".equals(addon)) return 0;
        String base = "features.beacon";
        int removed = 0;
        for (String key : List.of("glowing", "blindness")) {
            String path = base + "." + key;
            if (view.isSet(path) && !view.isConfigurationSection(path)) {
                view.set(path, null);
                removed++;
            }
        }
        for (String key : List.of("regeneration_amplifier", "resistance_amplifier")) {
            String path = base + "." + key;
            if (view.isSet(path)) {
                view.set(path, null);
                removed++;
            }
        }
        if (removed > 0) {
            ConsoleLogger.info("[Config/UI-Player] Migrated legacy features.beacon keys to effect subsections");
        }
        return removed;
    }

    /**
     * Converts the pre-1.20 language layout to the current one:
     * <ul>
     *   <li>old {@code messages} (Russian) → {@code messages_ru};</li>
     *   <li>old {@code messages} (English) → {@code messages} (the new
     *       unsuffixed default section).</li>
     * </ul>
     * Runs before {@link #repairFromBundle} so the newly generated template keys
     * are merged into the migrated sections, and is idempotent: once
     * {@code messages} is gone the method is a no-op. Languages added by hand
     * ({@code messages_cn}, ...) are never touched.
     *
     * @return number of moved leaves (0 when the file is already in the new layout)
     */
    private static int migrateMessageLayout(YamlConfiguration view) {
        if (view.getConfigurationSection(MessageLanguages.DEFAULT_SECTION + "_en") == null) return 0;

        String active = view.getString(MessageLanguages.DEFAULT_SECTION + ".lang",
                MessageLanguages.DEFAULT);
        List<String> oldRu = leavesUnder(view, MessageLanguages.DEFAULT_SECTION);
        List<String> oldEn = leavesUnder(view, MessageLanguages.DEFAULT_SECTION + "_en");

        int moved = 0;
        String ruPrefix = MessageLanguages.SECTION_PREFIX + "ru.";
        for (String key : oldRu) {
            String suffix = key.substring(MessageLanguages.DEFAULT_SECTION.length() + 1);
            if (suffix.equals("lang") || suffix.equals("fallback")) continue;
            String target = ruPrefix + suffix;
            if (!view.isSet(target)) {
                view.set(target, view.get(key));
                moved++;
            }
            view.set(key, null);
        }
        for (String key : oldEn) {
            String suffix = key.substring(MessageLanguages.DEFAULT_SECTION.length() + 4);
            view.set(MessageLanguages.DEFAULT_SECTION + "." + suffix, view.get(key));
            view.set(key, null);
            moved++;
        }

        view.set(MessageLanguages.DEFAULT_SECTION + ".lang", MessageLanguages.normalize(active));
        if (!view.isSet(MessageLanguages.DEFAULT_SECTION + ".fallback")) {
            view.set(MessageLanguages.DEFAULT_SECTION + ".fallback", MessageLanguages.DEFAULT);
        }
        ConsoleLogger.info("[Config] Migrated messages: old messages → messages_ru, "
                + "messages_en → messages (English is the default section)");
        return moved;
    }

    /** @return every leaf key under {@code prefix} (the prefix itself excluded). */
    private static List<String> leavesUnder(YamlConfiguration view, String prefix) {
        List<String> leaves = new ArrayList<>();
        for (String key : view.getKeys(true)) {
            if (view.isConfigurationSection(key)) continue;
            if (key.startsWith(prefix + ".")) leaves.add(key);
        }
        return leaves;
    }

    /**
     * Parses one TOML file into the view under the read timeout
     * ({@code config.read_timeout_sec}). False when the file is broken OR too
     * slow to read — both recover through the backup + regenerate path.
     */
    private static boolean parseIntoView(File toml, YamlConfiguration view) {
        try {
            Map<String, Object> map = ConfigReadGuard.read(toml, () -> {
                try (InputStream in = new java.io.FileInputStream(toml)) {
                    return new com.moandjiezana.toml.Toml()
                            .read(new InputStreamReader(in, StandardCharsets.UTF_8)).toMap();
                } catch (Exception e) {
                    throw new IllegalArgumentException(e.getMessage(), e);
                }
            });
            if (map != null) flattenInto(map, "", view);
            return true;
        } catch (Exception e) {
            ConsoleLogger.warn("[Config] read failed: " + e.getMessage());
            return false;
        }
    }

    /** Fills missing keys from the bundled commented TOML template. @return number of added keys. */
    private static int repairFromBundle(String addon, YamlConfiguration view) {
        Main plugin = Main.getInstance();
        if (plugin == null) return 0;
        CommentedTomlTemplate tmpl = CommentedTomlTemplate.loadResource(plugin, "config/" + addon + ".toml");
        if (tmpl == null) return 0;
        FileConfiguration ref = tmpl.toBukkit();
        int added = 0;
        for (String path : ref.getKeys(true)) {
            if (ref.isConfigurationSection(path)) continue;
            if (!view.isSet(path)) {
                view.set(path, ref.get(path));
                added++;
            }
        }
        return added;
    }

    /** Standard "Time remaining" line of the block dialog (added by {@link #upgradeExistingValues}). */
    private static final String BLOCK_TIME_LINE =
            "<gray>Time remaining <dark_gray>»</dark_gray> <white>%duration%</white>";

    /**
     * Old plain (non-clickable) defaults of the LuckPerms download line, before
     * the link gained a MiniMessage {@code open_url} click event in
     * 1.12.0-alpha.4. Used once to upgrade untouched installs.
     */
    private static final Map<String, String> OLD_DOWNLOAD_LINES = Map.of(
            "messages_ru", "<yellow>Скачать: <white>https://luckperms.net/download</white></yellow>",
            "messages", "<yellow>Download: <white>https://luckperms.net/download</white></yellow>");

    /**
     * Upgrades values that already exist on disk but changed their default shape in a
     * newer plugin version. {@link #repairFromBundle(String, YamlConfiguration)} only
     * fills MISSING keys, so a list template that gained a line would otherwise stay
     * stale forever on an existing installation (e.g. the block dialog gained the
     * "Time remaining" line in 1.8.5-alpha.34, but the live {@code block} key already
     * existed — the new line never appeared).
     * <p>
     * Currently: {@code messages.punishment.block} (EN) and {@code messages.punishment.block} —
     * when the stored list has no {@code %duration%} entry, the standard time line is
     * inserted right after the {@code %reason%} line (i.e. between Reason and the
     * appeal/Discord lines). Idempotent: a list that already has the line is untouched.
     *
     * @return number of upgraded values
     */
    /**
     * Drops the obsolete fixed {@code radiation.food_reduction} value from
     * older UI-Shared configs. Eating now removes radiation equal to the
     * food's own {@code (nutrition + saturation)} scaled by
     * {@code radiation.food_reduction_multiplier}; the bundled template
     * repair installs the new key, and the old one would otherwise linger
     * unused in the file. Idempotent once the old key is gone.
     *
     * @return number of removed keys
     */
    private static int upgradeSharedRadiationFood(YamlConfiguration view) {
        if (!view.isSet("radiation.food_reduction")) return 0;
        view.set("radiation.food_reduction", null);
        ConsoleLogger.info("[Config/UI-Shared] Removed obsolete radiation.food_reduction "
                + "(use radiation.food_reduction_multiplier)");
        return 1;
    }

    /**
     * Replaces the hardcoded per-tick suffix in older dosimeter messages with
     * the {@code %unit%} placeholder, so {@code radiation.dosimeter_mode}
     * actually changes the displayed unit on existing installations. Repair
     * only fills missing keys, and the old message already exists with a
     * literal {@code /t}. A message that already has {@code %unit%} (or does
     * not contain the known suffixes) is left untouched. Idempotent.
     *
     * @return number of upgraded messages
     */
    private static int upgradeDosimeterUnit(YamlConfiguration view) {
        int upgraded = 0;
        for (String root : new String[]{"messages", "messages_ru"}) {
            String path = root + ".dosimeter";
            String value = view.getString(path, null);
            if (value == null || value.contains("%unit%")) continue;
            String updated = value
                    .replace("mSv/t", "mSv%unit%")
                    .replace("мЗв/т", "мЗв%unit%");
            if (!updated.equals(value)) {
                view.set(path, updated);
                upgraded++;
                ConsoleLogger.info("[Config/UI-Shared] Updated " + path
                        + " to use %unit% for the dosimeter rate suffix");
            }
        }
        return upgraded;
    }

    /**
     * UI-AI trigger list upgrade. Alpha.1 shipped {@code ["ai", "дипсик"]};
     * alpha.4 replaced it with the English whole-word trigger list. Repair only
     * fills missing keys, so untouched installations would keep the old list and
     * never answer {@code mcai}, {@code agent}, ... The old two-entry list is
     * upgraded as-is; a customised list is left alone. The two chat write
     * switches were removed in 1.32.0-alpha.5 and are dropped from the file.
     *
     * @return number of upgraded values
     */
    private static int upgradeAiSettings(YamlConfiguration view) {
        int upgraded = 0;

        List<String> triggers = view.getStringList("ai.chat_triggers");
        if (triggers != null && triggers.size() == 2
                && "ai".equalsIgnoreCase(triggers.get(0).strip())
                && "дипсик".equalsIgnoreCase(triggers.get(1).strip())) {
            view.set("ai.chat_triggers", new ArrayList<>(List.of(
                    "ai", "agent", "assistant", "chatai", "minecraftai", "mcai")));
            upgraded++;
            ConsoleLogger.info("[Config/UI-AI] Upgraded ai.chat_triggers to the English whole-word list");
        }

        // 1.32.0-alpha.7 switched the stock model to deepseek-flash and enabled
        // console use for chat triggers (the permission gate is the real guard).
        // A schema revision makes this a one-time upgrade: unlike a check for the
        // old value, it does not flip a user's later chat_allow_console = false
        // back to true on every restart.
        int revision = view.getInt("ai.config_revision", 1);
        if (revision < 2) {
            String stockModel = view.getString("ai.model", null);
            if (stockModel != null && "deepseek-chat".equalsIgnoreCase(stockModel.strip())) {
                view.set("ai.model", "deepseek-flash");
                ConsoleLogger.info("[Config/UI-AI] Upgraded ai.model: deepseek-chat → deepseek-flash");
                upgraded++;
            }
            if (view.isSet("ai.chat_allow_console")
                    && !view.getBoolean("ai.chat_allow_console", true)) {
                view.set("ai.chat_allow_console", true);
                ConsoleLogger.info("[Config/UI-AI] Enabled ai.chat_allow_console "
                        + "(chat triggers may use console commands; ai.console_permission still applies)");
                upgraded++;
            }
            view.set("ai.config_revision", 2);
            revision = 2;
            upgraded++;
        }

        // Revision 3: the stock system prompt gained the block_ai tool rules and
        // was shortened. Only the unmodified stock prompt is replaced; a
        // customised prompt is left alone.
        if (revision < 3) {
            String current = view.getString("ai.system_prompt", "");
            boolean stock = current != null
                    && current.contains("You are the AI assistant of a Minecraft server running the UltimateImprovements plugin family.")
                    && !current.contains("block_ai");
            if (stock) {
                Main plugin = Main.getInstance();
                if (plugin != null) {
                    CommentedTomlTemplate tmpl = CommentedTomlTemplate.loadResource(plugin, "config/UI-AI.toml");
                    if (tmpl != null) {
                        String replacement = tmpl.toBukkit().getString("ai.system_prompt");
                        if (replacement != null && !replacement.isBlank()) {
                            view.set("ai.system_prompt", replacement);
                            ConsoleLogger.info("[Config/UI-AI] Updated ai.system_prompt with block_ai rules");
                            upgraded++;
                        }
                    }
                }
            }
            view.set("ai.config_revision", 3);
            upgraded++;
        }

        // Revision 4: block_ai reasons became mandatory and MiniMessage-aware,
        // and the block_ai tool description/parameters/messages moved to config.
        // Only the unmodified stock prompt is replaced; a customised prompt is
        // left alone.
        if (revision < 4) {
            String current = view.getString("ai.system_prompt", "");
            boolean stock = current != null
                    && current.contains("You are the AI assistant of a Minecraft server running the UltimateImprovements plugin family.")
                    && current.contains("- block_ai:")
                    && !current.contains("reason (required;");
            if (stock) {
                Main plugin = Main.getInstance();
                if (plugin != null) {
                    CommentedTomlTemplate tmpl = CommentedTomlTemplate.loadResource(plugin, "config/UI-AI.toml");
                    if (tmpl != null) {
                        String replacement = tmpl.toBukkit().getString("ai.system_prompt");
                        if (replacement != null && !replacement.isBlank()) {
                            view.set("ai.system_prompt", replacement);
                            ConsoleLogger.info("[Config/UI-AI] Updated ai.system_prompt with the required block_ai reason rule");
                            upgraded++;
                        }
                    }
                }
            }
            view.set("ai.config_revision", 4);
            upgraded++;
        }

        // Revision 5: Markdown in AI answers is converted to MiniMessage; the
        // stock system prompt now says MiniMessage or Markdown may be used.
        // Only the unmodified stock prompt is replaced; a customised prompt is
        // left alone (FORMAT_RULES still covers the format for it).
        if (revision < 5) {
            String current = view.getString("ai.system_prompt", "");
            boolean stock = current != null
                    && current.contains("You are the AI assistant of a Minecraft server running the UltimateImprovements plugin family.")
                    && current.contains("Markdown is NOT supported");
            if (stock) {
                Main plugin = Main.getInstance();
                if (plugin != null) {
                    CommentedTomlTemplate tmpl = CommentedTomlTemplate.loadResource(plugin, "config/UI-AI.toml");
                    if (tmpl != null) {
                        String replacement = tmpl.toBukkit().getString("ai.system_prompt");
                        if (replacement != null && !replacement.isBlank()) {
                            view.set("ai.system_prompt", replacement);
                            ConsoleLogger.info("[Config/UI-AI] Updated ai.system_prompt with MiniMessage or Markdown format rules");
                            upgraded++;
                        }
                    }
                }
            }
            view.set("ai.config_revision", 5);
            upgraded++;
        }

        // Revision 6: trusted players mechanic added: the stock system prompt
        // gained the trusted_players rules. Only the unmodified stock prompt is
        // replaced; a customised prompt is left alone.
        if (revision < 6) {
            String current = view.getString("ai.system_prompt", "");
            boolean stock = current != null
                    && current.contains("You are the AI assistant of a Minecraft server running the UltimateImprovements plugin family.")
                    && !current.contains("trusted_players");
            if (stock) {
                Main plugin = Main.getInstance();
                if (plugin != null) {
                    CommentedTomlTemplate tmpl = CommentedTomlTemplate.loadResource(plugin, "config/UI-AI.toml");
                    if (tmpl != null) {
                        String replacement = tmpl.toBukkit().getString("ai.system_prompt");
                        if (replacement != null && !replacement.isBlank()) {
                            view.set("ai.system_prompt", replacement);
                            ConsoleLogger.info("[Config/UI-AI] Updated ai.system_prompt with trusted_players rules");
                            upgraded++;
                        }
                    }
                }
            }
            view.set("ai.config_revision", 6);
            upgraded++;
        }

        for (String key : new String[]{"ai.chat_allow_write_chat", "ai.chat_allow_write_private"}) {
            if (view.isSet(key)) {
                view.set(key, null);
                upgraded++;
                ConsoleLogger.info("[Config/UI-AI] Removed obsolete " + key + " (replaced by the reply tool)");
            }
        }
        return upgraded;
    }

    private static int upgradeExistingValues(String addon, YamlConfiguration view) {
        if ("UI-Chat".equals(addon)) return upgradeChatFormatColors(view);
        if ("UI-AI".equals(addon)) return upgradeAiSettings(view);
        if ("UI-Player".equals(addon)) return upgradeAttributeUnits(view);
        if ("UI-MBS".equals(addon)) return upgradeMeltdownCountdowns(view);
        if ("UI-Guard".equals(addon)) return upgradeGuardCommandLists(view);
        if ("UI-Essentials".equals(addon)) return upgradePowerMessages(view);
        if ("UI-Auth".equals(addon)) return upgradeAuthUsageLine(view) + upgradeAuthPasswordLength(view);
        if ("UI-Datapack".equals(addon)) return upgradeDatapackWorldgenOverrides(view);
        if ("UI-Shared".equals(addon)) {
            return upgradeSharedRadiationFood(view) + upgradeDosimeterUnit(view);
        }
        if (!"UI-Core".equals(addon)) return 0;
        int upgraded = 0;
        for (String root : new String[]{"messages", "messages_ru"}) {
            String path = root + ".punishment.block";
            if (!view.isSet(path)) continue;
            List<String> lines = view.getStringList(path);
            if (lines == null || lines.isEmpty()) continue;

            boolean hasDuration = false;
            for (String line : lines) {
                if (line != null && line.contains("%duration%")) {
                    hasDuration = true;
                    break;
                }
            }
            if (hasDuration) continue;

            List<String> updated = new ArrayList<>(lines);
            int insertAt = updated.size();
            for (int i = 0; i < updated.size(); i++) {
                String line = updated.get(i);
                if (line != null && line.contains("%reason%")) {
                    insertAt = i + 1;
                    break;
                }
            }
            updated.add(insertAt, BLOCK_TIME_LINE);
            view.set(path, updated);
            upgraded++;
            ConsoleLogger.info("[Config/UI-Core] Upgraded " + path
                    + ": inserted the \"Time remaining\" line into the block dialog template");
        }
        return upgraded + upgradeLuckPermsDownloadLink(view);
    }

    /**
     * Restores the bundled {@code [datapack.worldgen_overrides]} lists that
     * 1.45.0-alpha.6 shipped empty (ore tuning, structure spacing, tall-world
     * dimension types) on installations whose config still has the empty list.
     * Repair only fills MISSING keys, so existing empty lists would otherwise
     * never pick up the restored defaults. A non-empty (customised) list is
     * left untouched, and the upgrade runs once because the list becomes
     * non-empty.
     *
     * @return number of upgraded list keys
     */
    private static int upgradeDatapackWorldgenOverrides(YamlConfiguration view) {
        Main plugin = Main.getInstance();
        if (plugin == null) return 0;
        CommentedTomlTemplate tmpl = CommentedTomlTemplate.loadResource(plugin, "config/UI-Datapack.toml");
        if (tmpl == null) return 0;
        FileConfiguration ref = tmpl.toBukkit();
        int upgraded = 0;
        for (String key : new String[]{"noise_settings", "feature", "placed_feature", "structure_set", "dimension_type"}) {
            String path = "datapack.worldgen_overrides." + key;
            List<String> current = view.getStringList(path);
            if (current != null && !current.isEmpty()) {
                // alpha.6 shipped only the singleton noise_settings default and
                // alpha.9 shipped the legacy restored list; replace either with
                // the current bundled list, leaving customised lists alone.
                boolean legacyNoiseDefault = key.equals("noise_settings")
                        && ((current.size() == 1
                                && "minecraft:overworld sea_level = -64".equals(current.get(0)))
                            || (current.size() == 8
                                && current.contains("minecraft:overworld sea_level = 0")
                                && current.contains("minecraft:nether sea_level = 127")));
                if (legacyNoiseDefault) {
                    List<String> defaults = ref.getStringList(path);
                    if (defaults != null && !defaults.isEmpty()) {
                        view.set(path, new ArrayList<>(defaults));
                        upgraded++;
                        ConsoleLogger.info("[Config/UI-Datapack] Restored bundled defaults for " + path
                                + " (" + defaults.size() + " entries)");
                    }
                }
                continue;
            }
            List<String> defaults = ref.getStringList(path);
            if (defaults == null || defaults.isEmpty()) continue;
            view.set(path, new ArrayList<>(defaults));
            upgraded++;
            ConsoleLogger.info("[Config/UI-Datapack] Restored bundled defaults for " + path
                    + " (" + defaults.size() + " entries)");
        }
        return upgraded;
    }

    /**
     * Adds the MiniMessage {@code open_url} click event to the LuckPerms download
     * line when it still holds the old plain default. Any customised value is
     * left untouched. Idempotent: a clickable line no longer matches.
     *
     * @return number of upgraded values
     */
    private static int upgradeLuckPermsDownloadLink(YamlConfiguration view) {
        int upgraded = 0;
        for (Map.Entry<String, String> entry : OLD_DOWNLOAD_LINES.entrySet()) {
            String path = entry.getKey() + ".luckperms_warning.download";
            String current = view.getString(path, null);
            if (current == null || !current.equals(entry.getValue())) continue;
            String updated = current
                    .replace("<white>https://luckperms.net/download</white>",
                            "<click:open_url:'https://luckperms.net/download'>"
                                    + "<white><u>https://luckperms.net/download</u></white></click>");
            view.set(path, updated);
            upgraded++;
            ConsoleLogger.info("[Config/UI-Core] Upgraded " + path
                    + ": added a clickable open_url event to the LuckPerms download link");
        }
        return upgraded;
    }

    /**
     * The vanilla /stop and /restart deprecation notices used to point at the
     * removed {@code /ui power off|reboot} command. Rewrite those links to
     * {@code /ui stop|restart} while leaving any other customisation intact.
     * Idempotent: a value without the old command names is untouched.
     *
     * @return number of upgraded values
     */
    private static int upgradePowerMessages(YamlConfiguration view) {
        int upgraded = 0;
        for (String root : new String[]{"messages", "messages_ru"}) {
            String path = root + ".power.vanilla_deprecated";
            String current = view.getString(path, null);
            if (current == null) continue;
            String updated = current
                    .replace("/ui power off", "/ui stop")
                    .replace("/ui power reboot", "/ui restart");
            if (!updated.equals(current)) {
                view.set(path, updated);
                upgraded++;
                ConsoleLogger.info("[Config/UI-Essentials] Upgraded " + path
                        + ": replaced /ui power links with /ui stop|restart");
            }
        }
        return upgraded;
    }

    /**
     * Vanilla {@code /op}, {@code /deop}, {@code /stop} and {@code /restart}
     * no longer belong to the command policy: they have dedicated
     * deprecated-but-allowed flows (repeat-to-confirm, console confirmation).
     * Existing installations still list them in
     * {@code command_policy.disabled_commands} (blocked with 011) and miss
     * {@code stop}/{@code restart} in {@code sudo.dangerous_commands}.
     * <p>
     * This upgrade removes those four entries from the disabled list, appends
     * {@code op}/{@code deop}/{@code stop}/{@code restart} to the sudo list once,
     * turns the policy off when its list becomes empty, and drops the stale
     * {@code ui sudo} entry (self-service management is never sudo-gated — its
     * reset subcommand is the recovery path for a forgotten password).
     * Idempotent — a config already in the new shape is untouched.
     *
     * @return number of upgraded values
     */
    private static int upgradeGuardCommandLists(YamlConfiguration view) {
        int upgraded = 0;

        List<String> disabled = view.getStringList("command_policy.disabled_commands");
        if (disabled != null && !disabled.isEmpty()) {
            List<String> filtered = disabled.stream()
                    .filter(entry -> entry != null && !isDedicatedFlowCommand(entry))
                    .toList();
            if (filtered.size() != disabled.size()) {
                view.set("command_policy.disabled_commands", new ArrayList<>(filtered));
                upgraded++;
                ConsoleLogger.info("[Config/UI-Guard] command_policy.disabled_commands: "
                        + "removed op/deop/stop/restart — they have dedicated flows now");
            }
            // A policy left without any entries is meaningless: default is off.
            if (filtered.isEmpty() && view.getBoolean("command_policy.enabled", false)) {
                view.set("command_policy.enabled", false);
                upgraded++;
                ConsoleLogger.info("[Config/UI-Guard] command_policy.enabled: disabled "
                        + "(the disabled-commands list is empty)");
            }
        }

        List<String> dangerous = view.getStringList("sudo.dangerous_commands");
        if (dangerous != null && !dangerous.isEmpty()) {
            List<String> updated = new ArrayList<>(dangerous);
            boolean changed = false;
            boolean added = false;
            boolean hadUiPower = false;
            // /ui power split into /ui stop and /ui restart.
            for (int i = 0; i < updated.size(); i++) {
                String entry = updated.get(i);
                if (entry != null && "ui power".equalsIgnoreCase(entry.trim())) {
                    updated.set(i, "ui stop");
                    hadUiPower = true;
                    changed = true;
                }
            }
            if (hadUiPower && updated.stream().noneMatch(existing -> "ui restart".equalsIgnoreCase(existing.trim()))) {
                updated.add("ui restart");
                changed = true;
            }
            if (hadUiPower) {
                ConsoleLogger.info("[Config/UI-Guard] sudo.dangerous_commands: "
                        + "replaced ui power with ui stop/ui restart");
            }
            for (String entry : new String[]{"op", "deop", "stop", "restart", "ui uninstall",
                    "ui auth changepassword other"}) {
                if (updated.stream().noneMatch(existing -> entry.equalsIgnoreCase(existing.trim()))) {
                    updated.add(entry);
                    added = true;
                }
            }
            if (added) {
                changed = true;
                ConsoleLogger.info("[Config/UI-Guard] sudo.dangerous_commands: "
                        + "added vanilla op/deop/stop/restart, ui uninstall and ui auth changepassword other");
            }
            // "/ui sudo ..." is self-service sudo management: /ui sudo reset is
            // the recovery path for a forgotten password and must not be gated
            // by the password dialog. Older configs still list it — drop it.
            int beforeSelfService = updated.size();
            updated.removeIf(AddonConfigManager::isSudoSelfServiceEntry);
            if (updated.size() != beforeSelfService) {
                changed = true;
                ConsoleLogger.info("[Config/UI-Guard] sudo.dangerous_commands: "
                        + "removed ui sudo — it is self-service and never sudo-gated");
            }
            if (changed) {
                view.set("sudo.dangerous_commands", updated);
                upgraded++;
            }
        }

        return upgraded;
    }

    /** Whether a sudo-list entry points at the self-service {@code /ui sudo} command. */
    private static boolean isSudoSelfServiceEntry(String entry) {
        String normalized = entry.trim().toLowerCase(java.util.Locale.ROOT);
        if (normalized.startsWith("/")) normalized = normalized.substring(1);
        return normalized.equals("ui sudo") || normalized.startsWith("ui sudo ");
    }

    /** Whether a command-policy entry points at a command with a dedicated flow. */
    private static boolean isDedicatedFlowCommand(String entry) {
        String normalized = entry.trim().toLowerCase(java.util.Locale.ROOT);
        if (normalized.startsWith("/")) normalized = normalized.substring(1);
        return normalized.equals("op") || normalized.equals("deop")
                || normalized.equals("stop") || normalized.equals("restart")
                || normalized.equals("minecraft:op") || normalized.equals("minecraft:deop")
                || normalized.equals("minecraft:stop") || normalized.equals("minecraft:restart")
                || normalized.equals("bukkit:op") || normalized.equals("bukkit:deop")
                || normalized.equals("bukkit:stop") || normalized.equals("bukkit:restart");
    }

    /**
     * Old installations still carry the former 10-second defaults for both
     * reactor countdowns. They were never changed by the user, so they are
     * raised to the new 20-second default once; any other value is kept as-is.
     * Idempotent: a config already at 20 is untouched.
     *
     * @return number of upgraded values
     */
    /**
     * Refreshes an untouched {@code auth.admin.usage} line. The EN default never
     * listed {@code login}/{@code changepassword}, and before the force-login
     * request button neither language listed {@code forceloginrequest}, so
     * existing installs advertise a different subcommand set than the command
     * accepts. Repair cannot fix it: the key exists, only its default changed.
     */
    private static int upgradeAuthUsageLine(YamlConfiguration view) {
        int upgraded = 0;
        upgraded += upgradeAuthUsageValue(view, "messages.auth.admin.usage",
                Set.of("<red>❌ Usage: </red><white>/ui auth 2fa|logout|forcelogin|resetauth|chgpass|delsession</white>",
                        "<red>❌ Usage: </red><white>/ui auth 2fa|logout|forcelogin|forceloginrequest|resetauth|chgpass|delsession</white>",
                        "<red>❌ Usage: </red><white>/ui auth login|2fa|logout|changepassword|forcelogin|forceloginrequest|resetauth|chgpass|delsession</white>"),
                AUTH_USAGE_EN);
        upgraded += upgradeAuthUsageValue(view, "messages_ru.auth.admin.usage",
                Set.of("<red>❌ Использование: </red><white>/ui auth login|2fa|logout|changepassword|forcelogin|resetauth|chgpass|delsession</white>",
                        "<red>❌ Использование: </red><white>/ui auth login|2fa|logout|changepassword|forcelogin|forceloginrequest|resetauth|chgpass|delsession</white>"),
                AUTH_USAGE_RU);
        if (upgraded > 0) {
            ConsoleLogger.info("[Config/UI-Auth] auth.admin.usage: refreshed the subcommand list");
        }
        return upgraded;
    }

    /** Current EN usage line — must match {@code UI-Auth.toml} verbatim. */
    private static final String AUTH_USAGE_EN =
            "<red>❌ Usage: </red><white>/ui auth login|whitelist|2fa|logout|changepassword|forcelogin|forceloginrequest|resetauth|delsession</white>";
    /** Current RU usage line — must match {@code UI-Auth.toml} verbatim. */
    private static final String AUTH_USAGE_RU =
            "<red>❌ Использование: </red><white>/ui auth login|whitelist|2fa|logout|changepassword|forcelogin|forceloginrequest|resetauth|delsession</white>";

    /**
     * Normalizes the auth password-length config to one source of truth:
     * <ul>
     *   <li>raises an untouched {@code max_length = 32} (the pre-1.30.3 default)
     *       to the current 64 default;</li>
     *   <li>drops the deprecated flat aliases {@code auth.min_password_length}
     *       and {@code auth.max_password_length} — {@code [auth.password]} is
     *       the only place the policy is read from now.</li>
     * </ul>
     * Without this, an existing install keeps {@code max_length = 32} forever
     * (repair only fills missing keys) and the auth dialog silently stops
     * accepting input at 32 characters, because the value is forwarded to the
     * vanilla {@code TextInput.max_length}.
     */
    private static int upgradeAuthPasswordLength(YamlConfiguration view) {
        int upgraded = raiseUntouchedPasswordLength(view, "auth.password.max_length");
        upgraded += dropLegacyAuthPasswordKey(view, "auth.min_password_length");
        upgraded += dropLegacyAuthPasswordKey(view, "auth.max_password_length");
        return upgraded;
    }

    private static int raiseUntouchedPasswordLength(YamlConfiguration view, String path) {
        if (!view.isSet(path) || view.getInt(path, -1) != 32) return 0;
        view.set(path, 64);
        ConsoleLogger.info("[Config/UI-Auth] password max length: raised the untouched 32 default to 64");
        return 1;
    }

    private static int dropLegacyAuthPasswordKey(YamlConfiguration view, String path) {
        if (!view.isSet(path)) return 0;
        view.set(path, null);
        ConsoleLogger.info("[Config/UI-Auth] removed deprecated " + path
                + " (use auth.password.min_length/max_length)");
        return 1;
    }

    private static int upgradeAuthUsageValue(YamlConfiguration view, String path,
                                             Set<String> oldValues, String newValue) {
        if (!view.isSet(path)) return 0;
        String stored = view.getString(path);
        if (stored == null || !oldValues.contains(stored.trim())) return 0;
        if (stored.trim().equals(newValue)) return 0;
        view.set(path, newValue);
        return 1;
    }

    private static int upgradeMeltdownCountdowns(YamlConfiguration view) {
        int upgraded = 0;
        if (view.isSet("compact_energy_reactor.meltdown_seconds")
                && view.getInt("compact_energy_reactor.meltdown_seconds", 0) == 10) {
            view.set("compact_energy_reactor.meltdown_seconds", 20);
            upgraded++;
        }
        if (view.isSet("reactor.shield_failure_countdown")
                && view.getInt("reactor.shield_failure_countdown", 0) == 10) {
            view.set("reactor.shield_failure_countdown", 20);
            upgraded++;
        }
        if (upgraded > 0) {
            ConsoleLogger.info("[Config/UI-MBS] Upgraded the reactor countdown default(s) from 10s to 20s");
        }
        return upgraded;
    }

    /**
     * Migrates the legacy flat {@code features.attributes.*} keys (one global
     * interval, three fixed attributes) into the numbered
     * {@code features.attributes.units.<n>} units used by the scheduled-grant
     * manager: the old {@code attack_damage} / {@code sneak_speed} /
     * {@code attack_speed} values become units 5-7 (their stock numbering in the
     * bundled template) and inherit the old global {@code interval_ticks}.
     * <p>
     * Only fires once per installation — the legacy keys are removed after the
     * conversion, so a later {@code /ui reload} is a no-op. Idempotent: a config
     * without legacy keys is untouched.
     *
     * @return number of upgraded units / removed keys
     */
    private static int upgradeAttributeUnits(YamlConfiguration view) {
        final String base = "features.attributes";

        int upgraded = upgradeLegacyAttributeKeys(view, base) + pruneForeignUnitParams(view, base);
        return upgraded;
    }

    /**
     * Legacy flat keys ({@code features.attributes.attack_damage|sneak_speed|attack_speed})
     * → {@code units.5-7}. Those keys were base-value overrides applied on a timer;
     * they are migrated as scheduled MODIFIERS with a {@code target}, so the
     * effective value stays exactly the old one (the manager derives the modifier
     * amount from the live base value) while nothing overwrites the base value.
     */
    private static int upgradeLegacyAttributeKeys(YamlConfiguration view, String base) {
        // legacy key -> [unit number, attribute key]
        final String[][] legacy = {
                {"attack_damage", "5", "minecraft:attack_damage"},
                {"sneak_speed", "6", "minecraft:sneaking_speed"},
                {"attack_speed", "7", "minecraft:attack_speed"}
        };

        int upgraded = 0;
        boolean hasLegacyKeys = false;
        for (String[] row : legacy) {
            if (!view.isSet(base + "." + row[0])) continue;
            hasLegacyKeys = true;

            // A customized old interval applied to all three attributes — carry it over.
            int interval = Math.max(1, view.getInt(base + ".interval_ticks", 200));

            String unit = base + ".units." + row[1];
            view.set(unit + ".type", "modifier");
            view.set(unit + ".attribute", row[2]);
            view.set(unit + ".target", view.getDouble(base + "." + row[0]));
            view.set(unit + ".operation", "add_number");
            view.set(unit + ".slot", "any");
            view.set(unit + ".schedule", true);
            view.set(unit + ".interval_ticks", interval);
            if (!view.isSet(unit + ".targets")) view.set(unit + ".targets", List.of("all"));

            view.set(unit + ".value", null);     // base-only key, no longer used
            view.set(base + "." + row[0], null);  // legacy key is gone
            upgraded++;
            ConsoleLogger.info("[Config/UI-Player] Upgraded " + base + "." + row[0]
                    + " → " + unit + " (target-valued modifier unit)");
        }

        if (hasLegacyKeys) {
            view.set(base + ".interval_ticks", null); // interval now lives per unit
        }
        return upgraded;
    }

    /**
     * Removes the parameters that do not belong to a unit's EXPLICIT type:
     * {@code base} units own {@code value} only, {@code modifier} units own
     * {@code target}/{@code amount} (a target-valued unit drops a stale
     * {@code amount}). Configs written before the {@code type} field otherwise
     * keep such keys in the file forever and confuse readers.
     */
    private static int pruneForeignUnitParams(YamlConfiguration view, String base) {
        org.bukkit.configuration.ConfigurationSection units =
                view.getConfigurationSection(base + ".units");
        if (units == null) return 0;

        int pruned = 0;
        for (String id : units.getKeys(false)) {
            String unit = base + ".units." + id;
            String type = view.getString(unit + ".type");
            if (type == null) continue;

            if ("base".equalsIgnoreCase(type)) {
                pruned += dropKey(view, unit + ".amount");
                pruned += dropKey(view, unit + ".target");
            } else {
                pruned += dropKey(view, unit + ".value");
                if (view.isSet(unit + ".target")) {
                    pruned += dropKey(view, unit + ".amount");
                }
            }
        }
        return pruned;
    }

    /** Removes one stale key. @return 1 when it existed, 0 otherwise. */
    private static int dropKey(YamlConfiguration view, String path) {
        if (!view.isSet(path)) return 0;
        view.set(path, null);
        ConsoleLogger.info("[Config/UI-Player] Removed stale " + path
                + " (does not belong to the unit type)");
        return 1;
    }

    /** Stock chat prefix colour (plain green) — the value migrated away from. */
    private static final String CHAT_PREFIX_GREEN = "<green>";

    /** Brand hex colour of the chat prefix — harder to imitate in a forged line. */
    private static final String CHAT_PREFIX_HEX = "<#32c800>";

    /** First glyph of the stock small-caps prefix word ({@code ᴄ} of ᴄʜᴀᴛ / ᴄᴜᴄᴇ). */
    private static final char CHAT_PREFIX_GLYPH = '\u1D04';

    /** Chat format keys whose stock prefix colour is migrated to the hex brand colour. */
    private static final String[] CHAT_FORMAT_KEYS = {
            "chat.format",
            "chat.channels.local.format",
            "chat.channels.global.format",
            "chat.channels.world.format",
            "chat.channels.private.format",
            "chat.channels.admin.format",
            "chat.channels.check.format"
    };

    /**
     * Recolours the stock chat prefix word (small-caps "chat") from plain green to the
     * brand hex colour {@code #32c800}, which is harder to imitate in a forged chat line:
     * a player who fakes the word in plain green now produces a visibly different colour.
     * <p>
     * Only formats that still START with the stock {@code <green>ᴄ} prefix are touched,
     * so a manually recoloured or fully customised format is left alone. Idempotent:
     * a format already using the hex colour no longer starts with {@code <green>ᴄ}.
     *
     * @return number of upgraded values
     */
    private static int upgradeChatFormatColors(YamlConfiguration view) {
        int upgraded = 0;
        String stockPrefix = CHAT_PREFIX_GREEN + CHAT_PREFIX_GLYPH;
        for (String key : CHAT_FORMAT_KEYS) {
            String value = view.getString(key, null);
            if (value == null || !value.startsWith(stockPrefix)) continue;
            view.set(key, CHAT_PREFIX_HEX + value.substring(CHAT_PREFIX_GREEN.length()));
            ConsoleLogger.info("[Config/UI-Chat] Upgraded " + key
                    + ": stock chat prefix " + CHAT_PREFIX_GREEN + " → " + CHAT_PREFIX_HEX);
            upgraded++;
        }
        return upgraded;
    }

    /**
     * Routes one crash-salvage report line to the matching console level instead of
     * painting every line yellow: a healthy file (✔) is a success, a commented broken
     * line (⚠) is a warning, a failed salvage (✗) is an error and the remaining lines
     * (e.g. «file does not exist on first run») are plain info.
     */
    private static void logSalvage(String addon, String message) {
        String line = "[ConfigSalvage/" + addon + "] " + message;
        if (message.startsWith("✔")) {
            ConsoleLogger.success(line);
        } else if (message.startsWith("✗")) {
            ConsoleLogger.error(line);
        } else if (message.startsWith("⚠")) {
            ConsoleLogger.warn(line);
        } else {
            ConsoleLogger.info(line);
        }
    }

    /** Writes the in-memory view back to {@code configs/<addon>.toml}, preserving comments. */
    private static void writeAddonToml(String addon, File toml, FileConfiguration view) {
        try {
            Map<String, Object> root = TomlConfigManager.sectionToMap(view);
            // internal markers must not leak into the file
            root.remove(DIRTY_KEY);
            CommentedTomlTemplate onDisk = CommentedTomlTemplate.parse(toml);
            Main plugin = Main.getInstance();
            CommentedTomlTemplate bundled = plugin == null ? null
                    : CommentedTomlTemplate.loadResource(plugin, "config/" + addon + ".toml");
            CommentedTomlTemplate.write(toml, root, onDisk, bundled);
        } catch (Exception e) {
            ConsoleLogger.warn("[Config/" + addon + "] Failed to save " + toml.getName()
                    + ": " + e.getMessage());
        }
    }

    /** Creates the initial {@code configs/<addon>.toml} as a verbatim copy of the bundled template. */
    private static void generateFromBundle(String addon, File toml) {
        Main plugin = Main.getInstance();
        if (plugin != null) {
            CommentedTomlTemplate tmpl = CommentedTomlTemplate.loadResource(plugin, "config/" + addon + ".toml");
            if (tmpl != null && tmpl.writeTo(toml)) {
                ConsoleLogger.info("[Config] Generated " + UltimateDirs.CONFIGS + "/" + toml.getName()
                        + " (from the commented template)");
                return;
            }
        }
        ConsoleLogger.warn("[Config] No bundled TOML template for " + addon + " — generating an empty file");
        try {
            toml.getParentFile().mkdirs();
            new com.moandjiezana.toml.TomlWriter().write(new LinkedHashMap<>(), toml);
        } catch (Exception ignored) {
        }
    }

    private static void backupFile(File file) {
        try {
            File backup = nextBrokenBackupFile(file.getName());
            java.nio.file.Files.move(file.toPath(), backup.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            ConsoleLogger.warn("[Config] Backed up " + file.getName() + " as " + backup.getName());
        } catch (Exception e) {
            ConsoleLogger.warn("[Config] Failed to back up " + file.getName() + ": " + e.getMessage());
        }
    }

    // ========================================================================
    // BACKUPS + MANUAL REGENERATION (/ui config regen)
    // ========================================================================

    /**
     * Builds the next numbered broken-backup file for the given config file
     * name: {@code UI-<Addon>-broken-<N>.toml} where N is the smallest free
     * number (1, 2, 3, ...). The backup lives next to the config, inside
     * {@code configs/}.
     */
    static File nextBrokenBackupFile(String configFileName) {
        String base = configFileName.endsWith(".toml")
                ? configFileName.substring(0, configFileName.length() - ".toml".length())
                : configFileName;
        for (int n = 1; n < 10_000; n++) {
            File candidate = new File(UltimateDirs.configsDir(), base + "-broken-" + n + ".toml");
            if (!candidate.exists()) return candidate;
        }
        // Practically unreachable — fall back to overwrite of the last slot.
        return new File(UltimateDirs.configsDir(), base + "-broken-9999.toml");
    }

    /** {@code UI-<Addon>-broken-<N>} name the NEXT backup of this addon would get (for UI hints). */
    public static String brokenBackupName(String addon) {
        return nextBrokenBackupFile(addon + ".toml").getName();
    }

    /** @return the live config file of the addon inside {@code configs/}. */
    public static File configFileOf(String addon) {
        return UltimateDirs.addonConfigToml(addon);
    }

    /**
     * Resolves a config file name ({@code UI-<Addon>.toml}) to its addon.
     *
     * @return the addon name, or {@code null} when the file does not belong to
     *         any known addon
     */
    public static String addonForConfigFileName(String fileName) {
        if (fileName == null || !fileName.toLowerCase(Locale.ROOT).endsWith(".toml")) return null;
        String base = fileName.substring(0, fileName.length() - ".toml".length());
        for (String addon : AddonCatalog.catalog()) {
            if (addon.equalsIgnoreCase(base)) return addon;
        }
        return null;
    }

    /** All addons that can be regenerated via {@code /ui config regen} (any catalog addon). */
    public static List<String> regenerableAddons() {
        return AddonCatalog.catalog();
    }

    /**
     * Manually backs up the addon's live config as a numbered broken backup
     * and regenerates the file from the bundled template (like the automatic
     * recovery does). The in-memory view is reloaded afterwards.
     *
     * @return the backup file name (inside {@code configs/})
     * @throws java.io.IOException when the backup or regeneration fails
     */
    public static String backupAndRegenerate(String addon) throws java.io.IOException {
        File toml = UltimateDirs.addonConfigToml(addon);
        if (!toml.exists()) {
            throw new java.io.IOException(addon + ".toml does not exist — nothing to regenerate");
        }
        File backup = nextBrokenBackupFile(toml.getName());
        try {
            java.nio.file.Files.copy(toml.toPath(), backup.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            ConsoleLogger.warn("[Config] Backed up " + toml.getName() + " as " + backup.getName());
        } catch (java.io.IOException e) {
            throw new java.io.IOException("backup failed: " + e.getMessage(), e);
        }
        // Regenerate: verbatim template copy + fresh in-memory load.
        generateFromBundle(addon, toml);
        loaded.put(addon, loadAddonToml(addon, toml));
        return backup.getName();
    }

    /** Recursively flattens a TOML map into the Bukkit view (dotted paths). */
    private static void flattenInto(Map<String, Object> map, String prefix, YamlConfiguration target) {
        for (Map.Entry<String, Object> e : map.entrySet()) {
            // toml4j keeps the quotes of a quoted table-header segment (units."1"),
            // so normalize them away and use the plain path everywhere.
            String segment = CommentedTomlTemplate.stripQuotes(e.getKey());
            String path = prefix.isEmpty() ? segment : prefix + "." + segment;
            Object value = e.getValue();
            if (value instanceof Map<?, ?> nested) {
                @SuppressWarnings("unchecked")
                Map<String, Object> nestedMap = (Map<String, Object>) nested;
                flattenInto(nestedMap, path, target);
            } else {
                target.set(path, value);
            }
        }
    }
}
