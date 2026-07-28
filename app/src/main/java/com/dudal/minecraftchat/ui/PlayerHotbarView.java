package com.dudal.minecraftchat.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextPaint;
import android.util.LruCache;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import com.dudal.minecraftchat.R;
import com.dudal.minecraftchat.protocol.InventorySlotView;
import com.dudal.minecraftchat.protocol.PlayerInventorySnapshot;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class PlayerHotbarView extends View
        implements MinecraftItemIconLoader.Target,
        MinecraftGuiTextureLoader.Target {
    private static final int SLOT_COUNT = 9;
    private static final String HOTBAR = "hud/hotbar.png";
    private static final String HOTBAR_SELECTION =
            "hud/hotbar_selection.png";
    private static final String GLINT =
            MinecraftItemDecorationRenderer.GLINT_TEXTURE;
    private static final float HOTBAR_TEXTURE_WIDTH = 182F;
    private static final float HOTBAR_TEXTURE_HEIGHT = 22F;
    private static final long DROP_HOLD_MILLIS = 2_000L;
    private static final long DOUBLE_TAP_MILLIS = 450L;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint iconPaint = new Paint();
    private final TextPaint textPaint =
            new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF slotBounds = new RectF();
    private final RectF iconBounds = new RectF();
    private final RectF inventoryBounds = new RectF();
    private final MinecraftItemIconLoader iconLoader;
    private final MinecraftGuiTextureLoader guiTextureLoader;
    private final LruCache<String, Bitmap> icons =
            new LruCache<>(2 * 1024) {
                @Override
                protected int sizeOf(String key, Bitmap bitmap) {
                    return Math.max(1, bitmap.getByteCount() / 1024);
                }
            };
    private final Set<String> requestedIcons = new HashSet<>();
    private PlayerInventorySnapshot inventory =
            PlayerInventorySnapshot.empty();
    private OnSlotSelectedListener listener;
    private OnInventoryRequestedListener inventoryListener;
    private OnItemActionListener itemActionListener;
    private Bitmap hotbarTexture;
    private Bitmap selectionTexture;
    private Bitmap glintTexture;
    private final Handler touchHandler = new Handler(Looper.getMainLooper());
    private final int touchSlop;
    private float touchDownX;
    private float touchDownY;
    private int pressedSlot = -1;
    private int lastTappedSlot = -1;
    private long lastTappedAtMillis;
    private long holdStartedAtMillis;
    private boolean longPressTriggered;
    private boolean glintFrameScheduled;
    private final Runnable glintFrame = () -> {
        glintFrameScheduled = false;
        if (getWindowToken() != null) postInvalidateOnAnimation();
    };
    private final Runnable dropHeldItem = () -> {
        int slot = pressedSlot;
        if (slot < 0 || slot >= SLOT_COUNT
                || inventory.getHotbar().get(slot).isEmpty()) {
            return;
        }
        longPressTriggered = true;
        lastTappedSlot = -1;
        holdStartedAtMillis = 0L;
        invalidate();
        OnItemActionListener actionListener = itemActionListener;
        if (actionListener != null) {
            actionListener.onDropRequested(slot);
        }
        performHapticFeedback(
                android.view.HapticFeedbackConstants.LONG_PRESS);
    };

    public PlayerHotbarView(Context context) {
        super(context);
        iconLoader = MinecraftItemIconLoader.get(context);
        guiTextureLoader = MinecraftGuiTextureLoader.get(context);
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        iconPaint.setAntiAlias(false);
        iconPaint.setFilterBitmap(false);
        iconPaint.setDither(false);
        guiTextureLoader.load(HOTBAR, this);
        guiTextureLoader.load(HOTBAR_SELECTION, this);
        guiTextureLoader.load(GLINT, this);
        setClickable(true);
        setFocusable(true);
        setContentDescription("플레이어 단축바 1번부터 9번");
    }

    public void setInventory(PlayerInventorySnapshot inventory) {
        this.inventory = inventory == null
                ? PlayerInventorySnapshot.empty() : inventory;
        setContentDescription(hotbarDescription());
        requestVisibleIcons();
        invalidate();
    }

    public void setOnSlotSelectedListener(
            OnSlotSelectedListener listener) {
        this.listener = listener;
    }

    public void setOnInventoryRequestedListener(
            OnInventoryRequestedListener listener) {
        inventoryListener = listener;
    }

    public void setOnItemActionListener(OnItemActionListener listener) {
        itemActionListener = listener;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        if (MeasureSpec.getMode(widthMeasureSpec)
                == MeasureSpec.UNSPECIFIED) {
            width = UiKit.dp(getContext(), 360);
        }
        int desiredHeight = Math.max(
                UiKit.dp(getContext(), 36),
                Math.round(width * HOTBAR_TEXTURE_HEIGHT
                        / HOTBAR_TEXTURE_WIDTH));
        setMeasuredDimension(
                resolveSize(width, widthMeasureSpec),
                resolveSize(desiredHeight, heightMeasureSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (hasGuiTextures()) {
            drawVanillaHotbar(canvas);
        } else {
            drawFallbackHotbar(canvas);
        }
        paint.setStyle(Paint.Style.FILL);
    }

    private void drawVanillaHotbar(Canvas canvas) {
        List<InventorySlotView> hotbar = inventory.getHotbar();
        float scale = vanillaScale();
        float barWidth = HOTBAR_TEXTURE_WIDTH * scale;
        float barHeight = HOTBAR_TEXTURE_HEIGHT * scale;
        float inventoryGap = UiKit.dp(getContext(), 4);
        float startX = (getWidth()
                - barWidth - inventoryGap - barHeight) / 2F;
        float top = (getHeight() - barHeight) / 2F;

        slotBounds.set(
                startX,
                top,
                startX + barWidth,
                top + barHeight);
        canvas.drawBitmap(
                hotbarTexture, null, slotBounds, iconPaint);

        int selected = Math.max(
                0,
                Math.min(SLOT_COUNT - 1,
                        inventory.getSelectedHotbarSlot()));
        float selectionLeft =
                startX + (selected * 20F - 1F) * scale;
        float selectionTop = top - scale;
        slotBounds.set(
                selectionLeft,
                selectionTop,
                selectionLeft + 24F * scale,
                selectionTop + 23F * scale);
        canvas.drawBitmap(
                selectionTexture, null, slotBounds, iconPaint);

        for (int index = 0; index < SLOT_COUNT; index++) {
            InventorySlotView item = hotbar.get(index);
            float itemLeft =
                    startX + (3F + index * 20F) * scale;
            float itemTop = top + 3F * scale;
            slotBounds.set(
                    startX + (1F + index * 20F) * scale,
                    top + scale,
                    startX + (21F + index * 20F) * scale,
                    top + 21F * scale);
            drawDropHoldProgress(canvas, index, slotBounds);
            if (item.isEmpty()) continue;
            drawItem(
                    canvas,
                    item,
                    itemLeft,
                    itemTop,
                    16F * scale,
                    true);
            if (item.getAmount() > 1) {
                drawVanillaCount(
                        canvas,
                        Integer.toString(item.getAmount()),
                        itemLeft + 15.8F * scale,
                        itemTop + 15.8F * scale,
                        Math.max(9F, 5F * scale));
            }
        }
        inventoryBounds.set(
                startX + barWidth + inventoryGap,
                top,
                startX + barWidth + inventoryGap + barHeight,
                top + barHeight);
        drawInventoryButton(canvas, inventoryBounds);
    }

    private void drawFallbackHotbar(Canvas canvas) {
        List<InventorySlotView> hotbar = inventory.getHotbar();
        float gap = UiKit.dp(getContext(), 2);
        int totalSlots = SLOT_COUNT + 1;
        float availableSlotWidth =
                (getWidth() - gap * (totalSlots - 1)) / totalSlots;
        float slotSize =
                Math.min(availableSlotWidth, getHeight());
        float totalWidth =
                slotSize * totalSlots + gap * (totalSlots - 1);
        float startX = (getWidth() - totalWidth) / 2F;
        float top = (getHeight() - slotSize) / 2F;
        float radius = UiKit.dp(getContext(), 7);

        for (int index = 0; index < SLOT_COUNT; index++) {
            float left = startX + index * (slotSize + gap);
            slotBounds.set(
                    left, top, left + slotSize, top + slotSize);
            boolean selected =
                    index == inventory.getSelectedHotbarSlot();
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(getContext().getColor(
                    selected
                            ? R.color.surface_high
                            : R.color.surface));
            canvas.drawRoundRect(
                    slotBounds, radius, radius, paint);

            drawDropHoldProgress(canvas, index, slotBounds);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(
                    UiKit.dp(getContext(), selected ? 2 : 1));
            paint.setColor(getContext().getColor(
                    selected
                            ? R.color.primary
                            : R.color.divider));
            canvas.drawRoundRect(
                    slotBounds, radius, radius, paint);

            InventorySlotView item = hotbar.get(index);
            drawLeft(
                    canvas,
                    Integer.toString(index + 1),
                    left + UiKit.dp(getContext(), 4),
                    top + UiKit.dp(getContext(), 10),
                    8,
                    getContext().getColor(R.color.text_secondary));
            if (!item.isEmpty()) {
                drawItem(
                        canvas,
                        item,
                        left,
                        top,
                        slotSize,
                        false);
                if (item.getAmount() > 1) {
                    drawRight(
                            canvas,
                            Integer.toString(item.getAmount()),
                            left + slotSize
                                    - UiKit.dp(getContext(), 3),
                            top + slotSize
                                    - UiKit.dp(getContext(), 3),
                            4,
                            getContext().getColor(
                                    R.color.text_primary));
                }
            }
        }
        float inventoryLeft =
                startX + SLOT_COUNT * (slotSize + gap);
        inventoryBounds.set(
                inventoryLeft, top,
                inventoryLeft + slotSize, top + slotSize);
        drawInventoryButton(canvas, inventoryBounds);
    }

    private void drawInventoryButton(
            Canvas canvas, RectF buttonBounds) {
        if (!MinecraftHotbarSlotTexture.draw(
                canvas, hotbarTexture, buttonBounds, iconPaint)) {
            float radius = UiKit.dp(getContext(), 5);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(getContext().getColor(R.color.surface_high));
            canvas.drawRoundRect(buttonBounds, radius, radius, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(UiKit.dp(getContext(), 1));
            paint.setColor(getContext().getColor(R.color.divider));
            canvas.drawRoundRect(buttonBounds, radius, radius, paint);
        }
        configureText(15, getContext().getColor(R.color.text_primary));
        textPaint.setTextAlign(Paint.Align.CENTER);
        Paint.FontMetrics metrics = textPaint.getFontMetrics();
        float baseline = buttonBounds.centerY()
                - (metrics.ascent + metrics.descent) / 2F;
        canvas.drawText("…", buttonBounds.centerX(), baseline, textPaint);
    }

    private void drawItem(Canvas canvas, InventorySlotView item,
                          float left, float top, float slotSize,
                          boolean exactBounds) {
        String identifier =
                MinecraftItemIconLoader.normalizeIdentifier(
                        item.getIdentifier());
        String iconKey = identifier == null ? null
                : MinecraftItemIconLoader.iconKey(item);
        Bitmap icon =
                iconKey == null ? null : icons.get(iconKey);
        float iconSize = exactBounds
                ? slotSize
                : Math.min(
                        slotSize * 0.72F,
                        UiKit.dp(getContext(), 34));
        float iconLeft =
                left + (slotSize - iconSize) / 2F;
        float iconTop =
                top + (slotSize - iconSize) / 2F
                        + (exactBounds
                        ? 0F
                        : UiKit.dp(getContext(), 1));
        iconBounds.set(
                iconLeft,
                iconTop,
                iconLeft + iconSize,
                iconTop + iconSize);
        if (icon != null && !icon.isRecycled()) {
            canvas.drawBitmap(
                    icon, null, iconBounds, iconPaint);
            if (item.isEnchanted()) {
                MinecraftItemDecorationRenderer.drawGlint(
                        canvas, icon, glintTexture, iconBounds, iconPaint);
                scheduleGlintFrame();
            }
            slotBounds.set(left, top, left + slotSize, top + slotSize);
            MinecraftItemDecorationRenderer.drawDurability(
                    canvas, item, slotBounds, paint);
            return;
        }

        // Kept only while the original item sprite is loading.
        float pixel = Math.max(2F, iconSize / 5F);
        float centerX = iconBounds.centerX();
        float centerY = iconBounds.centerY();
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(
                getContext().getColor(R.color.text_secondary));
        canvas.drawRect(
                centerX - pixel,
                centerY - pixel * 2F,
                centerX + pixel,
                centerY + pixel * 2F,
                paint);
        canvas.drawRect(
                centerX - pixel * 2F,
                centerY - pixel,
                centerX + pixel * 2F,
                centerY + pixel,
                paint);
    }

    private void scheduleGlintFrame() {
        if (glintFrameScheduled) return;
        glintFrameScheduled = true;
        postDelayed(glintFrame, 160L);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!isEnabled()) return false;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN -> {
                touchDownX = event.getX();
                touchDownY = event.getY();
                longPressTriggered = false;
                holdStartedAtMillis = 0L;
                pressedSlot = inventoryBounds.contains(
                        touchDownX, touchDownY)
                        ? -1 : slotAt(touchDownX);
                if (pressedSlot >= 0
                        && !inventory.getHotbar()
                                .get(pressedSlot).isEmpty()) {
                    holdStartedAtMillis = SystemClock.uptimeMillis();
                    touchHandler.postDelayed(
                            dropHeldItem, DROP_HOLD_MILLIS);
                    postInvalidateOnAnimation();
                }
                return true;
            }
            case MotionEvent.ACTION_MOVE -> {
                if (Math.hypot(
                        event.getX() - touchDownX,
                        event.getY() - touchDownY) > touchSlop) {
                    cancelLongPressAction();
                }
                return true;
            }
            case MotionEvent.ACTION_UP -> {
                touchHandler.removeCallbacks(dropHeldItem);
                holdStartedAtMillis = 0L;
                invalidate();
                if (longPressTriggered) {
                    pressedSlot = -1;
                    performClick();
                    return true;
                }
                if (inventoryBounds.contains(
                        event.getX(), event.getY())) {
                    if (inventoryListener != null) {
                        inventoryListener.onInventoryRequested();
                    }
                    pressedSlot = -1;
                    performClick();
                    return true;
                }
                int slot = slotAt(event.getX());
                pressedSlot = -1;
                if (slot < 0 || slot >= SLOT_COUNT) return true;
                InventorySlotView item = inventory.getHotbar().get(slot);
                long now = SystemClock.uptimeMillis();
                boolean equipDoubleTap = slot == lastTappedSlot
                        && now - lastTappedAtMillis <= DOUBLE_TAP_MILLIS
                        && item.isPlayerWearable();
                if (equipDoubleTap) {
                    lastTappedSlot = -1;
                    lastTappedAtMillis = 0L;
                    OnItemActionListener actionListener = itemActionListener;
                    if (actionListener != null) {
                        actionListener.onEquipRequested(slot);
                    }
                } else {
                    if (listener != null) listener.onSlotSelected(slot);
                    lastTappedSlot = slot;
                    lastTappedAtMillis = now;
                }
                performClick();
                return true;
            }
            case MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_OUTSIDE -> {
                cancelLongPressAction();
                return true;
            }
            default -> {
                return true;
            }
        }
    }

    private void cancelLongPressAction() {
        touchHandler.removeCallbacks(dropHeldItem);
        pressedSlot = -1;
        holdStartedAtMillis = 0L;
        longPressTriggered = false;
        invalidate();
    }

    private void drawDropHoldProgress(
            Canvas canvas, int slot, RectF bounds) {
        if (slot != pressedSlot || holdStartedAtMillis <= 0L
                || longPressTriggered) return;
        float progress = Math.max(0F, Math.min(1F,
                (SystemClock.uptimeMillis() - holdStartedAtMillis)
                        / (float) DROP_HOLD_MILLIS));
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(getContext().getColor(R.color.primary));
        paint.setAlpha(82);
        float top = bounds.bottom - bounds.height() * progress;
        canvas.drawRect(bounds.left, top, bounds.right, bounds.bottom, paint);
        paint.setAlpha(255);
        if (progress < 1F) postInvalidateOnAnimation();
    }

    @Override
    protected void onDetachedFromWindow() {
        touchHandler.removeCallbacks(dropHeldItem);
        removeCallbacks(glintFrame);
        glintFrameScheduled = false;
        super.onDetachedFromWindow();
    }

    private int slotAt(float touchX) {
        int slot = hasGuiTextures()
                ? vanillaSlotAt(touchX)
                : fallbackSlotAt(touchX);
        return slot >= 0 && slot < SLOT_COUNT ? slot : -1;
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }

    @Override
    public void onItemIconLoaded(String identifier, Bitmap bitmap) {
        requestedIcons.remove(identifier);
        if (bitmap != null) icons.put(identifier, bitmap);
        invalidate();
    }

    @Override
    public void onGuiTextureLoaded(String path, Bitmap bitmap) {
        if (HOTBAR.equals(path)) {
            hotbarTexture = bitmap;
        } else if (HOTBAR_SELECTION.equals(path)) {
            selectionTexture = bitmap;
        } else if (GLINT.equals(path)) {
            glintTexture = bitmap;
        }
        requestLayout();
        invalidate();
    }

    private void requestVisibleIcons() {
        for (InventorySlotView item : inventory.getHotbar()) {
            if (item.isEmpty()) continue;
            String identifier =
                    MinecraftItemIconLoader.normalizeIdentifier(
                            item.getIdentifier());
            String iconKey = identifier == null ? null
                    : MinecraftItemIconLoader.iconKey(item);
            if (iconKey != null
                    && icons.get(iconKey) == null
                    && requestedIcons.add(iconKey)) {
                iconLoader.load(item, this);
            }
        }
    }

    private String hotbarDescription() {
        StringBuilder description =
                new StringBuilder("플레이어 단축바, 현재 ")
                        .append(
                                inventory.getSelectedHotbarSlot() + 1)
                        .append("번 선택");
        List<InventorySlotView> hotbar = inventory.getHotbar();
        for (int index = 0; index < hotbar.size(); index++) {
            InventorySlotView item = hotbar.get(index);
            if (!item.isEmpty()) {
                description
                        .append(", ")
                        .append(index + 1)
                        .append("번 ")
                        .append(item.getShortName());
            }
        }
        return description
                .append(", 오른쪽 점 세 개 버튼으로 인벤토리 열기")
                .toString();
    }

    private void drawLeft(Canvas canvas, String text, float x,
                          float baseline, float sizeSp, int color) {
        configureText(sizeSp, color);
        textPaint.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(text, x, baseline, textPaint);
    }

    private void drawRight(Canvas canvas, String text, float x,
                           float baseline, float sizeSp, int color) {
        configureText(sizeSp, color);
        textPaint.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText(text, x, baseline, textPaint);
    }

    private void drawVanillaCount(Canvas canvas, String text,
                                  float x, float baseline,
                                  float sizePixels) {
        textPaint.setTextSize(sizePixels);
        textPaint.setColor(
                getContext().getColor(R.color.text_primary));
        textPaint.setFakeBoldText(true);
        textPaint.setTextAlign(Paint.Align.RIGHT);
        textPaint.setShadowLayer(
                1F, 1F, 1F,
                0xff3f3f3f);
        canvas.drawText(text, x, baseline, textPaint);
        textPaint.clearShadowLayer();
    }

    private void configureText(float sizeSp, int color) {
        textPaint.setTextSize(
                sizeSp
                        * getResources()
                        .getDisplayMetrics()
                        .scaledDensity);
        textPaint.setColor(color);
        textPaint.setFakeBoldText(true);
    }

    private boolean hasGuiTextures() {
        return hotbarTexture != null
                && !hotbarTexture.isRecycled()
                && selectionTexture != null
                && !selectionTexture.isRecycled();
    }

    private float vanillaScale() {
        return Math.min(
                (getWidth() - UiKit.dp(getContext(), 4))
                        / (HOTBAR_TEXTURE_WIDTH
                        + HOTBAR_TEXTURE_HEIGHT),
                getHeight() / HOTBAR_TEXTURE_HEIGHT);
    }

    private int vanillaSlotAt(float touchX) {
        float scale = vanillaScale();
        float startX = (getWidth()
                - HOTBAR_TEXTURE_WIDTH * scale
                - UiKit.dp(getContext(), 4)
                - HOTBAR_TEXTURE_HEIGHT * scale) / 2F;
        return (int) Math.floor(
                (touchX - startX - scale) / (20F * scale));
    }

    private int fallbackSlotAt(float touchX) {
        float gap = UiKit.dp(getContext(), 2);
        int totalSlots = SLOT_COUNT + 1;
        float slotSize = Math.min(
                (getWidth() - gap * (totalSlots - 1))
                        / totalSlots,
                getHeight());
        float totalWidth =
                slotSize * totalSlots
                        + gap * (totalSlots - 1);
        float startX = (getWidth() - totalWidth) / 2F;
        return Math.round(
                (touchX - startX - slotSize / 2F)
                        / (slotSize + gap));
    }

    public interface OnSlotSelectedListener {
        void onSlotSelected(int slot);
    }

    public interface OnInventoryRequestedListener {
        void onInventoryRequested();
    }

    public interface OnItemActionListener {
        void onDropRequested(int slot);
        void onEquipRequested(int slot);
    }
}
