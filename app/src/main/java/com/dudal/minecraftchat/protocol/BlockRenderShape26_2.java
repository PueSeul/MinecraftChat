package com.dudal.minecraftchat.protocol;

import java.util.Arrays;

/**
 * Compact render-shape hints for common non-full blocks in the 26.2 registry.
 *
 * <p>The network protocol supplies numeric block states without model JSON.
 * These hints preserve the important silhouette while keeping the mobile
 * renderer independent from Minecraft's full model and texture pipeline.</p>
 */
public final class BlockRenderShape26_2 {
    public static final int AIR = 0;
    public static final int FULL_CUBE = 1;
    public static final int SLAB_BOTTOM = 2;
    public static final int SLAB_TOP = 3;
    public static final int CARPET = 4;
    public static final int LADDER_NORTH = 5;
    public static final int LADDER_SOUTH = 6;
    public static final int LADDER_WEST = 7;
    public static final int LADDER_EAST = 8;
    public static final int PRESSURE_PLATE = 9;
    public static final int TRAPDOOR_BOTTOM = 10;
    public static final int SCAFFOLDING = 11;
    public static final int TRAPDOOR_TOP = 12;
    public static final int TRAPDOOR_NORTH = 13;
    public static final int TRAPDOOR_SOUTH = 14;
    public static final int TRAPDOOR_WEST = 15;
    public static final int SNOW_LAYER_BASE = 16;
    public static final int TRAPDOOR_EAST = 24;
    public static final int FENCE_GATE_NS_CLOSED = 25;
    public static final int FENCE_GATE_EW_CLOSED = 26;
    public static final int FENCE_GATE_NS_OPEN = 27;
    public static final int FENCE_GATE_EW_OPEN = 28;
    public static final int DOOR_NORTH = 29;
    public static final int DOOR_SOUTH = 30;
    public static final int DOOR_WEST = 31;
    public static final int DOOR_EAST = 32;
    public static final int SHELF_NORTH = 33;
    public static final int SHELF_SOUTH = 34;
    public static final int SHELF_WEST = 35;
    public static final int SHELF_EAST = 36;
    public static final int STANDING_SIGN_BASE = 37;
    public static final int WALL_SIGN_NORTH = 53;
    public static final int WALL_SIGN_SOUTH = 54;
    public static final int WALL_SIGN_WEST = 55;
    public static final int WALL_SIGN_EAST = 56;
    public static final int HANGING_SIGN_BASE = 57;
    public static final int WALL_HANGING_SIGN_NORTH = 73;
    public static final int WALL_HANGING_SIGN_SOUTH = 74;
    public static final int WALL_HANGING_SIGN_WEST = 75;
    public static final int WALL_HANGING_SIGN_EAST = 76;
    public static final int BED_NORTH_HEAD = 77;
    public static final int BED_NORTH_FOOT = 78;
    public static final int BED_SOUTH_HEAD = 79;
    public static final int BED_SOUTH_FOOT = 80;
    public static final int BED_WEST_HEAD = 81;
    public static final int BED_WEST_FOOT = 82;
    public static final int BED_EAST_HEAD = 83;
    public static final int BED_EAST_FOOT = 84;
    public static final int CHEST_NORTH = 85;
    public static final int CHEST_SOUTH = 86;
    public static final int CHEST_WEST = 87;
    public static final int CHEST_EAST = 88;
    public static final int END_PORTAL_FRAME_EMPTY = 89;
    public static final int END_PORTAL_FRAME_FILLED = 90;
    public static final int BUTTON_FLOOR = 91;
    public static final int BUTTON_CEILING = 92;
    public static final int BUTTON_NORTH = 93;
    public static final int BUTTON_SOUTH = 94;
    public static final int BUTTON_WEST = 95;
    public static final int BUTTON_EAST = 96;
    public static final int REDSTONE_WIRE = 97;
    public static final int REDSTONE_TORCH = 98;
    public static final int REDSTONE_WALL_TORCH = 99;
    public static final int REPEATER = 100;
    public static final int COMPARATOR = 101;
    public static final int LEVER = 102;
    public static final int DAYLIGHT_DETECTOR = 103;
    public static final int TRIPWIRE = 104;
    public static final int TRIPWIRE_HOOK = 105;
    public static final int PISTON = 106;
    public static final int PISTON_HEAD = 107;
    public static final int RAIL = 108;
    public static final int HOPPER = 109;
    public static final int LIGHTNING_ROD = 110;
    public static final int SCULK_SENSOR = 111;
    public static final int REDSTONE_LAMP = 112;
    public static final int OBSERVER = 113;
    public static final int COPPER_BULB = 114;
    public static final int STAIRS = 115;
    public static final int FENCE = 116;
    public static final int WALL = 117;
    public static final int PANE = 118;
    public static final int PLANT = 119;
    public static final int CROP = 120;
    public static final int FLUID = 121;
    public static final int TORCH = 122;
    public static final int LANTERN = 123;
    public static final int ANVIL = 124;
    public static final int STANDING_BANNER_BASE = 125;
    public static final int WALL_BANNER_NORTH = 141;
    public static final int WALL_BANNER_SOUTH = 142;
    public static final int WALL_BANNER_WEST = 143;
    public static final int WALL_BANNER_EAST = 144;

    private static final int SNOW_BLOCK_ID = 276;
    private static final int SCAFFOLDING_BLOCK_ID = 837;
    private static final int END_PORTAL_FRAME_BLOCK_ID = 392;
    private static final int LADDER_FIRST_STATE = 5719;
    private static final int LADDER_LAST_STATE = 5726;
    private static final int[] CARPET_BLOCK_IDS = {
            538, 539, 540, 541, 542, 543, 544, 545,
            546, 547, 548, 549, 550, 551, 552, 553,
            1140, 1189
    };
    private static final int[] SLAB_BLOCK_IDS = {
            378, 533, 534, 535,
            599, 600, 601, 602, 603, 604, 605, 606,
            607, 608, 609, 610, 611, 612, 613, 614,
            615, 616, 617, 618, 619, 620, 621, 622, 623,
            811, 812, 813, 814, 815, 816, 817, 818,
            819, 820, 821, 822, 823,
            885, 886, 927, 932, 937,
            985, 989, 994, 1000, 1004, 1008, 1013, 1017, 1021,
            1068, 1069, 1070, 1071, 1072, 1073, 1074, 1075,
            1154, 1158, 1162, 1166
    };
    private static final int[] PRESSURE_PLATE_BLOCK_IDS = {
            259, 261, 262, 263, 264, 265, 266, 267, 268, 269, 270,
            471, 472, 887, 888, 938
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
    private static final int[] SHELF_BLOCK_IDS = {
            180, 181, 182, 183, 184, 185,
            186, 187, 188, 189, 190, 191
    };
    private static final int[] STANDING_SIGN_BLOCK_IDS = {
            210, 211, 212, 213, 214, 215, 216, 217, 218, 219,
            901, 902
    };
    private static final int[] WALL_SIGN_BLOCK_IDS = {
            224, 225, 226, 227, 228, 229, 230, 231, 232, 233,
            903, 904
    };
    private static final int[] HANGING_SIGN_BLOCK_IDS = {
            234, 235, 236, 237, 238, 239, 240, 241, 242, 243,
            244, 245
    };
    private static final int[] WALL_HANGING_SIGN_BLOCK_IDS = {
            246, 247, 248, 249, 250, 251, 252, 253, 254, 255,
            256, 257
    };
    private static final int[] BED_BLOCK_IDS = {
            110, 111, 112, 113, 114, 115, 116, 117,
            118, 119, 120, 121, 122, 123, 124, 125
    };
    private static final int[] CHEST_BLOCK_IDS = {
            201, 400, 470,
            1108, 1109, 1110, 1111, 1112, 1113, 1114, 1115
    };

    private BlockRenderShape26_2() {}

    public static int forState(int stateId) {
        if (BlockStateTerrainColors.isAir(stateId)) {
            return AIR;
        }
        String path = RedstoneRenderState26_2.path(stateId);
        int redstoneShape = redstoneShape(path);
        if (redstoneShape != FULL_CUBE) return redstoneShape;
        int commonShape = commonModelShape(path);
        if (commonShape != FULL_CUBE) return commonShape;
        if (path.endsWith("_wall_banner")) {
            int blockId = BlockStateRegistry26_2.blockId(stateId);
            int first = BlockStateRegistry26_2.firstStateId(blockId);
            int count = BlockStateRegistry26_2.stateCountForBlock(blockId);
            int facing = Math.max(0, stateId - first)
                    / (count >= 8 ? 2 : 1);
            return switch (Math.min(3, facing)) {
                case 0 -> WALL_BANNER_NORTH;
                case 1 -> WALL_BANNER_SOUTH;
                case 2 -> WALL_BANNER_WEST;
                default -> WALL_BANNER_EAST;
            };
        }
        if (path.endsWith("_banner")) {
            int blockId = BlockStateRegistry26_2.blockId(stateId);
            int first = BlockStateRegistry26_2.firstStateId(blockId);
            int count = BlockStateRegistry26_2.stateCountForBlock(blockId);
            int rotation = Math.max(0, stateId - first)
                    / (count >= 32 ? 2 : 1);
            return STANDING_BANNER_BASE + Math.min(15, rotation);
        }
        if (stateId >= LADDER_FIRST_STATE && stateId <= LADDER_LAST_STATE) {
            return switch ((stateId - LADDER_FIRST_STATE) / 2) {
                case 0 -> LADDER_NORTH;
                case 1 -> LADDER_SOUTH;
                case 2 -> LADDER_WEST;
                default -> LADDER_EAST;
            };
        }
        int blockId = BlockStateRegistry26_2.blockId(stateId);
        if (path.endsWith("_button")) {
            int first = BlockStateRegistry26_2.firstStateId(blockId);
            int offset = Math.max(0, stateId - first);
            int face = offset / 8;
            if (face == 0) return BUTTON_FLOOR;
            if (face == 2) return BUTTON_CEILING;
            return switch (Math.floorMod(offset, 8) / 2) {
                case 0 -> BUTTON_NORTH;
                case 1 -> BUTTON_SOUTH;
                case 2 -> BUTTON_WEST;
                default -> BUTTON_EAST;
            };
        }
        if (blockId == END_PORTAL_FRAME_BLOCK_ID) {
            int offset = stateId
                    - BlockStateRegistry26_2.firstStateId(blockId);
            return offset >= 0 && offset < 4
                    ? END_PORTAL_FRAME_FILLED
                    : END_PORTAL_FRAME_EMPTY;
        }
        if (blockId == SNOW_BLOCK_ID) {
            int first = BlockStateRegistry26_2.firstStateId(blockId);
            int layers = Math.max(1, Math.min(8, stateId - first + 1));
            return SNOW_LAYER_BASE + layers - 1;
        }
        if (Arrays.binarySearch(CARPET_BLOCK_IDS, blockId) >= 0) {
            return CARPET;
        }
        if (Arrays.binarySearch(PRESSURE_PLATE_BLOCK_IDS, blockId) >= 0) {
            return PRESSURE_PLATE;
        }
        if (Arrays.binarySearch(TRAPDOOR_BLOCK_IDS, blockId) >= 0) {
            int first = BlockStateRegistry26_2.firstStateId(blockId);
            int offset = Math.max(0, stateId - first);
            int facing = offset / 16;
            boolean topHalf = Math.floorMod(offset, 16) < 8;
            boolean open = Math.floorMod(offset, 8) < 4;
            if (!open) {
                return topHalf ? TRAPDOOR_TOP : TRAPDOOR_BOTTOM;
            }
            return switch (facing) {
                case 0 -> TRAPDOOR_NORTH;
                case 1 -> TRAPDOOR_SOUTH;
                case 2 -> TRAPDOOR_WEST;
                default -> TRAPDOOR_EAST;
            };
        }
        if (Arrays.binarySearch(FENCE_GATE_BLOCK_IDS, blockId) >= 0) {
            int first = BlockStateRegistry26_2.firstStateId(blockId);
            int offset = Math.max(0, stateId - first);
            int facing = offset / 8;
            boolean open = Math.floorMod(offset, 4) < 2;
            boolean spansX = facing == 0 || facing == 1;
            if (open) {
                return spansX ? FENCE_GATE_NS_OPEN : FENCE_GATE_EW_OPEN;
            }
            return spansX ? FENCE_GATE_NS_CLOSED : FENCE_GATE_EW_CLOSED;
        }
        if (Arrays.binarySearch(DOOR_BLOCK_IDS, blockId) >= 0) {
            int first = BlockStateRegistry26_2.firstStateId(blockId);
            int offset = Math.max(0, stateId - first);
            int facing = offset / 16;
            boolean hingeRight = Math.floorMod(offset, 8) >= 4;
            boolean open = Math.floorMod(offset, 4) < 2;
            if (!open) {
                return doorForFacing(facing);
            }
            return switch (facing) {
                case 0 -> hingeRight ? DOOR_WEST : DOOR_EAST;
                case 1 -> hingeRight ? DOOR_EAST : DOOR_WEST;
                case 2 -> hingeRight ? DOOR_SOUTH : DOOR_NORTH;
                default -> hingeRight ? DOOR_NORTH : DOOR_SOUTH;
            };
        }
        if (Arrays.binarySearch(SHELF_BLOCK_IDS, blockId) >= 0) {
            int first = BlockStateRegistry26_2.firstStateId(blockId);
            return switch (Math.max(0, stateId - first) / 16) {
                case 0 -> SHELF_NORTH;
                case 1 -> SHELF_SOUTH;
                case 2 -> SHELF_WEST;
                default -> SHELF_EAST;
            };
        }
        if (Arrays.binarySearch(STANDING_SIGN_BLOCK_IDS, blockId) >= 0) {
            int first = BlockStateRegistry26_2.firstStateId(blockId);
            return STANDING_SIGN_BASE
                    + Math.min(15, Math.max(0, stateId - first) / 2);
        }
        if (Arrays.binarySearch(WALL_SIGN_BLOCK_IDS, blockId) >= 0) {
            int first = BlockStateRegistry26_2.firstStateId(blockId);
            return wallSignForFacing(
                    Math.max(0, stateId - first) / 2, false);
        }
        if (Arrays.binarySearch(HANGING_SIGN_BLOCK_IDS, blockId) >= 0) {
            int first = BlockStateRegistry26_2.firstStateId(blockId);
            int offset = Math.floorMod(stateId - first, 32);
            return HANGING_SIGN_BASE + Math.min(15, offset / 2);
        }
        if (Arrays.binarySearch(
                WALL_HANGING_SIGN_BLOCK_IDS, blockId) >= 0) {
            int first = BlockStateRegistry26_2.firstStateId(blockId);
            return wallSignForFacing(
                    Math.max(0, stateId - first) / 2, true);
        }
        if (Arrays.binarySearch(BED_BLOCK_IDS, blockId) >= 0) {
            int first = BlockStateRegistry26_2.firstStateId(blockId);
            int offset = Math.max(0, stateId - first);
            int facing = offset / 4;
            boolean head = Math.floorMod(offset, 2) == 0;
            return BED_NORTH_HEAD + facing * 2 + (head ? 0 : 1);
        }
        if (Arrays.binarySearch(CHEST_BLOCK_IDS, blockId) >= 0) {
            int first = BlockStateRegistry26_2.firstStateId(blockId);
            int stateCount = blockId == 400 ? 8 : 24;
            int facingStride = stateCount / 4;
            int facing = Math.max(0, stateId - first) / facingStride;
            return switch (facing) {
                case 0 -> CHEST_NORTH;
                case 1 -> CHEST_SOUTH;
                case 2 -> CHEST_WEST;
                default -> CHEST_EAST;
            };
        }
        if (blockId == SCAFFOLDING_BLOCK_ID) {
            return SCAFFOLDING;
        }
        if (Arrays.binarySearch(SLAB_BLOCK_IDS, blockId) >= 0) {
            int first = BlockStateRegistry26_2.firstStateId(blockId);
            int slabType = Math.max(0, stateId - first) / 2;
            return switch (slabType) {
                case 0 -> SLAB_TOP;
                case 1 -> SLAB_BOTTOM;
                default -> FULL_CUBE;
            };
        }
        return FULL_CUBE;
    }

    private static int redstoneShape(String path) {
        if (path.equals("redstone_wire")) return REDSTONE_WIRE;
        if (path.equals("redstone_torch")) return REDSTONE_TORCH;
        if (path.equals("redstone_wall_torch")) return REDSTONE_WALL_TORCH;
        if (path.equals("repeater")) return REPEATER;
        if (path.equals("comparator")) return COMPARATOR;
        if (path.equals("lever")) return LEVER;
        if (path.equals("daylight_detector")) return DAYLIGHT_DETECTOR;
        if (path.equals("tripwire")) return TRIPWIRE;
        if (path.equals("tripwire_hook")) return TRIPWIRE_HOOK;
        if (path.equals("piston") || path.equals("sticky_piston")
                || path.equals("moving_piston")) return PISTON;
        if (path.equals("piston_head")) return PISTON_HEAD;
        if (path.equals("rail") || path.equals("powered_rail")
                || path.equals("detector_rail")
                || path.equals("activator_rail")) return RAIL;
        if (path.equals("hopper")) return HOPPER;
        if (path.endsWith("lightning_rod")) return LIGHTNING_ROD;
        if (path.equals("sculk_sensor")
                || path.equals("calibrated_sculk_sensor")) {
            return SCULK_SENSOR;
        }
        if (path.equals("redstone_lamp")) return REDSTONE_LAMP;
        if (path.equals("observer")) return OBSERVER;
        if (path.equals("copper_bulb") || path.endsWith("_copper_bulb")) {
            return COPPER_BULB;
        }
        return FULL_CUBE;
    }

    private static int commonModelShape(String path) {
        if (path.endsWith("_stairs")) return STAIRS;
        if (path.endsWith("_fence")) return FENCE;
        if (path.endsWith("_wall")) return WALL;
        if (path.endsWith("_pane") || path.equals("iron_bars")) return PANE;
        if (path.equals("water") || path.equals("lava")) return FLUID;
        if (path.equals("torch") || path.equals("wall_torch")
                || path.equals("soul_torch") || path.equals("soul_wall_torch")
                || path.equals("copper_torch")
                || path.equals("copper_wall_torch")) return TORCH;
        if (path.endsWith("_lantern") && !path.equals("sea_lantern")
                && !path.equals("jack_o_lantern")) return LANTERN;
        if (path.equals("anvil") || path.endsWith("_anvil")) return ANVIL;
        if (isCrop(path)) return CROP;
        if (isPlant(path)) return PLANT;
        return FULL_CUBE;
    }

    private static boolean isCrop(String path) {
        return path.equals("wheat") || path.equals("carrots")
                || path.equals("potatoes") || path.equals("beetroots")
                || path.equals("nether_wart") || path.endsWith("_crop")
                || path.equals("cocoa") || path.equals("sweet_berry_bush");
    }

    private static boolean isPlant(String path) {
        return path.endsWith("_sapling") || path.endsWith("_flower")
                || path.endsWith("_tulip") || path.endsWith("_mushroom")
                || path.endsWith("_bush") || path.endsWith("_roots")
                || path.endsWith("_grass") || path.endsWith("_fern")
                || path.endsWith("_coral") || path.endsWith("_coral_fan")
                || path.equals("short_grass") || path.equals("fern")
                || path.equals("dandelion") || path.equals("poppy")
                || path.equals("blue_orchid") || path.equals("allium")
                || path.equals("azure_bluet") || path.equals("oxeye_daisy")
                || path.equals("cornflower") || path.equals("lily_of_the_valley")
                || path.equals("wither_rose") || path.equals("dead_bush")
                || path.equals("torchflower") || path.equals("spore_blossom")
                || path.equals("lily_pad") || path.equals("vine")
                || path.endsWith("_vines") || path.equals("small_dripleaf")
                || path.equals("big_dripleaf") || path.equals("hanging_roots");
    }

    public static boolean isSnowLayer(int shape) {
        return shape >= SNOW_LAYER_BASE && shape < SNOW_LAYER_BASE + 8;
    }

    public static float snowHeight(int shape) {
        if (!isSnowLayer(shape)) return 1F;
        return (shape - SNOW_LAYER_BASE + 1) / 8F;
    }

    /**
     * Some thin vanilla models intentionally have no map color. They still
     * need a muted fallback or the lightweight renderer would omit them.
     */
    public static int fallbackColor(int stateId, int shape) {
        int blockId = BlockStateRegistry26_2.blockId(stateId);
        String path = RedstoneRenderState26_2.path(stateId);
        if (shape == REDSTONE_WIRE || shape == REDSTONE_TORCH
                || shape == REDSTONE_WALL_TORCH) {
            return RedstoneRenderState26_2.redstoneColor(
                    RedstoneRenderState26_2.power(stateId));
        }
        if (shape == REPEATER || shape == COMPARATOR) return 0xFFB8A7A0;
        if (shape == LEVER || shape == TRIPWIRE_HOOK) return 0xFF817A70;
        if (shape == TRIPWIRE) return 0xFF686A68;
        if (shape == DAYLIGHT_DETECTOR) return 0xFF9E744D;
        if (shape == PISTON || shape == PISTON_HEAD) return 0xFF8A785E;
        if (shape == RAIL) return 0xFF77736A;
        if (shape == HOPPER) return 0xFF595B5C;
        if (shape == LIGHTNING_ROD) return 0xFFB56F52;
        if (shape == SCULK_SENSOR) return 0xFF315F62;
        if (shape == REDSTONE_LAMP) {
            return RedstoneRenderState26_2.lit(stateId)
                    ? 0xFFC68B50 : 0xFF765C4C;
        }
        if (shape == OBSERVER) return 0xFF777571;
        if (shape == COPPER_BULB) {
            return RedstoneRenderState26_2.lit(stateId)
                    ? 0xFFD39B58 : 0xFF80705D;
        }
        if (shape == STAIRS || shape == FENCE) return 0xFF8B7254;
        if (shape == WALL || shape == ANVIL) return 0xFF73716C;
        if (shape == PANE) return path.equals("iron_bars")
                ? 0xFF8A8E8D : 0xFF9DB5B6;
        if (shape == PLANT || shape == CROP) return 0xFF6F945B;
        if (shape == FLUID) return path.equals("lava")
                ? 0xFFC96E3E : 0xFF527FAD;
        if (shape == TORCH) return path.startsWith("soul_")
                ? 0xFF5EAAA5 : 0xFFD79A58;
        if (shape == LANTERN) return path.startsWith("soul_")
                ? 0xFF5EAAA5 : 0xFFB58550;
        if (path.equals("redstone_block")) return 0xFF9D2D25;
        if (path.contains("redstone_ore")) return 0xFF78615D;
        if (path.equals("target")) return 0xFFB7A18E;
        if (path.equals("dispenser") || path.equals("dropper")
                || path.equals("crafter")) return 0xFF777570;
        if (path.equals("note_block")) return 0xFF80543F;
        if (blockId >= 110 && blockId <= 125) {
            int[] bedColors = {
                    0xFFD5D5D1, 0xFFB97B45, 0xFFA56A9E, 0xFF6F97AE,
                    0xFFC4A94E, 0xFF7FA35B, 0xFFB98283, 0xFF626665,
                    0xFF9A9D98, 0xFF568F91, 0xFF75658F, 0xFF6B789C,
                    0xFF795D48, 0xFF627F58, 0xFF9C5855, 0xFF484A49
            };
            return bedColors[blockId - 110];
        }
        if (blockId == 260) {
            return 0xFF88908F;
        }
        if (blockId >= 1076 && blockId <= 1091) {
            return blockId == 1079 || blockId == 1083
                    || blockId == 1087 || blockId == 1091
                    ? 0xFF658F80 : 0xFFA9785F;
        }
        if (blockId >= 1108 && blockId <= 1115) {
            return blockId == 1111 || blockId == 1115
                    ? 0xFF658F80 : 0xFFA9785F;
        }
        if (shape == LADDER_NORTH || shape == LADDER_SOUTH
                || shape == LADDER_WEST || shape == LADDER_EAST
                || shape == SCAFFOLDING
                || isDoor(shape) || isShelf(shape)
                || isSign(shape) || isHangingSign(shape)
                || isBanner(shape)
                || isBed(shape) || isChest(shape)
                || shape == FENCE_GATE_NS_CLOSED
                || shape == FENCE_GATE_EW_CLOSED
                || shape == FENCE_GATE_NS_OPEN
                || shape == FENCE_GATE_EW_OPEN
                || shape == TRAPDOOR_BOTTOM || shape == TRAPDOOR_TOP
                || shape == TRAPDOOR_NORTH || shape == TRAPDOOR_SOUTH
                || shape == TRAPDOOR_WEST || shape == TRAPDOOR_EAST
                || isButton(shape)) {
            return 0xFF8A7354;
        }
        if (shape == END_PORTAL_FRAME_EMPTY
                || shape == END_PORTAL_FRAME_FILLED) {
            return 0xFF6F8062;
        }
        return materialFallback(path);
    }

    private static int materialFallback(String path) {
        if (path.equals("barrier") || path.equals("light")
                || path.equals("structure_void") || path.equals("air")
                || path.endsWith("_air")) return 0;
        if (path.contains("copper")) return 0xFF9A6C54;
        if (path.contains("gold")) return 0xFFC2A34D;
        if (path.contains("iron")) return 0xFFA3A5A0;
        if (path.contains("diamond")) return 0xFF66AAA4;
        if (path.contains("emerald")) return 0xFF5B9F70;
        if (path.contains("lapis")) return 0xFF536F9C;
        if (path.contains("amethyst")) return 0xFF826C9C;
        if (path.contains("quartz")) return 0xFFC5BFB0;
        if (path.contains("nether") || path.contains("crimson")) {
            return 0xFF765053;
        }
        if (path.contains("warped")) return 0xFF507A77;
        if (path.contains("deepslate") || path.contains("blackstone")) {
            return 0xFF55575A;
        }
        if (path.contains("stone") || path.contains("cobble")
                || path.contains("brick") || path.contains("concrete")) {
            return 0xFF77746E;
        }
        if (path.contains("sand") || path.contains("terracotta")) {
            return 0xFFA58A68;
        }
        if (path.contains("dirt") || path.contains("mud")
                || path.contains("clay")) return 0xFF79624F;
        if (path.contains("leaves") || path.contains("moss")) {
            return 0xFF5F8054;
        }
        if (path.contains("log") || path.contains("wood")
                || path.contains("planks") || path.contains("bamboo")) {
            return 0xFF866D50;
        }
        if (path.contains("ice") || path.contains("glass")) {
            return 0xFF90AEB2;
        }
        int hash = path.hashCode();
        int red = 82 + Math.floorMod(hash, 48);
        int green = 82 + Math.floorMod(hash >>> 7, 48);
        int blue = 82 + Math.floorMod(hash >>> 14, 48);
        return 0xFF000000 | red << 16 | green << 8 | blue;
    }

    public static boolean isDoor(int shape) {
        return shape >= DOOR_NORTH && shape <= DOOR_EAST;
    }

    public static boolean isShelf(int shape) {
        return shape >= SHELF_NORTH && shape <= SHELF_EAST;
    }

    public static boolean isSign(int shape) {
        return shape >= STANDING_SIGN_BASE && shape <= WALL_SIGN_EAST;
    }

    public static boolean isStandingSign(int shape) {
        return shape >= STANDING_SIGN_BASE
                && shape < STANDING_SIGN_BASE + 16;
    }

    public static boolean isHangingSign(int shape) {
        return shape >= HANGING_SIGN_BASE
                && shape <= WALL_HANGING_SIGN_EAST;
    }

    public static boolean isRotatingHangingSign(int shape) {
        return shape >= HANGING_SIGN_BASE
                && shape < HANGING_SIGN_BASE + 16;
    }

    public static int signRotation(int shape) {
        if (isStandingSign(shape)) return shape - STANDING_SIGN_BASE;
        if (isRotatingHangingSign(shape)) return shape - HANGING_SIGN_BASE;
        return 0;
    }

    public static boolean isBanner(int shape) {
        return shape >= STANDING_BANNER_BASE
                && shape <= WALL_BANNER_EAST;
    }

    public static boolean isStandingBanner(int shape) {
        return shape >= STANDING_BANNER_BASE
                && shape < STANDING_BANNER_BASE + 16;
    }

    public static int bannerRotation(int shape) {
        return isStandingBanner(shape)
                ? shape - STANDING_BANNER_BASE : 0;
    }

    public static boolean isBed(int shape) {
        return shape >= BED_NORTH_HEAD && shape <= BED_EAST_FOOT;
    }

    public static boolean isBedHead(int shape) {
        return isBed(shape) && Math.floorMod(shape - BED_NORTH_HEAD, 2) == 0;
    }

    public static boolean isChest(int shape) {
        return shape >= CHEST_NORTH && shape <= CHEST_EAST;
    }

    /** 0=single, 1=left half, 2=right half in vanilla ChestType order. */
    public static int chestPart(int stateId) {
        String path = RedstoneRenderState26_2.path(stateId);
        if (!path.equals("chest") && !path.equals("trapped_chest")) {
            return 0;
        }
        int blockId = BlockStateRegistry26_2.blockId(stateId);
        int first = BlockStateRegistry26_2.firstStateId(blockId);
        return Math.floorMod(stateId - first, 6) / 2;
    }

    /** Vanilla anvil top damage: 0=normal, 1=chipped, 2=damaged. */
    public static int anvilDamageStage(int stateId) {
        return switch (RedstoneRenderState26_2.path(stateId)) {
            case "chipped_anvil" -> 1;
            case "damaged_anvil" -> 2;
            default -> 0;
        };
    }

    public static boolean isButton(int shape) {
        return shape >= BUTTON_FLOOR && shape <= BUTTON_EAST;
    }

    /** Returns whether a vanilla button state is physically depressed. */
    public static boolean isButtonPressed(int stateId) {
        if (!BlockStateTerrainColors.identifier(stateId)
                .endsWith("_button")) {
            return false;
        }
        int blockId = BlockStateRegistry26_2.blockId(stateId);
        int first = BlockStateRegistry26_2.firstStateId(blockId);
        return first >= 0 && Math.floorMod(stateId - first, 2) == 0;
    }

    private static int doorForFacing(int facing) {
        return switch (facing) {
            case 0 -> DOOR_NORTH;
            case 1 -> DOOR_SOUTH;
            case 2 -> DOOR_WEST;
            default -> DOOR_EAST;
        };
    }

    private static int wallSignForFacing(int facing, boolean hanging) {
        int base = hanging
                ? WALL_HANGING_SIGN_NORTH : WALL_SIGN_NORTH;
        return base + Math.min(3, Math.max(0, facing));
    }
}
