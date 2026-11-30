package com.thormacro.launcher;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.StateListDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.function.IntConsumer;

/** Helpers de interface no estilo Game Boy (paleta DMG de 4 tons e cantos pixelados). */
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

    /** Caixa com cantos arredondados em degraus de pixel (serrilhado retro). */
    public static Drawable box(Context c, int fill, int stroke, float strokeDp) {
        int unit = Math.max(2, dp(c, 2));
        int strokePx = strokeDp <= 0 ? 0 : Math.max(unit, Math.round(dp(c, strokeDp) / (float) unit) * unit);
        return new PixelBoxDrawable(fill, stroke, strokePx, unit);
    }

    public static StateListDrawable buttonBg(Context c) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_pressed}, box(c, C0, C0, 2));
        s.addState(new int[]{android.R.attr.state_focused}, box(c, C1, C0, 4));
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

    /** Sem borda nem caixa quando nao selecionado; apenas caixa escura pixelada ao focar/selecionar. */
    public static StateListDrawable cartridgeFocusBg(Context c) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_pressed}, box(c, 0xCC0F380F, C0, 2));
        s.addState(new int[]{android.R.attr.state_focused}, box(c, 0xCC0F380F, C0, 2));
        s.addState(new int[]{android.R.attr.state_selected}, box(c, 0xAA0F380F, C0, 2));
        s.addState(new int[]{}, new ColorDrawable(Color.TRANSPARENT));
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

    /** Caixa dupla para destacar claramente o foco do D-pad em botoes toggle (ligados ou desligados). */
    private static Drawable doubleBox(Context c, int outerFill, int outerStroke, float outerStrokeDp,
                                      int innerFill, int innerStroke, float innerStrokeDp, int insetDp) {
        LayerDrawable ld = new LayerDrawable(new Drawable[]{
                box(c, outerFill, outerStroke, outerStrokeDp),
                box(c, innerFill, innerStroke, innerStrokeDp)
        });
        int ins = dp(c, insetDp);
        ld.setLayerInset(1, ins, ins, ins, ins);
        return ld;
    }

    /** Fundo para botoes toggle (Wi-Fi, BT, etc.): claro quando desligado, escuro quando ligado, com caixa de selecao bem visivel no foco. */
    public static StateListDrawable toggleBg(Context c) {
        StateListDrawable s = new StateListDrawable();
        // Ligado + Focado: botao escuro C0 com moldura interna clara C3 bem nitida
        s.addState(new int[]{android.R.attr.state_selected, android.R.attr.state_focused},
                doubleBox(c, C0, C0, 0, C0, C3, 3, 3));
        // Ligado (sem foco): escuro C0
        s.addState(new int[]{android.R.attr.state_selected}, box(c, C0, C0, 2));
        // Pressionado
        s.addState(new int[]{android.R.attr.state_pressed}, box(c, C2, C0, 4));
        // Desligado + Focado: botao claro C3 com moldura dupla escura C0 (4dp + espaco 2dp + 2dp)
        s.addState(new int[]{android.R.attr.state_focused},
                doubleBox(c, C3, C0, 4, C3, C0, 2, 6));
        // Desligado (sem foco): claro C3 com borda fina
        s.addState(new int[]{}, box(c, C3, C0, 2));
        return s;
    }

    public static ColorStateList toggleText() {
        return new ColorStateList(
                new int[][]{
                        {android.R.attr.state_selected},
                        {}},
                new int[]{C3, C0});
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

    public static final int ICON_CARTRIDGE = 0;
    public static final int ICON_TASKS = 1;
    public static final int ICON_GEAR = 2;

    public static ImageView dockButton(Context c, int iconType, View.OnClickListener l) {
        ImageView iv = new ImageView(c);
        iv.setBackground(buttonBg(c));
        iv.setImageDrawable(new PixelIconDrawable(iconType));
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int ph = dp(c, 12);
        int pv = dp(c, 6);
        iv.setPadding(ph, pv, ph, pv);
        iv.setFocusable(false);
        iv.setFocusableInTouchMode(false);
        iv.setClickable(true);
        if (l != null) iv.setOnClickListener(l);
        return iv;
    }

    public static void toast(Context c, CharSequence s) {
        try {
            Toast.makeText(c, s, Toast.LENGTH_SHORT).show();
        } catch (Throwable ignored) {
        }
    }

    // ---------- Drawable pixelado com cantos em degrau ----------

    private static final class PixelBoxDrawable extends Drawable {
        private final Paint fillPaint = new Paint();
        private final Paint strokePaint = new Paint();
        private final int strokePx;
        private final int unit;
        private final Path outerPath = new Path();
        private final Path innerPath = new Path();
        private boolean hasInner;

        PixelBoxDrawable(int fillColor, int strokeColor, int strokePx, int unit) {
            this.strokePx = strokePx;
            this.unit = unit;
            fillPaint.setAntiAlias(false);
            fillPaint.setStyle(Paint.Style.FILL);
            fillPaint.setColor(fillColor);
            strokePaint.setAntiAlias(false);
            strokePaint.setStyle(Paint.Style.FILL);
            strokePaint.setColor(strokeColor);
        }

        @Override
        protected void onBoundsChange(Rect b) {
            super.onBoundsChange(b);
            int w = b.width();
            int h = b.height();
            outerPath.reset();
            innerPath.reset();
            hasInner = false;
            if (w <= 0 || h <= 0) return;

            int u = Math.min(unit, Math.min(w, h) / 6);
            if (u < 1) u = 1;
            buildTwoStep(outerPath, b.left, b.top, b.right, b.bottom, u);

            if (strokePx > 0) {
                int s = Math.min(strokePx, Math.min(w, h) / 3);
                int il = b.left + s;
                int it = b.top + s;
                int ir = b.right - s;
                int ib = b.bottom - s;
                if (ir > il && ib > it) {
                    int iu = Math.min(u, Math.min(ir - il, ib - it) / 4);
                    buildOneStep(innerPath, il, it, ir, ib, iu);
                    hasInner = true;
                }
            }
        }

        /** Cantos arredondados em 2 degraus de pixel (..######.. / .#OOOOOO#. / #OOOOOOOO#). */
        private static void buildTwoStep(Path p, int l, int t, int r, int b, int u) {
            int u2 = u * 2;
            p.moveTo(l + u2, t);
            p.lineTo(r - u2, t);
            p.lineTo(r - u2, t + u);
            p.lineTo(r - u, t + u);
            p.lineTo(r - u, t + u2);
            p.lineTo(r, t + u2);
            p.lineTo(r, b - u2);
            p.lineTo(r - u, b - u2);
            p.lineTo(r - u, b - u);
            p.lineTo(r - u2, b - u);
            p.lineTo(r - u2, b);
            p.lineTo(l + u2, b);
            p.lineTo(l + u2, b - u);
            p.lineTo(l + u, b - u);
            p.lineTo(l + u, b - u2);
            p.lineTo(l, b - u2);
            p.lineTo(l, t + u2);
            p.lineTo(l + u, t + u2);
            p.lineTo(l + u, t + u);
            p.lineTo(l + u2, t + u);
            p.close();
        }

        /** Contorno interno em 1 degrau de pixel para casar com a borda externa. */
        private static void buildOneStep(Path p, int l, int t, int r, int b, int u) {
            if (u <= 0) {
                p.addRect(l, t, r, b, Path.Direction.CW);
                return;
            }
            p.moveTo(l + u, t);
            p.lineTo(r - u, t);
            p.lineTo(r - u, t + u);
            p.lineTo(r, t + u);
            p.lineTo(r, b - u);
            p.lineTo(r - u, b - u);
            p.lineTo(r - u, b);
            p.lineTo(l + u, b);
            p.lineTo(l + u, b - u);
            p.lineTo(l, b - u);
            p.lineTo(l, t + u);
            p.lineTo(l + u, t + u);
            p.close();
        }

        @Override
        public void draw(Canvas canvas) {
            if (strokePx > 0) {
                canvas.drawPath(outerPath, strokePaint);
                if (hasInner) canvas.drawPath(innerPath, fillPaint);
            } else {
                canvas.drawPath(outerPath, fillPaint);
            }
        }

        @Override
        public void setAlpha(int alpha) {
            fillPaint.setAlpha(alpha);
            strokePaint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter cf) {
            fillPaint.setColorFilter(cf);
            strokePaint.setColorFilter(cf);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    /** Icones pixel art 16x16 para o mini dock (invertem de cor automaticamente quando selecionados). */
    private static final class PixelIconDrawable extends Drawable {
        private static final String[][] PATTERNS = {
                // 0: Fita / Cartucho de Game Boy
                {
                        "..##########....",
                        "..###########...",
                        "..############..",
                        "..##........##..",
                        "..############..",
                        "..##........##..",
                        "..##.######.##..",
                        "..##.#....#.##..",
                        "..##.#....#.##..",
                        "..##.#....#.##..",
                        "..##.######.##..",
                        "..##........##..",
                        "..##...##...##..",
                        "..##........##..",
                        "..############..",
                        "................"
                },
                // 1: Dois quadrados sobrepostos (Task Manager)
                {
                        "................",
                        ".....#########..",
                        ".....#.......#..",
                        ".....#.......#..",
                        ".....#.......#..",
                        "..#########..#..",
                        "..#.......#..#..",
                        "..#.......#..#..",
                        "..#.......#..#..",
                        "..#.......####..",
                        "..#.......#.....",
                        "..#.......#.....",
                        "..#.......#.....",
                        "..#########.....",
                        "................",
                        "................"
                },
                // 2: Engrenagem (Ajustes)
                {
                        "......####......",
                        "......####......",
                        "..##..####..##..",
                        ".##############.",
                        "..############..",
                        "...####..####...",
                        "######....######",
                        "#####......#####",
                        "#####......#####",
                        "######....######",
                        "...####..####...",
                        "..############..",
                        ".##############.",
                        "..##..####..##..",
                        "......####......",
                        "......####......"
                }
        };

        private final String[] grid;
        private final Paint paint = new Paint();

        PixelIconDrawable(int type) {
            this.grid = PATTERNS[Math.max(0, Math.min(PATTERNS.length - 1, type))];
            paint.setAntiAlias(false);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(C0);
        }

        @Override
        public boolean isStateful() {
            return true;
        }

        @Override
        protected boolean onStateChange(int[] state) {
            boolean inv = false;
            for (int s : state) {
                if (s == android.R.attr.state_selected
                        || s == android.R.attr.state_pressed
                        || s == android.R.attr.state_focused) {
                    inv = true;
                    break;
                }
            }
            int want = inv ? C3 : C0;
            if (paint.getColor() != want) {
                paint.setColor(want);
                invalidateSelf();
                return true;
            }
            return false;
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            int size = Math.min(b.width(), b.height());
            if (size <= 0) return;
            float cell = size / 16f;
            float ox = b.left + (b.width() - size) * 0.5f;
            float oy = b.top + (b.height() - size) * 0.5f;
            for (int y = 0; y < 16; y++) {
                String row = grid[y];
                for (int x = 0; x < 16; x++) {
                    if (row.charAt(x) == '#') {
                        canvas.drawRect(
                                Math.round(ox + x * cell),
                                Math.round(oy + y * cell),
                                Math.round(ox + (x + 1) * cell),
                                Math.round(oy + (y + 1) * cell),
                                paint);
                    }
                }
            }
        }

        @Override
        public void setAlpha(int alpha) {
            paint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter cf) {
            paint.setColorFilter(cf);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    // ---------- Dialogos ----------

    private static LinearLayout panel(Context c) {
        LinearLayout p = vbox(c);
        p.setBackground(box(c, C2, C0, 4));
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
