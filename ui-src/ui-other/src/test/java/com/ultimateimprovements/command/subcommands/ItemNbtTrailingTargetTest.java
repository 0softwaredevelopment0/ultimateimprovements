package com.ultimateimprovements.command.subcommands;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Trailing-nickname parsing: the optional player name is the last token, but
 * commands whose argument is free text must keep that token as text when a
 * nickname would leave them incomplete.
 */
class ItemNbtTrailingTargetTest {

    @Test
    @DisplayName("lore remove keeps a short list self-targeted and allows a trailing nick")
    void loreRemove() {
        // /ui item nbt lore remove 3 — index only, nothing to strip.
        assertTrue(ItemNbtSubcommand.needsTrailingText(new String[]{"nbt", "lore", "remove", "3"}));
        // /ui item nbt lore remove 3 rizer001 — complete without the nick.
        assertFalse(ItemNbtSubcommand.needsTrailingText(
                new String[]{"nbt", "lore", "remove", "3", "rizer001"}));
    }

    @Test
    @DisplayName("lore add keeps a lone word as the lore text")
    void loreAdd() {
        assertTrue(ItemNbtSubcommand.needsTrailingText(new String[]{"nbt", "lore", "add", "rizer001"}));
        assertFalse(ItemNbtSubcommand.needsTrailingText(
                new String[]{"nbt", "lore", "add", "hello", "rizer001"}));
        assertFalse(ItemNbtSubcommand.needsTrailingText(
                new String[]{"nbt", "lore", "add", "0", "hello", "rizer001"}));
    }

    @Test
    @DisplayName("single free-text commands keep the token as text")
    void singleFreeTextCommands() {
        assertTrue(ItemNbtSubcommand.needsTrailingText(new String[]{"nbt", "setname", "rizer001"}));
        assertTrue(ItemNbtSubcommand.needsTrailingText(new String[]{"nbt", "skullowner", "Notch"}));
        assertTrue(ItemNbtSubcommand.needsTrailingText(new String[]{"nbt", "bookauthor", "Notch"}));
        assertFalse(ItemNbtSubcommand.needsTrailingText(
                new String[]{"nbt", "setname", "Hello", "rizer001"}));
    }

    @Test
    @DisplayName("keyword arguments are never treated as required text")
    void keywordArguments() {
        assertFalse(ItemNbtSubcommand.needsTrailingText(
                new String[]{"nbt", "unbreakable", "true", "rizer001"}));
        assertFalse(ItemNbtSubcommand.needsTrailingText(new String[]{"nbt", "food", "info"}));
    }
}
