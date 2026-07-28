package com.dudal.minecraftchat.protocol;

import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

import org.geysermc.mcprotocollib.protocol.codec.MinecraftTypes;
import org.geysermc.mcprotocollib.protocol.data.game.chunk.ChunkSection;
import org.junit.BeforeClass;
import org.junit.Test;

import java.util.UUID;

public final class BlockMovementProperties26_2Test {
    @BeforeClass
    public static void loadViaVersion() {
        ViaProtocolCoverageTest.loadViaVersion();
    }

    @Test
    public void recognizesWaterLaddersVinesAndScaffolding() {
        assertTrue(BlockMovementProperties26_2.isWater(
                stateFor("water")));
        assertTrue(BlockMovementProperties26_2.isClimbable(
                stateFor("ladder")));
        assertTrue(BlockMovementProperties26_2.isClimbable(
                stateFor("vine")));
        int scaffolding = stateFor("scaffolding");
        assertTrue(BlockMovementProperties26_2.isScaffolding(scaffolding));
        assertTrue(BlockMovementProperties26_2.isClimbable(scaffolding));
    }

    @Test
    public void movementClassificationDoesNotDependOnRuntimeIdentifierResources() {
        assertTrue(BlockMovementProperties26_2.isWater(86));
        assertTrue(BlockMovementProperties26_2.isWater(15089));
        assertFalse(BlockMovementProperties26_2.isWater(85));
        assertFalse(BlockMovementProperties26_2.isWater(15090));
        assertTrue(BlockMovementProperties26_2.isLava(102));
        assertTrue(BlockMovementProperties26_2.isClimbable(5719));
        assertTrue(BlockMovementProperties26_2.isScaffolding(20706));
    }

    @Test
    public void detectsFluidTouchingThePlayerCollisionBox() {
        ChunkSection section = new ChunkSection(0, 32366, 0, 1);
        section.setBlock(1, 1, 0, stateFor("water"));
        ByteBuf buffer = Unpooled.buffer();
        MinecraftTypes.writeChunkSection(buffer, section);
        byte[] data = new byte[buffer.readableBytes()];
        buffer.readBytes(data);
        buffer.release();

        MiniMapTracker tracker = new MiniMapTracker();
        tracker.reset(1, UUID.randomUUID());
        tracker.addChunk(0, 0, data);
        tracker.setSelfPosition(0.7D, 1D, 0.5D, 0F, 0F, false);

        assertTrue(tracker.movementEnvironment().isWater());
    }

    @Test
    public void detectsALadderImmediatelyAheadOfTheJoystickDirection() {
        ChunkSection section = new ChunkSection(0, 32366, 0, 1);
        section.setBlock(0, 0, 0, 1);
        section.setBlock(1, 0, 0, 1);
        // Dry west-facing ladder backed by the solid block at +X.
        section.setBlock(1, 1, 0, 5724);
        ByteBuf buffer = Unpooled.buffer();
        MinecraftTypes.writeChunkSection(buffer, section);
        byte[] data = new byte[buffer.readableBytes()];
        buffer.readBytes(data);
        buffer.release();

        MiniMapTracker tracker = new MiniMapTracker();
        tracker.reset(1, UUID.randomUUID());
        tracker.addChunk(0, 0, data);
        tracker.setSelfPosition(0.5D, 1D, 0.5D, 0F, 0F, true);

        assertFalse(tracker.movementEnvironment().isClimbable());
        assertTrue(tracker.movementEnvironmentAhead(1D, 0D, 1.2D).isClimbable());
    }

    @Test
    public void detectsAndApproachesALadderInTheFacingDirection() {
        ChunkSection section = new ChunkSection(0, 32366, 0, 1);
        section.setBlock(0, 0, 0, 1);
        section.setBlock(1, 0, 0, 1);
        section.setBlock(1, 1, 0, 5724);
        ByteBuf buffer = Unpooled.buffer();
        MinecraftTypes.writeChunkSection(buffer, section);
        byte[] data = new byte[buffer.readableBytes()];
        buffer.readBytes(data);
        buffer.release();

        MiniMapTracker tracker = new MiniMapTracker();
        tracker.reset(1, UUID.randomUUID());
        tracker.addChunk(0, 0, data);
        tracker.setSelfPosition(1.45D, 1D, 0.5D, -90F, 0F, true);

        assertTrue(tracker.movementEnvironmentFacing(0.55D).isClimbable());
        tracker.moveSelfFacing(0.22D);
        assertTrue(tracker.movementEnvironment().isClimbable());
    }

    @Test
    public void entersTheLadderBlockWithoutCrossingItsBackingWall() {
        ChunkSection section = new ChunkSection(0, 32366, 0, 1);
        section.setBlock(0, 0, 0, 1);
        section.setBlock(1, 0, 0, 1);
        section.setBlock(2, 0, 0, 1);
        section.setBlock(1, 1, 0, 5724);
        section.setBlock(2, 1, 0, 1);
        ByteBuf buffer = Unpooled.buffer();
        MinecraftTypes.writeChunkSection(buffer, section);
        byte[] data = new byte[buffer.readableBytes()];
        buffer.readBytes(data);
        buffer.release();

        MiniMapTracker tracker = new MiniMapTracker();
        tracker.reset(1, UUID.randomUUID());
        tracker.addChunk(0, 0, data);
        tracker.setSelfPosition(0.5D, 1D, 0.5D, 0F, 0F, true);
        MiniMapSnapshot moved = tracker.moveSelf(1D, 0D, 1.2D);

        assertTrue(moved.getSelfX() >= 1D);
        assertTrue(tracker.movementEnvironment().isClimbable());
        assertTrue(moved.getSelfX() < 2D);
    }

    @Test
    public void ladderClimbingWaitsForTheBackingWallAndRequiresItsDirection() {
        ChunkSection section = new ChunkSection(0, 32366, 0, 1);
        section.setBlock(1, 0, 0, 1);
        section.setBlock(2, 0, 0, 1);
        // Dry west-facing ladder backed by the full block at +X.
        section.setBlock(1, 1, 0, 5724);
        section.setBlock(2, 1, 0, 1);
        ByteBuf buffer = Unpooled.buffer();
        MinecraftTypes.writeChunkSection(buffer, section);
        byte[] data = new byte[buffer.readableBytes()];
        buffer.readBytes(data);
        buffer.release();

        MiniMapTracker tracker = new MiniMapTracker();
        tracker.reset(1, UUID.randomUUID());
        tracker.addChunk(0, 0, data);
        // The hit box touches the ladder before it reaches the backing wall.
        tracker.setSelfPosition(1.6277D, 1D, 0.5D, -90F, 0F, true);

        assertTrue(tracker.movementEnvironment().isClimbable());
        assertFalse(tracker.canClimbWithInput(1D, 0D, false));
        assertTrue(tracker.canClimbWithInput(1D, 0D, true));
        assertFalse(tracker.canClimbWithInput(-1D, 0D, false));
        assertFalse(tracker.canClimbWithInput(-1D, 0D, true));
        assertFalse(tracker.canClimbWithInput(0D, 1D, false));
        assertFalse(tracker.canClimbWithInput(0D, 1D, true));
        assertEquals(1.2D,
                tracker.moveSelfVerticallyThroughClimbable(0.2D).getSelfY(),
                0.0001D);
    }

    @Test
    public void heldJumpContinuouslyAscendsInWaterAndOnLadders() {
        MovementEnvironment water =
                new MovementEnvironment(true, false, false, false);
        MovementEnvironment ladder =
                new MovementEnvironment(false, false, true, false);

        assertEquals(0.1D,
                Mc26_2Connection.nextVerticalVelocity(
                        water, 0D, true, false), 0.0001D);
        assertEquals(0.1D,
                Mc26_2Connection.nextVerticalVelocity(
                        water, 0.1D, true, false), 0.0001D);
        assertEquals(0.2D,
                Mc26_2Connection.nextVerticalVelocity(
                        ladder, 0D, true, false), 0.0001D);
        assertTrue(Mc26_2Connection.nextVerticalVelocity(
                water, 0D, false, false) < 0D);
    }

    @Test
    public void releasingMovementFallsOnLadderAndShiftHoldsPosition() {
        MovementEnvironment ladder =
                new MovementEnvironment(false, false, true, false);

        double falling = Mc26_2Connection.nextVerticalVelocity(
                ladder, 0D, false, false);
        assertTrue(falling < 0D);
        assertTrue(falling >= -0.0801D);
        assertEquals(0D, Mc26_2Connection.nextVerticalVelocity(
                ladder, falling, false, true), 0.0001D);
    }

    @Test
    public void detectsTheTopOfALadderBeforeNormalGravityAcceleratesThePlayer() {
        ChunkSection section = new ChunkSection(0, 32366, 0, 1);
        section.setBlock(0, 0, 0, 1);
        section.setBlock(0, 1, 0, 5724);
        ByteBuf buffer = Unpooled.buffer();
        MinecraftTypes.writeChunkSection(buffer, section);
        byte[] data = new byte[buffer.readableBytes()];
        buffer.readBytes(data);
        buffer.release();

        MiniMapTracker tracker = new MiniMapTracker();
        tracker.reset(1, UUID.randomUUID());
        tracker.addChunk(0, 0, data);
        tracker.setSelfPosition(0.5D, 2.05D, 0.5D, 0F, 0F, false);

        assertFalse(tracker.movementEnvironment().isClimbable());
        assertTrue(tracker.isClimbableImmediatelyBelow(1.05D));
        MiniMapSnapshot aligned =
                tracker.alignForLadderTopDescent(1.05D, 0.12D);
        assertTrue(aligned.getSelfX() < 0.5D);

        MovementEnvironment ladder =
                new MovementEnvironment(false, false, true, false);
        assertEquals(-0.15D,
                Mc26_2Connection.limitVerticalVelocity(ladder, -0.42D),
                0.0001D);
    }

    @Test
    public void standingOnTheTopSurfaceDoesNotAutoDescendTheLadder() {
        ChunkSection section = new ChunkSection(0, 32366, 0, 1);
        section.setBlock(0, 1, 0, 5724);
        section.setBlock(1, 1, 0, 1);
        ByteBuf buffer = Unpooled.buffer();
        MinecraftTypes.writeChunkSection(buffer, section);
        byte[] data = new byte[buffer.readableBytes()];
        buffer.readBytes(data);
        buffer.release();

        MiniMapTracker tracker = new MiniMapTracker();
        tracker.reset(1, UUID.randomUUID());
        tracker.addChunk(0, 0, data);
        tracker.setSelfPosition(0.76D, 2D, 0.5D, 0F, 0F, false);

        MiniMapSnapshot settled = tracker.settleOnSupportIfClose(0.1D);
        assertTrue(settled.isOnGround());
        assertEquals(2D, settled.getSelfY(), 0.0001D);
        assertTrue(tracker.isClimbableImmediatelyBelow(1.05D));
    }

    @Test
    public void releasingJustAboveTheTopSurfaceCompletesTheLanding() {
        ChunkSection section = new ChunkSection(0, 32366, 0, 1);
        section.setBlock(0, 1, 0, 5724);
        section.setBlock(1, 1, 0, 1);
        ByteBuf buffer = Unpooled.buffer();
        MinecraftTypes.writeChunkSection(buffer, section);
        byte[] data = new byte[buffer.readableBytes()];
        buffer.readBytes(data);
        buffer.release();

        MiniMapTracker tracker = new MiniMapTracker();
        tracker.reset(1, UUID.randomUUID());
        tracker.addChunk(0, 0, data);
        tracker.setSelfPosition(0.76D, 1.8D, 0.5D, 0F, 0F, false);

        MiniMapSnapshot held = tracker.holdAtLadderTopIfClose(0.21D);
        assertNotNull(held);
        assertFalse(held.isOnGround());
        assertEquals(2D, held.getSelfY(), 0.0001D);
    }

    @Test
    public void releasingAtAnOrdinaryRungDoesNotCreateAFakeLanding() {
        ChunkSection section = new ChunkSection(0, 32366, 0, 1);
        section.setBlock(0, 1, 0, 5724);
        section.setBlock(0, 2, 0, 5724);
        section.setBlock(1, 1, 0, 1);
        section.setBlock(1, 2, 0, 1);
        ByteBuf buffer = Unpooled.buffer();
        MinecraftTypes.writeChunkSection(buffer, section);
        byte[] data = new byte[buffer.readableBytes()];
        buffer.readBytes(data);
        buffer.release();

        MiniMapTracker tracker = new MiniMapTracker();
        tracker.reset(1, UUID.randomUUID());
        tracker.addChunk(0, 0, data);
        tracker.setSelfPosition(0.76D, 1.8D, 0.5D, 0F, 0F, false);

        MiniMapSnapshot unsettled =
                tracker.holdAtLadderTopIfClose(0.21D);
        assertNull(unsettled);
        assertEquals(1.8D, tracker.snapshot().getSelfY(), 0.0001D);
    }

    @Test
    public void completedLadderAscentSettlesOnlyUntilThePlayerMovesOutward() {
        MovementEnvironment normal =
                new MovementEnvironment(false, false, false, false);
        MovementEnvironment ladder =
                new MovementEnvironment(false, false, true, false);

        assertTrue(Mc26_2Connection.shouldSettleAtLadderTop(
                true, normal, true));
        assertFalse(Mc26_2Connection.shouldSettleAtLadderTop(
                false, normal, true));
        assertFalse(Mc26_2Connection.shouldSettleAtLadderTop(
                true, ladder, true));
        assertFalse(Mc26_2Connection.shouldSettleAtLadderTop(
                true, normal, false));
    }

    @Test
    public void airbornePlayerCanJumpFromTheUpperLadderLip() {
        MovementEnvironment normal =
                new MovementEnvironment(false, false, false, false);
        MovementEnvironment ladder =
                new MovementEnvironment(false, false, true, false);
        MovementEnvironment water =
                new MovementEnvironment(true, false, false, false);

        assertTrue(Mc26_2Connection.shouldJumpFromLadderTop(
                false, normal, true, true));
        assertFalse(Mc26_2Connection.shouldJumpFromLadderTop(
                true, normal, true, true));
        assertFalse(Mc26_2Connection.shouldJumpFromLadderTop(
                false, normal, false, true));
        assertFalse(Mc26_2Connection.shouldJumpFromLadderTop(
                false, normal, true, false));
        assertFalse(Mc26_2Connection.shouldJumpFromLadderTop(
                false, ladder, true, true));
        assertFalse(Mc26_2Connection.shouldJumpFromLadderTop(
                false, water, true, true));
    }

    @Test
    public void ordinaryMovementAutomaticallyClimbsOnlyAfterLadderContact() {
        MovementEnvironment normal =
                new MovementEnvironment(false, false, false, false);
        MovementEnvironment ladder =
                new MovementEnvironment(false, false, true, false);

        assertFalse(Mc26_2Connection.shouldAutoClimb(
                false, false, 1D, normal, true));
        assertTrue(Mc26_2Connection.shouldAutoClimb(
                false, false, 1D, ladder, true));
        assertFalse(Mc26_2Connection.shouldAutoClimb(
                false, true, 1D, ladder, true));
        assertFalse(Mc26_2Connection.shouldAutoClimb(
                false, false, 1D, normal, true));
        assertFalse(Mc26_2Connection.shouldAutoClimb(
                false, false, 1D, ladder, false));
    }

    @Test
    public void descendingFlightStopsWhenThePlayerTouchesTheGround() {
        assertTrue(Mc26_2Connection.shouldStopFlyingAfterDescent(
                true, -0.35D, true));
        assertFalse(Mc26_2Connection.shouldStopFlyingAfterDescent(
                true, -0.35D, false));
        assertFalse(Mc26_2Connection.shouldStopFlyingAfterDescent(
                true, 0.35D, true));
        assertFalse(Mc26_2Connection.shouldStopFlyingAfterDescent(
                false, -0.35D, true));
    }

    @Test
    public void flightUsesVanillaAccelerationInsteadOfInstantMaximumSpeed() {
        double acceleration = Mc26_2Connection.effectiveFlySpeed(0.05F);
        Mc26_2Connection.FlightAxisStep first =
                Mc26_2Connection.flightAxisStep(
                        0D, 1D, acceleration, 0.91D);
        Mc26_2Connection.FlightAxisStep second =
                Mc26_2Connection.flightAxisStep(
                        first.retainedVelocity(), 1D,
                        acceleration, 0.91D);

        assertEquals(0.05D, first.displacement(), 0.000001D);
        assertEquals(0.0455D, first.retainedVelocity(), 0.000001D);
        assertEquals(0.0955D, second.displacement(), 0.000001D);
        assertTrue(second.displacement() < 0.21585D);
        assertEquals(0.05D,
                Mc26_2Connection.effectiveFlySpeed(0F), 0.000001D);
    }

    @Test
    public void verticalFlightUsesVanillaThreeTimesAbilityAcceleration() {
        double acceleration =
                Mc26_2Connection.effectiveFlySpeed(0.05F) * 3D;
        Mc26_2Connection.FlightAxisStep first =
                Mc26_2Connection.flightAxisStep(
                        0D, 1D, acceleration, 0.6D);
        Mc26_2Connection.FlightAxisStep second =
                Mc26_2Connection.flightAxisStep(
                        first.retainedVelocity(), 1D,
                        acceleration, 0.6D);

        assertEquals(0.15D, first.displacement(), 0.000001D);
        assertEquals(0.09D, first.retainedVelocity(), 0.000001D);
        assertEquals(0.24D, second.displacement(), 0.000001D);
    }

    @Test
    public void ladderBackingDirectionMatchesAllFourStateFacings() {
        assertTrue(BlockMovementProperties26_2.ladderBackingAlignment(
                5720, 0D, 1D) > 0.9D);
        assertTrue(BlockMovementProperties26_2.ladderBackingAlignment(
                5722, 0D, -1D) > 0.9D);
        assertTrue(BlockMovementProperties26_2.ladderBackingAlignment(
                5724, 1D, 0D) > 0.9D);
        assertTrue(BlockMovementProperties26_2.ladderBackingAlignment(
                5726, -1D, 0D) > 0.9D);
        assertEquals(-0.2D,
                BlockMovementProperties26_2
                        .ladderTopDescentTargetX(5724, 0),
                0.0001D);
        assertEquals(1.2D,
                BlockMovementProperties26_2
                        .ladderTopDescentTargetX(5726, 0),
                0.0001D);
        assertEquals(-0.2D,
                BlockMovementProperties26_2
                        .ladderTopDescentTargetZ(5720, 0),
                0.0001D);
        assertEquals(1.2D,
                BlockMovementProperties26_2
                        .ladderTopDescentTargetZ(5722, 0),
                0.0001D);
    }

    @Test
    public void ladderContactUsesTheThinVanillaFaceAndAllowsDetaching() {
        assertTrue(BlockMovementProperties26_2.ladderTouchesPlayer(
                5720, 0, 0, 0.5D, 0.70D, 0.29D));
        assertFalse(BlockMovementProperties26_2.ladderTouchesPlayer(
                5720, 0, 0, 0.5D, 0.50D, 0.29D));
        assertTrue(BlockMovementProperties26_2.ladderTouchesPlayer(
                5722, 0, 0, 0.5D, 0.30D, 0.29D));
        assertFalse(BlockMovementProperties26_2.ladderTouchesPlayer(
                5722, 0, 0, 0.5D, 0.50D, 0.29D));
        assertTrue(BlockMovementProperties26_2.ladderTouchesPlayer(
                5724, 0, 0, 0.70D, 0.5D, 0.29D));
        assertFalse(BlockMovementProperties26_2.ladderTouchesPlayer(
                5724, 0, 0, 0.50D, 0.5D, 0.29D));
        assertTrue(BlockMovementProperties26_2.ladderTouchesPlayer(
                5726, 0, 0, 0.30D, 0.5D, 0.29D));
        assertFalse(BlockMovementProperties26_2.ladderTouchesPlayer(
                5726, 0, 0, 0.50D, 0.5D, 0.29D));
    }

    @Test
    public void movingAwayFromALadderLeavesItsClimbableCollisionShape() {
        ChunkSection section = new ChunkSection(0, 32366, 0, 1);
        section.setBlock(0, 0, 0, 1);
        section.setBlock(0, 1, 0, 5720);
        section.setBlock(0, 1, 1, 1);
        ByteBuf buffer = Unpooled.buffer();
        MinecraftTypes.writeChunkSection(buffer, section);
        byte[] data = new byte[buffer.readableBytes()];
        buffer.readBytes(data);
        buffer.release();

        MiniMapTracker tracker = new MiniMapTracker();
        tracker.reset(1, UUID.randomUUID());
        tracker.addChunk(0, 0, data);
        tracker.setSelfPosition(0.5D, 1D, 0.70D, 0F, 0F, false);
        assertTrue(tracker.movementEnvironment().isClimbable());

        MiniMapSnapshot detached = tracker.moveSelf(0D, -1D, 0.22D);

        assertEquals(0.48D, detached.getSelfZ(), 0.0001D);
        assertFalse(tracker.movementEnvironment().isClimbable());
    }

    @Test
    public void recognizesOpenTrapdoorsAndFenceGatesAsPassages() {
        assertTrue(BlockMovementProperties26_2.isOpenTrapdoor(7114));
        assertFalse(BlockMovementProperties26_2.isOpenTrapdoor(7126));
        assertTrue(BlockMovementProperties26_2.isOpenFenceGate(8646));
        assertFalse(BlockMovementProperties26_2.isOpenFenceGate(8648));
        assertTrue(BlockMovementProperties26_2.isOpenPassage(7114));
        assertTrue(BlockMovementProperties26_2.isOpenPassage(8646));
    }

    private static int stateFor(String identifier) {
        for (int state = 0; state < BlockStateRegistry26_2.stateCount(); state++) {
            String stateIdentifier = BlockStateTerrainColors.identifier(state);
            if (stateIdentifier.equals(identifier)
                    || stateIdentifier.endsWith(":" + identifier)) {
                return state;
            }
        }
        throw new AssertionError("Missing block state: " + identifier);
    }
}
