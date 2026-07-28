package com.dudal.minecraftchat.protocol;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class RedstoneRenderState26_2Test {
    @Test
    public void decodesWirePowerAndConnections() {
        assertEquals(0, RedstoneRenderState26_2.power(4011));
        assertEquals(RedstoneRenderState26_2.CONNECTION_UP,
                RedstoneRenderState26_2.wireConnection(
                        4011, RedstoneRenderState26_2.WEST));
        assertEquals(RedstoneRenderState26_2.CONNECTION_SIDE,
                RedstoneRenderState26_2.wireConnection(
                        4012, RedstoneRenderState26_2.WEST));
        assertEquals(RedstoneRenderState26_2.CONNECTION_NONE,
                RedstoneRenderState26_2.wireConnection(
                        4013, RedstoneRenderState26_2.WEST));
        assertEquals(15, RedstoneRenderState26_2.power(5306));
    }

    @Test
    public void decodesLampsBulbsAndRails() {
        assertTrue(RedstoneRenderState26_2.lit(9479));
        assertFalse(RedstoneRenderState26_2.lit(9480));
        assertTrue(RedstoneRenderState26_2.lit(29536));
        assertTrue(RedstoneRenderState26_2.powered(29536));
        assertTrue(RedstoneRenderState26_2.lit(29537));
        assertFalse(RedstoneRenderState26_2.powered(29537));
        assertFalse(RedstoneRenderState26_2.lit(29538));
        assertTrue(RedstoneRenderState26_2.powered(29538));
        assertEquals(0, RedstoneRenderState26_2.railShape(5727));
        assertEquals(9, RedstoneRenderState26_2.railShape(5745));
        assertTrue(RedstoneRenderState26_2.powered(2187));
        assertFalse(RedstoneRenderState26_2.powered(2199));
    }

    @Test
    public void decodesPistonDirectionAndHeadState() {
        assertTrue(RedstoneRenderState26_2.pistonExtended(2257));
        assertFalse(RedstoneRenderState26_2.pistonExtended(2263));
        assertEquals(RedstoneRenderState26_2.NORTH,
                RedstoneRenderState26_2.facing6(2257));
        assertEquals(RedstoneRenderState26_2.EAST,
                RedstoneRenderState26_2.facing6(2258));
        assertEquals(RedstoneRenderState26_2.UP,
                RedstoneRenderState26_2.facing6(2261));
        assertFalse(RedstoneRenderState26_2.pistonSticky(2269));
        assertTrue(RedstoneRenderState26_2.pistonSticky(2270));
        assertTrue(RedstoneRenderState26_2.pistonHeadShort(2269));
        assertFalse(RedstoneRenderState26_2.pistonHeadShort(2271));
    }

    @Test
    public void decodesVanillaDiodeDirectionsAndAdjustments() {
        assertEquals(RedstoneRenderState26_2.NORTH,
                RedstoneRenderState26_2.facing4(7034));
        assertEquals(RedstoneRenderState26_2.SOUTH,
                RedstoneRenderState26_2.facing4(7038));
        assertEquals(RedstoneRenderState26_2.WEST,
                RedstoneRenderState26_2.facing4(7042));
        assertEquals(RedstoneRenderState26_2.EAST,
                RedstoneRenderState26_2.facing4(7046));
        assertEquals(1, RedstoneRenderState26_2.repeaterDelay(7034));
        assertEquals(2, RedstoneRenderState26_2.repeaterDelay(7050));
        assertTrue(RedstoneRenderState26_2.repeaterLocked(7034));
        assertFalse(RedstoneRenderState26_2.repeaterLocked(7036));
        assertFalse(RedstoneRenderState26_2.comparatorSubtracting(11263));
        assertTrue(RedstoneRenderState26_2.comparatorSubtracting(11265));
    }

    @Test
    public void selectsSpecialRenderShapes() {
        assertEquals(BlockRenderShape26_2.REDSTONE_WIRE,
                BlockRenderShape26_2.forState(4011));
        assertEquals(BlockRenderShape26_2.REPEATER,
                BlockRenderShape26_2.forState(7034));
        assertEquals(BlockRenderShape26_2.PISTON,
                BlockRenderShape26_2.forState(2257));
        assertEquals(BlockRenderShape26_2.RAIL,
                BlockRenderShape26_2.forState(5727));
        assertEquals(BlockRenderShape26_2.COPPER_BULB,
                BlockRenderShape26_2.forState(29536));
    }
}
