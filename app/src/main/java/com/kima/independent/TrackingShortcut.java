package com.kima.independent;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.ImageButton;

final class TrackingShortcut extends ImageButton {
    private static final int ACCENT = 0xFFBBF58B;
    private static final int DARK = 0xFF162012;
    private final Paint icon = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final WindowManager windows;
    private final WindowManager.LayoutParams window;
    private final int touchSlop;
    private boolean tracking;
    private boolean dragging;
    private float downX;
    private float downY;
    private int initialX;
    private int initialY;

    TrackingShortcut(Context context, WindowManager windows) {
        super(context);
        this.windows = windows;
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        window = new WindowManager.LayoutParams(dp(48), dp(48),
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL, PixelFormat.TRANSLUCENT);
        window.gravity = Gravity.TOP | Gravity.LEFT;
        setPadding(0, 0, 0, 0);
        setStateListAnimator(null);
        setTracking(false);
    }

    void show() {
        Point space = availableSpace();
        window.x = Math.max(0, space.x - window.width - dp(4));
        window.y = (space.y - window.height) / 2;
        windows.addView(this, window);
    }

    void setTracking(boolean tracking) {
        this.tracking = tracking;
        String label = tracking ? "Pause head tracking" : "Resume head tracking";
        setContentDescription(label);
        if (Build.VERSION.SDK_INT >= 26) {
            setTooltipText(label);
        }
        icon.setColor(tracking ? DARK : ACCENT);

        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(tracking ? ACCENT : DARK);
        circle.setStroke(dp(1), tracking ? ACCENT : 0xFF829872);
        setBackground(new RippleDrawable(ColorStateList.valueOf(0x443E6234),
                new InsetDrawable(circle, dp(6)), null));
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float x = getWidth() / 2f;
        float y = getHeight() / 2f;
        if (tracking) {
            canvas.drawRoundRect(x - dp(6), y - dp(7), x - dp(2), y + dp(7), dp(1), dp(1), icon);
            canvas.drawRoundRect(x + dp(2), y - dp(7), x + dp(6), y + dp(7), dp(1), dp(1), icon);
        } else {
            Path triangle = new Path();
            triangle.moveTo(x - dp(4), y - dp(7));
            triangle.lineTo(x + dp(7), y);
            triangle.lineTo(x - dp(4), y + dp(7));
            triangle.close();
            canvas.drawPath(triangle, icon);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                dragging = false;
                downX = event.getRawX();
                downY = event.getRawY();
                initialX = window.x;
                initialY = window.y;
                break;
            case MotionEvent.ACTION_MOVE:
                float dx = event.getRawX() - downX;
                float dy = event.getRawY() - downY;
                if (!dragging && Math.hypot(dx, dy) > touchSlop) {
                    MotionEvent cancel = MotionEvent.obtain(event);
                    cancel.setAction(MotionEvent.ACTION_CANCEL);
                    super.onTouchEvent(cancel);
                    cancel.recycle();
                    dragging = true;
                }
                if (dragging) {
                    Point space = availableSpace();
                    window.x = clamp(initialX + Math.round(dx), space.x - window.width);
                    window.y = clamp(initialY + Math.round(dy), space.y - window.height);
                    windows.updateViewLayout(this, window);
                    return true;
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (dragging) {
                    dragging = false;
                    return true;
                }
                break;
            default:
                break;
        }
        return super.onTouchEvent(event);
    }

    private Point availableSpace() {
        if (Build.VERSION.SDK_INT >= 30) {
            var metrics = windows.getCurrentWindowMetrics();
            Rect bounds = metrics.getBounds();
            var bars = metrics.getWindowInsets().getInsetsIgnoringVisibility(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            return new Point(bounds.width() - bars.left - bars.right,
                    bounds.height() - bars.top - bars.bottom);
        }
        Point size = new Point();
        windows.getDefaultDisplay().getSize(size);
        return size;
    }

    private int clamp(int value, int max) {
        return Math.max(0, Math.min(value, max));
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
