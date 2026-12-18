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
    // Paleta Y2K Frutiger Aero / Dreamcast & Wii Crystal (Mockup 1)
    public static final int C0 = 0xFF223144; // Grafite-azulado escuro (texto principal nitido no fundo claro)
    public static final int C1 = 0xFF566C84; // Ardosia suave (texto secundario / legendas)
    public static final int C2 = 0xFFE8F3FA; // Perola-gelo fosco (paineis / superficies)
    public static final int C3 = 0xFFF5FAFD; // Branco-gelo luminoso (fundo base)

    // Tokens Frutiger Aero Crystal
    public static final int GLASS_BG = 0xCCF5FAFE;
    public static final int GLASS_BG_STRONG = 0xF4F7FBFF;
    public static final int GLASS_STROKE = 0xF0FFFFFF;
    public static final int GLOW_CYAN = 0xFF38B6FF;
    public static final int GLOW_WHITE = 0xFFFFFFFF;
    public static final int AERO_BLUE_TOP = 0xFF4AC6FF;
    public static final int AERO_BLUE_BOT = 0xFF1A84EA;

    public static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    public static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    public static Typeface font;
    public static Typeface fontBold;
    public static volatile boolean animationsEnabled = true;
    private static volatile boolean lightTheme = true;
    private static final int TAG_TEXT_ROLE = 0x54484F52; // "THOR"
    private static final int TAG_DIVIDER = 0x54484F53;
    private static final int TAG_BTN_TEXT = 0x54484F54;
    private static final int ROLE_PRIMARY = 1;
    private static final int ROLE_SECONDARY = 2;
    private static final int ROLE_ACCENT = 3;
    private static final int ROLE_GOLD = 4;
    private static final int ROLE_CHEVRON = 5;

    public static boolean isLightTheme() {
        return lightTheme;
    }

    public static void setCurrentTheme(String themeId) {
        lightTheme = !"black".equals(themeId);
    }

    public static int themePrimaryText() {
        return lightTheme ? 0xFF223144 : 0xFFF0F6FF;
    }

    public static int themeSecondaryText() {
        return lightTheme ? 0xFF566C84 : 0xFFA4BEDB;
    }

    public static int themeAccentText() {
        return lightTheme ? 0xFF1472D0 : 0xFF7ED8FF;
    }

    public static int themeGoldText() {
        return lightTheme ? 0xFFC47A00 : 0xFFFFD66B;
    }

    public static int themeChevronText() {
        return lightTheme ? 0xAA3A78B8 : 0xAA7ED8FF;
    }

    public static void markToggleText(TextView tv) {
        if (tv != null) {
            tv.setTag(TAG_BTN_TEXT, 2);
            tv.setTextColor(toggleText());
        }
    }

    /**
     * Aplica a paleta clara ou escura (Noturno) em todas as superficies de vidro, textos,
     * divisores, botoes, switches, sliders e icones da arvore de views.
     */
    public static void applyThemeContrast(View root) {
        if (root == null) return;
        applyThemeContrastWalk(root, false);
    }

    private static void applyThemeContrastWalk(View v, boolean insideCard) {
        Drawable bg = v.getBackground();
        boolean isCard = insideCard
                || bg instanceof GlassBoxDrawable
                || bg instanceof GlowBoxDrawable
                || (bg instanceof StateListDrawable && v instanceof TextView);

        if (Boolean.TRUE.equals(v.getTag(TAG_DIVIDER))) {
            v.setBackgroundColor(lightTheme ? 0x225A7088 : 0x2C88C4F0);
        } else if (v instanceof android.widget.SeekBar) {
            android.widget.SeekBar sb = (android.widget.SeekBar) v;
            sb.setProgressTintList(ColorStateList.valueOf(lightTheme ? 0xFF289EFF : 0xFF58C6FF));
            sb.setProgressBackgroundTintList(ColorStateList.valueOf(lightTheme ? 0x3A5B7B9C : 0x4488B8E8));
            sb.setThumbTintList(ColorStateList.valueOf(lightTheme ? 0xFF1A84EA : 0xFF8CD8FF));
        } else if (v instanceof android.widget.EditText) {
            android.widget.EditText ed = (android.widget.EditText) v;
            ed.setTextColor(themePrimaryText());
            ed.setHintTextColor(lightTheme ? 0x99566C84 : 0x8896B4D8);
        } else if (v instanceof TextView) {
            TextView tv = (TextView) v;
            Object btnTag = tv.getTag(TAG_BTN_TEXT);
            if (btnTag instanceof Integer) {
                int bt = (Integer) btnTag;
                tv.setTextColor(bt == 2 ? toggleText() : buttonText());
            } else {
                Object tag = tv.getTag(TAG_TEXT_ROLE);
                int role;
                if (tag instanceof Integer) {
                    role = (Integer) tag;
                } else {
                    int cur = tv.getCurrentTextColor();
                    if (cur == 0xFFC47A00 || cur == 0xFFFFD66B) role = ROLE_GOLD;
                    else if (cur == 0xAA3A78B8 || cur == 0xAA7ED8FF) role = ROLE_CHEVRON;
                    else if (cur == 0xFF8CD8FF || cur == 0xFF9BE2FF || cur == 0xFF9EE8FF || cur == 0xFF7ED8FF
                            || cur == 0xFF0D4A9E || cur == 0xFF1472D0) role = ROLE_ACCENT;
                    else if (cur == C1 || cur == 0xFFA4BEDB || cur == 0xFFD0E2F8 || cur == 0xFFD6E6FA
                            || cur == 0xFF2D3B50 || cur == 0xFF5A7088) role = ROLE_SECONDARY;
                    else role = ROLE_PRIMARY;
                    tv.setTag(TAG_TEXT_ROLE, role);
                }
                if (role == ROLE_GOLD) tv.setTextColor(themeGoldText());
                else if (role == ROLE_CHEVRON) tv.setTextColor(themeChevronText());
                else if (role == ROLE_ACCENT) tv.setTextColor(themeAccentText());
                else if (role == ROLE_SECONDARY) tv.setTextColor(themeSecondaryText());
                else tv.setTextColor(themePrimaryText());

                if (!lightTheme && !isCard) {
                    tv.setShadowLayer(3.2f, 0f, 1.0f, 0x7A000000);
                } else {
                    tv.setShadowLayer(0f, 0f, 0f, 0);
                }
            }
        }

        if (bg != null) bg.invalidateSelf();
        v.invalidate();

        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                applyThemeContrastWalk(vg.getChildAt(i), isCard);
            }
        }
    }

    public static void init(Context c) {
        UiSound.init(c);
        animationsEnabled = Prefs.getBool(c, Prefs.UI_ANIMATIONS, true);
        if (font != null) return;
        try {
            // Fonte elegante com estetica Y2K (Exo 2 em peso Medium e Bold)
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                font = new Typeface.Builder(c.getAssets(), "fonts/exo2.ttf")
                        .setFontVariationSettings("'wght' 500")
                        .build();
                fontBold = new Typeface.Builder(c.getAssets(), "fonts/exo2.ttf")
                        .setFontVariationSettings("'wght' 700")
                        .build();
            } else {
                font = Typeface.createFromAsset(c.getAssets(), "fonts/exo2.ttf");
                fontBold = Typeface.create(font, Typeface.BOLD);
            }
        } catch (Throwable t) {
            font = Typeface.create("sans-serif-medium", Typeface.NORMAL);
            fontBold = Typeface.create("sans-serif", Typeface.BOLD);
        }
    }

    public static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics()));
    }

    /**
     * Desenha uma mini-bolha realista composta APENAS por iluminacao (sem linha de contorno dura):
     * - Sombras radiais translucidas dando volume esferico
     * - 2 pontos de brilho em cada diagonal no canto (um maior e um menor)
     * - Luz de rebatimento suave + reflexo azul opcional no lado direito (para a bolha do titulo Home)
     */
    public static void drawMiniBubble(Canvas cv, float cx, float cy, float r, int alpha, boolean rightBlueBounce) {
        if (r <= 1f || alpha <= 2) return;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        float aMul = alpha / 255f;

        // 1) Sombra radial interna muito suave (define o volume da bolha sem linha constante)
        int rimShadeA = Math.round(52 * aMul);
        int midShadeA = Math.round(16 * aMul);
        p.setShader(new RadialGradient(cx - r * 0.14f, cy - r * 0.14f, r * 1.04f,
                new int[]{0x00FFFFFF, (midShadeA << 24) | 0x008BB4D6, (rimShadeA << 24) | 0x006490B8, (Math.round(74 * aMul) << 24) | 0x00FFFFFF},
                new float[]{0f, 0.56f, 0.86f, 1f}, Shader.TileMode.CLAMP));
        cv.drawCircle(cx, cy, r, p);

        // 2) Diagonal superior-esquerda: ponto de brilho MAIOR + ponto MENOR logo ao lado
        int hiBigA = Math.round(235 * aMul);
        int hiSmallA = Math.round(185 * aMul);
        p.setShader(new RadialGradient(cx - r * 0.36f, cy - r * 0.38f, r * 0.36f,
                new int[]{(hiBigA << 24) | 0x00FFFFFF, (Math.round(90 * aMul) << 24) | 0x00FFFFFF, 0x00FFFFFF},
                new float[]{0f, 0.48f, 1f}, Shader.TileMode.CLAMP));
        cv.drawCircle(cx - r * 0.36f, cy - r * 0.38f, r * 0.36f, p);

        p.setShader(new RadialGradient(cx - r * 0.16f, cy - r * 0.56f, r * 0.16f,
                new int[]{(hiSmallA << 24) | 0x00FFFFFF, 0x00FFFFFF},
                new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        cv.drawCircle(cx - r * 0.16f, cy - r * 0.56f, r * 0.16f, p);

        // 3) Diagonal inferior-direita: ponto de brilho MAIOR + ponto MENOR (luz atravessando a bolha)
        int loBigA = Math.round(160 * aMul);
        int loSmallA = Math.round(115 * aMul);
        p.setShader(new RadialGradient(cx + r * 0.34f, cy + r * 0.36f, r * 0.30f,
                new int[]{(loBigA << 24) | 0x00FFFFFF, (Math.round(52 * aMul) << 24) | 0x00D6F0FF, 0x00FFFFFF},
                new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP));
        cv.drawCircle(cx + r * 0.34f, cy + r * 0.36f, r * 0.30f, p);

        p.setShader(new RadialGradient(cx + r * 0.16f, cy + r * 0.54f, r * 0.14f,
                new int[]{(loSmallA << 24) | 0x00FFFFFF, 0x00FFFFFF},
                new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        cv.drawCircle(cx + r * 0.16f, cy + r * 0.54f, r * 0.14f, p);

        // 4) Luz de rebatimento sutil na curvatura inferior-esquerda (realismo optico)
        int bounceA = Math.round(72 * aMul);
        p.setShader(new RadialGradient(cx - r * 0.44f, cy + r * 0.42f, r * 0.42f,
                new int[]{(bounceA << 24) | 0x00E8F6FF, 0x00E8F6FF},
                new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        cv.drawCircle(cx - r * 0.44f, cy + r * 0.42f, r * 0.42f, p);

        // 5) Reflexo de luz azul integrado na curvatura direita da bolha do titulo "Home" (centro quase branco!)
        if (rightBlueBounce) {
            int saveB = cv.save();
            Path bClip = new Path();
            bClip.addCircle(cx, cy, r, Path.Direction.CW);
            cv.clipPath(bClip);
            int coreA = Math.round(185 * aMul);
            int blueA = Math.round(88 * aMul);
            p.setShader(new RadialGradient(cx + r * 0.54f, cy + r * 0.06f, r * 0.44f,
                    new int[]{(coreA << 24) | 0x00EFFAFF, (blueA << 24) | 0x0058CCFF, 0x0058CCFF},
                    new float[]{0f, 0.42f, 1f}, Shader.TileMode.CLAMP));
            cv.drawCircle(cx + r * 0.54f, cy + r * 0.06f, r * 0.44f, p);
            cv.restoreToCount(saveB);
        }
        p.setShader(null);
    }

    /** Fundo escuro atmosferico difuso com pontos de cor sutis (PS5 / Aero). */
    public static Drawable ambientBg() {
        return new AmbientAeroDrawable();
    }

    /** Liga ou desliga as animacoes continuas (ondas, flutuacao de orbe, brilho giratorio do cursor). */
    public static void setAnimationsEnabled(Context c, boolean enabled) {
        animationsEnabled = enabled;
        Prefs.putBool(c, Prefs.UI_ANIMATIONS, enabled);
    }

    /** Liga ou desliga as ondas animadas do fundo (estatico durante o mosaico para economizar recursos). */
    public static void setAmbientWavesEnabled(Drawable d, boolean enabled) {
        if (d instanceof AmbientAeroDrawable) {
            ((AmbientAeroDrawable) d).setWavesEnabled(enabled);
        }
    }

    /** Renderiza um snapshot leve do fundo + ondas no instante atual (usado para difusao/refracao Liquid Glass nos orbes). */
    public static void drawAmbientSnapshot(Drawable d, Canvas cv, int targetW, int targetH) {
        if (d instanceof AmbientAeroDrawable) {
            ((AmbientAeroDrawable) d).drawSnapshot(cv, targetW, targetH);
        }
    }

    public static final String[] THEME_IDS = {"blue", "violet", "black", "yellow", "white", "red", "green"};
    public static final String[] THEME_NAMES = {"Crystal", "Lavanda", "Noturno", "Solar", "Pérola", "Coral", "Menta"};
    public static final int[] THEME_SWATCH = {
            0xFF9AD9F5, 0xFFCDB4FF, 0xFF1B2436, 0xFFFEE599, 0xFFF4F8FC, 0xFFFFB5BA, 0xFFA6EDCA
    };

    /** Aplica uma das 7 cores oficiais do PSP XMB no fundo. */
    public static void setAmbientTheme(Drawable d, String themeId) {
        setCurrentTheme(themeId);
        if (d instanceof AmbientAeroDrawable) {
            ((AmbientAeroDrawable) d).setTheme(themeId);
        }
    }

    /** Aplica um tint radial suave no centro do fundo e nas ondas (0 = cor padrao). */
    public static void setAmbientTint(Drawable d, int color) {
        if (d instanceof AmbientAeroDrawable) {
            ((AmbientAeroDrawable) d).setTintColor(color);
        }
    }

    /** Caixa moderna arredondada em vidro branco fosco Frutiger Aero (Mockup 1). */
    public static Drawable box(Context c, int fill, int stroke, float strokeDp) {
        int r = dp(c, 12);
        int sw = Math.max(1, dp(c, 1f));
        int resolvedFill = fill;
        int resolvedStroke = stroke;
        if (fill == C3 && stroke == C0) {
            resolvedFill = 0xCCF4F9FD;
            resolvedStroke = 0xEEFFFFFF;
        } else if (fill == C2 && stroke == C0) {
            resolvedFill = 0xE6F6FBFF;
            resolvedStroke = 0xEEFFFFFF;
        } else if (fill == C0 && stroke == C0) {
            resolvedFill = 0xD8E4F2FC;
            resolvedStroke = 0xEEFFFFFF;
        }
        return new GlassBoxDrawable(resolvedFill, resolvedStroke, sw, r, false, false);
    }

    /** Pilula branca fosca semi-transparente mais encorpada (Dock inferior e START do Mockup 1). */
    public static Drawable frostedPillBg(Context c) {
        return new GlassBoxDrawable(0xC4F8FCFF, 0xF0FFFFFF, Math.max(1, dp(c, 1.4f)), dp(c, 26), true, false);
    }

    /** Cursor interno deslizante da dock inferior (pilula azul-gelo cristalina suave). */
    public static Drawable dockSelectionPillBg(Context c) {
        return new GlassBoxDrawable(0xD8D4EBFC, 0xF4FFFFFF, Math.max(1, dp(c, 1.2f)), dp(c, 20), true, false);
    }

    /** Botao em formato de vidro branco fosco Aero com azul cristalino no foco/selecao. */
    public static StateListDrawable buttonBg(Context c) {
        int r = dp(c, 11);
        int glowPad = dp(c, 3);
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_pressed},
                new GlowBoxDrawable(0xEE1A84EA, GLOW_WHITE, r, glowPad, true));
        s.addState(new int[]{android.R.attr.state_focused},
                new GlowBoxDrawable(0xE02696F2, GLOW_CYAN, r, glowPad, true));
        s.addState(new int[]{android.R.attr.state_selected},
                new GlassBoxDrawable(0xE0228EEB, 0x99FFFFFF, Math.max(1, dp(c, 1f)), r, true, false));
        s.addState(new int[]{},
                new GlassBoxDrawable(0xCCF4F9FD, 0xE6FFFFFF, Math.max(1, dp(c, 1f)), r, true, false));
        return s;
    }

    /** Cartao branco fosco cristalino com Outer Glow azul-celeste quando focado. */
    public static StateListDrawable cardBg(Context c) {
        int r = dp(c, 12);
        int glowPad = dp(c, 3);
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_pressed},
                new GlowBoxDrawable(0xE6DCEFFB, GLOW_CYAN, r, glowPad, true));
        s.addState(new int[]{android.R.attr.state_focused},
                new GlowBoxDrawable(0xEBF2F9FF, GLOW_CYAN, r, glowPad, true));
        s.addState(new int[]{},
                new GlassBoxDrawable(0xCCF5FAFE, 0xEEFFFFFF, Math.max(1, dp(c, 1f)), r, true, false));
        return s;
    }

    /** Fundo de card branco fosco limpo (estetica Frutiger Aero do Mockup 1). */
    public static Drawable filledCardBg(Context c, int radiusDp) {
        return new GlassBoxDrawable(0xCCF5FAFE, 0xEEFFFFFF, Math.max(1, dp(c, 1f)), dp(c, radiusDp), true, false);
    }

    /** Tile branco fosco compacto com Outer Glow celeste quando focado. */
    public static StateListDrawable filledTileBg(Context c, int radiusDp) {
        int r = dp(c, radiusDp);
        int glowPad = dp(c, 3);
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_pressed},
                new GlowBoxDrawable(0xE6D8ECFC, GLOW_CYAN, r, glowPad, true));
        s.addState(new int[]{android.R.attr.state_focused},
                new GlowBoxDrawable(0xEBF2F9FF, GLOW_CYAN, r, glowPad, true));
        s.addState(new int[]{},
                new GlassBoxDrawable(0xCCF4F9FD, 0xE6FFFFFF, Math.max(1, dp(c, 1f)), r, true, false));
        return s;
    }

    /** Recorta qualquer View/ImageView com cantos arredondados reais (clipToOutline). */
    public static void roundClip(View v, int radiusDp) {
        final float r = dp(v.getContext(), radiusDp);
        v.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override
            public void getOutline(View view, android.graphics.Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), r);
            }
        });
        v.setClipToOutline(true);
    }

    /** Sem caixa quando nao selecionado; apenas Outer Glow luminoso ao focar/selecionar. */
    public static StateListDrawable outerGlowOnlyBg(Context c, int radiusDp) {
        int r = dp(c, radiusDp);
        int glowPad = dp(c, 6);
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_pressed},
                new GlowBoxDrawable(0x00000000, GLOW_WHITE, r, glowPad, false));
        s.addState(new int[]{android.R.attr.state_focused},
                new GlowBoxDrawable(0x00000000, GLOW_CYAN, r, glowPad, false));
        s.addState(new int[]{android.R.attr.state_selected},
                new GlowBoxDrawable(0x00000000, GLOW_CYAN, r, glowPad, false));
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
                new int[]{0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF, lightTheme ? C0 : 0xFFEAF4FF});
    }

    /** Fundo para botoes toggle: vidro branco fosco quando desligado, azul Frutiger Aero brilhante quando ligado. */
    public static StateListDrawable toggleBg(Context c) {
        int r = dp(c, 12);
        int glowPad = dp(c, 4);
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_selected, android.R.attr.state_focused},
                new GlowBoxDrawable(0xEE1A84EA, GLOW_WHITE, r, glowPad, true));
        s.addState(new int[]{android.R.attr.state_selected},
                new GlassBoxDrawable(0xE0228EEB, 0x99FFFFFF, Math.max(1, dp(c, 1f)), r, true, false));
        s.addState(new int[]{android.R.attr.state_pressed},
                new GlowBoxDrawable(0xE02696F2, GLOW_WHITE, r, glowPad, true));
        s.addState(new int[]{android.R.attr.state_focused},
                new GlowBoxDrawable(0xEBF2F9FF, GLOW_CYAN, r, glowPad, true));
        s.addState(new int[]{},
                new GlassBoxDrawable(0xCCF4F9FD, 0xE6FFFFFF, Math.max(1, dp(c, 1f)), r, true, false));
        return s;
    }

    public static ColorStateList toggleText() {
        return new ColorStateList(
                new int[][]{
                        {android.R.attr.state_selected},
                        {android.R.attr.state_pressed},
                        {android.R.attr.state_focused},
                        {}},
                new int[]{0xFFFFFFFF, 0xFFFFFFFF, lightTheme ? C0 : 0xFFFFFFFF, lightTheme ? C1 : 0xFF9EBAD8});
    }

    public static TextView text(Context c, CharSequence s, float sp, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        // Escala proporcional para sans-serif moderno (antes usava fonte pixel larga)
        float scaledSp = sp <= 12f ? sp * 1.32f : sp * 1.15f;
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, scaledSp);
        int resolved = color;
        int role = ROLE_PRIMARY;
        if (color == 0xFFC47A00 || color == 0xFFFFD66B) {
            role = ROLE_GOLD;
            resolved = themeGoldText();
        } else if (color == 0xAA3A78B8 || color == 0xAA7ED8FF) {
            role = ROLE_CHEVRON;
            resolved = themeChevronText();
        } else if (color == 0xFF1472D0 || color == 0xFF7ED8FF || color == 0xFF8CD8FF || color == 0xFF9EE8FF) {
            role = ROLE_ACCENT;
            resolved = themeAccentText();
        } else if (color == C1 || color == 0xFFA4BEDB) {
            role = ROLE_SECONDARY;
            resolved = themeSecondaryText();
        } else if (color == C0 || color == 0xFF31465E || color == 0xFFF0F6FF || color == 0xFFF4F8FF) {
            role = ROLE_PRIMARY;
            resolved = themePrimaryText();
        }
        t.setTag(TAG_TEXT_ROLE, role);
        t.setTextColor(resolved);
        t.setTypeface(font);
        t.setIncludeFontPadding(false);
        t.setLineSpacing(0f, 1.25f);
        return t;
    }

    public static TextView button(Context c, CharSequence label, View.OnClickListener l) {
        TextView t = text(c, label, 8.8f, C0);
        t.setTag(TAG_BTN_TEXT, 1);
        t.setTextColor(buttonText());
        t.setBackground(buttonBg(c));
        t.setGravity(Gravity.CENTER);
        int ph = dp(c, 10);
        int pv = dp(c, 7);
        t.setPadding(ph, pv, ph, pv);
        t.setFocusable(true);
        t.setClickable(true);
        if (l != null) {
            t.setOnClickListener(v -> {
                UiSound.select();
                l.onClick(v);
            });
        }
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
        TextView t = text(c, title, 9.5f, 0xFF1472D0);
        t.setTypeface(fontBold);
        t.setLetterSpacing(0.08f);
        t.setBackground(filledCardBg(c, 8));
        int ph = dp(c, 10);
        int pv = dp(c, 6);
        t.setPadding(ph, pv, ph, pv);
        return t;
    }

    /** Cabecalho limpo de categoria nas Configuracoes (Frutiger Aero claro). */
    public static TextView settingsHeader(Context c, String title) {
        TextView t = text(c, title, 8.2f, 0xFF1472D0);
        t.setTypeface(fontBold);
        t.setLetterSpacing(0.10f);
        t.setPadding(dp(c, 8), dp(c, 10), dp(c, 8), dp(c, 4));
        return t;
    }

    /** Cartao branco fosco cristalino que agrupa as opcoes de uma categoria. */
    public static LinearLayout settingsGroup(Context c) {
        LinearLayout g = vbox(c);
        g.setBackground(filledCardBg(c, 14));
        g.setClipChildren(false);
        g.setClipToPadding(false);
        int ph = dp(c, 6);
        int pv = dp(c, 4);
        g.setPadding(ph, pv, ph, pv);
        return g;
    }

    /** Divisor fino entre itens dentro de um settingsGroup. */
    public static View settingsDivider(Context c) {
        View d = new View(c);
        d.setTag(TAG_DIVIDER, Boolean.TRUE);
        d.setBackgroundColor(lightTheme ? 0x225A7088 : 0x2C88C4F0);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, Math.max(1, dp(c, 1f)));
        lp.setMargins(dp(c, 10), dp(c, 2), dp(c, 10), dp(c, 2));
        d.setLayoutParams(lp);
        return d;
    }

    /** Linha clicavel com titulo, subtitulo opcional e chevron '>' (estilo iOS/Android). */
    public static LinearLayout actionRow(Context c, String title, String subtitle, View.OnClickListener l) {
        LinearLayout row = hbox(c);
        row.setBackground(outerGlowOnlyBg(c, 10));
        row.setFocusable(true);
        row.setClickable(true);
        row.setPadding(dp(c, 12), dp(c, 10), dp(c, 12), dp(c, 10));

        LinearLayout texts = vbox(c);
        TextView tvTitle = text(c, title, 9f, C0);
        tvTitle.setTypeface(fontBold);
        texts.addView(tvTitle, lp(MATCH, WRAP));
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView tvSub = text(c, subtitle, 7.2f, C1);
            texts.addView(tvSub, margins(lp(MATCH, WRAP), c, 0, 2, 0, 0));
        }
        row.addView(texts, lpw(1f));

        TextView chev = text(c, "›", 13f, 0xAA3A78B8);
        row.addView(chev, margins(lp(WRAP, WRAP), c, 8, 0, 0, 0));

        if (l != null) {
            row.setOnClickListener(v -> {
                UiSound.select();
                l.onClick(v);
            });
        }
        return row;
    }

    /** Linha de configuracao com chave deslizante (Switch estilo iOS/Android na estetica Aero). */
    public static final class SwitchRow {
        public final LinearLayout view;
        public final TextView titleView;
        public final TextView subtitleView;
        private final AeroSwitchView sw;

        SwitchRow(Context c, String title, String subtitle, Runnable onToggle) {
            view = hbox(c);
            view.setBackground(outerGlowOnlyBg(c, 10));
            view.setFocusable(true);
            view.setClickable(true);
            view.setPadding(dp(c, 12), dp(c, 10), dp(c, 12), dp(c, 10));

            LinearLayout texts = vbox(c);
            titleView = text(c, title, 9f, C0);
            titleView.setTypeface(fontBold);
            texts.addView(titleView, lp(MATCH, WRAP));

            subtitleView = text(c, subtitle != null ? subtitle : "", 7.2f, C1);
            subtitleView.setSingleLine(true);
            subtitleView.setEllipsize(android.text.TextUtils.TruncateAt.END);
            subtitleView.setVisibility((subtitle != null && !subtitle.isEmpty()) ? View.VISIBLE : View.GONE);
            texts.addView(subtitleView, margins(lp(MATCH, WRAP), c, 0, 2, 0, 0));
            view.addView(texts, lpw(1f));

            sw = new AeroSwitchView(c);
            view.addView(sw, margins(new LinearLayout.LayoutParams(dp(c, 46), dp(c, 26)), c, 10, 0, 0, 0));

            if (onToggle != null) {
                view.setOnClickListener(v -> {
                    UiSound.select();
                    onToggle.run();
                });
            }
        }

        public void setChecked(boolean checked) {
            sw.setChecked(checked, true);
            view.setSelected(false);
        }

        public void setCheckedImmediate(boolean checked) {
            sw.setChecked(checked, false);
        }

        public void setSubtitle(CharSequence sub) {
            if (sub == null || sub.length() == 0) {
                subtitleView.setVisibility(View.GONE);
            } else {
                subtitleView.setText(sub);
                subtitleView.setVisibility(View.VISIBLE);
            }
        }

        public void setOnLongClickListener(View.OnLongClickListener l) {
            view.setOnLongClickListener(l);
        }
    }

    public static SwitchRow switchRow(Context c, String title, String subtitle, Runnable onToggle) {
        return new SwitchRow(c, title, subtitle, onToggle);
    }

    /** Tile compacto (para grids de 3 colunas) com nome abreviado + chave deslizante Aero. */
    public static SwitchRow compactSwitchTile(Context c, String label, Runnable onToggle) {
        SwitchRow sr = new SwitchRow(c, label, null, onToggle);
        sr.view.setBackground(filledTileBg(c, 10));
        sr.view.setPadding(dp(c, 8), dp(c, 8), dp(c, 8), dp(c, 8));
        sr.titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        sr.titleView.setSingleLine(true);
        sr.titleView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        ViewGroup.LayoutParams swLp = sr.sw.getLayoutParams();
        if (swLp instanceof LinearLayout.LayoutParams) {
            swLp.width = dp(c, 36);
            swLp.height = dp(c, 21);
            ((LinearLayout.LayoutParams) swLp).setMargins(dp(c, 4), 0, 0, 0);
            sr.sw.setLayoutParams(swLp);
        }
        return sr;
    }

    private static final class AeroSwitchView extends View {
        private final Paint trackFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint trackGloss = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint trackStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint thumbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint thumbShadow = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF trackRect = new RectF();
        private final Path trackClip = new Path();
        private Shader onGrad, glossGrad;
        private boolean checked;
        private float pos = 0f;
        private android.animation.ValueAnimator anim;

        AeroSwitchView(Context c) {
            super(c);
            trackFill.setStyle(Paint.Style.FILL);
            trackGloss.setStyle(Paint.Style.FILL);
            trackStroke.setStyle(Paint.Style.STROKE);
            trackStroke.setStrokeWidth(Math.max(1.2f, dp(c, 1f)));
            thumbPaint.setStyle(Paint.Style.FILL);
            thumbShadow.setStyle(Paint.Style.FILL);
            thumbShadow.setColor(0x40000000);
        }

        void setChecked(boolean next, boolean animate) {
            if (checked == next && (anim == null || !anim.isRunning())) return;
            checked = next;
            float target = next ? 1f : 0f;
            if (anim != null) anim.cancel();
            if (animate && animationsEnabled && isAttachedToWindow()) {
                anim = android.animation.ValueAnimator.ofFloat(pos, target);
                anim.setDuration(160L);
                anim.setInterpolator(new android.view.animation.DecelerateInterpolator(2f));
                anim.addUpdateListener(a -> {
                    pos = (float) a.getAnimatedValue();
                    invalidate();
                });
                anim.start();
            } else {
                pos = target;
                invalidate();
            }
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            float pad = trackStroke.getStrokeWidth();
            trackRect.set(pad, pad, w - pad, h - pad);
            float r = trackRect.height() * 0.5f;
            trackClip.reset();
            trackClip.addRoundRect(trackRect, r, r, Path.Direction.CW);
            onGrad = new LinearGradient(0, trackRect.top, 0, trackRect.bottom,
                    AERO_BLUE_TOP, AERO_BLUE_BOT, Shader.TileMode.CLAMP);
            glossGrad = new LinearGradient(0, trackRect.top, 0, trackRect.top + trackRect.height() * 0.52f,
                    0x44FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float r = trackRect.height() * 0.5f;
            // Base desligada (vidro gelo no tema claro, vidro escuro no Noturno)
            trackFill.setShader(null);
            trackFill.setColor(lightTheme ? 0x5596B0CA : 0x771E3556);
            canvas.drawRoundRect(trackRect, r, r, trackFill);

            // Overlay ligada com alpha proporcional a pos (transicao suave)
            if (pos > 0.01f && onGrad != null) {
                trackFill.setShader(onGrad);
                trackFill.setAlpha(Math.round(pos * 255));
                canvas.drawRoundRect(trackRect, r, r, trackFill);
                trackFill.setShader(null);
                trackFill.setAlpha(255);
            }

            // Brilho superior Aero dentro da trilha
            if (glossGrad != null) {
                int save = canvas.save();
                canvas.clipPath(trackClip);
                trackGloss.setShader(glossGrad);
                canvas.drawRect(trackRect.left, trackRect.top, trackRect.right,
                        trackRect.top + trackRect.height() * 0.52f, trackGloss);
                canvas.restoreToCount(save);
            }

            // Borda da trilha
            trackStroke.setColor(pos > 0.5f ? 0x889EE8FF : (lightTheme ? 0x3CFFFFFF : 0x4480B8E8));
            canvas.drawRoundRect(trackRect, r, r, trackStroke);

            // Bolinha (thumb) deslizante
            float margin = trackRect.height() * 0.14f;
            float thumbR = (trackRect.height() * 0.5f) - margin;
            float leftCx = trackRect.left + margin + thumbR;
            float rightCx = trackRect.right - margin - thumbR;
            float cx = leftCx + (rightCx - leftCx) * pos;
            float cy = trackRect.centerY();

            canvas.drawCircle(cx, cy + 1.5f, thumbR, thumbShadow);
            thumbPaint.setColor(pos > 0.5f ? 0xFFFFFFFF : (lightTheme ? 0xFFD4E2F4 : 0xFFC8DCF2));
            canvas.drawCircle(cx, cy, thumbR, thumbPaint);
        }
    }

    public static final int ICON_HOME = 0;
    public static final int ICON_CARTRIDGE = 0; // alias
    public static final int ICON_TASKS = 1;
    public static final int ICON_GEAR = 2;
    public static final int ICON_TROPHY = 3;
    public static final int ICON_ANDROID = 4;

    /** Mini-bolha ao lado do titulo "Home": mesma bolha do fundo + reflexo de luz azul adicional no lado direito. */
    public static View miniOrbView(Context c) {
        return new View(c) {
            @Override
            protected void onDraw(Canvas cv) {
                float s = Math.min(getWidth(), getHeight());
                if (s <= 4f) return;
                drawMiniBubble(cv, getWidth() * 0.5f, getHeight() * 0.5f, s * 0.46f, 250, true);
            }
        };
    }

    /** Pilula branca fosca semi-transparente START + engrenagem no canto inferior direito (Mockup 1). */
    public static LinearLayout startConfigsButton(Context c, View.OnClickListener l) {
        LinearLayout wrap = hbox(c);
        wrap.setGravity(Gravity.CENTER_VERTICAL);
        wrap.setBackground(frostedPillBg(c));
        wrap.setFocusable(false);
        wrap.setFocusableInTouchMode(false);
        wrap.setClickable(true);
        wrap.setPadding(dp(c, 15), dp(c, 9), dp(c, 13), dp(c, 9));
        if (l != null) wrap.setOnClickListener(l);

        TextView startTxt = text(c, "START", 8.2f, 0xFF31465E);
        startTxt.setTypeface(fontBold);
        startTxt.setLetterSpacing(0.06f);
        wrap.addView(startTxt, margins(lp(WRAP, WRAP), c, 0, 0, 7, 0));

        ImageView gear = new ImageView(c);
        gear.setImageDrawable(new AeroIconDrawable(ICON_GEAR));
        gear.setScaleType(ImageView.ScaleType.FIT_CENTER);
        wrap.addView(gear, new LinearLayout.LayoutParams(dp(c, 22), dp(c, 22)));
        return wrap;
    }

    /** Icone vetorial do botao START na estetica vidro Aero do app. */
    private static final class StartPillView extends View {
        private final Paint fillP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint strokeP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();

        StartPillView(Context c) {
            super(c);
            fillP.setStyle(Paint.Style.FILL);
            fillP.setColor(0x48FFFFFF);
            strokeP.setStyle(Paint.Style.STROKE);
            strokeP.setStrokeWidth(Math.max(1f, dp(c, 1f)));
            strokeP.setColor(0x88E2F4FF);
            textP.setColor(0xF0FFFFFF);
            textP.setTypeface(fontBold != null ? fontBold : Typeface.DEFAULT_BOLD);
            textP.setTextAlign(Paint.Align.CENTER);
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            float p = strokeP.getStrokeWidth();
            rf.set(p, p, w - p, h - p);
            textP.setTextSize(h * 0.50f);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float rad = rf.height() * 0.5f;
            canvas.drawRoundRect(rf, rad, rad, fillP);
            canvas.drawRoundRect(rf, rad, rad, strokeP);
            Paint.FontMetrics fm = textP.getFontMetrics();
            float cy = rf.centerY() - (fm.ascent + fm.descent) * 0.5f;
            canvas.drawText("START", rf.centerX(), cy, textP);
        }
    }

    /** Contorno suave em formato de plasma com pontas finas para a aba da dock inferior. */
    public static Drawable dockPlasmaBg(Context c) {
        return new DockPlasmaDrawable(c, false);
    }

    /** Somente a barra de plasma inferior com pontas finas (para a mini dock superior). */
    public static Drawable bottomPlasmaLineBg(Context c) {
        return new DockPlasmaDrawable(c, true);
    }

    private static final class DockPlasmaDrawable extends Drawable {
        private final boolean bottomOnly;
        private final Paint fillP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glowP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint coreP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final Path topArc = new Path();
        private final Path botArc = new Path();
        private final float padPx;
        private Shader fillGrad, plasmaOuter, plasmaCore;

        DockPlasmaDrawable(Context c, boolean bottomOnly) {
            this.bottomOnly = bottomOnly;
            this.padPx = dp(c, 3);
            fillP.setStyle(Paint.Style.FILL);
            glowP.setStyle(Paint.Style.FILL);
            coreP.setStyle(Paint.Style.FILL);
        }

        @Override
        protected void onBoundsChange(Rect b) {
            super.onBoundsChange(b);
            float l = b.left + padPx;
            float t = b.top + padPx;
            float r = b.right - padPx;
            float bt = b.bottom - padPx;
            if (r <= l || bt <= t) return;
            rect.set(l, t, r, bt);
            float rad = rect.height() * 0.5f;
            float w = rect.width();

            fillGrad = new LinearGradient(0, t, 0, bt,
                    new int[]{0x38192C52, 0x260C162C},
                    new float[]{0f, 1f}, Shader.TileMode.CLAMP);

            plasmaOuter = new LinearGradient(l, 0, r, 0,
                    new int[]{0x005CE1FF, 0x265CE1FF, 0x489EE8FF, 0x265CE1FF, 0x005CE1FF},
                    new float[]{0f, 0.22f, 0.50f, 0.78f, 1f}, Shader.TileMode.CLAMP);

            plasmaCore = new LinearGradient(l, 0, r, 0,
                    new int[]{0x009EE8FF, 0x558CE0FF, 0x99EEFAFF, 0x558CE0FF, 0x009EE8FF},
                    new float[]{0f, 0.20f, 0.50f, 0.80f, 1f}, Shader.TileMode.CLAMP);

            // Feixe de plasma superior com pontas afinadas (mais largo no centro, fino nas extremidades)
            float insetX = Math.min(rad * 0.65f, w * 0.14f);
            float x0 = l + insetX;
            float x1 = r - insetX;
            float cx = (x0 + x1) * 0.5f;
            topArc.reset();
            topArc.moveTo(x0, t);
            topArc.quadTo(cx, t - padPx * 0.95f, x1, t);
            topArc.quadTo(cx, t + padPx * 0.55f, x0, t);
            topArc.close();

            // Feixe de plasma inferior mais sutil com pontas afinadas
            botArc.reset();
            botArc.moveTo(x0, bt);
            botArc.quadTo(cx, bt - padPx * 0.35f, x1, bt);
            botArc.quadTo(cx, bt + padPx * 0.75f, x0, bt);
            botArc.close();
        }

        @Override
        public void draw(Canvas canvas) {
            if (rect.isEmpty()) return;
            float rad = rect.height() * 0.5f;
            if (bottomOnly) {
                // Somente o feixe de plasma inferior com pontas afinadas
                glowP.setStyle(Paint.Style.FILL);
                glowP.setShader(plasmaOuter);
                canvas.drawPath(botArc, glowP);
                glowP.setShader(null);

                coreP.setStyle(Paint.Style.STROKE);
                coreP.setStrokeWidth(Math.max(1.1f, padPx * 0.36f));
                coreP.setShader(plasmaCore);
                float insetX = Math.min(rad * 0.65f, rect.width() * 0.14f);
                canvas.drawLine(rect.left + insetX, rect.bottom, rect.right - insetX, rect.bottom, coreP);
                coreP.setShader(null);
                return;
            }
            if (fillGrad != null) {
                fillP.setShader(fillGrad);
                canvas.drawRoundRect(rect, rad, rad, fillP);
                fillP.setShader(null);
            }
            // Contorno fino geral translucido da aba
            glowP.setStyle(Paint.Style.STROKE);
            glowP.setStrokeWidth(Math.max(1f, padPx * 0.45f));
            glowP.setShader(plasmaOuter);
            canvas.drawRoundRect(rect, rad, rad, glowP);

            // Halo plasma difuso superior/inferior afinando nas pontas
            glowP.setStyle(Paint.Style.FILL);
            glowP.setShader(plasmaOuter);
            canvas.drawPath(topArc, glowP);
            canvas.drawPath(botArc, glowP);
            glowP.setShader(null);

            // Nucleo luminoso mais fino no topo da aba
            coreP.setStyle(Paint.Style.STROKE);
            coreP.setStrokeWidth(Math.max(1.1f, padPx * 0.38f));
            coreP.setShader(plasmaCore);
            canvas.drawLine(rect.left + rad * 0.65f, rect.top, rect.right - rad * 0.65f, rect.top, coreP);
            coreP.setShader(null);
        }

        @Override
        public void setAlpha(int alpha) {
            fillP.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter cf) {
            fillP.setColorFilter(cf);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    /** Botao da dock inferior (o destaque de selecao agora desliza suavemente por tras dos icones!). */
    public static ImageView dockButton(Context c, int iconType, View.OnClickListener l) {
        ImageView iv = new ImageView(c);
        iv.setBackground(null);
        iv.setImageDrawable(new AeroIconDrawable(iconType));
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int ph = dp(c, 14);
        int pv = dp(c, 7);
        iv.setPadding(ph, pv, ph, pv);
        iv.setFocusable(false);
        iv.setFocusableInTouchMode(false);
        iv.setClickable(true);
        if (l != null) iv.setOnClickListener(l);
        return iv;
    }

    /** Botao vetorial L / R estilo ombro (bumper) na estetica vidro Aero do frontend. */
    public static View shoulderButton(Context c, String label, boolean isRight, View.OnClickListener l) {
        ShoulderButtonView v = new ShoulderButtonView(c, label, isRight);
        v.setFocusable(false);
        v.setFocusableInTouchMode(false);
        v.setClickable(true);
        if (l != null) v.setOnClickListener(l);
        return v;
    }

    private static final class ShoulderButtonView extends View {
        private final String label;
        private final boolean isRight;
        private final Paint fillP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glossP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint strokeP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path shape = new Path();
        private final RectF rect = new RectF();
        private final float[] radii = new float[8];

        ShoulderButtonView(Context c, String label, boolean isRight) {
            super(c);
            this.label = label;
            this.isRight = isRight;
            fillP.setStyle(Paint.Style.FILL);
            glossP.setStyle(Paint.Style.FILL);
            strokeP.setStyle(Paint.Style.STROKE);
            strokeP.setStrokeWidth(Math.max(1.2f, dp(c, 1.1f)));
            strokeP.setColor(0x55A8E4FF);
            textP.setColor(0xE6F4FAFF);
            textP.setTypeface(fontBold != null ? fontBold : Typeface.DEFAULT_BOLD);
            textP.setTextAlign(Paint.Align.CENTER);
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            float pad = strokeP.getStrokeWidth();
            rect.set(pad, pad, w - pad, h - pad);
            float bigR = h * 0.52f;
            float smallR = h * 0.24f;
            // L tem curva de ombro maior no topo-esquerdo; R no topo-direito
            if (!isRight) {
                radii[0] = bigR;   radii[1] = bigR;     // top-left
                radii[2] = smallR; radii[3] = smallR;   // top-right
                radii[4] = smallR; radii[5] = smallR;   // bottom-right
                radii[6] = smallR; radii[7] = smallR;   // bottom-left
            } else {
                radii[0] = smallR; radii[1] = smallR;   // top-left
                radii[2] = bigR;   radii[3] = bigR;     // top-right
                radii[4] = smallR; radii[5] = smallR;   // bottom-right
                radii[6] = smallR; radii[7] = smallR;   // bottom-left
            }
            shape.reset();
            shape.addRoundRect(rect, radii, Path.Direction.CW);
            fillP.setShader(new LinearGradient(0, rect.top, 0, rect.bottom,
                    0x581E345C, 0x440D1A33, Shader.TileMode.CLAMP));
            glossP.setShader(new LinearGradient(0, rect.top, 0, rect.top + rect.height() * 0.55f,
                    0x30FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
            textP.setTextSize(h * 0.52f);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            canvas.drawPath(shape, fillP);
            int save = canvas.save();
            canvas.clipPath(shape);
            canvas.drawRect(rect.left, rect.top, rect.right, rect.top + rect.height() * 0.55f, glossP);
            canvas.restoreToCount(save);
            canvas.drawPath(shape, strokeP);
            Paint.FontMetrics fm = textP.getFontMetrics();
            float cy = rect.centerY() - (fm.ascent + fm.descent) * 0.5f;
            canvas.drawText(label, rect.centerX(), cy, textP);
        }
    }

    public static void toast(Context c, CharSequence s) {
        try {
            Toast.makeText(c, s, Toast.LENGTH_SHORT).show();
        } catch (Throwable ignored) {
        }
    }

    /**
     * Envolve um RecyclerView/mosaico aplicando mascara real de transparencia (DST_OUT) nas bordas
     * superior e inferior — dissolve suavemente as capas atras dos docks sem pintar sombreado escuro!
     */
    public static android.widget.FrameLayout fadingEdgesWrap(Context c, View child, int topFadeDp, int bottomFadeDp) {
        FadingEdgeLayout wrap = new FadingEdgeLayout(c, 0, dp(c, topFadeDp), 0, dp(c, bottomFadeDp));
        wrap.addView(child, new android.widget.FrameLayout.LayoutParams(MATCH, MATCH));
        return wrap;
    }

    /** Envolve um carrossel horizontal aplicando mascara real de transparencia (DST_OUT) nas laterais. */
    public static android.widget.FrameLayout horizontalFadingEdgesWrap(Context c, View child, int sideFadeDp) {
        int s = dp(c, sideFadeDp);
        FadingEdgeLayout wrap = new FadingEdgeLayout(c, s, 0, s, 0);
        wrap.addView(child, new android.widget.FrameLayout.LayoutParams(MATCH, MATCH));
        return wrap;
    }

    private static final class FadingEdgeLayout extends android.widget.FrameLayout {
        private final int leftPx, topPx, rightPx, botPx;
        private final Paint maskPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private Shader leftShader, topShader, rightShader, botShader;
        private int lastW, lastH;
        private int effLeft, effRight;

        FadingEdgeLayout(Context c, int leftPx, int topPx, int rightPx, int botPx) {
            super(c);
            this.leftPx = leftPx;
            this.topPx = topPx;
            this.rightPx = rightPx;
            this.botPx = botPx;
            setClipChildren(false);
            setWillNotDraw(false);
            maskPaint.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_OUT));
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            lastW = w;
            lastH = h;
            if (topPx > 0) {
                topShader = new LinearGradient(0, 0, 0, topPx,
                        new int[]{0xFF000000, 0xCC000000, 0x00000000},
                        new float[]{0f, 0.42f, 1f}, Shader.TileMode.CLAMP);
            }
            if (botPx > 0 && h > botPx) {
                botShader = new LinearGradient(0, h - botPx, 0, h,
                        new int[]{0x00000000, 0xCC000000, 0xFF000000},
                        new float[]{0f, 0.58f, 1f}, Shader.TileMode.CLAMP);
            }
            effLeft = Math.min(leftPx, Math.round(w * 0.16f));
            effRight = Math.min(rightPx, Math.round(w * 0.16f));
            if (effLeft > 0) {
                leftShader = new LinearGradient(0, 0, effLeft, 0,
                        new int[]{0xFF000000, 0xB8000000, 0x00000000},
                        new float[]{0f, 0.42f, 1f}, Shader.TileMode.CLAMP);
            } else {
                leftShader = null;
            }
            if (effRight > 0 && w > effRight) {
                rightShader = new LinearGradient(w - effRight, 0, w, 0,
                        new int[]{0x00000000, 0xB8000000, 0xFF000000},
                        new float[]{0f, 0.58f, 1f}, Shader.TileMode.CLAMP);
            } else {
                rightShader = null;
            }
        }

        @Override
        protected void dispatchDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) {
                super.dispatchDraw(canvas);
                return;
            }
            if (w != lastW || h != lastH) onSizeChanged(w, h, lastW, lastH);
            int save = canvas.saveLayer(0, 0, w, h, null);
            super.dispatchDraw(canvas);
            if (topShader != null) {
                maskPaint.setShader(topShader);
                canvas.drawRect(0, 0, w, topPx, maskPaint);
            }
            if (botShader != null) {
                maskPaint.setShader(botShader);
                canvas.drawRect(0, h - botPx, w, h, maskPaint);
            }
            if (leftShader != null) {
                maskPaint.setShader(leftShader);
                canvas.drawRect(0, 0, effLeft, h, maskPaint);
            }
            if (rightShader != null) {
                maskPaint.setShader(rightShader);
                canvas.drawRect(w - effRight, 0, w, h, maskPaint);
            }
            maskPaint.setShader(null);
            canvas.restoreToCount(save);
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
        private Shader tintRadial, tintWaveGrad0, tintWaveGrad1;
        // Cores ativas do tema para as 2 ondas em malha de vertices estilo PSP XMB / Zneko
        private int waveLightRgb = 0x6ED4FF;
        private int waveMidRgb = 0x1B76F2;
        private int waveDarkRgb = 0x082E8A;
        private static final int WAVE_STEPS = 44;
        private final float[] waveVerts = new float[(WAVE_STEPS + 1) * 2 * 2];
        private final int[] waveCols = new int[(WAVE_STEPS + 1) * 2];
        private final float[] waveTopY = new float[WAVE_STEPS + 1];
        private final float[] waveDepth = new float[WAVE_STEPS + 1];
        private int lastW, lastH;
        private String themeId = "blue";
        private boolean wavesEnabled = true;
        private int fromTintColor = 0, toTintColor = 0, curTintColor = 0, cachedTintRgb = -1;
        private float fromTintAlpha = 0f, toTintAlpha = 0f, curTintAlpha = 0f;
        private long tintAnimStartMs = 0L;
        private static final long TINT_FADE_MS = 650L;
        private final Runnable tick = this::invalidateSelf;

        AmbientAeroDrawable() {
            waveFill.setStyle(Paint.Style.FILL);
            waveCrest.setStyle(Paint.Style.STROKE);
            waveCrest.setStrokeCap(Paint.Cap.ROUND);
        }

        void setWavesEnabled(boolean enabled) {
            if (this.wavesEnabled == enabled) return;
            this.wavesEnabled = enabled;
            if (!enabled) unscheduleSelf(tick);
            invalidateSelf();
        }

        void setTheme(String id) {
            String next = (id == null || id.isEmpty()) ? "blue" : id;
            if (next.equals(this.themeId)) return;
            this.themeId = next;
            if (lastW > 0 && lastH > 0) rebuildThemeShaders(lastW, lastH);
            invalidateSelf();
        }

        private void rebuildThemeShaders(int w, int h) {
            // Fundo pastel perolado com leves reflexos de cor pela imagem (Mockup 1 Y2K Frutiger Aero)
            int cTopLeft, cMid, cBotRight;
            int refl1, refl2, refl3;
            switch (themeId) {
                case "violet":
                    cTopLeft = 0xFFFAF6FF; cMid = 0xFFE8DDFC; cBotRight = 0xFFD2C0F6;
                    refl1 = 0x42A8E8FF; refl2 = 0x38D6B4FF; refl3 = 0x32FFE4F2;
                    break;
                case "black":
                    cTopLeft = 0xFF0C1424; cMid = 0xFF15243E; cBotRight = 0xFF0A1426;
                    refl1 = 0x265CE1FF; refl2 = 0x2080A8FF; refl3 = 0x1A90D8FF;
                    break;
                case "yellow":
                    cTopLeft = 0xFFFFFDF0; cMid = 0xFFFAF0C4; cBotRight = 0xFFF2DE92;
                    refl1 = 0x48FFFFFF; refl2 = 0x38FFE280; refl3 = 0x2EB8ECFF;
                    break;
                case "white":
                    cTopLeft = 0xFFFFFFFF; cMid = 0xFFF0F5FA; cBotRight = 0xFFDDE8F2;
                    refl1 = 0x48C2ECFF; refl2 = 0x34E2D4FF; refl3 = 0x30FFF2D6;
                    break;
                case "red":
                    cTopLeft = 0xFFFFF6F8; cMid = 0xFFFCE0E6; cBotRight = 0xFFF4C0CC;
                    refl1 = 0x44FFFFFF; refl2 = 0x38FFA8BC; refl3 = 0x2EB8ECFF;
                    break;
                case "green":
                    cTopLeft = 0xFFF4FDF8; cMid = 0xFFD8F5E6; cBotRight = 0xFFB8E8D0;
                    refl1 = 0x44FFFFFF; refl2 = 0x3888E8C0; refl3 = 0x2EB8ECFF;
                    break;
                case "blue":
                default:
                    // Perolado pastel com leves reflexos ciano, lavanda e creme (Mockup 1)
                    cTopLeft = 0xFFF9FCFF; cMid = 0xFFE2F1FA; cBotRight = 0xFFC2E2F4;
                    refl1 = 0x449CE2FF; refl2 = 0x30D8CCFF; refl3 = 0x2CFFF4D8;
                    break;
            }
            baseGrad = new LinearGradient(0f, 0f, w * 0.88f, h,
                    new int[]{cTopLeft, cMid, cBotRight},
                    new float[]{0f, 0.50f, 1f}, Shader.TileMode.CLAMP);
            // Leves reflexos perolados de cor pela imagem
            blob1 = new RadialGradient(w * 0.78f, h * 0.24f, Math.max(w, h) * 0.42f,
                    new int[]{refl1, 0x00FFFFFF},
                    new float[]{0f, 1f}, Shader.TileMode.CLAMP);
            blob2 = new RadialGradient(w * 0.24f, h * 0.42f, Math.max(w, h) * 0.38f,
                    new int[]{refl2, 0x00FFFFFF},
                    new float[]{0f, 1f}, Shader.TileMode.CLAMP);
            blob3 = new RadialGradient(w * 0.62f, h * 0.78f, Math.max(w, h) * 0.40f,
                    new int[]{refl3, 0x00FFFFFF},
                    new float[]{0f, 1f}, Shader.TileMode.CLAMP);

            waveLightRgb = cTopLeft & 0x00FFFFFF;
            waveMidRgb = cMid & 0x00FFFFFF;
            waveDarkRgb = cBotRight & 0x00FFFFFF;
        }

        void setTintColor(int color) {
            int rgb = (color == 0) ? 0 : (color & 0x00FFFFFF);
            float targetA = (color == 0) ? 0f : 1f;
            if (rgb == (toTintColor & 0x00FFFFFF) && Math.abs(targetA - toTintAlpha) < 0.01f) return;
            stepTint(SystemClock.uptimeMillis());
            fromTintColor = (curTintAlpha > 0.01f) ? curTintColor : rgb;
            fromTintAlpha = curTintAlpha;
            toTintColor = (color == 0) ? fromTintColor : rgb;
            toTintAlpha = targetA;
            if (!animationsEnabled) {
                curTintColor = toTintColor;
                curTintAlpha = toTintAlpha;
                tintAnimStartMs = 0L;
            } else {
                tintAnimStartMs = SystemClock.uptimeMillis();
            }
            invalidateSelf();
        }

        private boolean stepTint(long now) {
            if (tintAnimStartMs <= 0L) return false;
            float p = Math.min(1f, Math.max(0f, (now - tintAnimStartMs) / (float) TINT_FADE_MS));
            // Smoothstep suave
            float s = p * p * (3f - 2f * p);
            curTintAlpha = fromTintAlpha + (toTintAlpha - fromTintAlpha) * s;
            curTintColor = lerpRgb(fromTintColor, toTintColor, s);
            if (p >= 1f) {
                tintAnimStartMs = 0L;
                curTintAlpha = toTintAlpha;
                curTintColor = toTintColor;
                return false;
            }
            return true;
        }

        private static int lerpRgb(int c1, int c2, float t) {
            int r = Math.round(((c1 >> 16) & 0xFF) + (((c2 >> 16) & 0xFF) - ((c1 >> 16) & 0xFF)) * t);
            int g = Math.round(((c1 >> 8) & 0xFF) + (((c2 >> 8) & 0xFF) - ((c1 >> 8) & 0xFF)) * t);
            int b = Math.round((c1 & 0xFF) + ((c2 & 0xFF) - (c1 & 0xFF)) * t);
            return ((r & 0xFF) << 16) | ((g & 0xFF) << 8) | (b & 0xFF);
        }

        private static int saturateRgb(int rgb, float satBoost) {
            float[] hsv = new float[3];
            Color.colorToHSV(0xFF000000 | (rgb & 0x00FFFFFF), hsv);
            hsv[1] = Math.min(1f, hsv[1] * satBoost + 0.14f);
            hsv[2] = Math.min(1f, Math.max(hsv[2], 0.78f));
            return Color.HSVToColor(hsv) & 0x00FFFFFF;
        }

        private void ensureTintShaders(int rgb, float w, float h) {
            if (rgb == cachedTintRgb && tintWaveGrad0 != null) return;
            cachedTintRgb = rgb;
            int vivid = saturateRgb(rgb, 1.38f);
            int waveTop0 = lerpRgb(0x5CE1FF, vivid, 0.85f);
            int waveMid0 = lerpRgb(0x3898FF, vivid, 0.78f);
            tintWaveGrad0 = new LinearGradient(0, h * 0.28f, 0, h * 0.88f,
                    new int[]{(0x48 << 24) | waveTop0, (0x1E << 24) | waveMid0, 0x00000000},
                    new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP);
            int waveTop1 = lerpRgb(0x8B5CF6, vivid, 0.82f);
            int waveMid1 = lerpRgb(0x2563EB, vivid, 0.72f);
            tintWaveGrad1 = new LinearGradient(0, h * 0.32f, 0, h * 0.92f,
                    new int[]{(0x3E << 24) | waveTop1, (0x18 << 24) | waveMid1, 0x00000000},
                    new float[]{0f, 0.50f, 1f}, Shader.TileMode.CLAMP);
        }

        @Override
        protected void onBoundsChange(Rect b) {
            super.onBoundsChange(b);
            int w = Math.max(1, b.width());
            int h = Math.max(1, b.height());
            lastW = w;
            lastH = h;
            // Paleta oficial do PSP XMB selecionada (inclui shaders das 2 ondas)
            rebuildThemeShaders(w, h);
            cachedTintRgb = -1;
            tintRadial = null;
        }

        @Override
        public boolean setVisible(boolean visible, boolean restart) {
            boolean changed = super.setVisible(visible, restart);
            if (!visible || !wavesEnabled) unscheduleSelf(tick);
            else invalidateSelf();
            return changed;
        }

        /**
         * Desenha uma faixa de onda estilo PSP XMB / Zneko usando malha de triangulos (drawVertices):
         * o degrade acompanha CADA PONTO da curva (sem linha cristalina artificial), nascendo na cor
         * clara do fundo no topo da onda e se misturando suavemente na parte escura do fundo ate sumir.
         */
        private void drawPspWaveSheet(Canvas cv, float w, float h, float baseY, float amp1, float amp2,
                                      float freq1, float freq2, float phase1, float phase2,
                                      float depthBase, float depthAmp, float depthPhase,
                                      float topAlphaMul) {
            float dx = w / WAVE_STEPS;
            for (int i = 0; i <= WAVE_STEPS; i++) {
                float nx = i / (float) WAVE_STEPS;
                waveTopY[i] = baseY
                        + (float) Math.sin(nx * freq1 + phase1) * amp1
                        + (float) Math.sin(nx * freq2 + phase2) * amp2;
                // Espessura organica tipo fita de seda PSP (alarga nos arcos e afina nos cruzamentos)
                waveDepth[i] = depthBase + (float) Math.sin(nx * (freq1 * 0.85f) + depthPhase) * depthAmp;
            }

            int cCrest = lerpRgb(waveLightRgb, 0xFFFFFF, 0.16f);
            int cUpper = lerpRgb(waveLightRgb, waveMidRgb, 0.42f);
            int cLower = lerpRgb(waveMidRgb, waveDarkRgb, 0.65f);

            int aTop = Math.min(255, Math.round(212 * topAlphaMul));
            int aMid1 = Math.min(255, Math.round(145 * topAlphaMul));
            int aMid2 = Math.min(255, Math.round(62 * topAlphaMul));

            // 4 faixas empilhadas seguindo a curva exata (0: feather anti-alias acima, 1: crista->medio, 2: medio->escuro, 3: escuro->transparente)
            float[] f0 = {-0.015f, 0.0f, 0.20f, 0.52f};
            float[] f1 = {0.0f, 0.20f, 0.52f, 1.0f};
            int[] col0 = {0x00000000 | cCrest, (aTop << 24) | cCrest, (aMid1 << 24) | cUpper, (aMid2 << 24) | cLower};
            int[] col1 = {(aTop << 24) | cCrest, (aMid1 << 24) | cUpper, (aMid2 << 24) | cLower, 0x00000000 | waveDarkRgb};

            waveFill.setShader(null);
            waveFill.setColor(0xFFFFFFFF);
            int vCount = (WAVE_STEPS + 1) * 2;
            for (int band = 0; band < 4; band++) {
                float k0 = f0[band];
                float k1 = f1[band];
                int c0 = col0[band];
                int c1 = col1[band];
                int vi = 0;
                int ci = 0;
                for (int i = 0; i <= WAVE_STEPS; i++) {
                    float x = i * dx;
                    float yt = waveTopY[i];
                    float dp = waveDepth[i];
                    waveVerts[vi++] = x;
                    waveVerts[vi++] = yt + dp * k0;
                    waveCols[ci++] = c0;

                    waveVerts[vi++] = x;
                    waveVerts[vi++] = yt + dp * k1;
                    waveCols[ci++] = c1;
                }
                cv.drawVertices(Canvas.VertexMode.TRIANGLE_STRIP, vCount * 2,
                        waveVerts, 0, null, 0, waveCols, 0, null, 0, 0, waveFill);
            }
        }

        void drawSnapshot(Canvas canvas, int targetW, int targetH) {
            if (lastW <= 0 || lastH <= 0 || targetW <= 0 || targetH <= 0) return;
            int save = canvas.save();
            canvas.scale(targetW / (float) lastW, targetH / (float) lastH);
            drawLayers(canvas, lastW, lastH, SystemClock.uptimeMillis(), false);
            canvas.restoreToCount(save);
        }

        private final RectF orbitRect = new RectF();
        private final Path ringPath = new Path();
        private final Paint orbitPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bubblePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint flarePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        /** Mini-bolha de cristal realista composta apenas por iluminacao. */
        private void drawCrystalBubble(Canvas cv, float cx, float cy, float r) {
            drawMiniBubble(cv, cx, cy, r * 1.15f, lightTheme ? 240 : 215, false);
        }

        /**
         * Desenha um anel eliptico em perspectiva 3D real no espelho d'agua:
         * parte de tras (longe) bem fina e mais transparente; parte da frente (perto) mais espessa e luminosa.
         */
        private void drawPerspectiveWaterRing(Canvas cv, float cx, float cy, float rx, float ry,
                                              float thickFront, int rgb, int maxAlpha) {
            if (maxAlpha <= 2 || rx <= 2f || ry <= 2f) return;
            float thickBack = thickFront * 0.22f;
            float thickSide = thickFront * 0.58f;
            ringPath.reset();
            ringPath.setFillType(Path.FillType.EVEN_ODD);
            // Elipse externa (estende mais para frente na base)
            orbitRect.set(cx - rx - thickSide * 0.5f, cy - ry - thickBack * 0.5f,
                    cx + rx + thickSide * 0.5f, cy + ry + thickFront * 0.65f);
            ringPath.addOval(orbitRect, Path.Direction.CW);
            // Elipse interna (recorta mais fino atras e mais grosso na frente)
            orbitRect.set(cx - rx + thickSide * 0.5f, cy - ry + thickBack * 0.5f,
                    cx + rx - thickSide * 0.5f, cy + ry - thickFront * 0.35f);
            ringPath.addOval(orbitRect, Path.Direction.CW);

            int backA = Math.round(maxAlpha * 0.28f);
            int midA = Math.round(maxAlpha * 0.65f);
            orbitPaint.setStyle(Paint.Style.FILL);
            orbitPaint.setShader(new LinearGradient(0f, cy - ry, 0f, cy + ry + thickFront,
                    new int[]{(backA << 24) | rgb, (midA << 24) | rgb, (maxAlpha << 24) | rgb},
                    new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP));
            cv.drawPath(ringPath, orbitPaint);
            orbitPaint.setShader(null);
        }

        /** Efeito Lens Flare fiel ao Mockup 1 (nucleo nitido + cruz fina 4 pontas + diagonais sutis + halo difuso). */
        private void drawSubtleLensFlare(Canvas cv, float cx, float cy, float radius, float alphaScale) {
            int coreA = Math.min(255, Math.round(168 * alphaScale));
            int haloA = Math.min(255, Math.round(54 * alphaScale));
            int rayA = Math.min(255, Math.round(118 * alphaScale));
            int diagA = Math.min(255, Math.round(62 * alphaScale));

            // Halo difuso externo + nucleo luminoso nitido
            flarePaint.setStyle(Paint.Style.FILL);
            flarePaint.setShader(new RadialGradient(cx, cy, radius * 0.48f,
                    new int[]{(coreA << 24) | 0x00FFFFFF, (haloA << 24) | 0x00D8F4FF, 0x00FFFFFF},
                    new float[]{0f, 0.28f, 1f}, Shader.TileMode.CLAMP));
            cv.drawCircle(cx, cy, radius * 0.48f, flarePaint);

            // Cruz principal fina (horizontal + vertical)
            flarePaint.setStyle(Paint.Style.STROKE);
            flarePaint.setStrokeWidth(Math.max(1.3f, radius * 0.016f));
            flarePaint.setShader(new LinearGradient(cx - radius, cy, cx + radius, cy,
                    new int[]{0x00FFFFFF, (rayA << 24) | 0x00FFFFFF, 0x00FFFFFF},
                    new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
            cv.drawLine(cx - radius, cy, cx + radius, cy, flarePaint);

            flarePaint.setShader(new LinearGradient(cx, cy - radius * 0.78f, cx, cy + radius * 0.78f,
                    new int[]{0x00FFFFFF, (rayA << 24) | 0x00FFFFFF, 0x00FFFFFF},
                    new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
            cv.drawLine(cx, cy - radius * 0.78f, cx, cy + radius * 0.78f, flarePaint);

            // 2 micro-raios diagonais suaves
            float d = radius * 0.42f;
            flarePaint.setStrokeWidth(Math.max(1f, radius * 0.011f));
            flarePaint.setShader(new LinearGradient(cx - d, cy - d, cx + d, cy + d,
                    new int[]{0x00FFFFFF, (diagA << 24) | 0x00FFFFFF, 0x00FFFFFF},
                    new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
            cv.drawLine(cx - d, cy - d, cx + d, cy + d, flarePaint);
            flarePaint.setShader(new LinearGradient(cx - d, cy + d, cx + d, cy - d,
                    new int[]{0x00FFFFFF, (diagA << 24) | 0x00FFFFFF, 0x00FFFFFF},
                    new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
            cv.drawLine(cx - d, cy + d, cx + d, cy - d, flarePaint);
            flarePaint.setShader(null);
        }

        private final Paint rippleBlurPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path horizonPath = new Path();

        /**
         * Desenha um ripple como FAIXA DE LUZ ILUMINADA difusa em perspectiva (nao linha dura!),
         * parte de tras mais fina/suave e parte da frente mais larga/iluminada.
         */
        private void drawLightBandRipple(Canvas cv, float cx, float cy, float rx, float ry,
                                         float bandFront, int rgb, int maxAlpha) {
            if (maxAlpha <= 2 || rx <= 2f || ry <= 2f) return;
            float bandBack = bandFront * 0.28f;
            float bandSide = bandFront * 0.62f;
            ringPath.reset();
            ringPath.setFillType(Path.FillType.EVEN_ODD);
            orbitRect.set(cx - rx - bandSide * 0.5f, cy - ry - bandBack * 0.5f,
                    cx + rx + bandSide * 0.5f, cy + ry + bandFront * 0.65f);
            ringPath.addOval(orbitRect, Path.Direction.CW);
            orbitRect.set(cx - rx + bandSide * 0.5f, cy - ry + bandBack * 0.5f,
                    cx + rx - bandSide * 0.5f, cy + ry - bandFront * 0.35f);
            ringPath.addOval(orbitRect, Path.Direction.CW);

            int backA = Math.round(maxAlpha * 0.22f);
            int midA = Math.round(maxAlpha * 0.62f);
            rippleBlurPaint.setStyle(Paint.Style.FILL);
            rippleBlurPaint.setMaskFilter(new android.graphics.BlurMaskFilter(
                    Math.max(3f, bandFront * 0.45f), android.graphics.BlurMaskFilter.Blur.NORMAL));
            rippleBlurPaint.setShader(new LinearGradient(0f, cy - ry, 0f, cy + ry + bandFront,
                    new int[]{(backA << 24) | rgb, (midA << 24) | rgb, (maxAlpha << 24) | rgb},
                    new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP));
            cv.drawPath(ringPath, rippleBlurPaint);
            rippleBlurPaint.setShader(null);
            rippleBlurPaint.setMaskFilter(null);
        }

        /**
         * Lens flare em 3 etapas solicitado:
         * 1) Pequena esfera branca iluminada com outer glow
         * 2) Esfera maior bem transparente em azul-ciano bem claro a esquerda e mais pra cima
         * 3) Esfera menor bem transparente e amarelada na intersecao com a maior azul
         */
        private void drawThreeStageLensFlare(Canvas cv, float w, float h, float unit) {
            // Etapa 1: pequena esfera branca iluminada com outer glow (mais suave no tema Noturno)
            float x1 = w * 0.84f, y1 = h * 0.24f, r1 = unit * 0.018f;
            flarePaint.setStyle(Paint.Style.FILL);
            flarePaint.setShader(new RadialGradient(x1, y1, r1 * 5.2f,
                    lightTheme
                            ? new int[]{0xE8FFFFFF, 0x52D8F6FF, 0x00FFFFFF}
                            : new int[]{0x86D8F4FF, 0x2E58B8FF, 0x0058B8FF},
                    new float[]{0f, 0.25f, 1f}, Shader.TileMode.CLAMP));
            cv.drawCircle(x1, y1, r1 * 5.2f, flarePaint);
            flarePaint.setShader(null);
            flarePaint.setColor(lightTheme ? 0xF5FFFFFF : 0xA8E4F8FF);
            cv.drawCircle(x1, y1, r1 * 0.55f, flarePaint);

            // Etapa 2: esfera bem transparente azul-ciano bem claro e maior a esquerda e mais pra cima
            float x2 = w * 0.72f, y2 = h * 0.19f, r2 = unit * 0.115f;
            flarePaint.setShader(new RadialGradient(x2, y2, r2,
                    lightTheme
                            ? new int[]{0x2E8EE8FF, 0x1C9EEBFF, 0x009EEBFF}
                            : new int[]{0x1E58C4FF, 0x1248A8FF, 0x0048A8FF},
                    new float[]{0f, 0.68f, 1f}, Shader.TileMode.CLAMP));
            cv.drawCircle(x2, y2, r2, flarePaint);

            // Etapa 3: esfera menor bem transparente e amarelada na intersecao com a maior azul
            float x3 = x2 - r2 * 0.62f, y3 = y2 + r2 * 0.36f, r3 = unit * 0.056f;
            flarePaint.setShader(new RadialGradient(x3, y3, r3,
                    lightTheme
                            ? new int[]{0x32FFF2A8, 0x18FFEE94, 0x00FFEE94}
                            : new int[]{0x1CFFE890, 0x0EFFDE78, 0x00FFDE78},
                    new float[]{0f, 0.65f, 1f}, Shader.TileMode.CLAMP));
            cv.drawCircle(x3, y3, r3, flarePaint);
            flarePaint.setShader(null);
        }

        private void drawLayers(Canvas canvas, int w, int h, long now, boolean scheduleNext) {
            stepTint(now);
            if (baseGrad != null) {
                paint.setShader(baseGrad);
                canvas.drawRect(0, 0, w, h, paint);
            }
            if (blob1 != null) {
                paint.setShader(blob1);
                canvas.drawRect(0, 0, w, h, paint);
            }
            if (blob2 != null) {
                paint.setShader(blob2);
                canvas.drawRect(0, 0, w, h, paint);
            }
            if (blob3 != null) {
                paint.setShader(blob3);
                canvas.drawRect(0, 0, w, h, paint);
            }
            paint.setShader(null);

            if (w > 0 && h > 0) {
                float unit = Math.min(w, h);
                float stageCx = w * 0.50f;
                float stageCy = h * 0.69f;
                int ringRgb = lightTheme ? 0x00FFFFFF : 0x009AD8FF;

                // Limite curvado na parte de tras do espelho d'agua: apenas degrade leve branco semi-transparente que some ao descer
                horizonPath.reset();
                horizonPath.moveTo(0f, h * 0.58f);
                horizonPath.quadTo(w * 0.50f, h * 0.49f, w, h * 0.58f);
                horizonPath.lineTo(w, h);
                horizonPath.lineTo(0f, h);
                horizonPath.close();
                flarePaint.setStyle(Paint.Style.FILL);
                flarePaint.setShader(new LinearGradient(0f, h * 0.50f, 0f, h * 0.86f,
                        new int[]{lightTheme ? 0x52FFFFFF : 0x1A9AD8FF, lightTheme ? 0x20FFFFFF : 0x0A80C8FF, 0x00FFFFFF},
                        new float[]{0f, 0.42f, 1f}, Shader.TileMode.CLAMP));
                canvas.drawPath(horizonPath, flarePaint);
                flarePaint.setShader(null);

                // Unica onda circular central em perspectiva (parte de tras menor/mais fina que a da frente)
                drawLightBandRipple(canvas, stageCx, stageCy, w * 0.34f, h * 0.095f,
                        Math.max(5f, h * 0.015f), ringRgb, lightTheme ? 128 : 52);

                // 2 ripples em faixa de luz iluminada saindo da onda circular e sumindo conforme se afastam
                float t = now * 0.00034f; // tempo continuo -> bolhas e ripples NUNCA resetam ao mover o cursor!
                if (wavesEnabled) {
                    for (int i = 0; i < 2; i++) {
                        float p = (t * 0.36f + i * 0.5f) % 1.0f;
                        float env = (float) Math.sin(p * Math.PI);
                        int a = Math.round(env * env * (lightTheme ? 86f : 38f));
                        if (a > 2) {
                            float rx = w * (0.34f + p * 0.24f);
                            float ry = h * (0.095f + p * 0.088f);
                            float band = Math.max(4f, (1f - p * 0.35f) * h * 0.018f);
                            drawLightBandRipple(canvas, stageCx, stageCy, rx, ry, band, ringRgb, a);
                        }
                    }
                }

                // Lens flare em 3 etapas
                drawThreeStageLensFlare(canvas, w, h, unit);

                // 4 mini-bolhas semi-transparentes espalhadas no fundo animadas continuamente (compostas apenas de iluminacao)
                float[][] bubbles = {
                        {0.18f, 0.30f, 0.024f, 0.7f},
                        {0.64f, 0.28f, 0.028f, 2.1f},
                        {0.14f, 0.76f, 0.020f, 3.6f},
                        {0.85f, 0.74f, 0.019f, 5.0f}
                };
                for (float[] b : bubbles) {
                    float bx = w * b[0] + (wavesEnabled ? (float) Math.sin(t * 1.1f + b[3]) * unit * 0.014f : 0f);
                    float by = h * b[1] + (wavesEnabled ? (float) Math.cos(t * 0.85f + b[3]) * unit * 0.018f : 0f);
                    drawMiniBubble(canvas, bx, by, unit * b[2], lightTheme ? 235 : 195, false);
                }

                if (wavesEnabled && scheduleNext && isVisible()) {
                    unscheduleSelf(tick);
                    scheduleSelf(tick, now + 33L);
                }
            }
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            int w = lastW > 0 ? lastW : b.width();
            int h = lastH > 0 ? lastH : b.height();
            drawLayers(canvas, w, h, SystemClock.uptimeMillis(), true);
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
        private final int lightFill, lightStroke, darkFill, darkStroke;
        private final int radius;
        private final boolean glossy;
        private final RectF rect = new RectF();
        private final RectF glossRect = new RectF();
        private final Path clipPath = new Path();
        private Shader lightGloss, darkGloss;

        GlassBoxDrawable(int fillColor, int strokeColor, int strokePx, int radius, boolean glossy, boolean unused) {
            this.radius = radius;
            this.glossy = glossy;
            this.lightFill = fillColor;
            this.lightStroke = strokeColor;
            this.darkFill = resolveDarkGlassFill(fillColor);
            this.darkStroke = resolveDarkGlassStroke(fillColor, strokeColor);
            fillPaint.setStyle(Paint.Style.FILL);
            fillPaint.setColor(fillColor);
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeWidth(strokePx);
            strokePaint.setColor(strokeColor);
            glossPaint.setStyle(Paint.Style.FILL);
        }

        private static int resolveDarkGlassFill(int c) {
            int a = Color.alpha(c);
            if (a == 0) return c;
            int r = Color.red(c), g = Color.green(c), b = Color.blue(c);
            // Mantem botoes azuis/coloridos vibrantes; converte superficies branco-perola para vidro escuro Noturno
            if (r > 195 && g > 205 && b > 215) {
                if (c == 0xD8D4EBFC) return 0xCC1E3E6E; // pill seletora da dock
                if (c == 0xC4F8FCFF) return 0xC4101D34; // dock inferior & START
                if (c == 0xEEF9FCFF) return 0xDC091324; // campo de texto
                if (a >= 238) return 0xF00D182C;        // painel de dialogo
                return 0xB8112039;                      // cards, botoes, tiles
            }
            return c;
        }

        private static int resolveDarkGlassStroke(int fillC, int strokeC) {
            int a = Color.alpha(strokeC);
            if (a == 0) return strokeC;
            int r = Color.red(fillC), g = Color.green(fillC), b = Color.blue(fillC);
            if (r > 195 && g > 205 && b > 215) {
                if (fillC == 0xD8D4EBFC) return 0x787ED8FF;
                if (fillC == 0xC4F8FCFF) return 0x5288C8FF;
                if (fillC == 0xEEF9FCFF) return 0x6658B8F0;
                if (Color.alpha(fillC) >= 238) return 0x587ED8FF;
                return 0x3A88C8FF;
            }
            return strokeC;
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
                lightGloss = new LinearGradient(0, glossRect.top, 0, glossRect.bottom,
                        0x48FFFFFF, 0x05FFFFFF, Shader.TileMode.CLAMP);
                darkGloss = new LinearGradient(0, glossRect.top, 0, glossRect.bottom,
                        0x1EFFFFFF, 0x02FFFFFF, Shader.TileMode.CLAMP);
            }
        }

        @Override
        public void draw(Canvas canvas) {
            fillPaint.setColor(lightTheme ? lightFill : darkFill);
            strokePaint.setColor(lightTheme ? lightStroke : darkStroke);
            canvas.drawRoundRect(rect, radius, radius, fillPaint);
            if (glossy && rect.height() > 2) {
                glossPaint.setShader(lightTheme ? lightGloss : darkGloss);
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
        private final int lightFill, darkFill;
        private final int radius;
        private final int glowPad;
        private final boolean glossy;
        private final RectF inner = new RectF();
        private final RectF ring = new RectF();
        private final RectF glossRect = new RectF();
        private final Path clipPath = new Path();
        private SweepGradient sweepOuter;
        private SweepGradient sweepRim;
        private Shader lightGloss, darkGloss;
        private final Runnable tick = this::invalidateSelf;

        private boolean outside;

        GlowBoxDrawable(int fillColor, int glowColor, int radius, int glowPad, boolean glossy, boolean outside) {
            this(fillColor, glowColor, radius, glowPad, glossy);
            this.outside = outside;
        }

        GlowBoxDrawable(int fillColor, int glowColor, int radius, int glowPad, boolean glossy) {
            this.glowColor = glowColor;
            this.lightFill = fillColor;
            int r = Color.red(fillColor), g = Color.green(fillColor), b = Color.blue(fillColor);
            this.darkFill = (Color.alpha(fillColor) > 0 && r > 195 && g > 205 && b > 215) ? 0xDC1B345A : fillColor;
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
            // Feixe de luz aberto girando em volta do orbe e botoes (sem fechar em circulo completo, mantendo degrade e outer glow)
            sweepOuter = new SweepGradient(cx, cy,
                    new int[]{
                            0x00000000,
                            0x00000000,
                            (0x10 << 24) | rgb,
                            (0x2A << 24) | 0x8B7CFF,
                            (0x4A << 24) | rgb,
                            (0x6E << 24) | 0xE6FAFF,
                            0x00000000
                    },
                    new float[]{0f, 0.42f, 0.50f, 0.66f, 0.82f, 0.93f, 1f});
            // Feixe principal luminoso aberto com cabeca branca liderando e cauda ciano/violeta suave
            sweepRim = new SweepGradient(cx, cy,
                    new int[]{
                            0x00000000,
                            0x00000000,
                            (0x20 << 24) | rgb,
                            (0x7A << 24) | 0x9BB8FF,
                            (0xCE << 24) | rgb,
                            0xF4FFFFFF,
                            0x00000000
                    },
                    new float[]{0f, 0.44f, 0.52f, 0.68f, 0.84f, 0.94f, 1f});
            if (glossy && inner.height() > 2) {
                glossRect.set(inner.left, inner.top, inner.right, inner.top + inner.height() * 0.5f);
                lightGloss = new LinearGradient(0, glossRect.top, 0, glossRect.bottom,
                        0x38FFFFFF, 0x04FFFFFF, Shader.TileMode.CLAMP);
                darkGloss = new LinearGradient(0, glossRect.top, 0, glossRect.bottom,
                        0x1CFFFFFF, 0x02FFFFFF, Shader.TileMode.CLAMP);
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
            float angle = animationsEnabled ? (((now % PERIOD_MS) / (float) PERIOD_MS) * 360f) : 45f;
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

            int activeFill = lightTheme ? lightFill : darkFill;
            if (Color.alpha(activeFill) > 0) {
                fillPaint.setColor(activeFill);
                canvas.drawRoundRect(inner, radius, radius, fillPaint);
                if (glossy && inner.height() > 2) {
                    glossPaint.setShader(lightTheme ? lightGloss : darkGloss);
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

            if (animationsEnabled && isVisible()) {
                unscheduleSelf(tick);
                scheduleSelf(tick, now + 16L);
            } else {
                unscheduleSelf(tick);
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

            // Icones da dock: ardosia profundo/medio no tema claro, gelo luminoso/prata-azul no Noturno
            paint.setShader(null);
            if (lightTheme) {
                paint.setColor(active ? 0xFF2B415A : 0xFF6B819A);
            } else {
                paint.setColor(active ? 0xFFF2F8FF : 0xFF8AA8C8);
            }

            if (type == ICON_HOME) {
                drawHome(canvas, cx, cy, r);
            } else if (type == ICON_TASKS) {
                drawTasks(canvas, cx, cy, r);
            } else if (type == ICON_TROPHY) {
                drawTrophy(canvas, cx, cy, r);
            } else if (type == ICON_ANDROID) {
                drawAndroid(canvas, cx, cy, r);
            } else {
                drawGear(canvas, cx, cy, r);
            }
            paint.setShader(null);
        }

        private void drawHome(Canvas cv, float cx, float cy, float r) {
            // Casinha refeita do zero identica ao Mockup 1 (telhado largo com beirais limpos + porta arredondada)
            float rr = r * 1.08f;
            Path p = new Path();
            p.moveTo(cx, cy - rr * 0.92f);
            p.lineTo(cx + rr * 0.98f, cy - rr * 0.06f);
            p.lineTo(cx + rr * 0.78f, cy - rr * 0.06f);
            p.lineTo(cx + rr * 0.78f, cy + rr * 0.88f);
            p.lineTo(cx + rr * 0.25f, cy + rr * 0.88f);
            p.lineTo(cx + rr * 0.25f, cy + rr * 0.28f);
            p.quadTo(cx + rr * 0.25f, cy + rr * 0.16f, cx + rr * 0.12f, cy + rr * 0.16f);
            p.lineTo(cx - rr * 0.12f, cy + rr * 0.16f);
            p.quadTo(cx - rr * 0.25f, cy + rr * 0.16f, cx - rr * 0.25f, cy + rr * 0.28f);
            p.lineTo(cx - rr * 0.25f, cy + rr * 0.88f);
            p.lineTo(cx - rr * 0.78f, cy + rr * 0.88f);
            p.lineTo(cx - rr * 0.78f, cy - rr * 0.06f);
            p.lineTo(cx - rr * 0.98f, cy - rr * 0.06f);
            p.close();
            paint.setStyle(Paint.Style.FILL);
            cv.drawPath(p, paint);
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
            // Engrenagem refeita do zero identica ao Mockup 1 (8 dentes simetricos + corpo cheio + furo circular vazado)
            float rr = r * 1.08f;
            Rect b = getBounds();
            int layer = cv.saveLayer(b.left, b.top, b.right, b.bottom, null);
            paint.setStyle(Paint.Style.FILL);
            float toothW = rr * 0.34f;
            float toothH = rr * 0.36f;
            for (int i = 0; i < 8; i++) {
                cv.save();
                cv.rotate(i * 45f, cx, cy);
                RectF t = new RectF(cx - toothW * 0.5f, cy - rr * 0.98f, cx + toothW * 0.5f, cy - rr * 0.98f + toothH);
                cv.drawRoundRect(t, toothW * 0.24f, toothW * 0.24f, paint);
                cv.restore();
            }
            cv.drawCircle(cx, cy, rr * 0.72f, paint);
            Paint clearP = new Paint(Paint.ANTI_ALIAS_FLAG);
            clearP.setStyle(Paint.Style.FILL);
            clearP.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR));
            cv.drawCircle(cx, cy, rr * 0.32f, clearP);
            cv.restoreToCount(layer);
        }

        private void drawTrophy(Canvas cv, float cx, float cy, float r) {
            // Trofeu refeito do zero identico ao Mockup 1 (calice elegante + alcas arredondadas + base dupla)
            float rr = r * 1.08f;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeWidth(Math.max(2f, rr * 0.18f));
            RectF leftHandle = new RectF(cx - rr * 0.92f, cy - rr * 0.72f, cx - rr * 0.34f, cy - rr * 0.04f);
            RectF rightHandle = new RectF(cx + rr * 0.34f, cy - rr * 0.72f, cx + rr * 0.92f, cy - rr * 0.04f);
            cv.drawArc(leftHandle, 90f, 180f, false, paint);
            cv.drawArc(rightHandle, -90f, 180f, false, paint);

            paint.setStyle(Paint.Style.FILL);
            Path cup = new Path();
            cup.moveTo(cx - rr * 0.58f, cy - rr * 0.88f);
            cup.lineTo(cx + rr * 0.58f, cy - rr * 0.88f);
            cup.lineTo(cx + rr * 0.52f, cy - rr * 0.14f);
            cup.quadTo(cx + rr * 0.44f, cy + rr * 0.34f, cx, cy + rr * 0.38f);
            cup.quadTo(cx - rr * 0.44f, cy + rr * 0.34f, cx - rr * 0.52f, cy - rr * 0.14f);
            cup.close();
            cv.drawPath(cup, paint);

            // Haste fina + pedestal em 2 niveis
            cv.drawRect(new RectF(cx - rr * 0.13f, cy + rr * 0.30f, cx + rr * 0.13f, cy + rr * 0.68f), paint);
            cv.drawRoundRect(new RectF(cx - rr * 0.42f, cy + rr * 0.60f, cx + rr * 0.42f, cy + rr * 0.76f), rr * 0.08f, rr * 0.08f, paint);
            cv.drawRoundRect(new RectF(cx - rr * 0.56f, cy + rr * 0.72f, cx + rr * 0.56f, cy + rr * 0.92f), rr * 0.10f, rr * 0.10f, paint);
        }

        private void drawAndroid(Canvas cv, float cx, float cy, float r) {
            // Bonequinho Android completo refeito do zero identico ao Mockup 1 (com pescoco fino, bracos e pernas arredondados)
            float rr = r * 1.10f;
            Rect b = getBounds();
            int layer = cv.saveLayer(b.left, b.top, b.right, b.bottom, null);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeWidth(Math.max(1.6f, rr * 0.12f));
            cv.drawLine(cx - rr * 0.22f, cy - rr * 0.66f, cx - rr * 0.42f, cy - rr * 0.94f, paint);
            cv.drawLine(cx + rr * 0.22f, cy - rr * 0.66f, cx + rr * 0.42f, cy - rr * 0.94f, paint);

            paint.setStyle(Paint.Style.FILL);
            // Cabeca semicircular
            RectF head = new RectF(cx - rr * 0.54f, cy - rr * 0.74f, cx + rr * 0.54f, cy + rr * 0.12f);
            cv.drawArc(head, 180f, 180f, true, paint);

            // Corpo separado por um fino espaco do pescoco
            RectF body = new RectF(cx - rr * 0.54f, cy - rr * 0.22f, cx + rr * 0.54f, cy + rr * 0.56f);
            cv.drawRoundRect(body, rr * 0.14f, rr * 0.14f, paint);

            // Bracos laterais arredondados
            float armW = rr * 0.21f;
            float armR = armW * 0.5f;
            cv.drawRoundRect(new RectF(cx - rr * 0.84f, cy - rr * 0.22f, cx - rr * 0.84f + armW, cy + rr * 0.36f), armR, armR, paint);
            cv.drawRoundRect(new RectF(cx + rr * 0.84f - armW, cy - rr * 0.22f, cx + rr * 0.84f, cy + rr * 0.36f), armR, armR, paint);

            // Pernas arredondadas
            float legW = rr * 0.21f;
            float legR = legW * 0.5f;
            cv.drawRoundRect(new RectF(cx - rr * 0.36f, cy + rr * 0.48f, cx - rr * 0.36f + legW, cy + rr * 0.94f), legR, legR, paint);
            cv.drawRoundRect(new RectF(cx + rr * 0.36f - legW, cy + rr * 0.48f, cx + rr * 0.36f, cy + rr * 0.94f), legR, legR, paint);

            // Olhos vazados
            Paint clearP = new Paint(Paint.ANTI_ALIAS_FLAG);
            clearP.setStyle(Paint.Style.FILL);
            clearP.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR));
            cv.drawCircle(cx - rr * 0.22f, cy - rr * 0.47f, rr * 0.078f, clearP);
            cv.drawCircle(cx + rr * 0.22f, cy - rr * 0.47f, rr * 0.078f, clearP);
            cv.restoreToCount(layer);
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

    // ---------- Dialogos (vidro branco fosco Frutiger Aero) ----------

    public static LinearLayout dialogPanel(Context c) {
        LinearLayout p = vbox(c);
        p.setBackground(new GlassBoxDrawable(GLASS_BG_STRONG, 0xF2FFFFFF, Math.max(1, dp(c, 1.4f)), dp(c, 18), true, false));
        p.setClipChildren(false);
        p.setClipToPadding(false);
        int pad = dp(c, 14);
        p.setPadding(pad, pad, pad, pad);
        return p;
    }

    public static android.widget.EditText inputField(Context c, String hint, String value, int inputType) {
        android.widget.EditText ed = new android.widget.EditText(c);
        ed.setHint(hint);
        ed.setText(value != null ? value : "");
        ed.setSingleLine(true);
        ed.setInputType(inputType);
        ed.setTypeface(font);
        ed.setTextColor(themePrimaryText());
        ed.setHintTextColor(lightTheme ? 0x99566C84 : 0x8896B4D8);
        ed.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        ed.setBackground(new GlassBoxDrawable(0xEEF9FCFF, 0x8858A8E0, Math.max(1, dp(c, 1.1f)), dp(c, 11), false, false));
        int ip = dp(c, 10);
        ed.setPadding(ip, dp(c, 9), ip, dp(c, 9));
        return ed;
    }

    public static Dialog createDialog(Activity a, View content) {
        return dialog(a, content);
    }

    private static LinearLayout panel(Context c) {
        return dialogPanel(c);
    }

    private static Dialog dialog(Activity a, View content) {
        applyThemeContrast(content);
        Dialog d = new Dialog(a);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        d.setContentView(content);
        content.getViewTreeObserver().addOnGlobalFocusChangeListener((oldF, newF) -> {
            if (oldF != null && newF != null && newF != oldF) UiSound.move();
        });
        d.setOnCancelListener(di -> UiSound.back());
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
        TextView no = button(a, "NÃO", v -> d[0].dismiss());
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
