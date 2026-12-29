package com.ultimateimprovements.ai;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class ToolCallKeyTest {

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    @Test
    @DisplayName("Same arguments in a different member order produce the same key")
    void memberOrderDoesNotMatter() {
        String a = ToolCallKey.of("read_chat", json("{\"mode\":\"last\",\"limit\":20}"));
        String b = ToolCallKey.of("read_chat", json("{\"limit\":20,\"mode\":\"last\"}"));
        assertEquals(a, b);
    }

    @Test
    @DisplayName("Nested object member order does not matter")
    void nestedMemberOrderDoesNotMatter() {
        String a = ToolCallKey.of("t", json("{\"a\":{\"x\":1,\"y\":2},\"b\":3}"));
        String b = ToolCallKey.of("t", json("{\"b\":3,\"a\":{\"y\":2,\"x\":1}}"));
        assertEquals(a, b);
    }

    @Test
    @DisplayName("Numbers are compared by value and null members are ignored")
    void numbersAndNullsAreNormalized() {
        assertEquals(
                ToolCallKey.of("t", json("{\"n\":50}")),
                ToolCallKey.of("t", json("{\"n\":50.0}")));
        assertEquals(
                ToolCallKey.of("t", json("{\"a\":1}")),
                ToolCallKey.of("t", json("{\"a\":1,\"b\":null}")));
    }

    @Test
    @DisplayName("Different arguments, array order and tool names produce different keys")
    void differencesAreKept() {
        assertNotEquals(
                ToolCallKey.of("t", json("{\"a\":1}")),
                ToolCallKey.of("t", json("{\"a\":2}")));
        assertNotEquals(
                ToolCallKey.of("t", json("{\"a\":[1,2]}")),
                ToolCallKey.of("t", json("{\"a\":[2,1]}")));
        assertNotEquals(
                ToolCallKey.of("t1", json("{}")),
                ToolCallKey.of("t2", json("{}")));
    }
}
