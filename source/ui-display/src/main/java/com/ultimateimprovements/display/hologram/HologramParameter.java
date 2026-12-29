package com.ultimateimprovements.display.hologram;

import org.bukkit.Color;
import org.bukkit.entity.Display;
import org.bukkit.entity.TextDisplay;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Editable {@link TextDisplay} parameters exposed through
 * {@code /ui holograms modify <name> parameters <parameter> <set|reset> <value>}.
 * <p>
 * Every parameter has a canonical string value, a default (used by
 * {@code reset}, a {@code null} default means "no override / vanilla" such as
 * {@code brightness}) and a list of suggested values for tab completion.
 */
public enum HologramParameter {

    BILLBOARD("billboard", "center",
            "How the text faces viewers: center, vertical, horizontal, fixed",
            List.of("center", "vertical", "horizontal", "fixed"),
            HologramParameter::validBillboard,
            (display, value) -> display.setBillboard(Display.Billboard.valueOf(value.toUpperCase(Locale.ROOT)))),

    ALIGNMENT("alignment", "center",
            "Text alignment: left, center, right",
            List.of("left", "center", "right"),
            HologramParameter::validAlignment,
            (display, value) -> display.setAlignment(
                    TextDisplay.TextAlignment.valueOf(value.toUpperCase(Locale.ROOT)))),

    SEE_THROUGH("see_through", "false",
            "Render the text through blocks: true, false",
            List.of("true", "false"),
            HologramParameter::validBoolean,
            (display, value) -> display.setSeeThrough(Boolean.parseBoolean(value))),

    SHADOWED("shadowed", "false",
            "Text drop shadow: true, false",
            List.of("true", "false"),
            HologramParameter::validBoolean,
            (display, value) -> display.setShadowed(Boolean.parseBoolean(value))),

    TEXT_OPACITY("text_opacity", "255",
            "Text opacity 0-255 (lower = more transparent)",
            List.of("255", "200", "150", "100", "50", "0"),
            input -> validInt(input, 0, 255),
            (display, value) -> display.setTextOpacity((byte) Integer.parseInt(value))),

    BACKGROUND("background", "#00000000",
            "Background colour in ARGB hex (#AARRGGBB or #RRGGBB) or 'transparent'",
            List.of("transparent", "#00000000", "#40000000", "#80000000", "#80FFFFFF"),
            HologramParameter::validBackground,
            HologramParameter::applyBackground),

    LINE_WIDTH("line_width", "200",
            "Wrap width in pixels (1-4096)",
            List.of("200", "120", "240", "320"),
            input -> validInt(input, 1, 4096),
            (display, value) -> display.setLineWidth(Integer.parseInt(value))),

    VIEW_RANGE("view_range", "1.0",
            "Visible distance multiplier (0.01-10)",
            List.of("1.0", "0.5", "2.0", "4.0"),
            input -> validDouble(input, 0.01, 10.0),
            (display, value) -> display.setViewRange(Float.parseFloat(value))),

    BRIGHTNESS("brightness", null,
            "Light override as <block>,<sky> 0-15 (or one value for both); reset = world light",
            List.of("15,15", "15,0", "0,15", "0,0"),
            HologramParameter::validBrightness,
            HologramParameter::applyBrightness),

    SCALE("scale", "1.0",
            "Text scale (0.05-10)",
            List.of("1.0", "0.5", "2.0", "0.75"),
            input -> validDouble(input, 0.05, 10.0),
            (display, value) -> {
                float scale = Float.parseFloat(value);
                display.setTransformation(new Transformation(
                        new Vector3f(0f, 0f, 0f),
                        new Quaternionf(),
                        new Vector3f(scale, scale, scale),
                        new Quaternionf()));
            }),

    SHADOW_RADIUS("shadow_radius", "0.0",
            "Shadow radius (0-64)",
            List.of("0.0", "0.25", "1.0"),
            input -> validDouble(input, 0.0, 64.0),
            (display, value) -> display.setShadowRadius(Float.parseFloat(value))),

    SHADOW_STRENGTH("shadow_strength", "1.0",
            "Shadow strength (0-1)",
            List.of("1.0", "0.75", "0.5", "0.0"),
            input -> validDouble(input, 0.0, 1.0),
            (display, value) -> display.setShadowStrength(Float.parseFloat(value)));

    @FunctionalInterface
    private interface Validator {
        /** Returns the canonical value, or {@code null} when the input is invalid. */
        String validate(String input);
    }

    @FunctionalInterface
    private interface Applier {
        void apply(TextDisplay display, String value);
    }

    private final String key;
    private final String defaultValue;
    private final String description;
    private final List<String> suggestions;
    private final Validator validator;
    private final Applier applier;

    HologramParameter(String key, String defaultValue, String description,
                      List<String> suggestions, Validator validator, Applier applier) {
        this.key = key;
        this.defaultValue = defaultValue;
        this.description = description;
        this.suggestions = suggestions;
        this.validator = validator;
        this.applier = applier;
    }

    public String key() { return key; }
    public String defaultValue() { return defaultValue; }
    public String description() { return description; }
    public List<String> suggestions() { return suggestions; }

    /** Validates and canonicalises a raw value; {@code null} when invalid. */
    public String validate(String input) {
        if (input == null) return null;
        return validator.validate(input.trim());
    }

    /** Applies the effective value to the text display. {@code null} means "use default". */
    public void apply(TextDisplay display, String value) {
        String effective = value != null ? value : defaultValue;
        if (effective == null) {
            if (this == BRIGHTNESS) display.setBrightness(null);
            return;
        }
        applier.apply(display, effective);
    }

    /** Effective value for the hologram: explicit override or default (may be null). */
    public String effective(Map<String, String> overrides) {
        String value = overrides.get(key);
        return value != null ? value : defaultValue;
    }

    /** Finds a parameter by its key (case-insensitive). */
    public static HologramParameter byKey(String key) {
        if (key == null) return null;
        String lower = key.toLowerCase(Locale.ROOT);
        for (HologramParameter parameter : values()) {
            if (parameter.key.equals(lower)) return parameter;
        }
        return null;
    }

    public static List<String> keys() {
        List<String> out = new ArrayList<>(values().length);
        for (HologramParameter parameter : values()) out.add(parameter.key);
        return out;
    }

    /** Compact list of all parameter names for usage/overview output. */
    public static String allKeysText() {
        return String.join(", ", keys());
    }

    // =========================
    // VALIDATORS
    // =========================

    private static String validBillboard(String input) {
        String value = input.toLowerCase(Locale.ROOT);
        return switch (value) {
            case "center", "vertical", "horizontal", "fixed" -> value;
            default -> null;
        };
    }

    private static String validAlignment(String input) {
        String value = input.toLowerCase(Locale.ROOT);
        return switch (value) {
            case "left", "center", "right" -> value;
            default -> null;
        };
    }

    private static String validBoolean(String input) {
        String value = input.toLowerCase(Locale.ROOT);
        if (value.equals("true") || value.equals("false")) return value;
        return null;
    }

    private static String validInt(String input, int min, int max) {
        try {
            int value = Integer.parseInt(input.trim());
            if (value < min || value > max) return null;
            return Integer.toString(value);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String validDouble(String input, double min, double max) {
        try {
            double value = Double.parseDouble(input.trim());
            if (Double.isNaN(value) || Double.isInfinite(value)) return null;
            if (value < min || value > max) return null;
            return Double.toString(value);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String validBackground(String input) {
        String raw = input.trim();
        if (raw.equalsIgnoreCase("transparent") || raw.equalsIgnoreCase("none")) {
            return "#00000000";
        }
        String hex = raw.startsWith("#") ? raw.substring(1) : raw;
        if (hex.isEmpty() || hex.length() > 8) return null;
        for (int i = 0; i < hex.length(); i++) {
            if (Character.digit(hex.charAt(i), 16) < 0) return null;
        }
        try {
            long value;
            if (hex.length() == 6) {
                value = 0xFF000000L | Long.parseLong(hex, 16);
            } else if (hex.length() == 8) {
                value = Long.parseLong(hex, 16);
            } else {
                return null;
            }
            return String.format(Locale.ROOT, "#%08X", value & 0xFFFFFFFFL);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String validBrightness(String input) {
        String[] parts = input.trim().split(",");
        int block;
        int sky;
        try {
            if (parts.length == 1) {
                block = sky = Integer.parseInt(parts[0].trim());
            } else if (parts.length == 2) {
                block = Integer.parseInt(parts[0].trim());
                sky = Integer.parseInt(parts[1].trim());
            } else {
                return null;
            }
        } catch (NumberFormatException e) {
            return null;
        }
        if (block < 0 || block > 15 || sky < 0 || sky > 15) return null;
        return block + "," + sky;
    }

    // =========================
    // APPLIERS
    // =========================

    private static void applyBackground(TextDisplay display, String value) {
        String hex = value.startsWith("#") ? value.substring(1) : value;
        long argb = Long.parseLong(hex, 16) & 0xFFFFFFFFL;
        int alpha = (int) ((argb >>> 24) & 0xFF);
        int red = (int) ((argb >>> 16) & 0xFF);
        int green = (int) ((argb >>> 8) & 0xFF);
        int blue = (int) (argb & 0xFF);
        display.setBackgroundColor(Color.fromARGB(alpha, red, green, blue));
    }

    private static void applyBrightness(TextDisplay display, String value) {
        String[] parts = value.split(",");
        int block = Integer.parseInt(parts[0].trim());
        int sky = parts.length > 1 ? Integer.parseInt(parts[1].trim()) : block;
        display.setBrightness(new Display.Brightness(block, sky));
    }
}
