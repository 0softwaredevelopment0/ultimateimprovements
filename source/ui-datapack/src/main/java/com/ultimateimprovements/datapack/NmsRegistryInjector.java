package com.ultimateimprovements.datapack;

import com.mojang.serialization.Lifecycle;
import it.unimi.dsi.fastutil.objects.Reference2IntMap;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.Optional;

/**
 * Minimal, guarded write access to an already-frozen {@link MappedRegistry}.
 * <p>
 * Paper's registry API only allows adding entries to buildable registries; the
 * worldgen / loot / advancement registries are loaded from vanilla data and
 * frozen before plugins enable. To port the former datapack into code we mutate
 * those registries directly (no Mixin, no pack): new keys are registered, existing
 * keys are replaced in place by rebinding the registry's holder so every
 * {@code Holder} reference already captured by chunk generators/biome sources
 * observes the new value.
 */
final class NmsRegistryInjector {

    private NmsRegistryInjector() {
    }

    private static final Field FROZEN = field(MappedRegistry.class, "frozen");
    private static final Field BY_VALUE = field(MappedRegistry.class, "byValue");
    private static final Field TO_ID = field(MappedRegistry.class, "toId");
    private static final Field REGISTRATION_INFOS = field(MappedRegistry.class, "registrationInfos");
    private static final Field REF_VALUE = field(Holder.Reference.class, "value");

    /**
     * Registers a new value or replaces an existing one.
     *
     * @return {@code true} when an existing registry entry was replaced
     */
    @SuppressWarnings("unchecked")
    static <T> boolean put(Registry<T> registry, ResourceKey<T> key, T value) {
        if (!(registry instanceof MappedRegistry<T> mapped)) {
            throw new IllegalStateException("Registry " + key.identifier() + " is not a MappedRegistry: "
                    + registry.getClass().getName());
        }
        try {
            Holder.Reference<T> existing = mapped.get(key).orElse(null);
            if (existing != null) {
                replace(mapped, existing, value);
                return true;
            }
            register(mapped, key, value);
            return false;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Could not inject " + key.identifier() + " into "
                    + registry.key().identifier(), e);
        }
    }

    /** Whether the registry currently contains this key. */
    static <T> boolean contains(Registry<T> registry, ResourceKey<T> key) {
        return registry.get(key).isPresent();
    }

    private static <T> void register(MappedRegistry<T> mapped, ResourceKey<T> key, T value)
            throws ReflectiveOperationException {
        boolean frozen = FROZEN.getBoolean(mapped);
        FROZEN.setBoolean(mapped, false);
        try {
            Holder.Reference<T> holder = mapped.register(key, value, RegistrationInfo.BUILT_IN);
            // freeze() normally binds values to holders; we stay frozen=true and only
            // toggle the write guard, so bind the new holder ourselves.
            if (!holder.isBound()) REF_VALUE.set(holder, value);
        } finally {
            FROZEN.setBoolean(mapped, frozen);
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> void replace(MappedRegistry<T> mapped, Holder.Reference<T> holder, T value)
            throws ReflectiveOperationException {
        T old = holder.value();
        if (old == value) return;

        Map<T, Holder.Reference<T>> byValue = (Map<T, Holder.Reference<T>>) BY_VALUE.get(mapped);
        byValue.remove(old);
        byValue.put(value, holder);

        Reference2IntMap<T> toId = (Reference2IntMap<T>) TO_ID.get(mapped);
        int id = toId.getInt(old);
        if (id != -1) {
            toId.removeInt(old);
            toId.put(value, id);
        }
        REF_VALUE.set(holder, value);

        // The replaced entry is no longer the vanilla/known-pack entry it was
        // loaded as. Keep the old knownPackInfo and RegistrySynchronization
        // omits the entry from the configuration sync (sends Optional.empty),
        // so joining clients keep their built-in value while the server uses
        // the injected one (e.g. vanilla 384 vs injected 4064 dimension height,
        // causing heightmap/section mismatches and broken chunk rendering).
        @SuppressWarnings("unchecked")
        Map<ResourceKey<T>, RegistrationInfo> infos =
                (Map<ResourceKey<T>, RegistrationInfo>) REGISTRATION_INFOS.get(mapped);
        RegistrationInfo oldInfo = infos.get(holder.key());
        Lifecycle lifecycle = oldInfo != null ? oldInfo.lifecycle() : Lifecycle.stable();
        infos.put(holder.key(), new RegistrationInfo(Optional.empty(), lifecycle));
    }

    private static Field field(Class<?> owner, String name) {
        try {
            Field f = owner.getDeclaredField(name);
            f.setAccessible(true);
            return f;
        } catch (Exception e) {
            throw new ExceptionInInitializerError(e);
        }
    }
}
