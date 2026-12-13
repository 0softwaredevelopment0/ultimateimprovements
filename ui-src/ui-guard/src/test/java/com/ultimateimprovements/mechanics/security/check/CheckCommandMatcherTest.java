package com.ultimateimprovements.mechanics.security.check;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Matching of the frozen-player command allow-list ({@code check.command_whitelist}).
 */
class CheckCommandMatcherTest {

    private static final List<String> DEFAULT = List.of("ui chatchnl *");

    @Test
    @DisplayName("The default entry allows /ui chatchnl and every subcommand")
    void defaultAllowsChatChannels() {
        assertTrue(CheckCommandMatcher.matches("/ui chatchnl check", DEFAULT));
        assertTrue(CheckCommandMatcher.matches("/ui chatchnl", DEFAULT));
        assertTrue(CheckCommandMatcher.matches("/ui chatchnl private Alex", DEFAULT));
        assertTrue(CheckCommandMatcher.matches("ui chatchnl global", DEFAULT));
        assertTrue(CheckCommandMatcher.matches("  /UI   CHATCHNL   check  ", DEFAULT));
    }

    @Test
    @DisplayName("The /ultimateimprovements alias and the plugin namespace match /ui")
    void normalizesAliases() {
        assertTrue(CheckCommandMatcher.matches("/ultimateimprovements chatchnl check", DEFAULT));
        assertTrue(CheckCommandMatcher.matches("/ultimateimprovements:ui chatchnl check", DEFAULT));
        assertTrue(CheckCommandMatcher.matches("/ui:ui chatchnl check", DEFAULT));
    }

    @Test
    @DisplayName("Other commands stay blocked")
    void blocksEverythingElse() {
        assertFalse(CheckCommandMatcher.matches("/ui uncheck Alex", DEFAULT));
        assertFalse(CheckCommandMatcher.matches("/ui check Alex", DEFAULT));
        assertFalse(CheckCommandMatcher.matches("/gamemode creative", DEFAULT));
        assertFalse(CheckCommandMatcher.matches("/chatchnl check", DEFAULT));
        assertFalse(CheckCommandMatcher.matches("", DEFAULT));
        assertFalse(CheckCommandMatcher.matches(null, DEFAULT));
    }

    @Test
    @DisplayName("A wildcard matches zero or more tokens; exact entries match exactly")
    void wildcardAndExactEntries() {
        List<String> mixed = List.of("ui chatchnl *", "spawn");
        assertTrue(CheckCommandMatcher.matches("/ui chatchnl", mixed));
        assertTrue(CheckCommandMatcher.matches("/ui chatchnl private Alex", mixed));
        assertTrue(CheckCommandMatcher.matches("/spawn", mixed));
        assertFalse(CheckCommandMatcher.matches("/spawn world", mixed));
    }

    @Test
    @DisplayName("An empty allow-list blocks every command")
    void emptyWhitelistBlocksAll() {
        assertFalse(CheckCommandMatcher.matches("/ui chatchnl check", List.of()));
        assertFalse(CheckCommandMatcher.matches("/ui chatchnl check", null));
    }
}
