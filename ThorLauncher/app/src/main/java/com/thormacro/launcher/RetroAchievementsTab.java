package com.thormacro.launcher;

import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.text.InputType;
import android.text.TextUtils;
import android.util.LruCache;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.NumberFormat;
import java.util.Locale;

/**
 * Aba RETROACHIEVEMENTS (sem rolagem no painel principal — tudo cabe no tamanho da tela):
 * - Topo esquerdo: Orbe do avatar + nome e status/motto (botoes Atualizar/Conta a direita)
 * - 3 cards empilhados na vertical:
 *   1) Ultimos Jogos (faixa horizontal de tiles)
 *   2) Ultimos Achievements desbloqueados
 *   3) Estatisticas da conta (faixa horizontal compacta)
 */
final class RetroAchievementsTab implements LauncherActivity.Tab {
    private final LauncherActivity a;
    private final FrameLayout root;
    private final LruCache<String, Bitmap> imgCache = new LruCache<>(64);

    // Painel de login / configuracao
    private final FrameLayout setupWrap;
    private final EditText userEd, keyEd;
    private final TextView setupStatus, cancelSetupBtn;

    // Painel principal sem rolagem (tudo visivel na tela)
    private final LinearLayout dashRoot;
    private final ImageView userOrb;
    private final TextView userNameTv, userSubTv, dashStatusTv;
    private final LinearLayout gamesRow, achsList, statsRow;

    private boolean loading;
    private RetroAchievements.UserSummary lastSummary;

    RetroAchievementsTab(LauncherActivity a) {
        this.a = a;
        root = new FrameLayout(a);
        root.setClipChildren(false);

        // ==================== 1. TELA DE CONFIGURACAO (LOGIN) ====================
        ScrollView setupScroll = new ScrollView(a);
        setupScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        setupScroll.setClipToPadding(false);
        LinearLayout setupOuter = Ui.vbox(a);
        setupOuter.setGravity(Gravity.CENTER_HORIZONTAL);
        int sp = Ui.dp(a, 10);
        setupOuter.setPadding(sp, Ui.dp(a, 10), sp, Ui.dp(a, 54));
        setupScroll.addView(setupOuter, Ui.lp(Ui.MATCH, Ui.WRAP));

        setupOuter.addView(Ui.settingsHeader(a, "RETROACHIEVEMENTS"), Ui.lp(Ui.MATCH, Ui.WRAP));
        LinearLayout card = Ui.settingsGroup(a);
        int cp = Ui.dp(a, 12);
        card.setPadding(cp, cp, cp, cp);

        setupStatus = Ui.text(a, "Informe seu usuário e sua Web API Key do RetroAchievements.", 8f, Ui.C1);
        card.addView(setupStatus, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 2, 0, 2, 8));

        TextView uLbl = Ui.text(a, "Usuário", 8f, Ui.C0);
        uLbl.setTypeface(Ui.fontBold);
        card.addView(uLbl, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 2, 0, 2, 3));

        userEd = Ui.inputField(a, "Ex.: SeuUsuarioRA", Prefs.getString(a, Prefs.RA_USER, ""),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        card.addView(userEd, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 0, 0, 0, 8));

        TextView kLbl = Ui.text(a, "Web API Key", 8f, Ui.C0);
        kLbl.setTypeface(Ui.fontBold);
        card.addView(kLbl, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 2, 0, 2, 3));

        keyEd = Ui.inputField(a, "Cole sua Web API Key (retroachievements.org/settings)",
                Prefs.getString(a, Prefs.RA_KEY, ""),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        card.addView(keyEd, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 0, 0, 0, 10));

        LinearLayout btnRow = Ui.hbox(a);
        TextView getKeyBtn = Ui.button(a, "PEGAR API KEY", v -> a.openNewTask(
                new Intent(Intent.ACTION_VIEW, Uri.parse("https://retroachievements.org/settings"))));
        getKeyBtn.setTextSize(8);
        TextView connectBtn = Ui.button(a, "CONECTAR", v -> connectAndLoad());
        connectBtn.setTextSize(8);
        btnRow.addView(getKeyBtn, Ui.margins(Ui.lpw(1f), a, 0, 0, 4, 0));
        btnRow.addView(connectBtn, Ui.margins(Ui.lpw(1f), a, 4, 0, 0, 0));
        card.addView(btnRow, Ui.lp(Ui.MATCH, Ui.WRAP));

        cancelSetupBtn = Ui.button(a, "VOLTAR AO PERFIL", v -> showDashboard());
        cancelSetupBtn.setTextSize(8);
        cancelSetupBtn.setVisibility(View.GONE);
        card.addView(cancelSetupBtn, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 0, 6, 0, 0));

        setupOuter.addView(card, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 2, 0, 2, 8));
        setupWrap = Ui.fadingEdgesWrap(a, setupScroll, 0, 52);
        root.addView(setupWrap, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));

        // ==================== 2. PAINEL PRINCIPAL SEM ROLAGEM (FIT SCREEN) ====================
        dashRoot = Ui.vbox(a);
        dashRoot.setClipChildren(false);
        dashRoot.setClipToPadding(false);
        dashRoot.setPadding(Ui.dp(a, 4), Ui.dp(a, 2), Ui.dp(a, 4), Ui.dp(a, 38));

        // Cabecalho: imagem e nome da conta na parte superior esquerda + acoes compactas a direita
        LinearLayout header = Ui.hbox(a);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setClipChildren(false);

        int orbSz = Ui.dp(a, 46);
        userOrb = new ImageView(a);
        userOrb.setScaleType(ImageView.ScaleType.FIT_CENTER);
        userOrb.setImageBitmap(RetroAchievements.userOrbBitmap(null, ""));
        header.addView(userOrb, Ui.margins(new LinearLayout.LayoutParams(orbSz, orbSz), a, 2, 0, 8, 0));

        LinearLayout nameCol = Ui.vbox(a);
        userNameTv = Ui.text(a, "", 10f, Ui.C0);
        userNameTv.setTypeface(Ui.fontBold);
        userNameTv.setSingleLine(true);
        userNameTv.setEllipsize(TextUtils.TruncateAt.END);
        userSubTv = Ui.text(a, "", 6.8f, Ui.C1);
        userSubTv.setSingleLine(true);
        userSubTv.setEllipsize(TextUtils.TruncateAt.END);
        nameCol.addView(userNameTv, Ui.lp(Ui.MATCH, Ui.WRAP));
        nameCol.addView(userSubTv, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 0, 1, 0, 0));
        header.addView(nameCol, Ui.lpw(1f));

        TextView refreshBtn = Ui.button(a, "ATUALIZAR", v -> fetchProfile(true));
        refreshBtn.setTextSize(7f);
        refreshBtn.setPadding(Ui.dp(a, 8), Ui.dp(a, 5), Ui.dp(a, 8), Ui.dp(a, 5));
        TextView accountBtn = Ui.button(a, "CONTA", v -> showSetup(true));
        accountBtn.setTextSize(7f);
        accountBtn.setPadding(Ui.dp(a, 8), Ui.dp(a, 5), Ui.dp(a, 8), Ui.dp(a, 5));
        header.addView(refreshBtn, Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), a, 4, 0, 4, 0));
        header.addView(accountBtn, Ui.lp(Ui.WRAP, Ui.WRAP));
        dashRoot.addView(header, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 0, 0, 0, 4));

        dashStatusTv = Ui.text(a, "", 7f, Ui.C1);
        dashStatusTv.setGravity(Gravity.CENTER);
        dashStatusTv.setVisibility(View.GONE);
        dashRoot.addView(dashStatusTv, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 4, 0, 4, 2));

        // ---- Card 1 (vertical): ULTIMOS JOGOS (faixa horizontal de tiles) ----
        dashRoot.addView(compactHeader("ÚLTIMOS JOGOS"), Ui.lp(Ui.MATCH, Ui.WRAP));
        gamesRow = Ui.hbox(a);
        gamesRow.setBackground(Ui.filledCardBg(a, 12));
        gamesRow.setClipChildren(false);
        int gp = Ui.dp(a, 5);
        gamesRow.setPadding(gp, gp, gp, gp);
        dashRoot.addView(gamesRow, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 0, 0, 0, 4));

        // ---- Card 2 (vertical, peso 1f): ULTIMOS ACHIEVEMENTS ----
        dashRoot.addView(compactHeader("ÚLTIMOS ACHIEVEMENTS"), Ui.lp(Ui.MATCH, Ui.WRAP));
        achsList = Ui.vbox(a);
        achsList.setBackground(Ui.filledCardBg(a, 12));
        achsList.setClipChildren(false);
        achsList.setPadding(gp, Ui.dp(a, 4), gp, Ui.dp(a, 4));
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(Ui.MATCH, 0, 1f);
        alp.bottomMargin = Ui.dp(a, 4);
        dashRoot.addView(achsList, alp);

        // ---- Card 3 (vertical): ESTATISTICAS (faixa horizontal compacta) ----
        dashRoot.addView(compactHeader("ESTATÍSTICAS"), Ui.lp(Ui.MATCH, Ui.WRAP));
        statsRow = Ui.hbox(a);
        statsRow.setBackground(Ui.filledCardBg(a, 12));
        statsRow.setPadding(gp, Ui.dp(a, 5), gp, Ui.dp(a, 5));
        dashRoot.addView(statsRow, Ui.lp(Ui.MATCH, Ui.WRAP));

        dashRoot.setVisibility(View.GONE);
        root.addView(dashRoot, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));

        if (hasCredentials()) showDashboard();
        else showSetup(false);
    }

    private TextView compactHeader(String title) {
        TextView t = Ui.text(a, title, 7.2f, Ui.themeAccentText());
        t.setTypeface(Ui.fontBold);
        t.setLetterSpacing(0.08f);
        t.setPadding(Ui.dp(a, 6), Ui.dp(a, 2), Ui.dp(a, 6), Ui.dp(a, 2));
        return t;
    }

    private boolean hasCredentials() {
        return !Prefs.getString(a, Prefs.RA_USER, "").trim().isEmpty()
                && !Prefs.getString(a, Prefs.RA_KEY, "").trim().isEmpty();
    }

    private void showSetup(boolean allowCancel) {
        userEd.setText(Prefs.getString(a, Prefs.RA_USER, ""));
        keyEd.setText(Prefs.getString(a, Prefs.RA_KEY, ""));
        cancelSetupBtn.setVisibility(allowCancel && hasCredentials() ? View.VISIBLE : View.GONE);
        dashRoot.setVisibility(View.GONE);
        setupWrap.setVisibility(View.VISIBLE);
    }

    private void showDashboard() {
        setupWrap.setVisibility(View.GONE);
        dashRoot.setVisibility(View.VISIBLE);
    }

    void syncAnimations() {
    }

    private void connectAndLoad() {
        String u = userEd.getText().toString().trim();
        String k = keyEd.getText().toString().trim();
        if (u.isEmpty() || k.isEmpty()) {
            setupStatus.setText("Preencha o usuário e a Web API Key.");
            Ui.toast(a, "Preencha usuário e API Key");
            return;
        }
        setupStatus.setText("Conectando ao RetroAchievements...");
        Sh.bg(() -> {
            RetroAchievements.UserSummary sum = RetroAchievements.fetchSummary(u, k);
            Sh.main(() -> {
                if (!sum.ok) {
                    setupStatus.setText("Falha ao conectar: " + sum.error);
                    Ui.toast(a, "Falha: " + sum.error);
                    return;
                }
                Prefs.putString(a, Prefs.RA_USER, u);
                Prefs.putString(a, Prefs.RA_KEY, k);
                setupStatus.setText("Conectado como " + sum.user + "!");
                Ui.toast(a, "Conectado: " + sum.user);
                showDashboard();
                bindSummary(sum);
            });
        });
    }

    private void fetchProfile(boolean forceToast) {
        if (loading || !hasCredentials()) return;
        loading = true;
        dashStatusTv.setText("Atualizando perfil...");
        dashStatusTv.setVisibility(View.VISIBLE);
        String u = Prefs.getString(a, Prefs.RA_USER, "").trim();
        String k = Prefs.getString(a, Prefs.RA_KEY, "").trim();
        Sh.bg(() -> {
            RetroAchievements.UserSummary sum = RetroAchievements.fetchSummary(u, k);
            Sh.main(() -> {
                loading = false;
                if (!sum.ok) {
                    dashStatusTv.setText("Erro: " + sum.error);
                    if (forceToast) Ui.toast(a, "Erro: " + sum.error);
                    return;
                }
                dashStatusTv.setVisibility(View.GONE);
                bindSummary(sum);
            });
        });
    }

    private void bindSummary(RetroAchievements.UserSummary s) {
        lastSummary = s;
        userNameTv.setText(s.user);
        String sub = !s.richPresence.isEmpty() ? s.richPresence
                : (!s.motto.isEmpty() ? s.motto : (s.status.isEmpty() ? "RetroAchievements" : s.status));
        userSubTv.setText(sub);

        if (!s.avatarUrl.isEmpty()) {
            Bitmap cached = imgCache.get("orb:" + s.avatarUrl);
            if (cached != null && !cached.isRecycled()) {
                userOrb.setImageBitmap(cached);
            } else {
                userOrb.setImageBitmap(RetroAchievements.userOrbBitmap(null, s.user));
                final String url = s.avatarUrl;
                final String uname = s.user;
                Sh.bg(() -> {
                    Bitmap raw = RetroAchievements.downloadBitmap(url);
                    Bitmap orb = RetroAchievements.userOrbBitmap(raw, uname);
                    if (raw != null) raw.recycle();
                    imgCache.put("orb:" + url, orb);
                    Sh.main(() -> userOrb.setImageBitmap(orb));
                });
            }
        } else {
            userOrb.setImageBitmap(RetroAchievements.userOrbBitmap(null, s.user));
        }

        // ---- 1) Ultimos Jogos (faixa horizontal de ate 5 tiles) ----
        gamesRow.removeAllViews();
        if (s.recentGames.isEmpty()) {
            gamesRow.addView(Ui.text(a, "Nenhum jogo recente.", 7.5f, Ui.C1),
                    Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 6, 6, 6, 6));
        } else {
            int maxGames = Math.min(5, s.recentGames.size());
            for (int i = 0; i < maxGames; i++) {
                RetroAchievements.RecentGame g = s.recentGames.get(i);
                LinearLayout tile = Ui.vbox(a);
                tile.setGravity(Gravity.CENTER_HORIZONTAL);
                tile.setBackground(Ui.filledTileBg(a, 10));
                tile.setFocusable(true);
                tile.setClickable(true);
                int tp = Ui.dp(a, 4);
                tile.setPadding(tp, tp, tp, tp);

                ImageView icon = new ImageView(a);
                icon.setScaleType(ImageView.ScaleType.CENTER_CROP);
                icon.setBackgroundColor(0x269CC4E8);
                Ui.roundClip(icon, 8);
                int sz = Ui.dp(a, 38);
                tile.addView(icon, new LinearLayout.LayoutParams(sz, sz));
                loadAsyncImage(icon, g.iconUrl);

                TextView gt = Ui.text(a, g.title, 6.2f, Ui.C0);
                gt.setTypeface(Ui.fontBold);
                gt.setGravity(Gravity.CENTER);
                gt.setSingleLine(true);
                gt.setEllipsize(TextUtils.TruncateAt.END);
                tile.addView(gt, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 0, 2, 0, 0));

                if (g.possible > 0) {
                    TextView prog = Ui.text(a, g.achieved + "/" + g.possible, 5.8f, 0xFF1472D0);
                    prog.setTypeface(Ui.fontBold);
                    prog.setGravity(Gravity.CENTER);
                    tile.addView(prog, Ui.lp(Ui.MATCH, Ui.WRAP));
                }
                tile.setOnClickListener(v -> {
                    UiSound.select();
                    String info = g.title + (g.consoleName.isEmpty() ? "" : " (" + g.consoleName + ")")
                            + (g.possible > 0 ? " — " + g.achieved + "/" + g.possible + " conquistas" : "");
                    Ui.toast(a, info);
                });
                gamesRow.addView(tile, Ui.margins(Ui.lpw(1f), a, 2, 0, 2, 0));
            }
        }

        // ---- 2) Ultimos Achievements (3 linhas compactas que cabem na tela sem rolar) ----
        achsList.removeAllViews();
        if (s.recentAchievements.isEmpty()) {
            achsList.addView(Ui.text(a, "Nenhuma conquista recente.", 7.5f, Ui.C1),
                    Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 6, 8, 6, 8));
        } else {
            int maxAchs = Math.min(3, s.recentAchievements.size());
            for (int i = 0; i < maxAchs; i++) {
                RetroAchievements.RecentAch ac = s.recentAchievements.get(i);
                if (i > 0) achsList.addView(Ui.settingsDivider(a));
                LinearLayout row = Ui.hbox(a);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setBackground(Ui.outerGlowOnlyBg(a, 8));
                row.setFocusable(true);
                row.setClickable(true);
                row.setPadding(Ui.dp(a, 6), Ui.dp(a, 3), Ui.dp(a, 6), Ui.dp(a, 3));

                ImageView badge = new ImageView(a);
                badge.setScaleType(ImageView.ScaleType.CENTER_CROP);
                badge.setBackgroundColor(ac.hardcore ? 0x38FFC83D : 0x269CC4E8);
                Ui.roundClip(badge, 7);
                int bsz = Ui.dp(a, 30);
                row.addView(badge, Ui.margins(new LinearLayout.LayoutParams(bsz, bsz), a, 0, 0, 8, 0));
                loadAsyncImage(badge, ac.badgeUrl);

                LinearLayout info = Ui.vbox(a);
                TextView at = Ui.text(a, ac.title, 7.2f, Ui.C0);
                at.setTypeface(Ui.fontBold);
                at.setSingleLine(true);
                at.setEllipsize(TextUtils.TruncateAt.END);
                info.addView(at, Ui.lp(Ui.MATCH, Ui.WRAP));

                String subLine = (ac.gameTitle.isEmpty() ? ac.description : ac.gameTitle);
                TextView ag = Ui.text(a, subLine, 6.2f, Ui.C1);
                ag.setSingleLine(true);
                ag.setEllipsize(TextUtils.TruncateAt.END);
                info.addView(ag, Ui.lp(Ui.MATCH, Ui.WRAP));
                row.addView(info, Ui.lpw(1f));

                TextView pts = Ui.text(a, "+" + ac.points, 7.2f, ac.hardcore ? 0xFFC47A00 : 0xFF1472D0);
                pts.setTypeface(Ui.fontBold);
                row.addView(pts, Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), a, 6, 0, 2, 0));

                row.setOnClickListener(v -> {
                    UiSound.select();
                    String msg = ac.title + " (" + ac.points + " pts" + (ac.hardcore ? " HC" : "") + ")\n" + ac.description;
                    Ui.toast(a, msg);
                });
                achsList.addView(row, new LinearLayout.LayoutParams(Ui.MATCH, 0, 1f));
            }
        }

        // ---- 3) Estatisticas (faixa horizontal compacta) ----
        statsRow.removeAllViews();
        NumberFormat nf = NumberFormat.getIntegerInstance(new Locale("pt", "BR"));
        addStatCell("Hardcore", nf.format(s.totalPoints), 0xFFC47A00);
        addStatCell("RetroPts", nf.format(s.totalTruePoints), 0xFF1472D0);
        addStatCell("Softcore", nf.format(s.totalSoftcorePoints), Ui.C0);
        String rankTxt = s.rank > 0 ? ("#" + nf.format(s.rank)) : "—";
        addStatCell("Rank", rankTxt, 0xFF1472D0);
        addStatCell("Jogos", nf.format(s.recentlyPlayedCount), Ui.C0);
    }

    private void addStatCell(String label, String value, int valueColor) {
        LinearLayout cell = Ui.vbox(a);
        cell.setGravity(Gravity.CENTER);
        cell.setPadding(Ui.dp(a, 2), Ui.dp(a, 2), Ui.dp(a, 2), Ui.dp(a, 2));
        TextView lbl = Ui.text(a, label, 6.2f, Ui.C1);
        lbl.setSingleLine(true);
        TextView val = Ui.text(a, value, 8.2f, valueColor);
        val.setTypeface(Ui.fontBold);
        val.setSingleLine(true);
        val.setEllipsize(TextUtils.TruncateAt.END);
        cell.addView(lbl, Ui.lp(Ui.WRAP, Ui.WRAP));
        cell.addView(val, Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), a, 0, 1, 0, 0));
        statsRow.addView(cell, Ui.lpw(1f));
    }

    private void loadAsyncImage(ImageView iv, String url) {
        iv.setTag(url);
        if (url == null || url.isEmpty()) return;
        Bitmap cached = imgCache.get(url);
        if (cached != null && !cached.isRecycled()) {
            iv.setImageBitmap(cached);
            return;
        }
        Sh.bg(() -> {
            Bitmap b = RetroAchievements.downloadBitmap(url);
            if (b == null) return;
            imgCache.put(url, b);
            Sh.main(() -> {
                if (url.equals(iv.getTag())) iv.setImageBitmap(b);
            });
        });
    }

    @Override
    public View view() {
        return root;
    }

    @Override
    public void onShow() {
        if (hasCredentials()) {
            showDashboard();
            if (lastSummary == null) fetchProfile(false);
        } else {
            showSetup(false);
        }
    }

    @Override
    public void onHide() {
    }
}
