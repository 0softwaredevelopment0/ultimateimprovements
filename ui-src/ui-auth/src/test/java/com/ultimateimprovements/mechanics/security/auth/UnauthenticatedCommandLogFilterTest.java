package com.ultimateimprovements.mechanics.security.auth;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Guards the player/command extraction and the allow-list exception used by
 * {@link UnauthenticatedCommandLogFilter}: only vanilla "issued server command"
 * lines are attributed to a player, and pre-login allow-listed auth commands
 * stay in the log while every other command of a pending-auth player is hidden.
 */
class UnauthenticatedCommandLogFilterTest {

    private static String player(String line) {
        return UnauthenticatedCommandLogFilter.playerNameFromCommandLog(line);
    }

    private static String command(String line) {
        return UnauthenticatedCommandLogFilter.commandFromCommandLog(line);
    }

    @Test
    void extractsPlayerFromCommandLog() {
        assertEquals("Steve", player("Steve issued server command: /msg Alex hello there"));
        assertEquals("Alex", player("Alex issued server command: /"));
        assertEquals("Steve", player("Steve issued server command: /minecraft:list"));
    }

    @Test
    void keepsPlayerNamesWithSpaces() {
        assertEquals("Some Bedrock Player",
                player("Some Bedrock Player issued server command: /spawn"));
    }

    @Test
    void extractsCommandFromCommandLog() {
        assertEquals("/msg Alex hello there",
                command("Steve issued server command: /msg Alex hello there"));
        assertEquals("/ui auth login", command("Steve issued server command: /ui auth login"));
    }

    @Test
    void ignoresNonCommandLogLines() {
        assertNull(player(null));
        assertNull(player("<Steve> use /msg Alex to talk"));
        assertNull(player("Steve issued server command: msg without slash"));
        assertNull(player("Server issued server command without slash"));
        assertNull(player("Steve joined the game"));
        assertNull(player(""));
        assertNull(command("Steve joined the game"));
    }

    @Test
    void hidesBlockedCommandsOfPendingAuthPlayers() {
        assertTrue(UnauthenticatedCommandLogFilter.shouldHide(
                "Steve issued server command: /spawn", true));
        assertTrue(UnauthenticatedCommandLogFilter.shouldHide(
                "Steve issued server command: /ui auth logout", true));
        assertTrue(UnauthenticatedCommandLogFilter.shouldHide(
                "Steve issued server command: /ui auth log", true));
        assertTrue(UnauthenticatedCommandLogFilter.shouldHide(
                "Steve issued server command: /ui authlogin", true));
    }

    @Test
    void keepsAllowListedAuthCommandsInTheLog() {
        assertFalse(UnauthenticatedCommandLogFilter.shouldHide(
                "Steve issued server command: /ui auth", true));
        assertFalse(UnauthenticatedCommandLogFilter.shouldHide(
                "Steve issued server command: /ui auth login", true));
        assertFalse(UnauthenticatedCommandLogFilter.shouldHide(
                "Steve issued server command: /UI AUTH LOGIN", true));
        assertFalse(UnauthenticatedCommandLogFilter.shouldHide(
                "Steve issued server command: /ui auth whitelist 2", true));
    }

    @Test
    void neverHidesAuthenticatedPlayers() {
        assertFalse(UnauthenticatedCommandLogFilter.shouldHide(
                "Steve issued server command: /spawn", false));
    }
}
