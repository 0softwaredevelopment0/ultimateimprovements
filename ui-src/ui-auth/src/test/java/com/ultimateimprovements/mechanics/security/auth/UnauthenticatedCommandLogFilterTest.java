package com.ultimateimprovements.mechanics.security.auth;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Guards the player-name extraction used by
 * {@link UnauthenticatedCommandLogFilter}: only vanilla "issued server command"
 * lines may be attributed to a player, everything else must stay visible.
 */
class UnauthenticatedCommandLogFilterTest {

    private static String player(String line) {
        return UnauthenticatedCommandLogFilter.playerNameFromCommandLog(line);
    }

    @Test
    void extractsPlayerFromCommandLog() {
        assertEquals("Steve", player("Steve issued server command: /msg Alex hello there"));
        assertEquals("Steve", player("Steve issued server command: /ui auth login"));
        assertEquals("Steve", player("Steve issued server command: /minecraft:list"));
        assertEquals("Alex", player("Alex issued server command: /"));
    }

    @Test
    void keepsPlayerNamesWithSpaces() {
        assertEquals("Some Bedrock Player",
                player("Some Bedrock Player issued server command: /spawn"));
    }

    @Test
    void ignoresNonCommandLogLines() {
        assertNull(player(null));
        assertNull(player("<Steve> use /msg Alex to talk"));
        assertNull(player("Steve issued server command: msg without slash"));
        assertNull(player("Server issued server command without slash"));
        assertNull(player("Steve joined the game"));
        assertNull(player(""));
    }
}
