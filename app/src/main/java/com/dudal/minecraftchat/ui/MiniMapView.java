package com.dudal.minecraftchat.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.View;

import com.dudal.minecraftchat.R;
import com.dudal.minecraftchat.protocol.MiniMapPlayer;
import com.dudal.minecraftchat.protocol.MiniMapSnapshot;

import java.util.Locale;

public final class MiniMapView extends View {
    private static final int CHUNK_WIDTH_BLOCKS = 16;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint terrainPaint = new Paint();
    private final Rect terrainSource = new Rect();
    private final RectF terrainDestination = new RectF();
    private final RectF chunkBounds = new RectF();
    private final Path selfArrow = new Path();
    private MiniMapSnapshot snapshot = MiniMapSnapshot.empty();
    private Bitmap terrainBitmap;
    private int terrainRevision = Integer.MIN_VALUE;
    private int terrainCenterChunkX = Integer.MIN_VALUE;
    private int terrainCenterChunkZ = Integer.MIN_VALUE;

    public MiniMapView(Context context) {
        super(context);
        setBackground(UiKit.rounded(context, context.getColor(R.color.surface_high), 16));
        setClipToOutline(true);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(UiKit.dp(context, 1));
        text.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        terrainPaint.setFilterBitmap(false);
    }

    public void setSnapshot(MiniMapSnapshot snapshot) {
        this.snapshot = snapshot == null ? MiniMapSnapshot.empty() : snapshot;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int width = getWidth();
        int height = getHeight();
        float padding = UiKit.dp(getContext(), 18);
        float footer = UiKit.dp(getContext(), 32);
        float mapSize = Math.min(width - padding * 2f, height - padding * 2f - footer);
        float left = (width - mapSize) / 2f;
        float top = padding;

        if (!snapshot.isPositionKnown()) {
            drawWaiting(canvas, width, height);
            return;
        }

        int radius = MiniMapSnapshot.RADIUS_CHUNKS;
        int cells = radius * 2 + 1;
        float cell = mapSize / cells;
        int centerChunkX = floorChunk(snapshot.getSelfX());
        int centerChunkZ = floorChunk(snapshot.getSelfZ());
        ensureTerrainBitmap(centerChunkX, centerChunkZ);
        if (terrainBitmap != null) {
            terrainSource.set(0, 0, terrainBitmap.getWidth(), terrainBitmap.getHeight());
            terrainDestination.set(left, top, left + mapSize, top + mapSize);
            canvas.drawBitmap(terrainBitmap, terrainSource, terrainDestination, terrainPaint);
        }

        for (int dz = -radius; dz <= radius; dz++) {
            for (int dx = -radius; dx <= radius; dx++) {
                int chunkX = centerChunkX + dx;
                int chunkZ = centerChunkZ + dz;
                float cellLeft = left + (dx + radius) * cell;
                float cellTop = top + (dz + radius) * cell;
                chunkBounds.set(cellLeft, cellTop, cellLeft + cell, cellTop + cell);
                boolean loaded = snapshot.isChunkLoaded(chunkX, chunkZ);
                line.setColor(getContext().getColor(R.color.divider));
                line.setStrokeWidth(Math.max(1f,
                        getResources().getDisplayMetrics().density * 0.5f));
                line.setAlpha(loaded ? 52 : 34);
                canvas.drawRect(chunkBounds, line);
            }
        }
        line.setAlpha(255);

        float minBlockX = (centerChunkX - radius) * CHUNK_WIDTH_BLOCKS;
        float minBlockZ = (centerChunkZ - radius) * CHUNK_WIDTH_BLOCKS;
        float shownBlocks = cells * CHUNK_WIDTH_BLOCKS;

        for (MiniMapPlayer player : snapshot.getPlayers()) {
            float mapX = left + (float) ((player.getX() - minBlockX) / shownBlocks) * mapSize;
            float mapY = top + (float) ((player.getZ() - minBlockZ) / shownBlocks) * mapSize;
            if (mapX < left || mapX > left + mapSize || mapY < top || mapY > top + mapSize) {
                continue;
            }
            fill.setColor(getContext().getColor(R.color.chat_presence));
            canvas.drawCircle(mapX, mapY, UiKit.dp(getContext(), 5), fill);
            text.setColor(Color.BLACK);
            text.setTextSize(UiKit.dp(getContext(), 10));
            text.setTextAlign(Paint.Align.CENTER);
            canvas.drawText(player.getName(), mapX,
                    mapY - UiKit.dp(getContext(), 8), text);
        }

        float selfMapX = left
                + (float) ((snapshot.getSelfX() - minBlockX) / shownBlocks) * mapSize;
        float selfMapY = top
                + (float) ((snapshot.getSelfZ() - minBlockZ) / shownBlocks) * mapSize;
        drawSelfMarker(canvas, selfMapX, selfMapY, snapshot.getYaw());

        text.setColor(getContext().getColor(R.color.text_secondary));
        text.setTextSize(UiKit.dp(getContext(), 11));
        text.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(String.format(Locale.US, "X %.1f  Y %.1f  Z %.1f",
                        snapshot.getSelfX(), snapshot.getSelfY(), snapshot.getSelfZ()),
                left, top + mapSize + UiKit.dp(getContext(), 23), text);
        text.setTextAlign(Paint.Align.CENTER);
        canvas.drawText("N", left + mapSize / 2f, top - UiKit.dp(getContext(), 5), text);
    }

    private void ensureTerrainBitmap(int centerChunkX, int centerChunkZ) {
        if (terrainBitmap != null
                && terrainRevision == snapshot.getTerrainRevision()
                && terrainCenterChunkX == centerChunkX
                && terrainCenterChunkZ == centerChunkZ) {
            return;
        }
        int radius = MiniMapSnapshot.RADIUS_CHUNKS;
        int chunks = radius * 2 + 1;
        int blocks = chunks * CHUNK_WIDTH_BLOCKS;
        int[] colors = new int[blocks * blocks];
        int unloaded = getContext().getColor(R.color.background);
        int loadedFallback = getContext().getColor(R.color.surface);
        for (int mapZ = 0; mapZ < blocks; mapZ++) {
            int chunkZ = centerChunkZ - radius + mapZ / CHUNK_WIDTH_BLOCKS;
            int localZ = mapZ % CHUNK_WIDTH_BLOCKS;
            for (int mapX = 0; mapX < blocks; mapX++) {
                int chunkX = centerChunkX - radius + mapX / CHUNK_WIDTH_BLOCKS;
                int localX = mapX % CHUNK_WIDTH_BLOCKS;
                int color = snapshot.getSurfaceColor(chunkX, chunkZ, localX, localZ);
                if (color == 0) {
                    color = snapshot.isChunkLoaded(chunkX, chunkZ) ? loadedFallback : unloaded;
                }
                colors[mapZ * blocks + mapX] = color;
            }
        }
        Bitmap replacement = Bitmap.createBitmap(blocks, blocks, Bitmap.Config.ARGB_8888);
        replacement.setPixels(colors, 0, blocks, 0, 0, blocks, blocks);
        Bitmap previous = terrainBitmap;
        terrainBitmap = replacement;
        terrainRevision = snapshot.getTerrainRevision();
        terrainCenterChunkX = centerChunkX;
        terrainCenterChunkZ = centerChunkZ;
        if (previous != null) previous.recycle();
    }

    private void drawWaiting(Canvas canvas, int width, int height) {
        text.setColor(getContext().getColor(R.color.text_secondary));
        text.setTextSize(UiKit.dp(getContext(), 14));
        text.setTextAlign(Paint.Align.CENTER);
        canvas.drawText("서버 위치 정보를 기다리는 중입니다.",
                width / 2f, height / 2f, text);
    }

    private void drawSelfMarker(Canvas canvas, float x, float y, float yaw) {
        float marker = UiKit.dp(getContext(), 8);
        selfArrow.reset();
        selfArrow.moveTo(0, -marker);
        selfArrow.lineTo(marker * 0.7f, marker);
        selfArrow.lineTo(0, marker * 0.55f);
        selfArrow.lineTo(-marker * 0.7f, marker);
        selfArrow.close();
        int saveCount = canvas.save();
        canvas.translate(x, y);
        // Minecraft yaw 0 faces south (+Z), while the arrow path starts north.
        canvas.rotate(yaw + 180f);
        fill.setColor(getContext().getColor(R.color.primary));
        canvas.drawPath(selfArrow, fill);
        line.setColor(Color.BLACK);
        line.setStrokeWidth(UiKit.dp(getContext(), 1));
        canvas.drawPath(selfArrow, line);
        canvas.restoreToCount(saveCount);
    }

    private static int floorChunk(double coordinate) {
        return (int) Math.floor(coordinate / CHUNK_WIDTH_BLOCKS);
    }

    @Override
    protected void onDetachedFromWindow() {
        if (terrainBitmap != null) {
            terrainBitmap.recycle();
            terrainBitmap = null;
        }
        super.onDetachedFromWindow();
    }
}
