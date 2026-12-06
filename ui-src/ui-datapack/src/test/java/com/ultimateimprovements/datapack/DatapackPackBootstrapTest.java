package com.ultimateimprovements.datapack;

import net.kyori.adventure.text.logger.slf4j.ComponentLogger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Guards the one property the datapack cache depends on: identical inputs must
 * produce byte-identical archives ({@code hash.txt} is only useful if the bytes do
 * not change between starts). Also checks that a disabled part really disappears
 * from the archive, that no untracked file sneaks in, and that config keys in the
 * pack JSON are replaced with the selected translation.
 */
class DatapackPackBootstrapTest {

    private Path temp;
    private File source;
    private AdvancementFilter filter;

    @BeforeEach
    void setUp() throws IOException {
        temp = Files.createTempDirectory("ui-datapack-test");
        Path pack = temp.resolve("datapacks/ui-datapack");
        write(pack.resolve("pack.mcmeta"),
                "{\"pack\":{\"description\":{\"text\":\"datapack.description\"}}}");
        write(pack.resolve("data/minecraft/loot_table/foo.json"), "{\"type\":\"minecraft:chest\"}");
        write(pack.resolve("data/minecraft/worldgen/bar.json"), "{\"type\":\"minecraft:noise\"}");
        write(pack.resolve("data/ui/worldgen/structure/custom.json"), "{}");
        write(pack.resolve("data/ui/advancement/datapack/kaboom.json"),
                "{\"parent\":\"ui:datapack/start\",\"display\":{\"title\":{\"text\":\"datapack.advancement.test_kaboom.title\"}}}");
        write(pack.resolve("data/ui/advancement/datapack/start.json"),
                "{\"display\":{\"title\":{\"text\":\"datapack.advancement.test_start.title\"}}}");
        write(pack.resolve("data/ui/other/untracked.json"), "{}");
        source = temp.toFile();

        // No configs/ in the temp dir: the filter defaults to "everything enabled".
        filter = AdvancementFilter.load(temp.toFile(), id -> null, logger(), false);
    }

    @AfterEach
    void tearDown() throws IOException {
        try (var walk = Files.walk(temp)) {
            walk.sorted(Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException ignored) {
                }
            });
        }
    }

    @Test
    void buildsByteIdenticalArchivesForIdenticalInputs() throws Exception {
        byte[] first = DatapackPackBootstrap.buildZip(
                source, "datapacks/ui-datapack/", allParts(), filter, DatapackMessages.empty());
        byte[] second = DatapackPackBootstrap.buildZip(
                source, "datapacks/ui-datapack/", allParts(), filter, DatapackMessages.empty());

        assertNotNull(first);
        assertArrayEquals(first, second, "the archive must be deterministic, otherwise hash.txt never matches");
    }

    @Test
    void writesEntriesInSortedOrder() throws Exception {
        byte[] archive = DatapackPackBootstrap.buildZip(
                source, "datapacks/ui-datapack/", allParts(), filter, DatapackMessages.empty());
        List<String> names = entryNames(archive);
        List<String> sorted = new ArrayList<>(names);
        sorted.sort(Comparator.naturalOrder());

        assertEquals(sorted, names, "entry order is part of the deterministic output");
    }

    @Test
    void leavesOutFilesOfDisabledPartsButKeepsUntrackedOnes() throws Exception {
        Map<String, Boolean> parts = allParts();
        parts.put(DatapackParts.LOOT_TABLES, false);
        parts.put(DatapackParts.WORLDGEN, false);

        List<String> names = entryNames(DatapackPackBootstrap.buildZip(
                source, "datapacks/ui-datapack/", parts, filter, DatapackMessages.empty()));

        assertFalse(names.contains("data/minecraft/loot_table/foo.json"), "loot_tables is off");
        assertFalse(names.contains("data/minecraft/worldgen/bar.json"), "worldgen is off");
        assertFalse(names.contains("data/ui/worldgen/structure/custom.json"),
                "custom ui: worldgen belongs to the worldgen part");
        assertTrue(names.contains("data/ui/other/untracked.json"), "a file in no part is always kept");
        assertTrue(names.contains("pack.mcmeta"), "the pack metadata is always kept");
    }

    @Test
    void returnsNullForAnEmptySource() throws Exception {
        assertNull(DatapackPackBootstrap.buildZip(
                temp.toFile(), "datapacks/ui-datapack-missing/", allParts(), filter, DatapackMessages.empty()));
    }

    @Test
    void substitutesConfigKeysWithTheSelectedTranslation() throws Exception {
        Path config = temp.resolve("configs/UI-Datapack.toml");
        write(config, String.join("\n",
                "[messages_ru.datapack]",
                "description = \"Датапак\"",
                "\"advancement.test_kaboom.title\" = \"Бум\"",
                "\"advancement.test_start.title\" = \"Старт\"",
                "",
                "[messages.datapack]",
                "description = \"Test pack\"",
                "\"advancement.test_kaboom.title\" = \"Boom \\\"quoted\\\"\"",
                "\"advancement.test_start.title\" = \"Start\""));

        DatapackMessages english = DatapackMessages.load(config.toFile(), source, "en", logger());
        byte[] en = DatapackPackBootstrap.buildZip(
                source, "datapacks/ui-datapack/", allParts(), filter, english);
        assertEquals("{\"parent\":\"ui:datapack/start\",\"display\":{\"title\":{\"text\":\"Boom \\\"quoted\\\"\"}}}",
                entryText(en, "data/ui/advancement/datapack/kaboom.json"));
        assertEquals("{\"pack\":{\"description\":{\"text\":\"Test pack\"}}}", entryText(en, "pack.mcmeta"));

        DatapackMessages russian = DatapackMessages.load(config.toFile(), source, "ru", logger());
        byte[] ru = DatapackPackBootstrap.buildZip(
                source, "datapacks/ui-datapack/", allParts(), filter, russian);
        assertEquals("{\"parent\":\"ui:datapack/start\",\"display\":{\"title\":{\"text\":\"Бум\"}}}",
                entryText(ru, "data/ui/advancement/datapack/kaboom.json"));
    }

    @Test
    void bundlesMultiblockTemplatesAsStructureBlockStructures() throws Exception {
        // The real pack source (build/resources/main after processResources). The
        // NBT files are copied there from ui-mbs by the build, so a missing copy
        // or a rename that was not mirrored fails here.
        var url = getClass().getClassLoader().getResource("datapacks/ui-datapack/pack.mcmeta");
        assertNotNull(url, "the bundled pack must be on the test classpath");
        File root = new File(url.toURI()).getParentFile().getParentFile().getParentFile();

        List<String> names = entryNames(DatapackPackBootstrap.buildZip(
                root, "datapacks/ui-datapack/", allParts(), filter, DatapackMessages.empty()));

        assertTrue(names.contains("data/ui/structure/compact_energy_reactor.nbt"));
        assertTrue(names.contains("data/ui/structure/dark_fusion_reactor.nbt"));
        assertTrue(names.contains("data/ui/structure/lightning_structure.nbt"));
    }

    @Test
    void bundlesCustomWorldgenInTheUiNamespace() throws Exception {
        var url = getClass().getClassLoader().getResource("datapacks/ui-datapack/pack.mcmeta");
        assertNotNull(url, "the bundled pack must be on the test classpath");
        File root = new File(url.toURI()).getParentFile().getParentFile().getParentFile();

        byte[] archive = DatapackPackBootstrap.buildZip(
                root, "datapacks/ui-datapack/", allParts(), filter, DatapackMessages.empty());
        List<String> names = entryNames(archive);

        for (String kind : List.of("structure", "structure_set", "template_pool")) {
            assertTrue(names.contains("data/ui/worldgen/" + kind + "/enchroom.json"),
                    "enchroom " + kind + " must live in the ui: namespace");
            assertFalse(names.contains("data/minecraft/worldgen/" + kind + "/enchroom.json"),
                    "the custom structure must not remain in the minecraft: namespace");
        }
        assertTrue(entryText(archive, "data/ui/worldgen/structure/enchroom.json")
                .contains("\"start_pool\": \"ui:enchroom\""));
        assertTrue(entryText(archive, "data/ui/worldgen/template_pool/enchroom.json")
                .contains("\"location\": \"ui:enchroom\""));
        assertTrue(entryText(archive, "data/ui/advancement/datapack/end_village_find.json")
                .contains("\"structures\": \"ui:end_village\""));
    }

    @Test
    void leavesUnknownKeysIntact() throws Exception {
        // The config file is missing, so the bundled template from the classpath is
        // used; a key that is not in it must stay raw instead of silently vanishing.
        DatapackMessages messages = DatapackMessages.load(
                temp.resolve("missing.toml").toFile(), source, "en", logger());

        byte[] archive = DatapackPackBootstrap.buildZip(
                source, "datapacks/ui-datapack/", allParts(), filter, messages);
        assertTrue(entryText(archive, "data/ui/advancement/datapack/kaboom.json")
                .contains("datapack.advancement.test_kaboom.title"));
    }

    // =========================
    // HELPERS
    // =========================

    private static Map<String, Boolean> allParts() {
        Map<String, Boolean> parts = new HashMap<>();
        for (String part : DatapackParts.all()) parts.put(part, true);
        return parts;
    }

    private static List<String> entryNames(byte[] archive) throws IOException {
        List<String> names = new ArrayList<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(archive))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                names.add(entry.getName());
            }
        }
        return names;
    }

    private static String entryText(byte[] archive, String name) throws IOException {
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(archive))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (entry.getName().equals(name)) {
                    return new String(zip.readAllBytes(), StandardCharsets.UTF_8);
                }
            }
        }
        return null;
    }

    private static void write(Path file, String content) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, content, StandardCharsets.UTF_8);
    }

    /** The bootstrap logger is only used for warnings; a no-op proxy is enough. */
    private static ComponentLogger logger() {
        return (ComponentLogger) Proxy.newProxyInstance(
                DatapackPackBootstrapTest.class.getClassLoader(),
                new Class<?>[]{ComponentLogger.class},
                (proxy, method, args) -> {
                    if ("getName".equals(method.getName())) return "test";
                    if (method.getReturnType() == boolean.class) return false;
                    return null;
                });
    }
}
