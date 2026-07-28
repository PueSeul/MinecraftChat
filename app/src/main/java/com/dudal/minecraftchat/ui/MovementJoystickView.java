package com.dudal.minecraftchat.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

import com.dudal.minecraftchat.R;

public final class MovementJoystickView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF bounds = new RectF();
    private OnMoveListener listener;
    private float inputX;
    private float inputZ;
    private boolean active;

    public MovementJoystickView(Context context) {
        super(context);
        setFocusable(true);
        setClickable(true);
        setContentDescription("플레이어 이동 조이스틱");
    }

    public void setOnMoveListener(OnMoveListener listener) {
        this.listener = listener;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float cx = getWidth() / 2F;
        float cy = getHeight() / 2F;
        float radius = Math.min(getWidth(), getHeight()) * 0.44F;
        bounds.set(cx - radius, cy - radius, cx + radius, cy + radius);
        paint.setColor(getContext().getColor(R.color.surface_high));
        canvas.drawOval(bounds, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(UiKit.dp(getContext(), 2));
        paint.setColor(getContext().getColor(R.color.divider));
        canvas.drawOval(bounds, paint);
        paint.setStyle(Paint.Style.FILL);

        float thumbRadius = radius * 0.36F;
        float travel = radius - thumbRadius - UiKit.dp(getContext(), 3);
        float thumbX = cx + inputX * travel;
        float thumbY = cy + inputZ * travel;
        paint.setColor(getContext().getColor(
                active ? R.color.primary : R.color.text_secondary));
        canvas.drawCircle(thumbX, thumbY, thumbRadius, paint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!isEnabled()) return false;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                updateInput(event.getX(), event.getY());
                return true;
            }
            case MotionEvent.ACTION_UP -> {
                resetInput();
                performClick();
                return true;
            }
            case MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_OUTSIDE -> {
                resetInput();
                return true;
            }
            default -> {
                return super.onTouchEvent(event);
            }
        }
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }

    private void updateInput(float touchX, float touchY) {
        float cx = getWidth() / 2F;
        float cy = getHeight() / 2F;
        float dx = touchX - cx;
        float dz = touchY - cy;
        float radius = Math.max(1F, Math.min(getWidth(), getHeight()) * 0.44F);
        float thumbRadius = radius * 0.36F;
        float travel = Math.max(1F,
                radius - thumbRadius - UiKit.dp(getContext(), 3));
        float magnitude = (float) Math.hypot(dx, dz);
        if (magnitude > travel) {
            dx = dx / magnitude * travel;
            dz = dz / magnitude * travel;
        }
        inputX = dx / travel;
        inputZ = dz / travel;
        if (Math.hypot(inputX, inputZ) < 0.13D) {
            inputX = 0F;
            inputZ = 0F;
        }
        active = inputX != 0F || inputZ != 0F;
        invalidate();
        if (listener != null) {
            listener.onMove(inputX, inputZ, active);
        }
    }

    private void resetInput() {
        inputX = 0F;
        inputZ = 0F;
        active = false;
        invalidate();
        if (listener != null) {
            listener.onMove(0F, 0F, false);
        }
    }

    public interface OnMoveListener {
        void onMove(float x, float z, boolean active);
    }
}
