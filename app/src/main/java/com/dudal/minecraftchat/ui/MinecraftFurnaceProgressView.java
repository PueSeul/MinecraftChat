package com.dudal.minecraftchat.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.View;

import com.dudal.minecraftchat.protocol.ContainerInventorySnapshot;

/** Draws server-authoritative vanilla furnace flame and cook progress. */
public final class MinecraftFurnaceProgressView extends View
        implements MinecraftGuiTextureLoader.Target {
    private static final String FLAME =
            "container/furnace/lit_progress.png";
    private static final String ARROW =
            "container/furnace/burn_progress.png";
    private final Paint paint = new Paint();
    private final Rect source = new Rect();
    private final RectF target = new RectF();
    private Bitmap flame;
    private Bitmap arrow;
    private ContainerInventorySnapshot snapshot =
            ContainerInventorySnapshot.closed();

    public MinecraftFurnaceProgressView(Context context) {
        super(context);
        paint.setAntiAlias(false);
        paint.setFilterBitmap(false);
        MinecraftGuiTextureLoader loader =
                MinecraftGuiTextureLoader.get(context);
        loader.load(FLAME, this);
        loader.load(ARROW, this);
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
        float scale = Math.min(getWidth() / 176F, getHeight() / 166F);
        float left = (getWidth() - 176F * scale) / 2F;
        float top = (getHeight() - 166F * scale) / 2F;
        int remaining = snapshot.getProperty(0);
        int totalFuel = snapshot.getProperty(1);
        int cook = snapshot.getProperty(2);
        int totalCook = snapshot.getProperty(3);
        if (flame != null && remaining > 0) {
            int height = totalFuel <= 0 ? 13
                    : Math.max(1, Math.min(13,
                    Math.round(13F * remaining / totalFuel)));
            source.set(0, 13 - height, flame.getWidth(), 13);
            target.set(left + 56F * scale,
                    top + (36F + 13F - height) * scale,
                    left + 70F * scale,
                    top + 49F * scale);
            canvas.drawBitmap(flame, source, target, paint);
        }
        if (arrow != null && cook > 0) {
            int width = totalCook <= 0 ? 24
                    : Math.max(1, Math.min(24,
                    Math.round(24F * cook / totalCook)));
            source.set(0, 0,
                    Math.round(arrow.getWidth()
                            * width / 24F), arrow.getHeight());
            target.set(left + 79F * scale, top + 34F * scale,
                    left + (79F + width) * scale,
                    top + 50F * scale);
            canvas.drawBitmap(arrow, source, target, paint);
        }
    }

    @Override
    public void onGuiTextureLoaded(String path, Bitmap bitmap) {
        if (FLAME.equals(path)) flame = bitmap;
        else if (ARROW.equals(path)) arrow = bitmap;
        invalidate();
    }
}
