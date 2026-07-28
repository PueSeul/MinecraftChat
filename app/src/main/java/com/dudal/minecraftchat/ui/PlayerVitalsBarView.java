package com.dudal.minecraftchat.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

import com.dudal.minecraftchat.R;
import com.dudal.minecraftchat.protocol.PlayerVitalsSnapshot;

import java.util.Locale;

public final class PlayerVitalsBarView extends View
        implements MinecraftGuiTextureLoader.Target {
    private static final int ICONS_PER_BAR = 10;
    private static final String HEART_EMPTY = "hud/heart/container.png";
    private static final String HEART_FULL = "hud/heart/full.png";
    private static final String HEART_HALF = "hud/heart/half.png";
    private static final String FOOD_EMPTY = "hud/food_empty.png";
    private static final String FOOD_FULL = "hud/food_full.png";
    private static final String FOOD_HALF = "hud/food_half.png";

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint spritePaint = new Paint();
    private final Path iconPath = new Path();
    private final RectF clipBounds = new RectF();
    private final RectF spriteBounds = new RectF();
    private PlayerVitalsSnapshot vitals = PlayerVitalsSnapshot.defaults();
    private Bitmap heartEmpty;
    private Bitmap heartFull;
    private Bitmap heartHalf;
    private Bitmap foodEmpty;
    private Bitmap foodFull;
    private Bitmap foodHalf;

    public PlayerVitalsBarView(Context context) {
        super(context);
        spritePaint.setAntiAlias(false);
        spritePaint.setFilterBitmap(false);
        spritePaint.setDither(false);
        MinecraftGuiTextureLoader loader =
                MinecraftGuiTextureLoader.get(context);
        loader.load(HEART_EMPTY, this);
        loader.load(HEART_FULL, this);
        loader.load(HEART_HALF, this);
        loader.load(FOOD_EMPTY, this);
        loader.load(FOOD_FULL, this);
        loader.load(FOOD_HALF, this);
        setContentDescription(description());
    }

    public void setVitals(PlayerVitalsSnapshot vitals) {
        this.vitals = vitals == null
                ? PlayerVitalsSnapshot.defaults() : vitals;
        setContentDescription(description());
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int desiredHeight = UiKit.dp(getContext(), 26);
        setMeasuredDimension(
                resolveSize(MeasureSpec.getSize(widthMeasureSpec),
                        widthMeasureSpec),
                resolveSize(desiredHeight, heightMeasureSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float centerGap = UiKit.dp(getContext(), 18);
        float sidePadding = UiKit.dp(getContext(), 3);
        float groupWidth =
                (getWidth() - centerGap - sidePadding * 2F) / 2F;
        float iconSize = Math.min(
                UiKit.dp(getContext(), 18),
                groupWidth / ICONS_PER_BAR);
        float usedWidth = iconSize * ICONS_PER_BAR;
        float healthStart = sidePadding;
        float foodStart = getWidth() - sidePadding - usedWidth;
        float top = (getHeight() - iconSize) / 2F;

        float healthUnits = vitals.getMaxHealth() <= 0F ? 0F
                : vitals.getHealth() / vitals.getMaxHealth()
                        * ICONS_PER_BAR * 2F;
        float foodUnits = vitals.getFood();
        int empty = getContext().getColor(R.color.hud_empty);
        int health = getContext().getColor(R.color.hud_health);
        int hunger = getContext().getColor(R.color.hud_hunger);

        for (int index = 0; index < ICONS_PER_BAR; index++) {
            float x = healthStart + index * iconSize;
            float units = healthUnits - index * 2F;
            if (hasHeartSprites()) {
                drawSpriteIcon(canvas, x, top, iconSize, units,
                        heartEmpty, heartFull, heartHalf);
            } else {
                buildHeart(x, top, iconSize);
                drawFallbackIcon(canvas, units, empty, health);
            }
        }
        for (int index = 0; index < ICONS_PER_BAR; index++) {
            float x = foodStart
                    + (ICONS_PER_BAR - 1 - index) * iconSize;
            float units = foodUnits - index * 2F;
            if (hasFoodSprites()) {
                drawSpriteIcon(canvas, x, top, iconSize, units,
                        foodEmpty, foodFull, foodHalf);
            } else {
                buildFood(x, top, iconSize);
                drawFallbackIcon(canvas, units, empty, hunger);
            }
        }
    }

    private void drawSpriteIcon(Canvas canvas, float left, float top,
                                float size, float units,
                                Bitmap emptySprite, Bitmap fullSprite,
                                Bitmap halfSprite) {
        spriteBounds.set(left, top, left + size, top + size);
        canvas.drawBitmap(emptySprite, null, spriteBounds, spritePaint);
        if (units >= 2F) {
            canvas.drawBitmap(fullSprite, null, spriteBounds, spritePaint);
        } else if (units > 0F) {
            canvas.drawBitmap(halfSprite, null, spriteBounds, spritePaint);
        }
    }

    private void drawFallbackIcon(Canvas canvas, float units,
                                  int emptyColor, int fillColor) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(emptyColor);
        canvas.drawPath(iconPath, paint);

        float fill = Math.max(0F, Math.min(1F, units / 2F));
        if (fill <= 0F) return;
        canvas.save();
        canvas.clipRect(
                clipBounds.left,
                clipBounds.top,
                clipBounds.left + clipBounds.width() * fill,
                clipBounds.bottom);
        paint.setColor(fillColor);
        canvas.drawPath(iconPath, paint);
        canvas.restore();
    }

    private void buildHeart(float left, float top, float size) {
        float inset = size * 0.12F;
        float x = left + inset;
        float y = top + inset;
        float width = size - inset * 2F;
        float height = size - inset * 2F;
        iconPath.reset();
        iconPath.moveTo(x + width / 2F, y + height);
        iconPath.cubicTo(
                x + width * 0.12F, y + height * 0.72F,
                x, y + height * 0.43F,
                x + width * 0.08F, y + height * 0.25F);
        iconPath.cubicTo(
                x + width * 0.2F, y,
                x + width * 0.43F, y + height * 0.03F,
                x + width / 2F, y + height * 0.2F);
        iconPath.cubicTo(
                x + width * 0.57F, y + height * 0.03F,
                x + width * 0.8F, y,
                x + width * 0.92F, y + height * 0.25F);
        iconPath.cubicTo(
                x + width, y + height * 0.43F,
                x + width * 0.88F, y + height * 0.72F,
                x + width / 2F, y + height);
        iconPath.close();
        clipBounds.set(left, top, left + size, top + size);
    }

    private void buildFood(float left, float top, float size) {
        float centerX = left + size * 0.5F;
        float centerY = top + size * 0.5F;
        float radius = size * 0.23F;
        iconPath.reset();
        iconPath.addCircle(
                centerX - size * 0.08F,
                centerY - size * 0.05F,
                radius,
                Path.Direction.CW);
        RectF handle = new RectF(
                centerX + size * 0.02F,
                centerY + size * 0.08F,
                centerX + size * 0.35F,
                centerY + size * 0.24F);
        iconPath.addRoundRect(
                handle,
                size * 0.08F,
                size * 0.08F,
                Path.Direction.CW);
        iconPath.addCircle(
                centerX + size * 0.37F,
                centerY + size * 0.08F,
                size * 0.09F,
                Path.Direction.CW);
        iconPath.addCircle(
                centerX + size * 0.32F,
                centerY + size * 0.26F,
                size * 0.09F,
                Path.Direction.CW);
        clipBounds.set(left, top, left + size, top + size);
    }

    private boolean hasHeartSprites() {
        return isUsable(heartEmpty) && isUsable(heartFull)
                && isUsable(heartHalf);
    }

    private boolean hasFoodSprites() {
        return isUsable(foodEmpty) && isUsable(foodFull)
                && isUsable(foodHalf);
    }

    private static boolean isUsable(Bitmap bitmap) {
        return bitmap != null && !bitmap.isRecycled();
    }

    @Override
    public void onGuiTextureLoaded(String path, Bitmap bitmap) {
        if (HEART_EMPTY.equals(path)) {
            heartEmpty = bitmap;
        } else if (HEART_FULL.equals(path)) {
            heartFull = bitmap;
        } else if (HEART_HALF.equals(path)) {
            heartHalf = bitmap;
        } else if (FOOD_EMPTY.equals(path)) {
            foodEmpty = bitmap;
        } else if (FOOD_FULL.equals(path)) {
            foodFull = bitmap;
        } else if (FOOD_HALF.equals(path)) {
            foodHalf = bitmap;
        }
        invalidate();
    }

    private String description() {
        return "체력 " + format(vitals.getHealth()) + "/"
                + format(vitals.getMaxHealth())
                + ", 허기 " + vitals.getFood() + "/20";
    }

    private static String format(float value) {
        int integer = Math.round(value);
        return Math.abs(value - integer) < 0.01F
                ? Integer.toString(integer)
                : String.format(Locale.ROOT, "%.1f", value);
    }
}
