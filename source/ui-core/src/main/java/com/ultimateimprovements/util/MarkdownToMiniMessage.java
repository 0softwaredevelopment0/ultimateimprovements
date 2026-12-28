package com.ultimateimprovements.util;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Converts common Markdown in untrusted or generated text to Minecraft MiniMessage.
 * <p>
 * Used for AI responses, which may mix MiniMessage tags with Markdown, and for
 * custom chat, where player messages may use Markdown without raw MiniMessage
 * tags being allowed. Markdown syntax (headings, lists, quotes, code
 * spans/blocks, links, tables, bold, italic, strikethrough) is translated to
 * safe MiniMessage tags. Literal {@code <} and {@code >} outside preserved
 * MiniMessage tags are escaped so the source text can never inject arbitrary
 * tags.
 */
public final class MarkdownToMiniMessage {

    private static final String CODE_COLOR = "<gray>";
    private static final String CODE_CLOSE = "</gray>";
    private static final String HEADING_COLOR = "<bold>";
    private static final String HEADING_CLOSE = "</bold>";
    private static final String BULLET_COLOR = "<gold>";
    private static final String BULLET_CLOSE = "</gold>";
    private static final String QUOTE_COLOR = "<gray><italic>";
    private static final String QUOTE_CLOSE = "</italic></gray>";
    private static final String LINK_COLOR = "<aqua><underlined>";
    private static final String LINK_CLOSE = "</underlined></aqua>";
    private static final String MUTED_COLOR = "<dark_gray>";
    private static final String MUTED_CLOSE = "</dark_gray>";

    /** Existing MiniMessage tags (colors, decorations, hex tags, click/hover etc.). */
    private static final Pattern MINI_TAG = Pattern.compile(
            "</?(?:[a-zA-Z]|#[0-9a-fA-F]{6})[^<>]*>");
    private static final Pattern CODE_SPAN = Pattern.compile("(`+)(.+?)\\1");
    private static final Pattern TOKEN = Pattern.compile("\uE000(\\d+)\uE001");
    private static final Pattern FENCE = Pattern.compile("^\\s{0,3}(```|~~~).*$");
    private static final Pattern HEADING = Pattern.compile("^\\s{0,3}(#{1,6})\\s+(.*?)\\s*#*\\s*$");
    private static final Pattern HORIZONTAL_RULE = Pattern.compile("^\\s{0,3}([-*_])(?:\\s*\\1){2,}\\s*$");
    private static final Pattern QUOTE = Pattern.compile("^\\s{0,3}>\\s?(.*)$");
    private static final Pattern UNORDERED = Pattern.compile("^(\\s*)[-*+]\\s+(.*)$");
    private static final Pattern ORDERED = Pattern.compile("^(\\s*)(\\d+)[.)]\\s+(.*)$");
    private static final Pattern TABLE_SEPARATOR = Pattern.compile(
            "^\\s*\\|?\\s*:?-{2,}:?\\s*(\\|\\s*:?-{2,}:?\\s*)+\\|?\\s*$");
    private static final Pattern LINK = Pattern.compile("\\[([^\\]]+)]\\(([^)\\s]+)\\)");
    private static final Pattern BOLD_STAR = Pattern.compile("\\*\\*(?=\\S)(.+?)(?<=\\S)\\*\\*");
    private static final Pattern BOLD_UNDERSCORE = Pattern.compile(
            "(?<![A-Za-z0-9_])__(?=\\S)(.+?)(?<=\\S)__(?![A-Za-z0-9_])");
    private static final Pattern STRIKE = Pattern.compile("~~(?=\\S)(.+?)(?<=\\S)~~");
    private static final Pattern ITALIC_STAR = Pattern.compile("(?<!\\*)\\*(?=\\S)(.+?)(?<=\\S)\\*(?!\\*)");
    private static final Pattern ITALIC_UNDERSCORE = Pattern.compile(
            "(?<![A-Za-z0-9_])_(?=\\S)(.+?)(?<=\\S)_(?![A-Za-z0-9_])");

    private MarkdownToMiniMessage() {
    }

    /**
     * Converts Markdown text to MiniMessage while preserving existing
     * MiniMessage tags verbatim.
     */
    public static String convert(String input) {
        return convert(input, true);
    }

    /**
     * Converts Markdown text to MiniMessage. Text without Markdown is returned
     * with literal MiniMessage-significant characters escaped, while existing
     * MiniMessage tags are kept readable when {@code preserveMiniMessageTags}
     * is true. When it is false, raw MiniMessage tags in the input are escaped
     * and rendered literally; only tags produced by the Markdown conversion
     * remain active.
     */
    public static String convert(String input, boolean preserveMiniMessageTags) {
        if (input == null || input.isEmpty()) return "";
        String normalized = input.replace("\r\n", "\n").replace('\r', '\n');
        String[] lines = normalized.split("\n", -1);
        StringBuilder out = new StringBuilder(normalized.length() + 32);
        boolean first = true;
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            if (!first) out.append('\n');
            first = false;
            if (FENCE.matcher(line).matches()) {
                int close = i + 1;
                while (close < lines.length && !FENCE.matcher(lines[close]).matches()) close++;
                out.append(CODE_COLOR);
                for (int c = i + 1; c < close; c++) {
                    if (c > i + 1) out.append('\n');
                    out.append(escapeMiniMessage(lines[c]));
                }
                out.append(CODE_CLOSE);
                i = close;
                continue;
            }
            if (isTableStart(lines, i)) {
                out.append(joinCells(lines[i], true, preserveMiniMessageTags));
                int row = i + 2;
                while (row < lines.length && lines[row].contains("|") && !lines[row].isBlank()) {
                    out.append('\n').append(joinCells(lines[row], false, preserveMiniMessageTags));
                    row++;
                }
                i = row - 1;
                continue;
            }
            Matcher heading = HEADING.matcher(line);
            if (heading.matches()) {
                out.append(HEADING_COLOR)
                        .append(inline(heading.group(2), preserveMiniMessageTags))
                        .append(HEADING_CLOSE);
                continue;
            }
            if (HORIZONTAL_RULE.matcher(line).matches()) {
                out.append(MUTED_COLOR).append("──────────").append(MUTED_CLOSE);
                continue;
            }
            Matcher quote = QUOTE.matcher(line);
            if (quote.matches()) {
                String body = quote.group(1);
                while (body.startsWith(">")) body = body.substring(1).stripLeading();
                out.append(QUOTE_COLOR)
                        .append(inline(body, preserveMiniMessageTags))
                        .append(QUOTE_CLOSE);
                continue;
            }
            Matcher unordered = UNORDERED.matcher(line);
            if (unordered.matches()) {
                out.append(unordered.group(1))
                        .append(BULLET_COLOR).append("•").append(BULLET_CLOSE).append(' ')
                        .append(inline(unordered.group(2), preserveMiniMessageTags));
                continue;
            }
            Matcher ordered = ORDERED.matcher(line);
            if (ordered.matches()) {
                out.append(ordered.group(1))
                        .append(BULLET_COLOR).append(ordered.group(2)).append('.').append(BULLET_CLOSE)
                        .append(' ').append(inline(ordered.group(3), preserveMiniMessageTags));
                continue;
            }
            out.append(inline(line, preserveMiniMessageTags));
        }
        return out.toString();
    }

    private static boolean isTableStart(String[] lines, int index) {
        if (index + 1 >= lines.length) return false;
        String header = lines[index];
        return header.contains("|") && TABLE_SEPARATOR.matcher(lines[index + 1]).matches();
    }

    private static String joinCells(String row, boolean header, boolean preserveMiniMessageTags) {
        String trimmed = row.strip();
        if (trimmed.startsWith("|")) trimmed = trimmed.substring(1);
        if (trimmed.endsWith("|")) trimmed = trimmed.substring(0, trimmed.length() - 1);
        String[] cells = trimmed.split("\\|", -1);
        StringBuilder out = new StringBuilder();
        for (int c = 0; c < cells.length; c++) {
            if (c > 0) out.append(' ').append(MUTED_COLOR).append("|").append(MUTED_CLOSE).append(' ');
            String cell = inline(cells[c].strip(), preserveMiniMessageTags);
            if (header) out.append(HEADING_COLOR).append(cell).append(HEADING_CLOSE);
            else out.append(cell);
        }
        return out.toString();
    }

    /**
     * Converts inline Markdown on one line. Existing MiniMessage tags are
     * preserved only when {@code preserveMiniMessageTags} is true.
     */
    private static String inline(String line, boolean preserveMiniMessageTags) {
        if (line.isEmpty()) return "";
        List<String> tokens = new ArrayList<>();

        // Code spans are literal: extract them before escape and tag protection.
        String text = replaceWithTokens(CODE_SPAN, line, tokens,
                m -> CODE_COLOR + escapeMiniMessage(m.group(2)) + CODE_CLOSE);
        // Existing MiniMessage tags stay as-is when the caller allows them.
        if (preserveMiniMessageTags) {
            text = replaceWithTokens(MINI_TAG, text, tokens, m -> m.group());
        }
        // Escape everything else so raw '<' / '>' / legacy codes cannot break parsing.
        text = text.replace("\\", "\\\\")
                .replace("<", "\\<")
                .replace(">", "\\>")
                .replace("\u00A7", "");

        text = replaceSimple(LINK, text, m -> {
            String label = m.group(1);
            String url = m.group(2);
            String link = LINK_COLOR + label + LINK_CLOSE;
            if (!url.equals(label)) {
                link += " " + MUTED_COLOR + "(" + url + ")" + MUTED_CLOSE;
            }
            return link;
        });
        text = replaceSimple(BOLD_STAR, text, m -> "<bold>" + m.group(1) + "</bold>");
        text = replaceSimple(BOLD_UNDERSCORE, text, m -> "<bold>" + m.group(1) + "</bold>");
        text = replaceSimple(STRIKE, text, m -> "<strikethrough>" + m.group(1) + "</strikethrough>");
        text = replaceSimple(ITALIC_STAR, text, m -> "<italic>" + m.group(1) + "</italic>");
        text = replaceSimple(ITALIC_UNDERSCORE, text, m -> "<italic>" + m.group(1) + "</italic>");

        Matcher matcher = TOKEN.matcher(text);
        StringBuilder restored = new StringBuilder();
        while (matcher.find()) {
            int index = Integer.parseInt(matcher.group(1));
            matcher.appendReplacement(restored, Matcher.quoteReplacement(tokens.get(index)));
        }
        matcher.appendTail(restored);
        return restored.toString();
    }

    private static String replaceWithTokens(Pattern pattern, String input, List<String> tokens,
                                            java.util.function.Function<Matcher, String> replacer) {
        Matcher matcher = pattern.matcher(input);
        StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            String replacement = replacer.apply(matcher);
            int index = tokens.size();
            tokens.add(replacement);
            matcher.appendReplacement(out, Matcher.quoteReplacement(
                    "\uE000" + index + "\uE001"));
        }
        matcher.appendTail(out);
        return out.toString();
    }

    private static String replaceSimple(Pattern pattern, String input,
                                        java.util.function.Function<Matcher, String> replacer) {
        Matcher matcher = pattern.matcher(input);
        StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            matcher.appendReplacement(out, Matcher.quoteReplacement(replacer.apply(matcher)));
        }
        matcher.appendTail(out);
        return out.toString();
    }

    private static String escapeMiniMessage(String text) {
        if (text == null) return "";
        return text.replace("\\", "\\\\")
                .replace("<", "\\<")
                .replace(">", "\\>")
                .replace("\u00A7", "");
    }
}
