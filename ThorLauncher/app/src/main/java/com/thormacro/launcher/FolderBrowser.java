package com.thormacro.launcher;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Environment;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** Navegador de pastas no estilo Game Boy (suporta Armazenamento Interno e Cartao microSD). */
public final class FolderBrowser {
    private FolderBrowser() {}

    public static Map<String, File> storageRoots(Context c) {
        Map<String, File> roots = new LinkedHashMap<>();
        File internal = Environment.getExternalStorageDirectory();
        if (internal != null && internal.exists()) {
            roots.put("INTERNO", internal);
        }
        // Detecta cartoes microSD em /storage/XXXX-XXXX
        File storage = new File("/storage");
        File[] entries = storage.listFiles();
        if (entries != null) {
            int sdIdx = 1;
            for (File f : entries) {
                String n = f.getName();
                if ("emulated".equals(n) || "self".equals(n)) continue;
                if (f.isDirectory() && f.canRead()) {
                    roots.put(sdIdx == 1 ? "MICROSD (" + n + ")" : "SD " + sdIdx + " (" + n + ")", f);
                    sdIdx++;
                }
            }
        }
        // Fallback via getExternalFilesDirs caso /storage nao seja listavel
        try {
            File[] ext = c.getExternalFilesDirs(null);
            if (ext != null) {
                for (int i = 1; i < ext.length; i++) {
                    if (ext[i] == null) continue;
                    String p = ext[i].getAbsolutePath();
                    int idx = p.indexOf("/Android/");
                    if (idx > 0) {
                        File root = new File(p.substring(0, idx));
                        if (root.isDirectory() && !roots.containsValue(root)) {
                            roots.put("MICROSD (" + root.getName() + ")", root);
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return roots;
    }

    public static void pick(Activity a, String title, String startPath, Consumer<File> onSelected) {
        Map<String, File> roots = storageRoots(a);
        File initial = (startPath != null && !startPath.isEmpty() && new File(startPath).isDirectory())
                ? new File(startPath)
                : (roots.isEmpty() ? Environment.getExternalStorageDirectory() : roots.values().iterator().next());

        LinearLayout panel = Ui.vbox(a);
        panel.setBackground(Ui.box(a, Ui.C2, Ui.C0, 4));
        int pad = Ui.dp(a, 10);
        panel.setPadding(pad, pad, pad, pad);

        panel.addView(Ui.text(a, title, 9, Ui.C0), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 0, 0, 0, 4));
        TextView pathView = Ui.text(a, "", 7, Ui.C1);
        pathView.setMaxLines(2);
        pathView.setEllipsize(TextUtils.TruncateAt.START);
        panel.addView(pathView, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 0, 0, 0, 6));

        // Botoes rapidos de unidade (INTERNO / MICROSD)
        LinearLayout rootRow = Ui.hbox(a);
        final File[] cur = {initial};
        ScrollView sv = new ScrollView(a);
        LinearLayout list = Ui.vbox(a);
        sv.addView(list);

        final Runnable[] renderRef = new Runnable[1];
        for (Map.Entry<String, File> e : roots.entrySet()) {
            TextView rb = Ui.button(a, e.getKey(), v -> {
                cur[0] = e.getValue();
                renderRef[0].run();
            });
            rb.setTextSize(7);
            rb.setSingleLine(true);
            rb.setEllipsize(TextUtils.TruncateAt.END);
            rb.setPadding(Ui.dp(a, 6), Ui.dp(a, 7), Ui.dp(a, 6), Ui.dp(a, 7));
            rootRow.addView(rb, Ui.margins(Ui.lpw(1), a, 2, 0, 2, 0));
        }
        if (roots.size() > 1) {
            panel.addView(rootRow, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 0, 0, 0, 6));
        }

        int maxH = (int) (a.getResources().getDisplayMetrics().heightPixels * 0.50f);
        panel.addView(sv, Ui.lp(Ui.MATCH, maxH));

        final Dialog d = new Dialog(a);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        d.setContentView(panel);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int screenW = a.getResources().getDisplayMetrics().widthPixels;
            w.setLayout(Math.min(Ui.dp(a, 440), (int) (screenW * 0.94f)), Ui.WRAP);
        }

        LinearLayout bottom = Ui.hbox(a);
        TextView cancel = Ui.button(a, "CANCELAR", v -> d.dismiss());
        cancel.setTextSize(8);
        TextView pick = Ui.button(a, "USAR ESTA PASTA", v -> {
            d.dismiss();
            if (cur[0] != null) onSelected.accept(cur[0]);
        });
        pick.setTextSize(8);
        bottom.addView(cancel, Ui.margins(Ui.lpw(1), a, 0, 0, 3, 0));
        bottom.addView(pick, Ui.margins(Ui.lpw(1.4f), a, 3, 0, 0, 0));
        panel.addView(bottom, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 0, 8, 0, 0));

        renderRef[0] = () -> {
            list.removeAllViews();
            File dir = cur[0];
            pathView.setText(dir != null ? dir.getAbsolutePath() : "");
            if (dir == null) return;

            File parent = dir.getParentFile();
            if (parent != null && parent.canRead()) {
                TextView up = Ui.button(a, ".. (VOLTAR)", v -> {
                    cur[0] = parent;
                    renderRef[0].run();
                });
                up.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                up.setTextSize(8);
                list.addView(up, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 0, 2, 0, 2));
            }

            File[] children = dir.listFiles();
            List<File> dirs = new ArrayList<>();
            if (children != null) {
                Arrays.sort(children, (x, y) -> x.getName().compareToIgnoreCase(y.getName()));
                for (File f : children) {
                    if (f.isDirectory() && !f.getName().startsWith(".")) dirs.add(f);
                }
            }
            if (dirs.isEmpty()) {
                list.addView(Ui.text(a, "(Sem subpastas)", 8, Ui.C1),
                        Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 4, 10, 4, 10));
            } else {
                for (File sub : dirs) {
                    TextView b = Ui.button(a, "> " + sub.getName(), v -> {
                        cur[0] = sub;
                        renderRef[0].run();
                    });
                    b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                    b.setTextSize(8);
                    b.setSingleLine(true);
                    b.setEllipsize(TextUtils.TruncateAt.END);
                    list.addView(b, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 0, 2, 0, 2));
                }
            }
            sv.scrollTo(0, 0);
            if (list.getChildCount() > 0) list.getChildAt(0).requestFocus();
        };

        renderRef[0].run();
        d.show();
    }
}
