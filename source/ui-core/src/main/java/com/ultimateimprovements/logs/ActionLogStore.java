package com.ultimateimprovements.logs;

import com.ultimateimprovements.core.Main;
import com.ultimateimprovements.core.UltimateDirs;
import com.ultimateimprovements.database.DatabaseManager;
import com.ultimateimprovements.util.ConsoleLogger;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Database storage for the action loggers (command, creative-tab, death, xray)
 * plus shared export / size helpers. Punishment events use the dedicated
 * {@code punishment_log} table owned by UI-Punish, but export through the same
 * file writer ({@link #writeExport(LogType, List, String)}).
 * <p>
 * At startup the {@code plugins/UltimateImprovements/logs/} directory is
 * created with one subdirectory per log type ({@code xray}, {@code cmd},
 * {@code ctp}, {@code death}, {@code punish}). No empty log files are created;
 * each exported file is written into its type's subdirectory when a user runs
 * {@code /ui logs <type> export -t <time>}.
 */
public final class ActionLogStore {

    private static final DateTimeFormatter FILE_DATE =
            DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(ZoneId.systemDefault());
    private static final DateTimeFormatter LINE_TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault());
    private static final DateTimeFormatter HEADER_TIME =
            DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault());
    private static final Pattern EXPORT_HEADER = Pattern.compile("^Export (\\d+) at .+ by .+$");

    private static final String[] SIZE_UNITS = {"B", "KB", "MB", "GB", "TB", "PB"};

    private ActionLogStore() {}

    /** One stored log row. */
    public record LogRow(int id, LogType type, String playerName, String content, long createdAt) {}

    /** Result of a purge: removed rows and the approximate freed data size. */
    public record PurgeResult(int rows, long bytes) {}

    /** Result of an export: entry count, bytes written, touched files and no-change flag. */
    public record ExportResult(int entries, long bytes, List<File> files, boolean noChanges) {
        public ExportResult(int entries, long bytes, List<File> files) {
            this(entries, bytes, files, false);
        }
    }

    // =========================
    // LOG DIRECTORIES
    // =========================

    /** Creates the logs directory and one subdirectory per log type if missing. */
    public static synchronized void ensureLogDirectories() {
        try {
            File dir = UltimateDirs.logsDir();
            if (!dir.exists() && !dir.mkdirs() && !dir.isDirectory()) {
                ConsoleLogger.warn("[Logs] Cannot create logs directory: " + dir);
                return;
            }
            for (LogType type : LogType.values()) {
                File typeDir = new File(dir, type.id());
                if (!typeDir.exists() && !typeDir.mkdirs() && !typeDir.isDirectory()) {
                    ConsoleLogger.warn("[Logs] Cannot create log directory: " + typeDir);
                }
            }
        } catch (Exception e) {
            ConsoleLogger.warn("[Logs] Cannot create log directories: " + e.getMessage());
        }
    }

    private static void ensureLogsDir() throws IOException {
        File dir = UltimateDirs.logsDir();
        if (!dir.exists() && !dir.mkdirs() && !dir.isDirectory()) {
            throw new IOException("Cannot create logs directory " + dir);
        }
    }

    // =========================
    // WRITE
    // =========================

    /** Inserts one action-log row. Never throws — logging must not break gameplay. */
    public static synchronized void insert(LogType type, String playerName, String content) {
        if (type == null || type == LogType.PUNISH) return;
        String text = content == null ? "" : content;
        String player = playerName == null ? "" : playerName;
        long now = System.currentTimeMillis();
        try (Connection con = DatabaseManager.getConnection()) {
            if (con == null) return;
            try (PreparedStatement st = con.prepareStatement(
                    "INSERT INTO action_logs (log_type, player_name, content, created_at) VALUES (?, ?, ?, ?)")) {
                st.setString(1, type.id());
                st.setString(2, player);
                st.setString(3, text);
                st.setLong(4, now);
                st.executeUpdate();
            }
        } catch (Exception e) {
            ConsoleLogger.warn("[Logs] Failed to write " + type.id() + " log: " + e.getMessage());
        }
    }

    // =========================
    // QUERIES
    // =========================

    public static synchronized int count(LogType type, Long sinceMillis) {
        String sql = "SELECT COUNT(*) FROM action_logs WHERE log_type = ?"
                + (sinceMillis != null ? " AND created_at >= ?" : "");
        try (Connection con = DatabaseManager.getConnection()) {
            if (con == null) return 0;
            try (PreparedStatement st = con.prepareStatement(sql)) {
                st.setString(1, type.id());
                if (sinceMillis != null) st.setLong(2, sinceMillis);
                try (ResultSet rs = st.executeQuery()) {
                    return rs.next() ? rs.getInt(1) : 0;
                }
            }
        } catch (Exception e) {
            ConsoleLogger.warn("[Logs] Count failed: " + e.getMessage());
            return 0;
        }
    }

    /** Reads one page, newest first. */
    public static synchronized List<LogRow> find(LogType type, Long sinceMillis, int offset, int limit) {
        List<LogRow> out = new ArrayList<>();
        String sql = "SELECT id, log_type, player_name, content, created_at FROM action_logs"
                + " WHERE log_type = ?"
                + (sinceMillis != null ? " AND created_at >= ?" : "")
                + " ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?";
        try (Connection con = DatabaseManager.getConnection()) {
            if (con == null) return out;
            try (PreparedStatement st = con.prepareStatement(sql)) {
                int idx = 1;
                st.setString(idx++, type.id());
                if (sinceMillis != null) st.setLong(idx++, sinceMillis);
                st.setInt(idx++, Math.max(1, limit));
                st.setInt(idx, Math.max(0, offset));
                try (ResultSet rs = st.executeQuery()) {
                    while (rs.next()) {
                        out.add(new LogRow(
                                rs.getInt("id"),
                                parseStored(rs.getString("log_type")),
                                rs.getString("player_name"),
                                rs.getString("content"),
                                rs.getLong("created_at")));
                    }
                }
            }
        } catch (Exception e) {
            ConsoleLogger.warn("[Logs] Lookup failed: " + e.getMessage());
        }
        return out;
    }

    /** Reads rows for export, oldest first. */
    public static synchronized List<LogRow> findRange(LogType type, long sinceMillis, long untilMillis) {
        List<LogRow> out = new ArrayList<>();
        String sql = "SELECT id, log_type, player_name, content, created_at FROM action_logs"
                + " WHERE log_type = ? AND created_at >= ? AND created_at <= ?"
                + " ORDER BY created_at ASC, id ASC";
        try (Connection con = DatabaseManager.getConnection()) {
            if (con == null) return out;
            try (PreparedStatement st = con.prepareStatement(sql)) {
                st.setString(1, type.id());
                st.setLong(2, sinceMillis);
                st.setLong(3, untilMillis);
                try (ResultSet rs = st.executeQuery()) {
                    while (rs.next()) {
                        out.add(new LogRow(
                                rs.getInt("id"),
                                parseStored(rs.getString("log_type")),
                                rs.getString("player_name"),
                                rs.getString("content"),
                                rs.getLong("created_at")));
                    }
                }
            }
        } catch (Exception e) {
            ConsoleLogger.warn("[Logs] Export lookup failed: " + e.getMessage());
        }
        return out;
    }

    private static LogType parseStored(String raw) {
        LogType parsed = LogType.parse(raw);
        return parsed == null ? LogType.CMD : parsed;
    }

    // =========================
    // PURGE
    // =========================

    /** Deletes rows in the inclusive [sinceMillis, untilMillis] window. */
    public static synchronized PurgeResult purgeWithin(LogType type, long sinceMillis, long untilMillis) {
        long bytes = 0;
        int rows = 0;
        try (Connection con = DatabaseManager.getConnection()) {
            if (con == null) return new PurgeResult(0, 0);
            try (PreparedStatement sum = con.prepareStatement(
                    "SELECT COALESCE(SUM("
                            + "LENGTH(CAST(log_type AS BLOB)) + LENGTH(CAST(player_name AS BLOB))"
                            + " + LENGTH(CAST(content AS BLOB)) + 24), 0) "
                            + "FROM action_logs WHERE log_type = ? AND created_at >= ? AND created_at <= ?")) {
                sum.setString(1, type.id());
                sum.setLong(2, sinceMillis);
                sum.setLong(3, untilMillis);
                try (ResultSet rs = sum.executeQuery()) {
                    if (rs.next()) bytes = rs.getLong(1);
                }
            }
            try (PreparedStatement del = con.prepareStatement(
                    "DELETE FROM action_logs WHERE log_type = ? AND created_at >= ? AND created_at <= ?")) {
                del.setString(1, type.id());
                del.setLong(2, sinceMillis);
                del.setLong(3, untilMillis);
                rows = del.executeUpdate();
            }
            ConsoleLogger.info("[Logs] Purged " + rows + " " + type.id()
                    + " log row(s) within the requested window");
        } catch (Exception e) {
            ConsoleLogger.warn("[Logs] Purge failed: " + e.getMessage());
        }
        return new PurgeResult(rows, bytes);
    }

    // =========================
    // EXPORT
    // =========================

    /** Exports all rows of a type within [sinceMillis, untilMillis]. */
    public static ExportResult export(LogType type, long sinceMillis, long untilMillis, String actor) {
        List<LogRow> rows = findRange(type, sinceMillis, untilMillis);
        List<ExportLine> lines = new ArrayList<>(rows.size());
        for (LogRow row : rows) {
            lines.add(new ExportLine(row.createdAt(), formatExportLine(row.content())));
        }
        return writeExport(type, lines, actor);
    }

    /** One line destined for a dated export file. */
    public record ExportLine(long createdAt, String content) {}

    /** Parsed state of an existing dated export file. */
    private record ExistingExport(int lastNumber, List<String> lastBlock) {}

    /**
     * Writes lines grouped by local calendar day into
     * {@code logs/<type>/<fileBase>-YYYY-MM-DD.log}. Missing directories are
     * recreated automatically.
     * <p>
     * Every appended export is preceded by a divider
     * {@code Export <n> at HH:MM:SS by <actor>}, where {@code n} counts exports
     * in that daily file. When the whole export targets a single file that
     * already has logs and the new block is identical to the last exported
     * block, the export is refused with {@link ExportResult#noChanges()}.
     */
    public static ExportResult writeExport(LogType type, List<ExportLine> lines, String actor) {
        ensureLogDirectories();
        if (type == null || lines == null || lines.isEmpty()) {
            return new ExportResult(0, 0, List.of());
        }
        File typeDir = new File(UltimateDirs.logsDir(), type.id());
        return writeExportToDir(typeDir, type.fileBase(), lines, actor,
                System.currentTimeMillis());
    }

    static ExportResult writeExportToDir(File dir, String fileBase, List<ExportLine> lines,
                                         String actor, long exportTime) {
        if (lines == null || lines.isEmpty()) {
            return new ExportResult(0, 0, List.of());
        }
        if (!dir.exists() && !dir.mkdirs() && !dir.isDirectory()) {
            ConsoleLogger.warn("[Logs] Cannot create logs directory: " + dir);
            return new ExportResult(0, 0, List.of());
        }

        Map<String, List<ExportLine>> byDay = new LinkedHashMap<>();
        for (ExportLine line : lines) {
            String day = FILE_DATE.format(Instant.ofEpochMilli(line.createdAt()));
            byDay.computeIfAbsent(day, k -> new ArrayList<>()).add(line);
        }

        String safeActor = sanitizeActor(actor);
        String headerTime = HEADER_TIME.format(Instant.ofEpochMilli(exportTime));
        String nl = System.lineSeparator();

        // Protection applies when this export goes into exactly one existing
        // daily file: compare the block with the last exported block.
        if (byDay.size() == 1) {
            Map.Entry<String, List<ExportLine>> only = byDay.entrySet().iterator().next();
            File file = new File(dir, fileBase + "-" + only.getKey() + ".log");
            if (file.isFile() && file.length() > 0) {
                try {
                    ExistingExport existing = readExisting(file);
                    List<String> newBlock = renderBlockLines(only.getValue());
                    if (existing.lastBlock() != null && existing.lastBlock().equals(newBlock)) {
                        return new ExportResult(0, 0, List.of(file), true);
                    }
                } catch (IOException ex) {
                    ConsoleLogger.warn("[Logs] Failed to read existing export " + file.getName()
                            + ": " + ex.getMessage());
                }
            }
        }

        long bytesWritten = 0;
        int entries = 0;
        List<File> files = new ArrayList<>();
        for (Map.Entry<String, List<ExportLine>> e : byDay.entrySet()) {
            File file = new File(dir, fileBase + "-" + e.getKey() + ".log");
            try {
                if (file.getParentFile() != null && !file.getParentFile().exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    file.getParentFile().mkdirs();
                }
                if (!file.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    file.createNewFile();
                }
                ExistingExport existing = file.length() > 0
                        ? readExisting(file)
                        : new ExistingExport(0, null);
                int exportNumber = existing.lastNumber() + 1;
                List<String> blockLines = renderBlockLines(e.getValue());
                StringBuilder block = new StringBuilder();
                block.append("Export ").append(exportNumber).append(" at ")
                        .append(headerTime).append(" by ").append(safeActor);
                for (String line : blockLines) {
                    block.append(nl).append(line);
                }
                try (Writer writer = new OutputStreamWriter(
                        new FileOutputStream(file, true), StandardCharsets.UTF_8)) {
                    // Make sure an appended record starts on a fresh line.
                    if (file.length() > 0) {
                        writer.write(nl);
                    }
                    writer.write(block.toString());
                    bytesWritten += block.toString().getBytes(StandardCharsets.UTF_8).length;
                }
                entries += e.getValue().size();
                files.add(file);
            } catch (IOException ex) {
                ConsoleLogger.warn("[Logs] Failed to write export " + file.getName()
                        + ": " + ex.getMessage());
            }
        }
        return new ExportResult(entries, bytesWritten, files);
    }

    private static List<String> renderBlockLines(List<ExportLine> lines) {
        List<String> out = new ArrayList<>(lines.size());
        for (ExportLine line : lines) {
            out.add('[' + LINE_TIME.format(Instant.ofEpochMilli(line.createdAt())) + "] "
                    + formatExportLine(line.content()));
        }
        return out;
    }

    private static ExistingExport readExisting(File file) throws IOException {
        List<String> lines = Files.readAllLines(file.toPath(), StandardCharsets.UTF_8);
        int lastNumber = 0;
        int lastHeader = -1;
        for (int i = 0; i < lines.size(); i++) {
            Matcher m = EXPORT_HEADER.matcher(lines.get(i));
            if (m.matches()) {
                try {
                    lastNumber = Math.max(lastNumber, Integer.parseInt(m.group(1)));
                } catch (NumberFormatException ignored) {
                }
                lastHeader = i;
            }
        }
        if (lastHeader < 0) {
            // Legacy file without dividers: existing logs cannot be compared.
            return new ExistingExport(0, null);
        }
        List<String> block = new ArrayList<>(lines.subList(lastHeader + 1, lines.size()));
        while (!block.isEmpty() && block.get(block.size() - 1).isBlank()) {
            block.remove(block.size() - 1);
        }
        return new ExistingExport(lastNumber, block);
    }

    private static String sanitizeActor(String actor) {
        if (actor == null) return "Console";
        String cleaned = actor.replace('\n', ' ').replace('\r', ' ').trim();
        return cleaned.isEmpty() ? "Console" : cleaned;
    }

    /** Plain text used inside exported files (one entry per line). */
    private static String formatExportLine(String content) {
        return content == null ? "" : content.replace('\n', ' ').replace('\r', ' ');
    }

    // =========================
    // SIZE FORMAT
    // =========================

    /** Formats a byte count using B, KB, MB, GB, TB, PB suffixes. */
    public static String formatSize(long bytes) {
        if (bytes < 1024L) return bytes + " B";
        double value = bytes;
        int unit = 0;
        while (value >= 1024.0 && unit < SIZE_UNITS.length - 1) {
            value /= 1024.0;
            unit++;
        }
        DecimalFormat format = new DecimalFormat("0.##",
                DecimalFormatSymbols.getInstance(Locale.ROOT));
        return format.format(value) + " " + SIZE_UNITS[unit];
    }
}
