package com.dudal.minecraftchat.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextPaint;
import android.util.LruCache;
import android.view.View;
import android.view.MotionEvent;
import android.view.ViewConfiguration;

import com.dudal.minecraftchat.R;
import com.dudal.minecraftchat.protocol.BannerPatternView;
import com.dudal.minecraftchat.protocol.InventorySlotView;
import com.dudal.minecraftchat.protocol.LoomPatternChoice;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Compact read-only Minecraft inventory grid shared by containers and player inventory. */
public final class MinecraftInventoryGridView extends View
        implements MinecraftItemIconLoader.Target,
        MinecraftGuiTextureLoader.Target {
    private static final String HOTBAR = "hud/hotbar.png";
    private static final String GLINT =
            MinecraftItemDecorationRenderer.GLINT_TEXTURE;
    private static final String CREATIVE_BACKGROUND_ROOT =
            "container_background/creative_inventory/";
    private static final String CREATIVE_SPRITE_ROOT =
            "container/creative_inventory/";
    private static final String LOOM_SPRITE_ROOT = "container/loom/";
    private static final String LOOM_BANNER_BASE =
            "texture/entity/banner/banner_base.png";
    private static final String[] CREATIVE_TAB_ICONS = {
            "minecraft:bricks", "minecraft:cyan_wool",
            "minecraft:grass_block", "minecraft:oak_sign",
            "minecraft:redstone", "minecraft:bookshelf",
            "minecraft:compass", "minecraft:diamond_pickaxe",
            "minecraft:netherite_sword", "minecraft:golden_apple",
            "minecraft:iron_ingot", "minecraft:creeper_spawn_egg",
            "minecraft:command_block", "minecraft:chest"
    };
    private static final long QUANTITY_HOLD_MILLIS = 450L;
    private static final long DOUBLE_TAP_MILLIS = 450L;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint iconPaint = new Paint();
    private final TextPaint countPaint =
            new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF bounds = new RectF();
    private final RectF iconBounds = new RectF();
    private final Rect sourceBounds = new Rect();
    private final RectF screenBounds = new RectF();
    private final MinecraftItemIconLoader iconLoader;
    private final MinecraftGuiTextureLoader guiTextureLoader;
    private final LruCache<String, Bitmap> icons =
            new LruCache<>(6 * 1024) {
                @Override
                protected int sizeOf(String key, Bitmap bitmap) {
                    return Math.max(1, bitmap.getByteCount() / 1024);
                }
            };
    private final Map<String, Bitmap> guiTextures = new HashMap<>();
    private final Map<Integer, Integer> itemIndexesBySlot = new HashMap<>();
    private final Set<String> requestedIcons = new HashSet<>();
    private List<InventorySlotView> slots = List.of();
    private List<String> placeholderPaths = List.of();
    private int columns = 9;
    private Bitmap hotbarTexture;
    private Bitmap glintTexture;
    private Bitmap screenTexture;
    private MinecraftContainerLayout26_2.Layout screenLayout;
    private String screenTitle = "";
    private int selectedSlot = -1;
    private float touchDownX;
    private float touchDownY;
    private final int touchSlop;
    private OnSlotClickListener slotClickListener;
    private OnSlotDoubleClickListener slotDoubleClickListener;
    private OnSlotQuantitySelectedListener quantitySelectedListener;
    private OnSlotHoldRepeatListener holdRepeatListener;
    private int holdRepeatSlot = -1;
    private final Handler touchHandler = new Handler(Looper.getMainLooper());
    private int pressedIndex = -1;
    private int lastTappedSlot = -1;
    private long lastTappedAtMillis;
    private int quantitySelected;
    private int quantityTotal;
    private boolean quantityMode;
    private int selectedQuantitySlot = -1;
    private int selectedQuantity;
    private int selectedQuantityTotal;
    private boolean repeatTriggered;
    private float creativeScrollFraction;
    private boolean creativeCanScroll;
    private boolean creativeScrollDragging;
    private OnCreativeScrollListener creativeScrollListener;
    private int creativeSelectedTab = 6;
    private OnCreativeTabListener creativeTabListener;
    private List<LoomPatternChoice> loomPatterns = List.of();
    private String loomBannerIdentifier = "";
    private String loomDyeIdentifier = "";
    private int loomSelectedPattern = -1;
    private int loomStartRow;
    private boolean loomScrollDragging;
    private OnLoomPatternListener loomPatternListener;
    private long holdRepeatDelayMillis = 1_000L;
    private long holdRepeatIntervalMillis = 500L;
    private boolean glintFrameScheduled;
    private final Runnable glintFrame = () -> {
        glintFrameScheduled = false;
        if (getWindowToken() != null) postInvalidateOnAnimation();
    };
    private final Runnable beginHoldAction = new Runnable() {
        @Override
        public void run() {
            InventorySlotView item = itemAtPressedIndex();
            if (item == null || item.isEmpty()) return;
            if (holdRepeatListener != null
                    && (holdRepeatSlot < 0
                    || item.getSlot() == holdRepeatSlot)) {
                repeatTriggered = true;
                holdRepeatListener.onSlotHoldRepeat(item);
                touchHandler.postDelayed(this, holdRepeatIntervalMillis);
                performHapticFeedback(
                        android.view.HapticFeedbackConstants.LONG_PRESS);
                return;
            }
            if (item.getAmount() <= 1) return;
            quantityMode = true;
            quantityTotal = item.getAmount();
            quantitySelected = quantityTotal;
            if (getParent() != null) {
                getParent().requestDisallowInterceptTouchEvent(true);
            }
            performHapticFeedback(
                    android.view.HapticFeedbackConstants.LONG_PRESS);
            invalidate();
        }
    };

    public MinecraftInventoryGridView(Context context) {
        super(context);
        iconLoader = MinecraftItemIconLoader.get(context);
        guiTextureLoader = MinecraftGuiTextureLoader.get(context);
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        setClickable(true);
        iconPaint.setAntiAlias(false);
        iconPaint.setFilterBitmap(false);
        iconPaint.setDither(false);
        countPaint.setColor(context.getColor(R.color.text_primary));
        countPaint.setFakeBoldText(true);
        countPaint.setTextAlign(Paint.Align.RIGHT);
        countPaint.setShadowLayer(
                1F,
                1F,
                1F,
                0xff303330);
        guiTextureLoader.load(HOTBAR, this);
        guiTextureLoader.load(GLINT, this);
    }

    /** Switches this grid to the original 26.2 container background. */
    public void setScreenLayout(
            MinecraftContainerLayout26_2.Layout layout, String title) {
        screenLayout = layout;
        screenTitle = title == null ? "" : title;
        screenTexture = null;
        if (layout != null) {
            Bitmap cached = guiTextures.get(layout.texturePath());
            if (cached != null) {
                screenTexture = cached;
            } else {
                guiTextureLoader.load(layout.texturePath(), this);
            }
            if (isCreativeScreen()) requestCreativeChrome();
        }
        requestLayout();
        invalidate();
    }

    public void setItems(List<InventorySlotView> slots, int columns) {
        List<InventorySlotView> nextSlots =
                slots == null ? List.of() : List.copyOf(slots);
        int nextColumns = Math.max(1, columns);
        if (this.columns == nextColumns && this.slots.equals(nextSlots)) {
            return;
        }
        boolean layoutChanged = this.columns != nextColumns
                || this.slots.size() != nextSlots.size();
        this.slots = nextSlots;
        this.columns = nextColumns;
        itemIndexesBySlot.clear();
        for (int index = 0; index < nextSlots.size(); index++) {
            InventorySlotView item = nextSlots.get(index);
            if (item != null) itemIndexesBySlot.put(item.getSlot(), index);
        }
        requestIcons();
        if (isLoomScreen()) requestLoomResultTextures();
        setContentDescription(description());
        if (layoutChanged) requestLayout();
        postInvalidateOnAnimation();
    }

    public void setSlotPlaceholders(List<String> paths) {
        placeholderPaths = paths == null ? List.of() : List.copyOf(paths);
        for (String path : placeholderPaths) {
            if (path != null && !path.isBlank()
                    && !guiTextures.containsKey(path)) {
                guiTextureLoader.load(path, this);
            }
        }
        invalidate();
    }

    public void setSelectedSlot(int slot) {
        selectedSlot = slot;
        if (selectedQuantitySlot != slot) {
            selectedQuantitySlot = -1;
            selectedQuantity = 0;
            selectedQuantityTotal = 0;
        }
        invalidate();
    }

    public void setSelectedQuantity(int slot, int amount, int total) {
        selectedQuantitySlot = slot;
        selectedQuantity = Math.max(0, Math.min(amount, total));
        selectedQuantityTotal = Math.max(0, total);
        invalidate();
    }

    public void setOnSlotClickListener(OnSlotClickListener listener) {
        slotClickListener = listener;
    }

    public void setOnSlotDoubleClickListener(
            OnSlotDoubleClickListener listener) {
        slotDoubleClickListener = listener;
    }

    public void setOnSlotQuantitySelectedListener(
            OnSlotQuantitySelectedListener listener) {
        quantitySelectedListener = listener;
    }

    public void setOnSlotHoldRepeatListener(
            long delayMillis, long intervalMillis,
            OnSlotHoldRepeatListener listener) {
        setOnSlotHoldRepeatListener(
                delayMillis, intervalMillis, -1, listener);
    }

    public void setOnSlotHoldRepeatListener(
            long delayMillis, long intervalMillis, int slot,
            OnSlotHoldRepeatListener listener) {
        holdRepeatDelayMillis = Math.max(1L, delayMillis);
        holdRepeatIntervalMillis = Math.max(1L, intervalMillis);
        holdRepeatSlot = slot;
        holdRepeatListener = listener;
    }

    public void setCreativeScroll(
            float fraction, boolean canScroll,
            OnCreativeScrollListener listener) {
        creativeScrollFraction = Math.max(0F, Math.min(1F, fraction));
        creativeCanScroll = canScroll;
        creativeScrollListener = listener;
        invalidate();
    }

    public void setCreativeTab(
            int selectedTab, OnCreativeTabListener listener) {
        creativeSelectedTab = Math.max(0, Math.min(13, selectedTab));
        creativeTabListener = listener;
        if (isCreativeScreen()) requestCreativeChrome();
        invalidate();
    }

    public void setLoomPatterns(
            List<LoomPatternChoice> patterns,
            String bannerIdentifier,
            String dyeIdentifier,
            int selectedPattern,
            OnLoomPatternListener listener) {
        loomPatterns = patterns == null ? List.of() : List.copyOf(patterns);
        loomBannerIdentifier = bannerIdentifier == null
                ? "" : bannerIdentifier;
        loomDyeIdentifier = dyeIdentifier == null ? "" : dyeIdentifier;
        loomSelectedPattern = selectedPattern;
        loomPatternListener = listener;
        int maximumStartRow = maximumLoomStartRow();
        loomStartRow = Math.max(0, Math.min(loomStartRow, maximumStartRow));
        guiTextureLoader.load(LOOM_SPRITE_ROOT + "pattern.png", this);
        guiTextureLoader.load(
                LOOM_SPRITE_ROOT + "pattern_selected.png", this);
        guiTextureLoader.load(LOOM_SPRITE_ROOT + "scroller.png", this);
        guiTextureLoader.load(
                LOOM_SPRITE_ROOT + "scroller_disabled.png", this);
        guiTextureLoader.load(LOOM_BANNER_BASE, this);
        for (LoomPatternChoice choice : loomPatterns) {
            String path = loomTexturePath(choice.patternIdentifier());
            if (!path.isBlank()) guiTextureLoader.load(path, this);
        }
        requestLoomResultTextures();
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int availableWidth = MeasureSpec.getSize(widthMeasureSpec);
        if (MeasureSpec.getMode(widthMeasureSpec)
                == MeasureSpec.UNSPECIFIED) {
            availableWidth = UiKit.dp(getContext(), 360);
        }
        MinecraftContainerLayout26_2.Layout layout = screenLayout;
        if (layout != null) {
            int maximumWidth = UiKit.dp(getContext(), 390);
            int desiredWidth = Math.max(1,
                    Math.min(availableWidth, maximumWidth));
            // A ScrollView measures its child with an unspecified height.  Cap
            // the vanilla screen ourselves so a landscape rotation does not
            // leave the top of the GUI outside the dialog window.
            int displayHeight = getResources().getDisplayMetrics().heightPixels;
            int maximumScreenHeight = Math.max(1,
                    Math.round(displayHeight * 0.62F));
            desiredWidth = Math.min(desiredWidth, Math.max(1,
                    Math.round(maximumScreenHeight
                            * layout.width() / (float) layout.height())));
            int desiredHeight = Math.max(1, Math.round(
                    desiredWidth * layout.height()
                            / (float) layout.width()));
            setMeasuredDimension(
                    resolveSize(desiredWidth, widthMeasureSpec),
                    resolveSize(desiredHeight, heightMeasureSpec));
            return;
        }
        int horizontalPadding = UiKit.dp(getContext(), 8);
        int gap = 0;
        int maximumSlot = UiKit.dp(getContext(), 42);
        int slot = Math.max(
                UiKit.dp(getContext(), 25),
                Math.min(maximumSlot,
                        (availableWidth - horizontalPadding * 2
                                - gap * (columns - 1)) / columns));
        int rows = Math.max(1,
                (slots.size() + columns - 1) / columns);
        int desiredHeight = horizontalPadding * 2
                + rows * slot + Math.max(0, rows - 1) * gap;
        setMeasuredDimension(
                resolveSize(availableWidth, widthMeasureSpec),
                resolveSize(desiredHeight, heightMeasureSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (screenLayout != null) {
            drawMinecraftScreen(canvas);
            return;
        }
        int gap = 0;
        float padding = UiKit.dp(getContext(), 8);
        float slotSize = Math.min(
                UiKit.dp(getContext(), 42),
                (getWidth() - padding * 2F
                        - gap * (columns - 1)) / columns);
        float totalWidth = slotSize * columns
                + gap * (columns - 1);
        float startX = (getWidth() - totalWidth) / 2F;
        float radius = UiKit.dp(getContext(), 4);
        int rows = Math.max(1,
                (slots.size() + columns - 1) / columns);
        for (int row = 0; row < rows; row++) {
            for (int column = 0; column < columns; column++) {
                int index = row * columns + column;
                float left = startX + column * (slotSize + gap);
                float top = padding + row * (slotSize + gap);
                bounds.set(left, top, left + slotSize, top + slotSize);
                if (!MinecraftHotbarSlotTexture.draw(
                        canvas, hotbarTexture, bounds, iconPaint)) {
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(getContext().getColor(R.color.surface_high));
                    canvas.drawRoundRect(bounds, radius, radius, paint);
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(UiKit.dp(getContext(), 1));
                    paint.setColor(getContext().getColor(R.color.divider));
                    canvas.drawRoundRect(bounds, radius, radius, paint);
                }
                if (index < slots.size()) {
                    InventorySlotView item = slots.get(index);
                    if (item == null || item.isEmpty()) {
                        drawPlaceholder(canvas, index, bounds);
                    }
                    drawItem(canvas, item, bounds);
                    if (item != null && item.getSlot() == selectedSlot) {
                        paint.setStyle(Paint.Style.STROKE);
                        paint.setStrokeWidth(UiKit.dp(getContext(), 2));
                        paint.setColor(getContext().getColor(R.color.primary));
                        canvas.drawRect(bounds, paint);
                    }
                    if (quantityMode && index == pressedIndex) {
                        drawQuantityGauge(canvas, bounds,
                                quantitySelected, quantityTotal, true);
                    } else if (item != null
                            && item.getSlot() == selectedQuantitySlot
                            && selectedQuantityTotal > 0) {
                        drawQuantityGauge(canvas, bounds,
                                selectedQuantity, selectedQuantityTotal,
                                false);
                    }
                }
            }
        }
        paint.setStyle(Paint.Style.FILL);
    }

    private void drawMinecraftScreen(Canvas canvas) {
        MinecraftContainerLayout26_2.Layout layout = screenLayout;
        if (layout == null) return;
        float scale = Math.min(
                getWidth() / (float) layout.width(),
                getHeight() / (float) layout.height());
        float width = layout.width() * scale;
        float height = layout.height() * scale;
        float left = (getWidth() - width) / 2F;
        float top = (getHeight() - height) / 2F;
        screenBounds.set(left, top, left + width, top + height);

        if (screenTexture != null && !screenTexture.isRecycled()) {
            if (isCreativeScreen()) {
                sourceBounds.set(0, 0, 195, 136);
                bounds.set(left, top + 32F * scale,
                        left + width, top + 168F * scale);
                canvas.drawBitmap(screenTexture, sourceBounds,
                        bounds, iconPaint);
            } else
            if (layout.isComposedGenericScreen()) {
                int upperHeight = layout.genericRows() * 18 + 17;
                sourceBounds.set(0, 0, 176, upperHeight);
                bounds.set(left, top, left + width,
                        top + upperHeight * scale);
                canvas.drawBitmap(screenTexture, sourceBounds,
                        bounds, iconPaint);
                sourceBounds.set(0, 126, 176, 222);
                bounds.set(left, top + upperHeight * scale,
                        left + width, top + height);
                canvas.drawBitmap(screenTexture, sourceBounds,
                        bounds, iconPaint);
            } else {
                sourceBounds.set(0, 0,
                        layout.width(), layout.height());
                canvas.drawBitmap(screenTexture, sourceBounds,
                        screenBounds, iconPaint);
            }
        } else {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xffc6c6c6);
            canvas.drawRect(screenBounds, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1F, scale));
            paint.setColor(0xff555555);
            for (MinecraftContainerLayout26_2.SlotPosition position
                    : layout.slots()) {
                slotBounds(position, left, top, scale, bounds);
                canvas.drawRect(bounds, paint);
            }
        }

        if (isCreativeScreen()) {
            drawCreativeChrome(canvas, left, top, scale);
        }
        if (isLoomScreen()) {
            drawLoomPatterns(canvas, left, top, scale);
            drawLoomResultPreview(canvas, left, top, scale);
        }

        drawScreenLabel(canvas, screenTitle,
                layout.titleX(), layout.titleBaseline(),
                left, top, scale);
        if (false && layout.inventoryLabelBaseline() > 0) {
            drawScreenLabel(canvas, "인벤토리",
                    layout.inventoryLabelX(),
                    layout.inventoryLabelBaseline(),
                    left, top, scale);
        }

        for (MinecraftContainerLayout26_2.SlotPosition position
                : layout.slots()) {
            Integer index = itemIndexesBySlot.get(position.slot());
            if (index == null || index < 0 || index >= slots.size()) continue;
            InventorySlotView item = slots.get(index);
            slotBounds(position, left, top, scale, bounds);
            if (item == null || item.isEmpty()) {
                drawPlaceholder(canvas, index, bounds);
            }
            drawItem(canvas, item, bounds);
            if (item != null && item.getSlot() == selectedSlot) {
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(0x66ffffff);
                canvas.drawRect(bounds, paint);
            }
            if (quantityMode && index == pressedIndex) {
                drawQuantityGauge(canvas, bounds,
                        quantitySelected, quantityTotal, true);
            } else if (item != null
                    && item.getSlot() == selectedQuantitySlot
                    && selectedQuantityTotal > 0) {
                drawQuantityGauge(canvas, bounds,
                        selectedQuantity, selectedQuantityTotal, false);
            }
        }
        paint.setStyle(Paint.Style.FILL);
    }

    private void drawScreenLabel(
            Canvas canvas, String value, int x, int baseline,
            float left, float top, float scale) {
        if (value == null || value.isBlank()) return;
        countPaint.setTextAlign(Paint.Align.LEFT);
        countPaint.setFakeBoldText(false);
        countPaint.setShadowLayer(0F, 0F, 0F, 0);
        countPaint.setColor(0xff404040);
        countPaint.setTextSize(Math.max(7F, 7F * scale));
        canvas.drawText(value, left + x * scale,
                top + baseline * scale, countPaint);
        countPaint.setTextAlign(Paint.Align.RIGHT);
        countPaint.setFakeBoldText(true);
        countPaint.setColor(getContext().getColor(R.color.text_primary));
        countPaint.setShadowLayer(1F, 1F, 1F, 0xff303330);
    }

    private static void slotBounds(
            MinecraftContainerLayout26_2.SlotPosition position,
            float left, float top, float scale, RectF result) {
        result.set(
                left + position.x() * scale,
                top + position.y() * scale,
                left + (position.x() + 18) * scale,
                top + (position.y() + 18) * scale);
    }

    private void drawPlaceholder(Canvas canvas, int index, RectF slotBounds) {
        if (index < 0 || index >= placeholderPaths.size()) return;
        Bitmap placeholder = guiTextures.get(placeholderPaths.get(index));
        if (placeholder == null || placeholder.isRecycled()) return;
        float inset = slotBounds.width() * 0.20F;
        iconBounds.set(slotBounds.left + inset, slotBounds.top + inset,
                slotBounds.right - inset, slotBounds.bottom - inset);
        int oldAlpha = iconPaint.getAlpha();
        iconPaint.setAlpha(92);
        canvas.drawBitmap(placeholder, null, iconBounds, iconPaint);
        iconPaint.setAlpha(oldAlpha);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!isEnabled()) return false;
        if (isLoomScreen()) {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                int pattern = loomPatternAt(event.getX(), event.getY());
                if (pattern >= 0) {
                    touchHandler.removeCallbacks(beginHoldAction);
                    loomSelectedPattern = pattern;
                    invalidate();
                    performClick();
                    if (loomPatternListener != null) {
                        loomPatternListener.onLoomPatternSelected(pattern);
                    }
                    return true;
                }
                if (insideLoomScroller(event.getX(), event.getY())) {
                    loomScrollDragging = true;
                    touchHandler.removeCallbacks(beginHoldAction);
                    updateLoomScroll(event.getY());
                    return true;
                }
            }
            if (loomScrollDragging) {
                if (event.getActionMasked() == MotionEvent.ACTION_MOVE) {
                    updateLoomScroll(event.getY());
                    return true;
                }
                if (event.getActionMasked() == MotionEvent.ACTION_UP
                        || event.getActionMasked() == MotionEvent.ACTION_CANCEL
                        || event.getActionMasked()
                        == MotionEvent.ACTION_OUTSIDE) {
                    updateLoomScroll(event.getY());
                    loomScrollDragging = false;
                    performClick();
                    return true;
                }
            }
        }
        if (isCreativeScreen()) {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                int tab = creativeTabAt(event.getX(), event.getY());
                if (tab >= 0) {
                    touchHandler.removeCallbacks(beginHoldAction);
                    performClick();
                    if (creativeTabListener != null) {
                        creativeTabListener.onCreativeTabSelected(tab);
                    }
                    return true;
                }
            }
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN
                    && insideCreativeScroller(event.getX(), event.getY())) {
                creativeScrollDragging = true;
                touchHandler.removeCallbacks(beginHoldAction);
                updateCreativeScroll(event.getY());
                return true;
            }
            if (creativeScrollDragging) {
                if (event.getActionMasked() == MotionEvent.ACTION_MOVE) {
                    updateCreativeScroll(event.getY());
                    return true;
                }
                if (event.getActionMasked() == MotionEvent.ACTION_UP
                        || event.getActionMasked() == MotionEvent.ACTION_CANCEL
                        || event.getActionMasked()
                        == MotionEvent.ACTION_OUTSIDE) {
                    updateCreativeScroll(event.getY());
                    creativeScrollDragging = false;
                    performClick();
                    return true;
                }
            }
        }
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN -> {
                touchDownX = event.getX();
                touchDownY = event.getY();
                pressedIndex = slotIndexAt(touchDownX, touchDownY);
                quantityMode = false;
                repeatTriggered = false;
                if (itemAtPressedIndex() != null
                        && !itemAtPressedIndex().isEmpty()) {
                    touchHandler.postDelayed(beginHoldAction,
                            holdRepeatListener == null
                                    || holdRepeatSlot >= 0
                                    && itemAtPressedIndex().getSlot()
                                    != holdRepeatSlot
                                    ? QUANTITY_HOLD_MILLIS
                                    : holdRepeatDelayMillis);
                }
                return true;
            }
            case MotionEvent.ACTION_MOVE -> {
                if (quantityMode) {
                    quantitySelected = quantityForDrag(
                            quantityTotal,
                            event.getX() - touchDownX,
                            quantityDragTravelWidth());
                    invalidate();
                } else if (!repeatTriggered
                        && Math.abs(event.getY() - touchDownY) > touchSlop * 2F
                        && Math.abs(event.getY() - touchDownY)
                                > Math.abs(event.getX() - touchDownX)) {
                    touchHandler.removeCallbacks(beginHoldAction);
                }
                return true;
            }
            case MotionEvent.ACTION_UP -> {
                touchHandler.removeCallbacks(beginHoldAction);
                if (repeatTriggered) {
                    finishTouchAction();
                    performClick();
                    return true;
                }
                if (quantityMode) {
                    InventorySlotView selected = itemAtPressedIndex();
                    if (selected != null && quantitySelectedListener != null) {
                        selectedQuantitySlot = selected.getSlot();
                        selectedQuantity = quantitySelected;
                        selectedQuantityTotal = quantityTotal;
                        quantitySelectedListener.onSlotQuantitySelected(
                                selected, quantitySelected);
                    }
                    finishTouchAction();
                    performClick();
                    return true;
                }
                if (Math.hypot(event.getX() - touchDownX,
                        event.getY() - touchDownY) <= touchSlop) {
                    int index = slotIndexAt(event.getX(), event.getY());
                    if (index >= 0 && index < slots.size()) {
                        performClick();
                        InventorySlotView item = slots.get(index);
                        long now = SystemClock.uptimeMillis();
                        boolean doubleTap = item != null
                                && item.getSlot() == lastTappedSlot
                                && now - lastTappedAtMillis
                                        <= DOUBLE_TAP_MILLIS
                                && item.isPlayerWearable()
                                && slotDoubleClickListener != null;
                        if (doubleTap) {
                            lastTappedSlot = -1;
                            lastTappedAtMillis = 0L;
                            slotDoubleClickListener.onSlotDoubleClicked(item);
                        } else {
                            OnSlotClickListener listener = slotClickListener;
                            if (listener != null) {
                                listener.onSlotClicked(item);
                            }
                            lastTappedSlot = item == null
                                    ? -1 : item.getSlot();
                            lastTappedAtMillis = now;
                        }
                    }
                }
                finishTouchAction();
                return true;
            }
            case MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_OUTSIDE -> {
                touchHandler.removeCallbacks(beginHoldAction);
                finishTouchAction();
                return true;
            }
            default -> {
                return true;
            }
        }
    }

    private InventorySlotView itemAtPressedIndex() {
        return pressedIndex >= 0 && pressedIndex < slots.size()
                ? slots.get(pressedIndex) : null;
    }

    private void finishTouchAction() {
        pressedIndex = -1;
        quantityMode = false;
        repeatTriggered = false;
        quantitySelected = 0;
        quantityTotal = 0;
        if (getParent() != null) {
            getParent().requestDisallowInterceptTouchEvent(false);
        }
        invalidate();
    }

    static int quantityForDrag(int total, float deltaX, float travelWidth) {
        if (total <= 1) return Math.max(1, total);
        float normalized = Math.max(-1F,
                Math.min(0F, deltaX / Math.max(1F, travelWidth)));
        int selected = total + Math.round(normalized * (total - 1));
        return Math.max(1, Math.min(total, selected));
    }

    private float quantityDragTravelWidth() {
        float minimum = UiKit.dp(getContext(), 48);
        float maximum = UiKit.dp(getContext(), 64);
        return Math.max(minimum,
                Math.min(maximum, getWidth() * 0.14F));
    }

    private void drawQuantityGauge(
            Canvas canvas, RectF slotBounds,
            int selected, int total, boolean showText) {
        if (total <= 0) return;
        int save = canvas.save();
        canvas.clipRect(slotBounds);
        float inset = Math.max(2F, slotBounds.width() * 0.06F);
        float height = showText
                ? Math.max(12F, slotBounds.height() * 0.28F)
                : Math.max(4F, slotBounds.height() * 0.10F);
        float left = slotBounds.left + inset;
        float right = slotBounds.right - inset;
        float top = slotBounds.top + inset;
        float bottom = Math.min(slotBounds.bottom - inset, top + height);
        float radius = height * 0.22F;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xcc151a17);
        canvas.drawRoundRect(left, top, right, bottom,
                radius, radius, paint);
        float fraction = selected / (float) total;
        paint.setColor(getContext().getColor(R.color.primary));
        canvas.drawRoundRect(left, top,
                left + (right - left) * fraction, bottom,
                radius, radius, paint);
        if (showText) {
            countPaint.setTextAlign(Paint.Align.CENTER);
            countPaint.setTextSize(Math.max(8F, height * 0.55F));
            Paint.FontMetrics metrics = countPaint.getFontMetrics();
            float baseline = (top + bottom) / 2F
                    - (metrics.ascent + metrics.descent) / 2F;
            canvas.drawText(selected + "/" + total,
                    (left + right) / 2F, baseline, countPaint);
            countPaint.setTextAlign(Paint.Align.RIGHT);
        }
        canvas.restoreToCount(save);
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }

    private int slotIndexAt(float x, float y) {
        MinecraftContainerLayout26_2.Layout layout = screenLayout;
        if (layout != null) {
            float scale = Math.min(
                    getWidth() / (float) layout.width(),
                    getHeight() / (float) layout.height());
            float left = (getWidth() - layout.width() * scale) / 2F;
            float top = (getHeight() - layout.height() * scale) / 2F;
            float localX = (x - left) / scale;
            float localY = (y - top) / scale;
            for (MinecraftContainerLayout26_2.SlotPosition position
                    : layout.slots()) {
                if (localX >= position.x()
                        && localX < position.x() + 18
                        && localY >= position.y()
                        && localY < position.y() + 18) {
                    return itemIndexesBySlot.getOrDefault(
                            position.slot(), -1);
                }
            }
            return -1;
        }
        float padding = UiKit.dp(getContext(), 8);
        float slotSize = Math.min(UiKit.dp(getContext(), 42),
                (getWidth() - padding * 2F) / columns);
        float totalWidth = slotSize * columns;
        float startX = (getWidth() - totalWidth) / 2F;
        int column = (int) ((x - startX) / slotSize);
        int row = (int) ((y - padding) / slotSize);
        if (x < startX || column < 0 || column >= columns
                || y < padding || row < 0) {
            return -1;
        }
        int index = row * columns + column;
        return index < slots.size() ? index : -1;
    }

    private boolean isLoomScreen() {
        return screenLayout != null
                && screenLayout.texturePath().endsWith("/loom.png");
    }

    private void drawLoomPatterns(
            Canvas canvas, float left, float top, float scale) {
        if (loomPatterns.isEmpty()) return;
        int firstPattern = loomStartRow * 4;
        for (int visible = 0; visible < 16; visible++) {
            int patternIndex = firstPattern + visible;
            if (patternIndex >= loomPatterns.size()) break;
            float x = left + (60 + visible % 4 * 14) * scale;
            float y = top + (13 + visible / 4 * 14) * scale;
            bounds.set(x, y, x + 14F * scale, y + 14F * scale);
            String background = patternIndex == loomSelectedPattern
                    ? LOOM_SPRITE_ROOT + "pattern_selected.png"
                    : LOOM_SPRITE_ROOT + "pattern.png";
            Bitmap backgroundBitmap = guiTextures.get(background);
            if (backgroundBitmap != null && !backgroundBitmap.isRecycled()) {
                canvas.drawBitmap(backgroundBitmap, null, bounds, iconPaint);
            }
            drawLoomBannerPreview(
                    canvas, loomPatterns.get(patternIndex), bounds);
        }
        boolean canScroll = maximumLoomStartRow() > 0;
        String scroller = LOOM_SPRITE_ROOT
                + (canScroll ? "scroller.png" : "scroller_disabled.png");
        Bitmap scrollerBitmap = guiTextures.get(scroller);
        if (scrollerBitmap != null && !scrollerBitmap.isRecycled()) {
            float offset = maximumLoomStartRow() == 0 ? 0F
                    : loomStartRow / (float) maximumLoomStartRow();
            float y = top + (13F + 41F * offset) * scale;
            bounds.set(left + 119F * scale, y,
                    left + 131F * scale, y + 15F * scale);
            canvas.drawBitmap(scrollerBitmap, null, bounds, iconPaint);
        }
    }

    private void drawLoomBannerPreview(
            Canvas canvas, LoomPatternChoice choice, RectF tile) {
        Bitmap base = guiTextures.get(LOOM_BANNER_BASE);
        if (base == null || base.isRecycled()) return;
        float inset = tile.width() * 2F / 14F;
        iconBounds.set(tile.left + inset, tile.top + inset,
                tile.right - inset, tile.bottom - inset);
        drawFlatBanner(canvas, loomBannerIdentifier,
                inputBannerPatterns(), choice, iconBounds);
    }

    private void drawLoomResultPreview(
            Canvas canvas, float left, float top, float scale) {
        InventorySlotView output = itemForSlot(3);
        String identifier = output == null || output.isEmpty()
                ? loomBannerIdentifier : output.getIdentifier();
        List<BannerPatternView> patterns =
                output == null || output.isEmpty()
                        ? inputBannerPatterns()
                        : output.getBannerPatterns();
        LoomPatternChoice selected = null;
        if ((output == null || output.isEmpty())
                && loomSelectedPattern >= 0
                && loomSelectedPattern < loomPatterns.size()) {
            selected = loomPatterns.get(loomSelectedPattern);
        }
        if (identifier == null || identifier.isBlank()) return;
        // Vanilla loom keeps this right-side strip free for a large,
        // vertically proportioned preview above the output slot.
        iconBounds.set(left + 137F * scale, top + 9F * scale,
                left + 165F * scale, top + 54F * scale);
        drawFlatBanner(canvas, identifier, patterns, selected, iconBounds);
    }

    private void drawFlatBanner(
            Canvas canvas, String bannerIdentifier,
            List<BannerPatternView> patterns,
            LoomPatternChoice additionalPattern, RectF destination) {
        Bitmap base = guiTextures.get(LOOM_BANNER_BASE);
        if (base == null || base.isRecycled()) return;
        int oldAlpha = iconPaint.getAlpha();
        var oldFilter = iconPaint.getColorFilter();
        drawTintedBannerLayer(canvas, base,
                loomColor(bannerIdentifier, false), destination);
        if (patterns != null) {
            for (BannerPatternView pattern : patterns) {
                Bitmap texture = guiTextures.get(
                        loomTexturePath(pattern.assetIdentifier()));
                drawTintedBannerLayer(canvas, texture,
                        loomColor(pattern.colorId()), destination);
            }
        }
        if (additionalPattern != null) {
            Bitmap texture = guiTextures.get(loomTexturePath(
                    additionalPattern.patternIdentifier()));
            drawTintedBannerLayer(canvas, texture,
                    loomColor(loomDyeIdentifier, true), destination);
        }
        iconPaint.setColorFilter(oldFilter);
        iconPaint.setAlpha(oldAlpha);
    }

    private void drawTintedBannerLayer(
            Canvas canvas, Bitmap texture, int color, RectF destination) {
        if (texture == null || texture.isRecycled()) return;
        sourceBounds.set(0, 0,
                Math.min(42, texture.getWidth()),
                Math.min(41, texture.getHeight()));
        iconPaint.setColorFilter(new PorterDuffColorFilter(
                color, PorterDuff.Mode.MULTIPLY));
        canvas.drawBitmap(texture, sourceBounds, destination, iconPaint);
    }

    private InventorySlotView itemForSlot(int slot) {
        Integer index = itemIndexesBySlot.get(slot);
        return index == null || index < 0 || index >= slots.size()
                ? null : slots.get(index);
    }

    private List<BannerPatternView> inputBannerPatterns() {
        InventorySlotView input = itemForSlot(0);
        return input == null ? List.of() : input.getBannerPatterns();
    }

    private void requestLoomResultTextures() {
        for (int slot : new int[]{0, 3}) {
            InventorySlotView banner = itemForSlot(slot);
            if (banner == null) continue;
            for (BannerPatternView pattern : banner.getBannerPatterns()) {
                String path = loomTexturePath(pattern.assetIdentifier());
                if (!path.isBlank() && !guiTextures.containsKey(path)) {
                    guiTextureLoader.load(path, this);
                }
            }
        }
    }

    private int loomPatternAt(float screenX, float screenY) {
        if (loomPatterns.isEmpty()) return -1;
        float[] logical = loomLogicalCoordinates(screenX, screenY);
        float x = logical[0] - 60F;
        float y = logical[1] - 13F;
        if (x < 0F || y < 0F || x >= 56F || y >= 56F) return -1;
        int column = (int) (x / 14F);
        int row = (int) (y / 14F);
        int pattern = (loomStartRow + row) * 4 + column;
        return pattern < loomPatterns.size() ? pattern : -1;
    }

    private boolean insideLoomScroller(float screenX, float screenY) {
        if (maximumLoomStartRow() <= 0) return false;
        float[] logical = loomLogicalCoordinates(screenX, screenY);
        return logical[0] >= 119F && logical[0] < 131F
                && logical[1] >= 13F && logical[1] < 69F;
    }

    private void updateLoomScroll(float screenY) {
        float logicalY = loomLogicalCoordinates(0F, screenY)[1];
        float fraction = Math.max(0F,
                Math.min(1F, (logicalY - 20.5F) / 41F));
        loomStartRow = Math.round(fraction * maximumLoomStartRow());
        invalidate();
    }

    private float[] loomLogicalCoordinates(float screenX, float screenY) {
        MinecraftContainerLayout26_2.Layout layout = screenLayout;
        float scale = Math.min(
                getWidth() / (float) layout.width(),
                getHeight() / (float) layout.height());
        float left = (getWidth() - layout.width() * scale) / 2F;
        float top = (getHeight() - layout.height() * scale) / 2F;
        return new float[]{(screenX - left) / scale,
                (screenY - top) / scale};
    }

    private int maximumLoomStartRow() {
        return Math.max(0, (loomPatterns.size() + 3) / 4 - 4);
    }

    private static String loomTexturePath(String identifier) {
        if (identifier == null || identifier.isBlank()) return "";
        int separator = identifier.indexOf(':');
        String path = separator >= 0
                ? identifier.substring(separator + 1) : identifier;
        return path.matches("[a-z0-9_./-]+")
                ? "texture/entity/banner/" + path + ".png" : "";
    }

    private static int loomColor(String identifier, boolean dye) {
        if (identifier == null) return 0xfff9fffe;
        String path = identifier;
        int separator = path.indexOf(':');
        if (separator >= 0) path = path.substring(separator + 1);
        if (dye && path.endsWith("_dye")) {
            path = path.substring(0, path.length() - 4);
        } else if (!dye && path.endsWith("_banner")) {
            path = path.substring(0, path.length() - 7);
        }
        return switch (path) {
            case "orange" -> 0xfff9801d;
            case "magenta" -> 0xffc74ebd;
            case "light_blue" -> 0xff3ab3da;
            case "yellow" -> 0xfffed83d;
            case "lime" -> 0xff80c71f;
            case "pink" -> 0xfff38baa;
            case "gray" -> 0xff474f52;
            case "light_gray" -> 0xff9d9d97;
            case "cyan" -> 0xff169c9c;
            case "purple" -> 0xff8932b8;
            case "blue" -> 0xff3c44aa;
            case "brown" -> 0xff835432;
            case "green" -> 0xff5e7c16;
            case "red" -> 0xffb02e26;
            case "black" -> 0xff1d1d21;
            default -> 0xfff9fffe;
        };
    }

    private static int loomColor(int colorId) {
        return switch (Math.max(0, Math.min(15, colorId))) {
            case 1 -> 0xfff9801d;
            case 2 -> 0xffc74ebd;
            case 3 -> 0xff3ab3da;
            case 4 -> 0xfffed83d;
            case 5 -> 0xff80c71f;
            case 6 -> 0xfff38baa;
            case 7 -> 0xff474f52;
            case 8 -> 0xff9d9d97;
            case 9 -> 0xff169c9c;
            case 10 -> 0xff8932b8;
            case 11 -> 0xff3c44aa;
            case 12 -> 0xff835432;
            case 13 -> 0xff5e7c16;
            case 14 -> 0xffb02e26;
            case 15 -> 0xff1d1d21;
            default -> 0xfff9fffe;
        };
    }

    private void drawItem(
            Canvas canvas, InventorySlotView item, RectF slotBounds) {
        if (item == null || item.isEmpty()) return;
        String identifier = MinecraftItemIconLoader.normalizeIdentifier(
                item.getIdentifier());
        String iconKey = identifier == null ? null
                : MinecraftItemIconLoader.iconKey(item);
        Bitmap icon = iconKey == null ? null : icons.get(iconKey);
        float inset = screenLayout == null
                ? slotBounds.width() * 0.13F
                : slotBounds.width() / 18F;
        iconBounds.set(
                slotBounds.left + inset,
                slotBounds.top + inset,
                slotBounds.right - inset,
                slotBounds.bottom - inset);
        if (icon != null && !icon.isRecycled()) {
            canvas.drawBitmap(icon, null, iconBounds, iconPaint);
            if (item.isEnchanted()
                    || "minecraft:enchanted_book".equals(identifier)) {
                MinecraftItemDecorationRenderer.drawGlint(
                        canvas, icon, glintTexture, iconBounds, iconPaint);
                scheduleGlintFrame();
            }
        } else {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(getContext().getColor(R.color.text_secondary));
            float centerX = iconBounds.centerX();
            float centerY = iconBounds.centerY();
            float pixel = Math.max(2F, iconBounds.width() / 6F);
            canvas.drawRect(
                    centerX - pixel * 1.8F,
                    centerY - pixel,
                    centerX + pixel * 1.8F,
                    centerY + pixel,
                    paint);
        }
        MinecraftItemDecorationRenderer.drawDurability(
                canvas, item, slotBounds, paint);
        if (item.getAmount() > 1) {
            countPaint.setTextSize(Math.max(
                    UiKit.dp(getContext(), 8),
                    slotBounds.width() * 0.20F));
            canvas.drawText(
                    Integer.toString(item.getAmount()),
                    slotBounds.right - UiKit.dp(getContext(), 2),
                    slotBounds.bottom - UiKit.dp(getContext(), 2),
                    countPaint);
        }
    }

    @Override
    public void onItemIconLoaded(String identifier, Bitmap bitmap) {
        requestedIcons.remove(identifier);
        if (bitmap != null) icons.put(identifier, bitmap);
        postInvalidateOnAnimation();
    }

    private void scheduleGlintFrame() {
        if (glintFrameScheduled) return;
        glintFrameScheduled = true;
        postDelayed(glintFrame, 160L);
    }

    @Override
    public void onGuiTextureLoaded(String path, Bitmap bitmap) {
        if (HOTBAR.equals(path)) {
            hotbarTexture = bitmap;
        } else if (GLINT.equals(path)) {
            glintTexture = bitmap;
        } else if (bitmap != null) {
            guiTextures.put(path, bitmap);
            if (screenLayout != null
                    && screenLayout.texturePath().equals(path)) {
                screenTexture = bitmap;
            }
        }
        postInvalidateOnAnimation();
    }

    private void requestIcons() {
        for (InventorySlotView item : slots) {
            if (item == null || item.isEmpty()) continue;
            String identifier = MinecraftItemIconLoader.normalizeIdentifier(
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

    private boolean isCreativeScreen() {
        return screenLayout != null
                && screenLayout.texturePath().startsWith(
                CREATIVE_BACKGROUND_ROOT);
    }

    private void requestCreativeChrome() {
        for (int row = 0; row < 2; row++) {
            String side = row == 0 ? "top" : "bottom";
            for (int column = 1; column <= 7; column++) {
                guiTextureLoader.load(CREATIVE_SPRITE_ROOT + "tab_"
                        + side + "_unselected_" + column + ".png", this);
                int tab = row * 7 + column - 1;
                if (tab == creativeSelectedTab) {
                    guiTextureLoader.load(CREATIVE_SPRITE_ROOT + "tab_"
                            + side + "_selected_" + column + ".png", this);
                }
            }
        }
        guiTextureLoader.load(CREATIVE_SPRITE_ROOT + "scroller.png", this);
        guiTextureLoader.load(
                CREATIVE_SPRITE_ROOT + "scroller_disabled.png", this);
        for (String identifier : CREATIVE_TAB_ICONS) {
            if (icons.get(identifier) == null
                    && requestedIcons.add(identifier)) {
                iconLoader.load(identifier, this);
            }
        }
    }

    private void drawCreativeChrome(
            Canvas canvas, float left, float top, float scale) {
        for (int row = 0; row < 2; row++) {
            for (int column = 0; column < 7; column++) {
                boolean selected = creativeSelectedTab == row * 7 + column;
                String side = row == 0 ? "top" : "bottom";
                String path = CREATIVE_SPRITE_ROOT + "tab_" + side
                        + (selected ? "_selected_" : "_unselected_")
                        + (column + 1) + ".png";
                Bitmap tab = guiTextures.get(path);
                float x = creativeTabX(column);
                float y = row == 0 ? 4F : 164F;
                if (tab != null && !tab.isRecycled()) {
                    bounds.set(left + x * scale, top + y * scale,
                            left + (x + 26F) * scale,
                            top + (y + 32F) * scale);
                    canvas.drawBitmap(tab, null, bounds, iconPaint);
                }
                Bitmap icon = icons.get(CREATIVE_TAB_ICONS[
                        row * 7 + column]);
                if (icon != null && !icon.isRecycled()) {
                    float iconX = x + 5F;
                    float iconY = y + (row == 0 ? 7F : 9F);
                    bounds.set(left + iconX * scale,
                            top + iconY * scale,
                            left + (iconX + 16F) * scale,
                            top + (iconY + 16F) * scale);
                    canvas.drawBitmap(icon, null, bounds, iconPaint);
                }
            }
        }
        String scrollerPath = CREATIVE_SPRITE_ROOT
                + (creativeCanScroll
                ? "scroller.png" : "scroller_disabled.png");
        Bitmap scroller = guiTextures.get(scrollerPath);
        if (scroller != null && !scroller.isRecycled()) {
            float scrollY = 50F + (creativeCanScroll
                    ? creativeScrollFraction * 77F : 0F);
            bounds.set(left + 175F * scale, top + scrollY * scale,
                    left + 187F * scale, top + (scrollY + 15F) * scale);
            canvas.drawBitmap(scroller, null, bounds, iconPaint);
        }
    }

    private static float creativeTabX(int column) {
        return column < 5 ? column * 27F
                : 195F - 27F * (7 - column) + 1F;
    }

    private int creativeTabAt(float x, float y) {
        if (screenLayout == null) return -1;
        float scale = Math.min(
                getWidth() / (float) screenLayout.width(),
                getHeight() / (float) screenLayout.height());
        float left = (getWidth() - screenLayout.width() * scale) / 2F;
        float top = (getHeight() - screenLayout.height() * scale) / 2F;
        float localX = (x - left) / scale;
        float localY = (y - top) / scale;
        int row;
        if (localY >= 0F && localY < 36F) {
            row = 0;
        } else if (localY >= 164F && localY < 200F) {
            row = 1;
        } else {
            return -1;
        }
        for (int column = 0; column < 7; column++) {
            float tabX = creativeTabX(column);
            if (localX >= tabX && localX < tabX + 26F) {
                return row * 7 + column;
            }
        }
        return -1;
    }

    private boolean insideCreativeScroller(float x, float y) {
        if (!creativeCanScroll || screenLayout == null) return false;
        float scale = Math.min(
                getWidth() / (float) screenLayout.width(),
                getHeight() / (float) screenLayout.height());
        float left = (getWidth() - screenLayout.width() * scale) / 2F;
        float top = (getHeight() - screenLayout.height() * scale) / 2F;
        float localX = (x - left) / scale;
        float localY = (y - top) / scale;
        return localX >= 170F && localX <= 192F
                && localY >= 46F && localY <= 146F;
    }

    private void updateCreativeScroll(float y) {
        if (screenLayout == null || creativeScrollListener == null) return;
        float scale = Math.min(
                getWidth() / (float) screenLayout.width(),
                getHeight() / (float) screenLayout.height());
        float top = (getHeight() - screenLayout.height() * scale) / 2F;
        float localY = (y - top) / scale;
        float fraction = Math.max(0F,
                Math.min(1F, (localY - 57.5F) / 77F));
        creativeScrollFraction = fraction;
        creativeScrollListener.onCreativeScroll(fraction);
        invalidate();
    }

    private String description() {
        StringBuilder value = new StringBuilder("아이템 칸");
        for (InventorySlotView item : slots) {
            if (item != null && !item.isEmpty()) {
                value.append(", ")
                        .append(item.getShortName())
                        .append(' ')
                        .append(item.getAmount())
                        .append("개");
            }
        }
        return value.toString();
    }

    public interface OnSlotClickListener {
        void onSlotClicked(InventorySlotView slot);
    }

    public interface OnSlotDoubleClickListener {
        void onSlotDoubleClicked(InventorySlotView slot);
    }

    public interface OnSlotQuantitySelectedListener {
        void onSlotQuantitySelected(InventorySlotView slot, int amount);
    }

    public interface OnSlotHoldRepeatListener {
        void onSlotHoldRepeat(InventorySlotView slot);
    }

    public interface OnCreativeScrollListener {
        void onCreativeScroll(float fraction);
    }

    public interface OnCreativeTabListener {
        void onCreativeTabSelected(int tab);
    }

    public interface OnLoomPatternListener {
        void onLoomPatternSelected(int buttonId);
    }

    @Override
    protected void onDetachedFromWindow() {
        touchHandler.removeCallbacks(beginHoldAction);
        removeCallbacks(glintFrame);
        glintFrameScheduled = false;
        super.onDetachedFromWindow();
    }
}
