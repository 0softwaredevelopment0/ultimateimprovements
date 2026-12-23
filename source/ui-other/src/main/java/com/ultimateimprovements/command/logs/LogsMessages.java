package com.ultimateimprovements.command.logs;

import com.ultimateimprovements.util.MessageUtil;
import net.kyori.adventure.text.minimessage.MiniMessage;

/**
 * All messages of {@code /ui logs}. Strings live in {@code UI-Other.toml} under
 * {@code messages.logs.*} (English) and {@code messages_ru.logs.*} (Russian);
 * the defaults below are only a fallback.
 */
public final class LogsMessages {

    private LogsMessages() {}

    private static String raw(String key, String def) {
        String value = MessageUtil.raw("logs." + key, def);
        return value == null ? def : value;
    }

    public static String esc(String text) {
        return text == null ? "" : MiniMessage.miniMessage().escapeTags(text);
    }

    public static String usage() {
        return raw("usage",
                "<red>❌ Usage:</red> <white>/ui logs <cmd|ctp|death|xray|punish> <view|export|purge> …</white>\n"
                + "<white>/ui logs confirm | cancel</white>");
    }

    public static String unknownType(String type) {
        return raw("unknown_type",
                "<red>❌ Unknown log type: </red><yellow>%type%</yellow> "
                + "<gray>Available: </gray><white>cmd, ctp, death, xray, punish</white>")
                .replace("%type%", esc(type));
    }

    public static String header(String typeLabel, int count) {
        return raw("header",
                "<gray>═══ <white>📜 %type% logs</white> <dark_gray>(%count% entries)</dark_gray> ═══</gray>")
                .replace("%type%", typeLabel)
                .replace("%count%", Integer.toString(count));
    }

    public static String empty() {
        return raw("empty", "  <dark_gray>(no log entries)</dark_gray>");
    }

    public static String page(int page, int total) {
        return raw("page", "<white>Page %page%/%total%</white>")
                .replace("%page%", Integer.toString(page))
                .replace("%total%", Integer.toString(total));
    }

    public static String prevLabel() {
        return raw("prev", "<dark_aqua>[« Prev]</dark_aqua>");
    }

    public static String nextLabel() {
        return raw("next", "<dark_aqua>[Next »]</dark_aqua>");
    }

    public static String disabledLabel(String label) {
        return "<dark_gray>[" + label + "]</dark_gray>";
    }

    public static String tabActive(String label) {
        return raw("tab_active", "<dark_aqua>[%label%]</dark_aqua>")
                .replace("%label%", label);
    }

    public static String tabInactive(String label) {
        return raw("tab_inactive", "<gray>[%label%]</gray>")
                .replace("%label%", label);
    }

    /** Generic entry for cmd/ctp/death/xray logs. */
    public static String entry(int id, String time, String player, String content) {
        return raw("entry",
                "  <dark_gray>#%id%</dark_gray> <dark_aqua>%time%</dark_aqua> "
                + "<yellow>%player%</yellow> <gray>|</gray> <white>%content%</white>")
                .replace("%id%", Integer.toString(id))
                .replace("%time%", esc(time))
                .replace("%player%", esc(player))
                .replace("%content%", esc(content));
    }

    public static String entryPunish(int id, String typeLabel, String player, String actor,
                                     String time, String reason) {
        return fill(raw("entry_punish",
                "  <white>#%id%</white> %type% <yellow>%player%</yellow> "
                + "<gray>applied by</gray> <white>%actor%</white> <dark_gray>| %time%</dark_gray>\n"
                + "      <gray>%reason%</gray>"),
                id, typeLabel, player, actor, time, reason);
    }

    public static String entryPardon(int id, String typeLabel, String player, String actor,
                                     String time, String reason) {
        return fill(raw("entry_pardon",
                "  <white>#%id%</white> %type% <yellow>%player%</yellow> "
                + "<green>lifted</green> <gray>by</gray> <white>%actor%</white> <dark_gray>| %time%</dark_gray>\n"
                + "      <gray>%reason%</gray>"),
                id, typeLabel, player, actor, time, reason);
    }

    public static String entryExpire(int id, String typeLabel, String player, String actor,
                                     String time, String reason) {
        return fill(raw("entry_expire",
                "  <white>#%id%</white> %type% <yellow>%player%</yellow> "
                + "<dark_gray>expired | %time%</dark_gray>"),
                id, typeLabel, player, actor, time, reason);
    }

    private static String fill(String template, int id, String typeLabel, String player,
                               String actor, String time, String reason) {
        return template
                .replace("%id%", Integer.toString(id))
                .replace("%type%", typeLabel)
                .replace("%player%", esc(player))
                .replace("%actor%", esc(actor))
                .replace("%time%", esc(time))
                .replace("%reason%", reason == null || reason.isEmpty() ? "-" : reason);
    }

    public static String invalidTime(String value) {
        return raw("invalid_time",
                "<red>❌ Invalid time: </red><yellow>%value%</yellow> "
                + "<gray>— use a number with a suffix: s, m, h, d (e.g. 30s, 5m, 12h, 7d)</gray>")
                .replace("%value%", esc(value));
    }

    public static String viewUsage() {
        return raw("view_usage",
                "<red>❌ Usage:</red> <white>/ui logs <type> view [-t <time>] [-p <page>]</white>");
    }

    public static String exportUsage() {
        return raw("export_usage",
                "<red>❌ Usage:</red> <white>/ui logs <type> export -t <time></white>");
    }

    public static String exportRequiresTime() {
        return raw("export_requires_time",
                "<red>❌ The -t flag is required: </red><white>/ui logs <type> export -t <5m|12h|7d></white>");
    }

    public static String exportDone(String typeLabel, int count, String files, String size) {
        return raw("export_done",
                "<green>✔</green> <white>Exported</white> <yellow>%count%</yellow> "
                + "<white>%type% log entries to</white> <aqua>%files%</aqua> "
                + "<gray>(</gray><white>%size%</white><gray>)</gray>")
                .replace("%type%", typeLabel)
                .replace("%count%", Integer.toString(count))
                .replace("%files%", esc(files))
                .replace("%size%", size);
    }

    public static String exportEmpty(String typeLabel) {
        return raw("export_empty",
                "<yellow>⚠</yellow> <white>No</white> <yellow>%type%</yellow> "
                + "<white>log entries in that time window — nothing exported.</white>")
                .replace("%type%", typeLabel);
    }

    public static String exportNoChanges(String typeLabel) {
        return raw("export_no_changes",
                "<yellow>⚠</yellow> <white>No changes since the last export of</white> "
                + "<yellow>%type%</yellow> <white>logs — export refused.</white>")
                .replace("%type%", typeLabel);
    }

    public static String purgeUsage() {
        return raw("purge_usage",
                "<red>❌ Usage:</red> <white>/ui logs <type> purge -t <time></white>");
    }

    public static String purgeRequiresTime() {
        return raw("purge_requires_time",
                "<red>❌ The -t flag is required: </red><white>/ui logs <type> purge -t <5m|12h|7d></white>");
    }

    public static String typeLabel(String id, String fallback) {
        return raw("type_" + id, fallback);
    }

    public static String purgeConfirm(String typeLabel, String time, int count,
                                      int timeoutSeconds) {
        return raw("purge_confirm",
                "<yellow>⚠</yellow> <white>Purge</white> <yellow>%type%</yellow> "
                + "<white>logs from the last</white> <aqua>%time%</aqua><white>?</white> "
                + "<dark_gray>(%count% entries)</dark_gray>\n"
                + "  <click:run_command:/ui logs confirm><green>[✔ Confirm]</green></click> "
                + "<click:run_command:/ui logs cancel><red>[✖ Cancel]</red></click>\n"
                + "  <gray>If the buttons don't work, use </gray><white>/ui logs confirm</white>"
                + "<gray> or </gray><white>/ui logs cancel</white>"
                + "<gray> within %seconds%s.</gray>")
                .replace("%type%", typeLabel)
                .replace("%time%", esc(time))
                .replace("%count%", Integer.toString(count))
                .replace("%seconds%", Integer.toString(timeoutSeconds));
    }

    public static String purgeConfirmConsole(String typeLabel, String time, int count,
                                             int timeoutSeconds) {
        return raw("purge_confirm_console",
                "<yellow>⚠</yellow> <white>Purge</white> <yellow>%type%</yellow> "
                + "<white>logs from the last</white> <aqua>%time%</aqua><white>?</white> "
                + "<dark_gray>(%count% entries)</dark_gray>\n"
                + "  <gray>Clickable buttons are not supported in console. Use </gray>"
                + "<white>/ui logs confirm</white><gray> or </gray><white>/ui logs cancel</white>"
                + "<gray> within %seconds%s.</gray>")
                .replace("%type%", typeLabel)
                .replace("%time%", esc(time))
                .replace("%count%", Integer.toString(count))
                .replace("%seconds%", Integer.toString(timeoutSeconds));
    }

    public static String purgeDone(String typeLabel, int count, String size) {
        return raw("purge_done",
                "<green>✔</green> <white>Purged</white> <yellow>%count%</yellow> "
                + "<white>%type% log entries from the database</white> <dark_gray>(%size%)</dark_gray>")
                .replace("%type%", typeLabel)
                .replace("%count%", Integer.toString(count))
                .replace("%size%", size);
    }

    public static String purgeCancelled() {
        return raw("purge_cancelled", "<green>✔</green> <white>Pending log purge cancelled.</white>");
    }

    public static String purgeNoPending() {
        return raw("purge_no_pending", "<yellow>⚠</yellow> <white>No pending log purge.</white>");
    }

    public static String purgeExpired() {
        return raw("purge_expired",
                "<red>❌ The confirmation window expired.</red> <gray>Run the purge command again.</gray>");
    }

    public static String error(String detail) {
        return raw("error", "<red>❌ Log operation failed: </red><yellow>%error%</yellow>")
                .replace("%error%", esc(detail));
    }
}
