package com.dudal.minecraftchat.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** Small view for a single original Minecraft GUI sprite. */
public final class MinecraftGuiSpriteView extends View
        implements MinecraftGuiTextureLoader.Target {
    private final Paint paint = new Paint();
    private final String path;
    private Bitmap bitmap;

    public MinecraftGuiSpriteView(Context context, String path) {
        super(context);
        this.path = path;
        paint.setAntiAlias(false);
        paint.setFilterBitmap(false);
        setClickable(false);
        MinecraftGuiTextureLoader.get(context).load(path, this);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (bitmap != null && !bitmap.isRecycled()) {
            canvas.drawBitmap(bitmap, null,
                    new android.graphics.Rect(0, 0,
                            getWidth(), getHeight()), paint);
        }
    }

    @Override
    public void onGuiTextureLoaded(String path, Bitmap bitmap) {
        if (this.path.equals(path)) {
            this.bitmap = bitmap;
            invalidate();
        }
    }
}
