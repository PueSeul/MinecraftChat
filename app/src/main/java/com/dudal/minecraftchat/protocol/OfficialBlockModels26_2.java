package com.dudal.minecraftchat.protocol;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;

/** Compact geometry extracted from the official Java 26.2 block models. */
public final class OfficialBlockModels26_2 {
    private static final String RESOURCE =
            "/com/dudal/minecraftchat/ui/block_models_26_2.bin";
    private static final int MAGIC = 0x4D43424D;
    private static final int VERSION = 2;
    private static final float COORDINATE_SCALE = 4096F;
    private static final Data DATA = load();
    private static final Model DOOR_NORTH = boxModel(
            0F, 0F, 13F / 16F, 1F, 1F, 1F);
    private static final Model DOOR_SOUTH = boxModel(
            0F, 0F, 0F, 1F, 1F, 3F / 16F);
    private static final Model DOOR_WEST = boxModel(
            13F / 16F, 0F, 0F, 1F, 1F, 1F);
    private static final Model DOOR_EAST = boxModel(
            0F, 0F, 0F, 3F / 16F, 1F, 1F);

    private OfficialBlockModels26_2() {
    }

    public static Model forState(int stateId) {
        // The official door JSON is a single 3/16-thick panel. Keep that
        // exact geometry, but place it from the decoded facing/open/hinge
        // state so the renderer does not inherit the old reversed JSON
        // blockstate rotation convention.
        int shape = BlockRenderShape26_2.forState(stateId);
        if (shape == BlockRenderShape26_2.DOOR_NORTH) return DOOR_NORTH;
        if (shape == BlockRenderShape26_2.DOOR_SOUTH) return DOOR_SOUTH;
        if (shape == BlockRenderShape26_2.DOOR_WEST) return DOOR_WEST;
        if (shape == BlockRenderShape26_2.DOOR_EAST) return DOOR_EAST;
        if (stateId < 0 || stateId >= DATA.stateMeshes.length) return null;
        int mesh = DATA.stateMeshes[stateId];
        return mesh < 0 || mesh >= DATA.models.length
                ? null : DATA.models[mesh];
    }

    /**
     * Returns whether this state really hides every part of all six neighbor
     * faces. The coarse shape registry deliberately falls back to FULL_CUBE
     * for unknown 26.2 blocks, including some thin decorative models.
     */
    public static boolean occludesFullCube(int stateId) {
        if (BlockRenderShape26_2.forState(stateId)
                != BlockRenderShape26_2.FULL_CUBE) {
            return false;
        }
        Model model = forState(stateId);
        return model == null || model.occludesUnitCube();
    }

    private static Model boxModel(
            float minX, float minY, float minZ,
            float maxX, float maxY, float maxZ) {
        float[][] corners = {
                {minX, minY, minZ}, {maxX, minY, minZ},
                {maxX, maxY, minZ}, {minX, maxY, minZ},
                {minX, minY, maxZ}, {maxX, minY, maxZ},
                {maxX, maxY, maxZ}, {minX, maxY, maxZ}};
        int[][] faces = {
                {4, 5, 1, 0}, {3, 2, 6, 7},
                {0, 1, 2, 3}, {5, 4, 7, 6},
                {4, 0, 3, 7}, {1, 5, 6, 2}};
        int[] triangles = {0, 1, 2, 0, 2, 3};
        float[] vertices = new float[108];
        int output = 0;
        for (int[] face : faces) {
            for (int triangle : triangles) {
                float[] point = corners[face[triangle]];
                vertices[output++] = point[0];
                vertices[output++] = point[1];
                vertices[output++] = point[2];
            }
        }
        return new Model(vertices);
    }

    /**
     * Returns whether the official JSON mesh can be drawn without sampling its
     * texture alpha. Several vanilla models are deliberately rectangular
     * quads whose visible silhouette lives in transparent pixels. The
     * lightweight renderer keeps its purpose-made geometry for those shapes.
     */
    public static boolean supportsFlatColorShape(int shape) {
        return shape != BlockRenderShape26_2.FLUID
                && shape != BlockRenderShape26_2.RAIL
                && shape != BlockRenderShape26_2.REDSTONE_WIRE
                && shape != BlockRenderShape26_2.TRIPWIRE
                && shape != BlockRenderShape26_2.PLANT
                && shape != BlockRenderShape26_2.CROP
                && shape != BlockRenderShape26_2.PANE
                && shape != BlockRenderShape26_2.SCAFFOLDING
                && shape != BlockRenderShape26_2.LADDER_NORTH
                && shape != BlockRenderShape26_2.LADDER_SOUTH
                && shape != BlockRenderShape26_2.LADDER_WEST
                && shape != BlockRenderShape26_2.LADDER_EAST;
    }

    private static Data load() {
        try (InputStream resource = OfficialBlockModels26_2.class
                .getResourceAsStream(RESOURCE)) {
            if (resource == null) return Data.EMPTY;
            try (DataInputStream input = new DataInputStream(
                    new BufferedInputStream(resource))) {
                if (input.readInt() != MAGIC || input.readInt() != VERSION) {
                    return Data.EMPTY;
                }
                int stateCount = input.readInt();
                int modelCount = input.readInt();
                if (stateCount < 0 || stateCount > 100_000
                        || modelCount < 0 || modelCount > 50_000) {
                    return Data.EMPTY;
                }
                int[] stateMeshes = new int[stateCount];
                for (int index = 0; index < stateCount; index++) {
                    stateMeshes[index] = input.readInt();
                }
                Model[] models = new Model[modelCount];
                for (int modelIndex = 0;
                     modelIndex < modelCount; modelIndex++) {
                    int vertexCount = input.readInt();
                    if (vertexCount < 0 || vertexCount > 100_000) {
                        return Data.EMPTY;
                    }
                    float[] vertices = new float[vertexCount * 3];
                    for (int coordinate = 0;
                         coordinate < vertices.length; coordinate++) {
                        vertices[coordinate] = input.readShort()
                                / COORDINATE_SCALE;
                    }
                    models[modelIndex] = new Model(vertices);
                }
                return new Data(stateMeshes, models);
            }
        } catch (IOException | RuntimeException ignored) {
            return Data.EMPTY;
        }
    }

    public static final class Model {
        private static final float EDGE_EPSILON = .0004F;
        private static final int COVERAGE_SAMPLES = 8;

        private final float[] vertices;
        private Boolean occludesUnitCube;

        private Model(float[] vertices) {
            this.vertices = vertices;
        }

        public float[] vertices() {
            return vertices;
        }

        public boolean isSimpleUnitCube() {
            if (vertices.length != 108) return false;
            float minX = Float.POSITIVE_INFINITY;
            float minY = Float.POSITIVE_INFINITY;
            float minZ = Float.POSITIVE_INFINITY;
            float maxX = Float.NEGATIVE_INFINITY;
            float maxY = Float.NEGATIVE_INFINITY;
            float maxZ = Float.NEGATIVE_INFINITY;
            for (int index = 0; index < vertices.length; index += 3) {
                minX = Math.min(minX, vertices[index]);
                minY = Math.min(minY, vertices[index + 1]);
                minZ = Math.min(minZ, vertices[index + 2]);
                maxX = Math.max(maxX, vertices[index]);
                maxY = Math.max(maxY, vertices[index + 1]);
                maxZ = Math.max(maxZ, vertices[index + 2]);
            }
            return Math.abs(minX) < .0003F
                    && Math.abs(minY) < .0003F
                    && Math.abs(minZ) < .0003F
                    && Math.abs(maxX - 1F) < .0003F
                    && Math.abs(maxY - 1F) < .0003F
                    && Math.abs(maxZ - 1F) < .0003F;
        }

        public boolean occludesUnitCube() {
            Boolean cached = occludesUnitCube;
            if (cached != null) return cached;
            if (isSimpleUnitCube()) {
                occludesUnitCube = true;
                return true;
            }
            boolean result = true;
            for (int axis = 0; axis < 3 && result; axis++) {
                result = coversBoundary(axis, 0F)
                        && coversBoundary(axis, 1F);
            }
            occludesUnitCube = result;
            return result;
        }

        private boolean coversBoundary(int axis, float boundary) {
            for (int row = 0; row < COVERAGE_SAMPLES; row++) {
                float v = (row + .5F) / COVERAGE_SAMPLES;
                for (int column = 0; column < COVERAGE_SAMPLES; column++) {
                    float u = (column + .5F) / COVERAGE_SAMPLES;
                    if (!coveredByBoundaryTriangle(axis, boundary, u, v)) {
                        return false;
                    }
                }
            }
            return true;
        }

        private boolean coveredByBoundaryTriangle(
                int axis, float boundary, float u, float v) {
            for (int index = 0; index + 8 < vertices.length; index += 9) {
                float aAxis = vertices[index + axis];
                float bAxis = vertices[index + 3 + axis];
                float cAxis = vertices[index + 6 + axis];
                if (Math.abs(aAxis - boundary) > EDGE_EPSILON
                        || Math.abs(bAxis - boundary) > EDGE_EPSILON
                        || Math.abs(cAxis - boundary) > EDGE_EPSILON) {
                    continue;
                }
                int first = axis == 0 ? 1 : 0;
                int second = axis == 2 ? 1 : 2;
                if (pointInTriangle(u, v,
                        vertices[index + first], vertices[index + second],
                        vertices[index + 3 + first],
                        vertices[index + 3 + second],
                        vertices[index + 6 + first],
                        vertices[index + 6 + second])) {
                    return true;
                }
            }
            return false;
        }

        private static boolean pointInTriangle(
                float px, float py,
                float ax, float ay, float bx, float by,
                float cx, float cy) {
            float first = edge(px, py, ax, ay, bx, by);
            float second = edge(px, py, bx, by, cx, cy);
            float third = edge(px, py, cx, cy, ax, ay);
            boolean negative = first < -EDGE_EPSILON
                    || second < -EDGE_EPSILON || third < -EDGE_EPSILON;
            boolean positive = first > EDGE_EPSILON
                    || second > EDGE_EPSILON || third > EDGE_EPSILON;
            return !(negative && positive);
        }

        private static float edge(
                float px, float py,
                float ax, float ay, float bx, float by) {
            return (px - ax) * (by - ay) - (py - ay) * (bx - ax);
        }
    }

    private record Data(int[] stateMeshes, Model[] models) {
        private static final Data EMPTY =
                new Data(new int[0], new Model[0]);
    }
}
