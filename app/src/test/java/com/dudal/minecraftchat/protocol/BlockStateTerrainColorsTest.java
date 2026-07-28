package com.dudal.minecraftchat.protocol;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.BeforeClass;
import org.junit.Test;

public final class BlockStateTerrainColorsTest {
    @BeforeClass
    public static void loadViaVersion() {
        ViaProtocolCoverageTest.loadViaVersion();
    }

    @Test
    public void alwaysProvidesAirDetectionAndAVisibleFallbackColor() {
        assertTrue(BlockStateTerrainColors.isAir(0));
        assertTrue(BlockStateTerrainColors.identifier(1),
                !BlockStateTerrainColors.identifier(1).startsWith("state_"));
        assertTrue(BlockStateTerrainColors.colorFor(1) != 0);
    }

    @Test
    public void mapsBlockStateIdsToTheirOwningBlockIdentifiers() {
        assertEquals(35, BlockStateRegistry26_2.blockId(100));
        assertEquals(109, BlockStateRegistry26_2.blockId(1000));
        assertTrue(BlockStateTerrainColors.identifier(100).contains("water"));
        assertTrue(BlockStateTerrainColors.identifier(1000).contains("note_block"));
        assertEquals(32366, BlockStateRegistry26_2.stateCount());
    }

    @Test
    public void usesVanillaTopDownColorsAndKeepsSnowClearlyVisible() {
        assertEquals(0, VanillaMapColors26_2.colorForState(0));
        assertEquals(0x00ffffff, VanillaMapColors26_2.colorForState(6919));
        assertEquals(0x00ffffff, VanillaMapColors26_2.colorForState(6928));

        int mutedSnow = BlockStateTerrainColors.colorFor(6919);
        assertTrue(((mutedSnow >>> 16) & 0xff) >= 220);
        assertTrue(((mutedSnow >>> 8) & 0xff) >= 220);
        assertTrue((mutedSnow & 0xff) >= 220);
    }

    @Test
    public void exposesActualCollisionHeightsForWalkingPhysics() {
        assertEquals(0, BlockCollisionHeights26_2.heightUnits(0));
        assertEquals(16, BlockCollisionHeights26_2.heightUnits(1));
        assertEquals(1, BlockCollisionHeights26_2.heightUnits(12896));
        assertEquals(8, BlockCollisionHeights26_2.heightUnits(13398));
        assertEquals(14, BlockCollisionHeights26_2.heightUnits(6926));
    }
}
