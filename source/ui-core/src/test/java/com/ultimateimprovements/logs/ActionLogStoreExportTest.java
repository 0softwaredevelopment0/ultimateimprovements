package com.ultimateimprovements.logs;

import com.ultimateimprovements.logs.ActionLogStore.ExportLine;
import com.ultimateimprovements.logs.ActionLogStore.ExportResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ActionLogStoreExportTest {

    @TempDir
    Path tempDir;

    private static long midday() {
        return LocalDate.of(2026, 12, 23)
                .atTime(12, 0)
                .atZone(ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli();
    }

    private static String day() {
        return DateTimeFormatter.ofPattern("yyyy-MM-dd").format(
                LocalDate.of(2026, 12, 23));
    }

    @Test
    void writesNumberedDividersWithActorAndTime() throws Exception {
        File dir = tempDir.toFile();
        long createdAt = midday();
        List<ExportLine> lines = List.of(new ExportLine(createdAt, "player used /home"));

        ExportResult first = ActionLogStore.writeExportToDir(dir, "xray", lines, "Alice",
                createdAt + 60_000L);
        assertFalse(first.noChanges());
        assertEquals(1, first.entries());

        File file = new File(dir, "xray-" + day() + ".log");
        String content = Files.readString(file.toPath(), StandardCharsets.UTF_8);
        assertTrue(content.startsWith("Export 1 at "));
        assertTrue(content.contains(" by Alice"));
        assertTrue(content.contains("player used /home"));

        List<ExportLine> secondLines = List.of(
                lines.get(0), new ExportLine(createdAt + 30_000L, "player used /spawn"));
        ExportResult second = ActionLogStore.writeExportToDir(dir, "xray", secondLines, "Bob",
                createdAt + 120_000L);
        assertFalse(second.noChanges());
        assertEquals(2, second.entries());

        String updated = Files.readString(file.toPath(), StandardCharsets.UTF_8);
        assertTrue(updated.contains("Export 1 at "));
        assertTrue(updated.contains("Export 2 at "));
        assertTrue(updated.contains(" by Bob"));
    }

    @Test
    void refusesExportWhenSingleFileHasNoChangesSinceLastExport() throws Exception {
        File dir = tempDir.toFile();
        long createdAt = midday();
        List<ExportLine> lines = List.of(new ExportLine(createdAt, "player used /home"));

        ActionLogStore.writeExportToDir(dir, "xray", lines, "Alice", createdAt + 60_000L);
        File file = new File(dir, "xray-" + day() + ".log");
        String before = Files.readString(file.toPath(), StandardCharsets.UTF_8);

        ExportResult repeat = ActionLogStore.writeExportToDir(dir, "xray", lines, "Bob",
                createdAt + 120_000L);
        assertTrue(repeat.noChanges());
        assertEquals(0, repeat.entries());
        assertEquals(before, Files.readString(file.toPath(), StandardCharsets.UTF_8));

        ExportResult changed = ActionLogStore.writeExportToDir(dir, "xray",
                List.of(lines.get(0), new ExportLine(createdAt + 1_000L, "player used /spawn")),
                "Alice", createdAt + 180_000L);
        assertFalse(changed.noChanges());
        assertEquals(2, changed.entries());
    }

    @Test
    void appendsFirstDividerAfterLegacyLogs() throws Exception {
        File dir = tempDir.toFile();
        File file = new File(dir, "xray-" + day() + ".log");
        Files.writeString(file.toPath(), "[2026-12-23 11:00:00] old line" + System.lineSeparator(),
                StandardCharsets.UTF_8);

        ExportResult result = ActionLogStore.writeExportToDir(dir, "xray",
                List.of(new ExportLine(midday(), "new line")), "Console", midday() + 60_000L);
        assertFalse(result.noChanges());
        assertEquals(1, result.entries());

        String content = Files.readString(file.toPath(), StandardCharsets.UTF_8);
        assertTrue(content.contains("[2026-12-23 11:00:00] old line"));
        assertTrue(content.contains("Export 1 at "));
        assertTrue(content.contains(" by Console"));
        assertTrue(content.contains("new line"));
    }
}
