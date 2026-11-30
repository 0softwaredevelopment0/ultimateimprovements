package com.ultimateimprovements.command.subcommands;

import com.ultimateimprovements.whitelist.TimedAccessLists.AccessList;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ListStatusCommandTest {

    @Test
    @DisplayName("'all' returns the whitelist and the blacklist")
    void allReturnsBothLists() {
        assertEquals(List.of(AccessList.WHITELIST, AccessList.BLACKLIST),
                ListStatusCommand.parseLists("all"));
    }

    @Test
    @DisplayName("single-list scopes select exactly one list")
    void singleListScopes() {
        assertEquals(List.of(AccessList.WHITELIST), ListStatusCommand.parseLists("whitelist"));
        assertEquals(List.of(AccessList.BLACKLIST), ListStatusCommand.parseLists("blacklist"));
        assertEquals(List.of(AccessList.WHITELIST), ListStatusCommand.parseLists("WL"));
        assertEquals(List.of(AccessList.BLACKLIST), ListStatusCommand.parseLists("Black"));
    }

    @Test
    @DisplayName("unknown scopes are rejected")
    void unknownScope() {
        assertNull(ListStatusCommand.parseLists("opwhitelist"));
        assertNull(ListStatusCommand.parseLists(""));
    }

    @Test
    @DisplayName("OP scopes select the operator lists, not the plain ones")
    void opScopes() {
        assertEquals(List.of(AccessList.OPWHITELIST, AccessList.OPBLACKLIST),
                ListStatusCommand.parseOpLists("all"));
        assertEquals(List.of(AccessList.OPWHITELIST), ListStatusCommand.parseOpLists("opwhitelist"));
        assertEquals(List.of(AccessList.OPBLACKLIST), ListStatusCommand.parseOpLists("opblacklist"));
        assertEquals(List.of(AccessList.OPBLACKLIST), ListStatusCommand.parseOpLists("blacklist"));
        assertNull(ListStatusCommand.parseOpLists("whitelist.other"));
        assertNull(ListStatusCommand.parseOpLists(""));
    }
}
