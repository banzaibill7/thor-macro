package com.thormacro.launcher;

import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.GridView;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/** Aba APPS: grade de apps com filtro por letra e favoritos (sem precisar de teclado). */
final class AppsTab implements LauncherActivity.Tab {
    private static final String ALL = "TODOS";
    private static final String FAV = "FAV";

    private final LauncherActivity a;
    private final LinearLayout root;
    private final LinearLayout letterRow;
    private final GridView grid;
    private final AppAdapter adapter = new AppAdapter();
    private List<Apps.Entry> all = new ArrayList<>();
    private final List<Apps.Entry> shown = new ArrayList<>();
    private String filter = ALL;

    AppsTab(LauncherActivity a) {
        this.a = a;
        root = Ui.vbox(a);

        HorizontalScrollView hs = new HorizontalScrollView(a);
        hs.setHorizontalScrollBarEnabled(false);
        letterRow = Ui.hbox(a);
        hs.addView(letterRow);
        root.addView(hs, Ui.lp(Ui.MATCH, Ui.WRAP));

        grid = new GridView(a);
        grid.setNumColumns(GridView.AUTO_FIT);
        grid.setColumnWidth(Ui.dp(a, 84));
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setVerticalSpacing(Ui.dp(a, 4));
        grid.setHorizontalSpacing(Ui.dp(a, 4));
        int p = Ui.dp(a, 6);
        grid.setPadding(p, p, p, p);
        grid.setClipToPadding(false);
        grid.setBackground(Ui.box(a, Ui.C3, Ui.C0, 2));
        grid.setSelector(Ui.box(a, 0x00000000, Ui.C0, 3));
        grid.setDrawSelectorOnTop(true);
        grid.setAdapter(adapter);
        grid.setOnItemClickListener((parent, v, pos, id) -> {
            if (pos >= 0 && pos < shown.size()) a.launchApp(shown.get(pos).cn);
        });
        grid.setOnItemLongClickListener((parent, v, pos, id) -> {
            if (pos >= 0 && pos < shown.size()) showMenu(shown.get(pos));
            return true;
        });
        // X ou Y no controle abre o menu do app selecionado.
        grid.setOnKeyListener((v, keyCode, e) -> {
            if ((keyCode == KeyEvent.KEYCODE_BUTTON_X || keyCode == KeyEvent.KEYCODE_BUTTON_Y)) {
                if (e.getAction() == KeyEvent.ACTION_UP) {
                    int pos = grid.getSelectedItemPosition();
                    if (pos >= 0 && pos < shown.size()) showMenu(shown.get(pos));
                }
                return true;
            }
            return false;
        });
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(Ui.MATCH, 0, 1f);
        glp.topMargin = Ui.dp(a, 6);
        root.addView(grid, glp);

        reload();
    }

    @Override
    public View view() {
        return root;
    }

    @Override
    public void onShow() {
        if (!grid.isInTouchMode()) grid.requestFocus();
    }

    @Override
    public void onHide() {
    }

    void reload() {
        Sh.bg(() -> {
            List<Apps.Entry> l = Apps.loadLaunchables(a);
            Sh.main(() -> {
                all = l;
                rebuildLetters();
                applyFilter();
            });
        });
    }

    private void rebuildLetters() {
        letterRow.removeAllViews();
        List<String> keys = new ArrayList<>();
        keys.add(ALL);
        if (!Prefs.favorites(a).isEmpty()) keys.add(FAV);
        TreeSet<String> letters = new TreeSet<>();
        for (Apps.Entry e : all) letters.add(e.letter);
        keys.addAll(letters);
        if (!keys.contains(filter)) filter = ALL;
        for (String k : keys) {
            TextView b = Ui.button(a, k, v -> {
                filter = k;
                applyFilter();
            });
            b.setTextSize(8);
            b.setPadding(Ui.dp(a, 10), Ui.dp(a, 8), Ui.dp(a, 10), Ui.dp(a, 8));
            b.setTag(k);
            letterRow.addView(b, Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), a, 0, 0, 4, 0));
        }
    }

    private void applyFilter() {
        Set<String> favs = Prefs.favorites(a);
        shown.clear();
        for (Apps.Entry e : all) {
            if (ALL.equals(filter)
                    || (FAV.equals(filter) && favs.contains(e.key()))
                    || e.letter.equals(filter)) {
                shown.add(e);
            }
        }
        adapter.notifyDataSetChanged();
        for (int i = 0; i < letterRow.getChildCount(); i++) {
            View v = letterRow.getChildAt(i);
            v.setSelected(filter.equals(v.getTag()));
        }
    }

    private void showMenu(Apps.Entry e) {
        boolean fav = Prefs.isFavorite(a, e.key());
        String[] items = {
                "ABRIR",
                fav ? "REMOVER DOS FAVORITOS" : "ADICIONAR AOS FAVORITOS",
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
                    Prefs.toggleFavorite(a, e.key());
                    rebuildLetters();
                    applyFilter();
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

    private static final class Holder {
        final ImageView icon;
        final TextView label;

        Holder(ImageView icon, TextView label) {
            this.icon = icon;
            this.label = label;
        }
    }

    private final class AppAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return shown.size();
        }

        @Override
        public Object getItem(int i) {
            return shown.get(i);
        }

        @Override
        public long getItemId(int i) {
            return i;
        }

        @Override
        public View getView(int i, View cv, ViewGroup parent) {
            Holder h;
            if (cv == null) {
                LinearLayout cell = Ui.vbox(a);
                cell.setGravity(Gravity.CENTER_HORIZONTAL);
                int p = Ui.dp(a, 6);
                cell.setPadding(p, p, p, p);
                ImageView iv = new ImageView(a);
                cell.addView(iv, new LinearLayout.LayoutParams(Ui.dp(a, 48), Ui.dp(a, 48)));
                TextView tv = Ui.text(a, "", 7, Ui.C0);
                tv.setGravity(Gravity.CENTER);
                tv.setMaxLines(2);
                tv.setEllipsize(TextUtils.TruncateAt.END);
                LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP);
                tlp.topMargin = Ui.dp(a, 5);
                cell.addView(tv, tlp);
                h = new Holder(iv, tv);
                cell.setTag(h);
                cv = cell;
            } else {
                h = (Holder) cv.getTag();
            }
            Apps.Entry e = shown.get(i);
            h.icon.setImageDrawable(e.icon);
            h.label.setText(e.label);
            return cv;
        }
    }
}
