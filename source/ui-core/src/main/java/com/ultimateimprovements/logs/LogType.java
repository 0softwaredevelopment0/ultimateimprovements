package com.ultimateimprovements.logs;

import java.util.Locale;

/**
 * The log categories stored in the shared database and exported to
 * {@code plugins/UltimateImprovements/logs/<id>/}.
 */
public enum LogType {
    CMD("cmd", "cmd"),
    CTP("ctp", "ctp"),
    DEATH("death", "deaths"),
    XRAY("xray", "xray"),
    PUNISH("punish", "punish");

    private final String id;
    private final String fileBase;

    LogType(String id, String fileBase) {
        this.id = id;
        this.fileBase = fileBase;
    }

    /** Command / message id and log subdirectory name, e.g. {@code cmd}. */
    public String id() {
        return id;
    }

    /** Base file name used for dated exports inside the type's directory. */
    public String fileBase() {
        return fileBase;
    }

    /** Parses a user-supplied type name (with the common aliases). */
    public static LogType parse(String raw) {
        if (raw == null) return null;
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "cmd", "command", "commands" -> CMD;
            case "ctp", "ct", "creative" -> CTP;
            case "death", "deaths" -> DEATH;
            case "xray", "x-ray", "xraylog" -> XRAY;
            case "punish", "punishment", "punishments" -> PUNISH;
            default -> null;
        };
    }
}
