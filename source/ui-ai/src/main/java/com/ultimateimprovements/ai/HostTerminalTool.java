package com.ultimateimprovements.ai;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Host shell runner for the AI {@code execute_terminal} tool.
 * <p>
 * Mirrors the execution backend of the chat terminal channel (PowerShell on
 * Windows, {@code /bin/sh -c} elsewhere) but adds the stricter AI protections:
 * the process runs with a hard timeout, kills its descendants and returns a
 * bounded amount of output. The caller is responsible for permission,
 * whitelist and per-request gates.
 */
final class HostTerminalTool {

    private static final int MAX_OUTPUT_LINES = 200;
    private static final int MAX_OUTPUT_CHARS = 4000;

    private HostTerminalTool() {}

    /** Outcome of one terminal command. */
    record Result(int exitCode, boolean timedOut, List<String> lines, int totalLines) {}

    /**
     * Runs a command on the host shell and waits up to {@code timeoutSec}
     * seconds. Must not be called from the main server thread.
     */
    static Result execute(String command, int timeoutSec) throws Exception {
        ProcessBuilder pb = new ProcessBuilder(buildCommand(command));
        pb.redirectErrorStream(true);
        Process proc = pb.start();

        List<String> lines = new ArrayList<>();
        Thread reader = new Thread(() -> {
            try (BufferedReader br = new BufferedReader(
                    new InputStreamReader(proc.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) {
                    synchronized (lines) {
                        lines.add(line);
                    }
                }
            } catch (Exception ignored) {
                // Stream closed when the process is killed.
            }
        }, "UI-AI-Terminal-Reader");
        reader.setDaemon(true);
        reader.start();

        boolean finished = proc.waitFor(Math.max(1, timeoutSec), TimeUnit.SECONDS);
        boolean timedOut = !finished;
        if (timedOut) {
            try {
                proc.toHandle().descendants().forEach(ProcessHandle::destroyForcibly);
            } catch (Exception ignored) {
                // Best effort; the direct process is still killed below.
            }
            proc.destroy();
            if (!proc.waitFor(1, TimeUnit.SECONDS)) {
                proc.destroyForcibly();
            }
        } else {
            proc.destroyForcibly();
        }
        // Give the reader a moment to drain whatever the process wrote.
        reader.join(500L);

        int exit = timedOut ? -1 : proc.exitValue();
        List<String> snapshot;
        synchronized (lines) {
            snapshot = new ArrayList<>(lines);
        }
        return new Result(exit, timedOut, snapshot, snapshot.size());
    }

    /** Formats the command outcome for the model, bounded like the console tool. */
    static String format(Result result, int timeoutSec) {
        StringBuilder out = new StringBuilder();
        if (result.timedOut()) {
            out.append("Terminal command timed out after ").append(timeoutSec)
                    .append("s and was stopped.");
        } else {
            out.append("Terminal command finished (exit code ").append(result.exitCode()).append(").");
        }
        List<String> lines = result.lines();
        if (lines.isEmpty()) {
            out.append("\nOutput: (no output)");
            return out.toString();
        }
        int limit = Math.min(lines.size(), MAX_OUTPUT_LINES);
        StringBuilder joined = new StringBuilder();
        boolean truncated = lines.size() > limit;
        for (int i = 0; i < limit; i++) {
            String line = lines.get(i);
            if (line == null) continue;
            if (joined.length() > 0) joined.append('\n');
            joined.append(line);
            if (joined.length() >= MAX_OUTPUT_CHARS) {
                joined.setLength(MAX_OUTPUT_CHARS);
                truncated = true;
                break;
            }
        }
        out.append("\nOutput:\n").append(joined);
        if (truncated) {
            out.append("\n... (output truncated)");
        }
        return out.toString();
    }

    /**
     * Builds the shell command line for the host OS (PowerShell on Windows,
     * {@code /bin/sh -c} elsewhere). On Windows the output encoding is forced
     * to UTF-8 because the default console codepage (e.g. CP866) garbles
     * non-ASCII output when read back as UTF-8.
     */
    private static List<String> buildCommand(String command) {
        List<String> list = new ArrayList<>();
        String os = System.getProperty("os.name", "").toLowerCase();
        if (os.contains("win")) {
            list.add("powershell.exe");
            list.add("-NoProfile");
            list.add("-NonInteractive");
            list.add("-Command");
            list.add("try { [Console]::OutputEncoding = [System.Text.Encoding]::UTF8 } catch {}; "
                    + "$OutputEncoding = [System.Text.Encoding]::UTF8; " + command);
        } else {
            list.add("/bin/sh");
            list.add("-c");
            list.add(command);
        }
        return list;
    }
}
