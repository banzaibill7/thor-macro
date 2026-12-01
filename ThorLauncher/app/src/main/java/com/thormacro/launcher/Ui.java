package com.thormacro.launcher;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.StateListDrawable;
import android.os.SystemClock;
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

/**
 * Design system moderno: PS5 x Nintendo Switch Online x Y2K / Frutiger Aero.
 * Fundo escuro atmosferico difuso, superficies de vidro translucido e cursor Outer Glow.
 */
public final class Ui {
    // Paleta moderna (mantendo C0..C3 para compatibilidade em todo o app)
    public static final int C0 = 0xFFF4F8FF; // Branco luminoso (texto principal / destaque)
    public static final int C1 = 0xFF96B4D8; // Azul-prata suave (texto secundario / legendas)
    public static final int C2 = 0xFF182846; // Azul-ardosia profundo (paineis / superficies)
    public static final int C3 = 0xFF0A1224; // Azul meia-noite escuro (fundo base)

    // Tokens Frutiger Aero / PS5
    public static final int GLASS_BG = 0x52152440;
    public static final int GLASS_BG_STRONG = 0xD90E182D;
    public static final int GLASS_STROKE = 0x38FFFFFF;
    public static final int GLOW_CYAN = 0xFF5CE1FF;
    public static final int GLOW_WHITE = 0xFFF2FAFF;
    public static final int AERO_BLUE_TOP = 0xFF39A7FF;
    public static final int AERO_BLUE_BOT = 0xFF1256D8;

    public static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    public static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    public static Typeface font;
    public static Typeface fontBold;

    public static void init(Context c) {
        if (font != null) return;
        try {
            font = Typeface.create("sans-serif-medium", Typeface.NORMAL);
            fontBold = Typeface.create("sans-serif", Typeface.BOLD);
        } catch (Throwable t) {
            font = Typeface.SANS_SERIF;
            fontBold = Typeface.DEFAULT_BOLD;
        }
    }

    public static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics()));
    }

    /** Fundo escuro atmosferico difuso com pontos de cor sutis (PS5 / Aero). */
    public static Drawable ambientBg() {
        return new AmbientAeroDrawable();
    }

    /** Caixa moderna arredondada com acabamento de vidro translucido opcional. */
    public static Drawable box(Context c, int fill, int stroke, float strokeDp) {
        int r = dp(c, 12);
        int sw = strokeDp <= 0 ? 0 : Math.max(1, dp(c, strokeDp * 0.65f));
        // Adapta chamadas legadas que passavam C3/C2 opacos para vidro translucido moderno
        int resolvedFill = fill;
        int resolvedStroke = stroke;
        if (fill == C3 && stroke == C0) {
            resolvedFill = GLASS_BG;
            resolvedStroke = GLASS_STROKE;
        } else if (fill == C2 && stroke == C0) {
            resolvedFill = GLASS_BG_STRONG;
            resolvedStroke = 0x557CC8FF;
        } else if (fill == C0 && stroke == C0) {
            resolvedFill = 0x451D355E;
            resolvedStroke = 0x30FFFFFF;
        }
        return new GlassBoxDrawable(resolvedFill, resolvedStroke, sw, r, false, false);
    }

    /** Caixa translucida de vidro com brilho especular Aero e Outer Glow no foco. */
    public static StateListDrawable buttonBg(Context c) {
        int r = dp(c, 12);
        int glowPad = dp(c, 5);
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_pressed},
                new GlowBoxDrawable(0xCC2278F0, GLOW_WHITE, r, glowPad, true));
        s.addState(new int[]{android.R.attr.state_focused},
                new GlowBoxDrawable(0x70213A66, GLOW_CYAN, r, glowPad, true));
        s.addState(new int[]{android.R.attr.state_selected},
                new GlassBoxDrawable(0xB81E68E6, 0x809CE6FF, dp(c, 1.2f), r, true, false));
        s.addState(new int[]{},
                new GlassBoxDrawable(GLASS_BG, GLASS_STROKE, dp(c, 1f), r, false, false));
        return s;
    }

    /** Cartao translucido com Outer Glow quando focado. */
    public static StateListDrawable cardBg(Context c) {
        int r = dp(c, 14);
        int glowPad = dp(c, 5);
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_pressed},
                new GlowBoxDrawable(0x88244270, GLOW_WHITE, r, glowPad, true));
        s.addState(new int[]{android.R.attr.state_focused},
                new GlowBoxDrawable(0x661C345E, GLOW_CYAN, r, glowPad, true));
        s.addState(new int[]{},
                new GlassBoxDrawable(0x4012203B, 0x28FFFFFF, dp(c, 1f), r, false, false));
        return s;
    }

    /** Sem caixa quando nao selecionado; apenas Outer Glow luminoso ao focar/selecionar. */
    public static StateListDrawable outerGlowOnlyBg(Context c, int radiusDp) {
        int r = dp(c, radiusDp);
        int glowPad = dp(c, 6);
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_pressed},
                new GlowBoxDrawable(0x28FFFFFF, GLOW_WHITE, r, glowPad, false));
        s.addState(new int[]{android.R.attr.state_focused},
                new GlowBoxDrawable(0x185CE1FF, GLOW_CYAN, r, glowPad, false));
        s.addState(new int[]{android.R.attr.state_selected},
                new GlowBoxDrawable(0x145CE1FF, GLOW_CYAN, r, glowPad, false));
        s.addState(new int[]{}, new ColorDrawable(Color.TRANSPARENT));
        return s;
    }

    /** Foreground de capa: Outer Glow radial desenhado POR FORA da borda (capas grudadas estilo NSO). */
    public static StateListDrawable coverGlowFg(Context c, int radiusDp) {
        int r = dp(c, radiusDp);
        int glowPad = dp(c, 7);
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_pressed},
                new GlowBoxDrawable(0x22FFFFFF, GLOW_WHITE, r, glowPad, false, true));
        s.addState(new int[]{android.R.attr.state_focused},
                new GlowBoxDrawable(0x00000000, GLOW_CYAN, r, glowPad, false, true));
        s.addState(new int[]{android.R.attr.state_selected},
                new GlowBoxDrawable(0x00000000, GLOW_CYAN, r, glowPad, false, true));
        s.addState(new int[]{}, new ColorDrawable(Color.TRANSPARENT));
        return s;
    }

    /** Alias mantido para compatibilidade com chamadas existentes. */
    public static StateListDrawable cartridgeFocusBg(Context c) {
        return outerGlowOnlyBg(c, 14);
    }

    public static ColorStateList buttonText() {
        return new ColorStateList(
                new int[][]{
                        {android.R.attr.state_pressed},
                        {android.R.attr.state_focused},
                        {android.R.attr.state_selected},
                        {}},
                new int[]{0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF, C0});
    }

    /** Fundo para botoes toggle: vidro translucido quando desligado, azul Frutiger Aero brilhante quando ligado, Outer Glow no foco. */
    public static StateListDrawable toggleBg(Context c) {
        int r = dp(c, 12);
        int glowPad = dp(c, 5);
        StateListDrawable s = new StateListDrawable();
        // Ligado + Focado: azul Aero brilhante + Outer Glow branco/ciano
        s.addState(new int[]{android.R.attr.state_selected, android.R.attr.state_focused},
                new GlowBoxDrawable(0xDD1A73F0, GLOW_WHITE, r, glowPad, true));
        // Ligado (sem foco): azul Aero brilhante com gloss
        s.addState(new int[]{android.R.attr.state_selected},
                new GlassBoxDrawable(0xCC1A6FE6, 0x709CE6FF, dp(c, 1.2f), r, true, false));
        // Pressionado
        s.addState(new int[]{android.R.attr.state_pressed},
                new GlowBoxDrawable(0xAA2555A8, GLOW_WHITE, r, glowPad, true));
        // Desligado + Focado: vidro claro translucido + Outer Glow ciano
        s.addState(new int[]{android.R.attr.state_focused},
                new GlowBoxDrawable(0x551B2E4E, GLOW_CYAN, r, glowPad, false));
        // Desligado (sem foco): vidro escuro sutil
        s.addState(new int[]{},
                new GlassBoxDrawable(0x38132038, 0x28FFFFFF, dp(c, 1f), r, false, false));
        return s;
    }

    public static ColorStateList toggleText() {
        return new ColorStateList(
                new int[][]{
                        {android.R.attr.state_selected},
                        {android.R.attr.state_focused},
                        {}},
                new int[]{0xFFFFFFFF, 0xFFFFFFFF, C1});
    }

    public static TextView text(Context c, CharSequence s, float sp, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        // Escala proporcional para sans-serif moderno (antes usava fonte pixel larga)
        float scaledSp = sp <= 12f ? sp * 1.32f : sp * 1.15f;
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, scaledSp);
        t.setTextColor(color);
        t.setTypeface(font);
        t.setIncludeFontPadding(false);
        t.setLineSpacing(0f, 1.25f);
        return t;
    }

    public static TextView button(Context c, CharSequence label, View.OnClickListener l) {
        TextView t = text(c, label, 9, C0);
        t.setTextColor(buttonText());
        t.setBackground(buttonBg(c));
        t.setGravity(Gravity.CENTER);
        int ph = dp(c, 12);
        int pv = dp(c, 10);
        t.setPadding(ph, pv, ph, pv);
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
        TextView t = text(c, title, 9.5f, 0xFF8CD8FF);
        t.setTypeface(fontBold);
        t.setLetterSpacing(0.08f);
        t.setBackground(new GlassBoxDrawable(0x301B345E, 0x285CE1FF, dp(c, 1f), dp(c, 8), false, false));
        int ph = dp(c, 10);
        int pv = dp(c, 6);
        t.setPadding(ph, pv, ph, pv);
        return t;
    }

    public static final int ICON_HOME = 0;
    public static final int ICON_CARTRIDGE = 0; // alias
    public static final int ICON_TASKS = 1;
    public static final int ICON_GEAR = 2;

    /** Botao minimalista do dock inferior: sem caixa em volta, icone Y2K/Aero com Outer Glow quando ativo. */
    public static ImageView dockButton(Context c, int iconType, View.OnClickListener l) {
        ImageView iv = new ImageView(c);
        iv.setBackground(null);
        iv.setImageDrawable(new AeroIconDrawable(iconType));
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int ph = dp(c, 8);
        int pv = dp(c, 4);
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

    // ---------- Fundo atmosferico difuso com Ondas animadas estilo PS3 / PSP XMB ----------

    private static final class AmbientAeroDrawable extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint waveFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint waveCrest = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path fillPath = new Path();
        private final Path crestPath = new Path();
        private Shader baseGrad;
        private Shader blob1, blob2, blob3;
        private Shader waveGrad0, waveGrad1, waveGrad2;
        private int lastW, lastH;
        private final Runnable tick = this::invalidateSelf;

        AmbientAeroDrawable() {
            waveFill.setStyle(Paint.Style.FILL);
            waveCrest.setStyle(Paint.Style.STROKE);
            waveCrest.setStrokeCap(Paint.Cap.ROUND);
        }

        @Override
        protected void onBoundsChange(Rect b) {
            super.onBoundsChange(b);
            int w = Math.max(1, b.width());
            int h = Math.max(1, b.height());
            lastW = w;
            lastH = h;
            baseGrad = new LinearGradient(0, 0, w * 0.25f, h,
                    new int[]{0xFF050A16, 0xFF0B1630, 0xFF070F20},
                    new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP);
            blob1 = new RadialGradient(w * 0.16f, h * 0.18f, Math.max(w, h) * 0.58f,
                    new int[]{0x421E78FF, 0x160EA5E9, 0x00000000},
                    new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP);
            blob2 = new RadialGradient(w * 0.86f, h * 0.34f, Math.max(w, h) * 0.52f,
                    new int[]{0x3C6D28D9, 0x143B82F6, 0x00000000},
                    new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP);
            blob3 = new RadialGradient(w * 0.50f, h * 0.92f, Math.max(w, h) * 0.55f,
                    new int[]{0x2806B6D4, 0x0E1E40AF, 0x00000000},
                    new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP);

            // Gradientes suaves das 3 faixas de seda (ondas PS3/PSP)
            waveGrad0 = new LinearGradient(0, h * 0.28f, 0, h * 0.88f,
                    new int[]{0x2E5CE1FF, 0x123898FF, 0x00000000},
                    new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP);
            waveGrad1 = new LinearGradient(0, h * 0.32f, 0, h * 0.92f,
                    new int[]{0x288B5CF6, 0x102563EB, 0x00000000},
                    new float[]{0f, 0.50f, 1f}, Shader.TileMode.CLAMP);
            waveGrad2 = new LinearGradient(0, h * 0.36f, 0, h * 0.98f,
                    new int[]{0x2438BDF8, 0x0C06B6D4, 0x00000000},
                    new float[]{0f, 0.48f, 1f}, Shader.TileMode.CLAMP);
        }

        @Override
        public boolean setVisible(boolean visible, boolean restart) {
            boolean changed = super.setVisible(visible, restart);
            if (!visible) unscheduleSelf(tick);
            else invalidateSelf();
            return changed;
        }

        private void drawWaveRibbon(Canvas cv, float w, float h, float baseY, float amp1, float amp2,
                                    float freq1, float freq2, float phase1, float phase2,
                                    float thickness, Shader fillShader, int crestColor, float crestW) {
            fillPath.reset();
            crestPath.reset();
            int steps = 28;
            float dx = w / steps;
            for (int i = 0; i <= steps; i++) {
                float x = i * dx;
                float nx = i / (float) steps;
                float y = baseY
                        + (float) Math.sin(nx * freq1 + phase1) * amp1
                        + (float) Math.sin(nx * freq2 + phase2) * amp2;
                if (i == 0) {
                    fillPath.moveTo(x, y);
                    crestPath.moveTo(x, y);
                } else {
                    fillPath.lineTo(x, y);
                    crestPath.lineTo(x, y);
                }
            }
            // Volta pela borda inferior da fita (seda flutuante estilo XMB)
            for (int i = steps; i >= 0; i--) {
                float x = i * dx;
                float nx = i / (float) steps;
                float y = baseY + thickness
                        + (float) Math.sin(nx * freq1 + phase1 + 0.55f) * (amp1 * 0.72f)
                        + (float) Math.sin(nx * freq2 + phase2 - 0.40f) * (amp2 * 0.85f);
                fillPath.lineTo(x, y);
            }
            fillPath.close();

            waveFill.setShader(fillShader);
            cv.drawPath(fillPath, waveFill);
            waveFill.setShader(null);

            waveCrest.setColor(crestColor);
            waveCrest.setStrokeWidth(crestW);
            cv.drawPath(crestPath, waveCrest);
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (baseGrad != null) {
                paint.setShader(baseGrad);
                canvas.drawRect(b, paint);
            }
            if (blob1 != null) {
                paint.setShader(blob1);
                canvas.drawRect(b, paint);
            }
            if (blob2 != null) {
                paint.setShader(blob2);
                canvas.drawRect(b, paint);
            }
            if (blob3 != null) {
                paint.setShader(blob3);
                canvas.drawRect(b, paint);
            }
            paint.setShader(null);

            if (lastW > 0 && lastH > 0) {
                long now = SystemClock.uptimeMillis();
                float t = now * 0.00055f; // movimento fluido e relaxante estilo XMB
                float w = lastW;
                float h = lastH;

                drawWaveRibbon(canvas, w, h, h * 0.46f, h * 0.085f, h * 0.038f,
                        4.2f, 7.6f, t * 1.00f, -t * 0.72f,
                        h * 0.24f, waveGrad1, 0x30C4B5FD, 2.0f);

                drawWaveRibbon(canvas, w, h, h * 0.54f, h * 0.095f, h * 0.042f,
                        3.6f, 6.8f, -t * 0.85f + 1.4f, t * 0.65f,
                        h * 0.22f, waveGrad0, 0x48B8F2FF, 2.4f);

                drawWaveRibbon(canvas, w, h, h * 0.62f, h * 0.070f, h * 0.032f,
                        4.8f, 8.2f, t * 1.18f + 2.8f, -t * 0.88f,
                        h * 0.18f, waveGrad2, 0x3A7CEEFF, 1.8f);

                if (isVisible()) {
                    unscheduleSelf(tick);
                    scheduleSelf(tick, now + 24L);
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
            return PixelFormat.OPAQUE;
        }
    }

    // ---------- Caixa de vidro translucido com brilho Aero ----------

    private static final class GlassBoxDrawable extends Drawable {
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glossPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int radius;
        private final boolean glossy;
        private final RectF rect = new RectF();
        private final RectF glossRect = new RectF();
        private final Path clipPath = new Path();

        GlassBoxDrawable(int fillColor, int strokeColor, int strokePx, int radius, boolean glossy, boolean unused) {
            this.radius = radius;
            this.glossy = glossy;
            fillPaint.setStyle(Paint.Style.FILL);
            fillPaint.setColor(fillColor);
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeWidth(strokePx);
            strokePaint.setColor(strokeColor);
            glossPaint.setStyle(Paint.Style.FILL);
        }

        @Override
        protected void onBoundsChange(Rect b) {
            super.onBoundsChange(b);
            float inset = strokePaint.getStrokeWidth() * 0.5f;
            rect.set(b.left + inset, b.top + inset, b.right - inset, b.bottom - inset);
            clipPath.reset();
            clipPath.addRoundRect(rect, radius, radius, Path.Direction.CW);
            if (glossy && rect.height() > 2) {
                glossRect.set(rect.left, rect.top, rect.right, rect.top + rect.height() * 0.52f);
                glossPaint.setShader(new LinearGradient(0, glossRect.top, 0, glossRect.bottom,
                        0x48FFFFFF, 0x05FFFFFF, Shader.TileMode.CLAMP));
            }
        }

        @Override
        public void draw(Canvas canvas) {
            canvas.drawRoundRect(rect, radius, radius, fillPaint);
            if (glossy && rect.height() > 2) {
                int save = canvas.save();
                canvas.clipPath(clipPath);
                canvas.drawRect(glossRect, glossPaint);
                canvas.restoreToCount(save);
            }
            if (strokePaint.getStrokeWidth() > 0 && Color.alpha(strokePaint.getColor()) > 0) {
                canvas.drawRoundRect(rect, radius, radius, strokePaint);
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

    // ---------- Caixa com cursor Outer Glow suave e brilho radial giratorio ----------

    private static final class GlowBoxDrawable extends Drawable {
        private static final long PERIOD_MS = 2600L;
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glossPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Matrix rotMatrix = new Matrix();
        private final int glowColor;
        private final int radius;
        private final int glowPad;
        private final boolean glossy;
        private final RectF inner = new RectF();
        private final RectF ring = new RectF();
        private final RectF glossRect = new RectF();
        private final Path clipPath = new Path();
        private SweepGradient sweepOuter;
        private SweepGradient sweepRim;
        private final Runnable tick = this::invalidateSelf;

        private boolean outside;

        GlowBoxDrawable(int fillColor, int glowColor, int radius, int glowPad, boolean glossy, boolean outside) {
            this(fillColor, glowColor, radius, glowPad, glossy);
            this.outside = outside;
        }

        GlowBoxDrawable(int fillColor, int glowColor, int radius, int glowPad, boolean glossy) {
            this.glowColor = glowColor;
            this.radius = radius;
            this.glowPad = glowPad;
            this.glossy = glossy;
            fillPaint.setStyle(Paint.Style.FILL);
            fillPaint.setColor(fillColor);
            glowPaint.setStyle(Paint.Style.STROKE);
            rimPaint.setStyle(Paint.Style.STROKE);
            glossPaint.setStyle(Paint.Style.FILL);
        }

        @Override
        protected void onBoundsChange(Rect b) {
            super.onBoundsChange(b);
            int p = outside ? 0 : Math.min(glowPad, Math.min(b.width(), b.height()) / 6);
            inner.set(b.left + p, b.top + p, b.right - p, b.bottom - p);
            clipPath.reset();
            clipPath.addRoundRect(inner, radius, radius, Path.Direction.CW);
            float cx = inner.centerX();
            float cy = inner.centerY();
            int rgb = glowColor & 0x00FFFFFF;
            // Gradiente radial (sweep) suave para o halo externo
            sweepOuter = new SweepGradient(cx, cy,
                    new int[]{
                            (0x52 << 24) | 0xE6FAFF,
                            (0x36 << 24) | rgb,
                            (0x12 << 24) | rgb,
                            (0x28 << 24) | 0x8B7CFF,
                            (0x12 << 24) | rgb,
                            (0x52 << 24) | 0xE6FAFF
                    },
                    new float[]{0f, 0.16f, 0.42f, 0.62f, 0.84f, 1f});
            // Gradiente radial giratorio para a borda luminosa principal
            sweepRim = new SweepGradient(cx, cy,
                    new int[]{
                            0xE8FFFFFF,
                            (0xAA << 24) | rgb,
                            (0x38 << 24) | rgb,
                            (0x78 << 24) | 0x9BB8FF,
                            (0x38 << 24) | rgb,
                            0xE8FFFFFF
                    },
                    new float[]{0f, 0.14f, 0.40f, 0.60f, 0.82f, 1f});
            if (glossy && inner.height() > 2) {
                glossRect.set(inner.left, inner.top, inner.right, inner.top + inner.height() * 0.5f);
                glossPaint.setShader(new LinearGradient(0, glossRect.top, 0, glossRect.bottom,
                        0x38FFFFFF, 0x04FFFFFF, Shader.TileMode.CLAMP));
            }
        }

        @Override
        public boolean setVisible(boolean visible, boolean restart) {
            boolean changed = super.setVisible(visible, restart);
            if (!visible) {
                unscheduleSelf(tick);
            } else {
                invalidateSelf();
            }
            return changed;
        }

        @Override
        public void draw(Canvas canvas) {
            long now = SystemClock.uptimeMillis();
            float angle = ((now % PERIOD_MS) / (float) PERIOD_MS) * 360f;
            float cx = inner.centerX();
            float cy = inner.centerY();

            // Halo externo difuso mais sutil + brilho radial giratorio
            if (sweepOuter != null) {
                rotMatrix.setRotate(angle, cx, cy);
                sweepOuter.setLocalMatrix(rotMatrix);
                glowPaint.setShader(sweepOuter);
                float[] spreads = {glowPad * 0.90f, glowPad * 0.55f, glowPad * 0.26f};
                float[] widths = {glowPad * 0.65f, glowPad * 0.45f, glowPad * 0.28f};
                int[] layerAlphas = {85, 140, 210};
                for (int i = 0; i < spreads.length; i++) {
                    glowPaint.setAlpha(layerAlphas[i]);
                    glowPaint.setStrokeWidth(Math.max(1.2f, widths[i]));
                    float sp = spreads[i];
                    ring.set(inner.left - sp * 0.5f, inner.top - sp * 0.5f,
                            inner.right + sp * 0.5f, inner.bottom + sp * 0.5f);
                    float rr = radius + sp * 0.38f;
                    canvas.drawRoundRect(ring, rr, rr, glowPaint);
                }
                glowPaint.setShader(null);
            }

            if (Color.alpha(fillPaint.getColor()) > 0) {
                canvas.drawRoundRect(inner, radius, radius, fillPaint);
                if (glossy && inner.height() > 2) {
                    int save = canvas.save();
                    canvas.clipPath(clipPath);
                    canvas.drawRect(glossRect, glossPaint);
                    canvas.restoreToCount(save);
                }
            }

            // Borda fina luminosa com ponto de brilho girando em volta do cursor
            if (sweepRim != null) {
                rotMatrix.setRotate(angle, cx, cy);
                sweepRim.setLocalMatrix(rotMatrix);
                rimPaint.setShader(sweepRim);
                rimPaint.setStrokeWidth(Math.max(1.8f, glowPad * 0.30f));
                canvas.drawRoundRect(inner, radius, radius, rimPaint);
                rimPaint.setShader(null);
            }

            if (isVisible()) {
                unscheduleSelf(tick);
                scheduleSelf(tick, now + 16L);
            }
        }

        @Override
        public void setAlpha(int alpha) {
            fillPaint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter cf) {
            fillPaint.setColorFilter(cf);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    // ---------- Icones vetoriais modernos Y2K / Frutiger Aero para o dock ----------

    private static final class AeroIconDrawable extends Drawable {
        private final int type;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private boolean active;

        AeroIconDrawable(int type) {
            this.type = type;
        }

        @Override
        public boolean isStateful() {
            return true;
        }

        @Override
        protected boolean onStateChange(int[] state) {
            boolean want = false;
            for (int s : state) {
                if (s == android.R.attr.state_selected
                        || s == android.R.attr.state_pressed
                        || s == android.R.attr.state_focused) {
                    want = true;
                    break;
                }
            }
            if (active != want) {
                active = want;
                invalidateSelf();
                return true;
            }
            return false;
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            float size = Math.min(b.width(), b.height());
            if (size <= 2f) return;
            float cx = b.exactCenterX();
            float cy = b.exactCenterY();
            float r = size * 0.42f;

            // Outer Glow suave por tras do icone quando ativo (sem caixa)
            if (active) {
                glowPaint.setShader(new RadialGradient(cx, cy, size * 0.62f,
                        new int[]{0x755CE1FF, 0x263898FF, 0x00000000},
                        new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
                canvas.drawCircle(cx, cy, size * 0.62f, glowPaint);
                glowPaint.setShader(null);
            }

            // Gradiente Aero metalico/vidro no icone
            if (active) {
                paint.setShader(new LinearGradient(cx, cy - r, cx, cy + r,
                        0xFFFFFFFF, 0xFF9EE8FF, Shader.TileMode.CLAMP));
            } else {
                paint.setShader(new LinearGradient(cx, cy - r, cx, cy + r,
                        0x99DCEBFF, 0x667FA4CC, Shader.TileMode.CLAMP));
            }

            if (type == ICON_HOME) {
                drawHome(canvas, cx, cy, r);
            } else if (type == ICON_TASKS) {
                drawTasks(canvas, cx, cy, r);
            } else {
                drawGear(canvas, cx, cy, r);
            }
            paint.setShader(null);
        }

        private void drawHome(Canvas cv, float cx, float cy, float r) {
            // Telhado + corpo arredondado moderno (estilo Y2K/Aero)
            Path roof = new Path();
            roof.moveTo(cx, cy - r * 0.98f);
            roof.lineTo(cx + r * 0.98f, cy - r * 0.05f);
            roof.lineTo(cx + r * 0.72f, cy - r * 0.05f);
            roof.lineTo(cx + r * 0.72f, cy + r * 0.88f);
            roof.lineTo(cx + r * 0.24f, cy + r * 0.88f);
            roof.lineTo(cx + r * 0.24f, cy + r * 0.28f);
            roof.lineTo(cx - r * 0.24f, cy + r * 0.28f);
            roof.lineTo(cx - r * 0.24f, cy + r * 0.88f);
            roof.lineTo(cx - r * 0.72f, cy + r * 0.88f);
            roof.lineTo(cx - r * 0.72f, cy - r * 0.05f);
            roof.lineTo(cx - r * 0.98f, cy - r * 0.05f);
            roof.close();
            paint.setStyle(Paint.Style.FILL);
            cv.drawPath(roof, paint);

            // Brilho especular suave no topo do telhado
            if (active) {
                sheenPaint.setStyle(Paint.Style.STROKE);
                sheenPaint.setStrokeWidth(Math.max(1.5f, r * 0.14f));
                sheenPaint.setColor(0x99FFFFFF);
                cv.drawLine(cx - r * 0.45f, cy - r * 0.48f, cx, cy - r * 0.86f, sheenPaint);
            }
        }

        private void drawTasks(Canvas cv, float cx, float cy, float r) {
            float sw = Math.max(2f, r * 0.22f);
            float rad = r * 0.22f;
            // Quadrado de tras (canto superior direito)
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(sw);
            RectF back = new RectF(cx - r * 0.22f, cy - r * 0.85f, cx + r * 0.85f, cy + r * 0.22f);
            cv.drawRoundRect(back, rad, rad, paint);

            // Quadrado da frente (canto inferior esquerdo, vidro preenchido suave + borda)
            RectF front = new RectF(cx - r * 0.85f, cy - r * 0.22f, cx + r * 0.22f, cy + r * 0.85f);
            sheenPaint.setStyle(Paint.Style.FILL);
            sheenPaint.setColor(active ? 0x557BE6FF : 0x268BB4D9);
            cv.drawRoundRect(front, rad, rad, sheenPaint);
            cv.drawRoundRect(front, rad, rad, paint);
        }

        private void drawGear(Canvas cv, float cx, float cy, float r) {
            paint.setStyle(Paint.Style.FILL);
            // 8 dentes suaves ao redor
            float toothW = r * 0.34f;
            float toothH = r * 0.32f;
            for (int i = 0; i < 8; i++) {
                cv.save();
                cv.rotate(i * 45f, cx, cy);
                RectF t = new RectF(cx - toothW * 0.5f, cy - r * 0.98f, cx + toothW * 0.5f, cy - r * 0.98f + toothH);
                cv.drawRoundRect(t, toothW * 0.3f, toothW * 0.3f, paint);
                cv.restore();
            }
            // Anel central da engrenagem
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(r * 0.36f);
            cv.drawCircle(cx, cy, r * 0.54f, paint);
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

    // ---------- Dialogos (vidro escuro translucido moderno) ----------

    private static LinearLayout panel(Context c) {
        LinearLayout p = vbox(c);
        p.setBackground(new GlassBoxDrawable(GLASS_BG_STRONG, 0x607CC8FF, dp(c, 1.5f), dp(c, 16), true, false));
        int pad = dp(c, 14);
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
            w.setLayout(Math.min(dp(a, 400), (int) (screenW * 0.92f)), WRAP);
        }
        return d;
    }

    public static void menu(Activity a, String title, String[] items, IntConsumer cb) {
        LinearLayout box = panel(a);
        if (title != null) {
            TextView t = text(a, title, 10, C0);
            t.setTypeface(fontBold);
            box.addView(t, margins(lp(MATCH, WRAP), a, 2, 0, 2, 10));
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
        box.addView(text(a, msg, 9.5f, C0), margins(lp(MATCH, WRAP), a, 2, 0, 2, 14));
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
        TextView t = text(a, title, 10, C0);
        t.setTypeface(fontBold);
        box.addView(t, margins(lp(MATCH, WRAP), a, 2, 0, 2, 10));
        ScrollView sv = new ScrollView(a);
        TextView msg = text(a, body, 8, C1);
        sv.addView(msg);
        box.addView(sv, lp(MATCH, dp(a, 240)));
        final Dialog[] d = new Dialog[1];
        TextView ok = button(a, "OK", v -> d[0].dismiss());
        box.addView(ok, margins(lp(MATCH, WRAP), a, 0, 12, 0, 0));
        d[0] = dialog(a, box);
        d[0].show();
        ok.requestFocus();
    }
}
