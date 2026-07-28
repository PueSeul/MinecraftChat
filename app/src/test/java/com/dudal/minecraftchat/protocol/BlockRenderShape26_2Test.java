package com.dudal.minecraftchat.protocol;

import org.junit.Test;
import org.junit.BeforeClass;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public final class BlockRenderShape26_2Test {
    @BeforeClass
    public static void loadViaVersion() {
        ViaProtocolCoverageTest.loadViaVersion();
    }

    @Test
    public void distinguishesEndPortalFrameEyeStates() {
        for (int state = 9469; state <= 9472; state++) {
            assertEquals(BlockRenderShape26_2.END_PORTAL_FRAME_FILLED,
                    BlockRenderShape26_2.forState(state));
        }
        for (int state = 9473; state <= 9476; state++) {
            assertEquals(BlockRenderShape26_2.END_PORTAL_FRAME_EMPTY,
                    BlockRenderShape26_2.forState(state));
        }
    }
    @Test
    public void mapsSnowLayersToIncreasingHeights() {
        int first = BlockRenderShape26_2.forState(6919);
        int last = BlockRenderShape26_2.forState(6926);

        assertTrue(BlockRenderShape26_2.isSnowLayer(first));
        assertEquals(0.125F,
                BlockRenderShape26_2.snowHeight(first), 0.0001F);
        assertEquals(1F,
                BlockRenderShape26_2.snowHeight(last), 0.0001F);
    }

    @Test
    public void mapsCarpetLadderAndSlabSilhouettes() {
        assertEquals(BlockRenderShape26_2.CARPET,
                BlockRenderShape26_2.forState(12896));
        assertEquals(BlockRenderShape26_2.LADDER_NORTH,
                BlockRenderShape26_2.forState(5719));
        assertEquals(BlockRenderShape26_2.LADDER_EAST,
                BlockRenderShape26_2.forState(5726));
        assertEquals(BlockRenderShape26_2.SLAB_TOP,
                BlockRenderShape26_2.forState(13330));
        assertEquals(BlockRenderShape26_2.SLAB_BOTTOM,
                BlockRenderShape26_2.forState(13332));
        assertEquals(BlockRenderShape26_2.FULL_CUBE,
                BlockRenderShape26_2.forState(13334));
        assertEquals(BlockRenderShape26_2.PRESSURE_PLATE,
                BlockRenderShape26_2.forState(6795));
        assertEquals(BlockRenderShape26_2.TRAPDOOR_NORTH,
                BlockRenderShape26_2.forState(7114));
        assertEquals(BlockRenderShape26_2.TRAPDOOR_SOUTH,
                BlockRenderShape26_2.forState(7130));
        assertEquals(BlockRenderShape26_2.TRAPDOOR_BOTTOM,
                BlockRenderShape26_2.forState(7126));
        assertEquals(BlockRenderShape26_2.SCAFFOLDING,
                BlockRenderShape26_2.forState(20706));
        assertEquals(BlockRenderShape26_2.FENCE_GATE_NS_OPEN,
                BlockRenderShape26_2.forState(8646));
        assertEquals(BlockRenderShape26_2.FENCE_GATE_NS_CLOSED,
                BlockRenderShape26_2.forState(8648));
        assertEquals(BlockRenderShape26_2.FENCE_GATE_NS_OPEN,
                BlockRenderShape26_2.forState(8654));
        assertEquals(BlockRenderShape26_2.FENCE_GATE_EW_OPEN,
                BlockRenderShape26_2.forState(8662));
    }

    @Test
    public void mapsDoorHingesAndShelfDirectionsFromRegistryStateOrder() {
        assertEquals(BlockRenderShape26_2.DOOR_EAST,
                BlockRenderShape26_2.forState(5655));
        assertEquals(BlockRenderShape26_2.DOOR_WEST,
                BlockRenderShape26_2.forState(5659));
        assertEquals(BlockRenderShape26_2.DOOR_NORTH,
                BlockRenderShape26_2.forState(5666));
        assertEquals(BlockRenderShape26_2.DOOR_SOUTH,
                BlockRenderShape26_2.forState(5673));

        assertEquals(BlockRenderShape26_2.SHELF_NORTH,
                BlockRenderShape26_2.forState(3112));
        assertEquals(BlockRenderShape26_2.SHELF_SOUTH,
                BlockRenderShape26_2.forState(3128));
        assertEquals(BlockRenderShape26_2.SHELF_WEST,
                BlockRenderShape26_2.forState(3144));
        assertEquals(BlockRenderShape26_2.SHELF_EAST,
                BlockRenderShape26_2.forState(3160));

        assertTrue(BlockRenderShape26_2.fallbackColor(
                5719, BlockRenderShape26_2.LADDER_NORTH) != 0);
    }

    @Test
    public void mapsSignsBedsAndChestsToLightweightModels() {
        assertEquals(BlockRenderShape26_2.STANDING_SIGN_BASE,
                BlockRenderShape26_2.forState(5335));
        assertEquals(BlockRenderShape26_2.STANDING_SIGN_BASE + 15,
                BlockRenderShape26_2.forState(5365));
        assertEquals(BlockRenderShape26_2.WALL_SIGN_NORTH,
                BlockRenderShape26_2.forState(5827));
        assertEquals(BlockRenderShape26_2.WALL_SIGN_EAST,
                BlockRenderShape26_2.forState(5833));
        assertEquals(BlockRenderShape26_2.HANGING_SIGN_BASE,
                BlockRenderShape26_2.forState(5907));
        assertEquals(BlockRenderShape26_2.WALL_HANGING_SIGN_NORTH,
                BlockRenderShape26_2.forState(6675));

        assertEquals(BlockRenderShape26_2.BED_NORTH_HEAD,
                BlockRenderShape26_2.forState(2155));
        assertEquals(BlockRenderShape26_2.BED_EAST_FOOT,
                BlockRenderShape26_2.forState(2170));
        assertEquals(BlockRenderShape26_2.CHEST_NORTH,
                BlockRenderShape26_2.forState(3987));
        assertEquals(BlockRenderShape26_2.CHEST_EAST,
                BlockRenderShape26_2.forState(4005));
        assertEquals(0, BlockRenderShape26_2.chestPart(3987));
        assertEquals(1, BlockRenderShape26_2.chestPart(3989));
        assertEquals(2, BlockRenderShape26_2.chestPart(3991));
    }

    @Test
    public void mapsStandingAndWallBannersToThinModels() {
        int standing = findState("white_banner");
        int wall = findState("white_wall_banner");
        assertEquals(BlockRenderShape26_2.STANDING_BANNER_BASE,
                BlockRenderShape26_2.forState(standing));
        assertEquals(BlockRenderShape26_2.WALL_BANNER_NORTH,
                BlockRenderShape26_2.forState(wall));
        assertTrue(BlockRenderShape26_2.isBanner(
                BlockRenderShape26_2.forState(standing)));
        assertTrue(BlockRenderShape26_2.isBanner(
                BlockRenderShape26_2.forState(wall)));
    }

    @Test
    public void distinguishesEveryVanillaAnvilDamageStage() {
        assertEquals(0, BlockRenderShape26_2.anvilDamageStage(
                findState("anvil")));
        assertEquals(1, BlockRenderShape26_2.anvilDamageStage(
                findState("chipped_anvil")));
        assertEquals(2, BlockRenderShape26_2.anvilDamageStage(
                findState("damaged_anvil")));
    }

    @Test
    public void mapsButtonsToThinModelsInsteadOfFullPlanks() {
        int buttonState = -1;
        for (int state = 0;
             state < BlockStateRegistry26_2.stateCount(); state++) {
            if (BlockStateTerrainColors.identifier(state)
                    .endsWith("oak_button")) {
                buttonState = state;
                break;
            }
        }
        assertTrue(buttonState >= 0);
        assertTrue(BlockRenderShape26_2.isButton(
                BlockRenderShape26_2.forState(buttonState)));
        assertTrue(BlockRenderShape26_2.isButtonPressed(buttonState));
        assertTrue(!BlockRenderShape26_2.isButtonPressed(buttonState + 1));
        assertTrue(BlockRenderShape26_2.isButtonPressed(buttonState + 2));
    }

    @Test
    public void bookUsePrioritizesInteractiveBlocks() {
        assertTrue(Mc26_2Connection.isInteractiveBlock(
                findState("crafting_table")));
        assertTrue(Mc26_2Connection.isInteractiveBlock(
                findState("chest")));
        assertTrue(Mc26_2Connection.isInteractiveBlock(
                findState("oak_door")));
        assertTrue(!Mc26_2Connection.isInteractiveBlock(
                findState("stone")));
    }

    @Test
    public void convertsJoystickAxesRelativeToViewWithoutRotatingIt() {
        Mc26_2Connection.HorizontalInput facingSouth =
                Mc26_2Connection.localMovementToWorld(0D, -1D, 0F);
        assertEquals(0D, facingSouth.x(), 0.0001D);
        assertEquals(1D, facingSouth.z(), 0.0001D);

        Mc26_2Connection.HorizontalInput facingWest =
                Mc26_2Connection.localMovementToWorld(0D, -1D, 90F);
        assertEquals(-1D, facingWest.x(), 0.0001D);
        assertEquals(0D, facingWest.z(), 0.0001D);

        Mc26_2Connection.HorizontalInput strafeRight =
                Mc26_2Connection.localMovementToWorld(1D, 0D, 0F);
        assertEquals(-1D, strafeRight.x(), 0.0001D);
        assertEquals(0D, strafeRight.z(), 0.0001D);
    }

    private static int findState(String suffix) {
        for (int state = 0;
             state < BlockStateRegistry26_2.stateCount(); state++) {
            if (BlockStateTerrainColors.identifier(state)
                    .endsWith(suffix)) return state;
        }
        throw new AssertionError("Missing state: " + suffix);
    }
}
