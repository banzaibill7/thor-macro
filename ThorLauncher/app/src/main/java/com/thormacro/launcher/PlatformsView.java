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
    private final LauncherActivity a;
    private final FrameLayout root;

    // ---------- Nivel 1: Carrossel de Plataformas ----------
    private final LinearLayout platPane;
    private final RecyclerView carousel;
    private final LinearLayoutManager carouselLm;
    private final PlatAdapter platAdapter = new PlatAdapter();
    private final LinearLayout emptyBox;
    private final List<Platforms.Spec> enabledSpecs = new ArrayList<>();
    private final Map<String, Integer> gameCounts = new HashMap<>();
    private int cardWidthPx;
    private int centeredPos = 0;

    // ---------- Nivel 2: Jogos da Plataforma ----------
    private final FrameLayout gamesPane;
    private final ImageView bgScreenshot;
    private final View bgScrim;
    private final TextView gamesTitle, gamesEmuInfo, scrapeBanner;
    private final RecyclerView gamesList;
    private final int gridCols;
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

    PlatformsView(LauncherActivity a) {
        this.a = a;
        root = new FrameLayout(a);

        // ==================== NIVEL 1: CARROSSEL 3D ESFERICO ====================
        platPane = Ui.vbox(a);
        platPane.setBackground(null);
        platPane.setClipChildren(false);
        platPane.setPadding(Ui.dp(a, 4), Ui.dp(a, 2), Ui.dp(a, 4), Ui.dp(a, 2));

        cardWidthPx = Ui.dp(a, 144);
        carousel = new RecyclerView(a);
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
            if (w > cardWidthPx) {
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
                if (newState == RecyclerView.SCROLL_STATE_IDLE) updateCarouselVisuals();
            }
        });

        FrameLayout body = new FrameLayout(a);
        body.addView(carousel, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));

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

        platPane.addView(body, new LinearLayout.LayoutParams(Ui.MATCH, 0, 1f));
        root.addView(platPane, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));

        // ==================== NIVEL 2: JOGOS DA PLATAFORMA (NSO x PS5) ====================
        gamesPane = new FrameLayout(a);
        gamesPane.setBackground(null);
        gamesPane.setVisibility(View.GONE);

        // Camada 0: Screenshot no fundo difuso (estilo PS5)
        bgScreenshot = new ImageView(a);
        bgScreenshot.setScaleType(ImageView.ScaleType.CENTER_CROP);
        bgScreenshot.setAlpha(0.45f);
        bgScreenshot.setVisibility(View.GONE);
        gamesPane.addView(bgScreenshot, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));

        // Camada 1: Gradiente atmosferico escuro por cima do screenshot
        bgScrim = new View(a);
        bgScrim.setBackground(new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x77060B18, 0xBB081024, 0xE6050914}));
        bgScrim.setVisibility(View.GONE);
        gamesPane.addView(bgScrim, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));

        // Camada 2: Conteudo principal (cabecalho translucido, grid NSO de capas, legenda)
        LinearLayout gamesContent = Ui.vbox(a);
        gamesContent.setPadding(Ui.dp(a, 4), Ui.dp(a, 4), Ui.dp(a, 4), Ui.dp(a, 4));
        gamesContent.setClipChildren(false);

        // Cabecalho translucido (apenas toque / informativo)
        LinearLayout gHead = Ui.hbox(a);
        gHead.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        gHead.setBackground(Ui.box(a, Ui.C0, Ui.C0, 0));
        gHead.setPadding(Ui.dp(a, 10), Ui.dp(a, 6), Ui.dp(a, 10), Ui.dp(a, 6));

        TextView backTouch = Ui.text(a, "< ", 10, Ui.C0);
        backTouch.setOnClickListener(v -> closePlatform());
        backTouch.setFocusable(false);
        gamesTitle = Ui.text(a, "", 9.5f, Ui.C0);
        gamesTitle.setTypeface(Ui.fontBold);
        gamesTitle.setSingleLine(true);
        gamesTitle.setEllipsize(TextUtils.TruncateAt.END);
        gamesEmuInfo = Ui.text(a, "", 7.5f, 0xFF8CD8FF);
        gamesEmuInfo.setSingleLine(true);
        gamesEmuInfo.setEllipsize(TextUtils.TruncateAt.END);

        gHead.addView(backTouch, Ui.lp(Ui.WRAP, Ui.WRAP));
        gHead.addView(gamesTitle, Ui.lpw(1));
        gHead.addView(gamesEmuInfo, Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), a, 8, 0, 0, 0));
        gamesContent.addView(gHead, Ui.lp(Ui.MATCH, Ui.WRAP));

        scrapeBanner = Ui.text(a, "", 7.5f, Ui.C0);
        scrapeBanner.setBackground(Ui.box(a, Ui.C2, Ui.C0, 1));
        scrapeBanner.setPadding(Ui.dp(a, 8), Ui.dp(a, 5), Ui.dp(a, 8), Ui.dp(a, 5));
        scrapeBanner.setVisibility(View.GONE);
        scrapeBanner.setOnClickListener(v -> cancelScrape.set(true));
        gamesContent.addView(scrapeBanner, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 0, 4, 0, 0));

        // Mosaico compacto estilo Nintendo Switch Online (capas grudadas, alturas variadas, zoom + Outer Glow no foco)
        FrameLayout gridWrap = new FrameLayout(a);
        gridWrap.setClipChildren(false);
        int widthPx = a.getResources().getDisplayMetrics().widthPixels;
        int widthDp = Math.round(widthPx / a.getResources().getDisplayMetrics().density);
        gridCols = Math.max(4, Math.min(6, widthDp / 112));
        int gp = Ui.dp(a, 8);
        colWidthPx = Math.max(Ui.dp(a, 80), (widthPx - gp * 2 - Ui.dp(a, 24)) / gridCols);

        gamesList = new RecyclerView(a);
        StaggeredGridLayoutManager sglm = new StaggeredGridLayoutManager(gridCols, StaggeredGridLayoutManager.VERTICAL);
        sglm.setGapStrategy(StaggeredGridLayoutManager.GAP_HANDLING_NONE);
        gamesList.setLayoutManager(sglm);
        gamesList.setAdapter(gameAdapter);
        gamesList.setOverScrollMode(View.OVER_SCROLL_NEVER);
        gamesList.setItemAnimator(null);
        gamesList.setItemViewCacheSize(24);
        gamesList.setPadding(gp, gp, gp, gp);
        gamesList.setClipToPadding(false);
        gamesList.setClipChildren(false);
        gamesList.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or_, ob) -> {
            int avail = (r - l) - gamesList.getPaddingLeft() - gamesList.getPaddingRight();
            int cw = avail / Math.max(1, gridCols);
            if (cw > Ui.dp(a, 60) && Math.abs(cw - colWidthPx) > 2) {
                colWidthPx = cw;
                gamesList.post(gameAdapter::notifyDataSetChanged);
            }
        });
        gridWrap.addView(gamesList, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));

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

        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(Ui.MATCH, 0, 1f);
        slp.topMargin = Ui.dp(a, 6);
        gamesContent.addView(gridWrap, slp);

        // Rodape de legenda (nao selecionavel pelo D-pad)
        LinearLayout gFoot = Ui.hbox(a);
        gFoot.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        TextView gLegend = Ui.text(a, "B: Jogar  A: Voltar  LT/RT: Letra  Y: Opcoes  Sel.: Config", 7, Ui.C1);
        gLegend.setSingleLine(true);
        gLegend.setEllipsize(TextUtils.TruncateAt.END);
        gLegend.setClickable(true);
        gLegend.setOnClickListener(v -> showOpenPlatformMenu());
        gFoot.addView(gLegend, Ui.lp(Ui.MATCH, Ui.WRAP));
        gamesContent.addView(gFoot, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 2, 6, 2, 0));

        gamesPane.addView(gamesContent, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
        root.addView(gamesPane, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));

        reloadPlatforms();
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
                if (!carousel.isInTouchMode() && !enabledSpecs.isEmpty()) {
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
        Sh.bg(() -> {
            Map<String, Integer> counts = new HashMap<>();
            for (Platforms.Spec s : enabledSpecs) {
                counts.put(s.id, RomStore.loadCached(a, s.id).size());
            }
            Sh.main(() -> {
                gameCounts.clear();
                gameCounts.putAll(counts);
                platAdapter.notifyDataSetChanged();
                boolean empty = enabledSpecs.isEmpty();
                emptyBox.setVisibility(empty ? View.VISIBLE : View.GONE);
                carousel.setVisibility(empty ? View.GONE : View.VISIBLE);
                if (!empty) {
                    if (centeredPos >= enabledSpecs.size()) centeredPos = enabledSpecs.size() - 1;
                    if (centeredPos < 0) centeredPos = 0;
                    carousel.post(() -> {
                        carouselLm.scrollToPositionWithOffset(centeredPos, 0);
                        carousel.post(this::updateCarouselVisuals);
                    });
                }
            });
        });
    }

    /** Rola suavemente centralizando exatamente o item alvo no meio da esfera (sem tranco de snap). */
    private void smoothCenterPlatform(int pos) {
        if (pos < 0 || pos >= enabledSpecs.size()) return;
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
        if (enabledSpecs.isEmpty() || carousel.getWidth() == 0) return;
        float density = a.getResources().getDisplayMetrics().density;
        float camDist = 7000f * density;
        // Esfera maior: mostra centro + vizinhos + mais um icone quase sumindo em cada ponta
        float radius = cardWidthPx * 1.62f;
        float stepRad = 0.48f; // ~27.5 graus por item
        float maxRad = 1.48f;  // ~85 graus
        float arcDrop = Ui.dp(a, 16);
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

            // Projecao esferica suave para dentro da tela
            float sphereX = radius * sinT;
            child.setCameraDistance(camDist);
            child.setPivotX(child.getWidth() * 0.5f);
            child.setPivotY(child.getHeight() * 0.5f);
            child.setTranslationX(sphereX - linearX);
            child.setTranslationY((1f - cosT) * arcDrop);
            child.setTranslationZ(-(1f - cosT) * radius * 0.55f);
            child.setRotationY((float) Math.toDegrees(theta) * 0.85f);
            child.setZ(cosT * 28f);

            // Escala continua da esfera (o zoom extra do item central anima suavemente no card interno)
            float scale = Math.max(0.56f, 0.56f + 0.44f * cosT);
            child.setScaleX(scale);
            child.setScaleY(scale);

            // Fade-out longo e suave ate a 3a posicao em cada extremidade (sem empilhamento)
            float edgeFade = Math.max(0f, Math.min(1f, (3.20f - absSigned) / 1.55f));
            float alpha = edgeFade * edgeFade * Math.max(0f, (float) Math.pow(Math.max(0f, cosT), 0.75));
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
    }

    // ==================== ABRIR / FECHAR PLATAFORMA ====================

    private void openPlatform(Platforms.Spec spec) {
        int idx = enabledSpecs.indexOf(spec);
        if (idx >= 0) centeredPos = idx;
        cartCache.evictAll();
        ssCache.evictAll();
        openSpec = spec;
        platPane.setVisibility(View.GONE);
        gamesPane.setVisibility(View.VISIBLE);
        selectedGameIdx = -1;
        updateGamesHeader();
        loadPlatformGames(spec, false);
    }

    private void closePlatform() {
        cancelScrape.set(true);
        int restorePos = centeredPos;
        if (openSpec != null) {
            int idx = enabledSpecs.indexOf(openSpec);
            if (idx >= 0) restorePos = idx;
        }
        openSpec = null;
        gamesPane.setVisibility(View.GONE);
        platPane.setVisibility(View.VISIBLE);
        centeredPos = Math.max(0, Math.min(enabledSpecs.size() - 1, restorePos));
        final int targetPos = centeredPos;
        platAdapter.notifyDataSetChanged();
        carousel.post(() -> {
            carouselLm.scrollToPositionWithOffset(targetPos, 0);
            carousel.post(() -> {
                centeredPos = targetPos;
                updateCarouselVisuals();
                if (!carousel.isInTouchMode()) {
                    RecyclerView.ViewHolder vh = carousel.findViewHolderForAdapterPosition(targetPos);
                    if (vh != null) vh.itemView.requestFocus();
                }
            });
        });
    }

    private void updateGamesHeader() {
        if (openSpec == null) return;
        RomStore.Game cur = (selectedGameIdx >= 0 && selectedGameIdx < games.size()) ? games.get(selectedGameIdx) : null;
        if (cur != null) {
            gamesTitle.setText(openSpec.badge + "  •  " + cur.title);
        } else {
            gamesTitle.setText(openSpec.name.toUpperCase() + " (" + games.size() + ")");
        }
        Platforms.EmuPreset emu = Platforms.resolveEmulatorForGame(a, openSpec, cur);
        boolean custom = cur != null && Platforms.hasGameEmulator(a, cur);
        gamesEmuInfo.setText(emu != null ? ((custom ? "*" : "") + emu.name) : "SEM EMULADOR");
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
                    focusContent();
                }
            });
        });
    }

    private void showGameDetail(RomStore.Game g) {
        updateGamesHeader();
        if (g == null) {
            bgScreenshot.setImageBitmap(null);
            bgScreenshot.setVisibility(View.GONE);
            bgScrim.setVisibility(View.GONE);
            return;
        }

        // Screenshot no fundo com opacidade baixa + leve camada escura
        if (g.screenshotPath != null && !g.screenshotPath.isEmpty()) {
            Bitmap cachedSs = ssCache.get(g.screenshotPath);
            if (cachedSs != null && !cachedSs.isRecycled()) {
                bgScreenshot.setImageBitmap(cachedSs);
                bgScreenshot.setVisibility(View.VISIBLE);
                bgScrim.setVisibility(View.VISIBLE);
            } else {
                final String ssPath = g.screenshotPath;
                Sh.bg(() -> {
                    Bitmap b = null;
                    try {
                        if (new File(ssPath).isFile()) b = BitmapFactory.decodeFile(ssPath);
                    } catch (Throwable ignored) {
                    }
                    final Bitmap bmp = b;
                    if (bmp != null) ssCache.put(ssPath, bmp);
                    Sh.main(() -> {
                        if (selectedGameIdx >= 0 && selectedGameIdx < games.size()
                                && ssPath.equals(games.get(selectedGameIdx).screenshotPath)) {
                            if (bmp != null) {
                                bgScreenshot.setImageBitmap(bmp);
                                bgScreenshot.setVisibility(View.VISIBLE);
                                bgScrim.setVisibility(View.VISIBLE);
                            } else {
                                bgScreenshot.setImageBitmap(null);
                                bgScreenshot.setVisibility(View.GONE);
                                bgScrim.setVisibility(View.GONE);
                            }
                        }
                    });
                });
            }
        } else {
            bgScreenshot.setImageBitmap(null);
            bgScreenshot.setVisibility(View.GONE);
            bgScrim.setVisibility(View.GONE);
        }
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
        String[] items = {
                "JOGAR",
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
                    pickEmulator(spec, g);
                    break;
                case 2:
                    showCoverPicker(spec, g);
                    break;
                case 3:
                    pickEmulator(spec, null);
                    break;
                default:
                    break;
            }
        });
    }

    /** Popup com as capas do SteamGridDB para o usuario escolher qual usar neste jogo. */
    private void showCoverPicker(Platforms.Spec spec, RomStore.Game g) {
        if (Prefs.getString(a, Scraper.PREF_SGDB_KEY, "").trim().isEmpty()) {
            Ui.toast(a, "Configure a API Key do SteamGridDB em Configs > Scraper");
            a.openScraperSection();
            return;
        }
        LinearLayout panel = Ui.vbox(a);
        panel.setBackground(Ui.box(a, Ui.C2, Ui.C0, 2));
        int pad = Ui.dp(a, 12);
        panel.setPadding(pad, pad, pad, pad);

        TextView title = Ui.text(a, "ESCOLHER CAPA", 10, Ui.C0);
        title.setTypeface(Ui.fontBold);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        panel.addView(title, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 2, 0, 2, 4));

        TextView status = Ui.text(a, "Buscando capas de \"" + g.title + "\"...", 7.5f, Ui.C1);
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

        int maxH = (int) (a.getResources().getDisplayMetrics().heightPixels * 0.62f);
        panel.addView(rv, Ui.lp(Ui.MATCH, maxH));

        TextView cancel = Ui.button(a, "CANCELAR", v -> d.dismiss());
        panel.addView(cancel, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 0, 8, 0, 0));

        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        d.setContentView(panel);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int screenW = a.getResources().getDisplayMetrics().widthPixels;
            w.setLayout((int) (screenW * 0.94f), Ui.WRAP);
        }
        d.show();
        cancel.requestFocus();

        Sh.bg(() -> {
            Scraper.GridChoices ch = Scraper.listGridOptions(a, g);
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
        LinearLayout panel = Ui.vbox(a);
        panel.setBackground(Ui.box(a, Ui.C2, Ui.C0, 4));
        int pad = Ui.dp(a, 12);
        panel.setPadding(pad, pad, pad, pad);

        panel.addView(Ui.text(a, "ESCOLHER PLATAFORMAS", 9, Ui.C0),
                Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 0, 0, 0, 8));

        ScrollView sv = new ScrollView(a);
        LinearLayout list = Ui.vbox(a);
        sv.addView(list);
        for (Platforms.Spec s : Platforms.ALL) {
            TextView b = Ui.button(a, "", null);
            b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            b.setTextSize(8);
            b.setSingleLine(true);
            b.setEllipsize(TextUtils.TruncateAt.END);
            Runnable sync = () -> {
                boolean on = selected.contains(s.id);
                b.setText((on ? "[X] " : "[ ] ") + s.name);
                b.setSelected(on);
            };
            sync.run();
            b.setOnClickListener(v -> {
                if (!selected.remove(s.id)) selected.add(s.id);
                sync.run();
            });
            list.addView(b, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 0, 2, 0, 2));
        }

        int maxH = (int) (a.getResources().getDisplayMetrics().heightPixels * 0.56f);
        panel.addView(sv, Ui.lp(Ui.MATCH, maxH));

        final Dialog d = new Dialog(a);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        d.setContentView(panel);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int screenW = a.getResources().getDisplayMetrics().widthPixels;
            w.setLayout(Math.min(Ui.dp(a, 400), (int) (screenW * 0.92f)), Ui.WRAP);
        }

        LinearLayout row = Ui.hbox(a);
        TextView cancel = Ui.button(a, "CANCELAR", v -> d.dismiss());
        TextView save = Ui.button(a, "SALVAR", v -> {
            RomStore.setEnabledPlatformIds(a, selected);
            d.dismiss();
            reloadPlatforms();
        });
        row.addView(cancel, Ui.margins(Ui.lpw(1), a, 0, 0, 4, 0));
        row.addView(save, Ui.margins(Ui.lpw(1), a, 4, 0, 0, 0));
        panel.addView(row, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 0, 8, 0, 0));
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
            Platforms.Spec s = enabledSpecs.get(pos);
            h.itemView.setVisibility(View.VISIBLE);
            h.badge.setImageBitmap(Platforms.badgeBitmap(a, s));
            View card = ((ViewGroup) h.itemView).getChildAt(0);
            card.animate().cancel();
            boolean isFocused = card.hasFocus();
            card.setScaleX(isFocused ? 1.13f : 1.0f);
            card.setScaleY(isFocused ? 1.13f : 1.0f);

            card.setOnFocusChangeListener((v, hasFocus) -> {
                v.animate().cancel();
                v.animate()
                        .scaleX(hasFocus ? 1.13f : 1.0f)
                        .scaleY(hasFocus ? 1.13f : 1.0f)
                        .setDuration(220)
                        .setInterpolator(new DecelerateInterpolator(2.0f))
                        .start();
                if (hasFocus) {
                    int p = h.getBindingAdapterPosition();
                    if (p != RecyclerView.NO_POSITION) smoothCenterPlatform(p);
                }
            });
            card.setOnClickListener(v -> {
                int p = h.getBindingAdapterPosition();
                if (p == RecyclerView.NO_POSITION) return;
                if (p != centeredPos && v.isInTouchMode()) {
                    smoothCenterPlatform(p);
                } else {
                    openPlatform(enabledSpecs.get(p));
                }
            });
            card.setOnLongClickListener(v -> {
                int p = h.getBindingAdapterPosition();
                if (p != RecyclerView.NO_POSITION) showPlatformQuickMenu(enabledSpecs.get(p));
                return true;
            });
            card.setOnKeyListener((v, keyCode, ev) -> {
                if (keyCode == KeyEvent.KEYCODE_BUTTON_Y) {
                    if (ev.getAction() == KeyEvent.ACTION_UP) {
                        int p = h.getBindingAdapterPosition();
                        if (p != RecyclerView.NO_POSITION) showPlatformQuickMenu(enabledSpecs.get(p));
                    }
                    return true;
                }
                return false;
            });
        }

        @Override
        public int getItemCount() {
            return enabledSpecs.size();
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
                    // Trava o cursor na primeira e ultima linha da grade para nao escapar
                    if (keyCode == KeyEvent.KEYCODE_DPAD_UP && p < gridCols) return true;
                    int lastRowStart = ((games.size() - 1) / gridCols) * gridCols;
                    if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN && p >= lastRowStart) return true;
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
}
