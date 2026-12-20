package com.ultimateimprovements.datapack;

import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.storage.loot.LootTable;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class NmsDecodeSmokeTest {

    @Test
    void decodesLootTableResourcesWithTheServerCodec() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        RegistryAccess access = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        int ok = 0;
        for (String path : CodeResources.listAll()) {
            if (!path.contains("/loot_table/") || !path.endsWith(".json")) continue;
            String json = CodeResources.readString(path);
            var ops = RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE, access);
            var result = LootTable.DIRECT_CODEC.parse(ops, com.google.gson.JsonParser.parseString(json));
            assertTrue(result.error().isEmpty(), path + ": " + result.error().map(Object::toString).orElse(""));
            ok++;
        }
        assertTrue(ok > 30, "expected all loot table JSONs to decode, got " + ok);
    }

    @Test
    void decodesAdvancementResourcesWithTheServerCodec() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        RegistryAccess access = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        int ok = 0;
        for (String path : CodeResources.listAll()) {
            if (!path.contains("/advancement/") || !path.endsWith(".json")) continue;
            String json = CodeResources.readString(path);
            var ops = RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE, access);
            var result = net.minecraft.advancements.Advancement.CODEC.parse(ops, com.google.gson.JsonParser.parseString(json));
            if (result.error().isPresent()) {
                String message = result.error().get().toString();
                // The standalone bootstrap has no data-driven worldgen structure registry;
                // this one advancement references ui:end_village, which is registered before
                // advancements in the real runtime.
                if (path.endsWith("end_village_find.json") && message.contains("worldgen/structure")) continue;
            }
            assertTrue(result.error().isEmpty(), path + ": " + result.error().map(Object::toString).orElse(""));
            ok++;
        }
        assertTrue(ok == 43, "expected 43 advancement JSONs to decode, got " + ok);
    }

    @Test
    void decodesWorldgenFeatureResourcesWithTheServerCodec() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        RegistryAccess access = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        int ok = 0;
        for (String path : CodeResources.listAll()) {
            if (!path.contains("/worldgen/feature/") || !path.endsWith(".json")) continue;
            String json = CodeResources.readString(path);
            var ops = RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE, access);
            var result = net.minecraft.world.level.levelgen.feature.Feature.DIRECT_CODEC
                    .parse(ops, com.google.gson.JsonParser.parseString(json));
            assertTrue(result.error().isEmpty(), path + ": " + result.error().map(Object::toString).orElse(""));
            ok++;
        }
        assertTrue(ok == 32, "expected 32 feature JSONs to decode, got " + ok);
    }
}
