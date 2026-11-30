package com.thormacro.launcher;

import android.app.Dialog;
import android.graphics.Color;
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
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.LinearSnapHelper;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Aba APLICATIVOS: 3 sub-abas (trocadas apenas por LT/RT ou toque, nunca pelo D-pad):
 * - PLATAFORMAS (principal: Frontend de emulacao com Carrossel de consoles -> jogos com capas)
 * - JOGOS (Carrossel de jogos Android)
 * - APPS (grade dos demais aplicativos)
 */
final class AppsTab implements LauncherActivity.Tab {
    static final int MODE_PLATFORMS = 0;
    static final int MODE_GAMES = 1;
    static final int MODE_APPS = 2;
    private static final int MODE_COUNT = 3;

    private final LauncherActivity a;
    private final LinearLayout root;
    private final TextView[] modeBtns = new TextView[MODE_COUNT];

    // Sub-aba PLATAFORMAS (Frontend de emulacao)
    private final PlatformsView platformsView;

    // Sub-aba JOGOS (Carrossel de jogos Android)
    private final LinearLayout gamesPane;
    private final RecyclerView carousel;
    private final LinearLayoutManager carouselLm;
    private final CarouselAdapter carouselAdapter = new CarouselAdapter();
    private final LinearLayout emptyBox;
    private final TextView counter, prevB, nextB;
    private int cardWidthPx;
    private int centeredPos = 0;

    // Sub-aba APPS (Grade RecyclerView)
    private final RecyclerView grid;
    private final GridAdapter gridAdapter = new GridAdapter();

    private List<Apps.Entry> all = new ArrayList<>();
    private final List<Apps.Entry> androidGames = new ArrayList<>();
    private final List<Apps.Entry> otherApps = new ArrayList<>();
    private int mode = MODE_PLATFORMS;

    AppsTab(LauncherActivity a) {
        this.a = a;
        root = Ui.vbox(a);

        // Barra das 3 sub-abas (bloqueada para D-pad: apenas LT/RT ou toque)
        LinearLayout subTabs = Ui.hbox(a);
        subTabs.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        String[] labels = {"PLATAFORMAS", "JOGOS", "APPS"};
        for (int i = 0; i < MODE_COUNT; i++) {
            final int idx = i;
            TextView b = Ui.button(a, labels[i], v -> setMode(idx));
            b.setTextSize(7);
            b.setSingleLine(true);
            b.setEllipsize(TextUtils.TruncateAt.END);
            b.setPadding(Ui.dp(a, 4), Ui.dp(a, 9), Ui.dp(a, 4), Ui.dp(a, 9));
            b.setFocusable(false);
            b.setFocusableInTouchMode(false);
            subTabs.addView(b, Ui.margins(Ui.lpw(1), a, 2, 0, 2, 0));
            modeBtns[i] = b;
        }
        root.addView(subTabs, Ui.lp(Ui.MATCH, Ui.WRAP));

        FrameLayout holder = new FrameLayout(a);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(Ui.MATCH, 0, 1f);
        hlp.topMargin = Ui.dp(a, 6);
        root.addView(holder, hlp);

        // ---------------- PLATAFORMAS (Frontend) ----------------
        platformsView = new PlatformsView(a);
        holder.addView(platformsView.view(), new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));

        // ---------------- JOGOS (Carrossel Android) ----------------
        gamesPane = Ui.vbox(a);
        gamesPane.setBackground(Ui.box(a, Ui.C3, Ui.C0, 2));
        gamesPane.setPadding(Ui.dp(a, 6), Ui.dp(a, 8), Ui.dp(a, 6), Ui.dp(a, 8));

        cardWidthPx = Ui.dp(a, 188);
        carousel = new RecyclerView(a);
        carouselLm = new LinearLayoutManager(a, LinearLayoutManager.HORIZONTAL, false);
        carousel.setLayoutManager(carouselLm);
        carousel.setAdapter(carouselAdapter);
        carousel.setClipToPadding(false);
        carousel.setOverScrollMode(View.OVER_SCROLL_NEVER);
        carousel.setItemAnimator(null);
        carousel.setHasFixedSize(true);
        carousel.setItemViewCacheSize(10);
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

        FrameLayout gamesBody = new FrameLayout(a);
        gamesBody.addView(carousel, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));

        emptyBox = Ui.vbox(a);
        emptyBox.setGravity(Gravity.CENTER);
        emptyBox.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        emptyBox.setOnClickListener(v -> showGamesPicker());
        int ep = Ui.dp(a, 16);
        emptyBox.setPadding(ep, ep, ep, ep);
        TextView emptyTxt = Ui.text(a, "NENHUM JOGO MARCADO.\n\nAperte SELECT para editar.", 8, Ui.C0);
        emptyTxt.setGravity(Gravity.CENTER);
        emptyBox.addView(emptyTxt, Ui.lp(Ui.MATCH, Ui.WRAP));
        gamesBody.addView(emptyBox, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));

        gamesPane.addView(gamesBody, new LinearLayout.LayoutParams(Ui.MATCH, 0, 1f));

        LinearLayout navBar = Ui.hbox(a);
        navBar.setGravity(Gravity.CENTER_VERTICAL);
        navBar.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);

        prevB = Ui.button(a, "\u25C0", v -> stepCarousel(-1));
        prevB.setPadding(Ui.dp(a, 14), Ui.dp(a, 7), Ui.dp(a, 14), Ui.dp(a, 7));
        prevB.setFocusable(false);
        prevB.setFocusableInTouchMode(false);

        counter = Ui.text(a, "", 8, Ui.C0);
        counter.setGravity(Gravity.CENTER);

        nextB = Ui.button(a, "\u25B6", v -> stepCarousel(1));
        nextB.setPadding(Ui.dp(a, 14), Ui.dp(a, 7), Ui.dp(a, 14), Ui.dp(a, 7));
        nextB.setFocusable(false);
        nextB.setFocusableInTouchMode(false);

        TextView legend = Ui.text(a, "Sel.: Edit", 8, Ui.C1);
        legend.setPadding(Ui.dp(a, 8), Ui.dp(a, 6), Ui.dp(a, 4), Ui.dp(a, 6));
        legend.setFocusable(false);
        legend.setFocusableInTouchMode(false);
        legend.setClickable(true);
        legend.setOnClickListener(v -> showGamesPicker());

        navBar.addView(prevB, Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), a, 0, 0, 4, 0));
        navBar.addView(counter, Ui.lpw(1));
        navBar.addView(nextB, Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), a, 4, 0, 6, 0));
        navBar.addView(legend, Ui.lp(Ui.WRAP, Ui.WRAP));
        gamesPane.addView(navBar, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 0, 6, 0, 0));

        holder.addView(gamesPane, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));

        // ---------------- APPS (Grade RecyclerView) ----------------
        grid = new RecyclerView(a);
        int widthDp = Math.round(a.getResources().getDisplayMetrics().widthPixels
                / a.getResources().getDisplayMetrics().density);
        int cols = Math.max(3, Math.min(6, widthDp / 105));
        grid.setLayoutManager(new GridLayoutManager(a, cols));
        grid.setAdapter(gridAdapter);
        int gp = Ui.dp(a, 6);
        grid.setPadding(gp, gp, gp, gp);
        grid.setClipToPadding(false);
        grid.setBackground(Ui.box(a, Ui.C3, Ui.C0, 2));
        grid.setOverScrollMode(View.OVER_SCROLL_NEVER);
        grid.setItemAnimator(null);
        grid.setHasFixedSize(true);
        grid.setItemViewCacheSize(24);
        holder.addView(grid, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));

        setMode(MODE_PLATFORMS);
        reload();
    }

    @Override
    public View view() {
        return root;
    }

    @Override
    public void onShow() {
        focusActiveContent();
    }

    @Override
    public void onHide() {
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

    /** Chamado ao apertar SELECT na aba Aplicativos. */
    boolean openCurrentPicker() {
        if (mode == MODE_PLATFORMS) return platformsView.onSelect();
        if (mode == MODE_GAMES) {
            showGamesPicker();
            return true;
        }
        return false;
    }

    private void setMode(int m) {
        mode = m;
        for (int i = 0; i < MODE_COUNT; i++) {
            modeBtns[i].setSelected(i == m);
        }
        platformsView.view().setVisibility(m == MODE_PLATFORMS ? View.VISIBLE : View.GONE);
        gamesPane.setVisibility(m == MODE_GAMES ? View.VISIBLE : View.GONE);
        grid.setVisibility(m == MODE_APPS ? View.VISIBLE : View.GONE);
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
            carousel.post(() -> {
                updateCarouselVisuals();
                if (!carousel.isInTouchMode() && !androidGames.isEmpty()) {
                    RecyclerView.ViewHolder vh = carousel.findViewHolderForAdapterPosition(centeredPos);
                    if (vh != null) vh.itemView.requestFocus();
                    else if (carousel.getChildCount() > 0) carousel.getChildAt(0).requestFocus();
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
        if (mode == MODE_GAMES) syncGamesState();
    }

    private void syncGamesState() {
        carouselAdapter.notifyDataSetChanged();
        boolean empty = androidGames.isEmpty();
        emptyBox.setVisibility(empty ? View.VISIBLE : View.GONE);
        carousel.setVisibility(empty ? View.GONE : View.VISIBLE);
        prevB.setVisibility(empty ? View.INVISIBLE : View.VISIBLE);
        nextB.setVisibility(empty ? View.INVISIBLE : View.VISIBLE);
        if (empty) {
            counter.setText("");
        } else {
            if (centeredPos >= androidGames.size()) centeredPos = androidGames.size() - 1;
            if (centeredPos < 0) centeredPos = 0;
            carousel.post(() -> {
                carouselLm.scrollToPositionWithOffset(centeredPos, 0);
                carousel.post(this::updateCarouselVisuals);
            });
        }
    }

    private void stepCarousel(int delta) {
        if (androidGames.isEmpty()) return;
        int next = Math.max(0, Math.min(androidGames.size() - 1, centeredPos + delta));
        if (next != centeredPos) carousel.smoothScrollToPosition(next);
    }

    private void updateCarouselVisuals() {
        if (androidGames.isEmpty() || carousel.getWidth() == 0) return;
        int centerX = carousel.getWidth() / 2;
        int bestPos = centeredPos;
        float bestDist = Float.MAX_VALUE;
        for (int i = 0; i < carousel.getChildCount(); i++) {
            View child = carousel.getChildAt(i);
            float childCenter = (child.getLeft() + child.getRight()) * 0.5f;
            float dist = Math.abs(centerX - childCenter);
            float ratio = Math.min(1f, dist / Math.max(1f, cardWidthPx));
            float scale = 1.0f - 0.14f * ratio;
            child.setScaleX(scale);
            child.setScaleY(scale);
            child.setAlpha(1.0f - 0.35f * ratio);
            int pos = carousel.getChildAdapterPosition(child);
            if (pos != RecyclerView.NO_POSITION && dist < bestDist) {
                bestDist = dist;
                bestPos = pos;
            }
        }
        centeredPos = bestPos;
        counter.setText((centeredPos + 1) + " / " + androidGames.size());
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
        panel.setBackground(Ui.box(a, Ui.C2, Ui.C0, 4));
        int pad = Ui.dp(a, 12);
        panel.setPadding(pad, pad, pad, pad);

        panel.addView(Ui.text(a, "EDITAR JOGOS", 10, Ui.C0),
                Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 0, 0, 0, 8));

        ScrollView sv = new ScrollView(a);
        LinearLayout list = Ui.vbox(a);
        sv.addView(list);
        for (Apps.Entry e : all) {
            final String key = e.key();
            TextView b = Ui.button(a, "", null);
            b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            b.setTextSize(8);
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
        panel.addView(row, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 0, 8, 0, 0));
        d.show();
        if (list.getChildCount() > 0) list.getChildAt(0).requestFocus();
    }

    // ---------------- Adapter do Carrossel (JOGOS) ----------------

    private static final class CarouselVH extends RecyclerView.ViewHolder {
        final ImageView icon;
        final TextView label;

        CarouselVH(View root, ImageView icon, TextView label) {
            super(root);
            this.icon = icon;
            this.label = label;
        }
    }

    private final class CarouselAdapter extends RecyclerView.Adapter<CarouselVH> {
        @NonNull
        @Override
        public CarouselVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            LinearLayout card = Ui.vbox(a);
            card.setGravity(Gravity.CENTER);
            card.setBackground(Ui.cardBg(a));
            card.setFocusable(true);
            card.setClickable(true);
            int p = Ui.dp(a, 14);
            card.setPadding(p, p, p, p);
            RecyclerView.LayoutParams lp = new RecyclerView.LayoutParams(cardWidthPx, Ui.MATCH);
            int m = Ui.dp(a, 6);
            lp.setMargins(m, Ui.dp(a, 8), m, Ui.dp(a, 8));
            card.setLayoutParams(lp);

            ImageView iv = new ImageView(a);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            card.addView(iv, new LinearLayout.LayoutParams(Ui.dp(a, 96), Ui.dp(a, 96)));

            TextView tv = Ui.text(a, "", 9, Ui.C0);
            tv.setGravity(Gravity.CENTER);
            tv.setMaxLines(2);
            tv.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP);
            tlp.topMargin = Ui.dp(a, 14);
            card.addView(tv, tlp);

            return new CarouselVH(card, iv, tv);
        }

        @Override
        public void onBindViewHolder(@NonNull CarouselVH h, int pos) {
            Apps.Entry e = androidGames.get(pos);
            h.icon.setImageBitmap(e.icon);
            h.label.setText(e.label);
            h.itemView.setOnFocusChangeListener((v, hasFocus) -> {
                if (hasFocus) {
                    int p = h.getBindingAdapterPosition();
                    if (p != RecyclerView.NO_POSITION) carousel.smoothScrollToPosition(p);
                }
            });
            h.itemView.setOnClickListener(v -> {
                int p = h.getBindingAdapterPosition();
                if (p == RecyclerView.NO_POSITION) return;
                if (p != centeredPos && v.isInTouchMode()) carousel.smoothScrollToPosition(p);
                else a.launchApp(androidGames.get(p).cn);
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

    // ---------------- Adapter da Grade (APPS) ----------------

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
            cell.setBackground(Ui.cardBg(a));
            cell.setFocusable(true);
            cell.setClickable(true);
            int p = Ui.dp(a, 6);
            cell.setPadding(p, p, p, p);
            RecyclerView.LayoutParams lp = new RecyclerView.LayoutParams(Ui.MATCH, Ui.dp(a, 94));
            int m = Ui.dp(a, 3);
            lp.setMargins(m, m, m, m);
            cell.setLayoutParams(lp);

            ImageView iv = new ImageView(a);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            cell.addView(iv, new LinearLayout.LayoutParams(Ui.dp(a, 46), Ui.dp(a, 46)));

            TextView tv = Ui.text(a, "", 7, Ui.C0);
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
            h.itemView.setOnClickListener(v -> {
                int p = h.getBindingAdapterPosition();
                if (p != RecyclerView.NO_POSITION) a.launchApp(otherApps.get(p).cn);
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
