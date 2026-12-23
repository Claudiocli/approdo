package it.approdo.tv;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Colori e componenti: tema scuro, schede arrotondate, fuoco ben visibile da divano. */
final class Ui {
    static final int BG = Color.parseColor("#0C0E14");
    static final int PANEL = Color.parseColor("#141824");
    static final int CARD = Color.parseColor("#1D2231");
    static final int ACCENT = Color.parseColor("#7C5CFF");
    static final int ACCENT2 = Color.parseColor("#21D4B4");
    static final int TEXT = Color.parseColor("#F2F4FA");
    static final int MUTED = Color.parseColor("#8F97AD");

    private Ui() {}

    static int dp(Context c, int v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static GradientDrawable box(Context c, int color, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(c, radius));
        return g;
    }

    static TextView text(Context c, String s, int sp, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        return t;
    }

    static TextView title(Context c, String s, int sp) {
        TextView t = text(c, s, sp, TEXT);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return t;
    }

    /** Rende un elemento selezionabile col telecomando, con sfumatura e ingrandimento. */
    static void focusable(final View v, final int rest, final int radius, final float zoom) {
        final Context c = v.getContext();
        v.setFocusable(true);
        v.setClickable(true);
        v.setBackground(box(c, rest, radius));
        v.setOnFocusChangeListener((view, has) -> {
            GradientDrawable g = box(c, rest, radius);
            if (has) {
                g.setOrientation(GradientDrawable.Orientation.TL_BR);
                g.setColors(new int[] {ACCENT, Color.parseColor("#4F7BF0")});
                g.setStroke(dp(c, 2), ACCENT2);
            }
            view.setBackground(g);
            view.animate().scaleX(has ? zoom : 1f).scaleY(has ? zoom : 1f).setDuration(120).start();
        });
    }

    static TextView button(Context c, String s, View.OnClickListener l) {
        TextView t = title(c, s, 15);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(c, 18), dp(c, 10), dp(c, 18), dp(c, 10));
        focusable(t, CARD, 14, 1.05f);
        t.setOnClickListener(l);
        return t;
    }

    static LinearLayout column(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    static LinearLayout.LayoutParams lp(int w, int h, int left, int top, int right, int bottom) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(left, top, right, bottom);
        return p;
    }
}
