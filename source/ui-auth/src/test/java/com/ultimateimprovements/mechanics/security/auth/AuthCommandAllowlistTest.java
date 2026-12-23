package com.ultimateimprovements.mechanics.security.auth;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Shared pre-login command allow-list (execution and console-log gates). */
class AuthCommandAllowlistTest {

    @Test
    void allowsAuthDialogCommands() {
        assertTrue(AuthCommandAllowlist.isAllowed("/ui auth"));
        assertTrue(AuthCommandAllowlist.isAllowed("/ui auth login"));
        assertTrue(AuthCommandAllowlist.isAllowed("/ui auth login extra"));
        assertTrue(AuthCommandAllowlist.isAllowed("  /UI AUTH LOGIN  "));
        assertTrue(AuthCommandAllowlist.isAllowed("/ui auth whitelist"));
        assertTrue(AuthCommandAllowlist.isAllowed("/ui auth whitelist 2"));
        assertTrue(AuthCommandAllowlist.isAllowed("  /UI AUTH WHITELIST 1 "));
    }

    @Test
    void blocksEverythingElse() {
        assertFalse(AuthCommandAllowlist.isAllowed(null));
        assertFalse(AuthCommandAllowlist.isAllowed(""));
        assertFalse(AuthCommandAllowlist.isAllowed("/ui auth logout"));
        assertFalse(AuthCommandAllowlist.isAllowed("/ui authlogin"));
        assertFalse(AuthCommandAllowlist.isAllowed("/spawn"));
        assertFalse(AuthCommandAllowlist.isAllowed("ui auth"));
    }
}
