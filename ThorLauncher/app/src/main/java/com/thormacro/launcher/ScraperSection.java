package com.thormacro.launcher;

import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.net.Uri;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Secao SCRAPER dentro da aba AJUSTES (SteamGridDB):
 * - Campo oculto (password) para API Key + atalho PEGAR API KEY + TESTAR CHAVE
 * - Selecao de sistemas habilitados para scraping (com Marcar/Desmarcar Todos)
 * - Barra de progresso geral com porcentagem que inverte de cor conforme preenche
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
    private final PixelProgressBar progressBar;

    private final Set<String> selectedPlats = new HashSet<>();
    private final List<Platforms.Spec> enabledSpecs = new ArrayList<>();
    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicBoolean cancel = new AtomicBoolean(false);
    private boolean initializedSelection;

    ScraperSection(LauncherActivity a, LinearLayout col) {
        this.a = a;

        TextView head = Ui.settingsHeader(a, "SCRAPER (STEAMGRIDDB)");
        anchor = head;
        col.addView(head, Ui.lp(Ui.MATCH, Ui.WRAP));

        LinearLayout card = Ui.settingsGroup(a);
        int innerPad = Ui.dp(a, 8);
        card.setPadding(innerPad, Ui.dp(a, 8), innerPad, Ui.dp(a, 8));

        loginStatus = Ui.text(a, "", 8, Ui.C1);
        card.addView(loginStatus, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 4, 0, 4, 6));

        keyEd = Ui.inputField(a, "Cole sua API Key (steamgriddb.com)",
                Prefs.getString(a, Scraper.PREF_SGDB_KEY, ""),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        card.addView(keyEd, full(2));

        LinearLayout keyBtns = Ui.hbox(a);
        TextView openSite = Ui.button(a, "PEGAR API KEY", v -> a.openNewTask(
                new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.steamgriddb.com/profile/preferences/api"))));
        openSite.setTextSize(8);
        TextView testBtn = Ui.button(a, "TESTAR CHAVE", v -> testKey());
        testBtn.setTextSize(8);
        keyBtns.addView(openSite, Ui.margins(Ui.lpw(1), a, 3));
        keyBtns.addView(testBtn, Ui.margins(Ui.lpw(1), a, 3));
        card.addView(keyBtns, Ui.lp(Ui.MATCH, Ui.WRAP));

        // Sub-secao habilitada somente apos chave VERIFICADA
        systemsBox = Ui.vbox(a);
        systemsBox.addView(Ui.settingsDivider(a));
        TextView sysLabel = Ui.text(a, "Sistemas para scraping", 8.5f, Ui.C0);
        sysLabel.setTypeface(Ui.fontBold);
        systemsBox.addView(sysLabel, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 4, 6, 4, 4));

        toggleAllBtn = Ui.button(a, "DESMARCAR TODOS", v -> toggleAll());
        toggleAllBtn.setTextSize(8);
        systemsBox.addView(toggleAllBtn, full(2));

        systemsList = Ui.vbox(a);
        systemsBox.addView(systemsList, Ui.lp(Ui.MATCH, Ui.WRAP));

        progressBar = new PixelProgressBar(a);
        progressBar.setVisibility(View.GONE);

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
        systemsBox.addView(progressBar, Ui.margins(new LinearLayout.LayoutParams(Ui.MATCH, Ui.dp(a, 28)), a, 3, 6, 3, 2));
        systemsBox.addView(progressTxt, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 4, 2, 4, 4));

        systemsBox.addView(Ui.button(a, "DELETAR TODAS AS CAPAS", v -> confirmDeleteAll()), full(4));

        card.addView(systemsBox, Ui.lp(Ui.MATCH, Ui.WRAP));
        col.addView(card, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 2, 0, 2, 6));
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
            loginStatus.setText("STATUS: NAO CONECTADO\nToque em PEGAR API KEY, cole a chave acima e toque em TESTAR CHAVE.");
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

        int cols = 3;
        LinearLayout row = null;
        for (int i = 0; i < enabledSpecs.size(); i++) {
            if (i % cols == 0) {
                row = Ui.hbox(a);
                row.setClipChildren(false);
                systemsList.addView(row, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 0, 2, 0, 2));
            }
            Platforms.Spec s = enabledSpecs.get(i);
            String shortLabel = (s.badge != null && !s.badge.isEmpty()) ? s.badge : s.id.toUpperCase();
            final Ui.SwitchRow[] holder = new Ui.SwitchRow[1];
            holder[0] = Ui.compactSwitchTile(a, shortLabel, () -> {
                if (!selectedPlats.remove(s.id)) selectedPlats.add(s.id);
                holder[0].setChecked(selectedPlats.contains(s.id));
                updateToggleAllLabel();
            });
            holder[0].setCheckedImmediate(selectedPlats.contains(s.id));
            row.addView(holder[0].view, Ui.margins(Ui.lpw(1f), a, 2, 0, 2, 0));
        }
        int rem = enabledSpecs.size() % cols;
        if (rem != 0 && row != null) {
            for (int k = rem; k < cols; k++) {
                row.addView(new View(a), Ui.margins(Ui.lpw(1f), a, 2, 0, 2, 0));
            }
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
        progressBar.setProgress(0f);
        progressBar.setVisibility(View.VISIBLE);
        progressTxt.setVisibility(View.VISIBLE);
        progressTxt.setText("Contando jogos nos sistemas selecionados...");

        Sh.bg(() -> {
            Map<Platforms.Spec, List<RomStore.Game>> queue = new LinkedHashMap<>();
            int grandTotal = 0;
            for (Platforms.Spec spec : targets) {
                List<RomStore.Game> games = RomStore.loadCached(a, spec.id);
                if (games.isEmpty()) games = RomStore.scan(a, spec);
                queue.put(spec, games);
                grandTotal += games.size();
            }

            if (grandTotal == 0) {
                Sh.main(() -> {
                    running.set(false);
                    startBtn.setText("INICIAR SCRAPING");
                    startBtn.setSelected(false);
                    progressBar.setVisibility(View.GONE);
                    progressTxt.setText("Nenhum jogo encontrado nos sistemas marcados.");
                });
                return;
            }

            final int totalAll = grandTotal;
            int totalOk = 0;
            int totalProcessed = 0;

            for (Map.Entry<Platforms.Spec, List<RomStore.Game>> entry : queue.entrySet()) {
                if (cancel.get()) break;
                Platforms.Spec spec = entry.getKey();
                List<RomStore.Game> games = entry.getValue();
                for (int i = 0; i < games.size(); i++) {
                    if (cancel.get()) break;
                    RomStore.Game g = games.get(i);
                    final int doneBefore = totalProcessed;
                    final String label = "[" + spec.badge + "] " + g.cleanName();
                    Sh.main(() -> {
                        progressBar.setProgress(doneBefore / (float) totalAll);
                        progressTxt.setText(label);
                    });

                    boolean hasBox = g.coverPath != null && !g.coverPath.isEmpty() && new File(g.coverPath).isFile();
                    boolean hasSs = g.screenshotPath != null && !g.screenshotPath.isEmpty() && new File(g.screenshotPath).isFile();
                    boolean hasMarq = g.marqueePath != null && !g.marqueePath.isEmpty() && new File(g.marqueePath).isFile();
                    if (hasBox && hasSs && hasMarq) {
                        totalProcessed++;
                        final int doneAfterSkip = totalProcessed;
                        Sh.main(() -> progressBar.setProgress(doneAfterSkip / (float) totalAll));
                        continue;
                    }

                    Scraper.Outcome o = Scraper.scrapeOne(a, spec, g);
                    totalProcessed++;
                    if (o.ok) {
                        totalOk++;
                        RomStore.saveCached(a, spec.id, games);
                    }
                    final int doneAfter = totalProcessed;
                    Sh.main(() -> progressBar.setProgress(doneAfter / (float) totalAll));
                }
            }
            final int ok = totalOk;
            final int proc = totalProcessed;
            final boolean wasCanceled = cancel.get();
            Sh.main(() -> {
                running.set(false);
                startBtn.setText("INICIAR SCRAPING");
                startBtn.setSelected(false);
                if (!wasCanceled) progressBar.setProgress(1f);
                progressTxt.setText((wasCanceled ? "Cancelado: " : "Concluido: ")
                        + ok + " atualizado(s) de " + proc + " jogo(s).");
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
                    progressBar.setVisibility(View.GONE);
                    progressTxt.setText("Midias apagadas.");
                    progressTxt.setVisibility(View.VISIBLE);
                });
            });
        });
    }

    /**
     * Barra de progresso moderna Frutiger Aero estilo indicador de bateria:
     * a porcentagem no centro muda de cor exatamente onde o preenchimento passa!
     */
    private static final class PixelProgressBar extends View {
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textOnFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textOnEmpty = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Path clipPath = new android.graphics.Path();
        private final android.graphics.RectF innerRect = new android.graphics.RectF();
        private float progress = 0f;
        private final int insetPx;
        private final float radiusPx;

        PixelProgressBar(Context c) {
            super(c);
            setBackground(Ui.box(c, Ui.C3, Ui.C0, 1.5f));
            insetPx = Math.max(2, Ui.dp(c, 2));
            radiusPx = Ui.dp(c, 10);

            fillPaint.setStyle(Paint.Style.FILL);
            fillPaint.setColor(Ui.GLOW_CYAN);

            Typeface tf = Ui.fontBold != null ? Ui.fontBold : Typeface.DEFAULT_BOLD;
            float sp = Ui.dp(c, 12);

            textOnEmpty.setColor(Ui.C0);
            textOnEmpty.setTypeface(tf);
            textOnEmpty.setTextAlign(Paint.Align.CENTER);
            textOnEmpty.setTextSize(sp);

            textOnFill.setColor(0xFFFFFFFF);
            textOnFill.setTypeface(tf);
            textOnFill.setTextAlign(Paint.Align.CENTER);
            textOnFill.setTextSize(sp);
        }

        void setProgress(float fraction) {
            float clamped = Math.max(0f, Math.min(1f, fraction));
            if (Math.abs(clamped - progress) >= 0.001f || clamped == 0f || clamped == 1f) {
                progress = clamped;
                invalidate();
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth();
            int h = getHeight();
            if (w <= insetPx * 2 || h <= insetPx * 2) return;

            int innerL = insetPx;
            int innerT = insetPx;
            int innerR = w - insetPx;
            int innerB = h - insetPx;
            int fillR = innerL + Math.round((innerR - innerL) * progress);

            innerRect.set(innerL, innerT, innerR, innerB);
            clipPath.reset();
            clipPath.addRoundRect(innerRect, radiusPx, radiusPx, android.graphics.Path.Direction.CW);

            if (fillR > innerL) {
                fillPaint.setShader(new android.graphics.LinearGradient(innerL, innerT, innerL, innerB,
                        Ui.AERO_BLUE_TOP, Ui.AERO_BLUE_BOT, android.graphics.Shader.TileMode.CLAMP));
                canvas.save();
                canvas.clipPath(clipPath);
                canvas.drawRect(innerL, innerT, fillR, innerB, fillPaint);
                // Brilho superior Frutiger Aero
                fillPaint.setShader(new android.graphics.LinearGradient(innerL, innerT, innerL, innerT + (innerB - innerT) * 0.52f,
                        0x66FFFFFF, 0x00FFFFFF, android.graphics.Shader.TileMode.CLAMP));
                canvas.drawRect(innerL, innerT, fillR, innerT + (innerB - innerT) * 0.52f, fillPaint);
                canvas.restore();
                fillPaint.setShader(null);
            }

            String pct = Math.round(progress * 100f) + "%";
            Paint.FontMetrics fm = textOnEmpty.getFontMetrics();
            float cx = w * 0.5f;
            float cy = h * 0.5f - (fm.ascent + fm.descent) * 0.5f;

            // Parte preenchida: texto escuro sobre o gradiente ciano brilhante
            if (fillR > innerL) {
                canvas.save();
                canvas.clipRect(innerL, innerT, fillR, innerB);
                canvas.drawText(pct, cx, cy, textOnFill);
                canvas.restore();
            }
            // Parte vazia: cor adaptada ao tema atual (escuro no claro, claro no Noturno)
            if (fillR < innerR) {
                textOnEmpty.setColor(Ui.themePrimaryText());
                canvas.save();
                canvas.clipRect(fillR, innerT, innerR, innerB);
                canvas.drawText(pct, cx, cy, textOnEmpty);
                canvas.restore();
            }
        }
    }
}
