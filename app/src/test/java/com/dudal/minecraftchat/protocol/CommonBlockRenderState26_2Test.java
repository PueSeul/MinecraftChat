package com.dudal.minecraftchat.protocol;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class CommonBlockRenderState26_2Test {
    @Test
    public void decodesStairsAndFourWayConnections() {
        assertEquals(RedstoneRenderState26_2.NORTH,
                CommonBlockRenderState26_2.stairFacing(3907));
        assertTrue(CommonBlockRenderState26_2.stairTop(3907));
        assertFalse(CommonBlockRenderState26_2.stairTop(3917));
        assertTrue(CommonBlockRenderState26_2.fourWayConnected(
                6965, RedstoneRenderState26_2.WEST));
        assertFalse(CommonBlockRenderState26_2.fourWayConnected(
                6966, RedstoneRenderState26_2.WEST));
    }

    @Test
    public void selectsCommonNonCubeShapes() {
        assertEquals(BlockRenderShape26_2.STAIRS,
                BlockRenderShape26_2.forState(3907));
        assertEquals(BlockRenderShape26_2.FENCE,
                BlockRenderShape26_2.forState(6965));
        assertEquals(BlockRenderShape26_2.PANE,
                BlockRenderShape26_2.forState(8300));
        assertEquals(BlockRenderShape26_2.WALL,
                BlockRenderShape26_2.forState(9981));
        assertEquals(BlockRenderShape26_2.TORCH,
                BlockRenderShape26_2.forState(3370));
        assertEquals(BlockRenderShape26_2.CROP,
                BlockRenderShape26_2.forState(5311));
        assertEquals(BlockRenderShape26_2.FLUID,
                BlockRenderShape26_2.forState(86));
    }
}
