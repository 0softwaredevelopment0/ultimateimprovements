package com.ultimateimprovements.datapack;

import com.google.common.base.Suppliers;
import com.moandjiezana.toml.Toml;
import com.mojang.serialization.Codec;
import net.minecraft.advancements.Advancement;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ServerAdvancementManager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.FeatureSorter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.CraftServer;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Injects the data-driven content that used to be shipped as a datapack into
 * Paper's already-loaded registries at plugin enable (no Mixin, no datapack).
 */
final class NmsContentBootstrap {

    private NmsContentBootstrap() {
    }

    private static final String RESOURCE_PREFIX = "nms/";

    private static boolean applied;

    private record RegistryResource(
            ResourceKey<? extends Registry<?>> registryKey,
            Identifier id,
            String sourcePath,
            String relPath,
            int order) {
    }

    private static final Map<String, ResourceKey<? extends Registry<?>>> PREFIXES = new LinkedHashMap<>();
    private static final Map<String, Integer> ORDER = new LinkedHashMap<>();

    static {
        prefix("advancement/", Registries.ADVANCEMENT, 10);
        prefix("loot_table/", Registries.LOOT_TABLE, 20);
        prefix("worldgen/density_function/", Registries.DENSITY_FUNCTION, 30);
        prefix("worldgen/feature/", Registries.FEATURE, 40);
        prefix("worldgen/placed_feature/", Registries.PLACED_FEATURE, 50);
        prefix("worldgen/noise_settings/", Registries.NOISE_SETTINGS, 60);
        prefix("worldgen/template_pool/", Registries.TEMPLATE_POOL, 70);
        prefix("worldgen/structure/", Registries.STRUCTURE, 80);
        prefix("worldgen/structure_set/", Registries.STRUCTURE_SET, 90);
        prefix("worldgen/biome/", Registries.BIOME, 95);
        prefix("dimension_type/", Registries.DIMENSION_TYPE, 100);
    }

    private static void prefix(String prefix, ResourceKey<? extends Registry<?>> key, int order) {
        PREFIXES.put(prefix, key);
        ORDER.put(prefix, order);
    }

    static synchronized void apply(JavaPlugin plugin) {
        if (applied) return;
        applied = true;

        if (!DatapackModules.isMasterEnabled()) {
            plugin.getLogger().info("[NMS] datapack.enabled=false — no worldgen/loot/advancement content injected.");
            return;
        }

        MinecraftServer server = ((CraftServer) Bukkit.getServer()).getServer();
        RegistryAccess access = server.registryAccess();
        List<String> files = CodeResources.listAll();
        plugin.getLogger().info("[NMS] Injecting " + files.size() + " code resources into server registries...");

        injectTemplates(server, access, files, plugin);
        injectStructuresState(server, access, files, plugin);
        injectLootAndWorldgen(server, access, files, plugin);
        injectAdvancements(plugin, server, access, files);
    }

    // =========================
    // TEMPLATES
    // =========================

    private static void injectTemplates(MinecraftServer server, RegistryAccess access,
                                        List<String> files, JavaPlugin plugin) {
        if (!DatapackModules.isEnabled(DatapackParts.STRUCTURES)) return;
        StructureTemplateManager manager = server.getStructureTemplateManager();
        HolderLookup.RegistryLookup<Block> blocks = access.lookupOrThrow(Registries.BLOCK);
        int count = 0;
        for (String path : files) {
            if (!path.startsWith(RESOURCE_PREFIX + "data/ui/structure/") || !path.endsWith(".nbt")) continue;
            String name = path.substring(path.lastIndexOf('/') + 1, path.length() - 4);
            Identifier id = Identifier.fromNamespaceAndPath("ui", name);
            try {
                byte[] bytes = CodeResources.readBytes(path);
                if (bytes == null) continue;
                CompoundTag tag = NbtIo.readCompressed(new ByteArrayInputStream(bytes), NbtAccounter.unlimitedHeap());
                StructureTemplate template = new StructureTemplate();
                template.load(blocks, tag);
                manager.structureRepository.put(id, Optional.of(template));
                count++;
            } catch (Throwable t) {
                plugin.getLogger().warning("[NMS] Could not load structure template ui:" + name + ": " + t);
            }
        }
        plugin.getLogger().info("[NMS] Loaded " + count + " structure template(s) into the template manager.");
    }

    // =========================
    // STRUCTURE STATE
    // =========================

    private static final Set<ResourceKey<StructureSet>> injectedStructureSets = new LinkedHashSet<>();

    private static void injectStructuresState(MinecraftServer server, RegistryAccess access,
                                              List<String> files, JavaPlugin plugin) {
        // Collect keys before injectLootAndWorldgen registers them; fill later.
        for (String path : files) {
            if (!path.startsWith(RESOURCE_PREFIX + "data/")) continue;
            String rel = path.substring(RESOURCE_PREFIX.length());
            String afterNs = rel.substring("data/".length());
            int slash = afterNs.indexOf('/');
            if (slash < 0) continue;
            String ns = afterNs.substring(0, slash);
            String rest = afterNs.substring(slash + 1);
            if (rest.startsWith("worldgen/structure_set/") && rest.endsWith(".json")) {
                String sub = rest.substring("worldgen/structure_set/".length(), rest.length() - 5);
                if (DatapackModules.isPathEnabled(rel)) {
                    injectedStructureSets.add(ResourceKey.create(Registries.STRUCTURE_SET,
                            Identifier.fromNamespaceAndPath(ns, sub)));
                }
            }
        }
    }

    private static void refreshLevelStructures(MinecraftServer server, RegistryAccess access, JavaPlugin plugin) {
        Registry<StructureSet> registry = access.lookupOrThrow(Registries.STRUCTURE_SET);
        for (var level : server.getAllLevels()) {
            try {
                var state = level.getChunkSource().getGeneratorState();
                Field listField = field(state.getClass(), "possibleStructureSets");
                @SuppressWarnings("unchecked")
                List<Holder<StructureSet>> oldList = (List<Holder<StructureSet>>) listField.get(state);
                List<Holder<StructureSet>> list = new ArrayList<>(oldList);
                Set<String> names = new LinkedHashSet<>();
                for (Holder<StructureSet> holder : list) {
                    holder.unwrapKey().ifPresent(k -> names.add(k.identifier().toString()));
                }
                boolean changed = false;
                for (ResourceKey<StructureSet> key : injectedStructureSets) {
                    if (names.contains(key.identifier().toString())) continue;
                    Optional<Holder.Reference<StructureSet>> holder = registry.get(key);
                    if (holder.isPresent()) {
                        list.add(holder.get());
                        changed = true;
                    }
                }
                ChunkGenerator generator = level.getChunkSource().getGenerator();
                resetGeneratorCaches(generator);
                if (changed) set(listField, state, List.copyOf(list));
                @SuppressWarnings("unchecked")
                Map<Object, Object> placements = (Map<Object, Object>) field(state.getClass(), "placementsForStructure").get(state);
                placements.clear();
                set(field(state.getClass(), "hasGeneratedPositions"), state, false);

                if (changed) {
                    plugin.getLogger().info("[NMS] Added " + (list.size() - oldList.size())
                            + " structure set(s) to world '" + level.getWorld().getName() + "'.");
                }
            } catch (Throwable t) {
                plugin.getLogger().warning("[NMS] Could not update structure state for world '"
                        + level.getWorld().getName() + "': " + t);
            }
        }
    }

    private static void resetGeneratorCaches(ChunkGenerator generator) throws Exception {
        Field featuresField = field(ChunkGenerator.class, "featuresPerStep");
        Supplier<List<FeatureSorter.StepFeatureData>> fresh = Suppliers.memoize(() -> FeatureSorter.buildFeaturesPerStep(
                List.copyOf(generator.getBiomeSource().possibleBiomes()),
                holder -> generator.generationSettingsGetter.apply(holder).features(),
                true));
        set(featuresField, generator, fresh);

        if (generator instanceof NoiseBasedChunkGenerator noise) {
            Method createFluid = NoiseBasedChunkGenerator.class.getDeclaredMethod(
                    "createFluidPicker", NoiseGeneratorSettings.class);
            createFluid.setAccessible(true);
            Field fluidField = field(NoiseBasedChunkGenerator.class, "globalFluidPicker");
            set(fluidField, noise, Suppliers.memoize(() -> {
                try {
                    return createFluid.invoke(null, noise.generatorSettings().value());
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }));
        }
    }

    // =========================
    // LOOT / WORLDGEN / DIMENSION
    // =========================

    private static void injectLootAndWorldgen(MinecraftServer server, RegistryAccess access,
                                              List<String> files, JavaPlugin plugin) {
        List<RegistryResource> resources = new ArrayList<>();
        for (String path : files) {
            if (!path.startsWith(RESOURCE_PREFIX + "data/") || !path.endsWith(".json")) continue;
            String rel = path.substring(RESOURCE_PREFIX.length());
            if (!DatapackModules.isPathEnabled(rel)) continue;
            String afterNs = rel.substring("data/".length());
            int slash = afterNs.indexOf('/');
            if (slash < 0) continue;
            String ns = afterNs.substring(0, slash);
            String rest = afterNs.substring(slash + 1);
            for (var entry : PREFIXES.entrySet()) {
                if (!rest.startsWith(entry.getKey())) continue;
                String sub = rest.substring(entry.getKey().length(), rest.length() - 5);
                resources.add(new RegistryResource(entry.getValue(),
                        Identifier.fromNamespaceAndPath(ns, sub), path, rel, ORDER.get(entry.getKey())));
                break;
            }
        }
        resources.sort(Comparator.comparingInt(RegistryResource::order)
                .thenComparing(r -> r.id().toString()));

        int injected = 0;
        int replaced = 0;
        int failed = 0;
        for (RegistryResource res : resources) {
            if (res.registryKey() == Registries.ADVANCEMENT) continue; // handled separately after filter
            try {
                String json = CodeResources.readString(res.sourcePath());
                if (json == null) continue;
                // Resource codecs resolve cross-registry references against the live registry access,
                // which is already updated with earlier entries (sorted by dependency order).
                Object value = decode(access, res.registryKey(), json, res.sourcePath());
                boolean wasReplace = put(access, res.registryKey(), res.id(), value);
                if (wasReplace) replaced++; else injected++;
            } catch (Throwable t) {
                failed++;
                plugin.getLogger().warning("[NMS] Failed to inject " + res.id() + " (" + res.sourcePath()
                        + "): " + t.getMessage());
            }
        }
        plugin.getLogger().info("[NMS] Registered " + injected + " entries, replaced " + replaced
                + " entries, failed " + failed + ".");

        // Structure sets and features were just replaced/registered; refresh world states.
        refreshLevelStructures(server, access, plugin);
        refreshDimensionLevels(server, access, plugin);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object decode(RegistryAccess access, ResourceKey<? extends Registry<?>> key, String json, String source) {
        Codec<Object> codec = (Codec<Object>) (Codec<?>) NmsCodecs.codecFor((ResourceKey) key);
        if (codec == null) throw new IllegalStateException("No codec for " + key.identifier());
        var element = com.google.gson.JsonParser.parseString(json);
        var ops = net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE, access);
        var result = codec.parse(ops, element);
        if (result.error().isPresent()) {
            throw new IllegalStateException(result.error().get().message());
        }
        return result.getOrThrow();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static boolean put(RegistryAccess access, ResourceKey<? extends Registry<?>> key, Identifier id, Object value) {
        Registry registry = access.lookupOrThrow((ResourceKey) key);
        ResourceKey resourceKey = ResourceKey.create((ResourceKey) key, id);
        return NmsRegistryInjector.put(registry, resourceKey, value);
    }

    private static void refreshDimensionLevels(MinecraftServer server, RegistryAccess access, JavaPlugin plugin) {
        for (var level : server.getAllLevels()) {
            try {
                DimensionType type = level.dimensionType();
                int minY = type.minY();
                int height = type.height();
                int maxY = minY + height - 1;
                int minSection = minY >> 4;
                int maxSection = maxY >> 4;
                setInt(level, Level.class, "minY", minY);
                setInt(level, Level.class, "height", height);
                setInt(level, Level.class, "maxY", maxY);
                setInt(level, Level.class, "minSectionY", minSection);
                setInt(level, Level.class, "maxSectionY", maxSection);
                setInt(level, Level.class, "sectionsCount", maxSection - minSection + 1);
            } catch (Throwable t) {
                plugin.getLogger().warning("[NMS] Could not apply dimension limits to world '"
                        + level.getWorld().getName() + "': " + t);
            }
        }
    }

    // =========================
    // ADVANCEMENTS
    // =========================

    private static void injectAdvancements(JavaPlugin plugin, MinecraftServer server, RegistryAccess access,
                                           List<String> files) {
        File shared = new File(new File("plugins"), "UltimateImprovements");
        boolean legacyOff = readLegacyAdvancementsOff(shared);
        AdvancementFilter filter = AdvancementFilter.load(shared,
                id -> CodeResources.readBytes(RESOURCE_PREFIX + "data/ui/advancement/datapack/" + id + ".json"),
                plugin.getLogger(), legacyOff);

        int count = 0;
        int failed = 0;
        for (String path : files) {
            if (!path.startsWith(RESOURCE_PREFIX + "data/ui/advancement/") || !path.endsWith(".json")) continue;
            String rel = path.substring(RESOURCE_PREFIX.length());
            if (!DatapackModules.isPathEnabled(rel)) continue;
            if (!filter.allows(rel)) continue;
            String name = path.substring(path.lastIndexOf('/') + 1, path.length() - 5);
            Identifier id = Identifier.fromNamespaceAndPath("ui", "datapack/" + name);
            try {
                byte[] raw = CodeResources.readBytes(path);
                if (raw == null) continue;
                byte[] rewritten = filter.rewrite(rel, raw);
                if (rewritten == null) continue;
                String json = new String(rewritten, java.nio.charset.StandardCharsets.UTF_8);
                json = applyAdvancementMessages(json);
                Object value = decode(access, Registries.ADVANCEMENT, json, path);
                put(access, Registries.ADVANCEMENT, id, value);
                count++;
            } catch (Throwable t) {
                failed++;
                plugin.getLogger().warning("[NMS] Failed to inject advancement " + id + ": " + t.getMessage());
            }
        }
        plugin.getLogger().info("[NMS] Injected " + count + " advancement(s)"
                + (failed > 0 ? ", " + failed + " failed" : "") + ".");

        try {
            ServerAdvancementManager manager = new ServerAdvancementManager(access);
            Object resources = field(server.getClass(), "resources").get(server);
            Object managers = resources.getClass().getMethod("managers").invoke(resources);
            set(field(managers.getClass(), "advancements"), managers, manager);
        } catch (Throwable t) {
            plugin.getLogger().warning("[NMS] Could not rebuild the advancement tree: " + t);
        }
    }

    /**
     * Replaces the config keys baked into the advancement JSON
     * (e.g. {@code datapack.advancement.kaboom.title}) with the selected
     * language's text from {@code configs/UI-Datapack.toml} — the same
     * substitution the removed pack builder used to do.
     */
    private static String applyAdvancementMessages(String json) {
        try {
            var main = com.ultimateimprovements.core.Main.getInstance();
            if (main == null) return json;
            var cfg = main.getConfig();
            String lang = DatapackModules.getLanguage();
            String section = "en".equals(lang) ? "messages" : "messages_" + lang;
            com.google.gson.JsonElement root = com.google.gson.JsonParser.parseString(json);
            replaceMessageStrings(root, cfg, section);
            return root.toString();
        } catch (Exception e) {
            return json;
        }
    }

    private static void replaceMessageStrings(com.google.gson.JsonElement element,
                                              org.bukkit.configuration.ConfigurationSection cfg, String section) {
        if (element.isJsonObject()) {
            for (var entry : element.getAsJsonObject().entrySet()) {
                if (entry.getValue().isJsonPrimitive() && entry.getValue().getAsJsonPrimitive().isString()) {
                    String key = entry.getValue().getAsString();
                    if (key.startsWith("datapack.")) {
                        String path = section + "." + key;
                        if (cfg.contains(path)) {
                            entry.setValue(new com.google.gson.JsonPrimitive(cfg.getString(path)));
                        }
                    }
                } else {
                    replaceMessageStrings(entry.getValue(), cfg, section);
                }
            }
        } else if (element.isJsonArray()) {
            var array = element.getAsJsonArray();
            for (int i = 0; i < array.size(); i++) {
                var child = array.get(i);
                if (child.isJsonPrimitive() && child.getAsJsonPrimitive().isString()) {
                    String key = child.getAsString();
                    if (key.startsWith("datapack.")) {
                        String path = section + "." + key;
                        if (cfg.contains(path)) array.set(i, new com.google.gson.JsonPrimitive(cfg.getString(path)));
                    }
                } else {
                    replaceMessageStrings(child, cfg, section);
                }
            }
        }
    }

    private static boolean readLegacyAdvancementsOff(File shared) {
        File file = new File(new File(shared, "configs"), "UI-Datapack.toml");
        if (!file.isFile()) return false;
        try {
            return Boolean.FALSE.equals(new Toml().read(file).getBoolean("datapack.modules.advancements", true));
        } catch (Exception e) {
            return false;
        }
    }

    // =========================
    // REFLECTION HELPERS
    // =========================

    private static Field field(Class<?> owner, String name) throws NoSuchFieldException {
        Class<?> current = owner;
        while (current != null) {
            try {
                Field f = current.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {
                current = current.getSuperclass();
            }
        }
        throw new NoSuchFieldException(owner.getName() + "." + name);
    }

    private static void setInt(Object target, Class<?> owner, String name, int value) throws Exception {
        Field f = field(owner, name);
        f.setInt(target, value);
    }

    private static void set(Field field, Object target, Object value) throws Exception {
        if (Modifier.isStatic(field.getModifiers())) return;
        field.set(target, value);
    }
}
