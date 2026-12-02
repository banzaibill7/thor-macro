package com.thormacro.launcher;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.drawable.ColorDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Aba HOME: 3 sub-abas indicadas por 3 bolinhas minimalistas no topo (trocadas por LT/RT ou toque):
 * - PLATAFORMAS (carrossel 3D de consoles -> grid de capas)
 * - JOGOS ANDROID (grid compacto sem caixa e sem titulo, com zoom + Outer Glow no foco)
 * - APPS ANDROID (grid estilo Android adaptado ao tema com Outer Glow)
 */
final class AppsTab implements LauncherActivity.Tab {
    static final int MODE_PLATFORMS = 0;
    static final int MODE_GAMES = 1;
    static final int MODE_APPS = 2;
    private static final int MODE_COUNT = 3;

    private final LauncherActivity a;
    private final FrameLayout root;
    private final DotView[] modeDots = new DotView[MODE_COUNT];
    private LinearLayout hudGameLeft, hudGameRight;
    private TextView hudGameTitle, hudGameEmu;
    private boolean hudInsidePlatform;

    // Sub-aba PLATAFORMAS (Frontend de emulacao)
    private final PlatformsView platformsView;

    // Sub-aba JOGOS ANDROID (Grid compacto sem caixa e sem titulo)
    private final FrameLayout gamesPane;
    private final RecyclerView gamesGrid;
    private final AndroidGamesAdapter gamesAdapter = new AndroidGamesAdapter();
    private final LinearLayout emptyBox;

    // Sub-aba APPS ANDROID (Grade estilo Android)
    private final RecyclerView grid;
    private final GridAdapter gridAdapter = new GridAdapter();

    private List<Apps.Entry> all = new ArrayList<>();
    private final List<Apps.Entry> androidGames = new ArrayList<>();
    private final List<Apps.Entry> otherApps = new ArrayList<>();
    private int mode = MODE_PLATFORMS;

    AppsTab(LauncherActivity a) {
        this.a = a;
        root = new FrameLayout(a);
        root.setClipChildren(false);

        FrameLayout holder = new FrameLayout(a);
        holder.setClipChildren(false);
        root.addView(holder, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));

        // ---------------- PLATAFORMAS (Frontend) ----------------
        platformsView = new PlatformsView(a, (inside, title, emu) -> {
            hudInsidePlatform = inside;
            hudGameTitle.setText(title != null ? title : "");
            hudGameEmu.setText(emu != null ? emu : "");
            syncTopHud();
        });
        holder.addView(platformsView.view(), new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));

        // ---------------- JOGOS ANDROID (Grid compacto NSO/PS5) ----------------
        gamesPane = new FrameLayout(a);
        int widthPx = a.getResources().getDisplayMetrics().widthPixels;
        int widthDp = Math.round(widthPx / a.getResources().getDisplayMetrics().density);
        int gameCols = Math.max(4, Math.min(6, widthDp / 96));

        gamesGrid = new RecyclerView(a);
        gamesGrid.setLayoutManager(new GridLayoutManager(a, gameCols));
        gamesGrid.setAdapter(gamesAdapter);
        int ggp = Ui.dp(a, 8);
        gamesGrid.setPadding(ggp, Ui.dp(a, 34), ggp, Ui.dp(a, 46));
        gamesGrid.setClipToPadding(false);
        gamesGrid.setClipChildren(false);
        gamesGrid.setOverScrollMode(View.OVER_SCROLL_NEVER);
        gamesGrid.setItemAnimator(null);
        gamesGrid.setHasFixedSize(true);
        gamesGrid.setItemViewCacheSize(24);
        gamesPane.addView(Ui.fadingEdgesWrap(a, gamesGrid, 46, 54), new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));

        emptyBox = Ui.vbox(a);
        emptyBox.setGravity(Gravity.CENTER);
        emptyBox.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        emptyBox.setOnClickListener(v -> showGamesPicker());
        int ep = Ui.dp(a, 20);
        emptyBox.setPadding(ep, ep, ep, ep);
        TextView emptyTxt = Ui.text(a, "Nenhum jogo Android marcado.\n\nAperte SELECT (ou toque aqui) para escolher.", 9, Ui.C1);
        emptyTxt.setGravity(Gravity.CENTER);
        emptyBox.addView(emptyTxt, Ui.lp(Ui.MATCH, Ui.WRAP));
        gamesPane.addView(emptyBox, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));

        holder.addView(gamesPane, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));

        // ---------------- APPS ANDROID (Grade estilo Android) ----------------
        grid = new RecyclerView(a);
        int cols = Math.max(4, Math.min(6, widthDp / 100));
        grid.setLayoutManager(new GridLayoutManager(a, cols));
        grid.setAdapter(gridAdapter);
        int gp = Ui.dp(a, 8);
        grid.setPadding(gp, Ui.dp(a, 34), gp, Ui.dp(a, 46));
        grid.setClipToPadding(false);
        grid.setClipChildren(false);
        grid.setBackground(null);
        grid.setOverScrollMode(View.OVER_SCROLL_NEVER);
        grid.setItemAnimator(null);
        grid.setHasFixedSize(true);
        grid.setItemViewCacheSize(24);
        holder.addView(Ui.fadingEdgesWrap(a, grid, 46, 54), new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));

        // ---------------- Barra superior flutuante: [ < Jogo ]  [ • • • ]  [ CPU Emulador ] ----------------
        FrameLayout topHud = new FrameLayout(a);
        topHud.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        topHud.setElevation(Ui.dp(a, 18));
        topHud.setPadding(Ui.dp(a, 4), Ui.dp(a, 2), Ui.dp(a, 4), Ui.dp(a, 6));
        topHud.setBackground(null);

        int sideMaxW = Math.round(widthPx * 0.36f);

        // Canto esquerdo: < + Nome do jogo (na mesma altura das 3 bolinhas)
        hudGameLeft = Ui.hbox(a);
        hudGameLeft.setVisibility(View.GONE);
        hudGameLeft.setClickable(true);
        hudGameLeft.setOnClickListener(v -> {
            if (platformsView.onBack()) UiSound.back();
        });
        TextView backArrow = Ui.text(a, "< ", 9.5f, Ui.C0);
        hudGameTitle = Ui.text(a, "", 9f, Ui.C0);
        hudGameTitle.setTypeface(Ui.fontBold);
        hudGameTitle.setSingleLine(true);
        hudGameTitle.setEllipsize(TextUtils.TruncateAt.END);
        hudGameLeft.addView(backArrow, Ui.lp(Ui.WRAP, Ui.WRAP));
        hudGameLeft.addView(hudGameTitle, new LinearLayout.LayoutParams(0, Ui.WRAP, 1f));
        topHud.addView(hudGameLeft, new FrameLayout.LayoutParams(sideMaxW, Ui.WRAP, Gravity.START | Gravity.CENTER_VERTICAL));

        // Centro: 3 bolinhas semi-transparentes (bloqueadas para D-pad: LT/RT ou toque)
        LinearLayout subTabs = Ui.hbox(a);
        subTabs.setGravity(Gravity.CENTER);
        for (int i = 0; i < MODE_COUNT; i++) {
            final int idx = i;
            DotView dot = new DotView(a);
            dot.setOnClickListener(v -> setMode(idx));
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(Ui.dp(a, 22), Ui.dp(a, 18));
            dlp.setMargins(Ui.dp(a, 3), 0, Ui.dp(a, 3), 0);
            subTabs.addView(dot, dlp);
            modeDots[i] = dot;
        }
        topHud.addView(subTabs, new FrameLayout.LayoutParams(Ui.WRAP, Ui.WRAP, Gravity.CENTER));

        // Canto direito: icone de chip CPU + nome do emulador/core selecionado
        hudGameRight = Ui.hbox(a);
        hudGameRight.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        hudGameRight.setVisibility(View.GONE);
        PlatformsView.ChipIconView chip = new PlatformsView.ChipIconView(a);
        hudGameEmu = Ui.text(a, "", 7.5f, 0xFF8CD8FF);
        hudGameEmu.setSingleLine(true);
        hudGameEmu.setEllipsize(TextUtils.TruncateAt.END);
        hudGameRight.addView(chip, Ui.margins(new LinearLayout.LayoutParams(Ui.dp(a, 15), Ui.dp(a, 15)), a, 0, 0, 4, 0));
        hudGameRight.addView(hudGameEmu, Ui.lp(Ui.WRAP, Ui.WRAP));
        topHud.addView(hudGameRight, new FrameLayout.LayoutParams(sideMaxW, Ui.WRAP, Gravity.END | Gravity.CENTER_VERTICAL));

        root.addView(topHud, new FrameLayout.LayoutParams(Ui.MATCH, Ui.WRAP, Gravity.TOP));

        setMode(MODE_PLATFORMS);
        reload();
    }

    private void syncTopHud() {
        int vis = (mode == MODE_PLATFORMS && hudInsidePlatform) ? View.VISIBLE : View.GONE;
        hudGameLeft.setVisibility(vis);
        hudGameRight.setVisibility(vis);
        a.syncBackgroundWaves();
    }

    @Override
    public View view() {
        return root;
    }

    @Override
    public void onShow() {
        platformsView.setCarouselVisible(mode == MODE_PLATFORMS);
        focusActiveContent();
    }

    @Override
    public void onHide() {
        platformsView.setCarouselVisible(false);
    }

    boolean onBack() {
        if (mode == MODE_PLATFORMS) {
            return platformsView.onBack();
        }
        setMode(MODE_PLATFORMS);
        return true;
    }

    void showDefault() {
        setMode(MODE_PLATFORMS);
    }

    void syncAnimations() {
        platformsView.syncAnimations();
    }

    boolean isInsidePlatform() {
        return mode == MODE_PLATFORMS && platformsView.isInsidePlatform();
    }

    void jumpPlatformLetter(int delta) {
        if (isInsidePlatform()) platformsView.jumpCurrentByLetter(delta);
    }

    void stepMode(int delta) {
        int next = (mode + delta) % MODE_COUNT;
        if (next < 0) next += MODE_COUNT;
        setMode(next);
    }

    /** Chamado ao apertar SELECT na aba Home. */
    boolean openCurrentPicker() {
        if (mode == MODE_PLATFORMS) return platformsView.onSelect();
        if (mode == MODE_GAMES) {
            showGamesPicker();
            return true;
        }
        return false;
    }

    private void setMode(int m) {
        if (mode != m) UiSound.tab();
        mode = m;
        for (int i = 0; i < MODE_COUNT; i++) {
            modeDots[i].setActive(i == m);
        }
        platformsView.view().setVisibility(m == MODE_PLATFORMS ? View.VISIBLE : View.GONE);
        platformsView.setCarouselVisible(m == MODE_PLATFORMS);
        gamesPane.setVisibility(m == MODE_GAMES ? View.VISIBLE : View.GONE);
        grid.setVisibility(m == MODE_APPS ? View.VISIBLE : View.GONE);
        syncTopHud();
        if (m == MODE_GAMES) syncGamesState();
        focusActiveContent();
    }

    private void focusActiveContent() {
        if (mode == MODE_PLATFORMS) {
            platformsView.focusContent();
        } else if (mode == MODE_APPS) {
            grid.post(() -> {
                if (!grid.isInTouchMode() && grid.getChildCount() > 0) {
                    grid.getChildAt(0).requestFocus();
                }
            });
        } else {
            gamesGrid.post(() -> {
                if (!gamesGrid.isInTouchMode() && gamesGrid.getChildCount() > 0) {
                    gamesGrid.getChildAt(0).requestFocus();
                }
            });
        }
    }

    void reload() {
        Sh.bg(() -> {
            List<Apps.Entry> l = Apps.loadLaunchables(a);
            Sh.main(() -> {
                all = l;
                refreshLists();
            });
        });
    }

    private void refreshLists() {
        Set<String> gameKeys = Prefs.androidGames(a);
        androidGames.clear();
        otherApps.clear();
        for (Apps.Entry e : all) {
            if (gameKeys.contains(e.key())) androidGames.add(e);
            else otherApps.add(e);
        }
        gridAdapter.notifyDataSetChanged();
        syncGamesState();
    }

    private void syncGamesState() {
        gamesAdapter.notifyDataSetChanged();
        boolean empty = androidGames.isEmpty();
        emptyBox.setVisibility(empty ? View.VISIBLE : View.GONE);
        gamesGrid.setVisibility(empty ? View.GONE : View.VISIBLE);
    }

    private void showMenu(Apps.Entry e) {
        boolean isGame = Prefs.isAndroidGame(a, e.key());
        String[] items = {
                "ABRIR",
                isGame ? "REMOVER DE JOGOS" : "MARCAR COMO JOGO",
                "FECHAR APP",
                "INFO DO APP",
                "DESINSTALAR"
        };
        Ui.menu(a, e.label, items, which -> {
            switch (which) {
                case 0:
                    a.launchApp(e.cn);
                    break;
                case 1:
                    Prefs.toggleAndroidGame(a, e.key());
                    refreshLists();
                    break;
                case 2:
                    a.forceStop(e.pkg());
                    break;
                case 3:
                    a.openAppInfo(e.pkg());
                    break;
                case 4:
                    a.uninstall(e.pkg());
                    break;
                default:
                    break;
            }
        });
    }

    private void showGamesPicker() {
        Set<String> selected = Prefs.androidGames(a);
        LinearLayout panel = Ui.vbox(a);
        panel.setBackground(Ui.box(a, Ui.C2, Ui.C0, 2));
        int pad = Ui.dp(a, 14);
        panel.setPadding(pad, pad, pad, pad);

        TextView title = Ui.text(a, "EDITAR JOGOS ANDROID", 10, Ui.C0);
        title.setTypeface(Ui.fontBold);
        panel.addView(title, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 2, 0, 2, 10));

        ScrollView sv = new ScrollView(a);
        LinearLayout list = Ui.vbox(a);
        sv.addView(list);
        for (Apps.Entry e : all) {
            final String key = e.key();
            TextView b = Ui.button(a, "", null);
            b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            b.setTextSize(11);
            b.setSingleLine(true);
            b.setEllipsize(TextUtils.TruncateAt.END);
            Runnable sync = () -> {
                boolean on = selected.contains(key);
                b.setText((on ? "[X] " : "[ ] ") + e.label);
                b.setSelected(on);
            };
            sync.run();
            b.setOnClickListener(v -> {
                if (!selected.remove(key)) selected.add(key);
                sync.run();
            });
            list.addView(b, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 0, 2, 0, 2));
        }

        int maxH = (int) (a.getResources().getDisplayMetrics().heightPixels * 0.58f);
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
            Prefs.setAndroidGames(a, selected);
            d.dismiss();
            refreshLists();
        });
        row.addView(cancel, Ui.margins(Ui.lpw(1), a, 0, 0, 4, 0));
        row.addView(save, Ui.margins(Ui.lpw(1), a, 4, 0, 0, 0));
        panel.addView(row, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 0, 10, 0, 0));
        d.show();
        if (list.getChildCount() > 0) list.getChildAt(0).requestFocus();
    }

    // ---------------- Bolinha indicadora das 3 sub-abas ----------------

    private static final class DotView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private boolean active;

        DotView(Context c) {
            super(c);
            setFocusable(false);
            setFocusableInTouchMode(false);
            setClickable(true);
        }

        void setActive(boolean on) {
            if (active != on) {
                active = on;
                invalidate();
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float cx = getWidth() * 0.5f;
            float cy = getHeight() * 0.5f;
            float baseR = Math.min(getWidth(), getHeight()) * (active ? 0.30f : 0.20f);
            if (active) {
                glowPaint.setShader(new RadialGradient(cx, cy, baseR * 2.1f,
                        new int[]{0x885CE1FF, 0x225CE1FF, 0x00000000},
                        new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
                canvas.drawCircle(cx, cy, baseR * 2.1f, glowPaint);
                glowPaint.setShader(null);
                paint.setColor(0xFFFFFFFF);
            } else {
                paint.setColor(0x55FFFFFF);
            }
            canvas.drawCircle(cx, cy, baseR, paint);
        }
    }

    // ---------------- Adapter do Grid (JOGOS ANDROID: compacto, sem titulo, zoom + Outer Glow) ----------------

    private static final class GameTileVH extends RecyclerView.ViewHolder {
        final ImageView icon;

        GameTileVH(View root, ImageView icon) {
            super(root);
            this.icon = icon;
        }
    }

    private final class AndroidGamesAdapter extends RecyclerView.Adapter<GameTileVH> {
        @NonNull
        @Override
        public GameTileVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            FrameLayout cell = new FrameLayout(a);
            cell.setBackground(Ui.outerGlowOnlyBg(a, 18));
            cell.setFocusable(true);
            cell.setClickable(true);
            int p = Ui.dp(a, 7);
            cell.setPadding(p, p, p, p);
            RecyclerView.LayoutParams lp = new RecyclerView.LayoutParams(Ui.MATCH, Ui.dp(a, 92));
            int m = Ui.dp(a, 2);
            lp.setMargins(m, m, m, m);
            cell.setLayoutParams(lp);

            ImageView iv = new ImageView(a);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(Ui.dp(a, 74), Ui.dp(a, 74), Gravity.CENTER);
            cell.addView(iv, ilp);

            return new GameTileVH(cell, iv);
        }

        @Override
        public void onBindViewHolder(@NonNull GameTileVH h, int pos) {
            Apps.Entry e = androidGames.get(pos);
            h.icon.setImageBitmap(e.icon);
            h.itemView.setScaleX(1f);
            h.itemView.setScaleY(1f);
            h.itemView.setZ(0f);

            h.itemView.setOnFocusChangeListener((v, hasFocus) -> {
                v.animate().cancel();
                v.animate().scaleX(hasFocus ? 1.12f : 1.0f)
                        .scaleY(hasFocus ? 1.12f : 1.0f)
                        .setDuration(190)
                        .setInterpolator(new android.view.animation.DecelerateInterpolator(2.0f))
                        .start();
                v.setZ(hasFocus ? 12f : 0f);
            });
            h.itemView.setOnClickListener(v -> {
                int p = h.getBindingAdapterPosition();
                if (p != RecyclerView.NO_POSITION) {
                    UiSound.select();
                    Apps.Entry ge = androidGames.get(p);
                    OverlayService.showForGame(a, ge.label, "Android");
                    a.launchApp(ge.cn);
                }
            });
            h.itemView.setOnLongClickListener(v -> {
                int p = h.getBindingAdapterPosition();
                if (p != RecyclerView.NO_POSITION) showMenu(androidGames.get(p));
                return true;
            });
            h.itemView.setOnKeyListener((v, keyCode, ev) -> {
                if (keyCode == KeyEvent.KEYCODE_BUTTON_Y) {
                    if (ev.getAction() == KeyEvent.ACTION_UP) {
                        int p = h.getBindingAdapterPosition();
                        if (p != RecyclerView.NO_POSITION) showMenu(androidGames.get(p));
                    }
                    return true;
                }
                return false;
            });
        }

        @Override
        public int getItemCount() {
            return androidGames.size();
        }
    }

    // ---------------- Adapter da Grade (APPS ANDROID: estilo Android limpo com Outer Glow) ----------------

    private static final class GridVH extends RecyclerView.ViewHolder {
        final ImageView icon;
        final TextView label;

        GridVH(View root, ImageView icon, TextView label) {
            super(root);
            this.icon = icon;
            this.label = label;
        }
    }

    private final class GridAdapter extends RecyclerView.Adapter<GridVH> {
        @NonNull
        @Override
        public GridVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            LinearLayout cell = Ui.vbox(a);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            cell.setBackground(Ui.outerGlowOnlyBg(a, 14));
            cell.setFocusable(true);
            cell.setClickable(true);
            int p = Ui.dp(a, 8);
            cell.setPadding(p, p, p, p);
            RecyclerView.LayoutParams lp = new RecyclerView.LayoutParams(Ui.MATCH, Ui.dp(a, 98));
            int m = Ui.dp(a, 2);
            lp.setMargins(m, m, m, m);
            cell.setLayoutParams(lp);

            ImageView iv = new ImageView(a);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            cell.addView(iv, new LinearLayout.LayoutParams(Ui.dp(a, 50), Ui.dp(a, 50)));

            TextView tv = Ui.text(a, "", 7.5f, Ui.C0);
            tv.setGravity(Gravity.CENTER);
            tv.setMaxLines(2);
            tv.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP);
            tlp.topMargin = Ui.dp(a, 5);
            cell.addView(tv, tlp);

            return new GridVH(cell, iv, tv);
        }

        @Override
        public void onBindViewHolder(@NonNull GridVH h, int pos) {
            Apps.Entry e = otherApps.get(pos);
            h.icon.setImageBitmap(e.icon);
            h.label.setText(e.label);
            h.itemView.setScaleX(1f);
            h.itemView.setScaleY(1f);
            h.itemView.setZ(0f);

            h.itemView.setOnFocusChangeListener((v, hasFocus) -> {
                v.animate().cancel();
                v.animate().scaleX(hasFocus ? 1.07f : 1.0f)
                        .scaleY(hasFocus ? 1.07f : 1.0f)
                        .setDuration(180)
                        .setInterpolator(new android.view.animation.DecelerateInterpolator(2.0f))
                        .start();
                v.setZ(hasFocus ? 10f : 0f);
            });
            h.itemView.setOnClickListener(v -> {
                int p = h.getBindingAdapterPosition();
                if (p != RecyclerView.NO_POSITION) {
                    UiSound.select();
                    a.launchApp(otherApps.get(p).cn);
                }
            });
            h.itemView.setOnLongClickListener(v -> {
                int p = h.getBindingAdapterPosition();
                if (p != RecyclerView.NO_POSITION) showMenu(otherApps.get(p));
                return true;
            });
            h.itemView.setOnKeyListener((v, keyCode, ev) -> {
                if (keyCode == KeyEvent.KEYCODE_BUTTON_Y) {
                    if (ev.getAction() == KeyEvent.ACTION_UP) {
                        int p = h.getBindingAdapterPosition();
                        if (p != RecyclerView.NO_POSITION) showMenu(otherApps.get(p));
                    }
                    return true;
                }
                return false;
            });
        }

        @Override
        public int getItemCount() {
            return otherApps.size();
        }
    }
}
