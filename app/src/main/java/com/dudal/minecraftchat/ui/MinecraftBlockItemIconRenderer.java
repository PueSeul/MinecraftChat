package com.dudal.minecraftchat.ui;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;

/** Produces the familiar inventory isometric view for block items. */
final class MinecraftBlockItemIconRenderer {
    private MinecraftBlockItemIconRenderer() {}

    static Bitmap render(
            Bitmap top, Bitmap left, Bitmap right, int size) {
        Bitmap safeTop = top != null ? top : left != null ? left : right;
        Bitmap safeLeft = left != null ? left : safeTop;
        Bitmap safeRight = right != null ? right : safeLeft;
        if (safeTop == null || safeLeft == null || safeRight == null) {
            return null;
        }
        int outputSize = Math.max(16, size);
        Bitmap output = Bitmap.createBitmap(
                outputSize, outputSize, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(output);
        Paint texturePaint = new Paint();
        texturePaint.setAntiAlias(false);
        texturePaint.setFilterBitmap(false);

        // True isometric cube: the three visible edge directions have the
        // same projected length. This deliberately produces a slightly
        // taller silhouette than a square bounding box, avoiding the
        // vertically-squashed look of the previous icon.
        float edge = outputSize * 0.13F;
        float center = outputSize * 0.5F;
        float topY = outputSize * 0.055F;
        float shoulderY = outputSize * 0.275F;
        float middleY = outputSize * 0.5F;
        float outerBottomY = outputSize * 0.725F;
        float bottomY = outputSize * 0.945F;
        drawFace(canvas, safeTop, texturePaint, new float[] {
                center, topY,
                outputSize - edge, shoulderY,
                center, middleY,
                edge, shoulderY
        }, 0);
        drawFace(canvas, safeLeft, texturePaint, new float[] {
                edge, shoulderY,
                center, middleY,
                center, bottomY,
                edge, outerBottomY
        }, 46);
        drawFace(canvas, safeRight, texturePaint, new float[] {
                center, middleY,
                outputSize - edge, shoulderY,
                outputSize - edge, outerBottomY,
                center, bottomY
        }, 24);
        output.setDensity(Bitmap.DENSITY_NONE);
        return output;
    }

    static Bitmap renderButton(Bitmap texture, int size) {
        if (texture == null) return null;
        int outputSize = Math.max(16, size);
        Bitmap output = Bitmap.createBitmap(
                outputSize, outputSize, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(output);
        Paint texturePaint = new Paint();
        texturePaint.setAntiAlias(false);
        texturePaint.setFilterBitmap(false);

        float center = outputSize * 0.5F;
        float left = outputSize * 0.16F;
        float right = outputSize * 0.84F;
        float top = outputSize * 0.24F;
        float shoulder = outputSize * 0.38F;
        float middle = outputSize * 0.52F;
        float outerBottom = outputSize * 0.67F;
        float bottom = outputSize * 0.82F;
        drawFace(canvas, texture, texturePaint, new float[] {
                center, top,
                right, shoulder,
                center, middle,
                left, shoulder
        }, 0);
        drawFace(canvas, texture, texturePaint, new float[] {
                left, shoulder,
                center, middle,
                center, bottom,
                left, outerBottom
        }, 54);
        drawFace(canvas, texture, texturePaint, new float[] {
                center, middle,
                right, shoulder,
                right, outerBottom,
                center, bottom
        }, 30);
        output.setDensity(Bitmap.DENSITY_NONE);
        return output;
    }

    static Bitmap renderChest(
            Bitmap texture, int size, boolean ender, boolean trapped) {
        Bitmap output = render(texture, texture, texture, size);
        if (output == null) return null;
        Canvas canvas = new Canvas(output);
        Paint detail = new Paint(Paint.ANTI_ALIAS_FLAG);
        detail.setStyle(Paint.Style.STROKE);
        detail.setStrokeWidth(Math.max(1F, output.getWidth() * 0.045F));
        detail.setColor(ender ? 0xff4a3260 : 0xff563a24);
        Path seam = new Path();
        seam.moveTo(output.getWidth() * 0.12F, output.getHeight() * 0.48F);
        seam.lineTo(output.getWidth() * 0.50F, output.getHeight() * 0.66F);
        seam.lineTo(output.getWidth() * 0.88F, output.getHeight() * 0.48F);
        canvas.drawPath(seam, detail);
        detail.setStyle(Paint.Style.FILL);
        detail.setColor(ender ? 0xff8f69b5
                : trapped ? 0xffb35a52 : 0xffd2ad55);
        canvas.drawRect(
                output.getWidth() * 0.455F,
                output.getHeight() * 0.50F,
                output.getWidth() * 0.545F,
                output.getHeight() * 0.68F,
                detail);
        return output;
    }

    private static void drawFace(
            Canvas canvas, Bitmap texture, Paint paint,
            float[] destination, int shadeAlpha) {
        float[] source = {
                0F, 0F,
                texture.getWidth(), 0F,
                texture.getWidth(), texture.getHeight(),
                0F, texture.getHeight()
        };
        Matrix transform = new Matrix();
        transform.setPolyToPoly(source, 0, destination, 0, 4);
        Path clip = new Path();
        clip.moveTo(destination[0], destination[1]);
        clip.lineTo(destination[2], destination[3]);
        clip.lineTo(destination[4], destination[5]);
        clip.lineTo(destination[6], destination[7]);
        clip.close();
        int checkpoint = canvas.save();
        canvas.clipPath(clip);
        canvas.drawBitmap(texture, transform, paint);
        if (shadeAlpha > 0) {
            Paint shade = new Paint();
            shade.setColor(Color.argb(shadeAlpha, 0, 0, 0));
            canvas.drawPath(clip, shade);
        }
        canvas.restoreToCount(checkpoint);
    }
}
