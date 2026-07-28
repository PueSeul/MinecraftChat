package com.dudal.minecraftchat.protocol;

/** State helpers shared by lightweight models for common non-full blocks. */
public final class CommonBlockRenderState26_2 {
    private CommonBlockRenderState26_2() {}

    public static int offset(int stateId) {
        return RedstoneRenderState26_2.offset(stateId);
    }

    /** North, south, west, east using RedstoneRenderState26_2 constants. */
    public static int stairFacing(int stateId) {
        int raw = offset(stateId) / 20;
        return switch (raw) {
            case 1 -> RedstoneRenderState26_2.EAST;
            case 2 -> RedstoneRenderState26_2.SOUTH;
            case 3 -> RedstoneRenderState26_2.WEST;
            default -> RedstoneRenderState26_2.NORTH;
        };
    }

    public static boolean stairTop(int stateId) {
        return (offset(stateId) / 10) % 2 == 0;
    }

    public static int stairShape(int stateId) {
        return (offset(stateId) / 2) % 5;
    }

    public static boolean fourWayConnected(int stateId, int direction) {
        int bit = switch (direction) {
            case RedstoneRenderState26_2.EAST -> 4;
            case RedstoneRenderState26_2.NORTH -> 3;
            case RedstoneRenderState26_2.SOUTH -> 2;
            case RedstoneRenderState26_2.WEST -> 0;
            default -> -1;
        };
        return bit >= 0 && ((offset(stateId) >> bit) & 1) == 0;
    }

    /** 0 none, 1 low, 2 tall. */
    public static int wallConnection(int stateId, int direction) {
        int offset = offset(stateId);
        return switch (direction) {
            case RedstoneRenderState26_2.EAST -> offset / 108;
            case RedstoneRenderState26_2.NORTH -> (offset / 36) % 3;
            case RedstoneRenderState26_2.SOUTH -> (offset / 12) % 3;
            case RedstoneRenderState26_2.WEST -> offset % 3;
            default -> 0;
        };
    }

    public static boolean wallPost(int stateId) {
        return (offset(stateId) / 6) % 2 == 0;
    }

    public static boolean wallMountedTorch(int stateId) {
        return RedstoneRenderState26_2.path(stateId).contains("wall_torch");
    }

    public static int torchFacing(int stateId) {
        int raw = offset(stateId) % 4;
        return switch (raw) {
            case 1 -> RedstoneRenderState26_2.SOUTH;
            case 2 -> RedstoneRenderState26_2.WEST;
            case 3 -> RedstoneRenderState26_2.EAST;
            default -> RedstoneRenderState26_2.NORTH;
        };
    }

    public static boolean lanternHanging(int stateId) {
        return offset(stateId) / 2 == 0;
    }

    public static float fluidHeight(int stateId) {
        int level = offset(stateId) % 16;
        if (level == 0 || level >= 8) return 14F / 16F;
        return Math.max(2F / 16F, (9F - level) / 9F);
    }

    public static float cropHeight(int stateId) {
        String path = RedstoneRenderState26_2.path(stateId);
        int maximum = path.equals("beetroots") || path.equals("nether_wart")
                ? 3 : 7;
        int age = Math.min(maximum, offset(stateId) % (maximum + 1));
        return (4F + 10F * age / Math.max(1F, maximum)) / 16F;
    }
}
