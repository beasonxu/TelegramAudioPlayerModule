/*
 * Adapted from Telegram Android SeekBarView and VideoPlayerSeekBar.
 * Copyright Nikolai Kudashov, 2013-2018.
 * Licensed under GNU GPL v2 or later; see LICENSE and UPSTREAM.md.
 */
package dev.beason.player;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.widget.SeekBar;

/** Native accessible seeking with the continuous-playback drawing branch of Telegram's seek bars. */
final class TelegramSeekBar extends SeekBar {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final int background, buffered, progressColor;

    private boolean pressed;
    private float radius;
    private long lastFrame;
    private int fromBuffer;
    private int targetBuffer;
    private long bufferStart;
    private boolean collapsed;

    TelegramSeekBar(Context context, boolean video, int bg, int buffer, int progress) {
        super(context);
        this.background = bg; this.buffered = buffer; this.progressColor = progress;
        radius = dp(6);
        setMax(1000);
        setPadding(dp(video ? 14 : 16),0,dp(video ? 14 : 16),0);
        setSplitTrack(false);
        setProgressDrawable(null);
        setThumb(null);
        setBackground(null);
    }

    void setCollapsed(boolean value) {
        if (collapsed == value) return;
        collapsed = value;
        setImportantForAccessibility(value ? IMPORTANT_FOR_ACCESSIBILITY_NO : IMPORTANT_FOR_ACCESSIBILITY_YES);
        invalidate();
    }

    @Override public synchronized void setProgress(int value) {
        int previous = getProgress();
        super.setProgress(value);
        if (value != previous) invalidate();
    }

    @Override public void setSecondaryProgress(int value) {
        if (targetBuffer == value) return;
        fromBuffer = targetBuffer; targetBuffer = value;
        bufferStart = SystemClock.uptimeMillis();
        super.setSecondaryProgress(value);
        invalidate();
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (collapsed || !isEnabled()) return false;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: pressed = true; break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: pressed = false; break;
            default: break;
        }
        invalidate();
        return super.onTouchEvent(event);
    }

    @Override protected synchronized void onDraw(Canvas canvas) {
        // SeekBarView: selector width inset, centered 4 dp track, cached and played segments.
        // VideoPlayerSeekBar: compact 2 dp track when controls are hidden.
        float left = collapsed ? 0 : getPaddingLeft();
        float right = getWidth() - (collapsed ? 0 : getPaddingRight());
        float height = dp(collapsed ? 2 : 4);
        float centerY = collapsed ? getHeight() - dp(3) - height / 2 : getHeight() / 2f;
        float top = centerY - height / 2f;
        float bottom = centerY + height / 2f;
        drawProgressBar(canvas, left, top, right, bottom, background);

        long now = SystemClock.uptimeMillis();
        float buffering = Math.min(1, (now - bufferStart) / 100f);
        float currentBufferedProgress = fromBuffer * (1f - buffering) + targetBuffer * buffering;
        if (currentBufferedProgress > 0)
            drawProgressBar(canvas, left, top, left + currentBufferedProgress * (right-left)/1000, bottom, buffered);
        if (buffering < 1f) postInvalidateOnAnimation();

        float thumbX = left + ((right-left) * getProgress()/1000f);
        drawProgressBar(canvas, left, top, thumbX, bottom, progressColor);
        if (!collapsed) {
            float newRad = dp(pressed ? 8 : 6);
            if (radius != newRad) {
                long dt = Math.min(16, now - lastFrame);
                float delta = dp(1) * (dt / 60f);
                radius = radius < newRad ? Math.min(newRad, radius + delta) : Math.max(newRad, radius-delta);
                postInvalidateOnAnimation();
            }
            paint.setColor(progressColor);
            canvas.drawCircle(thumbX, centerY, radius, paint);
        }
        lastFrame = now;
    }

    private void drawProgressBar(Canvas canvas, float left,float top,float right,float bottom,int color) {
        if (right <= left) return;
        float r = dp(collapsed ? 1 : 2);
        rect.set(left,top,right,bottom);
        paint.setColor(color);
        canvas.drawRoundRect(rect,r,r,paint);
    }
    private int dp(int n) { return (int)Math.ceil(n * getResources().getDisplayMetrics().density); }
}
