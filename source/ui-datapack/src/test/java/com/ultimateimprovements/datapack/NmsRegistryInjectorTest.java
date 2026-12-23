package com.ultimateimprovements.datapack;

import com.mojang.serialization.Lifecycle;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.packs.repository.KnownPack;
import org.junit.jupiter.api.Test;

import java.util.Optional;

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

    @Test
    void clearingKnownPackInfoForcesReplacedEntriesToSyncToClients() {
        ResourceKey<Registry<String>> registryKey =
                ResourceKey.createRegistryKey(Identifier.fromNamespaceAndPath("ui", "test_sync_registry"));
        MappedRegistry<String> registry = new MappedRegistry<>(registryKey, Lifecycle.stable());
        ResourceKey<String> existing = ResourceKey.create(registryKey, Identifier.fromNamespaceAndPath("ui", "existing"));
        KnownPack knownPack = new KnownPack("minecraft", "26.3", "1.0");
        registry.register(existing, "vanilla",
                new RegistrationInfo(Optional.of(knownPack), Lifecycle.stable()));
        registry.freeze();
        assertEquals(knownPack, registry.registrationInfo(existing).orElseThrow().knownPackInfo().orElseThrow());

        assertTrue(NmsRegistryInjector.put(registry, existing, "injected"));
        assertTrue(registry.registrationInfo(existing).orElseThrow().knownPackInfo().isEmpty(),
                "replaced entry must not be advertised as its original known-pack value");
    }

    @Test
    void unwrapsTagPendingLookupDelegateToLiveRegistry() {
        ResourceKey<Registry<String>> registryKey =
                ResourceKey.createRegistryKey(Identifier.fromNamespaceAndPath("ui", "test_tagged_registry"));
        MappedRegistry<String> registry = new MappedRegistry<>(registryKey, Lifecycle.stable());
        registry.freeze();
        HolderLookup.RegistryLookup<String> delegate = new HolderLookup.RegistryLookup.Delegate<>() {
            @Override
            public HolderLookup.RegistryLookup<String> parent() {
                return registry;
            }
        };

        assertTrue(NmsContentBootstrap.unwrapRegistry(delegate, registryKey) == registry,
                "a pending-tags delegate must resolve to the live registry so injection can mutate it");
    }
}
