package com.ultimateimprovements.datapack;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.Codec;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.RegistryOps;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Applies the configured {@code datapack.worldgen_overrides} patches to the
 * worldgen registry entries that are already loaded from the current server
 * version.
 * <p>
 * Instead of shipping a full copy of a vanilla JSON file (which stops decoding
 * when Mojang changes the data-pack format), we encode the live registry value
 * with its own codec, change only the configured JSON paths, and decode the
 * result back. Entries from our own {@code ui:} namespace can be patched the
 * same way after they have been injected.
 */
final class WorldgenOverrides {

    private WorldgenOverrides() {
    }

    /**
     * Supported override categories. The key is the TOML list key under
     * {@code [datapack.worldgen_overrides]} and the prefix is the resource path
     * segment used for part gating and logging.
     */
    record TypeDef(String key, ResourceKey<? extends Registry<?>> registryKey, String pathPrefix) {
    }

    private static final Map<String, TypeDef> TYPES = new LinkedHashMap<>();

    static {
        type("noise_settings", Registries.NOISE_SETTINGS, "worldgen/noise_settings/");
        type("feature", Registries.FEATURE, "worldgen/feature/");
        type("placed_feature", Registries.PLACED_FEATURE, "worldgen/placed_feature/");
        type("structure_set", Registries.STRUCTURE_SET, "worldgen/structure_set/");
        type("structure", Registries.STRUCTURE, "worldgen/structure/");
        type("template_pool", Registries.TEMPLATE_POOL, "worldgen/template_pool/");
        type("biome", Registries.BIOME, "worldgen/biome/");
        type("density_function", Registries.DENSITY_FUNCTION, "worldgen/density_function/");
        type("dimension_type", Registries.DIMENSION_TYPE, "dimension_type/");
    }

    private static void type(String key, ResourceKey<? extends Registry<?>> registryKey, String pathPrefix) {
        TYPES.put(key, new TypeDef(key, registryKey, pathPrefix));
    }

    record Target(TypeDef type, Identifier id) {
    }

    record Patch(String rawPath, List<PathStep> path, JsonElement value, String rawValue) {
    }

    record PathStep(String key, int index, boolean insert) {
        PathStep(String key, int index) {
            this(key, index, false);
        }

        boolean isIndex() {
            return index >= 0;
        }
    }

    // =========================
    // ENTRY POINT
    // =========================

    static void apply(HolderLookup.Provider lookup, JavaPlugin plugin) {
        Map<Target, List<Patch>> patches = loadPatches(plugin);
        if (patches.isEmpty()) return;

        int appliedEntries = 0;
        int skipped = 0;
        for (Map.Entry<Target, List<Patch>> entry : patches.entrySet()) {
            Target target = entry.getKey();
            List<Patch> entryPatches = entry.getValue();
            String relPath = "data/" + target.id().getNamespace() + "/"
                    + target.type().pathPrefix() + target.id().getPath() + ".json";
            if (!DatapackModules.isPathEnabled(relPath)) {
                skipped++;
                continue;
            }
            try {
                applyEntry(lookup, target, entryPatches);
                appliedEntries++;
                if (plugin != null) {
                    plugin.getLogger().info("[NMS] Applied " + entryPatches.size() + " worldgen override(s) to "
                            + target.id() + " (" + target.type().key() + ").");
                }
            } catch (Throwable t) {
                if (plugin != null) {
                    plugin.getLogger().warning("[NMS] Could not apply worldgen overrides to "
                            + target.id() + " (" + target.type().key() + "): " + t.getMessage());
                }
            }
        }
        if (plugin != null) {
            plugin.getLogger().info("[NMS] Worldgen overrides: " + appliedEntries + " entr"
                    + (appliedEntries == 1 ? "y" : "ies") + " patched"
                    + (skipped > 0 ? ", " + skipped + " skipped by disabled part" : "") + ".");
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void applyEntry(HolderLookup.Provider lookup, Target target, List<Patch> patches) {
        ResourceKey registryKey = target.type().registryKey();
        Registry<?> registry = NmsContentBootstrap.unwrapRegistry(
                lookup.lookupOrThrow((ResourceKey) registryKey), registryKey);
        ResourceKey entryKey = ResourceKey.create(registryKey, target.id());
        Holder.Reference<?> holder = (Holder.Reference<?>) registry.get(entryKey).orElse(null);
        if (holder == null) {
            throw new IllegalStateException("entry is not loaded in the " + target.type().key() + " registry");
        }
        Codec<Object> codec = (Codec<Object>) (Codec<?>) NmsCodecs.codecFor((ResourceKey) registryKey);
        if (codec == null) {
            throw new IllegalStateException("no codec for registry " + target.type().key());
        }
        RegistryOps<JsonElement> ops = RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE, lookup);
        var encoded = codec.encodeStart(ops, holder.value());
        if (encoded.error().isPresent()) {
            throw new IllegalStateException("could not encode the current value: "
                    + encoded.error().get().message());
        }
        JsonElement json = encoded.getOrThrow();
        for (Patch patch : patches) {
            applyPatch(json, patch.path(), patch.value());
        }
        Object value = NmsContentBootstrap.decode(lookup, (ResourceKey) registryKey, json.toString(),
                "worldgen override " + target.id());
        NmsRegistryInjector.put((Registry) registry, entryKey, value);
    }

    // =========================
    // CONFIG PARSING
    // =========================

    private static Map<Target, List<Patch>> loadPatches(JavaPlugin plugin) {
        Map<Target, List<Patch>> out = new LinkedHashMap<>();
        FileConfiguration cfg = com.ultimateimprovements.core.Main.getInstance() == null
                ? null : com.ultimateimprovements.core.Main.getInstance().getConfig();
        if (cfg == null) return out;
        for (TypeDef type : TYPES.values()) {
            List<String> entries = cfg.getStringList("datapack.worldgen_overrides." + type.key());
            for (String entry : entries) {
                try {
                    ParsedEntry parsed = parseEntry(type, entry);
                    out.computeIfAbsent(parsed.target(), ignored -> new ArrayList<>()).add(parsed.patch());
                } catch (Exception e) {
                    if (plugin != null) {
                        plugin.getLogger().warning("[NMS] Invalid datapack.worldgen_overrides." + type.key()
                                + " entry \"" + entry + "\": " + e.getMessage());
                    }
                }
            }
        }
        return out;
    }

    record ParsedEntry(Target target, Patch patch) {
    }

    static ParsedEntry parseEntry(TypeDef type, String entry) {
        if (entry == null) throw new IllegalArgumentException("entry is null");
        String trimmed = entry.trim();
        if (trimmed.isEmpty()) throw new IllegalArgumentException("entry is empty");
        int eq = trimmed.indexOf('=');
        if (eq < 0) throw new IllegalArgumentException("missing '='");
        String lhs = trimmed.substring(0, eq).trim();
        String rhs = trimmed.substring(eq + 1);
        int sp = -1;
        for (int i = 0; i < lhs.length(); i++) {
            if (Character.isWhitespace(lhs.charAt(i))) {
                sp = i;
                break;
            }
        }
        if (sp <= 0) throw new IllegalArgumentException("expected \"<id> <path>=<value>\"");
        String rawId = lhs.substring(0, sp);
        String rawPath = lhs.substring(sp).trim();
        if (rawPath.isEmpty()) throw new IllegalArgumentException("missing path");
        Identifier id = parseId(rawId);
        List<PathStep> path = parsePath(rawPath);
        JsonElement value = parseValue(rhs);
        return new ParsedEntry(new Target(type, id),
                new Patch(rawPath, path, value, rhs.trim()));
    }

    static ParsedEntry parseEntry(String typeKey, String entry) {
        TypeDef type = TYPES.get(typeKey);
        if (type == null) throw new IllegalArgumentException("unknown worldgen override type " + typeKey);
        return parseEntry(type, entry);
    }

    private static Identifier parseId(String rawId) {
        String ns = "minecraft";
        String path = rawId;
        int colon = rawId.indexOf(':');
        if (colon >= 0) {
            ns = rawId.substring(0, colon);
            path = rawId.substring(colon + 1);
        }
        if (ns.isEmpty() || path.isEmpty()) throw new IllegalArgumentException("invalid id " + rawId);
        return Identifier.fromNamespaceAndPath(ns, path);
    }

    // =========================
    // VALUE / PATH PARSING
    // =========================

    static JsonElement parseValue(String raw) {
        String t = raw == null ? "" : raw.trim();
        if (t.equals("true") || t.equals("false")) {
            return new JsonPrimitive(Boolean.parseBoolean(t));
        }
        if (t.equals("null")) {
            return JsonNull.INSTANCE;
        }
        boolean looksLikeJson = t.startsWith("{") || t.startsWith("[") || t.startsWith("\"")
                || t.matches("-?\\d.*");
        if (looksLikeJson) {
            try {
                return JsonParser.parseString(t);
            } catch (Exception ignored) {
                // fall through to a plain string value
            }
        }
        return new JsonPrimitive(t);
    }

    static List<PathStep> parsePath(String raw) {
        List<PathStep> steps = new ArrayList<>();
        StringBuilder token = new StringBuilder();
        int i = 0;
        while (i < raw.length()) {
            char c = raw.charAt(i);
            if (c == '.') {
                if (token.length() == 0) throw new IllegalArgumentException("empty path segment in " + raw);
                steps.add(new PathStep(token.toString(), -1));
                token.setLength(0);
                i++;
            } else if (c == '[') {
                if (token.length() > 0) {
                    steps.add(new PathStep(token.toString(), -1));
                    token.setLength(0);
                }
                int end = raw.indexOf(']', i);
                if (end < 0) throw new IllegalArgumentException("unclosed '[' in " + raw);
                String idx = raw.substring(i + 1, end).trim();
                boolean insert = idx.startsWith("+");
                if (insert) idx = idx.substring(1).trim();
                int value;
                try {
                    value = Integer.parseInt(idx);
                } catch (NumberFormatException e) {
                    throw new IllegalArgumentException("invalid array index [" + idx + "] in " + raw);
                }
                if (value < 0) throw new IllegalArgumentException("negative array index in " + raw);
                steps.add(new PathStep(null, value, insert));
                i = end + 1;
                if (i < raw.length() && raw.charAt(i) == '.') i++;
            } else if (c == ']') {
                throw new IllegalArgumentException("unexpected ']' in " + raw);
            } else {
                token.append(c);
                i++;
            }
        }
        if (token.length() > 0) steps.add(new PathStep(token.toString(), -1));
        if (steps.isEmpty()) throw new IllegalArgumentException("empty path");
        return steps;
    }

    // =========================
    // JSON PATCHING
    // =========================

    static void applyPatch(JsonElement root, List<PathStep> path, JsonElement value) {
        if (path == null || path.isEmpty()) throw new IllegalArgumentException("empty path");
        JsonElement current = root;
        for (int i = 0; i < path.size() - 1; i++) {
            PathStep step = path.get(i);
            if (step.insert()) {
                throw new IllegalArgumentException("insert step [" + step.index() + "] must be the last path step");
            }
            if (step.isIndex()) {
                if (!current.isJsonArray()) {
                    throw new IllegalArgumentException("expected array at step [" + step.index() + "]");
                }
                JsonArray array = current.getAsJsonArray();
                if (step.index() >= array.size()) {
                    throw new IllegalArgumentException("array index " + step.index() + " out of bounds (size "
                            + array.size() + ")");
                }
                current = array.get(step.index());
            } else {
                if (!current.isJsonObject()) {
                    throw new IllegalArgumentException("expected object at key '" + step.key() + "'");
                }
                JsonObject object = current.getAsJsonObject();
                JsonElement child = object.get(step.key());
                if (child == null || child.isJsonNull()) {
                    child = new JsonObject();
                    object.add(step.key(), child);
                }
                current = child;
            }
        }
        PathStep last = path.get(path.size() - 1);
        if (last.isIndex()) {
            if (!current.isJsonArray()) {
                throw new IllegalArgumentException("expected array at final step [" + last.index() + "]");
            }
            JsonArray array = current.getAsJsonArray();
            if (last.insert()) {
                if (last.index() > array.size()) {
                    throw new IllegalArgumentException("array index " + last.index() + " out of bounds (size "
                            + array.size() + ")");
                }
                List<JsonElement> tail = new ArrayList<>();
                for (int i = array.size() - 1; i >= last.index(); i--) {
                    tail.add(0, array.remove(i));
                }
                array.add(value.deepCopy());
                for (JsonElement element : tail) {
                    array.add(element);
                }
            } else if (last.index() < array.size()) {
                array.set(last.index(), value.deepCopy());
            } else if (last.index() == array.size()) {
                array.add(value.deepCopy());
            } else {
                throw new IllegalArgumentException("array index " + last.index() + " out of bounds (size "
                        + array.size() + ")");
            }
        } else {
            if (!current.isJsonObject()) {
                throw new IllegalArgumentException("expected object at final key '" + last.key() + "'");
            }
            current.getAsJsonObject().add(last.key(), value.deepCopy());
        }
    }

    /** Test/diagnostic helper: list of supported override category keys, in config order. */
    static List<String> supportedTypes() {
        return new ArrayList<>(TYPES.keySet());
    }
}
