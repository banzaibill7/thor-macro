package com.thormacro.launcher;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.function.IntConsumer;

/** Helpers de interface no estilo Game Boy (paleta DMG de 4 tons). */
public final class Ui {
    public static final int C0 = 0xFF0F380F; // mais escuro
    public static final int C1 = 0xFF306230;
    public static final int C2 = 0xFF8BAC0F;
    public static final int C3 = 0xFF9BBC0F; // mais claro
    public static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    public static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    public static Typeface font = Typeface.MONOSPACE;
    private static boolean inited;

    private Ui() {}

    public static void init(Context c) {
        if (inited) return;
        inited = true;
        try {
            font = c.getResources().getFont(R.font.pressstart2p);
        } catch (Throwable t) {
            font = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD);
        }
    }

    public static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                c.getResources().getDisplayMetrics()));
    }

    public static GradientDrawable box(Context c, int fill, int stroke, float strokeDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        if (strokeDp > 0) g.setStroke(dp(c, strokeDp), stroke);
        return g;
    }

    public static StateListDrawable buttonBg(Context c) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_pressed}, box(c, C0, C0, 2));
        s.addState(new int[]{android.R.attr.state_focused}, box(c, C1, C0, 2));
        s.addState(new int[]{android.R.attr.state_selected}, box(c, C0, C0, 2));
        s.addState(new int[]{}, box(c, C3, C0, 2));
        return s;
    }

    public static StateListDrawable cardBg(Context c) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_pressed}, box(c, C2, C0, 4));
        s.addState(new int[]{android.R.attr.state_focused}, box(c, C2, C0, 4));
        s.addState(new int[]{}, box(c, C3, C0, 2));
        return s;
    }

    public static ColorStateList buttonText() {
        return new ColorStateList(
                new int[][]{
                        {android.R.attr.state_pressed},
                        {android.R.attr.state_focused},
                        {android.R.attr.state_selected},
                        {}},
                new int[]{C3, C3, C3, C0});
    }

    public static TextView text(Context c, CharSequence s, float sp, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setTypeface(font);
        t.setIncludeFontPadding(false);
        t.setLineSpacing(0f, 1.35f);
        return t;
    }

    public static TextView button(Context c, CharSequence label, View.OnClickListener l) {
        TextView t = text(c, label, 9, C0);
        t.setTextColor(buttonText());
        t.setBackground(buttonBg(c));
        t.setGravity(Gravity.CENTER);
        int p = dp(c, 10);
        t.setPadding(p, p, p, p);
        t.setFocusable(true);
        t.setClickable(true);
        if (l != null) t.setOnClickListener(l);
        return t;
    }

    public static LinearLayout vbox(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    public static LinearLayout hbox(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    public static LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    public static LinearLayout.LayoutParams lpw(float weight) {
        return new LinearLayout.LayoutParams(0, WRAP, weight);
    }

    public static LinearLayout.LayoutParams margins(LinearLayout.LayoutParams p, Context c,
                                                    int l, int t, int r, int b) {
        p.setMargins(dp(c, l), dp(c, t), dp(c, r), dp(c, b));
        return p;
    }

    public static LinearLayout.LayoutParams margins(LinearLayout.LayoutParams p, Context c, int all) {
        return margins(p, c, all, all, all, all);
    }

    public static TextView section(Context c, String title) {
        TextView t = text(c, title, 10, C3);
        t.setBackground(box(c, C0, C0, 0));
        int p = dp(c, 8);
        t.setPadding(p, p, p, p);
        return t;
    }

    public static void toast(Context c, CharSequence s) {
        try {
            Toast.makeText(c, s, Toast.LENGTH_SHORT).show();
        } catch (Throwable ignored) {
        }
    }

    // ---------- Dialogos ----------

    private static LinearLayout panel(Context c) {
        LinearLayout p = vbox(c);
        p.setBackground(box(c, C2, C0, 3));
        int pad = dp(c, 12);
        p.setPadding(pad, pad, pad, pad);
        return p;
    }

    private static Dialog dialog(Activity a, View content) {
        Dialog d = new Dialog(a);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        d.setContentView(content);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int screenW = a.getResources().getDisplayMetrics().widthPixels;
            w.setLayout(Math.min(dp(a, 380), (int) (screenW * 0.92f)), WRAP);
        }
        return d;
    }

    public static void menu(Activity a, String title, String[] items, IntConsumer cb) {
        LinearLayout box = panel(a);
        if (title != null) {
            TextView t = text(a, title, 10, C0);
            box.addView(t, margins(lp(MATCH, WRAP), a, 0, 0, 0, 8));
        }
        ScrollView sv = new ScrollView(a);
        LinearLayout list = vbox(a);
        sv.addView(list);
        final Dialog[] d = new Dialog[1];
        for (int i = 0; i < items.length; i++) {
            final int idx = i;
            TextView b = button(a, items[i], v -> {
                d[0].dismiss();
                cb.accept(idx);
            });
            list.addView(b, margins(lp(MATCH, WRAP), a, 0, 3, 0, 3));
        }
        box.addView(sv, lp(MATCH, WRAP));
        d[0] = dialog(a, box);
        d[0].show();
        if (list.getChildCount() > 0) list.getChildAt(0).requestFocus();
    }

    public static void confirm(Activity a, String msg, Runnable yes) {
        LinearLayout box = panel(a);
        box.addView(text(a, msg, 9, C0), margins(lp(MATCH, WRAP), a, 0, 0, 0, 12));
        LinearLayout row = hbox(a);
        final Dialog[] d = new Dialog[1];
        TextView no = button(a, "NAO", v -> d[0].dismiss());
        TextView ok = button(a, "SIM", v -> {
            d[0].dismiss();
            yes.run();
        });
        row.addView(no, margins(lpw(1), a, 0, 0, 4, 0));
        row.addView(ok, margins(lpw(1), a, 4, 0, 0, 0));
        box.addView(row, lp(MATCH, WRAP));
        d[0] = dialog(a, box);
        d[0].show();
        no.requestFocus();
    }

    public static void info(Activity a, String title, String body) {
        LinearLayout box = panel(a);
        box.addView(text(a, title, 10, C0), margins(lp(MATCH, WRAP), a, 0, 0, 0, 8));
        ScrollView sv = new ScrollView(a);
        TextView t = new TextView(a);
        t.setText(body);
        t.setTextColor(C0);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        t.setTypeface(Typeface.MONOSPACE);
        t.setTextIsSelectable(false);
        sv.addView(t);
        int maxH = (int) (a.getResources().getDisplayMetrics().heightPixels * 0.55f);
        box.addView(sv, lp(MATCH, maxH));
        final Dialog[] d = new Dialog[1];
        TextView ok = button(a, "OK", v -> d[0].dismiss());
        box.addView(ok, margins(lp(MATCH, WRAP), a, 0, 8, 0, 0));
        d[0] = dialog(a, box);
        d[0].show();
        ok.requestFocus();
    }
}
