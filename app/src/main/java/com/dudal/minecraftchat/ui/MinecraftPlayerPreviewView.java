package com.dudal.minecraftchat.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.View;

import com.dudal.minecraftchat.protocol.InventorySlotView;
import com.dudal.minecraftchat.protocol.PlayerView;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Lightweight front-facing player model built from the complete 64x64 skin. */
public final class MinecraftPlayerPreviewView extends View
        implements SkinHeadLoader.FullSkinTarget,
        MinecraftGuiTextureLoader.Target {
    private final Paint paint = new Paint();
    private final Rect source = new Rect();
    private final RectF destination = new RectF();
    private final SkinHeadLoader skinLoader;
    private final MinecraftGuiTextureLoader textureLoader;
    private final Map<String, Bitmap> equipmentTextures = new HashMap<>();
    private String skinKey;
    private Bitmap skin;
    private List<InventorySlotView> equipment = List.of();
    private boolean slim;

    public MinecraftPlayerPreviewView(
            Context context, SkinHeadLoader skinLoader) {
        super(context);
        this.skinLoader = skinLoader;
        textureLoader = MinecraftGuiTextureLoader.get(context);
        paint.setAntiAlias(false);
        paint.setFilterBitmap(false);
        paint.setDither(false);
        setContentDescription("현재 플레이어 스킨과 착용 장비");
    }

    public void setPlayer(
            PlayerView player, List<InventorySlotView> equipment) {
        this.equipment = equipment == null
                ? List.of() : List.copyOf(equipment);
        slim = player != null && player.isSlim();
        if (player != null) skinLoader.loadFull(player, this);
        requestEquipmentTextures();
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        Bitmap texture = skin;
        if (texture == null || texture.isRecycled()) return;
        float unit = Math.min(getWidth() / 16F, getHeight() / 32F);
        float originX = (getWidth() - 16F * unit) / 2F;
        float originY = (getHeight() - 32F * unit) / 2F;

        drawPart(canvas, texture, 8, 8, 16, 16,
                originX + 4 * unit, originY,
                8 * unit, 8 * unit, false);
        drawPart(canvas, texture, 20, 20, 28, 32,
                originX + 4 * unit, originY + 8 * unit,
                8 * unit, 12 * unit, false);
        int armPixels = slim ? 3 : 4;
        float armInset = slim ? unit : 0F;
        drawPart(canvas, texture, 44, 20, 44 + armPixels, 32,
                originX + armInset, originY + 8 * unit,
                armPixels * unit, 12 * unit, false);
        drawPart(canvas, texture, 36, 52, 36 + armPixels, 64,
                originX + 12 * unit, originY + 8 * unit,
                armPixels * unit, 12 * unit, false);
        drawPart(canvas, texture, 4, 20, 8, 32,
                originX + 4 * unit, originY + 20 * unit,
                4 * unit, 12 * unit, false);
        drawPart(canvas, texture, 20, 52, 24, 64,
                originX + 8 * unit, originY + 20 * unit,
                4 * unit, 12 * unit, false);

        // Vanilla skin second layer.
        drawPart(canvas, texture, 40, 8, 48, 16,
                originX + 4 * unit, originY,
                8 * unit, 8 * unit, false);
        drawPart(canvas, texture, 20, 36, 28, 48,
                originX + 4 * unit, originY + 8 * unit,
                8 * unit, 12 * unit, false);
        drawPart(canvas, texture, 44, 36, 44 + armPixels, 48,
                originX + armInset, originY + 8 * unit,
                armPixels * unit, 12 * unit, false);
        drawPart(canvas, texture, 52, 52, 52 + armPixels, 64,
                originX + 12 * unit, originY + 8 * unit,
                armPixels * unit, 12 * unit, false);
        drawPart(canvas, texture, 4, 36, 8, 48,
                originX + 4 * unit, originY + 20 * unit,
                4 * unit, 12 * unit, false);
        drawPart(canvas, texture, 4, 52, 8, 64,
                originX + 8 * unit, originY + 20 * unit,
                4 * unit, 12 * unit, false);
        drawEquipment(canvas, originX, originY, unit);
    }

    private void drawEquipment(
            Canvas canvas, float originX, float originY, float unit) {
        for (InventorySlotView item : equipment) {
            if (item == null || item.isEmpty()) continue;
            String path = equipmentTexturePath(item.getIdentifier());
            Bitmap texture = equipmentTextures.get(path);
            if (texture == null || texture.isRecycled()) continue;
            int equipmentSlot = item.playerEquipmentSlot();
            if (equipmentSlot == 5) {
                drawPart(canvas, texture, 8, 8, 16, 16,
                        originX + 4 * unit, originY,
                        8 * unit, 8 * unit, false);
            } else if (equipmentSlot == 6) {
                drawPart(canvas, texture, 20, 20, 28, 32,
                        originX + 4 * unit, originY + 8 * unit,
                        8 * unit, 12 * unit, false);
                drawPart(canvas, texture, 44, 20, 48, 32,
                        originX, originY + 8 * unit,
                        4 * unit, 12 * unit, false);
                drawPart(canvas, texture, 44, 20, 48, 32,
                        originX + 12 * unit, originY + 8 * unit,
                        4 * unit, 12 * unit, true);
            } else if (equipmentSlot == 7) {
                drawPart(canvas, texture, 20, 20, 28, 32,
                        originX + 4 * unit, originY + 8 * unit,
                        8 * unit, 12 * unit, false);
                drawPart(canvas, texture, 4, 20, 8, 32,
                        originX + 4 * unit, originY + 20 * unit,
                        4 * unit, 12 * unit, false);
                drawPart(canvas, texture, 4, 20, 8, 32,
                        originX + 8 * unit, originY + 20 * unit,
                        4 * unit, 12 * unit, true);
            } else if (equipmentSlot == 8) {
                drawPart(canvas, texture, 4, 20, 8, 32,
                        originX + 4 * unit, originY + 20 * unit,
                        4 * unit, 12 * unit, false);
                drawPart(canvas, texture, 4, 20, 8, 32,
                        originX + 8 * unit, originY + 20 * unit,
                        4 * unit, 12 * unit, true);
            }
        }
    }

    private void drawPart(
            Canvas canvas, Bitmap texture,
            int sx, int sy, int ex, int ey,
            float x, float y, float width, float height,
            boolean mirror) {
        if (texture.getWidth() < ex || texture.getHeight() < ey) return;
        source.set(sx, sy, ex, ey);
        destination.set(x, y, x + width, y + height);
        if (mirror) {
            canvas.save();
            canvas.scale(-1F, 1F, destination.centerX(), 0F);
            canvas.drawBitmap(texture, source, destination, paint);
            canvas.restore();
        } else {
            canvas.drawBitmap(texture, source, destination, paint);
        }
    }

    private void requestEquipmentTextures() {
        for (InventorySlotView item : equipment) {
            if (item == null || item.isEmpty()) continue;
            String path = equipmentTexturePath(item.getIdentifier());
            if (path != null && !equipmentTextures.containsKey(path)) {
                textureLoader.load(path, this);
            }
        }
    }

    private static String equipmentTexturePath(String identifier) {
        if (identifier == null) return null;
        String path = identifier.substring(identifier.indexOf(':') + 1);
        boolean leggings = path.endsWith("_leggings");
        String material;
        if (path.startsWith("golden_")) material = "gold";
        else if (path.startsWith("turtle_")) material = "turtle_scute";
        else if (path.startsWith("chainmail_")) material = "chainmail";
        else if (path.startsWith("leather_")) material = "leather";
        else if (path.startsWith("copper_")) material = "copper";
        else if (path.startsWith("diamond_")) material = "diamond";
        else if (path.startsWith("netherite_")) material = "netherite";
        else if (path.startsWith("iron_")) material = "iron";
        else return null;
        return "texture/entity/equipment/"
                + (leggings ? "humanoid_leggings/" : "humanoid/")
                + material + ".png";
    }

    @Override
    public void onFullSkinLoading(String key) {
        skinKey = key;
        skin = null;
        invalidate();
    }

    @Override
    public void onFullSkinLoaded(String key, Bitmap skin) {
        if (skinKey == null ? key == null : skinKey.equals(key)) {
            this.skin = skin;
            invalidate();
        }
    }

    @Override
    public void onGuiTextureLoaded(String path, Bitmap bitmap) {
        if (path != null && bitmap != null) {
            equipmentTextures.put(path, bitmap);
            invalidate();
        }
    }
}
