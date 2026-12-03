package com.ultimateimprovements.datapack;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Guards the datapack's own language rules. They used to delegate to
 * {@code MessageLanguages} in UI-Core, which is not on the bootstrapper
 * classpath, so the rules must stay local to {@link PackLanguage}.
 */
class PackLanguageTest {

    @Test
    void normalizesValidCodesAndRejectsMalformedOnes() {
        assertEquals("en", PackLanguage.normalize(" EN "));
        assertEquals("ru", PackLanguage.normalize("ru"));
        assertEquals("pt-br", PackLanguage.normalize("PT-BR"));
        assertEquals("zh_cn", PackLanguage.normalize("zh_cn"));
        assertNull(PackLanguage.normalize(null));
        assertNull(PackLanguage.normalize(""));
        assertNull(PackLanguage.normalize("en us"));
        assertNull(PackLanguage.normalize("../ru"));
    }

    @Test
    void normalizeOrDefaultFallsBackToEnglish() {
        assertEquals("ru", PackLanguage.normalizeOrDefault("RU"));
        assertEquals(PackLanguage.DEFAULT_LANG, PackLanguage.normalizeOrDefault(null));
        assertEquals(PackLanguage.DEFAULT_LANG, PackLanguage.normalizeOrDefault("bad code!"));
    }

    @Test
    void mapsEnglishToThePlainSectionAndOthersToSuffixedSections() {
        assertEquals("messages", PackLanguage.section("en"));
        assertEquals("messages", PackLanguage.section(null));
        assertEquals("messages_ru", PackLanguage.section("RU"));
        assertEquals("messages_pt-br", PackLanguage.section("pt-br"));
    }
}
