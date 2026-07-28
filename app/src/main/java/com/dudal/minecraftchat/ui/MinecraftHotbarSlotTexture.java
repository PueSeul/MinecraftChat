package com.dudal.minecraftchat.ui;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;

/** Draws one standalone slot using the original two outer ends of hotbar.png. */
final class MinecraftHotbarSlotTexture {
    private MinecraftHotbarSlotTexture() {
    }

    static boolean draw(
            Canvas canvas, Bitmap hotbar, RectF destination, Paint paint) {
        if (hotbar == null || hotbar.isRecycled()
                || hotbar.getWidth() < 22 || hotbar.getHeight() < 2) {
            return false;
        }
        int sourceHalf = Math.min(11, hotbar.getWidth() / 2);
        float destinationMiddle = destination.centerX();
        Rect leftSource = new Rect(
                0, 0, sourceHalf, hotbar.getHeight());
        Rect rightSource = new Rect(
                hotbar.getWidth() - sourceHalf, 0,
                hotbar.getWidth(), hotbar.getHeight());
        RectF leftDestination = new RectF(
                destination.left, destination.top,
                destinationMiddle, destination.bottom);
        RectF rightDestination = new RectF(
                destinationMiddle, destination.top,
                destination.right, destination.bottom);
        canvas.drawBitmap(hotbar, leftSource, leftDestination, paint);
        canvas.drawBitmap(hotbar, rightSource, rightDestination, paint);
        return true;
    }
}
