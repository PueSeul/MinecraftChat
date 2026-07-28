package com.dudal.minecraftchat.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

import com.dudal.minecraftchat.protocol.ContainerInventorySnapshot;
import com.dudal.minecraftchat.protocol.InventorySlotView;

/** Vanilla cartography-table map preview frame. */
public final class MinecraftCartographyPreviewView extends View
        implements MinecraftGuiTextureLoader.Target {
    private static final String MAP = "container/cartography_table/map.png";
    private static final String SCALED =
            "container/cartography_table/scaled_map.png";
    private static final String DUPLICATED =
            "container/cartography_table/duplicated_map.png";
    private static final String LOCKED =
            "container/cartography_table/locked.png";
    private final Paint paint = new Paint();
    private final RectF target = new RectF();
    private final java.util.Map<String, Bitmap> textures =
            new java.util.HashMap<>();
    private ContainerInventorySnapshot snapshot =
            ContainerInventorySnapshot.closed();

    public MinecraftCartographyPreviewView(Context context) {
        super(context);
        paint.setAntiAlias(false);
        paint.setFilterBitmap(false);
        MinecraftGuiTextureLoader loader =
                MinecraftGuiTextureLoader.get(context);
        for (String path : new String[]{MAP, SCALED, DUPLICATED, LOCKED}) {
            loader.load(path, this);
        }
        setClickable(false);
    }

    public void setSnapshot(ContainerInventorySnapshot snapshot) {
        this.snapshot = snapshot == null
                ? ContainerInventorySnapshot.closed() : snapshot;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        // Vanilla keeps the blank map sheet visible even before either input
        // slot contains an item. The input stacks only select the scaled,
        // duplicated, or locked overlay variant.
        String second = snapshot.getSlots().size() > 1
                ? path(snapshot.getSlots().get(1)) : "";
        String sprite = second.equals("paper") ? SCALED
                : second.equals("map") ? DUPLICATED : MAP;
        Bitmap bitmap = textures.get(sprite);
        if (bitmap == null) return;
        float scale = Math.min(getWidth() / 176F, getHeight() / 166F);
        float left = (getWidth() - 176F * scale) / 2F;
        float top = (getHeight() - 166F * scale) / 2F;
        float x = sprite.equals(DUPLICATED) ? 83F : 67F;
        float width = sprite.equals(DUPLICATED) ? 50F : 66F;
        target.set(left + x * scale, top + 13F * scale,
                left + (x + width) * scale, top + 79F * scale);
        canvas.drawBitmap(bitmap, null, target, paint);
        if (second.equals("glass_pane")) {
            Bitmap locked = textures.get(LOCKED);
            if (locked != null) {
                target.set(left + 118F * scale, top + 60F * scale,
                        left + 128F * scale, top + 74F * scale);
                canvas.drawBitmap(locked, null, target, paint);
            }
        }
    }

    private static String path(InventorySlotView item) {
        if (item == null || item.getIdentifier() == null) return "";
        String value = item.getIdentifier();
        int separator = value.indexOf(':');
        return separator < 0 ? value : value.substring(separator + 1);
    }

    @Override
    public void onGuiTextureLoaded(String path, Bitmap bitmap) {
        if (path != null && bitmap != null) textures.put(path, bitmap);
        invalidate();
    }
}
