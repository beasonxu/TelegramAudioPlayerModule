// SPDX-License-Identifier: GPL-2.0-or-later
package dev.beason.player;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/** Standalone port of ActionBar/Menu item sizing and SpeedIconDrawable treatment. */
final class TelegramControls {
    private TelegramControls() {}
    static final float[] RATES = {.5f, 1f, 1.2f, 1.5f, 1.7f, 2f};
    private static final int[] RATE_ICONS = {R.drawable.tg_msg_speed_slow, R.drawable.tg_msg_speed_normal,
        R.drawable.tg_msg_speed_medium, R.drawable.tg_msg_speed_fast, R.drawable.tg_msg_speed_veryfast,
        R.drawable.tg_msg_speed_superfast};
    record Item(int icon, String label, boolean checked, Runnable action) {}
    interface RateChange { void set(float rate); }
    static int dp(Context c, float size) { return Math.round(c.getResources().getDisplayMetrics().density * size); }
    static String rate(float s) { return (s == (int)s ? Integer.toString((int)s) : Float.toString(s)) + "×"; }
    static List<Item> rates(float current, RateChange apply) {
        ArrayList<Item> items = new ArrayList<>();
        for (int i = 0; i < RATES.length; i++) {
            float value = RATES[i];
            items.add(new Item(RATE_ICONS[i], rate(value), Math.abs(current-value) < .01f, () -> apply.set(value)));
        }
        return items;
    }
    static GradientDrawable round(Context c, int color, int radius) {
        GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(c,radius)); return d;
    }
    static RippleDrawable selector(Context c, int color, int radius) {
        return new RippleDrawable(ColorStateList.valueOf(color), null, round(c, Color.WHITE,radius));
    }
    static ImageView icon(Context c, int glyph, String label, int tint, int ripple) {
        ImageView v = new ImageView(c);
        v.setScaleType(ImageView.ScaleType.CENTER);
        v.setImageResource(glyph);
        v.setImageTintList(ColorStateList.valueOf(tint));
        v.setContentDescription(label);
        v.setBackground(selector(c,ripple,24));
        return v;
    }
    static PopupWindow show(View anchor, int fg, int bg, int accent, List<Item> items, Runnable dismissed) {
        Context c = anchor.getContext();
        LinearLayout rows = new LinearLayout(c);
        rows.setOrientation(LinearLayout.VERTICAL);
        rows.setPadding(0,dp(c,8),0,dp(c,8));
        for (Item item : items) {
            LinearLayout row = new LinearLayout(c);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPaddingRelative(dp(c,18),0,dp(c,12),0);
            row.setBackground(selector(c,(fg & 0x00FFFFFF) | 0x18000000,0));
            ImageView symbol = icon(c,item.icon,null,fg,0);
            symbol.setBackground(null);
            symbol.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            row.addView(symbol,new LinearLayout.LayoutParams(dp(c,24),dp(c,24)));
            TextView title = new TextView(c);
            title.setText(item.label);
            title.setTextSize(16);
            title.setTextColor(item.checked ? accent : fg);
            title.setSingleLine();
            title.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams words = new LinearLayout.LayoutParams(0,-2,1);
            words.setMarginStart(dp(c,10)); row.addView(title,words);
            if (item.checked) {
                ImageView check = icon(c,R.drawable.tg_msg_check_s,null,accent,0);
                check.setBackground(null);
                check.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                row.addView(check,new LinearLayout.LayoutParams(dp(c,22),dp(c,24)));
            }
            rows.addView(row,new LinearLayout.LayoutParams(-1,dp(c,48)));
        }
        ScrollView scroll = new ScrollView(c);
        scroll.setClipToOutline(true);
        scroll.setBackground(round(c,bg,8));
        scroll.addView(rows);
        int height = Math.min(dp(c,48*items.size()+16),
            Math.max(dp(c,112),anchor.getRootView().getHeight()-dp(c,64)));
        PopupWindow popup = new PopupWindow(scroll,dp(c,224),height,true);
        popup.setBackgroundDrawable(round(c,bg,8)); popup.setOutsideTouchable(true);
        popup.setElevation(dp(c,8)); popup.setInputMethodMode(PopupWindow.INPUT_METHOD_NOT_NEEDED);
        popup.setOnDismissListener(dismissed == null ? null : dismissed::run);
        for (int i = 0; i < items.size(); i++) {
            Item item = items.get(i);
            rows.getChildAt(i).setOnClickListener(v -> { popup.dismiss(); item.action.run(); });
        }
        popup.showAsDropDown(anchor,0,dp(c,2),Gravity.END);
        return popup;
    }
    static final class Speed extends View {
        private final android.graphics.Paint ink = new android.graphics.Paint(3);
        private final int tint;
        private String value = "1X";
        Speed(Context c, String desc, int color, int ripple) {
            super(c); tint = color;
            ink.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
            ink.setTextSize(dp(c,10)); ink.setTextAlign(android.graphics.Paint.Align.CENTER);
            setContentDescription(desc); setBackground(selector(c,ripple,18));
        }
        void setValue(float s) { value = rate(s).replace('×','X'); invalidate(); }
        @Override protected void onDraw(android.graphics.Canvas canvas) {
            super.onDraw(canvas);
            float x = getWidth()/2f, y = getHeight()/2f;
            float d = getResources().getDisplayMetrics().density;
            ink.setColor(tint); ink.setStyle(android.graphics.Paint.Style.STROKE); ink.setStrokeWidth(1.6f*d);
            float half = ink.measureText(value)/2f + 3*d;
            canvas.drawRoundRect(x-half,y-5.8f*d,x+half,y+5.8f*d,3*d,3*d,ink);
            ink.setStyle(android.graphics.Paint.Style.FILL);
            canvas.drawText(value,x,y-(ink.ascent()+ink.descent())/2f,ink);
        }
        @Override public void onInitializeAccessibilityNodeInfo(android.view.accessibility.AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            info.setText(value.replace('X','×'));
        }
        @Override public CharSequence getAccessibilityClassName() { return "android.widget.Button"; }
    }
}
