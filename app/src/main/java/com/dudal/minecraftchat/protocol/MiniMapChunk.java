package com.dudal.minecraftchat.protocol;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

import org.geysermc.mcprotocollib.protocol.codec.MinecraftTypes;
import org.geysermc.mcprotocollib.protocol.data.game.chunk.BitStorage;
import org.geysermc.mcprotocollib.protocol.data.game.chunk.ChunkSection;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

final class MiniMapChunk {
    private static final int WIDTH = 16;
    private static final int COLUMN_COUNT = WIDTH * WIDTH;
    private final int[] surfaceColors;
    private final ChunkSection[] sections;
    private final int minimumY;

    private MiniMapChunk(int[] surfaceColors, ChunkSection[] sections, int minimumY) {
        this.surfaceColors = surfaceColors;
        this.sections = sections;
        this.minimumY = minimumY;
    }

    static MiniMapChunk empty() {
        return new MiniMapChunk(new int[COLUMN_COUNT], new ChunkSection[0], 0);
    }

    static MiniMapChunk decode(byte[] chunkData) {
        return decode(chunkData, null);
    }

    static MiniMapChunk decode(byte[] chunkData, long[] surfaceHeightmap) {
        if (chunkData == null || chunkData.length == 0) return empty();
        ByteBuf buffer = Unpooled.wrappedBuffer(chunkData);
        try {
            List<ChunkSection> sections = new ArrayList<>();
            while (buffer.isReadable()) {
                int before = buffer.readerIndex();
                sections.add(MinecraftTypes.readChunkSection(buffer, 1, 1));
                if (buffer.readerIndex() <= before) return empty();
            }
            return fromSections(sections, surfaceHeightmap);
        } catch (Throwable ignored) {
            return empty();
        } finally {
            buffer.release();
        }
    }

    private static MiniMapChunk fromSections(
            List<ChunkSection> sections, long[] surfaceHeightmap) {
        int[] colors = new int[COLUMN_COUNT];
        int[] heights = new int[COLUMN_COUNT];
        Arrays.fill(heights, Integer.MIN_VALUE);
        int minimumY = sections.size() >= 24 ? -64 : 0;
        boolean[] found = new boolean[COLUMN_COUNT];
        if (!applySurfaceHeightmap(
                sections, minimumY, surfaceHeightmap, colors, heights, found)) {
            scanSurfaceColumns(sections, colors, heights, found);
        }
        applyHeightShading(colors, heights, found);
        return new MiniMapChunk(
                colors, sections.toArray(ChunkSection[]::new), minimumY);
    }

    private static boolean applySurfaceHeightmap(
            List<ChunkSection> sections, int minimumY, long[] surfaceHeightmap,
            int[] colors, int[] heights, boolean[] found) {
        if (surfaceHeightmap == null || surfaceHeightmap.length == 0
                || sections.isEmpty()) {
            return false;
        }
        try {
            int worldHeight = sections.size() * WIDTH;
            int bitsPerEntry = 32 - Integer.numberOfLeadingZeros(worldHeight);
            BitStorage storage =
                    new BitStorage(bitsPerEntry, COLUMN_COUNT, surfaceHeightmap);
            for (int column = 0; column < COLUMN_COUNT; column++) {
                int x = column % WIDTH;
                int z = column / WIDTH;
                int topY = minimumY + storage.get(column) - 1;
                findSurfaceFrom(sections, minimumY, x, z, topY,
                        colors, heights, found, column);
            }
            return true;
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    private static void scanSurfaceColumns(
            List<ChunkSection> sections, int[] colors,
            int[] heights, boolean[] found) {
        int minimumY = sections.size() >= 24 ? -64 : 0;
        int topY = minimumY + sections.size() * WIDTH - 1;
        for (int column = 0; column < COLUMN_COUNT; column++) {
            findSurfaceFrom(sections, minimumY, column % WIDTH, column / WIDTH,
                    topY, colors, heights, found, column);
        }
    }

    private static void findSurfaceFrom(
            List<ChunkSection> sections, int minimumY, int x, int z, int topY,
            int[] colors, int[] heights, boolean[] found, int column) {
        int maximumY = minimumY + sections.size() * WIDTH - 1;
        for (int worldY = Math.min(topY, maximumY); worldY >= minimumY; worldY--) {
            int relativeY = worldY - minimumY;
            ChunkSection section = sections.get(relativeY / WIDTH);
            if (section.isBlockCountEmpty()) {
                worldY = minimumY + relativeY / WIDTH * WIDTH;
                continue;
            }
            int mapColor = BlockStateTerrainColors.colorFor(
                    section.getBlock(x, Math.floorMod(relativeY, WIDTH), z));
            if (mapColor == 0) continue;
            colors[column] = mapColor;
            heights[column] = relativeY;
            found[column] = true;
            return;
        }
    }

    private static void applyHeightShading(int[] colors, int[] heights, boolean[] found) {
        for (int z = 0; z < WIDTH; z++) {
            for (int x = 0; x < WIDTH; x++) {
                int column = z * WIDTH + x;
                if (!found[column]) continue;
                int neighbor = z > 0 ? column - WIDTH : x > 0 ? column - 1 : column;
                if (!found[neighbor]) continue;
                int delta = Math.max(-2, Math.min(2, heights[column] - heights[neighbor]));
                colors[column] = shade(colors[column], 1f + delta * 0.055f);
            }
        }
    }

    private static int shade(int color, float factor) {
        int red = Math.min(255, Math.max(0, Math.round(((color >>> 16) & 0xff) * factor)));
        int green = Math.min(255, Math.max(0, Math.round(((color >>> 8) & 0xff) * factor)));
        int blue = Math.min(255, Math.max(0, Math.round((color & 0xff) * factor)));
        return color & 0xff000000 | red << 16 | green << 8 | blue;
    }

    int colorAt(int localX, int localZ) {
        if (localX < 0 || localX >= WIDTH || localZ < 0 || localZ >= WIDTH) return 0;
        return surfaceColors[localZ * WIDTH + localX];
    }

    int blockStateAt(int localX, int worldY, int localZ) {
        if (localX < 0 || localX >= WIDTH || localZ < 0 || localZ >= WIDTH) return 0;
        int relativeY = worldY - minimumY;
        if (relativeY < 0) return 0;
        int sectionIndex = relativeY / WIDTH;
        if (sectionIndex < 0 || sectionIndex >= sections.length) return 0;
        return sections[sectionIndex].getBlock(
                localX, Math.floorMod(relativeY, WIDTH), localZ);
    }

    void updateBlock(int localX, int worldY, int localZ, int stateId) {
        if (localX < 0 || localX >= WIDTH || localZ < 0 || localZ >= WIDTH) return;
        int relativeY = worldY - minimumY;
        if (relativeY < 0) return;
        int sectionIndex = relativeY / WIDTH;
        if (sectionIndex < 0 || sectionIndex >= sections.length) return;
        sections[sectionIndex].setBlock(
                localX, Math.floorMod(relativeY, WIDTH), localZ, stateId);
        rebuildColumn(localX, localZ);
    }

    private void rebuildColumn(int localX, int localZ) {
        int column = localZ * WIDTH + localX;
        surfaceColors[column] = 0;
        for (int sectionIndex = sections.length - 1;
             sectionIndex >= 0 && surfaceColors[column] == 0; sectionIndex--) {
            ChunkSection section = sections[sectionIndex];
            for (int y = WIDTH - 1; y >= 0; y--) {
                int color = BlockStateTerrainColors.colorFor(
                        section.getBlock(localX, y, localZ));
                if (color != 0) {
                    surfaceColors[column] = color;
                    break;
                }
            }
        }
    }

    double highestSupportAtOrBelow(int localX, int localZ, double maximumY) {
        if (localX < 0 || localX >= WIDTH || localZ < 0 || localZ >= WIDTH) {
            return Double.NaN;
        }
        int maximumUnits = (int) Math.floor(maximumY * WIDTH + 0.0001D);
        int maximumBlockY = minimumY + sections.length * WIDTH - 1;
        int startY = Math.min((int) Math.floor(maximumY), maximumBlockY);
        for (int worldY = startY; worldY >= minimumY; worldY--) {
            int relativeY = worldY - minimumY;
            ChunkSection section = sections[relativeY / WIDTH];
            if (section.isBlockCountEmpty()) {
                worldY = minimumY + relativeY / WIDTH * WIDTH;
                continue;
            }
            int stateId = section.getBlock(
                    localX, Math.floorMod(relativeY, WIDTH), localZ);
            int heightUnits = BlockCollisionHeights26_2.heightUnits(stateId);
            if (heightUnits <= 0
                    || BlockMovementProperties26_2.isOpenPassage(stateId)
                    || BlockMovementProperties26_2
                            .isVerticalThinCollision(stateId)
                    || BlockMovementProperties26_2.isClimbable(stateId)
                    && !BlockMovementProperties26_2.isScaffolding(stateId)) {
                continue;
            }
            int top = worldY * WIDTH + heightUnits;
            if (top <= maximumUnits) return top / (double) WIDTH;
        }
        return Double.NaN;
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof MiniMapChunk chunk
                && Arrays.equals(surfaceColors, chunk.surfaceColors)
                && Arrays.equals(sections, chunk.sections)
                && minimumY == chunk.minimumY;
    }

    @Override
    public int hashCode() {
        int result = 31 * Arrays.hashCode(surfaceColors) + Arrays.hashCode(sections);
        return 31 * result + minimumY;
    }
}
