package com.dudal.minecraftchat.protocol;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.viaversion.api.data.MappingDataLoader;

import java.util.List;
import java.util.Locale;

final class BlockStateTerrainColors {
    private static final int MAP_NEUTRAL = 0x758077;
    private static final int MAP_SOURCE_WEIGHT = 75;
    private static volatile List<String> identifiers = List.of();

    private BlockStateTerrainColors() {}

    static boolean isAir(int stateId) {
        String identifier = identifier(stateId);
        return stateId == 0 || identifier.endsWith(":air")
                || identifier.endsWith("_air") || identifier.equals("air");
    }

    static int colorFor(int stateId) {
        int vanilla = VanillaMapColors26_2.colorForState(stateId);
        if (vanilla == 0) return 0;
        int red = mute((vanilla >>> 16) & 0xff, (MAP_NEUTRAL >>> 16) & 0xff);
        int green = mute((vanilla >>> 8) & 0xff, (MAP_NEUTRAL >>> 8) & 0xff);
        int blue = mute(vanilla & 0xff, MAP_NEUTRAL & 0xff);
        return 0xff000000 | red << 16 | green << 8 | blue;
    }

    static String identifier(int stateId) {
        int blockId = BlockStateRegistry26_2.blockId(stateId);
        List<String> currentIdentifiers = identifiers();
        if (blockId >= 0 && blockId < currentIdentifiers.size()) {
            String identifier = currentIdentifiers.get(blockId);
            if (identifier != null && !identifier.isBlank()) {
                return identifier.toLowerCase(Locale.ROOT);
            }
        }
        return "state_" + stateId;
    }

    private static int mute(int source, int neutral) {
        return (source * MAP_SOURCE_WEIGHT
                + neutral * (100 - MAP_SOURCE_WEIGHT) + 50) / 100;
    }

    private static List<String> identifiers() {
        List<String> current = identifiers;
        if (!current.isEmpty()) return current;
        synchronized (BlockStateTerrainColors.class) {
            current = identifiers;
            if (!current.isEmpty()) return current;
            identifiers = loadIdentifiers();
            return identifiers;
        }
    }

    private static List<String> loadIdentifiers() {
        try {
            MappingDataLoader loader = MappingDataLoader.INSTANCE;
            CompoundTag data = loader.loadNBT("identifiers-26.2.nbt");
            List<String> loaded = loader.identifiersFromGlobalIds(data, "blocks");
            return loaded == null ? List.of() : List.copyOf(loaded);
        } catch (Throwable ignored) {
            return List.of();
        }
    }
}
