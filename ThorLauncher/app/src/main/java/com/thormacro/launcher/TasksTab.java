package com.thormacro.launcher;

import android.text.TextUtils;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Aba ABERTOS: gerenciador de tarefas (fechar, ir, trazer para a tela de baixo). */
final class TasksTab implements LauncherActivity.Tab {
    private final LauncherActivity a;
    private final LinearLayout root;
    private final LinearLayout list;
    private final TextView status;
    private List<Tasks.T> lastTasks = new ArrayList<>();
    private boolean busy;

    TasksTab(LauncherActivity a) {
        this.a = a;
        root = Ui.vbox(a);
        LinearLayout head = Ui.hbox(a);
        head.addView(Ui.button(a, "ATUALIZAR", v -> refresh()), Ui.margins(Ui.lpw(1), a, 0, 0, 4, 0));
        head.addView(Ui.button(a, "FECHAR TODOS", v -> closeAll()), Ui.margins(Ui.lpw(1), a, 4, 0, 0, 0));
        root.addView(head, Ui.lp(Ui.MATCH, Ui.WRAP));

        status = Ui.text(a, "", 8, Ui.C0);
        root.addView(status, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 2, 10, 2, 4));

        ScrollView sv = new ScrollView(a);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sv.setClipToPadding(false);
        sv.setClipChildren(false);
        LinearLayout scrollCol = Ui.vbox(a);
        scrollCol.setClipChildren(false);
        scrollCol.setClipToPadding(false);
        scrollCol.setPadding(Ui.dp(a, 2), Ui.dp(a, 2), Ui.dp(a, 2), Ui.dp(a, 58));

        list = Ui.vbox(a);
        list.setBackground(Ui.filledCardBg(a, 14));
        list.setClipChildren(false);
        list.setClipToPadding(false);
        int lp = Ui.dp(a, 6);
        list.setPadding(lp, lp, lp, lp);
        scrollCol.addView(list, Ui.lp(Ui.MATCH, Ui.WRAP));
        sv.addView(scrollCol, Ui.lp(Ui.MATCH, Ui.WRAP));
        root.addView(Ui.fadingEdgesWrap(a, sv, 0, 58), new LinearLayout.LayoutParams(Ui.MATCH, 0, 1f));
    }

    @Override
    public View view() {
        return root;
    }

    @Override
    public void onShow() {
        refresh();
    }

    @Override
    public void onHide() {
    }

    void refresh() {
        if (!Sh.ready()) {
            list.removeAllViews();
            list.setVisibility(View.VISIBLE);
            boolean alive = Sh.binderAlive();
            status.setText(alive
                    ? "O Shizuku está ativo, mas precisa autorizar o Orb."
                    : "Shizuku desligado. Ative-o para ver e fechar os apps abertos.");
            list.addView(Ui.button(a, alive ? "AUTORIZAR SHIZUKU" : "IR PARA AJUSTES", v -> {
                if (Sh.binderAlive()) Sh.requestPermission();
                else a.openSystemSection();
            }), Ui.lp(Ui.MATCH, Ui.WRAP));
            return;
        }
        if (busy) return;
        busy = true;
        status.setText("Carregando...");
        final int bottom = a.myDisplayId();
        final Set<String> keep = a.keepPackages();
        Sh.bg(() -> {
            List<Tasks.T> out = new ArrayList<>();
            Set<Integer> seen = new HashSet<>();
            for (Tasks.T t : Tasks.query()) {
                if (t.pkg == null || keep.contains(t.pkg) || !seen.add(t.taskId)) continue;
                if (t.type != null && !"standard".equals(t.type) && !"undefined".equals(t.type)) continue;
                out.add(t);
            }
            Sh.main(() -> {
                busy = false;
                render(out, bottom);
            });
        });
    }

    private void render(List<Tasks.T> ts, int bottom) {
        list.removeAllViews();
        lastTasks = ts;
        status.setText(ts.isEmpty() ? "Nenhum app aberto." : ts.size() + " app(s) aberto(s)");
        list.setVisibility(ts.isEmpty() ? View.GONE : View.VISIBLE);
        for (int i = 0; i < ts.size(); i++) {
            if (i > 0) list.addView(Ui.settingsDivider(a));
            list.addView(row(ts.get(i), bottom), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 0, 2, 0, 2));
        }
    }

    private View row(Tasks.T t, int bottom) {
        // Linha dentro do card preenchido: [ X grande ] [ corpo clicavel ] [ MOVER ]
        LinearLayout r = Ui.hbox(a);
        r.setClipChildren(false);

        TextView x = Ui.button(a, "\u2715", v -> close(t));
        x.setTextSize(20);
        x.setPadding(0, 0, 0, 0);
        x.setGravity(android.view.Gravity.CENTER);
        r.addView(x, Ui.margins(new LinearLayout.LayoutParams(Ui.dp(a, 54), Ui.dp(a, 54)), a, 2, 2, 6, 2));

        LinearLayout body = Ui.hbox(a);
        body.setBackground(Ui.outerGlowOnlyBg(a, 10));
        body.setFocusable(true);
        body.setClickable(true);
        body.setOnClickListener(v -> {
            UiSound.select();
            go(t, bottom);
        });
        int p = Ui.dp(a, 8);
        body.setPadding(p, p, p, p);

        ImageView iv = new ImageView(a);
        iv.setImageBitmap(Apps.iconBitmap(a, t.pkg));
        Ui.roundClip(iv, 9);
        body.addView(iv, new LinearLayout.LayoutParams(Ui.dp(a, 38), Ui.dp(a, 38)));

        LinearLayout info = Ui.vbox(a);
        TextView name = Ui.text(a, Apps.label(a, t.pkg), 9, Ui.C0);
        name.setTypeface(Ui.fontBold);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        info.addView(name);
        String where = t.displayId == bottom ? "TELA DE BAIXO"
                : t.displayId == 0 ? "TELA DE CIMA (INVISIVEL)"
                : "TELA " + t.displayId;
        info.addView(Ui.text(a, where, 7, Ui.C1), Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), a, 0, 5, 0, 0));
        body.addView(info, Ui.margins(Ui.lpw(1), a, 10, 0, 4, 0));

        r.addView(body, new LinearLayout.LayoutParams(0, Ui.dp(a, 58), 1f));

        if (t.displayId != bottom) {
            TextView mv = small("MOVER", v -> moveHere(t, bottom));
            mv.setLayoutParams(Ui.margins(new LinearLayout.LayoutParams(Ui.WRAP, Ui.dp(a, 58)), a, 6, 0, 0, 0));
            r.addView(mv);
        }
        return r;
    }

    private TextView small(String label, View.OnClickListener l) {
        TextView b = Ui.button(a, label, l);
        b.setTextSize(8);
        b.setPadding(Ui.dp(a, 10), Ui.dp(a, 10), Ui.dp(a, 10), Ui.dp(a, 10));
        b.setLayoutParams(Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), a, 4, 0, 0, 0));
        return b;
    }

    private void go(Tasks.T t, int bottom) {
        Sh.bg(() -> {
            if (t.displayId != bottom && bottom > 0) {
                Sh.execSync("am display move-stack " + t.rootId + " " + bottom);
            }
            Sh.main(() -> a.bringTask(t.taskId, t.pkg));
        });
    }

    private void moveHere(Tasks.T t, int bottom) {
        Sh.exec("am display move-stack " + t.rootId + " " + bottom, r -> {
            if (!r.ok() || r.all().contains("Exception")) Ui.toast(a, "Falhou: " + r.all());
            Sh.later(this::refresh, 400);
        });
    }

    private void close(Tasks.T t) {
        Sh.exec("am stack remove " + t.rootId + " >/dev/null 2>&1; am force-stop " + Sh.q(t.pkg), r -> {
            Ui.toast(a, "Fechado: " + Apps.label(a, t.pkg));
            Sh.later(this::refresh, 400);
        });
    }

    private void closeAll() {
        if (!a.requireShizuku()) return;
        Ui.confirm(a, "Fechar todos os apps abertos?", () -> {
            StringBuilder sb = new StringBuilder();
            for (Tasks.T t : lastTasks) {
                sb.append("am stack remove ").append(t.rootId).append(" >/dev/null 2>&1; ");
                sb.append("am force-stop ").append(Sh.q(t.pkg)).append("; ");
            }
            sb.append("am kill-all");
            Sh.exec(sb.toString(), r -> {
                Ui.toast(a, "Apps fechados");
                Sh.later(this::refresh, 500);
            });
        });
    }
}
