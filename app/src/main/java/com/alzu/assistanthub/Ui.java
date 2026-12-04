package com.alzu.assistanthub;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.widget.TextView;

/** Small helpers for building screens in code. */
final class Ui {
    static final int ACCENT = 0xFFE2553D;

    private Ui() {}

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static TextView text(Context c, String s, float sp, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    static TextView chip(Context c, String label, boolean selected, int color) {
        TextView t = new TextView(c);
        t.setText(label);
        t.setTextSize(14);
        t.setGravity(Gravity.CENTER);
        int ph = dp(c, 14), pv = dp(c, 7);
        t.setPadding(ph, pv, ph, pv);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(c, 18));
        if (selected) {
            bg.setColor(color);
            t.setTextColor(0xFFFFFFFF);
            t.setTypeface(Typeface.DEFAULT_BOLD);
        } else {
            bg.setColor(0x00000000);
            bg.setStroke(dp(c, 1), 0x66888888);
        }
        t.setBackground(bg);
        return t;
    }

    static GradientDrawable round(Context c, int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(c, radiusDp));
        return g;
    }
}
