package com.ultimateimprovements.mechanics.security.codepanel;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Normalisation of the commands bound to a code-panel key: a leading slash is
 * stripped (Brigadier dispatch returns false for it) and the player
 * placeholders are substituted.
 */
class CodePanelCommandTest {

    private static final String STEVE = "Steve";

    @Test
    @DisplayName("A leading slash is stripped, including repeated slashes and surrounding spaces")
    void stripsLeadingSlash() {
        assertEquals("give Steve diamond 1",
                CodePanelDialogHandler.normalizeCommand("  /give $entity diamond 1  ", STEVE));
        assertEquals("say hi",
                CodePanelDialogHandler.normalizeCommand("//say hi", STEVE));
        assertEquals("tp Steve 0 100 0",
                CodePanelDialogHandler.normalizeCommand("tp $entity 0 100 0", STEVE));
    }

    @Test
    @DisplayName("Grouping parentheses left by old key storage are removed")
    void stripsWrappingParentheses() {
        assertEquals("say hi", CodePanelDialogHandler.normalizeCommand("(say hi)", STEVE));
        assertEquals("say (hi)", CodePanelDialogHandler.normalizeCommand("say (hi)", STEVE));
        assertEquals("give Steve diamond 1",
                CodePanelDialogHandler.normalizeCommand("(/give $entity diamond 1)", STEVE));
    }

    @Test
    @DisplayName("Every supported player placeholder is replaced")
    void replacesPlaceholders() {
        assertEquals("give Steve diamond", CodePanelDialogHandler.normalizeCommand("give $entity diamond", STEVE));
        assertEquals("give Steve diamond", CodePanelDialogHandler.normalizeCommand("give %entity% diamond", STEVE));
        assertEquals("give Steve diamond", CodePanelDialogHandler.normalizeCommand("give $player diamond", STEVE));
        assertEquals("give Steve diamond", CodePanelDialogHandler.normalizeCommand("give %player% diamond", STEVE));
        assertEquals("give Steve diamond", CodePanelDialogHandler.normalizeCommand("give {entity} diamond", STEVE));
        assertEquals("give Steve diamond", CodePanelDialogHandler.normalizeCommand("give {player} diamond", STEVE));
    }

    @Test
    @DisplayName("Blank commands and standalone slashes produce no command")
    void dropsEmptyCommands() {
        assertEquals("", CodePanelDialogHandler.normalizeCommand("", STEVE));
        assertEquals("", CodePanelDialogHandler.normalizeCommand("   ", STEVE));
        assertEquals("", CodePanelDialogHandler.normalizeCommand("/", STEVE));
        assertEquals("", CodePanelDialogHandler.normalizeCommand("/   ", STEVE));
        assertEquals("", CodePanelDialogHandler.normalizeCommand(null, STEVE));
    }
}
