package com.ultimateimprovements.datapack;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.RegistryDataLoader;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.RegistryOps;

/** Decoding of the code-side JSON resources through the server's own codecs. */
final class NmsCodecs {

    private NmsCodecs() {
    }

    @SuppressWarnings("unchecked")
    static <T> Codec<T> codecFor(ResourceKey<? extends net.minecraft.core.Registry<T>> registryKey) {
        for (var list : java.util.List.of(
                RegistryDataLoader.WORLD_REGISTRIES,
                RegistryDataLoader.DIMENSION_REGISTRIES,
                RegistryDataLoader.RELOADABLE_REGISTRIES)) {
            for (RegistryDataLoader.RegistryData<?> data : list) {
                if (data.key().equals(registryKey)) {
                    return (Codec<T>) data.elementCodec();
                }
            }
        }
        return null;
    }

    static <T> T decode(RegistryAccess access, ResourceKey<? extends net.minecraft.core.Registry<T>> registryKey,
                        String json, String source) {
        Codec<T> codec = codecFor(registryKey);
        if (codec == null) {
            throw new IllegalStateException("No codec registered for " + registryKey.identifier());
        }
        JsonElement element = JsonParser.parseString(json);
        RegistryOps<JsonElement> ops = RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE, access);
        var result = codec.parse(ops, element);
        if (result.error().isPresent()) {
            throw new IllegalStateException("Failed to decode " + source + ": "
                    + result.error().get().message());
        }
        return result.getOrThrow();
    }
}
