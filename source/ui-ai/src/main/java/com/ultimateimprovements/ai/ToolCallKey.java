package com.ultimateimprovements.ai;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Builds the key used to detect repeated identical tool calls.
 * <p>
 * Arguments are canonicalized before comparison: object members are sorted by
 * name, null members are dropped, numbers are normalized ({@code 50} and
 * {@code 50.0} match) and array order is preserved. Without this, the same
 * call with the same arguments in a different JSON member order is counted as
 * a new call and the repeated-call warning never reaches the model.
 */
final class ToolCallKey {

    private ToolCallKey() {}

    static String of(String name, JsonObject arguments) {
        return (name == null ? "" : name) + "|" + canonical(arguments);
    }

    private static String canonical(JsonElement element) {
        if (element == null || element.isJsonNull()) return "null";
        if (element.isJsonObject()) {
            JsonObject object = element.getAsJsonObject();
            List<String> keys = new ArrayList<>(object.keySet());
            Collections.sort(keys);
            StringBuilder out = new StringBuilder("{");
            boolean first = true;
            for (String key : keys) {
                JsonElement value = object.get(key);
                if (value == null || value.isJsonNull()) continue;
                if (!first) out.append(',');
                first = false;
                out.append(new JsonPrimitive(key)).append(':').append(canonical(value));
            }
            return out.append('}').toString();
        }
        if (element.isJsonArray()) {
            JsonArray array = element.getAsJsonArray();
            StringBuilder out = new StringBuilder("[");
            for (int i = 0; i < array.size(); i++) {
                if (i > 0) out.append(',');
                out.append(canonical(array.get(i)));
            }
            return out.append(']').toString();
        }
        JsonPrimitive primitive = element.getAsJsonPrimitive();
        if (primitive.isNumber()) {
            try {
                return "n:" + new BigDecimal(primitive.getAsString()).stripTrailingZeros().toPlainString();
            } catch (NumberFormatException ignored) {
                return "n:" + primitive.getAsString();
            }
        }
        if (primitive.isBoolean()) return primitive.getAsBoolean() ? "true" : "false";
        return new JsonPrimitive(primitive.getAsString()).toString();
    }
}
