package com.dudal.minecraftchat.protocol;

import java.util.Arrays;

/**
 * Movement-relevant block properties for the 26.2 registry.
 *
 * <p>The protocol exposes block-state ids rather than client block objects.
 * These generated ranges deliberately avoid runtime identifier resources:
 * those resources are available to the desktop tests but are not guaranteed
 * to be exposed by Android's class loader. All older server versions are
 * translated to the 26.2 registry before reaching this class.</p>
 */
final class BlockMovementProperties26_2 {
    private static final int LADDER_FIRST_STATE = 5719;
    private static final int LADDER_LAST_STATE = 5726;
    private static final int[] WATER_RANGES = {
            86, 101,
            2254, 2256,
            15062, 15089,
            15294, 15295
    };
    private static final int[] LAVA_RANGES = {
            102, 117
    };
    private static final int[] SCAFFOLDING_RANGES = {
            20706, 20737
    };
    private static final int[] CLIMBABLE_RANGES = {
            5719, 5726,
            8358, 8389,
            20977, 21030,
            30249, 30302
    };
    private static final int[] TRAPDOOR_BLOCK_IDS = {
            316, 317, 318, 319, 320, 321, 322, 323, 324, 325,
            526, 891, 892,
            1084, 1085, 1086, 1087, 1088, 1089, 1090, 1091
    };
    private static final int[] FENCE_GATE_BLOCK_IDS = {
            369, 628, 629, 630, 631, 632,
            633, 634, 635, 636, 893, 894
    };
    private static final int[] DOOR_BLOCK_IDS = {
            220, 260,
            646, 647, 648, 649, 650, 651, 652, 653, 654,
            899, 900,
            1076, 1077, 1078, 1079, 1080, 1081, 1082, 1083
    };

    private BlockMovementProperties26_2() {}

    static boolean isWater(int stateId) {
        return inRanges(stateId, WATER_RANGES);
    }

    static boolean isLava(int stateId) {
        return inRanges(stateId, LAVA_RANGES);
    }

    static boolean isScaffolding(int stateId) {
        return inRanges(stateId, SCAFFOLDING_RANGES);
    }

    static boolean isClimbable(int stateId) {
        return isScaffolding(stateId)
                || inRanges(stateId, CLIMBABLE_RANGES);
    }

    static boolean isLadder(int stateId) {
        return stateId >= LADDER_FIRST_STATE
                && stateId <= LADDER_LAST_STATE;
    }

    static boolean isTrapdoor(int stateId) {
        return Arrays.binarySearch(TRAPDOOR_BLOCK_IDS,
                BlockStateRegistry26_2.blockId(stateId)) >= 0;
    }

    static boolean isOpenTrapdoor(int stateId) {
        int blockId = BlockStateRegistry26_2.blockId(stateId);
        if (Arrays.binarySearch(TRAPDOOR_BLOCK_IDS, blockId) < 0) {
            return false;
        }
        int offset = stateId - BlockStateRegistry26_2.firstStateId(blockId);
        // State order: facing, half, open, powered, waterlogged.
        return Math.floorMod(offset, 8) < 4;
    }

    static boolean isFenceGate(int stateId) {
        return Arrays.binarySearch(FENCE_GATE_BLOCK_IDS,
                BlockStateRegistry26_2.blockId(stateId)) >= 0;
    }

    static boolean isOpenFenceGate(int stateId) {
        int blockId = BlockStateRegistry26_2.blockId(stateId);
        if (Arrays.binarySearch(FENCE_GATE_BLOCK_IDS, blockId) < 0) {
            return false;
        }
        int offset = stateId - BlockStateRegistry26_2.firstStateId(blockId);
        // State order: facing, in_wall, open, powered.
        return Math.floorMod(offset, 4) < 2;
    }

    static boolean isOpenPassage(int stateId) {
        return isOpenTrapdoor(stateId) || isOpenFenceGate(stateId);
    }

    static boolean isDoor(int stateId) {
        return Arrays.binarySearch(DOOR_BLOCK_IDS,
                BlockStateRegistry26_2.blockId(stateId)) >= 0;
    }

    static boolean isVerticalThinCollision(int stateId) {
        if (isDoor(stateId) || isOpenTrapdoor(stateId)) return true;
        return isFenceGate(stateId) && !isOpenFenceGate(stateId);
    }

    static CollisionBox collisionBox(
            int stateId, int blockX, int blockY, int blockZ) {
        int shape = BlockRenderShape26_2.forState(stateId);
        double thickness = 3D / 16D;
        if (shape == BlockRenderShape26_2.DOOR_NORTH
                || shape == BlockRenderShape26_2.TRAPDOOR_NORTH) {
            return new CollisionBox(
                    blockX, blockX + 1D,
                    blockY, blockY + 1D,
                    blockZ + 1D - thickness, blockZ + 1D);
        }
        if (shape == BlockRenderShape26_2.DOOR_SOUTH
                || shape == BlockRenderShape26_2.TRAPDOOR_SOUTH) {
            return new CollisionBox(
                    blockX, blockX + 1D,
                    blockY, blockY + 1D,
                    blockZ, blockZ + thickness);
        }
        if (shape == BlockRenderShape26_2.DOOR_WEST
                || shape == BlockRenderShape26_2.TRAPDOOR_WEST) {
            return new CollisionBox(
                    blockX + 1D - thickness, blockX + 1D,
                    blockY, blockY + 1D,
                    blockZ, blockZ + 1D);
        }
        if (shape == BlockRenderShape26_2.DOOR_EAST
                || shape == BlockRenderShape26_2.TRAPDOOR_EAST) {
            return new CollisionBox(
                    blockX, blockX + thickness,
                    blockY, blockY + 1D,
                    blockZ, blockZ + 1D);
        }
        if (shape == BlockRenderShape26_2.TRAPDOOR_BOTTOM) {
            return new CollisionBox(
                    blockX, blockX + 1D,
                    blockY, blockY + thickness,
                    blockZ, blockZ + 1D);
        }
        if (shape == BlockRenderShape26_2.TRAPDOOR_TOP) {
            return new CollisionBox(
                    blockX, blockX + 1D,
                    blockY + 1D - thickness, blockY + 1D,
                    blockZ, blockZ + 1D);
        }
        double gateThickness = 2D / 16D;
        if (shape == BlockRenderShape26_2.FENCE_GATE_NS_CLOSED) {
            return new CollisionBox(
                    blockX, blockX + 1D,
                    blockY, blockY + 1.5D,
                    blockZ + 0.5D - gateThickness / 2D,
                    blockZ + 0.5D + gateThickness / 2D);
        }
        if (shape == BlockRenderShape26_2.FENCE_GATE_EW_CLOSED) {
            return new CollisionBox(
                    blockX + 0.5D - gateThickness / 2D,
                    blockX + 0.5D + gateThickness / 2D,
                    blockY, blockY + 1.5D,
                    blockZ, blockZ + 1D);
        }
        return null;
    }

    /**
     * Returns how closely horizontal input points into the ladder's backing
     * wall. Ladder states are ordered north, south, west, east, with a pair
     * of waterlogged values for each facing.
     */
    static double ladderBackingAlignment(
            int stateId, double directionX, double directionZ) {
        if (!isLadder(stateId)) return Double.NEGATIVE_INFINITY;
        return switch ((stateId - LADDER_FIRST_STATE) / 2) {
            case 0 -> directionZ;   // north-facing, attached to the south wall
            case 1 -> -directionZ;  // south-facing, attached to the north wall
            case 2 -> directionX;   // west-facing, attached to the east wall
            case 3 -> -directionX;  // east-facing, attached to the west wall
            default -> Double.NEGATIVE_INFINITY;
        };
    }

    static double ladderTopDescentTargetX(int stateId, int blockX) {
        if (stateId == 5723 || stateId == 5724) {
            return blockX - 0.2D;
        }
        if (stateId == 5725 || stateId == 5726) {
            return blockX + 1.2D;
        }
        return blockX + 0.5D;
    }

    static double ladderTopDescentTargetZ(int stateId, int blockZ) {
        if (stateId == 5719 || stateId == 5720) {
            return blockZ - 0.2D;
        }
        if (stateId == 5721 || stateId == 5722) {
            return blockZ + 1.2D;
        }
        return blockZ + 0.5D;
    }

    /**
     * Tests the thin vanilla ladder collision shape instead of treating the
     * entire ladder block as climbable. This lets a player detach after moving
     * away from the ladder face while keeping contact when pressed against its
     * backing wall.
     */
    static boolean ladderTouchesPlayer(
            int stateId, int blockX, int blockZ,
            double playerX, double playerZ, double playerRadius) {
        if (!isLadder(stateId)) return false;
        double minimumX = playerX - playerRadius;
        double maximumX = playerX + playerRadius;
        double minimumZ = playerZ - playerRadius;
        double maximumZ = playerZ + playerRadius;
        boolean overlapsX = maximumX > blockX && minimumX < blockX + 1D;
        boolean overlapsZ = maximumZ > blockZ && minimumZ < blockZ + 1D;
        double thickness = 3D / 16D;
        return switch ((stateId - LADDER_FIRST_STATE) / 2) {
            case 0 -> overlapsX
                    && maximumZ > blockZ + 1D - thickness
                    && minimumZ < blockZ + 1D;
            case 1 -> overlapsX
                    && maximumZ > blockZ
                    && minimumZ < blockZ + thickness;
            case 2 -> overlapsZ
                    && maximumX > blockX + 1D - thickness
                    && minimumX < blockX + 1D;
            case 3 -> overlapsZ
                    && maximumX > blockX
                    && minimumX < blockX + thickness;
            default -> false;
        };
    }

    static LadderCollisionBox ladderCollisionBox(
            int stateId, int blockX, int blockZ) {
        if (!isLadder(stateId)) return null;
        double thickness = 3D / 16D;
        return switch ((stateId - LADDER_FIRST_STATE) / 2) {
            case 0 -> new LadderCollisionBox(
                    blockX, blockX + 1D,
                    blockZ + 1D - thickness, blockZ + 1D);
            case 1 -> new LadderCollisionBox(
                    blockX, blockX + 1D,
                    blockZ, blockZ + thickness);
            case 2 -> new LadderCollisionBox(
                    blockX + 1D - thickness, blockX + 1D,
                    blockZ, blockZ + 1D);
            case 3 -> new LadderCollisionBox(
                    blockX, blockX + thickness,
                    blockZ, blockZ + 1D);
            default -> null;
        };
    }

    private static boolean inRanges(int stateId, int[] ranges) {
        for (int index = 0; index < ranges.length; index += 2) {
            if (stateId < ranges[index]) return false;
            if (stateId <= ranges[index + 1]) return true;
        }
        return false;
    }

    record LadderCollisionBox(
            double minX, double maxX, double minZ, double maxZ) { }

    record CollisionBox(
            double minX, double maxX,
            double minY, double maxY,
            double minZ, double maxZ) { }
}
