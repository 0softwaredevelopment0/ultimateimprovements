package com.ultimateimprovements.ai;

import com.ultimateimprovements.util.MarkdownToMiniMessage;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MarkdownToMiniMessageTest {

    @Test
    @DisplayName("Plain text without tags stays unchanged")
    void plainText() {
        assertEquals("hello world", MarkdownToMiniMessage.convert("hello world"));
    }

    @Test
    @DisplayName("Existing MiniMessage tags are preserved")
    void preservesMiniMessage() {
        assertEquals("<red>hello</red>", MarkdownToMiniMessage.convert("<red>hello</red>"));
        assertEquals("<gradient:#ff0000:#00ff00>hi</gradient>",
                MarkdownToMiniMessage.convert("<gradient:#ff0000:#00ff00>hi</gradient>"));
        assertEquals("<red><bold>bold</bold></red>",
                MarkdownToMiniMessage.convert("<red>**bold**</red>"));
    }

    @Test
    @DisplayName("Inline Markdown becomes MiniMessage")
    void inlineMarkdown() {
        assertEquals("<bold>bold</bold>", MarkdownToMiniMessage.convert("**bold**"));
        assertEquals("<italic>italic</italic>", MarkdownToMiniMessage.convert("*italic*"));
        assertEquals("<strikethrough>gone</strikethrough>", MarkdownToMiniMessage.convert("~~gone~~"));
        assertEquals("<gray>code</gray>", MarkdownToMiniMessage.convert("`code`"));
        assertEquals("snake_case_name", MarkdownToMiniMessage.convert("snake_case_name"));
    }

    @Test
    @DisplayName("Links render label and URL")
    void links() {
        assertEquals("<aqua><underlined>site</underlined></aqua> <dark_gray>(https://example.com)</dark_gray>",
                MarkdownToMiniMessage.convert("[site](https://example.com)"));
    }

    @Test
    @DisplayName("Block Markdown is converted line by line")
    void blocks() {
        assertEquals("<bold>Title</bold>", MarkdownToMiniMessage.convert("# Title"));
        assertEquals("<gold>•</gold> item", MarkdownToMiniMessage.convert("- item"));
        assertEquals("<gold>1.</gold> first", MarkdownToMiniMessage.convert("1. first"));
        assertEquals("<gray><italic>quoted</italic></gray>", MarkdownToMiniMessage.convert("> quoted"));
        assertEquals("<dark_gray>──────────</dark_gray>", MarkdownToMiniMessage.convert("---"));
    }

    @Test
    @DisplayName("Fenced code blocks are literal and colored gray")
    void fencedCode() {
        String input = "```\n<red>x</red>\n**not bold**\n```";
        String expected = "<gray>\\<red\\>x\\</red\\>\n**not bold**</gray>";
        assertEquals(expected, MarkdownToMiniMessage.convert(input));
    }

    @Test
    @DisplayName("Code spans escape tags instead of rendering them")
    void codeSpanEscapesTags() {
        assertEquals("<gray>\\<red\\>x\\</red\\></gray>",
                MarkdownToMiniMessage.convert("`<red>x</red>`"));
    }

    @Test
    @DisplayName("Tables become pipe-joined rows with a bold header")
    void tables() {
        String input = "| Name | Value |\n| --- | --- |\n| TPS | 20 |";
        String converted = MarkdownToMiniMessage.convert(input);
        assertTrue(converted.startsWith("<bold>Name</bold> <dark_gray>|</dark_gray> <bold>Value</bold>"), converted);
        assertTrue(converted.contains("TPS <dark_gray>|</dark_gray> 20"), converted);
        assertFalse(converted.contains("---"), converted);
    }

    @Test
    @DisplayName("Stray angle brackets and legacy codes are escaped")
    void escapesUnsafeText() {
        assertEquals("a \\< b \\> c", MarkdownToMiniMessage.convert("a < b > c"));
        assertEquals("no legacy", MarkdownToMiniMessage.convert("\u00A7no legacy"));
    }

    @Test
    @DisplayName("Raw MiniMessage tags are escaped when tag preservation is disabled")
    void escapesRawTagsWhenPreservationDisabled() {
        assertEquals("\\<red\\>hello\\</red\\>",
                MarkdownToMiniMessage.convert("<red>hello</red>", false));
        assertEquals("\\<red\\><bold>bold</bold>\\</red\\>",
                MarkdownToMiniMessage.convert("<red>**bold**</red>", false));
        assertEquals("\\<newline\\>",
                MarkdownToMiniMessage.convert("<newline>", false));
    }
}
