package com.ultimateimprovements.structure;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Guards the two-format marker contract: rows written by older releases keep
 * loading after the ids were renamed, while new rows use the canonical id.
 */
class StructureMarkerCanonicalTypeTest {

    @Test
    void mapsLegacyMultiblockIdsToTheCanonicalOnes() {
        assertEquals("dark_fusion_reactor", StructureMarker.canonicalType("reactor"));
        assertEquals("compact_energy_reactor", StructureMarker.canonicalType("nuclearreactor"));
        assertEquals("compact_energy_reactor", StructureMarker.canonicalType("nuclear_reactor"));
        assertEquals("lightning_structure", StructureMarker.canonicalType("lightning"));
    }

    @Test
    void leavesCurrentAndUnrelatedIdsUntouched() {
        assertEquals("dark_fusion_reactor", StructureMarker.canonicalType("dark_fusion_reactor"));
        assertEquals("compact_energy_reactor", StructureMarker.canonicalType("compact_energy_reactor"));
        assertEquals("lightning_structure", StructureMarker.canonicalType("lightning_structure"));
        assertEquals("battery", StructureMarker.canonicalType("battery"));
        assertEquals("cable", StructureMarker.canonicalType("cable"));
        assertNull(StructureMarker.canonicalType(null));
    }
}
