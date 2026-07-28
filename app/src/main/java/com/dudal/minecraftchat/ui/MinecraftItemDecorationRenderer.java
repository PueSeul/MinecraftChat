package com.dudal.minecraftchat.ui;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.SystemClock;

import com.dudal.minecraftchat.protocol.InventorySlotView;

/** Vanilla item overlays shared by the hotbar and container screens. */
final class MinecraftItemDecorationRenderer {
    static final String GLINT_TEXTURE =
            "texture/misc/enchanted_glint_item.png";

    private MinecraftItemDecorationRenderer() {
    }

    static void drawGlint(
            Canvas canvas, Bitmap icon, Bitmap glint,
            RectF iconBounds, Paint bitmapPaint) {
        if (icon == null || icon.isRecycled()
                || glint == null || glint.isRecycled()) return;
        int layer = canvas.saveLayer(iconBounds, null);
        Paint glintPaint = new Paint();
        glintPaint.setAntiAlias(false);
        glintPaint.setFilterBitmap(false);
        glintPaint.setAlpha(118);
        int offset = Math.round((SystemClock.uptimeMillis() % 2_400L)
                / 2_400F * glint.getWidth());
        Rect source = new Rect(offset, 0,
                glint.getWidth(), glint.getHeight());
        canvas.drawBitmap(glint, source, iconBounds, glintPaint);
        if (offset > 0) {
            source.set(0, 0, offset, glint.getHeight());
            canvas.drawBitmap(glint, source, iconBounds, glintPaint);
        }
        Paint mask = new Paint(bitmapPaint);
        mask.setAlpha(255);
        mask.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
        canvas.drawBitmap(icon, null, iconBounds, mask);
        mask.setXfermode(null);
        canvas.restoreToCount(layer);
    }

    static void drawDurability(
            Canvas canvas, InventorySlotView item,
            RectF slotBounds, Paint paint) {
        if (item == null || !item.hasVisibleDurability()) return;
        float scale = slotBounds.width() / 18F;
        float width = Math.min(slotBounds.width() - 4F * scale,
                13F * scale);
        float height = Math.max(1F, 2F * scale);
        float left = slotBounds.centerX() - width / 2F;
        float bottom = slotBounds.bottom - Math.max(1F, 2F * scale);
        float top = bottom - height;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xff000000);
        canvas.drawRect(left - scale, top - scale,
                left + width + scale, bottom + scale, paint);
        float fraction = item.getRemainingDurabilityFraction();
        paint.setColor(Color.HSVToColor(
                new float[]{120F * fraction, 1F, 1F}));
        canvas.drawRect(left, top,
                left + Math.round(width * fraction), bottom, paint);
    }
}
