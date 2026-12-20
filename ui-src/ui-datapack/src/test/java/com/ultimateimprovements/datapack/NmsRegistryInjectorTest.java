package com.ultimateimprovements.datapack;

import com.mojang.serialization.Lifecycle;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NmsRegistryInjectorTest {

    @Test
    void addsNewEntriesAndReplacesFrozenOnes() {
        ResourceKey<Registry<String>> registryKey =
                ResourceKey.createRegistryKey(Identifier.fromNamespaceAndPath("ui", "test_registry"));
        MappedRegistry<String> registry = new MappedRegistry<>(registryKey, Lifecycle.stable());
        ResourceKey<String> existing = ResourceKey.create(registryKey, Identifier.fromNamespaceAndPath("ui", "existing"));
        ResourceKey<String> added = ResourceKey.create(registryKey, Identifier.fromNamespaceAndPath("ui", "added"));
        registry.register(existing, "old", RegistrationInfo.BUILT_IN);
        registry.freeze();

        assertTrue(NmsRegistryInjector.put(registry, existing, "new"));
        assertEquals("new", registry.getValue(existing));
        assertEquals("new", registry.getValue(existing.identifier()));
        assertEquals(0, registry.getId("new"));

        assertFalse(NmsRegistryInjector.put(registry, added, "value"));
        assertEquals("value", registry.getValue(added));
        assertEquals("value", registry.getValue(added.identifier()));
        assertTrue(registry.containsKey(added));
        assertTrue(NmsRegistryInjector.contains(registry, added));
    }
}
