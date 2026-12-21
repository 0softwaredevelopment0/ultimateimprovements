package com.ultimateimprovements.punish;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Guards the player/command extraction and hide decision used by
 * {@link BlockedCommandLogFilter}: only vanilla "issued server command" lines
 * are attributed to a player, and commands of blocked players are hidden.
 */
class BlockedCommandLogFilterTest {

    @Test
    void extractsPlayerFromCommandLog() {
        assertEquals("Steve",
                BlockedCommandLogFilter.playerNameFromCommandLog(
                        "Steve issued server command: /msg Alex hello there"));
        assertEquals("Some Bedrock Player",
                BlockedCommandLogFilter.playerNameFromCommandLog(
                        "Some Bedrock Player issued server command: /spawn"));
    }

    @Test
    void extractsCommandFromCommandLog() {
        assertEquals("/spawn",
                BlockedCommandLogFilter.commandFromCommandLog(
                        "Steve issued server command: /spawn"));
    }

    @Test
    void ignoresNonCommandLogLines() {
        assertNull(BlockedCommandLogFilter.playerNameFromCommandLog(null));
        assertNull(BlockedCommandLogFilter.playerNameFromCommandLog(
                "<Steve> use /msg Alex to talk"));
        assertNull(BlockedCommandLogFilter.playerNameFromCommandLog(
                "Steve joined the game"));
        assertNull(BlockedCommandLogFilter.commandFromCommandLog(
                "Steve issued server command: msg without slash"));
    }

    @Test
    void hidesCommandsOfBlockedPlayers() {
        assertTrue(BlockedCommandLogFilter.shouldHide(
                "Steve issued server command: /spawn", true));
        assertTrue(BlockedCommandLogFilter.shouldHide(
                "Steve issued server command: /ui punish block Alex", true));
    }

    @Test
    void keepsCommandsOfUnblockedPlayersAndOtherLines() {
        assertFalse(BlockedCommandLogFilter.shouldHide(
                "Steve issued server command: /spawn", false));
        assertFalse(BlockedCommandLogFilter.shouldHide(
                "Steve joined the game", true));
    }
}
