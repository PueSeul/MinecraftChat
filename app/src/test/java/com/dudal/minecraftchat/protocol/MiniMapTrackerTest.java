package com.dudal.minecraftchat.protocol;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.geysermc.mcprotocollib.protocol.data.game.entity.player.PositionElement;
import org.geysermc.mcprotocollib.protocol.data.game.entity.object.Direction;
import org.geysermc.mcprotocollib.protocol.codec.MinecraftTypes;
import org.geysermc.mcprotocollib.protocol.data.game.chunk.BitStorage;
import org.geysermc.mcprotocollib.protocol.data.game.chunk.ChunkSection;
import org.geysermc.mcprotocollib.protocol.data.game.level.block.BlockChangeEntry;
import org.cloudburstmc.math.vector.Vector3i;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.junit.Test;
import org.junit.BeforeClass;

import java.util.List;
import java.util.UUID;

public final class MiniMapTrackerTest {
    @BeforeClass
    public static void loadViaVersion() {
        ViaProtocolCoverageTest.loadViaVersion();
    }

    @Test
    public void tracksLoadedChunksAndSelfPosition() {
        MiniMapTracker tracker = new MiniMapTracker();
        tracker.reset(7, UUID.randomUUID());
        tracker.addChunk(-2, 3);
        MiniMapSnapshot snapshot = tracker.setSelfPosition(
                -17.5, 64, 49.25, 90, 0, true);

        assertTrue(snapshot.isPositionKnown());
        assertTrue(snapshot.isChunkLoaded(-2, 3));
        assertEquals(-17.5, snapshot.getSelfX(), 0.0001);
        assertEquals(49.25, snapshot.getSelfZ(), 0.0001);
    }

    @Test
    public void tracksNamedPlayerMovementAndRemoval() {
        MiniMapTracker tracker = new MiniMapTracker();
        UUID self = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        tracker.reset(1, self);
        tracker.updatePlayers(List.of(new PlayerView(other, "Alex", 10)));
        tracker.addPlayer(2, other, 10, 70, -4);
        MiniMapSnapshot moved = tracker.moveEntity(2, 0.5, 0, -1.25);

        assertEquals(1, moved.getPlayers().size());
        MiniMapPlayer player = moved.getPlayers().get(0);
        assertEquals("Alex", player.getName());
        assertEquals(10.5, player.getX(), 0.0001);
        assertEquals(-5.25, player.getZ(), 0.0001);
        assertTrue(tracker.removeEntities(new int[]{2}).getPlayers().isEmpty());
    }

    @Test
    public void tracksArmorStandPositionRotationAndRemoval() {
        MiniMapTracker tracker = new MiniMapTracker();
        tracker.reset(1, UUID.randomUUID());
        tracker.addEntity(9, MiniMapEntity.Kind.ARMOR_STAND,
                4, 65, -2, 45F);

        MiniMapSnapshot moved =
                tracker.moveEntityAndRotate(9, 0.25, 0, 0.5, 90F);

        assertEquals(1, moved.getEntities().size());
        MiniMapEntity armorStand = moved.getEntities().get(0);
        assertEquals(MiniMapEntity.Kind.ARMOR_STAND,
                armorStand.getKind());
        assertEquals(4.25, armorStand.getX(), 0.0001);
        assertEquals(-1.5, armorStand.getZ(), 0.0001);
        assertEquals(90F, armorStand.getYaw(), 0.0001F);
        assertTrue(tracker.removeEntities(new int[]{9})
                .getEntities().isEmpty());
    }

    @Test
    public void minecartHitsAccumulateWobbleAndAlternateDirection() {
        MiniMapTracker tracker = new MiniMapTracker();
        tracker.reset(1, UUID.randomUUID());
        tracker.addEntity(12, MiniMapEntity.Kind.MINECART,
                "minecart", 0.5, 64, 0.5, 0F);

        MiniMapEntity first = tracker.animateMinecartHit(12, 1_000L)
                .getEntities().get(0);
        MiniMapEntity second = tracker.animateMinecartHit(12, 1_100L)
                .getEntities().get(0);

        assertEquals(1_000L, first.getHitAnimationStartedAtMillis());
        assertEquals(10F, first.getHitDamage(), 0.0001F);
        assertEquals(-first.getHitDirection(), second.getHitDirection());
        assertEquals(18F, second.getHitDamage(), 0.0001F);
        assertEquals(1_100L, second.getHitAnimationStartedAtMillis());
    }

    @Test
    public void hittingNonMinecartDoesNotAddWobble() {
        MiniMapTracker tracker = new MiniMapTracker();
        tracker.reset(1, UUID.randomUUID());
        tracker.addEntity(13, MiniMapEntity.Kind.QUADRUPED,
                "cow", 0.5, 64, 0.5, 0F);

        MiniMapEntity cow = tracker.animateMinecartHit(13, 1_000L)
                .getEntities().get(0);

        assertEquals(0L, cow.getHitAnimationStartedAtMillis());
        assertEquals(0F, cow.getHitDamage(), 0.0001F);
    }

    @Test
    public void tracksVanillaHurtFlashForPlayersAndLivingEntities() {
        MiniMapTracker tracker = new MiniMapTracker();
        UUID self = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        tracker.reset(1, self);
        tracker.addPlayer(2, other, 1, 64, 1, 0F);
        tracker.addEntity(3, MiniMapEntity.Kind.QUADRUPED,
                "cow", 2, 64, 2, 0F);

        MiniMapSnapshot playerHit = tracker.animateEntityHurt(2, 2_000L);
        MiniMapSnapshot cowHit = tracker.animateEntityHurt(3, 2_100L);

        assertEquals(2_000L, playerHit.getPlayers().get(0)
                .getHurtAnimationStartedAtMillis());
        assertEquals(2_100L, cowHit.getEntities().get(0)
                .getHitAnimationStartedAtMillis());
        assertEquals(0F, cowHit.getEntities().get(0)
                .getHitDamage(), 0.0001F);
    }

    @Test
    public void minecartPlacementTargetsRailEvenBetweenItsRenderedStrips() {
        ChunkSection section = new ChunkSection(0, 32366, 0, 1);
        section.setBlock(0, 1, 3, 5727);
        MiniMapTracker tracker = trackerWithChunk(section);
        tracker.setSelfPosition(0.5, 1, 0.5, 0, 31.5F, true);

        CrosshairTarget target = tracker.crosshairRailTarget(4.5D);

        assertEquals(CrosshairTarget.Kind.BLOCK, target.kind());
        assertEquals(0, target.blockX());
        assertEquals(1, target.blockY());
        assertEquals(3, target.blockZ());
    }

    @Test
    public void appliesRelativeServerCorrection() {
        MiniMapTracker tracker = new MiniMapTracker();
        tracker.reset(3, UUID.randomUUID());
        tracker.setSelfPosition(100, 64, 200, 20, 5, true);
        MiniMapSnapshot corrected = tracker.correctSelfPosition(
                1.5, 70, -2, 15, 10,
                List.of(PositionElement.X, PositionElement.Z, PositionElement.Y_ROT));

        assertEquals(101.5, corrected.getSelfX(), 0.0001);
        assertEquals(70, corrected.getSelfY(), 0.0001);
        assertEquals(198, corrected.getSelfZ(), 0.0001);
        assertEquals(35, corrected.getYaw(), 0.0001);
        assertEquals(10, corrected.getPitch(), 0.0001);
    }

    @Test
    public void movementUsesMapCardinalDirections() {
        MiniMapTracker tracker = new MiniMapTracker();
        tracker.reset(4, UUID.randomUUID());
        tracker.setSelfPosition(0, 64, 0, 0, 0, true);

        MiniMapSnapshot north = tracker.moveSelf(MovementDirection.NORTH, 0.22);
        assertEquals(-0.22, north.getSelfZ(), 0.0001);
        MiniMapSnapshot east = tracker.moveSelf(MovementDirection.EAST, 0.22);
        assertEquals(0.22, east.getSelfX(), 0.0001);
        assertFalse(tracker.clearWorld().isPositionKnown());
    }

    @Test
    public void decodesChunkSurfaceAndTracksTerrainRevision() {
        ChunkSection section = new ChunkSection(0, 2, 0, 1);
        section.setBlock(2, 15, 3, 1);
        ByteBuf buffer = Unpooled.buffer();
        MinecraftTypes.writeChunkSection(buffer, section);
        byte[] data = new byte[buffer.readableBytes()];
        buffer.readBytes(data);
        buffer.release();

        MiniMapTracker tracker = new MiniMapTracker();
        MiniMapSnapshot first = tracker.addChunk(4, -2, data);
        assertTrue(first.isChunkLoaded(4, -2));
        assertTrue(first.getSurfaceColor(4, -2, 2, 3) != 0);

        MiniMapSnapshot removed = tracker.removeChunk(4, -2);
        assertFalse(removed.isChunkLoaded(4, -2));
        assertTrue(removed.getTerrainRevision() > first.getTerrainRevision());
    }

    @Test
    public void usesPackedSurfaceHeightmapWithoutChangingTerrainColor() {
        ChunkSection section = new ChunkSection(0, 2, 0, 1);
        section.setBlock(2, 15, 3, 1);
        ByteBuf buffer = Unpooled.buffer();
        MinecraftTypes.writeChunkSection(buffer, section);
        byte[] data = new byte[buffer.readableBytes()];
        buffer.readBytes(data);
        buffer.release();
        BitStorage heights = new BitStorage(5, 256);
        heights.set(3 * 16 + 2, 16);

        MiniMapTracker tracker = new MiniMapTracker();
        MiniMapSnapshot snapshot = tracker.addChunk(
                0, 0, data, heights.getData().clone());

        assertTrue(snapshot.getSurfaceColor(0, 0, 2, 3) != 0);
    }

    @Test
    public void serverTeleportKeepsReportedGroundState() {
        MiniMapTracker tracker = new MiniMapTracker();
        tracker.reset(9, UUID.randomUUID());
        tracker.setSelfPosition(1, 64, 1, 0, 0, true);

        MiniMapSnapshot teleported = tracker.teleportEntity(
                9, 2, 65, 3, List.of(), false);

        assertFalse(teleported.isOnGround());
        assertEquals(2, teleported.getSelfX(), 0.0001);
        assertEquals(65, teleported.getSelfY(), 0.0001);
    }

    @Test
    public void horizontalCollisionCorrectionDoesNotTurnAirbornePlayerIntoGrounded() {
        MiniMapTracker tracker = new MiniMapTracker();
        tracker.reset(12, UUID.randomUUID());
        tracker.setSelfPosition(4, 65.1, 8, 0, 0, false);

        MiniMapSnapshot corrected = tracker.correctSelfPosition(
                3.8, 65.1, 8, 0, 0, List.of());

        assertFalse(corrected.isOnGround());
        assertEquals(3.8, corrected.getSelfX(), 0.0001);
        assertEquals(65.1, corrected.getSelfY(), 0.0001);
    }

    @Test
    public void automaticallyStepsOntoCarpetUsingItsRealCollisionHeight() {
        ChunkSection section = new ChunkSection(0, 32366, 0, 1);
        for (int x = 0; x <= 2; x++) section.setBlock(x, 0, 0, 1);
        section.setBlock(1, 1, 0, 12896);

        MiniMapTracker tracker = trackerWithChunk(section);
        tracker.setSelfPosition(0.5, 1, 0.5, 0, 0, true);
        MiniMapSnapshot moved = tracker.moveSelf(MovementDirection.EAST, 0.22);

        assertTrue(moved.isOnGround());
        assertEquals(1.0625, moved.getSelfY(), 0.0001);
    }

    @Test
    public void fallsOntoLowerGroundInsteadOfHoveringAtTheOldHeight() {
        ChunkSection section = new ChunkSection(0, 32366, 0, 1);
        section.setBlock(0, 0, 0, 1);
        section.setBlock(0, 1, 0, 1);
        for (int x = 1; x <= 3; x++) section.setBlock(x, 0, 0, 1);

        MiniMapTracker tracker = trackerWithChunk(section);
        tracker.setSelfPosition(0.5, 2, 0.5, 0, 0, true);
        MiniMapSnapshot moved = null;
        for (int step = 0; step < 4; step++) {
            moved = tracker.moveSelf(MovementDirection.EAST, 0.22);
        }

        assertFalse(moved.isOnGround());
        assertEquals(2, moved.getSelfY(), 0.0001);
        assertFalse(tracker.moveSelfVertically(-0.4).isOnGround());
        MiniMapSnapshot landed = tracker.moveSelfVertically(-0.6);
        assertTrue(landed.isOnGround());
        assertEquals(1, landed.getSelfY(), 0.0001);
    }

    @Test
    public void refusesToAutoStepOntoAFullBlockWall() {
        ChunkSection section = new ChunkSection(0, 32366, 0, 1);
        section.setBlock(0, 0, 0, 1);
        section.setBlock(1, 0, 0, 1);
        section.setBlock(1, 1, 0, 1);

        MiniMapTracker tracker = trackerWithChunk(section);
        tracker.setSelfPosition(0.5, 1, 0.5, 0, 0, true);
        MiniMapTracker.HorizontalMoveResult result =
                tracker.moveSelfWithCollision(1D, 0D, 0.22D);
        MiniMapSnapshot blocked = result.snapshot();

        assertTrue(result.collidedX());
        assertTrue(blocked.getSelfX() >= 0.6999D);
        assertTrue(blocked.getSelfX() < 0.7002D);
        assertEquals(1, blocked.getSelfY(), 0.0001);
    }

    @Test
    public void clipsMovementToALadderWallAndReportsVanillaCollision() {
        ChunkSection section = new ChunkSection(0, 32366, 0, 1);
        section.setBlock(0, 0, 0, 1);
        section.setBlock(0, 0, 1, 1);
        // Dry north-facing ladder attached to the full block at +Z.
        section.setBlock(0, 1, 0, 5720);
        section.setBlock(0, 1, 1, 1);

        MiniMapTracker tracker = trackerWithChunk(section);
        tracker.setSelfPosition(0.5D, 1D, 0.5D, 0F, 0F, true);

        MiniMapTracker.HorizontalMoveResult result =
                tracker.moveSelfWithCollision(0D, 1D, 0.21585D);

        assertTrue(result.collidedZ());
        assertTrue(result.horizontalCollision());
        assertTrue(result.snapshot().getSelfZ() > 0.5123D);
        assertTrue(result.snapshot().getSelfZ() < 0.5125D);
        assertTrue(tracker.movementEnvironment().isClimbable());
        assertTrue(Mc26_2Connection.shouldAutoClimb(
                false, false, 1D, tracker.movementEnvironment(),
                result.horizontalCollision()));

        double beforeY = result.snapshot().getSelfY();
        MiniMapSnapshot climbed =
                tracker.moveSelfVerticallyThroughClimbable(0.2D);
        assertEquals(beforeY + 0.2D, climbed.getSelfY(), 0.0001D);

        // The step-up allowance must not let an airborne climber enter the
        // backing block partway up the rung.
        for (int tick = 0; tick < 4; tick++) {
            result = tracker.moveSelfWithCollision(0D, 1D, 0.1D);
            assertTrue(result.horizontalCollision());
            assertTrue(result.snapshot().getSelfZ() < 0.513D);
            climbed = tracker.moveSelfVerticallyThroughClimbable(0.2D);
        }
        assertEquals(2D, climbed.getSelfY(), 0.0001D);
    }

    @Test
    public void detectsEveryLadderFacingInARealHeightNegativeChunk() {
        int chunkX = -5;
        int chunkZ = 3;
        double originX = chunkX * 16D;
        double originZ = chunkZ * 16D;
        int[][] cases = {
                // state, ladder x/z, backing delta x/z, input x/z
                {5720, 4, 4, 0, 1, 0, 1},
                {5722, 7, 4, 0, -1, 0, -1},
                {5724, 10, 4, 1, 0, 1, 0},
                {5726, 13, 4, -1, 0, -1, 0}
        };

        for (int[] ladderCase : cases) {
            ChunkSection[] sections = overworldSections();
            int sectionIndex = Math.floorDiv(68 - (-64), 16);
            int localY = Math.floorMod(68 - (-64), 16);
            ChunkSection section = sections[sectionIndex];
            int ladderX = ladderCase[1];
            int ladderZ = ladderCase[2];
            int backingX = ladderX + ladderCase[3];
            int backingZ = ladderZ + ladderCase[4];
            section.setBlock(ladderX, localY - 1, ladderZ, 1);
            section.setBlock(backingX, localY - 1, backingZ, 1);
            section.setBlock(ladderX, localY, ladderZ, ladderCase[0]);
            section.setBlock(backingX, localY, backingZ, 1);

            MiniMapTracker tracker = new MiniMapTracker();
            tracker.reset(1, UUID.randomUUID());
            tracker.addChunk(chunkX, chunkZ, encodeSections(sections));
            tracker.setSelfPosition(
                    originX + ladderX + 0.5D,
                    68D,
                    originZ + ladderZ + 0.5D,
                    0F, 0F, true);

            MiniMapTracker.HorizontalMoveResult result =
                    tracker.moveSelfWithCollision(
                            ladderCase[5], ladderCase[6], 0.21585D);

            assertTrue("state " + ladderCase[0],
                    result.horizontalCollision());
            assertTrue("state " + ladderCase[0],
                    tracker.movementEnvironment().isClimbable());
            assertTrue("state " + ladderCase[0],
                    Mc26_2Connection.shouldAutoClimb(
                            false, false, 1D,
                            tracker.movementEnvironment(),
                            result.horizontalCollision()));
        }
    }

    @Test
    public void supportsAnalogDiagonalMovementWithoutChangingFacing() {
        MiniMapTracker tracker = new MiniMapTracker();
        tracker.reset(13, UUID.randomUUID());
        tracker.setSelfPosition(0, 64, 0, 0, 0, true);

        MiniMapSnapshot moved = tracker.moveSelf(1, -1, 0.22);

        assertTrue(moved.getSelfX() > 0);
        assertTrue(moved.getSelfZ() < 0);
        assertEquals(0F, moved.getYaw(), 0.01F);
    }

    @Test
    public void appliesLiveBlockUpdatesToCollisionAndMapState() {
        ChunkSection section = new ChunkSection(0, 32366, 0, 1);
        section.setBlock(0, 0, 0, 1);
        MiniMapTracker tracker = trackerWithChunk(section);
        int before = tracker.snapshot().getSurfaceColor(0, 0, 0, 0);

        MiniMapSnapshot updated = tracker.updateBlock(new BlockChangeEntry(
                Vector3i.from(0, 1, 0), 6919));

        assertTrue(updated.getTerrainRevision() > 0);
        assertTrue(updated.getSurfaceColor(0, 0, 0, 0) != before);
    }

    @Test
    public void losesGroundWhenTheSupportingBlockIsBroken() {
        ChunkSection section = new ChunkSection(0, 32366, 0, 1);
        section.setBlock(0, 0, 0, 1);
        MiniMapTracker tracker = trackerWithChunk(section);
        tracker.setSelfPosition(0.5, 1, 0.5, 0, 0, true);

        tracker.updateBlock(new BlockChangeEntry(
                Vector3i.from(0, 0, 0), 0));

        assertTrue(tracker.loseGroundIfUnsupported());
        assertFalse(tracker.snapshot().isOnGround());
        assertTrue(tracker.moveSelfVertically(-0.08).getSelfY() < 1);
    }

    @Test
    public void movesThroughAnOpenVerticalTrapdoor() {
        ChunkSection section = new ChunkSection(0, 32366, 0, 1);
        for (int x = 0; x < 4; x++) {
            for (int z = 0; z < 4; z++) {
                section.setBlock(x, 0, z, 1);
            }
        }
        section.setBlock(1, 1, 1, 7114);
        MiniMapTracker tracker = trackerWithChunk(section);
        tracker.setSelfPosition(1.5D, 1D, 1.5D, 0F, 0F, true);

        MiniMapSnapshot moved = tracker.moveSelf(1D, 0D, 0.22D);

        assertEquals(1.72D, moved.getSelfX(), 0.0001D);
        assertEquals(1.5D, moved.getSelfZ(), 0.0001D);
    }

    @Test
    public void clipsAtThinDoorButLetsOverlappingPlayerEscape() {
        ChunkSection section = new ChunkSection(0, 32366, 0, 1);
        for (int x = 0; x < 3; x++) {
            for (int z = 0; z < 3; z++) {
                section.setBlock(x, 0, z, 1);
            }
        }
        // Closed north-facing door: vanilla collision at the +Z edge.
        section.setBlock(1, 1, 1, 5666);
        section.setBlock(1, 2, 1, 5658);
        MiniMapTracker tracker = trackerWithChunk(section);
        tracker.setSelfPosition(1.5D, 1D, 1.5D, 0F, 0F, true);

        MiniMapTracker.HorizontalMoveResult blocked =
                tracker.moveSelfWithCollision(0D, 1D, 0.4D);
        assertTrue(blocked.horizontalCollision());
        assertTrue(blocked.snapshot().getSelfZ() < 1.513D);

        tracker.setSelfPosition(1.5D, 1D, 1.85D, 0F, 0F, true);
        MiniMapSnapshot escaped = tracker.moveSelf(0D, -1D, 0.22D);
        assertTrue(escaped.getSelfZ() < 1.85D);
    }

    @Test
    public void entersOneBlockPassageInCrawlingPose() {
        ChunkSection section = new ChunkSection(0, 32366, 0, 1);
        for (int x = 0; x < 4; x++) {
            section.setBlock(x, 0, 0, 1);
        }
        // Closed bottom trapdoor leaves a one-block-high passage below it.
        section.setBlock(1, 2, 0, 7126);
        MiniMapTracker tracker = trackerWithChunk(section);
        tracker.setSelfPosition(0.5D, 1D, 0.5D, 0F, 0F, true);

        MiniMapSnapshot crawled = tracker.moveSelf(1D, 0D, 0.22D);

        assertEquals(0.72D, crawled.getSelfX(), 0.0001D);
        assertTrue(tracker.isCrawling());
    }

    @Test
    public void tracksChestViewerEventsForLidAnimation() {
        MiniMapTracker tracker = new MiniMapTracker();
        tracker.reset(1, UUID.randomUUID());

        MiniMapSnapshot opened =
                tracker.updateChestViewers(4, 65, -2, 1);
        assertTrue(opened.isChestOpen(4, 65, -2));
        int openedRevision = opened.getBlockAnimationRevision();

        MiniMapSnapshot closed =
                tracker.updateChestViewers(4, 65, -2, 0);
        assertFalse(closed.isChestOpen(4, 65, -2));
        assertTrue(closed.getBlockAnimationRevision() > openedRevision);
    }

    @Test
    public void tracksTheItemIdentifierForDroppedItemEntities() {
        MiniMapTracker tracker = new MiniMapTracker();
        tracker.reset(1, UUID.randomUUID());
        tracker.addEntity(42, MiniMapEntity.Kind.ITEM,
                2.5D, 64D, -3.5D, 0F);

        MiniMapSnapshot updated = tracker.updateEntityItem(42, 1);

        assertEquals(1, updated.getEntities().size());
        MiniMapEntity item = updated.getEntities().get(0);
        assertEquals(MiniMapEntity.Kind.ITEM, item.getKind());
        assertEquals("stone", item.getItemIdentifier());
    }

    @Test
    public void crosshairFindsBlockAndHitFaceFromCameraRotation() {
        ChunkSection section = new ChunkSection(0, 32366, 0, 1);
        section.setBlock(1, 2, 3, 1);
        MiniMapTracker tracker = trackerWithChunk(section);
        tracker.setSelfPosition(1.5D, 1D, 1.5D, 0F, 0F, true);

        CrosshairTarget target = tracker.crosshairTarget(5D);

        assertEquals(CrosshairTarget.Kind.BLOCK, target.kind());
        assertEquals(1, target.blockX());
        assertEquals(2, target.blockY());
        assertEquals(3, target.blockZ());
        assertEquals(Direction.NORTH, target.face());
        assertEquals(1.5D, target.distance(), 0.0001D);
        assertEquals(0.5D, target.hitX() - target.blockX(), 0.0001D);
        assertEquals(0.62D, target.hitY() - target.blockY(), 0.0001D);
        assertEquals(0D, target.hitZ() - target.blockZ(), 0.0001D);
    }

    @Test
    public void crosshairOnlyHitsTheRenderedTorchStem() {
        ChunkSection section = new ChunkSection(0, 32366, 0, 1);
        section.setBlock(1, 2, 3, 3370);

        MiniMapTracker centered = trackerWithChunk(section);
        centered.setSelfPosition(1.5D, 1D, 1.5D, 0F, 0F, true);
        assertEquals(CrosshairTarget.Kind.BLOCK,
                centered.crosshairTarget(5D).kind());

        MiniMapTracker besideStem = trackerWithChunk(section);
        besideStem.setSelfPosition(1.1D, 1D, 1.5D, 0F, 0F, true);
        assertEquals(CrosshairTarget.Kind.MISS,
                besideStem.crosshairTarget(5D).kind());
    }

    @Test
    public void crosshairChoosesEntityBeforeBlock() {
        ChunkSection section = new ChunkSection(0, 32366, 0, 1);
        section.setBlock(1, 2, 4, 1);
        MiniMapTracker tracker = trackerWithChunk(section);
        tracker.setSelfPosition(1.5D, 1D, 1.5D, 0F, 0F, true);
        tracker.addPlayer(
                42, UUID.randomUUID(),
                1.5D, 1D, 2.8D, 0F);

        CrosshairTarget target = tracker.crosshairTarget(5D);

        assertEquals(CrosshairTarget.Kind.ENTITY, target.kind());
        assertEquals(42, target.entityId());
        assertEquals(1D, target.distance(), 0.0001D);
    }

    private static MiniMapTracker trackerWithChunk(ChunkSection section) {
        ByteBuf buffer = Unpooled.buffer();
        MinecraftTypes.writeChunkSection(buffer, section);
        byte[] data = new byte[buffer.readableBytes()];
        buffer.readBytes(data);
        buffer.release();
        MiniMapTracker tracker = new MiniMapTracker();
        tracker.reset(1, UUID.randomUUID());
        tracker.addChunk(0, 0, data);
        return tracker;
    }

    private static ChunkSection[] overworldSections() {
        ChunkSection[] sections = new ChunkSection[24];
        for (int index = 0; index < sections.length; index++) {
            sections[index] = new ChunkSection(0, 32366, 0, 1);
        }
        return sections;
    }

    private static byte[] encodeSections(ChunkSection[] sections) {
        ByteBuf buffer = Unpooled.buffer();
        for (ChunkSection section : sections) {
            MinecraftTypes.writeChunkSection(buffer, section);
        }
        byte[] data = new byte[buffer.readableBytes()];
        buffer.readBytes(data);
        buffer.release();
        return data;
    }
}
