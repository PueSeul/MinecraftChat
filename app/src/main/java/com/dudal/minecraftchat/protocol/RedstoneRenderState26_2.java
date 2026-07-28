package com.dudal.minecraftchat.protocol;

/** Decodes the compact 26.2 block-state ordering used by redstone models. */
public final class RedstoneRenderState26_2 {
    public static final int NORTH = 0;
    public static final int SOUTH = 1;
    public static final int WEST = 2;
    public static final int EAST = 3;
    public static final int UP = 4;
    public static final int DOWN = 5;

    public static final int CONNECTION_NONE = 0;
    public static final int CONNECTION_SIDE = 1;
    public static final int CONNECTION_UP = 2;

    private RedstoneRenderState26_2() {}

    public static String path(int stateId) {
        String identifier = BlockStateTerrainColors.identifier(stateId);
        int separator = identifier.indexOf(':');
        return separator >= 0 ? identifier.substring(separator + 1) : identifier;
    }

    public static int offset(int stateId) {
        int blockId = BlockStateRegistry26_2.blockId(stateId);
        int first = BlockStateRegistry26_2.firstStateId(blockId);
        return first < 0 ? 0 : Math.max(0, stateId - first);
    }

    public static int power(int stateId) {
        String path = path(stateId);
        int offset = offset(stateId);
        if (path.equals("redstone_wire")) return (offset / 9) % 16;
        if (path.equals("light_weighted_pressure_plate")
                || path.equals("heavy_weighted_pressure_plate")) {
            return offset % 16;
        }
        if (path.equals("daylight_detector")) return offset % 16;
        if (path.equals("sculk_sensor")
                || path.equals("calibrated_sculk_sensor")) {
            return (offset / 6) % 16;
        }
        return powered(stateId) || lit(stateId) ? 15 : 0;
    }

    public static boolean powered(int stateId) {
        String path = path(stateId);
        int offset = offset(stateId);
        if (path.equals("redstone_wire")
                || path.equals("daylight_detector")
                || path.endsWith("weighted_pressure_plate")
                || path.equals("sculk_sensor")
                || path.equals("calibrated_sculk_sensor")) {
            return power(stateId) > 0;
        }
        if (path.equals("tripwire")) return ((offset / 4) % 2) == 0;
        if (isPoweredRail(path)) return (offset / 12) % 2 == 0;
        if (path.endsWith("lightning_rod")) return (offset / 2) % 2 == 0;
        if (path.equals("copper_bulb") || path.endsWith("_copper_bulb")) {
            return offset % 2 == 0;
        }
        return offset % 2 == 0;
    }

    public static boolean lit(int stateId) {
        String path = path(stateId);
        int offset = offset(stateId);
        if (path.equals("redstone_torch")
                || path.equals("redstone_wall_torch")
                || path.equals("redstone_lamp")) {
            return offset % 2 == 0;
        }
        if (path.equals("copper_bulb") || path.endsWith("_copper_bulb")) {
            return (offset / 2) % 2 == 0;
        }
        return false;
    }

    public static int facing4(int stateId) {
        String path = path(stateId);
        int offset = offset(stateId);
        if (path.equals("redstone_wall_torch")
                || path.equals("lever")
                || path.equals("tripwire_hook")) {
            return (offset / 2) % 4;
        }
        if (path.equals("repeater") || path.equals("comparator")) {
            return (offset / 4) % 4;
        }
        if (path.equals("calibrated_sculk_sensor")) {
            return (offset / 96) % 4;
        }
        return NORTH;
    }

    public static int facing6(int stateId) {
        String path = path(stateId);
        int offset = offset(stateId);
        int registryFacing;
        if (path.equals("piston") || path.equals("sticky_piston")
                ) {
            registryFacing = offset % 6;
            return sixWayFacing(registryFacing);
        }
        if (path.equals("moving_piston")) {
            registryFacing = (offset / 2) % 6;
            return sixWayFacing(registryFacing);
        }
        if (path.equals("piston_head")) {
            registryFacing = (offset / 4) % 6;
            return sixWayFacing(registryFacing);
        }
        if (path.equals("observer")) {
            registryFacing = (offset / 2) % 6;
            return sixWayFacing(registryFacing);
        }
        if (path.endsWith("lightning_rod")) {
            return sixWayFacing((offset / 4) % 6);
        }
        return NORTH;
    }

    public static int mountingFace(int stateId) {
        String path = path(stateId);
        if (!path.equals("lever") && !path.endsWith("_button")) return 0;
        return offset(stateId) / 8;
    }

    public static int wireConnection(int stateId, int direction) {
        if (!path(stateId).equals("redstone_wire")) return CONNECTION_NONE;
        int offset = offset(stateId);
        int propertyIndex = switch (direction) {
            case EAST -> offset / 432;
            case NORTH -> (offset / 144) % 3;
            case SOUTH -> (offset / 3) % 3;
            case WEST -> offset % 3;
            default -> 2;
        };
        return switch (propertyIndex) {
            case 0 -> CONNECTION_UP;
            case 1 -> CONNECTION_SIDE;
            default -> CONNECTION_NONE;
        };
    }

    public static boolean tripwireConnected(int stateId, int direction) {
        if (!path(stateId).equals("tripwire")) return false;
        int bit = switch (direction) {
            case EAST -> 4;
            case NORTH -> 3;
            case SOUTH -> 1;
            case WEST -> 0;
            default -> -1;
        };
        return bit >= 0 && ((offset(stateId) >> bit) & 1) == 0;
    }

    public static boolean tripwireAttached(int stateId) {
        String path = path(stateId);
        int offset = offset(stateId);
        if (path.equals("tripwire")) return ((offset >> 6) & 1) == 0;
        if (path.equals("tripwire_hook")) return (offset / 8) % 2 == 0;
        return false;
    }

    public static int railShape(int stateId) {
        String path = path(stateId);
        int offset = offset(stateId);
        return path.equals("rail") ? offset / 2 : (offset / 2) % 6;
    }

    public static boolean pistonExtended(int stateId) {
        String path = path(stateId);
        return (path.equals("piston") || path.equals("sticky_piston"))
                && offset(stateId) / 6 == 0;
    }

    public static boolean pistonSticky(int stateId) {
        String path = path(stateId);
        return path.equals("sticky_piston")
                || path.equals("piston_head") && offset(stateId) % 2 == 1
                || path.equals("moving_piston") && offset(stateId) % 2 == 1;
    }

    public static boolean pistonHeadShort(int stateId) {
        return path(stateId).equals("piston_head")
                && (offset(stateId) / 2) % 2 == 0;
    }

    public static int repeaterDelay(int stateId) {
        return path(stateId).equals("repeater")
                ? offset(stateId) / 16 + 1 : 1;
    }

    public static boolean repeaterLocked(int stateId) {
        return path(stateId).equals("repeater")
                && (offset(stateId) / 2) % 2 == 0;
    }

    public static boolean comparatorSubtracting(int stateId) {
        return path(stateId).equals("comparator")
                && (offset(stateId) / 2) % 2 != 0;
    }

    public static boolean daylightInverted(int stateId) {
        return path(stateId).equals("daylight_detector")
                && offset(stateId) / 16 == 0;
    }

    public static int sculkPhase(int stateId) {
        String path = path(stateId);
        return path.equals("sculk_sensor")
                || path.equals("calibrated_sculk_sensor")
                ? (offset(stateId) / 2) % 3 : 0;
    }

    public static int redstoneColor(int power) {
        float level = Math.max(0, Math.min(15, power)) / 15F;
        float red = level == 0F ? 0.30F : level * 0.60F + 0.40F;
        float green = Math.max(0F, level * level * 0.70F - 0.50F);
        float blue = Math.max(0F, level * level * 0.60F - 0.70F);
        return 0xFF000000
                | Math.round(red * 255F) << 16
                | Math.round(green * 255F) << 8
                | Math.round(blue * 255F);
    }

    public static boolean isPoweredRail(String path) {
        return path.equals("powered_rail")
                || path.equals("detector_rail")
                || path.equals("activator_rail");
    }

    private static int sixWayFacing(int registryFacing) {
        return switch (registryFacing) {
            case 1 -> EAST;
            case 2 -> SOUTH;
            case 3 -> WEST;
            case 4 -> UP;
            case 5 -> DOWN;
            default -> NORTH;
        };
    }
}
