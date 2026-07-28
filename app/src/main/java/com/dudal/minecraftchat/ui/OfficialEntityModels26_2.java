package com.dudal.minecraftchat.ui;

import com.dudal.minecraftchat.protocol.MiniMapEntity;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.ArrayList;
import java.util.Locale;
import java.util.Map;

/**
 * Compact geometry baked from the official Java 26.2 LayerDefinitions.
 * Textures and animation state are intentionally omitted; cube coordinates,
 * part pivots, rotations and entity proportions are preserved.
 */
final class OfficialEntityModels26_2 {
    private static final String RESOURCE =
            "/com/dudal/minecraftchat/ui/entity_models_26_2.bin";
    private static final int MAGIC = 0x4D43454D;
    private static final int VERSION = 1;
    private static final Map<String, Model> MODELS = load();
    private static final Model ARMOR_STAND = armorStandMainModel();

    private OfficialEntityModels26_2() {
    }

    static Model player() {
        return MODELS.get("minecraft:player#main");
    }

    static Model forEntity(
            String typeIdentifier, MiniMapEntity.Kind kind) {
        String type = normalize(typeIdentifier);
        if (type.equals("armor_stand")) return ARMOR_STAND;
        Model exact = MODELS.get("minecraft:" + type + "#main");
        if (exact != null) return exact;

        if (type.contains("minecart")) {
            Model minecart = MODELS.get("minecraft:minecart#main");
            if (minecart != null) return minecart;
        }
        if (type.endsWith("_chest_boat")) {
            String wood = type.substring(0,
                    type.length() - "_chest_boat".length());
            return first("minecraft:chest_boat/" + wood + "#main",
                    "minecraft:chest_boat/oak#main");
        }
        if (type.endsWith("_boat")) {
            String wood = type.substring(0, type.length() - "_boat".length());
            return first("minecraft:boat/" + wood + "#main",
                    "minecraft:boat/oak#main");
        }
        if (type.endsWith("_chest_raft")) {
            return MODELS.get("minecraft:chest_boat/bamboo#main");
        }
        if (type.endsWith("_raft")) {
            return MODELS.get("minecraft:boat/bamboo#main");
        }
        if (type.equals("mooshroom") || type.equals("mushroom_cow")) {
            return MODELS.get("minecraft:cow#main");
        }
        if (type.equals("camel_husk")) {
            return MODELS.get("minecraft:camel#main");
        }
        if (type.equals("pufferfish")) {
            return MODELS.get("minecraft:pufferfish_medium#main");
        }
        if (type.equals("tropical_fish")) {
            return MODELS.get("minecraft:tropical_fish_small#main");
        }
        if (type.equals("spectral_arrow")) {
            return MODELS.get("minecraft:arrow#main");
        }
        if (type.equals("breeze_wind_charge")) {
            return MODELS.get("minecraft:wind_charge#main");
        }
        if (type.equals("mannequin")) {
            return MODELS.get("minecraft:player#main");
        }
        if (type.equals("magma_cube")) {
            return first("minecraft:magma_cube#main",
                    "minecraft:slime#main");
        }
        if (type.equals("glow_item_frame")) {
            return MODELS.get("minecraft:item_frame#main");
        }
        if (kind == MiniMapEntity.Kind.ARMOR_STAND) {
            return ARMOR_STAND;
        }
        return null;
    }

    private static Model armorStandMainModel() {
        Model baked = MODELS.get("minecraft:armor_stand#main");
        if (baked == null) return null;
        ArrayList<float[]> visible = new ArrayList<>(baked.cubes().length);
        for (float[] cube : baked.cubes()) {
            Bounds bounds = bounds(cube);
            boolean hiddenEquipmentHead = bounds.minY > 1.40F
                    && bounds.width() > .45F
                    && bounds.height() > .45F
                    && bounds.depth() > .45F;
            if (!hiddenEquipmentHead) visible.add(cube);
        }
        return new Model(visible.toArray(float[][]::new));
    }

    private static Bounds bounds(float[] cube) {
        float minX = Float.POSITIVE_INFINITY;
        float minY = Float.POSITIVE_INFINITY;
        float minZ = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY;
        float maxY = Float.NEGATIVE_INFINITY;
        float maxZ = Float.NEGATIVE_INFINITY;
        for (int index = 0; index < cube.length; index += 3) {
            minX = Math.min(minX, cube[index]);
            minY = Math.min(minY, cube[index + 1]);
            minZ = Math.min(minZ, cube[index + 2]);
            maxX = Math.max(maxX, cube[index]);
            maxY = Math.max(maxY, cube[index + 1]);
            maxZ = Math.max(maxZ, cube[index + 2]);
        }
        return new Bounds(minX, minY, minZ, maxX, maxY, maxZ);
    }

    static Model byKey(String key) {
        return MODELS.get(key);
    }

    private static Model first(String first, String fallback) {
        Model model = MODELS.get(first);
        return model != null ? model : MODELS.get(fallback);
    }

    private static String normalize(String value) {
        if (value == null) return "";
        String normalized = value.toLowerCase(Locale.ROOT);
        int namespace = normalized.indexOf(':');
        return namespace >= 0 ? normalized.substring(namespace + 1) : normalized;
    }

    private static Map<String, Model> load() {
        try (InputStream resource = OfficialEntityModels26_2.class
                .getResourceAsStream(RESOURCE)) {
            if (resource == null) return Map.of();
            try (DataInputStream input = new DataInputStream(
                    new BufferedInputStream(resource))) {
                if (input.readInt() != MAGIC || input.readInt() != VERSION) {
                    return Map.of();
                }
                int modelCount = input.readInt();
                if (modelCount < 0 || modelCount > 2_000) return Map.of();
                Map<String, Model> models = new HashMap<>(modelCount * 2);
                for (int modelIndex = 0; modelIndex < modelCount; modelIndex++) {
                    String key = input.readUTF();
                    int cubeCount = input.readInt();
                    if (cubeCount < 0 || cubeCount > 10_000) return Map.of();
                    float[][] cubes = new float[cubeCount][24];
                    for (float[] cube : cubes) {
                        for (int coordinate = 0;
                             coordinate < cube.length; coordinate++) {
                            cube[coordinate] = input.readFloat();
                        }
                    }
                    models.put(key, new Model(cubes));
                }
                return Map.copyOf(models);
            }
        } catch (IOException | RuntimeException ignored) {
            return Map.of();
        }
    }

    record Model(float[][] cubes) {
    }

    private record Bounds(
            float minX, float minY, float minZ,
            float maxX, float maxY, float maxZ) {
        private float width() { return maxX - minX; }
        private float height() { return maxY - minY; }
        private float depth() { return maxZ - minZ; }
    }
}
