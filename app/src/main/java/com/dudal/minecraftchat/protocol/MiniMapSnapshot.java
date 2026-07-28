package com.dudal.minecraftchat.protocol;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.HashSet;

public final class MiniMapSnapshot {
    public static final int RADIUS_CHUNKS = 2;
    private static final MiniMapSnapshot EMPTY = new MiniMapSnapshot(
            false, 0, 0, 0, 0, 0, false, false,
            Map.of(), 0, List.of(), List.of(), Map.of(), Map.of(), Map.of(),
            Map.of(), 0);

    private final boolean positionKnown;
    private final double selfX;
    private final double selfY;
    private final double selfZ;
    private final float yaw;
    private final float pitch;
    private final boolean onGround;
    private final boolean crawling;
    private final Map<Long, MiniMapChunk> loadedChunks;
    private final int terrainRevision;
    private final List<MiniMapPlayer> players;
    private final List<MiniMapEntity> entities;
    private final Map<Long, Boolean> chestOpenStates;
    private final Map<Long, List<String>> shelfItems;
    private final Map<Long, Boolean> shelfAlignItemsToBottom;
    private final Map<Long, List<String>> campfireItems;
    private final int blockAnimationRevision;

    MiniMapSnapshot(boolean positionKnown, double selfX, double selfY, double selfZ,
                    float yaw, float pitch, boolean onGround,
                    boolean crawling,
                    Map<Long, MiniMapChunk> loadedChunks, int terrainRevision,
                    List<MiniMapPlayer> players,
                    List<MiniMapEntity> entities,
                    Map<Long, Boolean> chestOpenStates,
                    Map<Long, List<String>> shelfItems,
                    Map<Long, Boolean> shelfAlignItemsToBottom,
                    Map<Long, List<String>> campfireItems,
                    int blockAnimationRevision) {
        this.positionKnown = positionKnown;
        this.selfX = selfX;
        this.selfY = selfY;
        this.selfZ = selfZ;
        this.yaw = yaw;
        this.pitch = pitch;
        this.onGround = onGround;
        this.crawling = crawling;
        this.loadedChunks = Collections.unmodifiableMap(new HashMap<>(loadedChunks));
        this.terrainRevision = terrainRevision;
        this.players = List.copyOf(players);
        this.entities = List.copyOf(entities);
        this.chestOpenStates =
                Collections.unmodifiableMap(new HashMap<>(chestOpenStates));
        HashMap<Long, List<String>> copiedShelfItems = new HashMap<>();
        for (Map.Entry<Long, List<String>> entry : shelfItems.entrySet()) {
            copiedShelfItems.put(entry.getKey(), List.copyOf(entry.getValue()));
        }
        this.shelfItems = Collections.unmodifiableMap(copiedShelfItems);
        this.shelfAlignItemsToBottom = Collections.unmodifiableMap(
                new HashMap<>(shelfAlignItemsToBottom));
        HashMap<Long, List<String>> copiedCampfireItems = new HashMap<>();
        for (Map.Entry<Long, List<String>> entry : campfireItems.entrySet()) {
            copiedCampfireItems.put(
                    entry.getKey(), List.copyOf(entry.getValue()));
        }
        this.campfireItems =
                Collections.unmodifiableMap(copiedCampfireItems);
        this.blockAnimationRevision = blockAnimationRevision;
    }

    public static MiniMapSnapshot empty() {
        return EMPTY;
    }

    public boolean isPositionKnown() { return positionKnown; }
    public double getSelfX() { return selfX; }
    public double getSelfY() { return selfY; }
    public double getSelfZ() { return selfZ; }
    public float getYaw() { return yaw; }
    public float getPitch() { return pitch; }
    public boolean isOnGround() { return onGround; }
    public boolean isCrawling() { return crawling; }
    public int getTerrainRevision() { return terrainRevision; }
    public List<MiniMapPlayer> getPlayers() { return players; }
    public List<MiniMapEntity> getEntities() { return entities; }
    public int getBlockAnimationRevision() { return blockAnimationRevision; }

    public boolean isChestOpen(int blockX, int blockY, int blockZ) {
        return chestOpenStates.getOrDefault(
                blockKey(blockX, blockY, blockZ), false);
    }

    /** Three display slots stored by a 26.2 shelf block entity. */
    public List<String> getShelfItems(
            int blockX, int blockY, int blockZ) {
        return shelfItems.getOrDefault(
                blockKey(blockX, blockY, blockZ), List.of());
    }

    public boolean shelfAlignsItemsToBottom(
            int blockX, int blockY, int blockZ) {
        return shelfAlignItemsToBottom.getOrDefault(
                blockKey(blockX, blockY, blockZ), false);
    }

    public List<String> getCampfireItems(
            int blockX, int blockY, int blockZ) {
        return campfireItems.getOrDefault(
                blockKey(blockX, blockY, blockZ), List.of());
    }

    public Map<Long, List<String>> getShelfItemDisplays() {
        return shelfItems;
    }

    public Map<Long, List<String>> getCampfireItemDisplays() {
        return campfireItems;
    }

    public Set<String> getDisplayedBlockEntityItemIdentifiers() {
        HashSet<String> identifiers = new HashSet<>();
        for (List<String> items : shelfItems.values()) {
            for (String item : items) {
                if (item != null && !item.isBlank()) identifiers.add(item);
            }
        }
        for (List<String> items : campfireItems.values()) {
            for (String item : items) {
                if (item != null && !item.isBlank()) identifiers.add(item);
            }
        }
        return Set.copyOf(identifiers);
    }

    public boolean isChunkLoaded(int x, int z) {
        return loadedChunks.containsKey(chunkKey(x, z));
    }

    public int getSurfaceColor(int chunkX, int chunkZ, int localX, int localZ) {
        MiniMapChunk chunk = loadedChunks.get(chunkKey(chunkX, chunkZ));
        return chunk == null ? 0 : chunk.colorAt(localX, localZ);
    }

    public int getBlockState(int blockX, int blockY, int blockZ) {
        int chunkX = Math.floorDiv(blockX, 16);
        int chunkZ = Math.floorDiv(blockZ, 16);
        MiniMapChunk chunk = loadedChunks.get(chunkKey(chunkX, chunkZ));
        return chunk == null ? 0 : chunk.blockStateAt(
                Math.floorMod(blockX, 16), blockY,
                Math.floorMod(blockZ, 16));
    }

    public int getBlockColor(int blockX, int blockY, int blockZ) {
        return BlockStateTerrainColors.colorFor(
                getBlockState(blockX, blockY, blockZ));
    }

    public String getBlockIdentifier(int blockX, int blockY, int blockZ) {
        return BlockStateTerrainColors.identifier(
                getBlockState(blockX, blockY, blockZ));
    }

    public int getBlockRenderShape(int blockX, int blockY, int blockZ) {
        return BlockRenderShape26_2.forState(
                getBlockState(blockX, blockY, blockZ));
    }

    static long chunkKey(int x, int z) {
        return ((long) x << 32) ^ (z & 0xffffffffL);
    }

    public static long blockKey(int x, int y, int z) {
        return ((long) x & 0x3ffffffL) << 38
                | ((long) z & 0x3ffffffL) << 12
                | (y & 0xfffL);
    }

    public static int blockX(long packed) {
        return (int) (packed >> 38);
    }

    public static int blockY(long packed) {
        return (int) (packed << 52 >> 52);
    }

    public static int blockZ(long packed) {
        return (int) (packed << 26 >> 38);
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof MiniMapSnapshot snapshot)) {
            return false;
        }
        return positionKnown == snapshot.positionKnown
                && Double.compare(selfX, snapshot.selfX) == 0
                && Double.compare(selfY, snapshot.selfY) == 0
                && Double.compare(selfZ, snapshot.selfZ) == 0
                && Float.compare(yaw, snapshot.yaw) == 0
                && Float.compare(pitch, snapshot.pitch) == 0
                && onGround == snapshot.onGround
                && crawling == snapshot.crawling
                && terrainRevision == snapshot.terrainRevision
                && loadedChunks.equals(snapshot.loadedChunks)
                && players.equals(snapshot.players)
                && entities.equals(snapshot.entities)
                && chestOpenStates.equals(snapshot.chestOpenStates)
                && shelfItems.equals(snapshot.shelfItems)
                && shelfAlignItemsToBottom.equals(
                        snapshot.shelfAlignItemsToBottom)
                && campfireItems.equals(snapshot.campfireItems)
                && blockAnimationRevision == snapshot.blockAnimationRevision;
    }

    @Override
    public int hashCode() {
        return Objects.hash(positionKnown, selfX, selfY, selfZ, yaw, pitch,
                onGround, crawling,
                loadedChunks, terrainRevision, players, entities,
                chestOpenStates, shelfItems, shelfAlignItemsToBottom,
                campfireItems,
                blockAnimationRevision);
    }
}
