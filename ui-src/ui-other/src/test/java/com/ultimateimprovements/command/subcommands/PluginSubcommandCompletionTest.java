package com.ultimateimprovements.command.subcommands;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Guards {@code /ui plugin <action> <name>} tab completion: every JAR in the
 * plugins directory must be offered, not just plugins the server has loaded.
 */
class PluginSubcommandCompletionTest {

    private static void writeJar(Path dir, String fileName, String entryName, String yaml) throws Exception {
        File jar = dir.resolve(fileName).toFile();
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(jar))) {
            if (entryName != null) {
                out.putNextEntry(new ZipEntry(entryName));
                out.write(yaml.getBytes(StandardCharsets.UTF_8));
                out.closeEntry();
            }
        }
    }

    @Test
    @DisplayName("reads plugin names from plugin.yml and paper-plugin.yml in every JAR")
    void readsNamesFromPluginMetadata(@TempDir Path dir) throws Exception {
        writeJar(dir, "EssentialsX-2.20.1.jar", "plugin.yml",
                "name: Essentials\nmain: com.earth2me.essentials.Essentials\n");
        writeJar(dir, "paper-plugin.jar", "paper-plugin.yml",
                "name: PaperThing\nmain: example.Main\n");
        writeJar(dir, "no-metadata-1.0.jar", null, "");
        new File(dir.toFile(), "notes.txt").createNewFile();
        new File(dir.toFile(), "subdir.jar").mkdir();

        assertEquals(
                List.of("Essentials", "no-metadata-1.0", "PaperThing"),
                PluginSubcommand.pluginNamesInDirectory(dir.toFile()));
    }

    @Test
    @DisplayName("missing directory is handled without suggestions")
    void missingDirectoryYieldsEmptyList(@TempDir Path dir) {
        assertEquals(List.of(),
                PluginSubcommand.pluginNamesInDirectory(dir.resolve("does-not-exist").toFile()));
    }
}
