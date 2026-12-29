package com.ultimateimprovements.display.hologram;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class HologramParameterTest {

    @Test
    void canonicalisesEnumAndBooleanValues() {
        assertEquals("vertical", HologramParameter.BILLBOARD.validate("VERTICAL"));
        assertNull(HologramParameter.BILLBOARD.validate("diagonal"));
        assertEquals("left", HologramParameter.ALIGNMENT.validate("Left"));
        assertEquals("true", HologramParameter.SEE_THROUGH.validate(" TRUE "));
        assertNull(HologramParameter.SHADOWED.validate("yes"));
    }

    @Test
    void validatesNumericRanges() {
        assertEquals("128", HologramParameter.TEXT_OPACITY.validate("128"));
        assertNull(HologramParameter.TEXT_OPACITY.validate("256"));
        assertNull(HologramParameter.TEXT_OPACITY.validate("-1"));
        assertEquals("200", HologramParameter.LINE_WIDTH.validate("200"));
        assertNull(HologramParameter.LINE_WIDTH.validate("0"));
        assertNotNull(HologramParameter.VIEW_RANGE.validate("2.5"));
        assertNull(HologramParameter.VIEW_RANGE.validate("0"));
        assertNotNull(HologramParameter.SCALE.validate("0.5"));
        assertNull(HologramParameter.SCALE.validate("100"));
    }

    @Test
    void validatesBackgroundAndBrightness() {
        assertEquals("hex#00000000", HologramParameter.BACKGROUND.validate("transparent"));
        assertEquals("hex#FF112233", HologramParameter.BACKGROUND.validate("hex#112233"));
        assertEquals("hex#80112233", HologramParameter.BACKGROUND.validate("HEX#80112233"));
        assertEquals("hex#FFFFFFFF", HologramParameter.BACKGROUND.validate("rgb255,255,255"));
        assertEquals("hex#FF112233", HologramParameter.BACKGROUND.validate("rgb 17, 34, 51"));
        assertNull(HologramParameter.BACKGROUND.validate("rgb256,0,0"));
        assertNull(HologramParameter.BACKGROUND.validate("rgb1,2"));
        assertNull(HologramParameter.BACKGROUND.validate("rgb1,2,3,4"));
        assertEquals("hex#FF112233", HologramParameter.BACKGROUND.validate("#112233"));
        assertEquals("hex#80112233", HologramParameter.BACKGROUND.validate("80112233"));
        assertNull(HologramParameter.BACKGROUND.validate("hex#12345"));
        assertNull(HologramParameter.BACKGROUND.validate("hex#GGGGGG"));
        assertNull(HologramParameter.BACKGROUND.validate("#GGGGGG"));

        assertEquals("15,15", HologramParameter.BRIGHTNESS.validate("15"));
        assertEquals("7,0", HologramParameter.BRIGHTNESS.validate("7, 0"));
        assertNull(HologramParameter.BRIGHTNESS.validate("16,0"));
        assertNull(HologramParameter.BRIGHTNESS.validate("1,2,3"));
    }

    @Test
    void effectiveValueFallsBackToDefault() {
        Map<String, String> overrides = new LinkedHashMap<>();
        overrides.put("text_opacity", "100");
        assertEquals("100", HologramParameter.TEXT_OPACITY.effective(overrides));
        assertEquals("255", HologramParameter.TEXT_OPACITY.defaultValue());
        assertEquals("center", HologramParameter.ALIGNMENT.effective(overrides));
        assertNull(HologramParameter.BRIGHTNESS.effective(overrides));
    }

    @Test
    void linesAndParametersSurviveCodec() {
        List<String> lines = List.of("<red>Hello", "", "a:b=\"quoted\" \\ line", "привет");
        String encodedLines = HologramDatabase.encodeLines(lines);
        assertEquals(lines, HologramDatabase.decodeLines(encodedLines));

        Map<String, String> params = new LinkedHashMap<>();
        params.put("background", "#80112233");
        params.put("brightness", "15,0");
        String encodedParams = HologramDatabase.encodeParameters(params);
        assertEquals(params, HologramDatabase.decodeParameters(encodedParams));
    }
}
