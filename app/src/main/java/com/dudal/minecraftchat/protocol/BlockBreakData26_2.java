package com.dudal.minecraftchat.protocol;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/** Official Java 26.2 block hardness and default-tool mining data. */
final class BlockBreakData26_2 {
    static final long UNBREAKABLE = Long.MAX_VALUE;
    private static final String RESOURCE =
            "/com/dudal/minecraftchat/protocol/block_break_26_2.bin";
    private static final int MAGIC = 0x4D434244;
    private static final int VERSION = 1;
    private static final Data DATA = load();

    private BlockBreakData26_2() {
    }

    static void preload() {
        // Accessing the class initializes DATA on the connection worker so
        // the first mining gesture never has to parse the resource on UI.
    }

    static long durationMillis(
            int stateId, String itemIdentifier,
            boolean onGround, boolean submerged) {
        if (stateId < 0 || stateId >= DATA.hardness.length) {
            return UNBREAKABLE;
        }
        float hardness = DATA.hardness[stateId];
        if (hardness < 0F) return UNBREAKABLE;
        if (hardness == 0F) return 50L;

        ToolProfile tool = DATA.tools.get(normalize(itemIdentifier));
        float speed = tool == null ? 1F : tool.speed(stateId);
        boolean correct = !DATA.requiresCorrectTool[stateId]
                || tool != null && tool.correct(stateId);
        // Vanilla's default submerged mining-speed attribute is 0.2 and
        // airborne mining is divided by five.
        if (submerged) speed *= 0.2F;
        if (!onGround) speed /= 5F;
        if (speed <= 0F) return UNBREAKABLE;

        float progressPerTick = speed / hardness / (correct ? 30F : 100F);
        if (progressPerTick <= 0F) return UNBREAKABLE;
        long ticks = Math.max(1L, (long) Math.ceil(1D / progressPerTick));
        return ticks >= Long.MAX_VALUE / 50L
                ? UNBREAKABLE : ticks * 50L;
    }

    static float hardness(int stateId) {
        return stateId >= 0 && stateId < DATA.hardness.length
                ? DATA.hardness[stateId] : -1F;
    }

    private static String normalize(String identifier) {
        if (identifier == null || identifier.isBlank()) return "";
        return identifier.indexOf(':') >= 0
                ? identifier.toLowerCase()
                : "minecraft:" + identifier.toLowerCase();
    }

    private static Data load() {
        try (InputStream resource = BlockBreakData26_2.class
                .getResourceAsStream(RESOURCE)) {
            if (resource == null) return Data.empty();
            try (DataInputStream input = new DataInputStream(
                    new BufferedInputStream(resource))) {
                if (input.readInt() != MAGIC || input.readInt() != VERSION) {
                    return Data.empty();
                }
                int stateCount = input.readInt();
                if (stateCount <= 0 || stateCount > 100_000) {
                    return Data.empty();
                }
                float[] hardness = new float[stateCount];
                boolean[] requiresCorrectTool = new boolean[stateCount];
                for (int stateId = 0; stateId < stateCount; stateId++) {
                    hardness[stateId] = input.readFloat();
                    requiresCorrectTool[stateId] = input.readBoolean();
                }
                int toolCount = input.readInt();
                Map<String, ToolProfile> tools = new HashMap<>(toolCount * 2);
                for (int toolIndex = 0; toolIndex < toolCount; toolIndex++) {
                    String identifier = input.readUTF();
                    int entryCount = input.readInt();
                    int[] stateIds = new int[entryCount];
                    float[] speeds = new float[entryCount];
                    boolean[] correct = new boolean[entryCount];
                    for (int entry = 0; entry < entryCount; entry++) {
                        stateIds[entry] = input.readInt();
                        speeds[entry] = input.readFloat();
                        correct[entry] = input.readBoolean();
                    }
                    tools.put(identifier,
                            new ToolProfile(stateIds, speeds, correct));
                }
                return new Data(hardness, requiresCorrectTool, Map.copyOf(tools));
            }
        } catch (IOException | RuntimeException ignored) {
            return Data.empty();
        }
    }

    private record Data(float[] hardness, boolean[] requiresCorrectTool,
                        Map<String, ToolProfile> tools) {
        private static Data empty() {
            float[] hardness = new float[BlockStateRegistry26_2.stateCount()];
            Arrays.fill(hardness, -1F);
            return new Data(hardness, new boolean[hardness.length], Map.of());
        }
    }

    private record ToolProfile(
            int[] stateIds, float[] speeds, boolean[] correct) {
        private int index(int stateId) {
            return Arrays.binarySearch(stateIds, stateId);
        }

        private float speed(int stateId) {
            int index = index(stateId);
            return index >= 0 ? speeds[index] : 1F;
        }

        private boolean correct(int stateId) {
            int index = index(stateId);
            return index >= 0 && correct[index];
        }
    }
}
