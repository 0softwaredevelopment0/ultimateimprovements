package com.ultimateimprovements.command.subcommands;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Trailing argument parsing for {@code /ui item nbt}: the optional nickname is
 * the last token, the slot the one after it, and structured subcommands only
 * accept them beyond their minimum token count.
 */
class ItemNbtTrailingTargetTest {

    @Test
    @DisplayName("minimum token counts follow each subcommand's shortest form")
    void minimumArgumentCounts() {
        assertEquals(3, ItemNbtSubcommand.minArgs(new String[]{"nbt", "unbreakable", "true"}));
        assertEquals(4, ItemNbtSubcommand.minArgs(new String[]{"nbt", "lore", "remove", "3"}));
        assertEquals(5, ItemNbtSubcommand.minArgs(new String[]{"nbt", "lore", "set", "0", "x"}));
        assertEquals(5, ItemNbtSubcommand.minArgs(new String[]{"nbt", "color", "0", "0", "0"}));
        assertEquals(6, ItemNbtSubcommand.minArgs(new String[]{"nbt", "banner", "add", "0", "p", "red"}));
        assertEquals(7, ItemNbtSubcommand.minArgs(new String[]{"nbt", "food", "addeffect", "speed", "1", "1", "true"}));
        assertEquals(6, ItemNbtSubcommand.minArgs(new String[]{"nbt", "potdecorations", "a", "b", "c", "d"}));
        assertEquals(3, ItemNbtSubcommand.minArgs(new String[]{"nbt", "food", "info"}));
    }

    @Test
    @DisplayName("a trailing slot is only recognised beyond the required arguments")
    void trailingSlot() {
        // /ui item nbt lore remove 3 mainhand — extra token, so a slot.
        assertEquals("mainhand", ItemNbtSubcommand.trailingSlot(
                new String[]{"nbt", "lore", "remove", "3", "mainhand"}));
        // /ui item nbt food info mainhand — extra token, so a slot.
        assertEquals("mainhand", ItemNbtSubcommand.trailingSlot(
                new String[]{"nbt", "food", "info", "mainhand"}));
        // /ui item nbt hide all — "all" is the required flag, not a slot.
        assertNull(ItemNbtSubcommand.trailingSlot(new String[]{"nbt", "hide", "all"}));
        // Quoted text is never a slot.
        assertNull(ItemNbtSubcommand.trailingSlot(
                new String[]{"nbt", "setname", "hello", "\"mainhand\""}));
    }

    @Test
    @DisplayName("only nickname-shaped tokens can produce a not-found reply")
    void nicknameShape() {
        assertTrue(ItemNbtSubcommand.looksLikeName("rizer001"));
        assertTrue(ItemNbtSubcommand.looksLikeName("Notch_99"));
        assertFalse(ItemNbtSubcommand.looksLikeName("16"));
        assertFalse(ItemNbtSubcommand.looksLikeName("100"));
        assertFalse(ItemNbtSubcommand.looksLikeName("true"));
        assertFalse(ItemNbtSubcommand.looksLikeName("minecraft:mainhand"));
        assertFalse(ItemNbtSubcommand.looksLikeName("a"));
    }

    @Test
    @DisplayName("free-text subcommands keep extra words as text")
    void freeTextSubcommands() {
        assertTrue(ItemNbtSubcommand.isFreeText(new String[]{"nbt", "setname", "a", "b"}));
        assertTrue(ItemNbtSubcommand.isFreeText(new String[]{"nbt", "lore", "add", "a", "b"}));
        assertTrue(ItemNbtSubcommand.isFreeText(new String[]{"nbt", "skullowner", "Notch"}));
        assertTrue(ItemNbtSubcommand.isFreeText(new String[]{"nbt", "repairable", "add", "stone"}));
        assertFalse(ItemNbtSubcommand.isFreeText(new String[]{"nbt", "unbreakable", "true"}));
        assertFalse(ItemNbtSubcommand.isFreeText(new String[]{"nbt", "lore", "remove", "3"}));
    }
}
