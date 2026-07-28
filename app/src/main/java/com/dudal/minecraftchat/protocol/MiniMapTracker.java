package com.dudal.minecraftchat.protocol;

import org.cloudburstmc.nbt.NbtMap;
import org.geysermc.mcprotocollib.protocol.data.game.entity.player.PositionElement;
import org.geysermc.mcprotocollib.protocol.data.game.entity.object.Direction;
import org.geysermc.mcprotocollib.protocol.data.game.level.block.BlockEntityInfo;
import org.geysermc.mcprotocollib.protocol.data.game.level.block.BlockEntityType;
import org.geysermc.mcprotocollib.protocol.data.game.level.block.BlockChangeEntry;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

final class MiniMapTracker {
    private static final int CHUNK_WIDTH = 16;
    private static final double PLAYER_RADIUS = 0.3D;
    private static final double PLAYER_HEIGHT = 1.8D;
    private static final double CRAWLING_HEIGHT = 0.6D;
    private static final double LADDER_CLIP_EPSILON = 0.0001D;
    private static final double LADDER_CONTACT_TOLERANCE = 0.0002D;
    private static final double MAX_AUTO_STEP = 0.6D;
    private static final double SMALL_DROP = 0.08D;
    private static final double ENVIRONMENT_PROBE_RADIUS = PLAYER_RADIUS + 0.02D;
    private static final double[] ENVIRONMENT_HORIZONTAL_OFFSETS = {
            -ENVIRONMENT_PROBE_RADIUS, 0D, ENVIRONMENT_PROBE_RADIUS
    };
    private static final double[] ENVIRONMENT_VERTICAL_OFFSETS = {
            0.01D, 0.45D, 0.95D, 1.45D, PLAYER_HEIGHT - 0.01D
    };
    private final Map<Long, MiniMapChunk> loadedChunks = new HashMap<>();
    private final Map<Integer, TrackedPlayer> entities = new HashMap<>();
    private final Map<Integer, TrackedEntity> worldEntities = new HashMap<>();
    private final Map<UUID, String> playerNames = new HashMap<>();
    private final Map<Long, Boolean> chestOpenStates = new HashMap<>();
    private final Map<Long, List<String>> shelfItems = new HashMap<>();
    private final Map<Long, Boolean> shelfAlignItemsToBottom =
            new HashMap<>();
    private final Map<Long, List<String>> campfireItems = new HashMap<>();
    private final ThreadLocal<Boolean> suppressSnapshot =
            ThreadLocal.withInitial(() -> false);

    private int selfEntityId = -1;
    private int mountedVehicleEntityId = -1;
    private UUID selfProfileId;
    private boolean positionKnown;
    private double selfX;
    private double selfY;
    private double selfZ;
    private float yaw;
    private float pitch;
    private boolean onGround;
    private boolean crawling;
    private int terrainRevision;
    private int blockAnimationRevision;

    synchronized MiniMapSnapshot reset(int entityId, UUID profileId) {
        selfEntityId = entityId;
        selfProfileId = profileId;
        clearWorldData();
        return snapshot();
    }

    synchronized MiniMapSnapshot clearWorld() {
        clearWorldData();
        return snapshot();
    }

    synchronized MiniMapSnapshot clear() {
        selfEntityId = -1;
        selfProfileId = null;
        mountedVehicleEntityId = -1;
        playerNames.clear();
        clearWorldData();
        return MiniMapSnapshot.empty();
    }

    synchronized MiniMapSnapshot updatePlayers(List<PlayerView> players) {
        playerNames.clear();
        for (PlayerView player : players) {
            String name = player.getProfileName();
            playerNames.put(player.getId(), name == null || name.isBlank()
                    ? player.getName() : name);
        }
        return snapshot();
    }

    synchronized MiniMapSnapshot setSelfPosition(double x, double y, double z,
                                                  float newYaw, float newPitch,
                                                  boolean newOnGround) {
        positionKnown = true;
        selfX = x;
        selfY = y;
        selfZ = z;
        yaw = newYaw;
        pitch = newPitch;
        onGround = newOnGround;
        return snapshot();
    }

    synchronized MiniMapSnapshot correctSelfPosition(double x, double y, double z,
                                                      float newYaw, float newPitch,
                                                      List<PositionElement> relatives) {
        boolean hadPosition = positionKnown;
        selfX = relative(relatives, PositionElement.X) && hadPosition ? selfX + x : x;
        selfY = relative(relatives, PositionElement.Y) && hadPosition ? selfY + y : y;
        selfZ = relative(relatives, PositionElement.Z) && hadPosition ? selfZ + z : z;
        yaw = relative(relatives, PositionElement.Y_ROT) && hadPosition
                ? yaw + newYaw : newYaw;
        pitch = relative(relatives, PositionElement.X_ROT) && hadPosition
                ? pitch + newPitch : newPitch;
        positionKnown = true;
        if (!hadPosition) {
            onGround = true;
        }
        return snapshot();
    }

    synchronized MiniMapSnapshot moveSelf(MovementDirection direction, double distance) {
        return moveSelf(direction.x(), direction.z(), distance);
    }

    synchronized MiniMapSnapshot moveSelf(double inputX, double inputZ, double distance) {
        return moveSelfWithCollision(inputX, inputZ, distance).snapshot();
    }

    synchronized MiniMapSnapshot setSelfRotation(float newYaw, float newPitch) {
        yaw = wrapYaw(newYaw);
        pitch = Math.max(-89.9F, Math.min(89.9F, newPitch));
        return snapshot();
    }

    synchronized CrosshairTarget crosshairTarget(double maximumDistance) {
        if (!positionKnown || maximumDistance <= 0D) {
            return CrosshairTarget.miss();
        }
        double eyeHeight = crawling ? 0.42D : 1.62D;
        double originX = selfX;
        double originY = selfY + eyeHeight;
        double originZ = selfZ;
        double yawRadians = Math.toRadians(yaw);
        double pitchRadians = Math.toRadians(
                Math.max(-89D, Math.min(89D, pitch)));
        double horizontal = Math.cos(pitchRadians);
        double directionX = -Math.sin(yawRadians) * horizontal;
        double directionY = -Math.sin(pitchRadians);
        double directionZ = Math.cos(yawRadians) * horizontal;

        CrosshairTarget block = raycastBlocks(
                originX, originY, originZ,
                directionX, directionY, directionZ,
                maximumDistance);
        double entityLimit = Math.min(maximumDistance, block.distance());
        CrosshairTarget entity = raycastEntities(
                originX, originY, originZ,
                directionX, directionY, directionZ,
                entityLimit);
        return entity.kind() == CrosshairTarget.Kind.ENTITY
                ? entity : block;
    }

    /**
     * Uses the rail block's vanilla placement footprint instead of its thin
     * decorative strips. MinecartItem requires the packet position itself to
     * be a rail; hitting the support block below makes placement fail.
     */
    synchronized CrosshairTarget crosshairRailTarget(double maximumDistance) {
        if (!positionKnown || maximumDistance <= 0D) {
            return CrosshairTarget.miss();
        }
        double eyeHeight = crawling ? 0.42D : 1.62D;
        double yawRadians = Math.toRadians(yaw);
        double pitchRadians = Math.toRadians(
                Math.max(-89D, Math.min(89D, pitch)));
        double horizontal = Math.cos(pitchRadians);
        return raycastRailBlocks(
                selfX, selfY + eyeHeight, selfZ,
                -Math.sin(yawRadians) * horizontal,
                -Math.sin(pitchRadians),
                Math.cos(yawRadians) * horizontal,
                maximumDistance);
    }

    synchronized HorizontalMoveResult moveSelfWithCollision(
            double inputX, double inputZ, double distance) {
        if (!positionKnown) {
            return new HorizontalMoveResult(snapshot(), false, false);
        }
        double magnitude = Math.hypot(inputX, inputZ);
        if (magnitude < 0.001D) {
            return new HorizontalMoveResult(snapshot(), false, false);
        }
        double scale = Math.min(1D, magnitude) * distance / magnitude;
        double deltaX = inputX * scale;
        double deltaZ = inputZ * scale;
        boolean collidedX = tryHorizontalMove(selfX + deltaX, selfZ);
        boolean collidedZ = tryHorizontalMove(selfX, selfZ + deltaZ);
        return new HorizontalMoveResult(snapshot(), collidedX, collidedZ);
    }

    private static float wrapYaw(float value) {
        float wrapped = value % 360F;
        if (wrapped <= -180F) wrapped += 360F;
        if (wrapped > 180F) wrapped -= 360F;
        return wrapped;
    }

    private boolean tryHorizontalMove(double nextX, double nextZ) {
        LadderMoveClip ladderClip = clipHorizontalMoveToLadders(nextX, nextZ);
        nextX = ladderClip.x;
        nextZ = ladderClip.z;
        ThinBlockMoveClip thinClip =
                clipHorizontalMoveToThinBlocks(nextX, nextZ);
        nextX = thinClip.x;
        nextZ = thinClip.z;
        SupportProbe support = probeSupport(nextX, nextZ, selfY + PLAYER_HEIGHT);
        boolean normalBlocked =
                isHorizontalPositionBlocked(nextX, nextZ, support);
        if (normalBlocked) {
            SupportProbe crawlSupport =
                    probeSupport(nextX, nextZ, selfY + CRAWLING_HEIGHT);
            if (!isHorizontallyBlocked(crawlSupport)
                    && canOccupyVolume(
                            nextX, selfY, nextZ, CRAWLING_HEIGHT)) {
                crawling = true;
                applyHorizontalPosition(nextX, nextZ, crawlSupport);
                return ladderClip.collided || thinClip.collided;
            }
            // Vanilla clips the requested movement to the collision face.
            // Cancelling the whole axis leaves the player roughly one full
            // movement tick away from a wall. With a ladder on that wall the
            // player's hit box therefore never reaches the ladder's thin
            // collision shape and climbing can never begin.
            double startX = selfX;
            double startZ = selfZ;
            double clearFraction = 0D;
            double blockedFraction = 1D;
            SupportProbe clearSupport = probeSupport(
                    startX, startZ, selfY + PLAYER_HEIGHT);
            for (int iteration = 0; iteration < 14; iteration++) {
                double candidateFraction =
                        (clearFraction + blockedFraction) * 0.5D;
                double candidateX =
                        startX + (nextX - startX) * candidateFraction;
                double candidateZ =
                        startZ + (nextZ - startZ) * candidateFraction;
                SupportProbe candidateSupport = probeSupport(
                        candidateX, candidateZ, selfY + PLAYER_HEIGHT);
                if (isHorizontalPositionBlocked(
                        candidateX, candidateZ, candidateSupport)) {
                    blockedFraction = candidateFraction;
                } else {
                    clearFraction = candidateFraction;
                    clearSupport = candidateSupport;
                }
            }
            if (clearFraction > 0.0001D) {
                applyHorizontalPosition(
                        startX + (nextX - startX) * clearFraction,
                        startZ + (nextZ - startZ) * clearFraction,
                        clearSupport);
            }
            return true;
        }
        crawling = false;
        applyHorizontalPosition(nextX, nextZ, support);
        return ladderClip.collided || thinClip.collided;
    }

    private boolean isHorizontalPositionBlocked(
            double x, double z, SupportProbe support) {
        if (isHorizontallyBlocked(support)) return true;
        if (canOccupyVolume(x, selfY, z, PLAYER_HEIGHT)) return false;
        return !onGround || Double.isNaN(support.floorY)
                || support.floorY < selfY - SMALL_DROP
                || support.floorY > selfY + MAX_AUTO_STEP
                || !canOccupyVolume(
                        x, support.floorY, z, PLAYER_HEIGHT);
    }

    private LadderMoveClip clipHorizontalMoveToLadders(
            double requestedX, double requestedZ) {
        double clippedX = requestedX;
        double clippedZ = requestedZ;
        boolean collided = false;
        int minimumY = (int) Math.floor(selfY);
        int maximumY = (int) Math.floor(selfY + PLAYER_HEIGHT - 0.001D);
        int minimumX = (int) Math.floor(
                Math.min(selfX, requestedX) - PLAYER_RADIUS) - 1;
        int maximumX = (int) Math.floor(
                Math.max(selfX, requestedX) + PLAYER_RADIUS) + 1;
        int minimumZ = (int) Math.floor(
                Math.min(selfZ, requestedZ) - PLAYER_RADIUS) - 1;
        int maximumZ = (int) Math.floor(
                Math.max(selfZ, requestedZ) + PLAYER_RADIUS) + 1;
        boolean movingX = Math.abs(requestedX - selfX) > 0.000001D;
        boolean movingZ = Math.abs(requestedZ - selfZ) > 0.000001D;
        for (int blockY = minimumY; blockY <= maximumY; blockY++) {
            for (int blockX = minimumX; blockX <= maximumX; blockX++) {
                for (int blockZ = minimumZ; blockZ <= maximumZ; blockZ++) {
                    int state = blockStateAt(blockX, blockY, blockZ);
                    BlockMovementProperties26_2.LadderCollisionBox box =
                            BlockMovementProperties26_2.ladderCollisionBox(
                                    state, blockX, blockZ);
                    if (box == null) continue;
                    if (movingX && overlaps(
                            selfZ - PLAYER_RADIUS, selfZ + PLAYER_RADIUS,
                            box.minZ(), box.maxZ())) {
                        if (requestedX > selfX
                                && selfX + PLAYER_RADIUS
                                        <= box.minX() + LADDER_CLIP_EPSILON
                                && requestedX + PLAYER_RADIUS > box.minX()) {
                            clippedX = Math.min(clippedX,
                                    box.minX() - PLAYER_RADIUS
                                            - LADDER_CLIP_EPSILON);
                            collided = true;
                        } else if (requestedX < selfX
                                && selfX - PLAYER_RADIUS
                                        >= box.maxX() - LADDER_CLIP_EPSILON
                                && requestedX - PLAYER_RADIUS < box.maxX()) {
                            clippedX = Math.max(clippedX,
                                    box.maxX() + PLAYER_RADIUS
                                            + LADDER_CLIP_EPSILON);
                            collided = true;
                        }
                    }
                    if (movingZ && overlaps(
                            selfX - PLAYER_RADIUS, selfX + PLAYER_RADIUS,
                            box.minX(), box.maxX())) {
                        if (requestedZ > selfZ
                                && selfZ + PLAYER_RADIUS
                                        <= box.minZ() + LADDER_CLIP_EPSILON
                                && requestedZ + PLAYER_RADIUS > box.minZ()) {
                            clippedZ = Math.min(clippedZ,
                                    box.minZ() - PLAYER_RADIUS
                                            - LADDER_CLIP_EPSILON);
                            collided = true;
                        } else if (requestedZ < selfZ
                                && selfZ - PLAYER_RADIUS
                                        >= box.maxZ() - LADDER_CLIP_EPSILON
                                && requestedZ - PLAYER_RADIUS < box.maxZ()) {
                            clippedZ = Math.max(clippedZ,
                                    box.maxZ() + PLAYER_RADIUS
                                            + LADDER_CLIP_EPSILON);
                            collided = true;
                        }
                    }
                }
            }
        }
        return new LadderMoveClip(clippedX, clippedZ, collided);
    }

    private ThinBlockMoveClip clipHorizontalMoveToThinBlocks(
            double requestedX, double requestedZ) {
        double clippedX = requestedX;
        double clippedZ = requestedZ;
        boolean collided = false;
        int minimumY = (int) Math.floor(selfY);
        int maximumY = (int) Math.floor(
                selfY + currentCollisionHeight() - 0.001D);
        int minimumX = (int) Math.floor(
                Math.min(selfX, requestedX) - PLAYER_RADIUS) - 1;
        int maximumX = (int) Math.floor(
                Math.max(selfX, requestedX) + PLAYER_RADIUS) + 1;
        int minimumZ = (int) Math.floor(
                Math.min(selfZ, requestedZ) - PLAYER_RADIUS) - 1;
        int maximumZ = (int) Math.floor(
                Math.max(selfZ, requestedZ) + PLAYER_RADIUS) + 1;
        boolean movingX = Math.abs(requestedX - selfX) > 0.000001D;
        boolean movingZ = Math.abs(requestedZ - selfZ) > 0.000001D;
        for (int blockY = minimumY; blockY <= maximumY; blockY++) {
            for (int blockX = minimumX; blockX <= maximumX; blockX++) {
                for (int blockZ = minimumZ; blockZ <= maximumZ; blockZ++) {
                    int state = blockStateAt(blockX, blockY, blockZ);
                    if (!BlockMovementProperties26_2
                            .isVerticalThinCollision(state)) {
                        continue;
                    }
                    BlockMovementProperties26_2.CollisionBox box =
                            BlockMovementProperties26_2.collisionBox(
                                    state, blockX, blockY, blockZ);
                    if (box == null
                            || !overlaps(
                                    selfY,
                                    selfY + currentCollisionHeight(),
                                    box.minY(), box.maxY())) {
                        continue;
                    }
                    if (movingX && overlaps(
                            selfZ - PLAYER_RADIUS, selfZ + PLAYER_RADIUS,
                            box.minZ(), box.maxZ())) {
                        if (requestedX > selfX
                                && selfX + PLAYER_RADIUS <= box.minX()
                                && requestedX + PLAYER_RADIUS > box.minX()) {
                            clippedX = Math.min(
                                    clippedX, box.minX() - PLAYER_RADIUS
                                            - LADDER_CLIP_EPSILON);
                            collided = true;
                        } else if (requestedX < selfX
                                && selfX - PLAYER_RADIUS >= box.maxX()
                                && requestedX - PLAYER_RADIUS < box.maxX()) {
                            clippedX = Math.max(
                                    clippedX, box.maxX() + PLAYER_RADIUS
                                            + LADDER_CLIP_EPSILON);
                            collided = true;
                        }
                    }
                    if (movingZ && overlaps(
                            selfX - PLAYER_RADIUS, selfX + PLAYER_RADIUS,
                            box.minX(), box.maxX())) {
                        if (requestedZ > selfZ
                                && selfZ + PLAYER_RADIUS <= box.minZ()
                                && requestedZ + PLAYER_RADIUS > box.minZ()) {
                            clippedZ = Math.min(
                                    clippedZ, box.minZ() - PLAYER_RADIUS
                                            - LADDER_CLIP_EPSILON);
                            collided = true;
                        } else if (requestedZ < selfZ
                                && selfZ - PLAYER_RADIUS >= box.maxZ()
                                && requestedZ - PLAYER_RADIUS < box.maxZ()) {
                            clippedZ = Math.max(
                                    clippedZ, box.maxZ() + PLAYER_RADIUS
                                            + LADDER_CLIP_EPSILON);
                            collided = true;
                        }
                    }
                }
            }
        }
        return new ThinBlockMoveClip(clippedX, clippedZ, collided);
    }

    private static boolean overlaps(
            double firstMin, double firstMax,
            double secondMin, double secondMax) {
        return firstMax > secondMin && firstMin < secondMax;
    }

    private boolean isHorizontallyBlocked(SupportProbe support) {
        // Auto-step is only available while standing on the ground. Applying
        // the 0.6-block step allowance in mid-air lets a climbing player pass
        // through the ladder's backing block once their feet rise near its
        // top, which also makes later ladder contact unpredictable.
        double stepAllowance = onGround ? MAX_AUTO_STEP : 0.001D;
        return support.blocked(selfY + stepAllowance);
    }

    private void applyHorizontalPosition(
            double nextX, double nextZ, SupportProbe support) {
        selfX = nextX;
        selfZ = nextZ;
        if (support.loaded) {
            if (Double.isNaN(support.floorY)) {
                onGround = false;
            } else if (support.floorY <= selfY + 0.001D
                    && selfY - support.floorY <= SMALL_DROP) {
                // A ladder ascent leaves the locally predicted player marked
                // airborne. Once their feet reach the top surface, establish
                // a real landing even if the previous tick was not grounded.
                selfY = support.floorY;
                onGround = true;
            } else if (onGround && support.floorY >= selfY - SMALL_DROP) {
                selfY = support.floorY;
                onGround = true;
            } else if (onGround) {
                onGround = false;
            }
        }
    }

    synchronized MiniMapSnapshot settleOnSupportIfClose(
            double maximumDrop) {
        if (!positionKnown || maximumDrop < 0D) return snapshot();
        SupportProbe support =
                probeSupport(selfX, selfZ, selfY + MAX_AUTO_STEP);
        if (support.loaded && !Double.isNaN(support.floorY)
                && support.floorY <= selfY + 0.001D
                && selfY - support.floorY <= maximumDrop) {
            selfY = support.floorY;
            onGround = true;
        }
        return snapshot();
    }

    synchronized boolean loseGroundIfUnsupported() {
        if (!positionKnown || !onGround) return false;
        SupportProbe support =
                probeSupport(selfX, selfZ, selfY + 0.001D);
        if (!support.loaded
                || !Double.isNaN(support.floorY)
                && support.floorY >= selfY - 0.001D) {
            return false;
        }
        onGround = false;
        return true;
    }

    synchronized MiniMapSnapshot holdAtLadderTopIfClose(
            double maximumDistance) {
        if (!positionKnown || maximumDistance < 0D) return null;
        ClimbableBelow below = ladderTopImmediatelyBelow(maximumDistance);
        if (below == null) return null;
        selfY = below.blockY + 1D;
        onGround = false;
        return snapshot();
    }

    synchronized boolean isAtLadderTopEdge(double maximumDistance) {
        return positionKnown && maximumDistance >= 0D
                && ladderTopImmediatelyBelow(maximumDistance) != null;
    }

    private ClimbableBelow ladderTopImmediatelyBelow(
            double maximumDistance) {
        ClimbableBelow below = climbableImmediatelyBelow(1.05D);
        if (below == null) return null;
        int aboveState =
                blockStateAt(below.blockX, below.blockY + 1, below.blockZ);
        if (!BlockMovementProperties26_2.isLadder(below.state)
                || BlockMovementProperties26_2.isClimbable(aboveState)) {
            return null;
        }
        double ladderTopY = below.blockY + 1D;
        if (Math.abs(selfY - ladderTopY) > maximumDistance + 0.0001D) {
            return null;
        }
        return below;
    }

    synchronized MiniMapSnapshot moveSelfVertically(double deltaY) {
        if (!positionKnown) return snapshot();
        double nextY = selfY + deltaY;
        if (deltaY > 0 && !canOccupyAt(nextY)) {
            return snapshot();
        }
        SupportProbe support = probeSupport(selfX, selfZ, selfY + MAX_AUTO_STEP);
        if (deltaY <= 0 && !Double.isNaN(support.floorY)
                && nextY <= support.floorY && selfY >= support.floorY - 0.001D) {
            selfY = support.floorY;
            onGround = true;
        } else {
            selfY = nextY;
            onGround = false;
        }
        return snapshot();
    }

    synchronized MiniMapSnapshot moveSelfVerticallyThroughClimbable(double deltaY) {
        if (!positionKnown) return snapshot();
        double nextY = selfY + deltaY;
        if (deltaY <= 0 || canOccupyAt(nextY)) {
            selfY = nextY;
            onGround = false;
        }
        return snapshot();
    }

    synchronized MovementEnvironment movementEnvironment() {
        if (!positionKnown) return MovementEnvironment.NORMAL;
        return movementEnvironmentAt(selfX, selfY, selfZ);
    }

    synchronized boolean isEyeInWater() {
        if (!positionKnown) return false;
        double eyeHeight = crawling ? 0.42D : 1.62D;
        return BlockMovementProperties26_2.isWater(blockStateAt(
                (int) Math.floor(selfX),
                (int) Math.floor(selfY + eyeHeight),
                (int) Math.floor(selfZ)));
    }

    synchronized boolean isCrawling() {
        return crawling;
    }

    synchronized boolean canClimbWithInput(
            double inputX, double inputZ, boolean horizontalCollision) {
        if (!positionKnown) return false;
        double magnitude = Math.hypot(inputX, inputZ);
        if (magnitude < 0.13D) return false;
        double directionX = inputX / magnitude;
        double directionZ = inputZ / magnitude;
        boolean touchingLadder = false;
        boolean touchingOtherClimbable = false;
        for (double offsetX : ENVIRONMENT_HORIZONTAL_OFFSETS) {
            for (double offsetZ : ENVIRONMENT_HORIZONTAL_OFFSETS) {
                for (double offsetY : ENVIRONMENT_VERTICAL_OFFSETS) {
                    int blockX = (int) Math.floor(selfX + offsetX);
                    int blockY = (int) Math.floor(selfY + offsetY);
                    int blockZ = (int) Math.floor(selfZ + offsetZ);
                    int state = blockStateAt(blockX, blockY, blockZ);
                    if (BlockMovementProperties26_2.isLadder(state)) {
                        if (!BlockMovementProperties26_2.ladderTouchesPlayer(
                                state, blockX, blockZ,
                                selfX, selfZ,
                                PLAYER_RADIUS + LADDER_CONTACT_TOLERANCE)) {
                            continue;
                        }
                        touchingLadder = true;
                        if (BlockMovementProperties26_2.ladderBackingAlignment(
                                state, directionX, directionZ) >= 0.45D) {
                            return horizontalCollision;
                        }
                    } else if (BlockMovementProperties26_2.isClimbable(state)
                            && !BlockMovementProperties26_2.isScaffolding(state)) {
                        touchingOtherClimbable = true;
                    }
                }
            }
        }
        // A ladder uses its known facing as well as the collision flag. Merely
        // touching the thin rung is not sufficient: climbing before reaching
        // the backing wall makes the server reject the upward movement. Other
        // climbable blocks do not expose a single backing direction.
        return !touchingLadder && touchingOtherClimbable && horizontalCollision;
    }

    synchronized boolean isClimbableImmediatelyBelow(double maximumDistance) {
        return climbableImmediatelyBelow(maximumDistance) != null;
    }

    synchronized boolean isMovingTowardLadderBackingBelow(
            double inputX, double inputZ, double maximumDistance) {
        ClimbableBelow below = climbableImmediatelyBelow(maximumDistance);
        if (below == null || !BlockMovementProperties26_2.isLadder(below.state)) {
            return false;
        }
        double magnitude = Math.hypot(inputX, inputZ);
        return magnitude > 0.001D
                && BlockMovementProperties26_2.ladderBackingAlignment(
                        below.state, inputX / magnitude, inputZ / magnitude)
                        >= 0.45D;
    }

    synchronized MiniMapSnapshot alignForLadderTopDescent(
            double maximumDistance, double maximumStep) {
        ClimbableBelow below = climbableImmediatelyBelow(maximumDistance);
        if (below == null || maximumStep <= 0D
                || !BlockMovementProperties26_2.isLadder(below.state)) {
            return snapshot();
        }
        double targetX = BlockMovementProperties26_2
                .ladderTopDescentTargetX(below.state, below.blockX);
        double targetZ = BlockMovementProperties26_2
                .ladderTopDescentTargetZ(below.state, below.blockZ);
        double deltaX = targetX - selfX;
        double deltaZ = targetZ - selfZ;
        double distance = Math.hypot(deltaX, deltaZ);
        if (distance <= 0.025D) return snapshot();
        double scale = Math.min(maximumStep, distance) / distance;
        tryHorizontalMove(selfX + deltaX * scale, selfZ);
        tryHorizontalMove(selfX, selfZ + deltaZ * scale);
        return snapshot();
    }

    private ClimbableBelow climbableImmediatelyBelow(double maximumDistance) {
        if (!positionKnown || maximumDistance <= 0D) return null;
        int probes = Math.max(1, (int) Math.ceil(maximumDistance / 0.2D));
        ClimbableBelow closest = null;
        double closestDistance = Double.POSITIVE_INFINITY;
        for (int probe = 1; probe <= probes; probe++) {
            double depth = maximumDistance * probe / probes;
            for (double offsetX : ENVIRONMENT_HORIZONTAL_OFFSETS) {
                for (double offsetZ : ENVIRONMENT_HORIZONTAL_OFFSETS) {
                    int blockX = (int) Math.floor(selfX + offsetX);
                    int blockY = (int) Math.floor(selfY - depth);
                    int blockZ = (int) Math.floor(selfZ + offsetZ);
                    int state = blockStateAt(blockX, blockY, blockZ);
                    if (BlockMovementProperties26_2.isClimbable(state)
                            && !BlockMovementProperties26_2.isScaffolding(state)) {
                        double distance = depth + Math.hypot(
                                blockX + 0.5D - selfX,
                                blockZ + 0.5D - selfZ);
                        if (distance < closestDistance) {
                            closestDistance = distance;
                            closest = new ClimbableBelow(
                                    blockX, blockY, blockZ, state);
                        }
                    }
                }
            }
        }
        return closest;
    }

    synchronized MovementEnvironment movementEnvironmentAhead(
            double inputX, double inputZ, double distance) {
        if (!positionKnown) return MovementEnvironment.NORMAL;
        double magnitude = Math.hypot(inputX, inputZ);
        if (magnitude < 0.001D) {
            return movementEnvironmentAt(selfX, selfY, selfZ);
        }
        return movementEnvironmentAt(
                selfX + inputX / magnitude * distance,
                selfY,
                selfZ + inputZ / magnitude * distance);
    }

    synchronized MovementEnvironment movementEnvironmentFacing(double distance) {
        if (!positionKnown) return MovementEnvironment.NORMAL;
        double radians = Math.toRadians(yaw);
        return movementEnvironmentAhead(
                -Math.sin(radians), Math.cos(radians), distance);
    }

    synchronized MiniMapSnapshot moveSelfFacing(double distance) {
        if (!positionKnown) return snapshot();
        double radians = Math.toRadians(yaw);
        return moveSelf(-Math.sin(radians), Math.cos(radians), distance);
    }

    private MovementEnvironment movementEnvironmentAt(
            double x, double feetY, double z) {
        boolean water = false;
        boolean lava = false;
        boolean climbable = false;
        boolean scaffolding = false;
        for (double offsetX : ENVIRONMENT_HORIZONTAL_OFFSETS) {
            for (double offsetZ : ENVIRONMENT_HORIZONTAL_OFFSETS) {
                for (double offsetY : ENVIRONMENT_VERTICAL_OFFSETS) {
                    int blockX = (int) Math.floor(x + offsetX);
                    int blockY = (int) Math.floor(feetY + offsetY);
                    int blockZ = (int) Math.floor(z + offsetZ);
                    int state = blockStateAt(blockX, blockY, blockZ);
                    water |= BlockMovementProperties26_2.isWater(state);
                    lava |= BlockMovementProperties26_2.isLava(state);
                    boolean touchesClimbable =
                            !BlockMovementProperties26_2.isLadder(state)
                                    || BlockMovementProperties26_2
                                            .ladderTouchesPlayer(
                                                    state, blockX, blockZ,
                                                    x, z,
                                                    PLAYER_RADIUS
                                                            + LADDER_CONTACT_TOLERANCE);
                    climbable |= touchesClimbable
                            && BlockMovementProperties26_2.isClimbable(state);
                    scaffolding |= BlockMovementProperties26_2.isScaffolding(state);
                }
            }
        }
        return new MovementEnvironment(water, lava, climbable, scaffolding);
    }

    synchronized MiniMapSnapshot setSelfY(double y, boolean newOnGround) {
        if (positionKnown) {
            selfY = y;
            onGround = newOnGround;
        }
        return snapshot();
    }

    synchronized MiniMapSnapshot addChunk(int x, int z) {
        loadedChunks.put(MiniMapSnapshot.chunkKey(x, z), MiniMapChunk.empty());
        terrainRevision++;
        return snapshot();
    }

    MiniMapSnapshot addChunk(int x, int z, byte[] chunkData) {
        return addChunk(x, z, chunkData, null);
    }

    MiniMapSnapshot addChunk(
            int x, int z, byte[] chunkData, long[] surfaceHeightmap) {
        // Palette decoding and surface extraction are bulk work. Keep them
        // outside this monitor so movement and chat-side state never wait.
        MiniMapChunk decoded = MiniMapChunk.decode(chunkData, surfaceHeightmap);
        synchronized (this) {
            loadedChunks.put(MiniMapSnapshot.chunkKey(x, z), decoded);
            terrainRevision++;
            return snapshot();
        }
    }

    synchronized MiniMapSnapshot removeChunk(int x, int z) {
        loadedChunks.remove(MiniMapSnapshot.chunkKey(x, z));
        shelfItems.entrySet().removeIf(entry ->
                Math.floorDiv(blockX(entry.getKey()), CHUNK_WIDTH) == x
                        && Math.floorDiv(blockZ(entry.getKey()), CHUNK_WIDTH)
                        == z);
        shelfAlignItemsToBottom.entrySet().removeIf(entry ->
                Math.floorDiv(blockX(entry.getKey()), CHUNK_WIDTH) == x
                        && Math.floorDiv(blockZ(entry.getKey()), CHUNK_WIDTH)
                        == z);
        campfireItems.entrySet().removeIf(entry ->
                Math.floorDiv(blockX(entry.getKey()), CHUNK_WIDTH) == x
                        && Math.floorDiv(blockZ(entry.getKey()), CHUNK_WIDTH)
                        == z);
        terrainRevision++;
        return snapshot();
    }

    synchronized MiniMapSnapshot updateChunkBlockEntities(
            int chunkX, int chunkZ, BlockEntityInfo[] blockEntities) {
        shelfItems.entrySet().removeIf(entry ->
                Math.floorDiv(blockX(entry.getKey()), CHUNK_WIDTH) == chunkX
                        && Math.floorDiv(blockZ(entry.getKey()), CHUNK_WIDTH)
                        == chunkZ);
        shelfAlignItemsToBottom.entrySet().removeIf(entry ->
                Math.floorDiv(blockX(entry.getKey()), CHUNK_WIDTH) == chunkX
                        && Math.floorDiv(blockZ(entry.getKey()), CHUNK_WIDTH)
                        == chunkZ);
        campfireItems.entrySet().removeIf(entry ->
                Math.floorDiv(blockX(entry.getKey()), CHUNK_WIDTH) == chunkX
                        && Math.floorDiv(blockZ(entry.getKey()), CHUNK_WIDTH)
                        == chunkZ);
        if (blockEntities != null) {
            for (BlockEntityInfo blockEntity : blockEntities) {
                if (blockEntity != null
                        && blockEntity.getType() == BlockEntityType.SHELF) {
                    putShelfItems(
                            chunkX * CHUNK_WIDTH + blockEntity.getX(),
                            blockEntity.getY(),
                            chunkZ * CHUNK_WIDTH + blockEntity.getZ(),
                            blockEntity.getNbt());
                } else if (blockEntity != null
                        && blockEntity.getType() == BlockEntityType.CAMPFIRE) {
                    putCampfireItems(
                            chunkX * CHUNK_WIDTH + blockEntity.getX(),
                            blockEntity.getY(),
                            chunkZ * CHUNK_WIDTH + blockEntity.getZ(),
                            blockEntity.getNbt());
                }
            }
        }
        terrainRevision++;
        return snapshot();
    }

    synchronized MiniMapSnapshot updateBlockEntity(
            int x, int y, int z, BlockEntityType type, NbtMap nbt) {
        if (type == BlockEntityType.SHELF) {
            putShelfItems(x, y, z, nbt);
            terrainRevision++;
        } else if (type == BlockEntityType.CAMPFIRE) {
            putCampfireItems(x, y, z, nbt);
            terrainRevision++;
        }
        return snapshot();
    }

    private void putShelfItems(int x, int y, int z, NbtMap nbt) {
        long key = MiniMapSnapshot.blockKey(x, y, z);
        List<String> parsed = parseShelfItems(nbt);
        if (parsed.stream().allMatch(String::isBlank)) {
            shelfItems.remove(key);
            shelfAlignItemsToBottom.remove(key);
        } else {
            shelfItems.put(key, parsed);
            Object align = nbt == null
                    ? null : nbt.get("align_items_to_bottom");
            boolean alignToBottom = align instanceof Boolean value
                    ? value : align instanceof Number number
                    && number.intValue() != 0;
            shelfAlignItemsToBottom.put(key, alignToBottom);
        }
    }

    static List<String> parseShelfItems(NbtMap nbt) {
        return parseDisplayItems(nbt, 3);
    }

    private void putCampfireItems(int x, int y, int z, NbtMap nbt) {
        long key = MiniMapSnapshot.blockKey(x, y, z);
        List<String> parsed = parseDisplayItems(nbt, 4);
        if (parsed.stream().allMatch(String::isBlank)) {
            campfireItems.remove(key);
        } else {
            campfireItems.put(key, parsed);
        }
    }

    private static List<String> parseDisplayItems(NbtMap nbt, int count) {
        ArrayList<String> result = new ArrayList<>();
        for (int index = 0; index < count; index++) result.add("");
        if (nbt == null) return List.copyOf(result);
        Object rawItems = nbt.get("Items");
        if (!(rawItems instanceof List<?>)) rawItems = nbt.get("items");
        if (!(rawItems instanceof List<?> items)) return List.copyOf(result);
        int fallbackSlot = 0;
        for (Object rawItem : items) {
            if (!(rawItem instanceof Map<?, ?> item)) continue;
            int slot = numeric(item.get("Slot"),
                    numeric(item.get("slot"), fallbackSlot));
            fallbackSlot++;
            if (slot < 0 || slot >= result.size()) continue;
            String identifier = findItemIdentifier(item);
            if (!identifier.isBlank()) result.set(slot, identifier);
        }
        return List.copyOf(result);
    }

    private static int numeric(Object value, int fallback) {
        return value instanceof Number number ? number.intValue() : fallback;
    }

    private static String findItemIdentifier(Object value) {
        if (value instanceof String text) {
            return text.matches("[a-z0-9_.-]+:[a-z0-9_./-]+") ? text : "";
        }
        if (value instanceof Number number) {
            return ItemIdentifiers26_2.identifier(number.intValue());
        }
        if (value instanceof Map<?, ?> map) {
            for (String key : List.of("id", "Id", "item", "Item")) {
                String found = findItemIdentifier(map.get(key));
                if (!found.isBlank()) return found;
            }
            for (Object child : map.values()) {
                String found = findItemIdentifier(child);
                if (!found.isBlank()) return found;
            }
        } else if (value instanceof Iterable<?> values) {
            for (Object child : values) {
                String found = findItemIdentifier(child);
                if (!found.isBlank()) return found;
            }
        }
        return "";
    }

    private static int blockX(long key) {
        return (int) (key >> 38);
    }

    private static int blockZ(long key) {
        return (int) (key << 26 >> 38);
    }

    synchronized MiniMapSnapshot updateBlock(BlockChangeEntry entry) {
        if (entry == null) return snapshot();
        int x = entry.getPosition().getX();
        int y = entry.getPosition().getY();
        int z = entry.getPosition().getZ();
        int chunkX = Math.floorDiv(x, CHUNK_WIDTH);
        int chunkZ = Math.floorDiv(z, CHUNK_WIDTH);
        MiniMapChunk chunk = loadedChunks.get(
                MiniMapSnapshot.chunkKey(chunkX, chunkZ));
        if (chunk != null) {
            chunk.updateBlock(Math.floorMod(x, CHUNK_WIDTH), y,
                    Math.floorMod(z, CHUNK_WIDTH), entry.getBlock());
            terrainRevision++;
        }
        return snapshot();
    }

    synchronized MiniMapSnapshot updateBlocks(BlockChangeEntry[] entries) {
        if (entries != null) {
            for (BlockChangeEntry entry : entries) {
                updateBlock(entry);
            }
        }
        return snapshot();
    }

    synchronized MiniMapSnapshot updateChestViewers(
            int blockX, int blockY, int blockZ, int viewers) {
        long key = MiniMapSnapshot.blockKey(blockX, blockY, blockZ);
        boolean open = viewers > 0;
        Boolean previous = chestOpenStates.put(key, open);
        if (previous == null || previous != open) {
            blockAnimationRevision++;
        }
        return snapshot();
    }

    synchronized MiniMapSnapshot addPlayer(int entityId, UUID id,
                                           double x, double y, double z) {
        return addPlayer(entityId, id, x, y, z, 0F);
    }

    synchronized MiniMapSnapshot addPlayer(int entityId, UUID id,
                                           double x, double y, double z,
                                           float entityYaw) {
        if (entityId != selfEntityId && !id.equals(selfProfileId)) {
            entities.put(entityId,
                    new TrackedPlayer(id, x, y, z, entityYaw));
        }
        return snapshot();
    }

    synchronized MiniMapSnapshot addEntity(
            int entityId, MiniMapEntity.Kind kind,
            double x, double y, double z, float entityYaw) {
        return addEntity(entityId, kind, kind.name().toLowerCase(),
                x, y, z, entityYaw);
    }

    synchronized MiniMapSnapshot addEntity(
            int entityId, MiniMapEntity.Kind kind, String typeIdentifier,
            double x, double y, double z, float entityYaw) {
        if (entityId != selfEntityId) {
            worldEntities.put(entityId,
                    new TrackedEntity(kind, typeIdentifier,
                            x, y, z, entityYaw));
        }
        return snapshot();
    }

    synchronized MiniMapSnapshot updateEntityItem(
            int entityId, int itemId) {
        TrackedEntity entity = worldEntities.get(entityId);
        if (entity != null && entity.kind == MiniMapEntity.Kind.ITEM) {
            entity.itemIdentifier = ItemIdentifiers26_2.identifier(itemId);
        }
        return snapshot();
    }

    synchronized MiniMapSnapshot animateMinecartHit(
            int entityId, long nowMillis) {
        TrackedEntity entity = worldEntities.get(entityId);
        if (entity == null || entity.kind != MiniMapEntity.Kind.MINECART) {
            return snapshot();
        }
        float elapsedTicks = entity.hitAnimationStartedAtMillis <= 0L
                ? Float.MAX_VALUE
                : Math.max(0F, nowMillis - entity.hitAnimationStartedAtMillis)
                / 50F;
        float remainingDamage = Math.max(0F,
                entity.hitDamage - elapsedTicks);
        entity.hitDamage = Math.min(40F, remainingDamage + 10F);
        entity.hitDirection = -entity.hitDirection;
        entity.hitAnimationStartedAtMillis = nowMillis;
        return snapshot();
    }

    synchronized MiniMapSnapshot animateEntityHurt(
            int entityId, long nowMillis) {
        if (entityId == selfEntityId) return snapshot();
        TrackedPlayer player = entities.get(entityId);
        if (player != null) {
            player.hurtAnimationStartedAtMillis = Math.max(1L, nowMillis);
        }
        TrackedEntity entity = worldEntities.get(entityId);
        if (entity != null) {
            entity.hitAnimationStartedAtMillis = Math.max(1L, nowMillis);
        }
        return snapshot();
    }

    synchronized MiniMapSnapshot moveEntity(int entityId, double x, double y, double z) {
        if (entityId == selfEntityId) {
            if (positionKnown) {
                selfX += x;
                selfY += y;
                selfZ += z;
            }
        } else {
            TrackedPlayer player = entities.get(entityId);
            if (player != null) {
                player.recordMovement(x, y, z);
                player.x += x;
                player.y += y;
                player.z += z;
            } else {
                TrackedEntity entity = worldEntities.get(entityId);
                if (entity != null) {
                    entity.recordMovement(x, y, z);
                    entity.x += x;
                    entity.y += y;
                    entity.z += z;
                    syncMountedPassenger(entityId, entity);
                }
            }
        }
        return snapshot();
    }

    synchronized MiniMapSnapshot moveEntityAndRotate(
            int entityId, double x, double y, double z, float entityYaw) {
        moveEntity(entityId, x, y, z);
        return rotateEntity(entityId, entityYaw);
    }

    synchronized MiniMapSnapshot rotateEntity(int entityId, float entityYaw) {
        if (entityId == selfEntityId) {
            yaw = entityYaw;
        } else {
            TrackedPlayer player = entities.get(entityId);
            if (player != null) {
                player.yaw = entityYaw;
            } else {
                TrackedEntity entity = worldEntities.get(entityId);
                if (entity != null) entity.yaw = entityYaw;
            }
        }
        return snapshot();
    }

    synchronized MiniMapSnapshot setEntityPosition(int entityId, double x, double y, double z,
                                                    boolean newOnGround) {
        if (entityId == selfEntityId) {
            return setSelfPosition(x, y, z, yaw, pitch, newOnGround);
        }
        TrackedPlayer player = entities.get(entityId);
        if (player != null) {
            player.recordMovement(
                    x - player.x, y - player.y, z - player.z);
            player.x = x;
            player.y = y;
            player.z = z;
        } else {
            TrackedEntity entity = worldEntities.get(entityId);
            if (entity != null) {
                entity.recordMovement(
                        x - entity.x, y - entity.y, z - entity.z);
                entity.x = x;
                entity.y = y;
                entity.z = z;
                syncMountedPassenger(entityId, entity);
            }
        }
        return snapshot();
    }

    synchronized MiniMapSnapshot setEntityPosition(
            int entityId, double x, double y, double z,
            float entityYaw, boolean newOnGround) {
        setEntityPosition(entityId, x, y, z, newOnGround);
        return rotateEntity(entityId, entityYaw);
    }

    synchronized MiniMapSnapshot teleportEntity(int entityId, double x, double y, double z,
                                                 List<PositionElement> relatives,
                                                 boolean newOnGround) {
        if (entityId == selfEntityId) {
            correctSelfPosition(x, y, z, yaw, pitch, relatives);
            onGround = newOnGround;
            return snapshot();
        }
        TrackedPlayer player = entities.get(entityId);
        if (player != null) {
            double nextX = relative(relatives, PositionElement.X)
                    ? player.x + x : x;
            double nextY = relative(relatives, PositionElement.Y)
                    ? player.y + y : y;
            double nextZ = relative(relatives, PositionElement.Z)
                    ? player.z + z : z;
            player.recordMovement(
                    nextX - player.x, nextY - player.y, nextZ - player.z);
            player.x = nextX;
            player.y = nextY;
            player.z = nextZ;
        } else {
            TrackedEntity entity = worldEntities.get(entityId);
            if (entity != null) {
                double nextX = relative(relatives, PositionElement.X)
                        ? entity.x + x : x;
                double nextY = relative(relatives, PositionElement.Y)
                        ? entity.y + y : y;
                double nextZ = relative(relatives, PositionElement.Z)
                        ? entity.z + z : z;
                entity.recordMovement(
                        nextX - entity.x, nextY - entity.y,
                        nextZ - entity.z);
                entity.x = nextX;
                entity.y = nextY;
                entity.z = nextZ;
                syncMountedPassenger(entityId, entity);
            }
        }
        return snapshot();
    }

    synchronized MiniMapSnapshot teleportEntity(
            int entityId, double x, double y, double z, float entityYaw,
            List<PositionElement> relatives, boolean newOnGround) {
        teleportEntity(entityId, x, y, z, relatives, newOnGround);
        if (relative(relatives, PositionElement.Y_ROT)) {
            if (entityId == selfEntityId) {
                yaw += entityYaw;
            } else {
                TrackedPlayer player = entities.get(entityId);
                if (player != null) {
                    player.yaw += entityYaw;
                } else {
                    TrackedEntity entity = worldEntities.get(entityId);
                    if (entity != null) entity.yaw += entityYaw;
                }
            }
            return snapshot();
        }
        return rotateEntity(entityId, entityYaw);
    }

    synchronized MiniMapSnapshot removeEntities(int[] entityIds) {
        for (int entityId : entityIds) {
            entities.remove(entityId);
            worldEntities.remove(entityId);
            if (mountedVehicleEntityId == entityId) {
                mountedVehicleEntityId = -1;
            }
        }
        return snapshot();
    }

    synchronized MiniMapSnapshot setPassengers(
            int vehicleEntityId, int[] passengerIds) {
        boolean containsSelf = false;
        if (passengerIds != null) {
            for (int passengerId : passengerIds) {
                if (passengerId == selfEntityId) {
                    containsSelf = true;
                    break;
                }
            }
        }
        if (containsSelf) {
            mountedVehicleEntityId = vehicleEntityId;
            syncMountedPassenger(vehicleEntityId,
                    worldEntities.get(vehicleEntityId));
        } else if (mountedVehicleEntityId == vehicleEntityId) {
            mountedVehicleEntityId = -1;
        }
        return snapshot();
    }

    synchronized MiniMapSnapshot moveControlledVehicle(
            double x, double y, double z, float vehicleYaw) {
        if (mountedVehicleEntityId < 0) return snapshot();
        TrackedEntity vehicle = worldEntities.get(mountedVehicleEntityId);
        if (vehicle == null) return snapshot();
        vehicle.recordMovement(
                x - vehicle.x, y - vehicle.y, z - vehicle.z);
        vehicle.x = x;
        vehicle.y = y;
        vehicle.z = z;
        vehicle.yaw = vehicleYaw;
        syncMountedPassenger(mountedVehicleEntityId, vehicle);
        return snapshot();
    }

    synchronized VehicleState mountedVehicle() {
        if (mountedVehicleEntityId < 0) return null;
        TrackedEntity vehicle = worldEntities.get(mountedVehicleEntityId);
        return vehicle == null ? null : new VehicleState(
                mountedVehicleEntityId, vehicle.x, vehicle.y, vehicle.z,
                vehicle.yaw, onGround);
    }

    private void syncMountedPassenger(
            int vehicleEntityId, TrackedEntity vehicle) {
        if (vehicleEntityId != mountedVehicleEntityId || vehicle == null) {
            return;
        }
        positionKnown = true;
        selfX = vehicle.x;
        selfY = vehicle.y + passengerSeatOffset(vehicle.kind);
        selfZ = vehicle.z;
    }

    private static double passengerSeatOffset(MiniMapEntity.Kind kind) {
        return kind == MiniMapEntity.Kind.MINECART ? 0.35D : 0.55D;
    }

    private CrosshairTarget raycastBlocks(
            double originX, double originY, double originZ,
            double directionX, double directionY, double directionZ,
            double maximumDistance) {
        CrosshairTarget closest = CrosshairTarget.miss();
        double endX = originX + directionX * maximumDistance;
        double endY = originY + directionY * maximumDistance;
        double endZ = originZ + directionZ * maximumDistance;
        int minimumX = (int) Math.floor(Math.min(originX, endX)) - 1;
        int maximumX = (int) Math.floor(Math.max(originX, endX)) + 1;
        int minimumY = (int) Math.floor(Math.min(originY, endY)) - 1;
        int maximumY = (int) Math.floor(Math.max(originY, endY)) + 1;
        int minimumZ = (int) Math.floor(Math.min(originZ, endZ)) - 1;
        int maximumZ = (int) Math.floor(Math.max(originZ, endZ)) + 1;
        for (int blockY = minimumY; blockY <= maximumY; blockY++) {
            for (int blockX = minimumX; blockX <= maximumX; blockX++) {
                for (int blockZ = minimumZ; blockZ <= maximumZ; blockZ++) {
                    int stateId = blockStateAt(blockX, blockY, blockZ);
                    int shape = BlockRenderShape26_2.forState(stateId);
                    if (shape == BlockRenderShape26_2.AIR) continue;
                    OfficialBlockModels26_2.Model official =
                            OfficialBlockModels26_2.supportsFlatColorShape(shape)
                            ? OfficialBlockModels26_2.forState(stateId) : null;
                    if (official != null
                            && !official.isSimpleUnitCube()
                            && official.vertices().length >= 9) {
                        RayHit hit = rayModelIntersection(
                                originX, originY, originZ,
                                directionX, directionY, directionZ,
                                blockX, blockY, blockZ,
                                official.vertices(),
                                Math.min(maximumDistance,
                                        closest.distance()));
                        if (hit != null && hit.distance < closest.distance()) {
                            closest = CrosshairTarget.block(
                                    blockX, blockY, blockZ, hit.face,
                                    hit.x, hit.y, hit.z, hit.distance);
                        }
                        continue;
                    }
                    RayBox[] boxes = interactionBoxes(
                            stateId, shape, blockX, blockY, blockZ);
                    for (RayBox box : boxes) {
                        RayHit hit = rayBoxIntersection(
                                originX, originY, originZ,
                                directionX, directionY, directionZ,
                                box, Math.min(maximumDistance,
                                        closest.distance()));
                        if (hit == null || hit.distance >= closest.distance()) {
                            continue;
                        }
                        closest = CrosshairTarget.block(
                                blockX, blockY, blockZ, hit.face,
                                hit.x, hit.y, hit.z, hit.distance);
                    }
                }
            }
        }
        return closest;
    }

    private static RayHit rayModelIntersection(
            double originX, double originY, double originZ,
            double directionX, double directionY, double directionZ,
            int blockX, int blockY, int blockZ,
            float[] vertices, double maximumDistance) {
        RayHit closest = null;
        double limit = maximumDistance;
        for (int index = 0; index + 8 < vertices.length; index += 9) {
            double ax = blockX + vertices[index];
            double ay = blockY + vertices[index + 1];
            double az = blockZ + vertices[index + 2];
            double edge1X = vertices[index + 3] - vertices[index];
            double edge1Y = vertices[index + 4] - vertices[index + 1];
            double edge1Z = vertices[index + 5] - vertices[index + 2];
            double edge2X = vertices[index + 6] - vertices[index];
            double edge2Y = vertices[index + 7] - vertices[index + 1];
            double edge2Z = vertices[index + 8] - vertices[index + 2];
            double pX = directionY * edge2Z - directionZ * edge2Y;
            double pY = directionZ * edge2X - directionX * edge2Z;
            double pZ = directionX * edge2Y - directionY * edge2X;
            double determinant = edge1X * pX + edge1Y * pY + edge1Z * pZ;
            if (Math.abs(determinant) < 0.0000001D) continue;
            double inverse = 1D / determinant;
            double tX = originX - ax;
            double tY = originY - ay;
            double tZ = originZ - az;
            double u = (tX * pX + tY * pY + tZ * pZ) * inverse;
            if (u < -0.00001D || u > 1.00001D) continue;
            double qX = tY * edge1Z - tZ * edge1Y;
            double qY = tZ * edge1X - tX * edge1Z;
            double qZ = tX * edge1Y - tY * edge1X;
            double v = (directionX * qX + directionY * qY
                    + directionZ * qZ) * inverse;
            if (v < -0.00001D || u + v > 1.00001D) continue;
            double distance = (edge2X * qX + edge2Y * qY
                    + edge2Z * qZ) * inverse;
            if (distance < 0D || distance > limit) continue;
            double nx = edge1Y * edge2Z - edge1Z * edge2Y;
            double ny = edge1Z * edge2X - edge1X * edge2Z;
            double nz = edge1X * edge2Y - edge1Y * edge2X;
            if (nx * directionX + ny * directionY + nz * directionZ > 0D) {
                nx = -nx;
                ny = -ny;
                nz = -nz;
            }
            Direction face = directionForNormal(nx, ny, nz);
            closest = new RayHit(distance, face,
                    originX + directionX * distance,
                    originY + directionY * distance,
                    originZ + directionZ * distance);
            limit = distance;
        }
        return closest;
    }

    private static Direction directionForNormal(
            double x, double y, double z) {
        double absoluteX = Math.abs(x);
        double absoluteY = Math.abs(y);
        double absoluteZ = Math.abs(z);
        if (absoluteY >= absoluteX && absoluteY >= absoluteZ) {
            return y >= 0D ? Direction.UP : Direction.DOWN;
        }
        if (absoluteX >= absoluteZ) {
            return x >= 0D ? Direction.EAST : Direction.WEST;
        }
        return z >= 0D ? Direction.SOUTH : Direction.NORTH;
    }

    private CrosshairTarget raycastRailBlocks(
            double originX, double originY, double originZ,
            double directionX, double directionY, double directionZ,
            double maximumDistance) {
        CrosshairTarget closest = CrosshairTarget.miss();
        double endX = originX + directionX * maximumDistance;
        double endY = originY + directionY * maximumDistance;
        double endZ = originZ + directionZ * maximumDistance;
        int minimumX = (int) Math.floor(Math.min(originX, endX)) - 1;
        int maximumX = (int) Math.floor(Math.max(originX, endX)) + 1;
        int minimumY = (int) Math.floor(Math.min(originY, endY)) - 1;
        int maximumY = (int) Math.floor(Math.max(originY, endY)) + 1;
        int minimumZ = (int) Math.floor(Math.min(originZ, endZ)) - 1;
        int maximumZ = (int) Math.floor(Math.max(originZ, endZ)) + 1;
        for (int blockY = minimumY; blockY <= maximumY; blockY++) {
            for (int blockX = minimumX; blockX <= maximumX; blockX++) {
                for (int blockZ = minimumZ; blockZ <= maximumZ; blockZ++) {
                    int stateId = blockStateAt(blockX, blockY, blockZ);
                    if (BlockRenderShape26_2.forState(stateId)
                            != BlockRenderShape26_2.RAIL) continue;
                    int railShape = RedstoneRenderState26_2.railShape(stateId);
                    double height = railShape >= 2 && railShape <= 5
                            ? 1D : 2D / 16D;
                    RayBox box = localBox(blockX, blockY, blockZ,
                            0D, 1D, 0D, height, 0D, 1D);
                    RayHit hit = rayBoxIntersection(
                            originX, originY, originZ,
                            directionX, directionY, directionZ,
                            box, Math.min(maximumDistance, closest.distance()));
                    if (hit == null || hit.distance >= closest.distance()) {
                        continue;
                    }
                    closest = CrosshairTarget.block(
                            blockX, blockY, blockZ, hit.face,
                            hit.x, hit.y, hit.z, hit.distance);
                }
            }
        }
        return closest;
    }

    private CrosshairTarget raycastEntities(
            double originX, double originY, double originZ,
            double directionX, double directionY, double directionZ,
            double maximumDistance) {
        CrosshairTarget closest = CrosshairTarget.miss();
        for (Map.Entry<Integer, TrackedPlayer> entry : entities.entrySet()) {
            TrackedPlayer player = entry.getValue();
            RayBox box = new RayBox(
                    player.x - 0.3D, player.x + 0.3D,
                    player.y, player.y + 1.8D,
                    player.z - 0.3D, player.z + 0.3D);
            RayHit hit = rayBoxIntersection(
                    originX, originY, originZ,
                    directionX, directionY, directionZ,
                    box, Math.min(maximumDistance, closest.distance()));
            if (hit != null && hit.distance < closest.distance()) {
                closest = CrosshairTarget.entity(
                        entry.getKey(), player.x, player.y, player.z,
                        hit.x, hit.y, hit.z, hit.distance);
            }
        }
        for (Map.Entry<Integer, TrackedEntity> entry
                : worldEntities.entrySet()) {
            TrackedEntity entity = entry.getValue();
            if (entity.kind == MiniMapEntity.Kind.ITEM) continue;
            EntityDimensions26_2.Size dimensions =
                    EntityDimensions26_2.forEntity(
                            entity.typeIdentifier, entity.kind);
            double radius = dimensions.width() / 2D;
            double height = dimensions.height();
            RayBox box = new RayBox(
                    entity.x - radius, entity.x + radius,
                    entity.y, entity.y + height,
                    entity.z - radius, entity.z + radius);
            RayHit hit = rayBoxIntersection(
                    originX, originY, originZ,
                    directionX, directionY, directionZ,
                    box, Math.min(maximumDistance, closest.distance()));
            if (hit != null && hit.distance < closest.distance()) {
                closest = CrosshairTarget.entity(
                        entry.getKey(), entity.x, entity.y, entity.z,
                        hit.x, hit.y, hit.z, hit.distance);
            }
        }
        return closest;
    }

    private static RayBox[] interactionBoxes(
            int stateId, int shape,
            int blockX, int blockY, int blockZ) {
        if (shape == BlockRenderShape26_2.SLAB_BOTTOM) {
            return boxes(localBox(blockX, blockY, blockZ,
                    0D, 1D, 0D, 0.5D, 0D, 1D));
        }
        if (shape == BlockRenderShape26_2.SLAB_TOP) {
            return boxes(localBox(blockX, blockY, blockZ,
                    0D, 1D, 0.5D, 1D, 0D, 1D));
        }
        if (shape == BlockRenderShape26_2.CARPET) {
            return boxes(localBox(blockX, blockY, blockZ,
                    0D, 1D, 0D, 1D / 16D, 0D, 1D));
        }
        if (shape == BlockRenderShape26_2.PRESSURE_PLATE) {
            double height = RedstoneRenderState26_2.powered(stateId)
                    ? 1D / 32D : 1D / 16D;
            return boxes(localBox(blockX, blockY, blockZ,
                    1D / 16D, 15D / 16D,
                    0D, height,
                    1D / 16D, 15D / 16D));
        }
        if (BlockRenderShape26_2.isButton(shape)) {
            double height = (BlockRenderShape26_2.isButtonPressed(stateId)
                    ? 1D : 2D) / 16D;
            if (shape == BlockRenderShape26_2.BUTTON_FLOOR) {
                return boxes(localBox(blockX, blockY, blockZ,
                        5D / 16D, 11D / 16D, 0D, height,
                        6D / 16D, 10D / 16D));
            }
            if (shape == BlockRenderShape26_2.BUTTON_CEILING) {
                return boxes(localBox(blockX, blockY, blockZ,
                        5D / 16D, 11D / 16D, 1D - height, 1D,
                        6D / 16D, 10D / 16D));
            }
            if (shape == BlockRenderShape26_2.BUTTON_NORTH) {
                return boxes(localBox(blockX, blockY, blockZ,
                        5D / 16D, 11D / 16D,
                        6D / 16D, 10D / 16D, 1D - height, 1D));
            }
            if (shape == BlockRenderShape26_2.BUTTON_SOUTH) {
                return boxes(localBox(blockX, blockY, blockZ,
                        5D / 16D, 11D / 16D,
                        6D / 16D, 10D / 16D, 0D, height));
            }
            if (shape == BlockRenderShape26_2.BUTTON_WEST) {
                return boxes(localBox(blockX, blockY, blockZ,
                        1D - height, 1D, 6D / 16D, 10D / 16D,
                        5D / 16D, 11D / 16D));
            }
            return boxes(localBox(blockX, blockY, blockZ,
                    0D, height, 6D / 16D, 10D / 16D,
                    5D / 16D, 11D / 16D));
        }
        if (shape == BlockRenderShape26_2.RAIL) {
            return railInteractionBoxes(stateId, blockX, blockY, blockZ);
        }
        if (shape == BlockRenderShape26_2.REDSTONE_WIRE
                || shape == BlockRenderShape26_2.TRIPWIRE) {
            return thinCrossBoxes(blockX, blockY, blockZ, 1D / 32D);
        }
        if (shape == BlockRenderShape26_2.REPEATER
                || shape == BlockRenderShape26_2.COMPARATOR) {
            return diodeInteractionBoxes(stateId, shape,
                    blockX, blockY, blockZ);
        }
        if (shape == BlockRenderShape26_2.DAYLIGHT_DETECTOR) {
            return boxes(localBox(blockX, blockY, blockZ,
                    0D, 1D, 0D, 6D / 16D, 0D, 1D));
        }
        if (shape == BlockRenderShape26_2.REDSTONE_TORCH
                || shape == BlockRenderShape26_2.TORCH) {
            boolean wall = CommonBlockRenderState26_2.wallMountedTorch(stateId);
            if (!wall) {
                return boxes(localBox(blockX, blockY, blockZ,
                        6D / 16D, 10D / 16D, 0D, 12D / 16D,
                        6D / 16D, 10D / 16D));
            }
            return wallTorchBoxes(stateId, blockX, blockY, blockZ);
        }
        if (shape == BlockRenderShape26_2.REDSTONE_WALL_TORCH) {
            return wallTorchBoxes(stateId, blockX, blockY, blockZ);
        }
        if (shape == BlockRenderShape26_2.LEVER) {
            return leverInteractionBoxes(stateId, blockX, blockY, blockZ);
        }
        if (shape == BlockRenderShape26_2.STAIRS) {
            return stairInteractionBoxes(stateId, blockX, blockY, blockZ);
        }
        if (shape == BlockRenderShape26_2.FENCE) {
            return fenceInteractionBoxes(stateId, blockX, blockY, blockZ);
        }
        if (shape == BlockRenderShape26_2.WALL) {
            return wallInteractionBoxes(stateId, blockX, blockY, blockZ);
        }
        if (shape == BlockRenderShape26_2.PANE) {
            return paneInteractionBoxes(stateId, blockX, blockY, blockZ);
        }
        if (shape == BlockRenderShape26_2.PLANT
                || shape == BlockRenderShape26_2.CROP) {
            double height = shape == BlockRenderShape26_2.CROP
                    ? CommonBlockRenderState26_2.cropHeight(stateId) : 1D;
            return crossedPlaneBoxes(blockX, blockY, blockZ, height);
        }
        if (shape == BlockRenderShape26_2.FLUID) {
            return boxes(localBox(blockX, blockY, blockZ,
                    0D, 1D, 0D,
                    CommonBlockRenderState26_2.fluidHeight(stateId),
                    0D, 1D));
        }
        if (shape == BlockRenderShape26_2.SCAFFOLDING) {
            return scaffoldingInteractionBoxes(blockX, blockY, blockZ);
        }
        if (shape == BlockRenderShape26_2.LANTERN) {
            double base = CommonBlockRenderState26_2.lanternHanging(stateId)
                    ? 3D / 16D : 0D;
            return boxes(localBox(blockX, blockY, blockZ,
                    3D / 16D, 13D / 16D, base, base + 14D / 16D,
                    3D / 16D, 13D / 16D));
        }
        if (shape == BlockRenderShape26_2.ANVIL) {
            boolean spansX = CommonBlockRenderState26_2.offset(stateId) % 2 == 0;
            return boxes(localBox(blockX, blockY, blockZ,
                    spansX ? 0D : 3D / 16D,
                    spansX ? 1D : 13D / 16D,
                    0D, 1D,
                    spansX ? 3D / 16D : 0D,
                    spansX ? 13D / 16D : 1D));
        }
        if (shape == BlockRenderShape26_2.HOPPER) {
            return boxes(
                    localBox(blockX, blockY, blockZ,
                            0D, 1D, 5D / 16D, 1D, 0D, 1D),
                    localBox(blockX, blockY, blockZ,
                            6D / 16D, 10D / 16D, 0D, 5D / 16D,
                            6D / 16D, 10D / 16D));
        }
        if (shape == BlockRenderShape26_2.SCULK_SENSOR) {
            return boxes(localBox(blockX, blockY, blockZ,
                    0D, 1D, 0D, 12D / 16D, 0D, 1D));
        }
        if (shape == BlockRenderShape26_2.LIGHTNING_ROD) {
            return axisRodInteractionBox(stateId,
                    blockX, blockY, blockZ, 3D / 16D);
        }
        if (shape == BlockRenderShape26_2.TRIPWIRE_HOOK) {
            return wallAttachmentInteractionBox(stateId,
                    blockX, blockY, blockZ, 6D / 16D);
        }
        if (shape == BlockRenderShape26_2.PISTON
                || shape == BlockRenderShape26_2.PISTON_HEAD) {
            return pistonInteractionBoxes(stateId, shape,
                    blockX, blockY, blockZ);
        }
        if (shape >= BlockRenderShape26_2.FENCE_GATE_NS_CLOSED
                && shape <= BlockRenderShape26_2.FENCE_GATE_EW_OPEN) {
            return fenceGateInteractionBoxes(shape,
                    blockX, blockY, blockZ);
        }
        if (BlockRenderShape26_2.isSnowLayer(shape)) {
            return boxes(localBox(blockX, blockY, blockZ,
                    0D, 1D, 0D,
                    BlockRenderShape26_2.snowHeight(shape),
                    0D, 1D));
        }
        if (shape >= BlockRenderShape26_2.LADDER_NORTH
                && shape <= BlockRenderShape26_2.LADDER_EAST) {
            BlockMovementProperties26_2.LadderCollisionBox ladder =
                    BlockMovementProperties26_2.ladderCollisionBox(
                            stateId, blockX, blockZ);
            if (ladder != null) {
                return boxes(new RayBox(
                        ladder.minX(), ladder.maxX(),
                        blockY, blockY + 1D,
                        ladder.minZ(), ladder.maxZ()));
            }
        }
        if (BlockRenderShape26_2.isShelf(shape)) {
            double depth = 5D / 16D;
            if (shape == BlockRenderShape26_2.SHELF_NORTH) {
                return boxes(localBox(blockX, blockY, blockZ,
                        0D, 1D, 0D, 1D, 1D - depth, 1D));
            }
            if (shape == BlockRenderShape26_2.SHELF_SOUTH) {
                return boxes(localBox(blockX, blockY, blockZ,
                        0D, 1D, 0D, 1D, 0D, depth));
            }
            if (shape == BlockRenderShape26_2.SHELF_WEST) {
                return boxes(localBox(blockX, blockY, blockZ,
                        1D - depth, 1D, 0D, 1D, 0D, 1D));
            }
            return boxes(localBox(blockX, blockY, blockZ,
                    0D, depth, 0D, 1D, 0D, 1D));
        }
        if (BlockRenderShape26_2.isBed(shape)) {
            return boxes(localBox(blockX, blockY, blockZ,
                    0D, 1D, 0D, 11D / 16D, 0D, 1D));
        }
        if (BlockRenderShape26_2.isChest(shape)) {
            return boxes(localBox(blockX, blockY, blockZ,
                    1D / 16D, 15D / 16D,
                    0D, 15D / 16D,
                    1D / 16D, 15D / 16D));
        }
        if (BlockRenderShape26_2.isSign(shape)
                || BlockRenderShape26_2.isHangingSign(shape)) {
            // A compact envelope around the board keeps the ray target close
            // to what is visible even for the 16 rotated sign variants.
            return boxes(localBox(blockX, blockY, blockZ,
                    1D / 16D, 15D / 16D,
                    3D / 16D, 1D,
                    1D / 16D, 15D / 16D));
        }
        BlockMovementProperties26_2.CollisionBox collision =
                BlockMovementProperties26_2.collisionBox(
                        stateId, blockX, blockY, blockZ);
        if (collision != null) {
            return boxes(new RayBox(
                    collision.minX(), collision.maxX(),
                    collision.minY(), collision.maxY(),
                    collision.minZ(), collision.maxZ()));
        }
        return boxes(localBox(blockX, blockY, blockZ,
                0D, 1D, 0D, 1D, 0D, 1D));
    }

    private static RayBox[] wallTorchBoxes(
            int stateId, int x, int y, int z) {
        int facing = RedstoneRenderState26_2.path(stateId)
                .equals("redstone_wall_torch")
                ? RedstoneRenderState26_2.facing4(stateId)
                : CommonBlockRenderState26_2.torchFacing(stateId);
        double centerX = 0.5D;
        double centerZ = 0.5D;
        // Wall-torch models are anchored on the face opposite their FACING.
        if (facing == RedstoneRenderState26_2.NORTH) centerZ = 13D / 16D;
        else if (facing == RedstoneRenderState26_2.SOUTH) centerZ = 3D / 16D;
        else if (facing == RedstoneRenderState26_2.WEST) centerX = 13D / 16D;
        else centerX = 3D / 16D;
        return boxes(localBox(x, y, z,
                centerX - 2D / 16D, centerX + 2D / 16D,
                3D / 16D, 15D / 16D,
                centerZ - 2D / 16D, centerZ + 2D / 16D));
    }

    private static RayBox[] stairInteractionBoxes(
            int stateId, int x, int y, int z) {
        boolean top = CommonBlockRenderState26_2.stairTop(stateId);
        int facing = CommonBlockRenderState26_2.stairFacing(stateId);
        RayBox slab = localBox(x, y, z, 0D, 1D,
                top ? 0.5D : 0D, top ? 1D : 0.5D, 0D, 1D);
        double minY = top ? 0D : 0.5D;
        double maxY = top ? 0.5D : 1D;
        RayBox step;
        if (facing == RedstoneRenderState26_2.NORTH) {
            step = localBox(x, y, z, 0D, 1D, minY, maxY, 0.5D, 1D);
        } else if (facing == RedstoneRenderState26_2.SOUTH) {
            step = localBox(x, y, z, 0D, 1D, minY, maxY, 0D, 0.5D);
        } else if (facing == RedstoneRenderState26_2.WEST) {
            step = localBox(x, y, z, 0.5D, 1D, minY, maxY, 0D, 1D);
        } else {
            step = localBox(x, y, z, 0D, 0.5D, minY, maxY, 0D, 1D);
        }
        return boxes(slab, step);
    }

    private static RayBox[] fenceInteractionBoxes(
            int stateId, int x, int y, int z) {
        java.util.ArrayList<RayBox> result = new java.util.ArrayList<>();
        result.add(localBox(x, y, z, 6D / 16D, 10D / 16D,
                0D, 1.5D, 6D / 16D, 10D / 16D));
        for (int direction = 0; direction < 4; direction++) {
            if (!CommonBlockRenderState26_2.fourWayConnected(
                    stateId, direction)) continue;
            for (double railY : new double[]{6D / 16D, 12D / 16D}) {
                result.add(connectionBox(x, y, z, direction,
                        2D / 16D, railY, railY + 2D / 16D));
            }
        }
        return result.toArray(RayBox[]::new);
    }

    private static RayBox[] wallInteractionBoxes(
            int stateId, int x, int y, int z) {
        java.util.ArrayList<RayBox> result = new java.util.ArrayList<>();
        if (CommonBlockRenderState26_2.wallPost(stateId)) {
            result.add(localBox(x, y, z, 4D / 16D, 12D / 16D,
                    0D, 1.5D, 4D / 16D, 12D / 16D));
        }
        for (int direction = 0; direction < 4; direction++) {
            int connection = CommonBlockRenderState26_2.wallConnection(
                    stateId, direction);
            if (connection == 0) continue;
            result.add(connectionBox(x, y, z, direction,
                    6D / 16D, 0D,
                    connection == 2 ? 1.5D : 13D / 16D));
        }
        return result.toArray(RayBox[]::new);
    }

    private static RayBox[] paneInteractionBoxes(
            int stateId, int x, int y, int z) {
        java.util.ArrayList<RayBox> result = new java.util.ArrayList<>();
        for (int direction = 0; direction < 4; direction++) {
            if (CommonBlockRenderState26_2.fourWayConnected(
                    stateId, direction)) {
                result.add(connectionBox(x, y, z, direction,
                        2D / 16D, 0D, 1D));
            }
        }
        if (result.isEmpty()) {
            RayBox[] cross = crossedPlaneBoxes(x, y, z, 1D);
            java.util.Collections.addAll(result, cross);
        }
        return result.toArray(RayBox[]::new);
    }

    private static RayBox connectionBox(
            int x, int y, int z, int direction, double width,
            double minY, double maxY) {
        double halfWidth = width / 2D;
        if (direction == RedstoneRenderState26_2.NORTH) {
            return localBox(x, y, z, 0.5D - halfWidth,
                    0.5D + halfWidth, minY, maxY, 0D, 0.5D);
        }
        if (direction == RedstoneRenderState26_2.SOUTH) {
            return localBox(x, y, z, 0.5D - halfWidth,
                    0.5D + halfWidth, minY, maxY, 0.5D, 1D);
        }
        if (direction == RedstoneRenderState26_2.WEST) {
            return localBox(x, y, z, 0D, 0.5D,
                    minY, maxY, 0.5D - halfWidth, 0.5D + halfWidth);
        }
        return localBox(x, y, z, 0.5D, 1D,
                minY, maxY, 0.5D - halfWidth, 0.5D + halfWidth);
    }

    private static RayBox[] crossedPlaneBoxes(
            int x, int y, int z, double height) {
        return boxes(
                localBox(x, y, z, 15D / 32D, 17D / 32D,
                        0D, height, 1D / 16D, 15D / 16D),
                localBox(x, y, z, 1D / 16D, 15D / 16D,
                        0D, height, 15D / 32D, 17D / 32D));
    }

    private static RayBox[] scaffoldingInteractionBoxes(
            int x, int y, int z) {
        return boxes(
                localBox(x, y, z, 0D, 1D,
                        14D / 16D, 1D, 0D, 1D),
                localBox(x, y, z, 1D / 16D, 3D / 16D,
                        0D, 14D / 16D, 1D / 16D, 3D / 16D),
                localBox(x, y, z, 13D / 16D, 15D / 16D,
                        0D, 14D / 16D, 1D / 16D, 3D / 16D),
                localBox(x, y, z, 1D / 16D, 3D / 16D,
                        0D, 14D / 16D, 13D / 16D, 15D / 16D),
                localBox(x, y, z, 13D / 16D, 15D / 16D,
                        0D, 14D / 16D, 13D / 16D, 15D / 16D));
    }

    private static RayBox[] fenceGateInteractionBoxes(
            int shape, int x, int y, int z) {
        boolean spansX = shape == BlockRenderShape26_2.FENCE_GATE_NS_CLOSED
                || shape == BlockRenderShape26_2.FENCE_GATE_NS_OPEN;
        boolean open = shape == BlockRenderShape26_2.FENCE_GATE_NS_OPEN
                || shape == BlockRenderShape26_2.FENCE_GATE_EW_OPEN;
        java.util.ArrayList<RayBox> result = new java.util.ArrayList<>();
        if (spansX) {
            result.add(localBox(x, y, z, 0D, 3D / 16D,
                    0D, 1.5D, 7D / 16D, 9D / 16D));
            result.add(localBox(x, y, z, 13D / 16D, 1D,
                    0D, 1.5D, 7D / 16D, 9D / 16D));
            if (!open) result.add(localBox(x, y, z,
                    3D / 16D, 13D / 16D,
                    5D / 16D, 14D / 16D,
                    7D / 16D, 9D / 16D));
        } else {
            result.add(localBox(x, y, z, 7D / 16D, 9D / 16D,
                    0D, 1.5D, 0D, 3D / 16D));
            result.add(localBox(x, y, z, 7D / 16D, 9D / 16D,
                    0D, 1.5D, 13D / 16D, 1D));
            if (!open) result.add(localBox(x, y, z,
                    7D / 16D, 9D / 16D,
                    5D / 16D, 14D / 16D,
                    3D / 16D, 13D / 16D));
        }
        return result.toArray(RayBox[]::new);
    }

    private static RayBox[] axisRodInteractionBox(
            int stateId, int x, int y, int z, double width) {
        int direction = RedstoneRenderState26_2.facing6(stateId);
        double inset = (1D - width) / 2D;
        if (direction == RedstoneRenderState26_2.UP
                || direction == RedstoneRenderState26_2.DOWN) {
            return boxes(localBox(x, y, z, inset, 1D - inset,
                    0D, 1D, inset, 1D - inset));
        }
        if (direction == RedstoneRenderState26_2.NORTH
                || direction == RedstoneRenderState26_2.SOUTH) {
            return boxes(localBox(x, y, z, inset, 1D - inset,
                    inset, 1D - inset, 0D, 1D));
        }
        return boxes(localBox(x, y, z, 0D, 1D,
                inset, 1D - inset, inset, 1D - inset));
    }

    private static RayBox[] wallAttachmentInteractionBox(
            int stateId, int x, int y, int z, double depth) {
        int facing = RedstoneRenderState26_2.facing4(stateId);
        if (facing == RedstoneRenderState26_2.NORTH) {
            return boxes(localBox(x, y, z, 5D / 16D, 11D / 16D,
                    3D / 16D, 13D / 16D, 1D - depth, 1D));
        }
        if (facing == RedstoneRenderState26_2.SOUTH) {
            return boxes(localBox(x, y, z, 5D / 16D, 11D / 16D,
                    3D / 16D, 13D / 16D, 0D, depth));
        }
        if (facing == RedstoneRenderState26_2.WEST) {
            return boxes(localBox(x, y, z, 1D - depth, 1D,
                    3D / 16D, 13D / 16D, 5D / 16D, 11D / 16D));
        }
        return boxes(localBox(x, y, z, 0D, depth,
                3D / 16D, 13D / 16D, 5D / 16D, 11D / 16D));
    }

    private static RayBox[] pistonInteractionBoxes(
            int stateId, int shape, int x, int y, int z) {
        boolean head = shape == BlockRenderShape26_2.PISTON_HEAD
                || RedstoneRenderState26_2.path(stateId)
                .equals("moving_piston");
        int facing = RedstoneRenderState26_2.facing6(stateId);
        double cap = 4D / 16D;
        if (!head && !RedstoneRenderState26_2.pistonExtended(stateId)) {
            return boxes(localBox(x, y, z,
                    0D, 1D, 0D, 1D, 0D, 1D));
        }
        if (!head) {
            return boxes(axisBodyBehindFace(x, y, z, facing, cap));
        }
        return boxes(axisCapBox(x, y, z, facing, cap),
                axisRodBehindFace(x, y, z, facing, cap, 12D / 16D));
    }

    private static RayBox axisBodyBehindFace(
            int x, int y, int z, int direction, double gap) {
        if (direction == RedstoneRenderState26_2.NORTH) {
            return localBox(x, y, z, 0D, 1D, 0D, 1D, gap, 1D);
        }
        if (direction == RedstoneRenderState26_2.SOUTH) {
            return localBox(x, y, z, 0D, 1D, 0D, 1D, 0D, 1D - gap);
        }
        if (direction == RedstoneRenderState26_2.WEST) {
            return localBox(x, y, z, gap, 1D, 0D, 1D, 0D, 1D);
        }
        if (direction == RedstoneRenderState26_2.EAST) {
            return localBox(x, y, z, 0D, 1D - gap, 0D, 1D, 0D, 1D);
        }
        if (direction == RedstoneRenderState26_2.DOWN) {
            return localBox(x, y, z, 0D, 1D, gap, 1D, 0D, 1D);
        }
        return localBox(x, y, z, 0D, 1D, 0D, 1D - gap, 0D, 1D);
    }

    private static RayBox axisCapBox(
            int x, int y, int z, int direction, double thickness) {
        if (direction == RedstoneRenderState26_2.NORTH) {
            return localBox(x, y, z, 0D, 1D, 0D, 1D, 0D, thickness);
        }
        if (direction == RedstoneRenderState26_2.SOUTH) {
            return localBox(x, y, z, 0D, 1D, 0D, 1D,
                    1D - thickness, 1D);
        }
        if (direction == RedstoneRenderState26_2.WEST) {
            return localBox(x, y, z, 0D, thickness, 0D, 1D, 0D, 1D);
        }
        if (direction == RedstoneRenderState26_2.EAST) {
            return localBox(x, y, z, 1D - thickness, 1D,
                    0D, 1D, 0D, 1D);
        }
        if (direction == RedstoneRenderState26_2.DOWN) {
            return localBox(x, y, z, 0D, 1D, 0D, thickness, 0D, 1D);
        }
        return localBox(x, y, z, 0D, 1D, 1D - thickness, 1D, 0D, 1D);
    }

    private static RayBox axisRodBehindFace(
            int x, int y, int z, int direction,
            double cap, double length) {
        double inset = 6D / 16D;
        double size = 4D / 16D;
        if (direction == RedstoneRenderState26_2.NORTH) {
            return localBox(x, y, z, inset, inset + size,
                    inset, inset + size, cap, cap + length);
        }
        if (direction == RedstoneRenderState26_2.SOUTH) {
            return localBox(x, y, z, inset, inset + size,
                    inset, inset + size, 1D - cap - length, 1D - cap);
        }
        if (direction == RedstoneRenderState26_2.WEST) {
            return localBox(x, y, z, cap, cap + length,
                    inset, inset + size, inset, inset + size);
        }
        if (direction == RedstoneRenderState26_2.EAST) {
            return localBox(x, y, z, 1D - cap - length, 1D - cap,
                    inset, inset + size, inset, inset + size);
        }
        if (direction == RedstoneRenderState26_2.DOWN) {
            return localBox(x, y, z, inset, inset + size,
                    cap, cap + length, inset, inset + size);
        }
        return localBox(x, y, z, inset, inset + size,
                1D - cap - length, 1D - cap, inset, inset + size);
    }

    private static RayBox[] diodeInteractionBoxes(
            int stateId, int shape, int x, int y, int z) {
        java.util.ArrayList<RayBox> result = new java.util.ArrayList<>();
        result.add(localBox(x, y, z,
                0D, 1D, 0D, 2D / 16D, 0D, 1D));
        int facing = RedstoneRenderState26_2.facing4(stateId);
        if (shape == BlockRenderShape26_2.COMPARATOR) {
            result.add(diodePartBox(x, y, z, facing,
                    5D / 16D, 12D / 16D,
                    2D / 16D, 5D / 16D, 2D / 16D));
            result.add(diodePartBox(x, y, z, facing,
                    11D / 16D, 12D / 16D,
                    2D / 16D, 5D / 16D, 2D / 16D));
            result.add(diodePartBox(x, y, z, facing,
                    8D / 16D, 3D / 16D,
                    2D / 16D, 5D / 16D, 2D / 16D));
        } else {
            result.add(diodePartBox(x, y, z, facing,
                    8D / 16D, 3D / 16D,
                    2D / 16D, 5D / 16D, 2D / 16D));
            double movableZ = (7D
                    + (RedstoneRenderState26_2.repeaterDelay(stateId) - 1)
                    * 2D) / 16D;
            if (RedstoneRenderState26_2.repeaterLocked(stateId)) {
                result.add(diodePartBox(x, y, z, facing,
                        8D / 16D, movableZ,
                        12D / 16D, 2D / 16D, 2D / 16D));
            } else {
                result.add(diodePartBox(x, y, z, facing,
                        8D / 16D, movableZ,
                        2D / 16D, 5D / 16D, 2D / 16D));
            }
        }
        return result.toArray(RayBox[]::new);
    }

    private static RayBox diodePartBox(
            int x, int y, int z, int facing,
            double centerX, double centerZ,
            double width, double height, double depth) {
        double dx = centerX - 0.5D;
        double dz = centerZ - 0.5D;
        double rotatedX;
        double rotatedZ;
        double renderedWidth = width;
        double renderedDepth = depth;
        if (facing == RedstoneRenderState26_2.NORTH) {
            rotatedX = -dx;
            rotatedZ = -dz;
        } else if (facing == RedstoneRenderState26_2.WEST) {
            rotatedX = -dz;
            rotatedZ = dx;
            renderedWidth = depth;
            renderedDepth = width;
        } else if (facing == RedstoneRenderState26_2.EAST) {
            rotatedX = dz;
            rotatedZ = -dx;
            renderedWidth = depth;
            renderedDepth = width;
        } else {
            rotatedX = dx;
            rotatedZ = dz;
        }
        double worldCenterX = 0.5D + rotatedX;
        double worldCenterZ = 0.5D + rotatedZ;
        return localBox(x, y, z,
                worldCenterX - renderedWidth / 2D,
                worldCenterX + renderedWidth / 2D,
                2D / 16D, 2D / 16D + height,
                worldCenterZ - renderedDepth / 2D,
                worldCenterZ + renderedDepth / 2D);
    }

    private static RayBox[] leverInteractionBoxes(
            int stateId, int x, int y, int z) {
        int face = RedstoneRenderState26_2.mountingFace(stateId);
        int facing = RedstoneRenderState26_2.facing4(stateId);
        if (face == 0) {
            boolean alongX = facing == RedstoneRenderState26_2.EAST
                    || facing == RedstoneRenderState26_2.WEST;
            return boxes(localBox(x, y, z,
                    alongX ? 4D / 16D : 5D / 16D,
                    alongX ? 12D / 16D : 11D / 16D,
                    0D, 11D / 16D,
                    alongX ? 5D / 16D : 4D / 16D,
                    alongX ? 11D / 16D : 12D / 16D));
        }
        if (face == 2) {
            return boxes(localBox(x, y, z,
                    4D / 16D, 12D / 16D, 5D / 16D, 1D,
                    4D / 16D, 12D / 16D));
        }
        if (facing == RedstoneRenderState26_2.NORTH) {
            return boxes(localBox(x, y, z,
                    4D / 16D, 12D / 16D, 4D / 16D, 12D / 16D,
                    5D / 16D, 1D));
        }
        if (facing == RedstoneRenderState26_2.SOUTH) {
            return boxes(localBox(x, y, z,
                    4D / 16D, 12D / 16D, 4D / 16D, 12D / 16D,
                    0D, 11D / 16D));
        }
        if (facing == RedstoneRenderState26_2.WEST) {
            return boxes(localBox(x, y, z,
                    5D / 16D, 1D, 4D / 16D, 12D / 16D,
                    4D / 16D, 12D / 16D));
        }
        return boxes(localBox(x, y, z,
                0D, 11D / 16D, 4D / 16D, 12D / 16D,
                4D / 16D, 12D / 16D));
    }

    private static RayBox[] thinCrossBoxes(
            int x, int y, int z, double height) {
        return boxes(
                localBox(x, y, z, 7D / 16D, 9D / 16D,
                        0D, height, 0D, 1D),
                localBox(x, y, z, 0D, 1D,
                        0D, height, 7D / 16D, 9D / 16D));
    }

    private static RayBox[] railInteractionBoxes(
            int stateId, int x, int y, int z) {
        int shape = RedstoneRenderState26_2.railShape(stateId);
        java.util.ArrayList<RayBox> result = new java.util.ArrayList<>();
        double thickness = 2D / 16D;
        if (shape < 6) {
            boolean northSouth = shape == 0 || shape == 4 || shape == 5;
            for (int segment = 0; segment < 4; segment++) {
                double rise = 0D;
                if (shape >= 2) {
                    boolean reverse = shape == 3 || shape == 4;
                    rise = (reverse ? 3 - segment : segment) * 3D / 16D;
                }
                if (northSouth) {
                    double fromZ = segment / 4D;
                    result.add(localBox(x, y, z,
                            2D / 16D, 5D / 16D, rise,
                            rise + thickness, fromZ, fromZ + 0.25D));
                    result.add(localBox(x, y, z,
                            11D / 16D, 14D / 16D, rise,
                            rise + thickness, fromZ, fromZ + 0.25D));
                } else {
                    double fromX = segment / 4D;
                    result.add(localBox(x, y, z,
                            fromX, fromX + 0.25D, rise,
                            rise + thickness, 2D / 16D, 5D / 16D));
                    result.add(localBox(x, y, z,
                            fromX, fromX + 0.25D, rise,
                            rise + thickness, 11D / 16D, 14D / 16D));
                }
            }
        } else {
            double[] center = railCurveCenter(shape);
            double start = railCurveStartAngle(shape);
            double sweep = railCurveSweep(shape);
            for (double radius : new double[]{0.25D, 0.75D}) {
                for (int step = 0; step < 12; step++) {
                    double angle = start + sweep * (step + 0.5D) / 12D;
                    double px = center[0] + Math.cos(angle) * radius;
                    double pz = center[1] + Math.sin(angle) * radius;
                    result.add(localBox(x, y, z,
                            Math.max(0D, px - thickness / 2D),
                            Math.min(1D, px + thickness / 2D),
                            0D, thickness,
                            Math.max(0D, pz - thickness / 2D),
                            Math.min(1D, pz + thickness / 2D)));
                }
            }
        }
        return result.toArray(RayBox[]::new);
    }

    private static double[] railCurveCenter(int shape) {
        return switch (shape) {
            case 6 -> new double[]{1D, 1D};
            case 7 -> new double[]{0D, 1D};
            case 8 -> new double[]{0D, 0D};
            default -> new double[]{1D, 0D};
        };
    }

    private static double railCurveStartAngle(int shape) {
        return switch (shape) {
            case 6, 9 -> Math.PI;
            default -> 0D;
        };
    }

    private static double railCurveSweep(int shape) {
        return switch (shape) {
            case 6 -> Math.PI / 2D;
            case 7 -> -Math.PI / 2D;
            case 8 -> Math.PI / 2D;
            default -> -Math.PI / 2D;
        };
    }

    private static RayBox[] boxes(RayBox... boxes) {
        return boxes;
    }

    private static RayBox localBox(
            int blockX, int blockY, int blockZ,
            double minimumX, double maximumX,
            double minimumY, double maximumY,
            double minimumZ, double maximumZ) {
        return new RayBox(
                blockX + minimumX, blockX + maximumX,
                blockY + minimumY, blockY + maximumY,
                blockZ + minimumZ, blockZ + maximumZ);
    }

    private static RayHit rayBoxIntersection(
            double originX, double originY, double originZ,
            double directionX, double directionY, double directionZ,
            RayBox box, double maximumDistance) {
        double near = 0D;
        double far = maximumDistance;
        Direction face = Direction.UP;

        AxisHit x = clipRayAxis(
                originX, directionX, box.minX, box.maxX,
                Direction.WEST, Direction.EAST, near, far, face);
        if (x == null) return null;
        near = x.near;
        far = x.far;
        face = x.face;

        AxisHit y = clipRayAxis(
                originY, directionY, box.minY, box.maxY,
                Direction.DOWN, Direction.UP, near, far, face);
        if (y == null) return null;
        near = y.near;
        far = y.far;
        face = y.face;

        AxisHit z = clipRayAxis(
                originZ, directionZ, box.minZ, box.maxZ,
                Direction.NORTH, Direction.SOUTH, near, far, face);
        if (z == null || z.near < 0D || z.near > maximumDistance) {
            return null;
        }
        return new RayHit(
                z.near, z.face,
                originX + directionX * z.near,
                originY + directionY * z.near,
                originZ + directionZ * z.near);
    }

    private static AxisHit clipRayAxis(
            double origin, double direction,
            double minimum, double maximum,
            Direction minimumFace, Direction maximumFace,
            double currentNear, double currentFar,
            Direction currentFace) {
        if (Math.abs(direction) < 0.0000001D) {
            return origin < minimum || origin > maximum
                    ? null
                    : new AxisHit(currentNear, currentFar, currentFace);
        }
        double first = (minimum - origin) / direction;
        double second = (maximum - origin) / direction;
        Direction enterFace = minimumFace;
        if (first > second) {
            double swap = first;
            first = second;
            second = swap;
            enterFace = maximumFace;
        }
        double near = currentNear;
        Direction face = currentFace;
        if (first >= near) {
            near = first;
            face = enterFace;
        }
        double far = Math.min(currentFar, second);
        if (near > far || far < 0D) return null;
        return new AxisHit(near, far, face);
    }

    synchronized MiniMapSnapshot snapshot() {
        if (suppressSnapshot.get()) {
            return MiniMapSnapshot.empty();
        }
        List<MiniMapPlayer> visiblePlayers = new ArrayList<>(entities.size());
        for (TrackedPlayer entity : entities.values()) {
            String name = playerNames.get(entity.id);
            if (name == null || name.isBlank()) {
                String compactId = entity.id.toString();
                name = "플레이어 " + compactId.substring(0, 8);
            }
            visiblePlayers.add(new MiniMapPlayer(
                    entity.id, name, entity.x, entity.y, entity.z, entity.yaw,
                    entity.movementSpeed, entity.lastMovementMillis,
                    entity.hurtAnimationStartedAtMillis));
        }
        visiblePlayers.sort(Comparator.comparing(
                MiniMapPlayer::getName, String.CASE_INSENSITIVE_ORDER));
        List<MiniMapEntity> visibleEntities =
                new ArrayList<>(worldEntities.size());
        for (Map.Entry<Integer, TrackedEntity> entry
                : worldEntities.entrySet()) {
            TrackedEntity entity = entry.getValue();
            if (positionKnown) {
                double deltaX = entity.x - selfX;
                double deltaY = entity.y - selfY;
                double deltaZ = entity.z - selfZ;
                if (deltaX * deltaX + deltaY * deltaY + deltaZ * deltaZ
                        > 64D * 64D) continue;
            }
            visibleEntities.add(new MiniMapEntity(
                    entry.getKey(), entity.kind,
                    entity.x, entity.y, entity.z, entity.yaw,
                    entity.itemIdentifier, entity.typeIdentifier,
                    entity.hitAnimationStartedAtMillis,
                    entity.hitDirection, entity.hitDamage,
                    entity.movementSpeed, entity.lastMovementMillis));
        }
        return new MiniMapSnapshot(positionKnown, selfX, selfY, selfZ, yaw, pitch,
                onGround, crawling, loadedChunks, terrainRevision,
                visiblePlayers, visibleEntities,
                chestOpenStates, shelfItems, shelfAlignItemsToBottom,
                campfireItems,
                blockAnimationRevision);
    }

    void runWithoutSnapshot(Runnable update) {
        suppressSnapshot.set(true);
        try {
            update.run();
        } finally {
            suppressSnapshot.remove();
        }
    }

    private void clearWorldData() {
        loadedChunks.clear();
        terrainRevision++;
        entities.clear();
        worldEntities.clear();
        mountedVehicleEntityId = -1;
        chestOpenStates.clear();
        shelfItems.clear();
        shelfAlignItemsToBottom.clear();
        campfireItems.clear();
        blockAnimationRevision++;
        positionKnown = false;
        selfX = 0;
        selfY = 0;
        selfZ = 0;
        yaw = 0;
        pitch = 0;
        onGround = false;
        crawling = false;
    }

    private static boolean relative(List<PositionElement> relatives, PositionElement element) {
        return relatives != null && relatives.contains(element);
    }

    private SupportProbe probeSupport(double x, double z, double maximumY) {
        double floorY = Double.NaN;
        boolean loaded = false;
        double[] offsets = {-PLAYER_RADIUS, PLAYER_RADIUS};
        for (double offsetX : offsets) {
            for (double offsetZ : offsets) {
                int blockX = (int) Math.floor(x + offsetX);
                int blockZ = (int) Math.floor(z + offsetZ);
                int chunkX = Math.floorDiv(blockX, 16);
                int chunkZ = Math.floorDiv(blockZ, 16);
                MiniMapChunk chunk = loadedChunks.get(MiniMapSnapshot.chunkKey(chunkX, chunkZ));
                if (chunk == null) continue;
                loaded = true;
                int localX = Math.floorMod(blockX, 16);
                int localZ = Math.floorMod(blockZ, 16);
                double support = chunk.highestSupportAtOrBelow(localX, localZ, maximumY);
                if (!Double.isNaN(support)
                        && (Double.isNaN(floorY) || support > floorY)) {
                    floorY = support;
                }
            }
        }
        return new SupportProbe(loaded, floorY);
    }

    private boolean canOccupyAt(double feetY) {
        return canOccupyVolume(
                selfX, feetY, selfZ, currentCollisionHeight());
    }

    private double currentCollisionHeight() {
        return crawling ? CRAWLING_HEIGHT : PLAYER_HEIGHT;
    }

    private boolean canOccupyVolume(
            double centerX, double feetY,
            double centerZ, double height) {
        double minimumX = centerX - PLAYER_RADIUS;
        double maximumX = centerX + PLAYER_RADIUS;
        double minimumZ = centerZ - PLAYER_RADIUS;
        double maximumZ = centerZ + PLAYER_RADIUS;
        double maximumY = feetY + height;
        int firstX = (int) Math.floor(minimumX + 0.000001D);
        int lastX = (int) Math.floor(maximumX - 0.000001D);
        int firstY = (int) Math.floor(feetY + 0.000001D);
        int lastY = (int) Math.floor(maximumY - 0.000001D);
        int firstZ = (int) Math.floor(minimumZ + 0.000001D);
        int lastZ = (int) Math.floor(maximumZ - 0.000001D);
        for (int blockY = firstY; blockY <= lastY; blockY++) {
            for (int blockX = firstX; blockX <= lastX; blockX++) {
                for (int blockZ = firstZ; blockZ <= lastZ; blockZ++) {
                    int state = blockStateAt(blockX, blockY, blockZ);
                    if (BlockMovementProperties26_2.isClimbable(state)
                            && !BlockMovementProperties26_2
                                    .isScaffolding(state)) {
                        continue;
                    }
                    BlockMovementProperties26_2.CollisionBox box =
                            BlockMovementProperties26_2.collisionBox(
                                    state, blockX, blockY, blockZ);
                    if (box != null) {
                        boolean targetOverlaps =
                                overlaps(minimumX, maximumX,
                                    box.minX(), box.maxX())
                                && overlaps(feetY, maximumY,
                                    box.minY(), box.maxY())
                                && overlaps(minimumZ, maximumZ,
                                    box.minZ(), box.maxZ());
                        if (targetOverlaps
                                && !reducesExistingThinOverlap(
                                    minimumX, maximumX,
                                    minimumZ, maximumZ, box)) {
                            return false;
                        }
                        continue;
                    }
                    if (BlockMovementProperties26_2.isOpenPassage(state)) {
                        continue;
                    }
                    int heightUnits =
                            BlockCollisionHeights26_2.heightUnits(state);
                    if (heightUnits <= 0) continue;
                    double collisionTop = blockY + heightUnits / 16D;
                    if (overlaps(feetY, maximumY, blockY, collisionTop)) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    private boolean reducesExistingThinOverlap(
            double targetMinX, double targetMaxX,
            double targetMinZ, double targetMaxZ,
            BlockMovementProperties26_2.CollisionBox box) {
        double currentArea =
                overlapLength(
                        selfX - PLAYER_RADIUS, selfX + PLAYER_RADIUS,
                        box.minX(), box.maxX())
                * overlapLength(
                        selfZ - PLAYER_RADIUS, selfZ + PLAYER_RADIUS,
                        box.minZ(), box.maxZ());
        if (currentArea <= 0D) return false;
        double targetArea =
                overlapLength(
                        targetMinX, targetMaxX, box.minX(), box.maxX())
                * overlapLength(
                        targetMinZ, targetMaxZ, box.minZ(), box.maxZ());
        return targetArea + 0.000001D < currentArea;
    }

    private static double overlapLength(
            double firstMin, double firstMax,
            double secondMin, double secondMax) {
        return Math.max(0D,
                Math.min(firstMax, secondMax)
                        - Math.max(firstMin, secondMin));
    }

    private int blockStateAt(double worldX, double worldY, double worldZ) {
        return blockStateAt(
                (int) Math.floor(worldX),
                (int) Math.floor(worldY),
                (int) Math.floor(worldZ));
    }

    private int blockStateAt(int blockX, int blockY, int blockZ) {
        int chunkX = Math.floorDiv(blockX, CHUNK_WIDTH);
        int chunkZ = Math.floorDiv(blockZ, CHUNK_WIDTH);
        MiniMapChunk chunk = loadedChunks.get(MiniMapSnapshot.chunkKey(chunkX, chunkZ));
        return chunk == null ? 0 : chunk.blockStateAt(
                Math.floorMod(blockX, CHUNK_WIDTH), blockY,
                Math.floorMod(blockZ, CHUNK_WIDTH));
    }

    private record SupportProbe(boolean loaded, double floorY) {
        private boolean blocked(double maximumStepY) {
            return !Double.isNaN(floorY) && floorY > maximumStepY + 0.0001D;
        }
    }

    record HorizontalMoveResult(
            MiniMapSnapshot snapshot,
            boolean collidedX,
            boolean collidedZ) {
        boolean horizontalCollision() {
            return collidedX || collidedZ;
        }
    }

    private record ClimbableBelow(
            int blockX, int blockY, int blockZ, int state) { }

    private record LadderMoveClip(double x, double z, boolean collided) { }

    private record ThinBlockMoveClip(
            double x, double z, boolean collided) { }

    private record RayBox(
            double minX, double maxX,
            double minY, double maxY,
            double minZ, double maxZ) { }

    private record RayHit(
            double distance, Direction face,
            double x, double y, double z) { }

    private record AxisHit(
            double near, double far, Direction face) { }

    private static final class TrackedPlayer {
        private final UUID id;
        private double x;
        private double y;
        private double z;
        private float yaw;
        private float movementSpeed;
        private long lastMovementMillis;
        private long hurtAnimationStartedAtMillis;

        private TrackedPlayer(
                UUID id, double x, double y, double z, float yaw) {
            this.id = id;
            this.x = x;
            this.y = y;
            this.z = z;
            this.yaw = yaw;
        }

        private void recordMovement(double x, double y, double z) {
            movementSpeed = (float) Math.min(1D,
                    Math.sqrt(x * x + y * y + z * z));
            if (movementSpeed > 0.0005F) {
                lastMovementMillis = System.currentTimeMillis();
            }
        }
    }

    private static final class TrackedEntity {
        private final MiniMapEntity.Kind kind;
        private final String typeIdentifier;
        private double x;
        private double y;
        private double z;
        private float yaw;
        private String itemIdentifier = "";
        private long hitAnimationStartedAtMillis;
        private int hitDirection = 1;
        private float hitDamage;
        private float movementSpeed;
        private long lastMovementMillis;

        private TrackedEntity(
                MiniMapEntity.Kind kind, String typeIdentifier,
                double x, double y, double z, float yaw) {
            this.kind = kind;
            this.typeIdentifier = typeIdentifier == null
                    ? "" : typeIdentifier;
            this.x = x;
            this.y = y;
            this.z = z;
            this.yaw = yaw;
        }

        private void recordMovement(double x, double y, double z) {
            movementSpeed = (float) Math.min(1D,
                    Math.sqrt(x * x + y * y + z * z));
            if (movementSpeed > 0.0005F) {
                lastMovementMillis = System.currentTimeMillis();
            }
        }
    }

    record VehicleState(
            int entityId, double x, double y, double z,
            float yaw, boolean onGround) {
    }
}
