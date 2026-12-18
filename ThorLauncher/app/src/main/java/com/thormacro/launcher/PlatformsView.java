package com.thormacro.launcher;

import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.TextUtils;
import android.util.LruCache;

import java.text.Normalizer;
import java.util.Locale;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.LinearSmoothScroller;
import androidx.recyclerview.widget.LinearSnapHelper;
import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.StaggeredGridLayoutManager;
import android.view.animation.DecelerateInterpolator;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Frontend de emulacao no estilo Game Boy:
 * - Nivel 1: Carrossel de Plataformas (consoles)
 * - Nivel 2: Lista de Jogos da plataforma + Capa (boxart) + Sinopse/Ano/Genero + Scraping
 */
final class PlatformsView {
    interface HeaderListener {
        void onHeader(boolean inside, String title, String emu);
    }

    private final LauncherActivity a;
    private final HeaderListener headerListener;
    private final FrameLayout root;

    // ---------- Nivel 1: Carrossel de Plataformas ----------
    private final LinearLayout platPane;
    private final RecyclerView carousel;
    private final LinearLayoutManager carouselLm;
    private final PlatAdapter platAdapter = new PlatAdapter();
    private final LinearLayout emptyBox;
    private final TextView platTitleTxt;
    private final TextView platSubTxt;
    private final List<Platforms.Spec> enabledSpecs = new ArrayList<>();
    private final Map<String, Integer> gameCounts = new HashMap<>();
    private Platforms.Spec pinnedSpec;
    private RomStore.Game pinnedGame;
    private Bitmap pinnedOrbBmp;
    private int cardWidthPx;
    private int centeredPos = 0;
    private boolean touchScrolled;
    private boolean carouselVisible = true;
    private android.animation.ValueAnimator floatAnim;
    private View floatingCard;
    private int floatingPos = -1;
    private float floatAmpY, floatAmpX;
    private final Handler tintHandler = new Handler(Looper.getMainLooper());
    private int lastTintPos = -1;
    private final Runnable applyTintRunnable = this::applyCurrentOrbTint;

    // ---------- Nivel 2: Jogos da Plataforma ----------
    private final FrameLayout gamesPane;
    private final ImageView bgScreenshot;
    private final View bgScrim;
    private final TextView scrapeBanner;
    private final RecyclerView gamesList;
    private final StaggeredGridLayoutManager gamesLm;
    private int gridCols;
    private int colWidthPx;
    private final Map<String, Float> coverRatios = new HashMap<>();
    private final GameAdapter gameAdapter = new GameAdapter();
    private final TextView emptyGamesTxt;
    private final TextView letterBadge;
    private final Handler badgeHandler = new Handler(Looper.getMainLooper());
    private final Runnable hideBadge;
    private final List<RomStore.Game> games = new ArrayList<>();
    private final LruCache<String, Bitmap> cartCache = new LruCache<>(64);
    private final LruCache<String, Bitmap> ssCache = new LruCache<>(12);
    private Platforms.Spec openSpec;
    private int selectedGameIdx = -1;
    private final AtomicBoolean scraping = new AtomicBoolean(false);
    private final AtomicBoolean cancelScrape = new AtomicBoolean(false);

    PlatformsView(LauncherActivity a, HeaderListener headerListener) {
        this.a = a;
        this.headerListener = headerListener;
        root = new FrameLayout(a);

        // ==================== NIVEL 1: CARROSSEL 3D ESFERICO ====================
        platPane = Ui.vbox(a);
        platPane.setBackground(null);
        platPane.setClipChildren(false);
        platPane.setPadding(Ui.dp(a, 4), Ui.dp(a, 2), Ui.dp(a, 4), Ui.dp(a, 2));

        cardWidthPx = Ui.dp(a, 212);
        carousel = new RecyclerView(a) {
            private final android.graphics.Paint occludePaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            private final android.graphics.RectF occludeRect = new android.graphics.RectF();
            private final List<View> zOrder = new ArrayList<>();
            {
                occludePaint.setColor(0xFF000000);
                occludePaint.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_OUT));
            }

            @Override
            protected boolean onRequestFocusInDescendants(int direction, android.graphics.Rect previouslyFocusedRect) {
                RecyclerView.ViewHolder vh = findViewHolderForAdapterPosition(centeredPos);
                if (vh != null && vh.itemView.requestFocus()) return true;
                return super.onRequestFocusInDescendants(direction, previouslyFocusedRect);
            }

            private final android.graphics.Paint reflFadePaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            private final android.graphics.Paint lightSpotPaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            private final android.graphics.Paint iridAnimPaint = new android.graphics.Paint(
                    android.graphics.Paint.ANTI_ALIAS_FLAG | android.graphics.Paint.FILTER_BITMAP_FLAG);
            private final android.graphics.Path orbClipPath = new android.graphics.Path();
            private final android.graphics.RectF iridDst = new android.graphics.RectF();
            private final android.graphics.RectF lightOval = new android.graphics.RectF();
            private final Runnable iridTick = this::invalidate;

            @Override
            protected void dispatchDraw(android.graphics.Canvas canvas) {
                int count = getChildCount();
                if (count == 0) {
                    super.dispatchDraw(canvas);
                    return;
                }
                zOrder.clear();
                for (int i = 0; i < count; i++) {
                    View ch = getChildAt(i);
                    if (ch.getVisibility() == View.VISIBLE && ch.getAlpha() > 0.01f) zOrder.add(ch);
                }
                // Ordena do mais distante (menor Z) para o mais proximo (maior Z, central por ultimo)
                zOrder.sort((v1, v2) -> Float.compare(v1.getZ(), v2.getZ()));

                long drawTime = getDrawingTime();
                float glowInset = Ui.dp(a, 10);

                // 1) Reflexo curto no espelho d'agua + elipse oval fixa no espelho d'agua (cresce/diminui com a flutuacao!)
                float centerX = getWidth() * 0.5f;
                for (int i = 0; i < zOrder.size(); i++) {
                    View ch = zOrder.get(i);
                    if (ch instanceof ViewGroup && ((ViewGroup) ch).getChildCount() > 0) {
                        View card = ((ViewGroup) ch).getChildAt(0);
                        float cx = ch.getLeft() + ch.getTranslationX() + card.getLeft() + card.getWidth() * 0.5f + card.getTranslationX();
                        // Altura base ancorada no espelho d'agua (NAO flutua verticalmente com a bolha!)
                        float baseCy = ch.getTop() + ch.getTranslationY() + card.getTop() + card.getHeight() * 0.5f;
                        float floatDy = card.getTranslationY(); // positivo = bolha mais perto da agua
                        float cy = baseCy + floatDy;
                        float effScale = ch.getScaleX() * card.getScaleX();
                        float orbR = Math.max(1f, (card.getWidth() * 0.5f - glowInset) * effScale);
                        float reflScaleY = 0.44f;
                        float reflTop = baseCy + orbR * 1.06f;
                        float reflH = orbR * 0.46f;
                        float l = (float) Math.floor(cx - orbR * 1.40f);
                        float t = (float) Math.floor(reflTop);
                        float r = (float) Math.ceil(cx + orbR * 1.40f);
                        float b = (float) Math.ceil(reflTop + reflH + 8f);
                        int fSave = canvas.saveLayer(l, t, r, b, null);
                        canvas.save();
                        canvas.translate(0f, reflTop + reflScaleY * (cy + orbR));
                        canvas.scale(1f, -reflScaleY, cx, 0f);
                        drawChild(canvas, ch, drawTime);
                        canvas.restore();
                        reflFadePaint.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN));
                        reflFadePaint.setShader(new android.graphics.LinearGradient(0f, reflTop, 0f, reflTop + reflH,
                                new int[]{0x22000000, 0x0A000000, 0x00000000, 0x00000000},
                                new float[]{0f, 0.42f, 0.85f, 1f}, android.graphics.Shader.TileMode.CLAMP));
                        canvas.drawRect(l - 16f, t - 16f, r + 16f, b + 16f, reflFadePaint);
                        reflFadePaint.setXfermode(null);
                        reflFadePaint.setShader(null);
                        canvas.restoreToCount(fSave);

                        // Elipse oval fixa na altura do espelho d'agua:
                        // - Central mantem tamanho e brilho originais; laterais bem reduzidas e discretas
                        // - Cresce quando a bolha desce (mais perto da agua) e diminui quando sobe!
                        int pos = carousel.getChildAdapterPosition(ch);
                        Platforms.Spec sp = (pos != RecyclerView.NO_POSITION && !isPinnedPos(pos)) ? specAtCarouselPos(pos) : pinnedSpec;
                        int accentRgb = (sp != null ? Platforms.orbAccentColor(sp) : 0xFF8CD8FF) & 0x00FFFFFF;
                        float distNorm = Math.min(1f, Math.abs(cx - centerX) / Math.max(1f, cardWidthPx * 1.15f));
                        float centerWeight = (float) Math.pow(Math.max(0f, 1f - distNorm), 3.8);
                        float sizeWeight = (float) Math.pow(Math.max(0f, 1f - distNorm), 1.8);
                        float prox = 1.0f + (floatDy / Math.max(1f, floatAmpY)) * 0.22f; // 0.78x (alto) .. 1.22x (perto da agua)
                        float spotCy = reflTop + orbR * 0.08f;
                        float spotScale = 0.38f + 0.62f * sizeWeight;
                        float spotRx = orbR * 0.60f * prox * spotScale;
                        float spotRy = Math.max(1.5f, orbR * 0.135f * prox * spotScale);
                        float opMul = ch.getAlpha() * (0.06f + 0.94f * centerWeight) * (0.86f + 0.14f * prox);
                        int aCore = Math.min(255, Math.round(opMul * 165f));
                        int aMid = Math.min(255, Math.round(opMul * 62f));
                        canvas.save();
                        canvas.translate(cx, spotCy);
                        canvas.scale(1f, spotRy / Math.max(1f, spotRx));
                        lightSpotPaint.setShader(new android.graphics.RadialGradient(0f, 0f, spotRx,
                                new int[]{(aCore << 24) | 0x00FFFFFF, (aMid << 24) | accentRgb, 0x00000000},
                                new float[]{0f, 0.48f, 1f}, android.graphics.Shader.TileMode.CLAMP));
                        canvas.drawCircle(0f, 0f, spotRx, lightSpotPaint);
                        lightSpotPaint.setShader(null);
                        canvas.restore();
                    }
                }

                // 2) Bolhas principais ordenadas em Z (sem camada iridescente)
                for (int i = 0; i < zOrder.size(); i++) {
                    drawChild(canvas, zOrder.get(i), drawTime);
                }
            }
        };
        carouselLm = new LinearLayoutManager(a, LinearLayoutManager.HORIZONTAL, false) {
            @Override
            protected void calculateExtraLayoutSpace(@NonNull RecyclerView.State state, @NonNull int[] extraLayoutSpace) {
                int extra = cardWidthPx * 2;
                extraLayoutSpace[0] = extra;
                extraLayoutSpace[1] = extra;
            }
        };
        carousel.setLayoutManager(carouselLm);
        carousel.setAdapter(platAdapter);
        carousel.setClipToPadding(false);
        carousel.setClipChildren(false);
        carousel.setOverScrollMode(View.OVER_SCROLL_NEVER);
        carousel.setItemAnimator(null);
        carousel.setHasFixedSize(true);
        carousel.setItemViewCacheSize(12);
        new LinearSnapHelper().attachToRecyclerView(carousel);

        carousel.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or_, ob) -> {
            int w = r - l;
            int h = b - t;
            if (w <= 0 || h <= 0) return;
            // Tamanho responsivo para 1:1, 4:3, 3:2, 5:3, 16:9, 20:9 e 21:9 (paisagem ou retrato)
            int targetCard = Math.round(Math.min(h * 0.62f, w * 0.44f));
            targetCard = Math.max(Ui.dp(a, 128), Math.min(Ui.dp(a, 230), targetCard));
            if (Math.abs(targetCard - cardWidthPx) > Ui.dp(a, 4)) {
                cardWidthPx = targetCard;
                int side = Math.max(0, (w - cardWidthPx) / 2);
                carousel.setPadding(side, 0, side, 0);
                carousel.post(() -> {
                    platAdapter.notifyDataSetChanged();
                    carouselLm.scrollToPositionWithOffset(centeredPos, 0);
                    carousel.post(this::updateCarouselVisuals);
                });
            } else if (w > cardWidthPx) {
                int side = (w - cardWidthPx) / 2;
                if (carousel.getPaddingLeft() != side) {
                    carousel.setPadding(side, 0, side, 0);
                    carousel.post(this::updateCarouselVisuals);
                }
            }
        });
        carousel.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView rv, int dx, int dy) {
                updateCarouselVisuals();
            }

            @Override
            public void onScrollStateChanged(@NonNull RecyclerView rv, int newState) {
                if (newState == RecyclerView.SCROLL_STATE_DRAGGING) {
                    touchScrolled = true;
                } else if (newState == RecyclerView.SCROLL_STATE_IDLE) {
                    updateCarouselVisuals();
                }
            }
        });

        FrameLayout body = new FrameLayout(a);
        body.setClipChildren(false);
        body.addView(Ui.horizontalFadingEdgesWrap(a, carousel, 48), new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));

        emptyBox = Ui.vbox(a);
        emptyBox.setGravity(Gravity.CENTER);
        emptyBox.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        emptyBox.setOnClickListener(v -> showPlatformsMenu());
        int ep = Ui.dp(a, 16);
        emptyBox.setPadding(ep, ep, ep, ep);
        TextView emptyTxt = Ui.text(a,
                "NENHUMA PLATAFORMA ATIVA.\n\nAperte SELECT (ou toque aqui) para adicionar consoles ou auto-detectar sua pasta de ROMs.",
                8, Ui.C0);
        emptyTxt.setGravity(Gravity.CENTER);
        emptyBox.addView(emptyTxt, Ui.lp(Ui.MATCH, Ui.WRAP));
        body.addView(emptyBox, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));

        // Legenda oculta na estetica limpa Frutiger Aero do Mockup 1
        platTitleTxt = Ui.text(a, "", 10.5f, Ui.C0);
        platTitleTxt.setVisibility(View.GONE);
        platSubTxt = Ui.text(a, "", 7.6f, Ui.C1);
        platSubTxt.setVisibility(View.GONE);

        platPane.addView(body, new LinearLayout.LayoutParams(Ui.MATCH, 0, 1f));
        root.addView(platPane, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));

        // ==================== NIVEL 2: JOGOS DA PLATAFORMA (MOSAICO NSO + CABECALHO FLUTUANTE) ====================
        gamesPane = new FrameLayout(a);
        gamesPane.setBackground(null);
        gamesPane.setClipChildren(false);
        gamesPane.setVisibility(View.GONE);

        // Mantidos invisiveis para preservar o fundo animado de ondas PS3/PSP
        bgScreenshot = new ImageView(a);
        bgScreenshot.setVisibility(View.GONE);
        bgScrim = new View(a);
        bgScrim.setVisibility(View.GONE);

        // Camada 0: Mosaico compacto ocupando toda a tela (passando por baixo do cabecalho semi-transparente)
        FrameLayout gridWrap = new FrameLayout(a);
        gridWrap.setClipChildren(false);
        int widthPx = a.getResources().getDisplayMetrics().widthPixels;
        int widthDp = Math.round(widthPx / a.getResources().getDisplayMetrics().density);
        gridCols = Math.max(3, Math.min(7, widthDp / 108));
        int gp = Ui.dp(a, 1);
        int topPad = Ui.dp(a, 6);
        int botPad = Ui.dp(a, 24);
        colWidthPx = Math.max(Ui.dp(a, 80), (widthPx - gp * 2 - Ui.dp(a, 8)) / gridCols);

        // Mosaico com mascara real de transparencia (DST_OUT) nas bordas superior e inferior (atras das 3 bolinhas e do dock)
        gamesList = new RecyclerView(a);
        gamesLm = new StaggeredGridLayoutManager(gridCols, StaggeredGridLayoutManager.VERTICAL);
        gamesLm.setGapStrategy(StaggeredGridLayoutManager.GAP_HANDLING_NONE);
        gamesList.setLayoutManager(gamesLm);
        gamesList.setAdapter(gameAdapter);
        gamesList.setOverScrollMode(View.OVER_SCROLL_NEVER);
        gamesList.setItemAnimator(null);
        gamesList.setItemViewCacheSize(24);
        gamesList.setPadding(gp, topPad, gp, botPad);
        gamesList.setClipToPadding(false);
        gamesList.setClipChildren(false);
        gamesList.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or_, ob) -> {
            int avail = (r - l) - gamesList.getPaddingLeft() - gamesList.getPaddingRight();
            if (avail <= 0) return;
            float dens = Math.max(0.5f, a.getResources().getDisplayMetrics().density);
            int availDp = Math.round(avail / dens);
            int newCols = Math.max(3, Math.min(7, availDp / 108));
            int cw = avail / Math.max(1, newCols);
            if (newCols != gridCols) {
                gridCols = newCols;
                colWidthPx = Math.max(Ui.dp(a, 64), cw);
                gamesList.post(() -> {
                    gamesLm.setSpanCount(gridCols);
                    gameAdapter.notifyDataSetChanged();
                });
            } else if (cw > Ui.dp(a, 60) && Math.abs(cw - colWidthPx) > 2) {
                colWidthPx = cw;
                gamesList.post(gameAdapter::notifyDataSetChanged);
            }
        });
        gridWrap.addView(Ui.fadingEdgesWrap(a, gamesList, 22, 44), new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));

        emptyGamesTxt = Ui.text(a, "", 8.5f, Ui.C1);
        emptyGamesTxt.setGravity(Gravity.CENTER);
        int ep2 = Ui.dp(a, 16);
        emptyGamesTxt.setPadding(ep2, ep2, ep2, ep2);
        emptyGamesTxt.setVisibility(View.GONE);
        gridWrap.addView(emptyGamesTxt, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));

        letterBadge = Ui.text(a, "", 18, Ui.C0);
        letterBadge.setTypeface(Ui.fontBold);
        letterBadge.setBackground(Ui.box(a, Ui.C2, Ui.C0, 2));
        letterBadge.setGravity(Gravity.CENTER);
        int bp = Ui.dp(a, 14);
        letterBadge.setPadding(bp, bp, bp, bp);
        letterBadge.setVisibility(View.GONE);
        letterBadge.setFocusable(false);
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(Ui.dp(a, 64), Ui.dp(a, 64), Gravity.CENTER);
        gridWrap.addView(letterBadge, blp);
        hideBadge = () -> letterBadge.setVisibility(View.GONE);

        gamesPane.addView(gridWrap, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));

        // Banner discreto de progresso do scraper (fica logo abaixo da linha das 3 bolinhas quando ativo)
        scrapeBanner = Ui.text(a, "", 7.5f, Ui.C0);
        scrapeBanner.setBackground(Ui.box(a, Ui.C2, Ui.C0, 1));
        scrapeBanner.setPadding(Ui.dp(a, 8), Ui.dp(a, 5), Ui.dp(a, 8), Ui.dp(a, 5));
        scrapeBanner.setVisibility(View.GONE);
        scrapeBanner.setElevation(Ui.dp(a, 16));
        scrapeBanner.setOnClickListener(v -> cancelScrape.set(true));
        FrameLayout.LayoutParams sblp = new FrameLayout.LayoutParams(Ui.MATCH, Ui.WRAP, Gravity.TOP);
        sblp.setMargins(Ui.dp(a, 8), Ui.dp(a, 34), Ui.dp(a, 8), 0);
        gamesPane.addView(scrapeBanner, sblp);
        root.addView(gamesPane, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));

        // Animacao suave de flutuacao (levitacao) no orbe selecionado central — o cursor acompanha junto!
        floatAmpY = Ui.dp(a, 7.5f);
        floatAmpX = Ui.dp(a, 2.4f);
        floatAnim = android.animation.ValueAnimator.ofFloat(0f, (float) (Math.PI * 4.0));
        floatAnim.setDuration(6800L);
        floatAnim.setRepeatCount(android.animation.ValueAnimator.INFINITE);
        floatAnim.setRepeatMode(android.animation.ValueAnimator.RESTART);
        floatAnim.setInterpolator(new android.view.animation.LinearInterpolator());
        floatAnim.addUpdateListener(anim -> {
            if (!carouselVisible || openSpec != null || carouselCount() == 0) return;
            if (floatingCard == null || floatingPos != centeredPos || !floatingCard.isAttachedToWindow()) {
                View target = findCenteredCard();
                if (target != floatingCard) {
                    resetFloatingCard();
                    floatingCard = target;
                    floatingPos = centeredPos;
                }
            }
            if (floatingCard != null) {
                float phase = (float) anim.getAnimatedValue();
                floatingCard.setTranslationY((float) Math.sin(phase) * floatAmpY);
                floatingCard.setTranslationX((float) Math.sin(phase * 0.5f + 0.8f) * floatAmpX);
                floatingCard.setRotation((float) Math.cos(phase) * 1.25f);
            }
        });

        reloadPlatforms();
    }

    private View findCenteredCard() {
        RecyclerView.ViewHolder vh = carousel.findViewHolderForAdapterPosition(centeredPos);
        if (vh != null && vh.itemView instanceof ViewGroup && ((ViewGroup) vh.itemView).getChildCount() > 0) {
            return ((ViewGroup) vh.itemView).getChildAt(0);
        }
        return null;
    }

    private void resetFloatingCard() {
        if (floatingCard != null) {
            floatingCard.setTranslationX(0f);
            floatingCard.setTranslationY(0f);
            floatingCard.setRotation(0f);
            floatingCard = null;
        }
        floatingPos = -1;
    }

    void setCarouselVisible(boolean visible) {
        carouselVisible = visible;
        syncFloatAnim();
        if (visible && openSpec == null && carouselCount() > 0) {
            lastTintPos = -1;
            scheduleOrbTint(centeredPos);
        } else {
            clearOrbTint();
        }
    }

    private void applyCurrentOrbTint() {
        // Fundo perolado Frutiger Aero mantem sua paleta pastel limpa sem tint por orbe
    }

    private void scheduleOrbTint(int pos) {
    }

    private void clearOrbTint() {
        tintHandler.removeCallbacks(applyTintRunnable);
        lastTintPos = -1;
        a.setAmbientTint(0);
    }

    void syncAnimations() {
        syncFloatAnim();
    }

    private boolean hasPinned() {
        return pinnedSpec != null && pinnedGame != null;
    }

    private int carouselCount() {
        return enabledSpecs.size() + (hasPinned() ? 1 : 0);
    }

    private boolean isPinnedPos(int pos) {
        return hasPinned() && pos == 0;
    }

    private Platforms.Spec specAtCarouselPos(int pos) {
        int idx = pos - (hasPinned() ? 1 : 0);
        return (idx >= 0 && idx < enabledSpecs.size()) ? enabledSpecs.get(idx) : null;
    }

    private int carouselPosForSpec(Platforms.Spec spec) {
        int idx = enabledSpecs.indexOf(spec);
        if (idx < 0) return -1;
        return idx + (hasPinned() ? 1 : 0);
    }

    private void syncFloatAnim() {
        if (floatAnim == null) return;
        boolean shouldRun = Ui.animationsEnabled && carouselVisible && openSpec == null && carouselCount() > 0;
        if (shouldRun) {
            if (!floatAnim.isStarted()) floatAnim.start();
            else if (floatAnim.isPaused()) floatAnim.resume();
        } else {
            if (floatAnim.isRunning()) floatAnim.pause();
            resetFloatingCard();
        }
    }

    View view() {
        return root;
    }

    boolean isInsidePlatform() {
        return openSpec != null;
    }

    boolean onBack() {
        if (openSpec != null) {
            closePlatform();
            return true;
        }
        return false;
    }

    boolean onSelect() {
        if (openSpec != null) {
            showOpenPlatformMenu();
        } else {
            showPlatformsMenu();
        }
        return true;
    }

    void focusContent() {
        if (openSpec != null) {
            gamesList.post(() -> {
                if (!gamesList.isInTouchMode() && gamesList.getChildCount() > 0) {
                    gamesList.getChildAt(0).requestFocus();
                }
            });
        } else {
            carousel.post(() -> {
                updateCarouselVisuals();
                if (!carousel.isInTouchMode() && carouselCount() > 0) {
                    RecyclerView.ViewHolder vh = carousel.findViewHolderForAdapterPosition(centeredPos);
                    if (vh != null) vh.itemView.requestFocus();
                    else if (carousel.getChildCount() > 0) carousel.getChildAt(0).requestFocus();
                }
            });
        }
    }

    void reloadPlatforms() {
        Set<String> ids = RomStore.enabledPlatformIds(a);
        enabledSpecs.clear();
        for (Platforms.Spec s : Platforms.ALL) {
            if (ids.contains(s.id)) enabledSpecs.add(s);
        }
        final List<Platforms.Spec> snap = new ArrayList<>(enabledSpecs);
        final String pinPlatId = Prefs.getString(a, Prefs.PINNED_PLAT, "");
        final String pinRomPath = Prefs.getString(a, Prefs.PINNED_ROM, "");
        final String pinTitle = Prefs.getString(a, Prefs.PINNED_TITLE, "");
        final String pinCover = Prefs.getString(a, Prefs.PINNED_COVER, "");
        Sh.bg(() -> {
            Map<String, Integer> counts = new HashMap<>();
            Platforms.Spec foundPinSpec = null;
            RomStore.Game foundPinGame = null;
            for (Platforms.Spec s : snap) {
                List<RomStore.Game> cached = RomStore.loadCached(a, s.id);
                counts.put(s.id, cached.size());
                // Pre-carrega todos os orbes em background para eliminar qualquer travada ao girar rapido o carrossel
                Platforms.badgeBitmap(a, s);
                if (!pinPlatId.isEmpty() && s.id.equals(pinPlatId) && !pinRomPath.isEmpty()) {
                    foundPinSpec = s;
                    for (RomStore.Game g : cached) {
                        if (pinRomPath.equals(g.path)) {
                            foundPinGame = g;
                            break;
                        }
                    }
                }
            }
            if (foundPinSpec == null && !pinPlatId.isEmpty() && !pinRomPath.isEmpty()) {
                for (Platforms.Spec s : Platforms.ALL) {
                    if (s.id.equals(pinPlatId)) {
                        foundPinSpec = s;
                        for (RomStore.Game g : RomStore.loadCached(a, s.id)) {
                            if (pinRomPath.equals(g.path)) {
                                foundPinGame = g;
                                break;
                            }
                        }
                        break;
                    }
                }
            }
            if (foundPinSpec != null && foundPinGame == null && !pinRomPath.isEmpty()) {
                RomStore.Game fallback = new RomStore.Game();
                fallback.title = pinTitle.isEmpty() ? "Jogo" : pinTitle;
                fallback.path = pinRomPath;
                fallback.coverPath = pinCover;
                foundPinGame = fallback;
            }
            final Platforms.Spec finalPinSpec = foundPinSpec;
            final RomStore.Game finalPinGame = foundPinGame;
            final Bitmap finalPinBmp = (finalPinSpec != null && finalPinGame != null)
                    ? Platforms.pinnedGameOrbBitmap(a, finalPinSpec, finalPinGame)
                    : null;
            Sh.main(() -> {
                pinnedSpec = finalPinSpec;
                pinnedGame = finalPinGame;
                pinnedOrbBmp = finalPinBmp;
                gameCounts.clear();
                gameCounts.putAll(counts);
                platAdapter.notifyDataSetChanged();
                int total = carouselCount();
                boolean empty = total == 0;
                emptyBox.setVisibility(empty ? View.VISIBLE : View.GONE);
                carousel.setVisibility(empty ? View.GONE : View.VISIBLE);
                if (!empty) {
                    if (centeredPos >= total) centeredPos = total - 1;
                    if (centeredPos < 0) centeredPos = 0;
                    carousel.post(() -> {
                        carouselLm.scrollToPositionWithOffset(centeredPos, 0);
                        carousel.post(this::updateCarouselVisuals);
                    });
                }
                syncFloatAnim();
            });
        });
    }

    /** Fixa um jogo em primeiro lugar no carrossel de plataformas (em formato de orbe com sua capa). */
    private void pinGame(Platforms.Spec spec, RomStore.Game g) {
        if (spec == null || g == null) return;
        Prefs.putString(a, Prefs.PINNED_PLAT, spec.id);
        Prefs.putString(a, Prefs.PINNED_ROM, g.path != null ? g.path : "");
        Prefs.putString(a, Prefs.PINNED_TITLE, g.title != null ? g.title : "");
        Prefs.putString(a, Prefs.PINNED_COVER, g.coverPath != null ? g.coverPath : "");
        Sh.bg(() -> {
            Bitmap bmp = Platforms.pinnedGameOrbBitmap(a, spec, g);
            Sh.main(() -> {
                pinnedSpec = spec;
                pinnedGame = g;
                pinnedOrbBmp = bmp;
                platAdapter.notifyDataSetChanged();
                Ui.toast(a, "Fixado no menu: " + g.title);
            });
        });
    }

    /** Remove o jogo fixado do carrossel. */
    private void unpinGame() {
        Prefs.putString(a, Prefs.PINNED_PLAT, "");
        Prefs.putString(a, Prefs.PINNED_ROM, "");
        Prefs.putString(a, Prefs.PINNED_TITLE, "");
        Prefs.putString(a, Prefs.PINNED_COVER, "");
        pinnedSpec = null;
        pinnedGame = null;
        pinnedOrbBmp = null;
        platAdapter.notifyDataSetChanged();
        int total = carouselCount();
        if (total > 0) {
            centeredPos = Math.max(0, Math.min(total - 1, centeredPos));
            carousel.post(() -> {
                carouselLm.scrollToPositionWithOffset(centeredPos, 0);
                carousel.post(this::updateCarouselVisuals);
            });
        }
        Ui.toast(a, "Jogo desafixado do menu");
    }

    /** Menu rapido do orbe de jogo fixado no carrossel (Y / segurar). */
    private void showPinnedQuickMenu() {
        if (!hasPinned()) return;
        final Platforms.Spec spec = pinnedSpec;
        final RomStore.Game g = pinnedGame;
        String[] items = {
                "JOGAR",
                "ABRIR " + spec.name,
                "DESAFIXAR DO MENU"
        };
        Ui.menu(a, g.title, items, which -> {
            switch (which) {
                case 0:
                    EmulatorLauncher.launch(a, spec, g);
                    break;
                case 1:
                    openPlatform(spec);
                    break;
                case 2:
                    unpinGame();
                    break;
                default:
                    break;
            }
        });
    }

    /** Rola suavemente centralizando exatamente o item alvo no meio da esfera (sem tranco de snap). */
    private void smoothCenterPlatform(int pos) {
        if (pos < 0 || pos >= carouselCount()) return;
        LinearSmoothScroller scroller = new LinearSmoothScroller(a) {
            private final DecelerateInterpolator interp = new DecelerateInterpolator(1.8f);

            @Override
            public int calculateDtToFit(int viewStart, int viewEnd, int boxStart, int boxEnd, int snapPreference) {
                return (boxStart + (boxEnd - boxStart) / 2) - (viewStart + (viewEnd - viewStart) / 2);
            }

            @Override
            protected int calculateTimeForScrolling(int dx) {
                int ms = Math.round(Math.abs(dx) * 0.42f);
                return Math.max(150, Math.min(260, ms));
            }

            @Override
            protected void onTargetFound(@NonNull View targetView, @NonNull RecyclerView.State state,
                                         @NonNull Action action) {
                int dx = calculateDxToMakeVisible(targetView, SNAP_TO_ANY);
                int time = calculateTimeForDeceleration(Math.abs(dx));
                if (time > 0) {
                    action.update(-dx, 0, Math.max(150, Math.min(280, time)), interp);
                }
            }
        };
        scroller.setTargetPosition(pos);
        carouselLm.startSmoothScroll(scroller);
    }

    private void updateCarouselVisuals() {
        if (carouselCount() == 0 || carousel.getWidth() == 0) return;
        float density = a.getResources().getDisplayMetrics().density;
        float camDist = 7000f * density;
        // Esfera responsiva: espalha melhor em telas ultrawide (16:9, 20:9, 21:9) e mantem coesa em 1:1/4:3/retrato
        int cw = carousel.getWidth();
        float radius = Math.max(cardWidthPx * 1.38f, Math.min(cw * 0.43f, cardWidthPx * 2.10f));
        float stepRad = cw > cardWidthPx * 3.4f ? 0.44f : 0.50f;
        float maxRad = 1.48f;  // ~85 graus
        float arcDrop = Math.min(Ui.dp(a, 20), Math.round(carousel.getHeight() * 0.055f));
        int centerX = carousel.getWidth() / 2;
        int bestPos = centeredPos;
        float bestDist = Float.MAX_VALUE;
        for (int i = 0; i < carousel.getChildCount(); i++) {
            View child = carousel.getChildAt(i);
            float childCenter = (child.getLeft() + child.getRight()) * 0.5f;
            float linearX = childCenter - centerX;
            float signed = linearX / Math.max(1f, cardWidthPx);
            float absSigned = Math.abs(signed);
            float theta = Math.max(-maxRad, Math.min(maxRad, signed * stepRad));
            float cosT = (float) Math.cos(theta);
            float sinT = (float) Math.sin(theta);

            // Projecao esferica com leve recolhimento extra nas extremidades (compensa o tamanho menor dos orbes)
            float outerTuck = 1f - 0.09f * Math.max(0f, Math.min(2f, absSigned - 0.8f));
            float sphereX = radius * sinT * outerTuck;
            child.setCameraDistance(camDist);
            child.setPivotX(child.getWidth() * 0.5f);
            child.setPivotY(child.getHeight() * 0.5f);
            child.setTranslationX(sphereX - linearX);
            child.setTranslationY((1f - cosT) * arcDrop);
            child.setTranslationZ(-(1f - cosT) * radius * 0.55f);
            child.setRotationY((float) Math.toDegrees(theta) * 0.85f);
            child.setZ(cosT * 28f);

            // Circulos diminuem progressivamente conforme se afastam do centro (quanto mais na ponta, menor)
            float scale = Math.max(0.26f, (float) (0.26 + 0.74 * Math.pow(Math.max(0f, cosT), 1.55)));
            child.setScaleX(scale);
            child.setScaleY(scale);

            // Orbes solidos estilo PSP XMB (100% opaco no centro, laterais nitidos com fade-out suave so nas pontas)
            float edgeFade = Math.max(0f, Math.min(1f, (3.20f - absSigned) / 1.45f));
            float alpha;
            if (absSigned < 0.18f) {
                alpha = 1.0f;
            } else {
                float sideT = Math.min(1f, (absSigned - 0.18f) / 0.82f);
                float baseAlpha = 1.0f - 0.12f * sideT; // 1.0 -> 0.88 mantendo os icones solidos como no PSP
                alpha = baseAlpha * edgeFade * edgeFade * Math.max(0f, (float) Math.pow(Math.max(0f, cosT), 0.35));
            }
            child.setAlpha(alpha);
            child.setVisibility(alpha < 0.015f ? View.INVISIBLE : View.VISIBLE);

            float dist = Math.abs(linearX);
            int pos = carousel.getChildAdapterPosition(child);
            if (pos != RecyclerView.NO_POSITION && dist < bestDist) {
                bestDist = dist;
                bestPos = pos;
            }
        }
        centeredPos = bestPos;
        scheduleOrbTint(bestPos);
    }

    // ==================== ABRIR / FECHAR PLATAFORMA ====================

    private void openPlatform(Platforms.Spec spec) {
        clearOrbTint();
        int idx = carouselPosForSpec(spec);
        if (idx >= 0) centeredPos = idx;
        cartCache.evictAll();
        ssCache.evictAll();
        openSpec = spec;
        // Limpa imediatamente o mosaico anterior e inicia invisivel para evitar qualquer piscada
        games.clear();
        coverRatios.clear();
        gameAdapter.notifyDataSetChanged();
        gamesList.animate().cancel();
        gamesList.setAlpha(0f);
        emptyGamesTxt.setVisibility(View.GONE);
        platPane.setVisibility(View.GONE);
        gamesPane.setVisibility(View.VISIBLE);
        syncFloatAnim();
        selectedGameIdx = -1;
        updateGamesHeader();
        loadPlatformGames(spec, false);
    }

    private void closePlatform() {
        cancelScrape.set(true);
        int restorePos = centeredPos;
        if (openSpec != null) {
            int idx = carouselPosForSpec(openSpec);
            if (idx >= 0) restorePos = idx;
        }
        openSpec = null;
        if (headerListener != null) headerListener.onHeader(false, "", "");
        gamesPane.setVisibility(View.GONE);
        platPane.setVisibility(View.VISIBLE);
        syncFloatAnim();
        centeredPos = Math.max(0, Math.min(Math.max(0, carouselCount() - 1), restorePos));
        final int targetPos = centeredPos;
        platAdapter.notifyDataSetChanged();
        carousel.post(() -> {
            carouselLm.scrollToPositionWithOffset(targetPos, 0);
            carousel.post(() -> {
                centeredPos = targetPos;
                updateCarouselVisuals();
                lastTintPos = -1;
                scheduleOrbTint(targetPos);
                if (!carousel.isInTouchMode()) {
                    RecyclerView.ViewHolder vh = carousel.findViewHolderForAdapterPosition(targetPos);
                    if (vh != null) vh.itemView.requestFocus();
                }
            });
        });
    }

    private void updateGamesHeader() {
        if (openSpec == null) {
            if (headerListener != null) headerListener.onHeader(false, "", "");
            return;
        }
        RomStore.Game cur = (selectedGameIdx >= 0 && selectedGameIdx < games.size()) ? games.get(selectedGameIdx) : null;
        String title = (cur != null) ? cur.title : openSpec.name;
        Platforms.EmuPreset emu = Platforms.resolveEmulatorForGame(a, openSpec, cur);
        boolean custom = cur != null && Platforms.hasGameEmulator(a, cur);
        String emuText = emu != null ? ((custom ? "*" : "") + emu.name) : "SEM EMULADOR";
        if (headerListener != null) headerListener.onHeader(true, title, emuText);
    }

    private float ratioFor(String path) {
        if (path == null || path.isEmpty()) return 1.28f;
        Float r = coverRatios.get(path);
        if (r != null) return r;
        return 1.30f;
    }

    private void loadPlatformGames(Platforms.Spec spec, boolean forceScan) {
        Sh.bg(() -> {
            List<RomStore.Game> list = forceScan ? RomStore.scan(a, spec) : RomStore.loadCached(a, spec.id);
            if (!forceScan && list.isEmpty() && !RomStore.foldersFor(a, spec.id).isEmpty()) {
                list = RomStore.scan(a, spec);
            }
            Map<String, Float> ratios = new HashMap<>();
            for (RomStore.Game g : list) {
                if (g.coverPath != null && !g.coverPath.isEmpty()) {
                    ratios.put(g.coverPath, Platforms.coverRatioOf(g.coverPath));
                }
            }
            final List<RomStore.Game> finalList = list;
            Sh.main(() -> {
                if (openSpec != spec) return;
                coverRatios.clear();
                coverRatios.putAll(ratios);
                games.clear();
                games.addAll(finalList);
                gameCounts.put(spec.id, games.size());
                gameAdapter.notifyDataSetChanged();
                updateGamesHeader();
                if (games.isEmpty()) {
                    showGameDetail(null);
                    List<String> dirs = RomStore.foldersFor(a, spec.id);
                    emptyGamesTxt.setText(dirs.isEmpty()
                            ? "Nenhuma pasta configurada.\n\nAperte SELECT para adicionar pastas de ROMs (interno ou microSD)."
                            : "Nenhuma ROM encontrada.\n\nAperte SELECT > ESCANEAR ROMS.");
                    emptyGamesTxt.setVisibility(View.VISIBLE);
                    gamesList.setVisibility(View.GONE);
                } else {
                    emptyGamesTxt.setVisibility(View.GONE);
                    gamesList.setVisibility(View.VISIBLE);
                    selectedGameIdx = 0;
                    showGameDetail(games.get(0));
                    gamesList.post(() -> {
                        focusContent();
                        gamesList.animate().alpha(1f).setDuration(140).start();
                    });
                }
            });
        });
    }

    private void showGameDetail(RomStore.Game g) {
        // Mantem o fundo animado de ondas PS3/PSP sem substituir pelo screenshot do jogo
        updateGamesHeader();
    }

    // ==================== MENUS E CONFIGURACAO ====================

    private void showPlatformsMenu() {
        String[] items = {
                "ATUALIZAR BIBLIOTECA",
                "AUTO-DETECTAR PASTA DE ROMS (+)",
                "ESCOLHER PLATAFORMAS",
                "CONFIGURAR SCRAPER"
        };
        Ui.menu(a, "PLATAFORMAS", items, which -> {
            switch (which) {
                case 0:
                    refreshAllLibrary();
                    break;
                case 1:
                    FolderBrowser.pick(a, "PASTA RAIZ DE ROMS (INTERNO OU SD)", "", dir -> {
                        Sh.bg(() -> {
                            int n = RomStore.autoDetectFromRoot(a, dir);
                            for (String id : RomStore.enabledPlatformIds(a)) {
                                Platforms.Spec sp = Platforms.byId(id);
                                if (sp != null && !RomStore.foldersFor(a, id).isEmpty()) {
                                    RomStore.scan(a, sp);
                                }
                            }
                            Sh.main(() -> {
                                Ui.toast(a, n > 0
                                        ? n + " pasta(s) adicionada(s)! Pode repetir para outra unidade."
                                        : "Nenhuma subpasta reconhecida (ex.: gba, snes, ps2, psp...)");
                                reloadPlatforms();
                            });
                        });
                    });
                    break;
                case 2:
                    showPlatformChecklist();
                    break;
                case 3:
                    showScreenScraperConfig();
                    break;
                default:
                    break;
            }
        });
    }

    /** Re-escaneia todas as plataformas ativas (interno + microSD + Peanuts Native). */
    private void refreshAllLibrary() {
        if (enabledSpecs.isEmpty()) {
            Ui.toast(a, "Nenhuma plataforma ativa");
            return;
        }
        Ui.toast(a, "Atualizando biblioteca...");
        final List<Platforms.Spec> snap = new ArrayList<>(enabledSpecs);
        Sh.bg(() -> {
            int totalGames = 0;
            for (Platforms.Spec sp : snap) {
                totalGames += RomStore.scan(a, sp).size();
            }
            final int total = totalGames;
            final int plats = snap.size();
            Sh.main(() -> {
                Ui.toast(a, "Biblioteca atualizada: " + total + " jogo(s) em " + plats + " plataforma(s)");
                reloadPlatforms();
            });
        });
    }

    private void showPlatformQuickMenu(Platforms.Spec spec) {
        String[] items = {
                "ABRIR",
                "PASTAS DE ROMS",
                "ESCOLHER EMULADOR",
                "ESCANEAR ROMS",
                "BAIXAR CAPAS (SCRAPER)",
                "REMOVER DA LISTA"
        };
        Ui.menu(a, spec.name, items, which -> {
            switch (which) {
                case 0:
                    openPlatform(spec);
                    break;
                case 1:
                    managePlatformFolders(spec, false);
                    break;
                case 2:
                    pickEmulator(spec);
                    break;
                case 3:
                    Sh.bg(() -> {
                        List<RomStore.Game> l = RomStore.scan(a, spec);
                        Sh.main(() -> {
                            Ui.toast(a, l.size() + " jogo(s) encontrado(s)");
                            reloadPlatforms();
                        });
                    });
                    break;
                case 4:
                    openPlatform(spec);
                    startScrapingAll(spec);
                    break;
                case 5:
                    Set<String> ids = RomStore.enabledPlatformIds(a);
                    ids.remove(spec.id);
                    RomStore.setEnabledPlatformIds(a, ids);
                    reloadPlatforms();
                    break;
                default:
                    break;
            }
        });
    }

    private void showOpenPlatformMenu() {
        if (openSpec == null) return;
        final Platforms.Spec spec = openSpec;
        String[] items = {
                "ESCANEAR ROMS",
                scraping.get() ? "PARAR SCRAPER" : "BAIXAR CAPAS (SCRAPER)",
                "PASTAS DE ROMS",
                "ESCOLHER EMULADOR",
                "CONFIGURAR SCRAPER"
        };
        Ui.menu(a, spec.name, items, which -> {
            switch (which) {
                case 0:
                    Ui.toast(a, "Escaneando...");
                    loadPlatformGames(spec, true);
                    break;
                case 1:
                    if (scraping.get()) cancelScrape.set(true);
                    else startScrapingAll(spec);
                    break;
                case 2:
                    managePlatformFolders(spec, true);
                    break;
                case 3:
                    pickEmulator(spec);
                    break;
                case 4:
                    showScreenScraperConfig();
                    break;
                default:
                    break;
            }
        });
    }

    private void showGameMenu(RomStore.Game g) {
        if (openSpec == null) return;
        final Platforms.Spec spec = openSpec;
        final boolean isPinned = hasPinned()
                && pinnedSpec.id.equals(spec.id)
                && pinnedGame.path != null
                && pinnedGame.path.equals(g.path);
        String[] items = {
                "JOGAR",
                isPinned ? "DESAFIXAR DO MENU" : "FIXAR NO MENU",
                "EMULADOR DESTE JOGO",
                "BAIXAR CAPA DESTE JOGO",
                "EMULADOR DA PLATAFORMA"
        };
        Ui.menu(a, g.title, items, which -> {
            switch (which) {
                case 0:
                    EmulatorLauncher.launch(a, spec, g);
                    break;
                case 1:
                    if (isPinned) unpinGame();
                    else pinGame(spec, g);
                    break;
                case 2:
                    pickEmulator(spec, g);
                    break;
                case 3:
                    showCoverPicker(spec, g);
                    break;
                case 4:
                    pickEmulator(spec, null);
                    break;
                default:
                    break;
            }
        });
    }

    /** Popup com as capas do SteamGridDB para o usuario escolher qual usar neste jogo. */
    private void showCoverPicker(Platforms.Spec spec, RomStore.Game g) {
        showCoverPicker(spec, g, -1, null);
    }

    private void showCoverPicker(Platforms.Spec spec, RomStore.Game g, int overrideGameId, String overrideGameName) {
        if (Prefs.getString(a, Scraper.PREF_SGDB_KEY, "").trim().isEmpty()) {
            Ui.toast(a, "Configure a API Key do SteamGridDB em Configs > Scraper");
            a.openScraperSection();
            return;
        }
        LinearLayout panel = Ui.dialogPanel(a);

        TextView title = Ui.text(a, "ESCOLHER CAPA", 10, Ui.C0);
        title.setTypeface(Ui.fontBold);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        panel.addView(title, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 2, 0, 2, 4));

        String searchingLabel = (overrideGameName != null && !overrideGameName.isEmpty()) ? overrideGameName : g.title;
        TextView status = Ui.text(a, "Buscando capas de \"" + searchingLabel + "\"...", 7.5f, Ui.C1);
        status.setSingleLine(true);
        status.setEllipsize(TextUtils.TruncateAt.END);
        panel.addView(status, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 2, 0, 2, 8));

        final List<Scraper.GridOption> opts = new ArrayList<>();
        final Scraper.GridChoices[] choices = new Scraper.GridChoices[1];
        final LruCache<String, Bitmap> thumbs = new LruCache<>(48);
        final Dialog d = new Dialog(a);
        final AtomicBoolean applying = new AtomicBoolean(false);

        RecyclerView rv = new RecyclerView(a);
        rv.setLayoutManager(new GridLayoutManager(a, 3));
        rv.setClipToPadding(false);
        rv.setClipChildren(false);
        int rp = Ui.dp(a, 8);
        rv.setPadding(rp, rp, rp, rp);
        rv.setItemAnimator(null);
        rv.setOverScrollMode(View.OVER_SCROLL_NEVER);

        RecyclerView.Adapter<RecyclerView.ViewHolder> adapter = new RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            @NonNull
            @Override
            public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                FrameLayout cell = new FrameLayout(a);
                cell.setForeground(Ui.coverGlowFg(a, 8));
                cell.setFocusable(true);
                cell.setClickable(true);
                RecyclerView.LayoutParams lp = new RecyclerView.LayoutParams(Ui.MATCH, Ui.dp(a, 150));
                int m = Ui.dp(a, 4);
                lp.setMargins(m, m, m, m);
                cell.setLayoutParams(lp);
                ImageView iv = new ImageView(a);
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                iv.setBackground(Ui.box(a, Ui.C3, Ui.C0, 1));
                iv.setClipToOutline(true);
                cell.addView(iv, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
                return new RecyclerView.ViewHolder(cell) {
                };
            }

            @Override
            public void onBindViewHolder(@NonNull RecyclerView.ViewHolder h, int pos) {
                Scraper.GridOption opt = opts.get(pos);
                ImageView iv = (ImageView) ((FrameLayout) h.itemView).getChildAt(0);
                iv.setTag(opt.thumb);
                Bitmap cached = thumbs.get(opt.thumb);
                iv.setImageBitmap(cached);
                if (cached == null) {
                    Sh.bg(() -> {
                        Bitmap b = Scraper.downloadThumb(opt.thumb);
                        if (b == null) return;
                        thumbs.put(opt.thumb, b);
                        Sh.main(() -> {
                            if (opt.thumb.equals(iv.getTag())) iv.setImageBitmap(b);
                        });
                    });
                }
                h.itemView.setOnFocusChangeListener((v, hasFocus) -> {
                    v.animate().cancel();
                    v.animate().scaleX(hasFocus ? 1.06f : 1f).scaleY(hasFocus ? 1.06f : 1f)
                            .setDuration(180).setInterpolator(new DecelerateInterpolator(2f)).start();
                    v.setZ(hasFocus ? 10f : 0f);
                });
                h.itemView.setOnClickListener(v -> {
                    int p = h.getBindingAdapterPosition();
                    if (p == RecyclerView.NO_POSITION || !applying.compareAndSet(false, true)) return;
                    Scraper.GridOption chosen = opts.get(p);
                    status.setText("Baixando capa escolhida...");
                    Sh.bg(() -> {
                        String oldCover = g.coverPath;
                        boolean ok = Scraper.applyGridOption(a, spec, g, choices[0], chosen);
                        if (ok) {
                            if (oldCover != null) {
                                cartCache.remove(oldCover);
                                coverRatios.remove(oldCover);
                            }
                            if (g.coverPath != null) {
                                cartCache.remove(g.coverPath);
                                coverRatios.put(g.coverPath, Platforms.coverRatioOf(g.coverPath));
                            }
                            if (g.screenshotPath != null) ssCache.remove(g.screenshotPath);
                            RomStore.saveCached(a, spec.id, games);
                            if (hasPinned() && pinnedGame.path != null && pinnedGame.path.equals(g.path)) {
                                Prefs.putString(a, Prefs.PINNED_COVER, g.coverPath != null ? g.coverPath : "");
                                Bitmap updatedPin = Platforms.pinnedGameOrbBitmap(a, spec, g);
                                Sh.main(() -> {
                                    pinnedGame = g;
                                    pinnedOrbBmp = updatedPin;
                                    platAdapter.notifyItemChanged(0);
                                });
                            }
                        }
                        Sh.main(() -> {
                            applying.set(false);
                            if (ok) {
                                d.dismiss();
                                Ui.toast(a, "Capa aplicada!");
                                gameAdapter.notifyDataSetChanged();
                                if (selectedGameIdx >= 0 && selectedGameIdx < games.size()
                                        && games.get(selectedGameIdx) == g) {
                                    showGameDetail(g);
                                }
                            } else {
                                status.setText("Falha ao baixar. Tente outra capa.");
                            }
                        });
                    });
                });
            }

            @Override
            public int getItemCount() {
                return opts.size();
            }
        };
        rv.setAdapter(adapter);

        int maxH = (int) (a.getResources().getDisplayMetrics().heightPixels * 0.60f);
        panel.addView(rv, Ui.lp(Ui.MATCH, maxH));

        LinearLayout btnRow = Ui.hbox(a);
        TextView searchBtn = Ui.button(a, "BUSCAR OUTRO NOME", v -> showCoverSearchPrompt(spec, g, d));
        TextView cancel = Ui.button(a, "CANCELAR", v -> d.dismiss());
        btnRow.addView(searchBtn, Ui.margins(Ui.lpw(1f), a, 0, 0, 4, 0));
        btnRow.addView(cancel, Ui.margins(Ui.lpw(1f), a, 4, 0, 0, 0));
        panel.addView(btnRow, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 0, 8, 0, 0));

        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        d.setContentView(panel);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int screenW = a.getResources().getDisplayMetrics().widthPixels;
            w.setLayout((int) (screenW * 0.94f), Ui.WRAP);
        }
        d.show();
        searchBtn.requestFocus();

        Sh.bg(() -> {
            Scraper.GridChoices ch = (overrideGameId > 0)
                    ? Scraper.listGridOptionsById(a, overrideGameId, overrideGameName)
                    : Scraper.listGridOptions(a, g);
            Sh.main(() -> {
                if (!d.isShowing()) return;
                choices[0] = ch;
                opts.clear();
                opts.addAll(ch.options);
                adapter.notifyDataSetChanged();
                if (opts.isEmpty()) {
                    status.setText("Nenhuma capa encontrada" + (ch.error.isEmpty() ? "" : " (" + ch.error + ")"));
                } else {
                    status.setText(ch.gameName + " — " + opts.size() + " capas. B: escolher  A: voltar");
                    rv.post(() -> {
                        RecyclerView.ViewHolder first = rv.findViewHolderForAdapterPosition(0);
                        if (first != null) first.itemView.requestFocus();
                    });
                }
            });
        });
    }

    /** Permite digitar um nome customizado para buscar no SteamGridDB e escolher qual jogo usar. */
    private void showCoverSearchPrompt(Platforms.Spec spec, RomStore.Game g, Dialog parentPicker) {
        LinearLayout panel = Ui.dialogPanel(a);

        TextView title = Ui.text(a, "BUSCAR JOGO NO STEAMGRIDDB", 9.5f, Ui.C0);
        title.setTypeface(Ui.fontBold);
        panel.addView(title, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 0, 0, 0, 8));

        EditText input = Ui.inputField(a, "Digite o nome do jogo...", g.cleanName(),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setSelection(input.getText().length());
        panel.addView(input, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 0, 0, 0, 10));

        final Dialog sd = new Dialog(a);
        Runnable doSearch = () -> {
            String q = input.getText().toString().trim();
            if (q.isEmpty()) {
                Ui.toast(a, "Digite um nome para buscar");
                return;
            }
            sd.dismiss();
            Ui.toast(a, "Buscando \"" + q + "\"...");
            Sh.bg(() -> {
                List<Scraper.GameMatch> matches = Scraper.searchGames(a, q);
                Sh.main(() -> {
                    if (matches.isEmpty()) {
                        Ui.toast(a, "Nenhum jogo encontrado para \"" + q + "\"");
                        return;
                    }
                    String[] labels = new String[matches.size()];
                    for (int i = 0; i < matches.size(); i++) {
                        Scraper.GameMatch m = matches.get(i);
                        labels[i] = m.year.isEmpty() ? m.name : (m.name + " (" + m.year + ")");
                    }
                    Ui.menu(a, "ESCOLHER JOGO (" + matches.size() + ")", labels, idx -> {
                        Scraper.GameMatch picked = matches.get(idx);
                        if (parentPicker != null && parentPicker.isShowing()) parentPicker.dismiss();
                        showCoverPicker(spec, g, picked.id, picked.name);
                    });
                });
            });
        };

        input.setOnEditorActionListener((v, actionId, ev) -> {
            doSearch.run();
            return true;
        });

        LinearLayout row = Ui.hbox(a);
        TextView cancelBtn = Ui.button(a, "CANCELAR", v -> sd.dismiss());
        TextView goBtn = Ui.button(a, "BUSCAR", v -> doSearch.run());
        row.addView(cancelBtn, Ui.margins(Ui.lpw(1f), a, 0, 0, 4, 0));
        row.addView(goBtn, Ui.margins(Ui.lpw(1f), a, 4, 0, 0, 0));
        panel.addView(row, Ui.lp(Ui.MATCH, Ui.WRAP));

        sd.requestWindowFeature(Window.FEATURE_NO_TITLE);
        sd.setContentView(panel);
        Window w = sd.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int screenW = a.getResources().getDisplayMetrics().widthPixels;
            w.setLayout(Math.min(Ui.dp(a, 420), (int) (screenW * 0.92f)), Ui.WRAP);
        }
        sd.show();
        input.requestFocus();
    }

    private void managePlatformFolders(Platforms.Spec spec, boolean reloadOpen) {
        List<String> dirs = RomStore.foldersFor(a, spec.id);
        List<String> items = new ArrayList<>();
        items.add("+ ADICIONAR PASTA (INTERNO / SD)");
        for (String d : dirs) items.add("[X] " + d);
        Ui.menu(a, "PASTAS: " + spec.name, items.toArray(new String[0]), idx -> {
            if (idx == 0) {
                String start = dirs.isEmpty() ? "" : dirs.get(dirs.size() - 1);
                FolderBrowser.pick(a, "ADICIONAR PASTA: " + spec.name, start, dir -> {
                    RomStore.addFolderFor(a, spec.id, dir.getAbsolutePath());
                    Ui.toast(a, "Pasta adicionada. Escaneando...");
                    rescanPlatform(spec, reloadOpen);
                });
            } else {
                String target = dirs.get(idx - 1);
                Ui.confirm(a, "Remover esta pasta?\n" + target, () -> {
                    RomStore.removeFolderFor(a, spec.id, target);
                    rescanPlatform(spec, reloadOpen);
                });
            }
        });
    }

    private void rescanPlatform(Platforms.Spec spec, boolean reloadOpen) {
        if (reloadOpen && openSpec == spec) {
            loadPlatformGames(spec, true);
        } else {
            Sh.bg(() -> {
                List<RomStore.Game> l = RomStore.scan(a, spec);
                Sh.main(() -> {
                    Ui.toast(a, l.size() + " jogo(s) encontrado(s)");
                    reloadPlatforms();
                });
            });
        }
    }

    private void pickEmulator(Platforms.Spec spec) {
        pickEmulator(spec, null);
    }

    /** Se game != null, define o emulador apenas para aquele jogo; senao define o padrao da plataforma. */
    private void pickEmulator(Platforms.Spec spec, RomStore.Game game) {
        Ui.toast(a, "Verificando emuladores e nucleos do RetroArch...");
        Sh.bg(() -> {
            List<Platforms.EmuPreset> options = new ArrayList<>();
            for (Platforms.EmuPreset e : Platforms.availableEmulators(a, spec)) {
                if (!"retroarch".equals(e.kind)) options.add(e);
            }
            options.addAll(RetroArchCores.presetsFor(a, spec));

            List<Platforms.EmuPreset> allRa = RetroArchCores.allInstalledCores(a);
            boolean hasAllRa = !allRa.isEmpty();

            List<String> names = new ArrayList<>();
            final int offset;
            if (game != null) {
                Platforms.EmuPreset def = Platforms.resolveEmulator(a, spec);
                names.add("PADRAO DA PLATAFORMA (" + (def != null ? def.name : "NENHUM") + ")");
                offset = 1;
            } else {
                offset = 0;
            }
            for (Platforms.EmuPreset e : options) names.add(e.name);
            if (hasAllRa) names.add("TODOS OS NUCLEOS RETROARCH (" + allRa.size() + ")...");
            names.add("OUTRO APP INSTALADO...");

            String title = game != null ? ("EMULADOR: " + game.title) : ("EMULADOR: " + spec.name);
            Sh.main(() -> Ui.menu(a, title, names.toArray(new String[0]), idx -> {
                if (game != null && idx == 0) {
                    Platforms.setGameEmulator(a, game, "");
                    Ui.toast(a, "Usando padrao da plataforma");
                    updateGamesHeader();
                    return;
                }
                int adj = idx - offset;
                if (adj < options.size()) {
                    Platforms.EmuPreset chosen = options.get(adj);
                    saveChosenEmulator(spec, game, chosen.id, chosen.name);
                } else if (hasAllRa && adj == options.size()) {
                    String[] raNames = new String[allRa.size()];
                    for (int i = 0; i < allRa.size(); i++) raNames[i] = allRa.get(i).name;
                    Ui.menu(a, "NUCLEOS DO RETROARCH", raNames, rIdx -> {
                        Platforms.EmuPreset chosen = allRa.get(rIdx);
                        saveChosenEmulator(spec, game, chosen.id, chosen.name);
                    });
                } else {
                    pickAnyInstalledAppAsEmulator(spec, game);
                }
            }));
        });
    }

    private void saveChosenEmulator(Platforms.Spec spec, RomStore.Game game, String id, String label) {
        if (game != null) Platforms.setGameEmulator(a, game, id);
        else Prefs.putString(a, "plat_emu_" + spec.id, id);
        Ui.toast(a, "Definido: " + label);
        updateGamesHeader();
    }

    private void pickAnyInstalledAppAsEmulator(Platforms.Spec spec, RomStore.Game game) {
        Sh.bg(() -> {
            List<Apps.Entry> installed = Apps.loadLaunchables(a);
            String[] labels = new String[installed.size()];
            for (int i = 0; i < installed.size(); i++) labels[i] = installed.get(i).label;
            Sh.main(() -> Ui.menu(a, "ESCOLHER APP PARA " + (game != null ? game.title : spec.name), labels, idx -> {
                Apps.Entry e = installed.get(idx);
                saveChosenEmulator(spec, game, "custom:" + e.pkg(), e.label);
            }));
        });
    }

    private void startScrapingAll(Platforms.Spec spec) {
        if (!Prefs.getBool(a, Scraper.PREF_SGDB_VERIFIED, false)) {
            Ui.toast(a, "Configure e verifique sua API Key do SteamGridDB em Ajustes > Scraper");
            a.openScraperSection();
            return;
        }
        if (games.isEmpty()) {
            Ui.toast(a, "Escaneie as ROMs primeiro");
            return;
        }
        if (!scraping.compareAndSet(false, true)) return;
        cancelScrape.set(false);
        final List<RomStore.Game> snap = new ArrayList<>(games);
        scrapeBanner.setVisibility(View.VISIBLE);
        scrapeBanner.setText("SCRAPER: INICIANDO... (toque p/ cancelar)");

        Sh.bg(() -> {
            int done = 0;
            int okCount = 0;
            for (int i = 0; i < snap.size(); i++) {
                if (cancelScrape.get()) break;
                RomStore.Game g = snap.get(i);
                final int idx = i + 1;
                final int total = snap.size();
                Sh.main(() -> scrapeBanner.setText("SCRAPER " + idx + "/" + total + ": " + g.cleanName()));
                boolean hasBox = g.coverPath != null && !g.coverPath.isEmpty() && new File(g.coverPath).isFile();
                boolean hasSs = g.screenshotPath != null && !g.screenshotPath.isEmpty() && new File(g.screenshotPath).isFile();
                boolean hasMarq = g.marqueePath != null && !g.marqueePath.isEmpty() && new File(g.marqueePath).isFile();
                if (hasBox && hasSs && hasMarq) {
                    done++;
                    continue;
                }
                Scraper.Outcome o = Scraper.scrapeOne(a, spec, g);
                done++;
                if (o.ok) {
                    okCount++;
                    if (g.coverPath != null && !g.coverPath.isEmpty()) cartCache.remove(g.coverPath);
                    if (g.screenshotPath != null && !g.screenshotPath.isEmpty()) ssCache.remove(g.screenshotPath);
                    RomStore.saveCached(a, spec.id, snap);
                    Sh.main(() -> {
                        if (openSpec == spec) {
                            gameAdapter.notifyDataSetChanged();
                            if (selectedGameIdx >= 0 && selectedGameIdx < games.size()) {
                                showGameDetail(games.get(selectedGameIdx));
                            }
                        }
                    });
                }
            }
            final int found = okCount;
            final int totalDone = done;
            Sh.main(() -> {
                scraping.set(false);
                scrapeBanner.setVisibility(View.GONE);
                Ui.toast(a, "Scraper finalizado: " + found + " capa(s) em " + totalDone + " jogo(s)");
            });
        });
    }

    private void showPlatformChecklist() {
        Set<String> selected = RomStore.enabledPlatformIds(a);
        LinearLayout panel = Ui.dialogPanel(a);

        TextView title = Ui.text(a, "ESCOLHER PLATAFORMAS", 9.5f, Ui.C0);
        title.setTypeface(Ui.fontBold);
        panel.addView(title, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 2, 0, 2, 8));

        ScrollView sv = new ScrollView(a);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout list = Ui.vbox(a);
        list.setBackground(Ui.filledCardBg(a, 12));
        int lp = Ui.dp(a, 4);
        list.setPadding(lp, lp, lp, lp);
        sv.addView(list);
        for (int i = 0; i < Platforms.ALL.size(); i++) {
            Platforms.Spec s = Platforms.ALL.get(i);
            if (i > 0) list.addView(Ui.settingsDivider(a));
            final Ui.SwitchRow[] sr = new Ui.SwitchRow[1];
            sr[0] = Ui.switchRow(a, s.name, null, () -> {
                if (!selected.remove(s.id)) selected.add(s.id);
                sr[0].setChecked(selected.contains(s.id));
            });
            sr[0].setCheckedImmediate(selected.contains(s.id));
            list.addView(sr[0].view, Ui.lp(Ui.MATCH, Ui.WRAP));
        }

        int maxH = (int) (a.getResources().getDisplayMetrics().heightPixels * 0.56f);
        panel.addView(Ui.fadingEdgesWrap(a, sv, 6, 10), Ui.lp(Ui.MATCH, maxH));

        final Dialog d = Ui.createDialog(a, panel);

        LinearLayout row = Ui.hbox(a);
        TextView cancel = Ui.button(a, "CANCELAR", v -> d.dismiss());
        TextView save = Ui.button(a, "SALVAR", v -> {
            RomStore.setEnabledPlatformIds(a, selected);
            d.dismiss();
            reloadPlatforms();
        });
        row.addView(cancel, Ui.margins(Ui.lpw(1), a, 0, 0, 4, 0));
        row.addView(save, Ui.margins(Ui.lpw(1), a, 4, 0, 0, 0));
        panel.addView(row, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 0, 10, 0, 0));
        d.show();
        if (list.getChildCount() > 0) list.getChildAt(0).requestFocus();
    }

    private void showScreenScraperConfig() {
        a.openScraperSection();
    }

    // ==================== ADAPTERS ====================

    private static final class PlatVH extends RecyclerView.ViewHolder {
        final ImageView badge;
        final TextView name, sub;

        PlatVH(View root, ImageView badge, TextView name, TextView sub) {
            super(root);
            this.badge = badge;
            this.name = name;
            this.sub = sub;
        }
    }

    private final class PlatAdapter extends RecyclerView.Adapter<PlatVH> {
        @NonNull
        @Override
        public PlatVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            // Container ocupa a altura da area, centralizando verticalmente o card quadrado do icone
            FrameLayout slot = new FrameLayout(a);
            slot.setClipChildren(false);
            RecyclerView.LayoutParams slp = new RecyclerView.LayoutParams(cardWidthPx, Ui.MATCH);
            slot.setLayoutParams(slp);

            FrameLayout card = new FrameLayout(a);
            card.setBackground(Ui.outerGlowOnlyBg(a, 200));
            card.setFocusable(true);
            card.setClickable(true);
            int glowPad = Ui.dp(a, 6);
            card.setPadding(glowPad, glowPad, glowPad, glowPad);

            int tileSize = cardWidthPx - Ui.dp(a, 4);
            FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(tileSize, tileSize, Gravity.CENTER);
            slot.addView(card, clp);

            ImageView iv = new ImageView(a);
            iv.setScaleType(ImageView.ScaleType.FIT_XY);
            card.addView(iv, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));

            TextView tv = Ui.text(a, "", 8, Ui.C0);
            tv.setVisibility(View.GONE);
            card.addView(tv, new FrameLayout.LayoutParams(Ui.WRAP, Ui.WRAP));

            TextView sub = Ui.text(a, "", 7, Ui.C1);
            sub.setVisibility(View.GONE);
            card.addView(sub, new FrameLayout.LayoutParams(Ui.WRAP, Ui.WRAP));

            return new PlatVH(slot, iv, tv, sub);
        }

        @Override
        public void onBindViewHolder(@NonNull PlatVH h, int pos) {
            boolean pinned = isPinnedPos(pos);
            Platforms.Spec s = pinned ? pinnedSpec : specAtCarouselPos(pos);
            h.itemView.setVisibility(View.VISIBLE);
            ViewGroup.LayoutParams slp = h.itemView.getLayoutParams();
            if (slp != null && slp.width != cardWidthPx) {
                slp.width = cardWidthPx;
                h.itemView.setLayoutParams(slp);
            }
            if (pinned) {
                if (pinnedOrbBmp != null && !pinnedOrbBmp.isRecycled()) {
                    h.badge.setImageBitmap(pinnedOrbBmp);
                } else if (s != null) {
                    h.badge.setImageBitmap(Platforms.badgeBitmap(a, s));
                }
            } else if (s != null) {
                h.badge.setImageBitmap(Platforms.badgeBitmap(a, s));
            }
            View card = ((ViewGroup) h.itemView).getChildAt(0);
            int tileSize = Math.max(Ui.dp(a, 100), cardWidthPx - Ui.dp(a, 4));
            ViewGroup.LayoutParams clp = card.getLayoutParams();
            if (clp != null && (clp.width != tileSize || clp.height != tileSize)) {
                clp.width = tileSize;
                clp.height = tileSize;
                card.setLayoutParams(clp);
            }
            card.animate().cancel();
            if (card != floatingCard) {
                card.setTranslationX(0f);
                card.setTranslationY(0f);
                card.setRotation(0f);
            }
            boolean isFocused = card.hasFocus();
            card.setScaleX(isFocused ? 1.14f : 1.0f);
            card.setScaleY(isFocused ? 1.14f : 1.0f);

            card.setOnFocusChangeListener((v, hasFocus) -> {
                if (hasFocus && touchScrolled) {
                    touchScrolled = false;
                    int p = h.getBindingAdapterPosition();
                    if (p != RecyclerView.NO_POSITION && p != centeredPos) {
                        RecyclerView.ViewHolder cvh = carousel.findViewHolderForAdapterPosition(centeredPos);
                        if (cvh != null && cvh.itemView != h.itemView) {
                            cvh.itemView.requestFocus();
                            return;
                        }
                    }
                }
                v.animate().cancel();
                v.animate()
                        .scaleX(hasFocus ? 1.14f : 1.0f)
                        .scaleY(hasFocus ? 1.14f : 1.0f)
                        .setDuration(220)
                        .setInterpolator(new DecelerateInterpolator(2.0f))
                        .start();
                if (hasFocus) {
                    int p = h.getBindingAdapterPosition();
                    if (p != RecyclerView.NO_POSITION && p != centeredPos) smoothCenterPlatform(p);
                }
            });
            card.setOnClickListener(v -> {
                int p = h.getBindingAdapterPosition();
                if (p == RecyclerView.NO_POSITION) return;
                if (p != centeredPos && v.isInTouchMode()) {
                    smoothCenterPlatform(p);
                } else if (isPinnedPos(p)) {
                    if (hasPinned()) {
                        UiSound.select();
                        EmulatorLauncher.launch(a, pinnedSpec, pinnedGame);
                    }
                } else {
                    Platforms.Spec target = specAtCarouselPos(p);
                    if (target != null) {
                        UiSound.select();
                        openPlatform(target);
                    }
                }
            });
            card.setOnLongClickListener(v -> {
                int p = h.getBindingAdapterPosition();
                if (p != RecyclerView.NO_POSITION) {
                    if (isPinnedPos(p)) showPinnedQuickMenu();
                    else {
                        Platforms.Spec target = specAtCarouselPos(p);
                        if (target != null) showPlatformQuickMenu(target);
                    }
                }
                return true;
            });
            card.setOnKeyListener((v, keyCode, ev) -> {
                if (keyCode == KeyEvent.KEYCODE_BUTTON_Y) {
                    if (ev.getAction() == KeyEvent.ACTION_UP) {
                        int p = h.getBindingAdapterPosition();
                        if (p != RecyclerView.NO_POSITION) {
                            if (isPinnedPos(p)) showPinnedQuickMenu();
                            else {
                                Platforms.Spec target = specAtCarouselPos(p);
                                if (target != null) showPlatformQuickMenu(target);
                            }
                        }
                    }
                    return true;
                }
                return false;
            });
        }

        @Override
        public int getItemCount() {
            return carouselCount();
        }
    }

    private static final class GameVH extends RecyclerView.ViewHolder {
        final ImageView cart;
        final TextView title;
        String boundCoverPath;

        GameVH(View root, ImageView cart, TextView title) {
            super(root);
            this.cart = cart;
            this.title = title;
        }
    }

    private final class GameAdapter extends RecyclerView.Adapter<GameVH> {
        @NonNull
        @Override
        public GameVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            FrameLayout cell = new FrameLayout(a);
            cell.setBackground(null);
            cell.setForeground(Ui.coverGlowFg(a, 6));
            cell.setFocusable(true);
            cell.setClickable(true);
            cell.setPadding(0, 0, 0, 0);
            RecyclerView.LayoutParams lp = new RecyclerView.LayoutParams(Ui.MATCH, Ui.dp(a, 150));
            lp.setMargins(0, 0, 0, 0);
            cell.setLayoutParams(lp);

            ImageView iv = new ImageView(a);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            cell.addView(iv, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH, Gravity.CENTER));

            TextView tv = Ui.text(a, "", 7, Ui.C0);
            tv.setVisibility(View.GONE);
            cell.addView(tv, new FrameLayout.LayoutParams(Ui.WRAP, Ui.WRAP));

            return new GameVH(cell, iv, tv);
        }

        @Override
        public void onBindViewHolder(@NonNull GameVH h, int pos) {
            RomStore.Game g = games.get(pos);
            h.title.setText(g.title);
            boolean sel = (pos == selectedGameIdx);
            h.itemView.setSelected(sel);
            h.itemView.animate().cancel();
            h.itemView.setScaleX(sel ? 1.12f : 1.0f);
            h.itemView.setScaleY(sel ? 1.12f : 1.0f);
            h.itemView.setZ(sel ? 14f : 0f);

            // Altura natural da capa (mosaico NSO: capas grudadas com tamanhos variados)
            String cpr = g.coverPath != null ? g.coverPath : "";
            float ratio = ratioFor(cpr);
            int cellH = Math.max(Ui.dp(a, 90), Math.round(colWidthPx * ratio));
            ViewGroup.LayoutParams vlp = h.itemView.getLayoutParams();
            if (vlp != null && vlp.height != cellH) {
                vlp.height = cellH;
                h.itemView.setLayoutParams(vlp);
            }

            // Capa 2D arredondada estilo Nintendo Switch Online (ou placeholder Aero com titulo)
            String cp = g.coverPath != null ? g.coverPath : "";
            String cacheKey = cp.isEmpty() ? ("ph:" + (openSpec != null ? openSpec.id : "") + ":" + g.title) : cp;
            h.boundCoverPath = cacheKey;
            Bitmap cached = cartCache.get(cacheKey);
            if (cached != null && !cached.isRecycled()) {
                h.cart.setImageBitmap(cached);
            } else if (cp.isEmpty()) {
                Bitmap ph = Platforms.placeholderCoverBitmap(openSpec, g.title);
                cartCache.put(cacheKey, ph);
                h.cart.setImageBitmap(ph);
            } else {
                h.cart.setImageBitmap(Platforms.placeholderCoverBitmap(openSpec, g.title));
                final String path = cp;
                final String key = cacheKey;
                Sh.bg(() -> {
                    Bitmap coverBmp = null;
                    try {
                        if (new File(path).isFile()) {
                            Bitmap raw = BitmapFactory.decodeFile(path);
                            if (raw != null) {
                                coverBmp = Platforms.mosaicCoverBitmap(raw);
                                raw.recycle();
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                    if (coverBmp != null) {
                        cartCache.put(key, coverBmp);
                        final Bitmap finalBmp = coverBmp;
                        Sh.main(() -> {
                            if (key.equals(h.boundCoverPath)) {
                                h.cart.setImageBitmap(finalBmp);
                            }
                        });
                    }
                });
            }

            h.itemView.setOnFocusChangeListener((v, hasFocus) -> {
                v.animate().cancel();
                v.animate().scaleX(hasFocus ? 1.12f : 1.0f)
                        .scaleY(hasFocus ? 1.12f : 1.0f)
                        .setDuration(200)
                        .setInterpolator(new DecelerateInterpolator(2.0f))
                        .start();
                v.setZ(hasFocus ? 14f : 0f);
                if (hasFocus) {
                    int p = h.getBindingAdapterPosition();
                    if (p != RecyclerView.NO_POSITION && p != selectedGameIdx) {
                        int old = selectedGameIdx;
                        selectedGameIdx = p;
                        RecyclerView.ViewHolder oldVh = old >= 0 ? gamesList.findViewHolderForAdapterPosition(old) : null;
                        if (oldVh != null) oldVh.itemView.setSelected(false);
                        v.setSelected(true);
                        showGameDetail(games.get(p));
                    }
                }
            });
            h.itemView.setOnClickListener(v -> {
                int p = h.getBindingAdapterPosition();
                if (p == RecyclerView.NO_POSITION || openSpec == null) return;
                if (p != selectedGameIdx && v.isInTouchMode()) {
                    int old = selectedGameIdx;
                    selectedGameIdx = p;
                    RecyclerView.ViewHolder oldVh = old >= 0 ? gamesList.findViewHolderForAdapterPosition(old) : null;
                    if (oldVh != null) oldVh.itemView.setSelected(false);
                    v.setSelected(true);
                    showGameDetail(games.get(p));
                } else {
                    UiSound.select();
                    EmulatorLauncher.launch(a, openSpec, games.get(p));
                }
            });
            h.itemView.setOnLongClickListener(v -> {
                int p = h.getBindingAdapterPosition();
                if (p != RecyclerView.NO_POSITION) showGameMenu(games.get(p));
                return true;
            });
            h.itemView.setOnKeyListener((v, keyCode, ev) -> {
                int p = h.getBindingAdapterPosition();
                if (p == RecyclerView.NO_POSITION) return false;
                if (ev.getAction() == KeyEvent.ACTION_DOWN) {
                    if (keyCode == KeyEvent.KEYCODE_DPAD_UP
                            || keyCode == KeyEvent.KEYCODE_DPAD_DOWN
                            || keyCode == KeyEvent.KEYCODE_DPAD_LEFT
                            || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
                        return navigateMosaic(p, v, keyCode);
                    }
                }
                if (keyCode == KeyEvent.KEYCODE_BUTTON_Y) {
                    if (ev.getAction() == KeyEvent.ACTION_UP) showGameMenu(games.get(p));
                    return true;
                }
                return false;
            });
        }

        @Override
        public int getItemCount() {
            return games.size();
        }
    }

    private static int spanOf(View child) {
        if (child != null && child.getLayoutParams() instanceof StaggeredGridLayoutManager.LayoutParams) {
            return ((StaggeredGridLayoutManager.LayoutParams) child.getLayoutParams()).getSpanIndex();
        }
        return -1;
    }

    private void focusGameAt(int targetPos) {
        if (targetPos < 0 || targetPos >= games.size()) return;
        RecyclerView.ViewHolder vh = gamesList.findViewHolderForAdapterPosition(targetPos);
        if (vh != null) {
            // Garante que o item fique visivel dentro da area util (fora do fade superior/inferior)
            int top = vh.itemView.getTop();
            int bot = vh.itemView.getBottom();
            int padTop = gamesList.getPaddingTop();
            int padBot = gamesList.getPaddingBottom();
            int visH = gamesList.getHeight();
            if (top < padTop) {
                gamesList.smoothScrollBy(0, top - padTop - Ui.dp(a, 10));
            } else if (bot > visH - padBot) {
                gamesList.smoothScrollBy(0, bot - (visH - padBot) + Ui.dp(a, 10));
            }
            vh.itemView.requestFocus();
        } else {
            gamesList.scrollToPosition(targetPos);
            gamesList.post(() -> {
                RecyclerView.ViewHolder vh2 = gamesList.findViewHolderForAdapterPosition(targetPos);
                if (vh2 != null) vh2.itemView.requestFocus();
            });
        }
    }

    /**
     * Navegacao D-pad deterministica no mosaico (StaggeredGridLayoutManager):
     * respeita colunas verticais e garante alcance a 100% dos jogos (inclusive o ultimo da lista).
     */
    private boolean navigateMosaic(int p, View cur, int keyCode) {
        int n = games.size();
        if (n <= 1) return true;
        int mySpan = spanOf(cur);
        float myCy = (cur.getTop() + cur.getBottom()) * 0.5f;
        int myH = Math.max(1, cur.getHeight());
        int count = gamesList.getChildCount();

        if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
            if (mySpan >= 0 && mySpan < gridCols - 1) {
                int bestPos = -1;
                float bestDy = Float.MAX_VALUE;
                for (int i = 0; i < count; i++) {
                    View ch = gamesList.getChildAt(i);
                    int cp = gamesList.getChildAdapterPosition(ch);
                    if (cp == RecyclerView.NO_POSITION || cp == p) continue;
                    if (spanOf(ch) == mySpan + 1) {
                        float dy = Math.abs(((ch.getTop() + ch.getBottom()) * 0.5f) - myCy);
                        if (dy < bestDy) {
                            bestDy = dy;
                            bestPos = cp;
                        }
                    }
                }
                if (bestPos >= 0 && bestDy <= myH * 1.15f) {
                    focusGameAt(bestPos);
                    return true;
                }
            }
            if (p < n - 1) focusGameAt(p + 1);
            return true;
        }

        if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
            if (mySpan > 0) {
                int bestPos = -1;
                float bestDy = Float.MAX_VALUE;
                for (int i = 0; i < count; i++) {
                    View ch = gamesList.getChildAt(i);
                    int cp = gamesList.getChildAdapterPosition(ch);
                    if (cp == RecyclerView.NO_POSITION || cp == p) continue;
                    if (spanOf(ch) == mySpan - 1) {
                        float dy = Math.abs(((ch.getTop() + ch.getBottom()) * 0.5f) - myCy);
                        if (dy < bestDy) {
                            bestDy = dy;
                            bestPos = cp;
                        }
                    }
                }
                if (bestPos >= 0 && bestDy <= myH * 1.15f) {
                    focusGameAt(bestPos);
                    return true;
                }
            }
            if (p > 0) focusGameAt(p - 1);
            return true;
        }

        if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
            // 1) Proximo item na mesma coluna (abaixo do atual)
            int bestSameCol = -1;
            int maxMounted = -1;
            for (int i = 0; i < count; i++) {
                View ch = gamesList.getChildAt(i);
                int cp = gamesList.getChildAdapterPosition(ch);
                if (cp == RecyclerView.NO_POSITION) continue;
                if (cp > maxMounted) maxMounted = cp;
                if (cp > p && spanOf(ch) == mySpan && ch.getTop() >= cur.getTop()) {
                    if (bestSameCol < 0 || cp < bestSameCol) bestSameCol = cp;
                }
            }
            if (bestSameCol >= 0) {
                focusGameAt(bestSameCol);
                return true;
            }
            // 2) Ainda existem itens nao montados abaixo: rola para revelar e focar
            if (maxMounted < n - 1) {
                focusGameAt(Math.min(n - 1, p + gridCols));
                return true;
            }
            // 3) Fim da lista: se existe qualquer jogo restante abaixo em outra coluna (ex: ultimo item solto), vai para ele
            int bestBelow = -1;
            int bestSpanDist = Integer.MAX_VALUE;
            for (int i = 0; i < count; i++) {
                View ch = gamesList.getChildAt(i);
                int cp = gamesList.getChildAdapterPosition(ch);
                if (cp == RecyclerView.NO_POSITION || cp <= p) continue;
                if (ch.getBottom() > cur.getBottom() + Ui.dp(a, 6) || cp == n - 1) {
                    int sDist = Math.abs(spanOf(ch) - mySpan);
                    if (sDist < bestSpanDist || (sDist == bestSpanDist && cp > bestBelow)) {
                        bestSpanDist = sDist;
                        bestBelow = cp;
                    }
                }
            }
            if (bestBelow >= 0) {
                focusGameAt(bestBelow);
            }
            return true;
        }

        if (keyCode == KeyEvent.KEYCODE_DPAD_UP) {
            int bestSameCol = -1;
            int minMounted = Integer.MAX_VALUE;
            for (int i = 0; i < count; i++) {
                View ch = gamesList.getChildAt(i);
                int cp = gamesList.getChildAdapterPosition(ch);
                if (cp == RecyclerView.NO_POSITION) continue;
                if (cp < minMounted) minMounted = cp;
                if (cp < p && spanOf(ch) == mySpan && ch.getTop() <= cur.getTop()) {
                    if (bestSameCol < 0 || cp > bestSameCol) bestSameCol = cp;
                }
            }
            if (bestSameCol >= 0) {
                focusGameAt(bestSameCol);
                return true;
            }
            if (minMounted > 0) {
                focusGameAt(Math.max(0, p - gridCols));
                return true;
            }
            return true;
        }
        return false;
    }

    void jumpCurrentByLetter(int delta) {
        if (games.isEmpty()) return;
        int cur = Math.max(0, Math.min(games.size() - 1, selectedGameIdx));
        jumpByLetter(cur, delta);
    }

    private static char initialLetter(String title) {
        if (title == null || title.isEmpty()) return '#';
        String n = Normalizer.normalize(title, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toUpperCase(Locale.ROOT).trim();
        if (n.isEmpty()) return '#';
        char ch = n.charAt(0);
        return (ch >= 'A' && ch <= 'Z') ? ch : '#';
    }

    /** Pula para o primeiro jogo da proxima letra (delta=+1) ou letra anterior (delta=-1). */
    private void jumpByLetter(int currentPos, int delta) {
        if (games.size() <= 1) return;
        List<Integer> starts = new ArrayList<>();
        List<Character> letters = new ArrayList<>();
        char last = 0;
        for (int i = 0; i < games.size(); i++) {
            char c = initialLetter(games.get(i).title);
            if (starts.isEmpty() || c != last) {
                starts.add(i);
                letters.add(c);
                last = c;
            }
        }
        if (starts.size() <= 1) return;

        char curLetter = initialLetter(games.get(currentPos).title);
        int groupIdx = 0;
        for (int i = 0; i < letters.size(); i++) {
            if (letters.get(i) == curLetter) {
                groupIdx = i;
                break;
            }
        }
        int nextGroup = (groupIdx + delta) % starts.size();
        if (nextGroup < 0) nextGroup += starts.size();

        final int targetIdx = starts.get(nextGroup);
        final char targetChar = letters.get(nextGroup);

        int old = selectedGameIdx;
        selectedGameIdx = targetIdx;
        RecyclerView.ViewHolder oldVh = old >= 0 ? gamesList.findViewHolderForAdapterPosition(old) : null;
        if (oldVh != null) oldVh.itemView.setSelected(false);

        RecyclerView.LayoutManager lm = gamesList.getLayoutManager();
        if (lm instanceof StaggeredGridLayoutManager) {
            ((StaggeredGridLayoutManager) lm).scrollToPositionWithOffset(targetIdx, 0);
        } else if (lm instanceof LinearLayoutManager) {
            ((LinearLayoutManager) lm).scrollToPositionWithOffset(targetIdx, 0);
        }
        showGameDetail(games.get(targetIdx));

        letterBadge.setText(String.valueOf(targetChar));
        letterBadge.setVisibility(View.VISIBLE);
        badgeHandler.removeCallbacks(hideBadge);
        badgeHandler.postDelayed(hideBadge, 700);

        gamesList.post(() -> {
            RecyclerView.ViewHolder vh = gamesList.findViewHolderForAdapterPosition(targetIdx);
            if (vh != null) {
                vh.itemView.setSelected(true);
                vh.itemView.requestFocus();
            }
        });
    }

    /** Icone vetorial de chip eletronico (CPU) na estetica Aero ao lado do core/emulador. */
    static final class ChipIconView extends View {
        private final android.graphics.Paint strokeP = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Paint fillP = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.RectF body = new android.graphics.RectF();
        private final android.graphics.RectF core = new android.graphics.RectF();

        ChipIconView(android.content.Context c) {
            super(c);
            setFocusable(false);
            strokeP.setStyle(android.graphics.Paint.Style.STROKE);
            strokeP.setStrokeCap(android.graphics.Paint.Cap.ROUND);
            strokeP.setColor(0xFF8CD8FF);
            fillP.setStyle(android.graphics.Paint.Style.FILL);
            fillP.setColor(0x668CD8FF);
        }

        @Override
        protected void onDraw(android.graphics.Canvas cv) {
            float s = Math.min(getWidth(), getHeight());
            if (s <= 4f) return;
            float cx = getWidth() * 0.5f;
            float cy = getHeight() * 0.5f;
            float half = s * 0.30f;
            float pin = s * 0.16f;
            float sw = Math.max(1.3f, s * 0.085f);
            strokeP.setStrokeWidth(sw);

            boolean light = Ui.isLightTheme();
            int strokeCol = light ? 0xFF0D4A9E : 0xFF8CD8FF;
            int fillCol = light ? 0x440D4A9E : 0x668CD8FF;
            int coreCol = light ? 0xCC1E3A8A : 0xCCBEEFFF;
            strokeP.setColor(strokeCol);
            fillP.setColor(fillCol);

            // 3 pinos em cada um dos 4 lados
            float[] offsets = {-half * 0.55f, 0f, half * 0.55f};
            for (float o : offsets) {
                cv.drawLine(cx + o, cy - half - pin, cx + o, cy - half, strokeP);
                cv.drawLine(cx + o, cy + half, cx + o, cy + half + pin, strokeP);
                cv.drawLine(cx - half - pin, cy + o, cx - half, cy + o, strokeP);
                cv.drawLine(cx + half, cy + o, cx + half + pin, cy + o, strokeP);
            }

            // Corpo do chip e nucleo interno
            body.set(cx - half, cy - half, cx + half, cy + half);
            float rad = s * 0.09f;
            cv.drawRoundRect(body, rad, rad, fillP);
            cv.drawRoundRect(body, rad, rad, strokeP);

            float ch = half * 0.44f;
            core.set(cx - ch, cy - ch, cx + ch, cy + ch);
            fillP.setColor(coreCol);
            cv.drawRoundRect(core, rad * 0.5f, rad * 0.5f, fillP);
            fillP.setColor(fillCol);
        }
    }
}
