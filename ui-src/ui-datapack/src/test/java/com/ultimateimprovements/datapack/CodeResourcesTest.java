package com.ultimateimprovements.datapack;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CodeResourcesTest {

    @Test
    void listsCodeSideResourcesWithoutAnyDatapackMetadata() {
        List<String> files = CodeResources.listAll();
        assertFalse(files.isEmpty(), "the addon must ship its nms/ resources");
        assertTrue(files.contains("nms/data/ui/advancement/datapack/start.json"));
        assertTrue(files.contains("nms/data/ui/worldgen/structure/enchroom.json"));
        assertTrue(files.contains("nms/data/minecraft/loot_table/chests/end_village_house.json"));
        assertTrue(files.contains("nms/data/minecraft/dimension_type/overworld.json"));
        assertTrue(files.contains("nms/data/ui/structure/enchroom.nbt"));
        assertFalse(files.stream().anyMatch(f -> f.startsWith("datapacks/")));
        assertFalse(files.stream().anyMatch(f -> f.endsWith("pack.mcmeta")));
        assertFalse(files.stream().anyMatch(f -> f.contains("/tags/")));
    }

    @Test
    void readsJsonAndTemplateBytes() {
        String json = CodeResources.readString("nms/data/ui/worldgen/structure/enchroom.json");
        assertNotNull(json);
        assertTrue(json.contains("ui:enchroom"));
        assertNotNull(CodeResources.readBytes("nms/data/ui/structure/enchroom.nbt"));
    }
}
