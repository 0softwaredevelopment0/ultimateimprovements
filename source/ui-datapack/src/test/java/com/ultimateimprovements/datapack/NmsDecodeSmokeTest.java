package com.ultimateimprovements.datapack;

import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.storage.loot.LootTable;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
            var element = com.google.gson.JsonParser.parseString(json);
            assertNoLegacyLootKeys(element, path);
            var ops = RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE, access);
            var result = LootTable.DIRECT_CODEC.parse(ops, element);
            assertTrue(result.error().isEmpty(), path + ": " + result.error().map(Object::toString).orElse(""));
            var encoded = LootTable.DIRECT_CODEC
                    .encodeStart(ops, result.getOrThrow())
                    .getOrThrow();
            assertEquals(countKey(element, "modifier"), countKey(encoded, "modifier"),
                    path + ": modifiers were dropped by the codec (legacy 'functions'/'function' format?)");
            assertEquals(countKey(element, "condition"), countKey(encoded, "condition"),
                    path + ": conditions were dropped by the codec (legacy 'conditions' format?)");
            ok++;
        }
        assertTrue(ok > 30, "expected all loot table JSONs to decode, got " + ok);
    }

    /** 26.3 loot JSON uses singular {@code condition}/{@code modifier} and {@code type} for functions. */
    private static void assertNoLegacyLootKeys(com.google.gson.JsonElement element, String path) {
        if (element.isJsonObject()) {
            var object = element.getAsJsonObject();
            assertFalse(object.has("functions"), path + ": legacy 'functions' key (use 'modifier')");
            assertFalse(object.has("conditions"), path + ": legacy 'conditions' key (use 'condition')");
            assertFalse(object.has("function"), path + ": legacy 'function' key (use 'type')");
            for (var entry : object.entrySet()) assertNoLegacyLootKeys(entry.getValue(), path);
        } else if (element.isJsonArray()) {
            for (var child : element.getAsJsonArray()) assertNoLegacyLootKeys(child, path);
        }
    }

    private static int countKey(com.google.gson.JsonElement element, String key) {
        int count = 0;
        if (element.isJsonObject()) {
            for (var entry : element.getAsJsonObject().entrySet()) {
                if (entry.getKey().equals(key)) count++;
                count += countKey(entry.getValue(), key);
            }
        } else if (element.isJsonArray()) {
            for (var child : element.getAsJsonArray()) count += countKey(child, key);
        }
        return count;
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
    void decodesStructureTemplateResources() throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        RegistryAccess access = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        var blocks = access.lookupOrThrow(Registries.BLOCK);
        int ok = 0;
        for (String path : CodeResources.listAll()) {
            if (!path.startsWith("nms/data/ui/structure/") || !path.endsWith(".nbt")) continue;
            byte[] bytes = CodeResources.readBytes(path);
            var tag = NbtIo.readCompressed(new ByteArrayInputStream(bytes), NbtAccounter.unlimitedHeap());
            StructureTemplate template = new StructureTemplate();
            template.load(blocks, tag);
            assertTrue(!template.getSize().equals(net.minecraft.core.Vec3i.ZERO), path + " decoded to an empty template");
            ok++;
        }
        assertTrue(ok >= 5, "expected at least 5 structure templates to decode, got " + ok);
    }
}
