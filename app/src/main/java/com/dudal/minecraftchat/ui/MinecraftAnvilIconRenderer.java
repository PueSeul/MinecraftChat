package com.dudal.minecraftchat.ui;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;

/** Renders the anvil item as a balanced isometric model. */
final class MinecraftAnvilIconRenderer {
    private MinecraftAnvilIconRenderer() {
    }

    static Bitmap render(Bitmap sideTexture, Bitmap topTexture, int size) {
        if (sideTexture == null || size <= 0) return null;
        Bitmap output = Bitmap.createBitmap(
                Math.max(16, size), Math.max(16, size),
                Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(output);
        Paint paint = new Paint();
        paint.setAntiAlias(false);
        paint.setFilterBitmap(false);
        Bitmap top = topTexture == null ? sideTexture : topTexture;

        // Back-to-front cuboids reproduce the vanilla anvil's broad foot,
        // narrow waist and long head without stretching it vertically.
        drawCuboid(canvas, sideTexture, sideTexture, paint,
                .14F, .86F, 0F, .16F, .18F, .82F);
        drawCuboid(canvas, sideTexture, sideTexture, paint,
                .27F, .73F, .14F, .28F, .27F, .73F);
        drawCuboid(canvas, sideTexture, sideTexture, paint,
                .36F, .64F, .26F, .55F, .34F, .66F);
        drawCuboid(canvas, sideTexture, top, paint,
                .07F, .93F, .53F, .75F, .20F, .80F);
        output.setDensity(Bitmap.DENSITY_NONE);
        return output;
    }

    private static void drawCuboid(
            Canvas canvas, Bitmap side, Bitmap top, Paint paint,
            float x0, float x1, float y0, float y1,
            float z0, float z1) {
        float[] topFace = face(canvas, new float[][]{
                project(canvas, x0, y1, z0),
                project(canvas, x1, y1, z0),
                project(canvas, x1, y1, z1),
                project(canvas, x0, y1, z1)});
        float[] leftFace = face(canvas, new float[][]{
                project(canvas, x0, y0, z1),
                project(canvas, x0, y1, z1),
                project(canvas, x1, y1, z1),
                project(canvas, x1, y0, z1)});
        float[] rightFace = face(canvas, new float[][]{
                project(canvas, x1, y0, z0),
                project(canvas, x1, y1, z0),
                project(canvas, x0, y1, z0),
                project(canvas, x0, y0, z0)});
        drawFace(canvas, top, paint, topFace, 0);
        drawFace(canvas, side, paint, leftFace, 48);
        drawFace(canvas, side, paint, rightFace, 25);
    }

    private static float[] project(
            Canvas canvas, float x, float y, float z) {
        float size = canvas.getWidth();
        return new float[]{
                size * (.5F + (x - z) * .39F),
                size * (.84F - y * .78F + (x + z - 1F) * .19F)};
    }

    private static float[] face(Canvas canvas, float[][] points) {
        return new float[]{
                points[0][0], points[0][1],
                points[1][0], points[1][1],
                points[2][0], points[2][1],
                points[3][0], points[3][1]};
    }

    private static void drawFace(
            Canvas canvas, Bitmap texture, Paint paint,
            float[] destination, int shadeAlpha) {
        float[] source = {
                0F, 0F, texture.getWidth(), 0F,
                texture.getWidth(), texture.getHeight(),
                0F, texture.getHeight()};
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
