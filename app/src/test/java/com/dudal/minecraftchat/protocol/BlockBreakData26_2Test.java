package com.dudal.minecraftchat.protocol;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class BlockBreakData26_2Test {
    @Test
    public void stoneUsesVanillaHandAndPickaxeTimings() {
        int stoneState = BlockStateRegistry26_2.firstStateId(1);

        assertEquals(7_500L, BlockBreakData26_2.durationMillis(
                stoneState, "", true, false));
        assertEquals(1_150L, BlockBreakData26_2.durationMillis(
                stoneState, "minecraft:wooden_pickaxe", true, false));
        assertEquals(300L, BlockBreakData26_2.durationMillis(
                stoneState, "minecraft:diamond_pickaxe", true, false));
    }

    @Test
    public void airborneAndSubmergedPenaltiesMatchVanillaDefaults() {
        int stoneState = BlockStateRegistry26_2.firstStateId(1);

        assertEquals(1_450L, BlockBreakData26_2.durationMillis(
                stoneState, "diamond_pickaxe", false, false));
        assertEquals(1_450L, BlockBreakData26_2.durationMillis(
                stoneState, "diamond_pickaxe", true, true));
    }
}
