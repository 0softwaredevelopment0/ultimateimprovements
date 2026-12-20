package com.ultimateimprovements.datapack;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class WorldgenOverridesTest {

    @Test
    void parsesNoiseSettingsSeaLevelEntry() {
        var parsed = WorldgenOverrides.parseEntry("noise_settings",
                "minecraft:overworld sea_level = -64");
        assertEquals("minecraft", parsed.target().id().getNamespace());
        assertEquals("overworld", parsed.target().id().getPath());
        assertEquals("noise_settings", parsed.target().type().key());
        assertEquals(-64, parsed.patch().value().getAsInt());
        assertEquals(1, parsed.patch().path().size());
    }

    @Test
    void supportsNestedKeysArraysAndPlainStrings() {
        var parsed = WorldgenOverrides.parseEntry("placed_feature",
                "ore_diamond placement[0].count = 12");
        assertEquals("minecraft", parsed.target().id().getNamespace());
        assertEquals("placed_feature", parsed.target().type().key());
        assertEquals(12, parsed.patch().value().getAsInt());

        JsonElement root = JsonParser.parseString("{\"placement\":[{\"type\":\"minecraft:count\",\"count\":7}]}");
        WorldgenOverrides.applyPatch(root, parsed.patch().path(), parsed.patch().value());
        assertEquals(12, root.getAsJsonObject().getAsJsonArray("placement")
                .get(0).getAsJsonObject().get("count").getAsInt());

        var stringPatch = WorldgenOverrides.parseEntry("feature", "minecraft:ore_diamond default_block = minecraft:stone");
        assertEquals("minecraft:stone", stringPatch.patch().value().getAsString());
    }

    @Test
    void addsMissingObjectKeysAndArrayEntries() {
        JsonElement root = JsonParser.parseString("{\"a\":1,\"arr\":[1]}");
        WorldgenOverrides.applyPatch(root, WorldgenOverrides.parsePath("nested.value"),
                WorldgenOverrides.parseValue("true"));
        assertEquals(true, root.getAsJsonObject().getAsJsonObject("nested").get("value").getAsBoolean());

        WorldgenOverrides.applyPatch(root, WorldgenOverrides.parsePath("arr[1]"),
                WorldgenOverrides.parseValue("2"));
        assertEquals(2, root.getAsJsonObject().getAsJsonArray("arr").get(1).getAsInt());
    }

    @Test
    void parsesDimensionTypeAttributePaths() {
        var parsed = WorldgenOverrides.parseEntry("dimension_type",
                "minecraft:overworld attributes.minecraft:visual/cloud_height = 4063");
        assertEquals(2, parsed.patch().path().size());
        assertEquals("attributes", parsed.patch().path().get(0).key());
        assertEquals("minecraft:visual/cloud_height", parsed.patch().path().get(1).key());
        assertEquals(4063, parsed.patch().value().getAsInt());
    }

    @Test
    void insertsArrayEntriesBeforeExistingElements() {
        JsonElement root = JsonParser.parseString(
                "{\"placement\":[{\"type\":\"minecraft:count\",\"count\":7},{\"type\":\"minecraft:in_square\"}]}");
        var parsed = WorldgenOverrides.parseEntry("placed_feature",
                "ore_diamond placement[+1] = {\"type\":\"minecraft:rarity_filter\",\"chance\":3}");
        WorldgenOverrides.applyPatch(root, parsed.patch().path(), parsed.patch().value());
        var placement = root.getAsJsonObject().getAsJsonArray("placement");
        assertEquals(3, placement.size());
        assertEquals("minecraft:rarity_filter", placement.get(1).getAsJsonObject().get("type").getAsString());
        assertEquals(3, placement.get(1).getAsJsonObject().get("chance").getAsInt());
        assertEquals("minecraft:in_square", placement.get(2).getAsJsonObject().get("type").getAsString());

        assertThrows(IllegalArgumentException.class, () -> WorldgenOverrides.applyPatch(root,
                WorldgenOverrides.parsePath("placement[+1].type"), WorldgenOverrides.parseValue("x")));
        assertThrows(IllegalArgumentException.class, () -> WorldgenOverrides.applyPatch(root,
                WorldgenOverrides.parsePath("placement[+9]"), WorldgenOverrides.parseValue("1")));
    }

    @Test
    void rejectsMalformedEntriesAndOutOfRangeIndexes() {
        assertThrows(IllegalArgumentException.class,
                () -> WorldgenOverrides.parseEntry("noise_settings", "minecraft:overworld sea_level"));
        assertThrows(IllegalArgumentException.class,
                () -> WorldgenOverrides.parseEntry("unknown_type", "minecraft:overworld a = 1"));
        JsonElement root = JsonParser.parseString("{\"arr\":[1]}");
        assertThrows(IllegalArgumentException.class,
                () -> WorldgenOverrides.applyPatch(root, List.of(new WorldgenOverrides.PathStep(null, 5)),
                        WorldgenOverrides.parseValue("1")));
    }
}
