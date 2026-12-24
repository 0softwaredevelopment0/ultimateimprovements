package com.ultimateimprovements.datapack;

import com.moandjiezana.toml.Toml;
import com.mojang.serialization.Codec;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ServerAdvancementManager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.CraftServer;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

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
        inject(plugin);
    }

    /**
     * Re-applies the code resources after the server reloads its data-pack
     * resources (for example via {@code /reload}). Reloadable registries
     * (loot tables, advancements) and the structure template manager are
     * rebuilt from the resource manager on reload, which drops the injected
     * entries, so the NMS injection must run again against the fresh layers.
     */
    static synchronized void reapply(JavaPlugin plugin) {
        applied = true;
        if (!DatapackModules.isMasterEnabled()) return;
        inject(plugin);
    }

    private static void inject(JavaPlugin plugin) {
        if (!DatapackModules.isMasterEnabled()) {
            plugin.getLogger().info("[NMS] datapack.enabled=false — no worldgen/loot/advancement content injected.");
            return;
        }

        MinecraftServer server = ((CraftServer) Bukkit.getServer()).getServer();
        // The reloadable registries (loot tables, advancements) live in a
        // separate layer from server.registryAccess(); use the full provider so
        // both layers resolve through the same lookup/codec context.
        HolderLookup.Provider lookup = server.reloadableRegistries().lookup();
        List<String> files = CodeResources.listAll();
        plugin.getLogger().info("[NMS] Injecting " + files.size() + " code resources into server registries...");

        injectTemplates(server, lookup, files, plugin);
        injectLootAndWorldgen(lookup, files, plugin);
        injectAdvancements(plugin, server, lookup, files);
    }

    // =========================
    // TEMPLATES
    // =========================

    private static void injectTemplates(MinecraftServer server, HolderLookup.Provider lookup,
                                        List<String> files, JavaPlugin plugin) {
        if (!DatapackModules.isEnabled(DatapackParts.STRUCTURES)) return;
        StructureTemplateManager manager = server.getStructureTemplateManager();
        HolderLookup.RegistryLookup<Block> blocks = lookup.lookupOrThrow(Registries.BLOCK);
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

    // =========================
    // LOOT / WORLDGEN / DIMENSION
    // =========================

    private static void injectLootAndWorldgen(HolderLookup.Provider lookup,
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
                // Resource codecs resolve cross-registry references against the live registry lookup,
                // which is already updated with earlier entries (sorted by dependency order).
                Object value = decode(lookup, res.registryKey(), json, res.sourcePath());
                boolean wasReplace = put(lookup, res.registryKey(), res.id(), value);
                if (wasReplace) replaced++; else injected++;
            } catch (Throwable t) {
                failed++;
                plugin.getLogger().warning("[NMS] Failed to inject " + res.id() + " (" + res.sourcePath()
                        + "): " + t.getMessage());
            }
        }
        plugin.getLogger().info("[NMS] Registered " + injected + " entries, replaced " + replaced
                + " entries, failed " + failed + ".");

        WorldgenOverrides.apply(lookup, plugin);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    static Object decode(HolderLookup.Provider lookup, ResourceKey<? extends Registry<?>> key, String json, String source) {
        Codec<Object> codec = (Codec<Object>) (Codec<?>) NmsCodecs.codecFor((ResourceKey) key);
        if (codec == null) throw new IllegalStateException("No codec for " + key.identifier());
        var element = com.google.gson.JsonParser.parseString(json);
        var ops = net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE, lookup);
        var result = codec.parse(ops, element);
        if (result.error().isPresent()) {
            throw new IllegalStateException(result.error().get().message());
        }
        return result.getOrThrow();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static boolean put(HolderLookup.Provider lookup, ResourceKey<? extends Registry<?>> key, Identifier id, Object value) {
        Registry<?> registry = unwrapRegistry(lookup.lookupOrThrow((ResourceKey) key), key);
        ResourceKey resourceKey = ResourceKey.create((ResourceKey) key, id);
        return NmsRegistryInjector.put((Registry) registry, resourceKey, value);
    }

    /**
     * Resolves the live {@link MappedRegistry} behind a lookup.
     * <p>
     * {@code reloadableRegistries().lookup()} wraps registries that have pending
     * data-pack tags (biomes, structures, ...) in a {@link HolderLookup.RegistryLookup.Delegate}
     * that overlays the not-yet-applied tags on top of the registry. Injecting into
     * that wrapper fails the mutable-registry check, so structure and biome
     * entries were silently never registered. Peel the delegates down to the
     * underlying registry.
     */
    static Registry<?> unwrapRegistry(HolderLookup.RegistryLookup<?> registryLookup,
                                      ResourceKey<? extends Registry<?>> key) {
        HolderLookup.RegistryLookup<?> current = registryLookup;
        while (current instanceof HolderLookup.RegistryLookup.Delegate<?> delegate) {
            current = delegate.parent();
        }
        if (current instanceof Registry<?> registry) {
            return registry;
        }
        throw new IllegalStateException("Registry lookup for " + key.identifier() + " is not a mutable registry: "
                + current.getClass().getName());
    }

    // =========================
    // ADVANCEMENTS
    // =========================

    private static void injectAdvancements(JavaPlugin plugin, MinecraftServer server,
                                           HolderLookup.Provider lookup, List<String> files) {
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
                Object value = decode(lookup, Registries.ADVANCEMENT, json, path);
                put(lookup, Registries.ADVANCEMENT, id, value);
                count++;
            } catch (Throwable t) {
                failed++;
                plugin.getLogger().warning("[NMS] Failed to inject advancement " + id + ": " + t.getMessage());
            }
        }
        plugin.getLogger().info("[NMS] Injected " + count + " advancement(s)"
                + (failed > 0 ? ", " + failed + " failed" : "") + ".");

        try {
            ServerAdvancementManager rebuilt = new ServerAdvancementManager(lookup);
            Object resources = field(server.getClass(), "resources").get(server);
            // ReloadableResources is a package-private record; its public
            // accessor still needs setAccessible(true) to be invoked from here.
            Object managers = method(resources.getClass(), "managers").invoke(resources);
            ServerAdvancementManager current =
                    (ServerAdvancementManager) field(managers.getClass(), "advancements").get(managers);
            // Update the live manager in place: the server and player list may
            // already hold this instance, so replacing the field alone would
            // leave stale references. Keep the same manager/tree objects and
            // swap the advancement map, rebuild the tree from it.
            current.advancements = rebuilt.advancements;
            var tree = current.tree();
            tree.clear();
            tree.addAll(current.advancements.values());
            tree.repositionNodes();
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

    private static Method method(Class<?> owner, String name) throws NoSuchMethodException {
        Class<?> current = owner;
        while (current != null) {
            try {
                Method m = current.getDeclaredMethod(name);
                m.setAccessible(true);
                return m;
            } catch (NoSuchMethodException ignored) {
                current = current.getSuperclass();
            }
        }
        throw new NoSuchMethodException(owner.getName() + "." + name);
    }
}
