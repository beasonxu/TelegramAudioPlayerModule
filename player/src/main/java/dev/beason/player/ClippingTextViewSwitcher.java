/*
 * This is the source code of Telegram for Android v. 5.x.x.
 * It is licensed under GNU GPL v. 2 or later.
 * You should have received a copy of the license in this archive (see LICENSE).
 *
 * Copyright Nikolai Kudashov, 2013-2018.
 */

// Modified for standalone playback: platform layout, density and text views.
package dev.beason.player;

import android.animation.*;
import android.content.Context;
import android.graphics.*;
import android.text.TextUtils;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

abstract class ClippingTextViewSwitcher extends FrameLayout {

    private final TextView[] textViews = new TextView[2];
    private final float[] clipProgress = new float[]{0f, 0.75f};
    private final int gradientSize;

    private final Matrix gradientMatrix;
    private final Paint gradientPaint;
    private final Paint erasePaint;

    private int activeIndex;
    private AnimatorSet animatorSet;
    private LinearGradient gradientShader;
    private int stableOffest = -1;
    private final RectF rectF = new RectF();

    public ClippingTextViewSwitcher(Context context) {
        super(context);
        gradientSize = Math.round(24 * getResources().getDisplayMetrics().density);
        for (int i = 0; i < 2; i++) {
            textViews[i] = createTextView();
            if (i == 1) {
                textViews[i].setAlpha(0f);
                textViews[i].setVisibility(GONE);
            }
            addView(textViews[i], new FrameLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT));
        }
        gradientMatrix = new Matrix();
        gradientPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        gradientPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
        erasePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        erasePaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        gradientShader = new LinearGradient(gradientSize, 0, 0, 0, 0, 0xFF000000, Shader.TileMode.CLAMP);
        gradientPaint.setShader(gradientShader);
    }

    private boolean isCenter;

    public void setIsCenter() {
        isCenter = true;
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        if (isCenter) {
            for (int a = 0; a < textViews.length; a++) {
                View v = textViews[a];
                if (v == null) continue;
                if (v.getMeasuredWidth() < getMeasuredWidth()) {
                    int l = (getMeasuredWidth() - v.getMeasuredWidth()) / 2;
                    v.layout(l, 0, l + v.getMeasuredWidth(), v.getMeasuredHeight());
                }
            }
        }
    }

    @Override
    protected boolean drawChild(Canvas canvas, View child, long drawingTime) {
        final int index = child == textViews[0] ? 0 : 1;
        final boolean result;
        boolean hasStableRect = false;

        if (isCenter) {
            stableOffest = -1;
        }

        if (stableOffest > 0 && textViews[activeIndex].getAlpha() != 1f && textViews[activeIndex].getLayout() != null) {
            float x1 = textViews[activeIndex].getLayout().getPrimaryHorizontal(0);
            float x2 = textViews[activeIndex].getLayout().getPrimaryHorizontal(stableOffest);
            hasStableRect = true;
            if (x1 == x2) {
                hasStableRect = false;
            } else if (x2 > x1) {
                rectF.set(x1, 0, x2, getMeasuredHeight());
            } else {
                rectF.set(x2, 0, x1, getMeasuredHeight());
            }

            if (hasStableRect && index == activeIndex) {
                canvas.save();
                canvas.clipRect(rectF);
                textViews[0].draw(canvas);
                canvas.restore();
            }
        }
        if (clipProgress[index] > 0f || hasStableRect) {
            final int width = Math.min(child.getWidth(), getWidth()); // - rightPadding;
            final int height = Math.min(child.getHeight(), getHeight());
            final int saveCount = canvas.saveLayer(0, 0, width, height, null, Canvas.ALL_SAVE_FLAG);
            result = super.drawChild(canvas, child, drawingTime);
            final float gradientStart = width * (1f - clipProgress[index]);
            final float gradientEnd = gradientStart + gradientSize;
            gradientMatrix.setTranslate(gradientStart, 0);
            gradientShader.setLocalMatrix(gradientMatrix);
            canvas.drawRect(gradientStart, 0, gradientEnd, height, gradientPaint);
            if (width > gradientEnd) {
                canvas.drawRect(gradientEnd, 0, width, height, erasePaint);
            }
            if (hasStableRect) {
                canvas.drawRect(rectF, erasePaint);
            }
            canvas.restoreToCount(saveCount);
        } else {
            result = super.drawChild(canvas, child, drawingTime);
        }
        return result;
    }

    public void setText(CharSequence text) {
        setText(text, true);
    }

    public void setText(CharSequence text, boolean animated) {
        final CharSequence currentText = textViews[activeIndex].getText();

        if (TextUtils.isEmpty(currentText) || !animated) {
            textViews[activeIndex].setText(text);
            return;
        } else if (TextUtils.equals(text, currentText)) {
            return;
        }

        stableOffest = 0;
        int n = Math.min(text.length(), currentText.length());
        for (int i = 0; i < n; i++) {
            if (text.charAt(i) != currentText.charAt(i)) {
                break;
            }
            stableOffest++;
        }
        if (stableOffest <= 3) {
            stableOffest = -1;
        }

        final int index = activeIndex == 0 ? 1 : 0;
        final int prevIndex = activeIndex;
        activeIndex = index;

        if (animatorSet != null) {
            animatorSet.cancel();
        }
        animatorSet = new AnimatorSet();
        animatorSet.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                textViews[prevIndex].setVisibility(GONE);
            }
        });

        textViews[index].setAlpha(0f);
        textViews[index].setText(text);
        textViews[index].bringToFront();
        textViews[index].setVisibility(VISIBLE);

        final int duration = 300;

        final ValueAnimator collapseAnimator = ValueAnimator.ofFloat(clipProgress[prevIndex], 0.75f);
        collapseAnimator.setDuration(duration / 3 * 2); // 0.66
        collapseAnimator.addUpdateListener(a -> {
            clipProgress[prevIndex] = (float) a.getAnimatedValue();
            invalidate();
        });

        final ValueAnimator expandAnimator = ValueAnimator.ofFloat(clipProgress[index], 0f);
        expandAnimator.setStartDelay(duration / 3); // 0.33
        expandAnimator.setDuration(duration / 3 * 2); // 0.66
        expandAnimator.addUpdateListener(a -> {
            clipProgress[index] = (float) a.getAnimatedValue();
            invalidate();
        });

        final ObjectAnimator fadeOutAnimator = ObjectAnimator.ofFloat(textViews[prevIndex], View.ALPHA, 0f);
        fadeOutAnimator.setStartDelay(duration / 4); // 0.25
        fadeOutAnimator.setDuration(duration / 2); // 0.5

        final ObjectAnimator fadeInAnimator = ObjectAnimator.ofFloat(textViews[index], View.ALPHA, 1f);
        fadeInAnimator.setStartDelay(duration / 4); // 0.25
        fadeInAnimator.setDuration(duration / 2); // 0.5

        animatorSet.playTogether(collapseAnimator, expandAnimator, fadeOutAnimator, fadeInAnimator);
        animatorSet.start();
    }

    public TextView getTextView() {
        return textViews[activeIndex];
    }

    public TextView getNextTextView() {
        return textViews[activeIndex == 0 ? 1 : 0];
    }

    protected abstract TextView createTextView();
}
