package com.thormacro.launcher;

import android.content.Intent;
import android.net.Uri;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Secao SCRAPER dentro da aba AJUSTES (SteamGridDB):
 * - Campo para API Key gratuita do SteamGridDB + botao TESTAR CHAVE ("VERIFICADO" / "FALHA")
 * - Selecao de sistemas habilitados para scraping (com Marcar/Desmarcar Todos)
 * - Iniciar/Parar scraping em lote (Box 2D, Fundo/Screenshot, Marquee)
 * - Deletar todas as capas e comecar do zero
 */
final class ScraperSection {
    private final LauncherActivity a;
    private final View anchor;
    private final TextView loginStatus;
    private final EditText keyEd;
    private final LinearLayout systemsBox;
    private final LinearLayout systemsList;
    private final TextView toggleAllBtn, startBtn, progressTxt;

    private final Set<String> selectedPlats = new HashSet<>();
    private final List<Platforms.Spec> enabledSpecs = new ArrayList<>();
    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicBoolean cancel = new AtomicBoolean(false);
    private boolean initializedSelection;

    ScraperSection(LauncherActivity a, LinearLayout col) {
        this.a = a;

        TextView head = Ui.section(a, "SCRAPER (STEAMGRIDDB)");
        anchor = head;
        col.addView(head, full(12));

        loginStatus = Ui.text(a, "", 8, Ui.C0);
        col.addView(loginStatus, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 4, 8, 4, 6));

        keyEd = new EditText(a);
        keyEd.setHint("Cole sua API Key (steamgriddb.com)");
        keyEd.setText(Prefs.getString(a, Scraper.PREF_SGDB_KEY, ""));
        keyEd.setSingleLine(true);
        keyEd.setTextColor(Ui.C0);
        keyEd.setHintTextColor(Ui.C1);
        keyEd.setTextSize(11);
        keyEd.setBackground(Ui.box(a, Ui.C3, Ui.C0, 2));
        int p = Ui.dp(a, 8);
        keyEd.setPadding(p, p, p, p);
        col.addView(keyEd, full(2));

        LinearLayout keyBtns = Ui.hbox(a);
        TextView openSite = Ui.button(a, "PEGAR API KEY", v -> a.openNewTask(
                new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.steamgriddb.com/profile/preferences/api"))));
        openSite.setTextSize(8);
        TextView testBtn = Ui.button(a, "TESTAR CHAVE", v -> testKey());
        testBtn.setTextSize(8);
        keyBtns.addView(openSite, Ui.margins(Ui.lpw(1), a, 3));
        keyBtns.addView(testBtn, Ui.margins(Ui.lpw(1), a, 3));
        col.addView(keyBtns, Ui.lp(Ui.MATCH, Ui.WRAP));

        // Sub-secao habilitada somente apos chave VERIFICADA
        systemsBox = Ui.vbox(a);
        systemsBox.addView(Ui.section(a, "SISTEMAS PARA SCRAPING"), full(8));

        toggleAllBtn = Ui.button(a, "DESMARCAR TODOS", v -> toggleAll());
        toggleAllBtn.setTextSize(8);
        systemsBox.addView(toggleAllBtn, full(4));

        systemsList = Ui.vbox(a);
        systemsBox.addView(systemsList, Ui.lp(Ui.MATCH, Ui.WRAP));

        progressTxt = Ui.text(a, "", 7, Ui.C1);
        progressTxt.setVisibility(View.GONE);

        startBtn = Ui.button(a, "INICIAR SCRAPING", v -> {
            if (running.get()) {
                cancel.set(true);
                progressTxt.setText("Cancelando...");
            } else {
                startBatchScrape();
            }
        });
        systemsBox.addView(startBtn, full(6));
        systemsBox.addView(progressTxt, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 4, 4, 4, 4));

        systemsBox.addView(Ui.button(a, "DELETAR TODAS AS CAPAS", v -> confirmDeleteAll()), full(6));

        col.addView(systemsBox, Ui.lp(Ui.MATCH, Ui.WRAP));
    }

    View anchor() {
        return anchor;
    }

    private LinearLayout.LayoutParams full(int topDp) {
        return Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 3, topDp, 3, 3);
    }

    void refresh() {
        boolean verified = Prefs.getBool(a, Scraper.PREF_SGDB_VERIFIED, false);
        String key = Prefs.getString(a, Scraper.PREF_SGDB_KEY, "").trim();
        if (verified && !key.isEmpty()) {
            loginStatus.setText("STATUS: VERIFICADO");
            systemsBox.setVisibility(View.VISIBLE);
            rebuildSystemsList();
        } else {
            loginStatus.setText("STATUS: NAO CONECTADO\nGere sua chave gratis em steamgriddb.com/profile/preferences/api e toque em TESTAR CHAVE.");
            systemsBox.setVisibility(View.GONE);
        }
    }

    private void testKey() {
        String k = keyEd.getText().toString().trim();
        Prefs.putString(a, Scraper.PREF_SGDB_KEY, k);
        loginStatus.setText("STATUS: VERIFICANDO...");
        Sh.bg(() -> {
            Scraper.LoginResult res = Scraper.testApiKey(k);
            Sh.main(() -> {
                Prefs.putBool(a, Scraper.PREF_SGDB_VERIFIED, res.ok);
                if (res.ok) {
                    loginStatus.setText("STATUS: VERIFICADO");
                    Ui.toast(a, "Verificado!");
                    systemsBox.setVisibility(View.VISIBLE);
                    rebuildSystemsList();
                } else {
                    loginStatus.setText("STATUS: FALHA (" + res.detail + ")");
                    Ui.toast(a, "Falha na verificacao");
                    systemsBox.setVisibility(View.GONE);
                }
            });
        });
    }

    private void rebuildSystemsList() {
        Set<String> enabled = RomStore.enabledPlatformIds(a);
        enabledSpecs.clear();
        for (Platforms.Spec s : Platforms.ALL) {
            if (enabled.contains(s.id)) enabledSpecs.add(s);
        }
        if (!initializedSelection) {
            initializedSelection = true;
            selectedPlats.clear();
            for (Platforms.Spec s : enabledSpecs) selectedPlats.add(s.id);
        } else {
            selectedPlats.retainAll(enabled);
        }

        systemsList.removeAllViews();
        if (enabledSpecs.isEmpty()) {
            systemsList.addView(Ui.text(a, "Nenhuma plataforma habilitada no frontend.", 7, Ui.C1),
                    Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 4, 6, 4, 6));
            updateToggleAllLabel();
            return;
        }

        LinearLayout row = null;
        for (int i = 0; i < enabledSpecs.size(); i++) {
            if (i % 2 == 0) {
                row = Ui.hbox(a);
                systemsList.addView(row, Ui.lp(Ui.MATCH, Ui.WRAP));
            }
            Platforms.Spec s = enabledSpecs.get(i);
            TextView b = Ui.button(a, "", null);
            b.setTextSize(7);
            b.setSingleLine(true);
            b.setEllipsize(TextUtils.TruncateAt.END);
            b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            b.setPadding(Ui.dp(a, 6), Ui.dp(a, 9), Ui.dp(a, 6), Ui.dp(a, 9));
            Runnable sync = () -> {
                boolean on = selectedPlats.contains(s.id);
                b.setText((on ? "[X] " : "[ ] ") + s.name);
                b.setSelected(on);
            };
            sync.run();
            b.setOnClickListener(v -> {
                if (!selectedPlats.remove(s.id)) selectedPlats.add(s.id);
                sync.run();
                updateToggleAllLabel();
            });
            row.addView(b, Ui.margins(Ui.lpw(1), a, 2));
        }
        if (enabledSpecs.size() % 2 == 1 && row != null) {
            row.addView(new View(a), Ui.margins(Ui.lpw(1), a, 2));
        }
        updateToggleAllLabel();
    }

    private void updateToggleAllLabel() {
        boolean allOn = !enabledSpecs.isEmpty() && selectedPlats.size() == enabledSpecs.size();
        toggleAllBtn.setText(allOn ? "DESMARCAR TODOS" : "MARCAR TODOS");
    }

    private void toggleAll() {
        boolean allOn = !enabledSpecs.isEmpty() && selectedPlats.size() == enabledSpecs.size();
        selectedPlats.clear();
        if (!allOn) {
            for (Platforms.Spec s : enabledSpecs) selectedPlats.add(s.id);
        }
        rebuildSystemsList();
    }

    private void startBatchScrape() {
        List<Platforms.Spec> targets = new ArrayList<>();
        for (Platforms.Spec s : enabledSpecs) {
            if (selectedPlats.contains(s.id)) targets.add(s);
        }
        if (targets.isEmpty()) {
            Ui.toast(a, "Selecione ao menos um sistema");
            return;
        }
        if (!running.compareAndSet(false, true)) return;
        cancel.set(false);
        startBtn.setText("PARAR SCRAPING");
        startBtn.setSelected(true);
        progressTxt.setVisibility(View.VISIBLE);
        progressTxt.setText("Preparando lista de jogos...");

        Sh.bg(() -> {
            int totalOk = 0;
            int totalProcessed = 0;
            for (Platforms.Spec spec : targets) {
                if (cancel.get()) break;
                List<RomStore.Game> games = RomStore.loadCached(a, spec.id);
                if (games.isEmpty()) games = RomStore.scan(a, spec);
                for (int i = 0; i < games.size(); i++) {
                    if (cancel.get()) break;
                    RomStore.Game g = games.get(i);
                    final int idx = i + 1;
                    final int total = games.size();
                    final String label = "[" + spec.badge + "] " + idx + "/" + total + ": " + g.cleanName();
                    Sh.main(() -> progressTxt.setText("SCRAPING " + label));

                    boolean hasBox = g.coverPath != null && !g.coverPath.isEmpty() && new File(g.coverPath).isFile();
                    boolean hasSs = g.screenshotPath != null && !g.screenshotPath.isEmpty() && new File(g.screenshotPath).isFile();
                    boolean hasMarq = g.marqueePath != null && !g.marqueePath.isEmpty() && new File(g.marqueePath).isFile();
                    if (hasBox && hasSs && hasMarq) {
                        totalProcessed++;
                        continue;
                    }

                    Scraper.Outcome o = Scraper.scrapeOne(a, spec, g);
                    totalProcessed++;
                    if (o.ok) {
                        totalOk++;
                        RomStore.saveCached(a, spec.id, games);
                    }
                }
            }
            final int ok = totalOk;
            final int proc = totalProcessed;
            final boolean wasCanceled = cancel.get();
            Sh.main(() -> {
                running.set(false);
                startBtn.setText("INICIAR SCRAPING");
                startBtn.setSelected(false);
                progressTxt.setText((wasCanceled ? "Cancelado: " : "Concluido: ") + ok + " atualizado(s) de " + proc + " jogo(s).");
                Ui.toast(a, "Scraper: " + ok + " jogo(s) atualizado(s)");
            });
        });
    }

    private void confirmDeleteAll() {
        Ui.confirm(a, "Deletar TODAS as capas, fundos e logos baixadas para comecar do zero?", () -> {
            Sh.bg(() -> {
                RomStore.deleteAllMedia(a);
                Sh.main(() -> {
                    Ui.toast(a, "Todas as capas foram deletadas");
                    progressTxt.setText("Midias apagadas.");
                    progressTxt.setVisibility(View.VISIBLE);
                });
            });
        });
    }
}
