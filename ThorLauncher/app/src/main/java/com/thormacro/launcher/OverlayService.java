package com.thormacro.launcher;

import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.display.DisplayManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Display;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;

/**
 * Companion flutuante sobre jogos e emuladores:
 * - Meia-esfera discreta presa na borda direita com "M" no centro (40% opacidade em repouso, 100% ao tocar).
 * - Dropdown com "Traducao" e "Guia".
 * - "Guia" abre popup ~90% opacidade com:
 *   1) Lista nativa de jogos encontrados no GameFAQs
 *   2) Lista nativa de guias daquele jogo
 *   3) Leitor em modo texto puro, salvo em cache local (files/guides/) com memoria de % lida!
 */
public class OverlayService extends Service {
    private static final String CHANNEL = "overlay";
    private static final String ACTION_SHOW_GAME = "com.thormacro.SHOW_GAME";
    private static final String ACTION_HIDE_AUTO = "com.thormacro.HIDE_AUTO";
    private static final String EXTRA_GAME = "game";
    private static final String EXTRA_PLATFORM = "platform";
    private static final float HANDLE_IDLE_ALPHA = 0.40f;

    private static final int STAGE_NONE = 0;
    private static final int STAGE_SEARCH = 1;
    private static final int STAGE_GUIDES = 2;
    private static final int STAGE_TEXT = 3;

    public static volatile boolean running;
    private static volatile boolean autoShown;

    private final Handler main = new Handler(Looper.getMainLooper());
    private WindowManager wm;
    private Context wc;
    private int displayId;

    // Meia-esfera presa na borda direita
    private HalfSphereView handleView;
    private WindowManager.LayoutParams handleLp;

    // Menu dropdown (Traducao / Guia)
    private LinearLayout dropdownView;
    private WindowManager.LayoutParams dropdownLp;
    private boolean dropdownOpen;

    // Popup de Guia GameFAQs (~90% opacidade, quase tela cheia)
    private LinearLayout guidePopup;
    private WindowManager.LayoutParams guideLp;
    private WebView fetcherWeb; // WebView oculto 1x1 para buscar paginas do GameFAQs passando TLS/Cloudflare
    private EditText searchEd;
    private TextView statusTxt, pctBadge, switchBtn, fontMinusBtn, fontPlusBtn;
    private ProgressBar loadingBar;
    private ScrollView listScroll, readerScroll;
    private LinearLayout listContainer;
    private TextView readerText;
    private boolean guideOpen;

    // Overlay de Traducao simultanea (ML Kit offline + modo Auto 1s)
    private TranslateCanvasView translateCanvas;
    private WindowManager.LayoutParams translateCanvasLp;
    private LinearLayout translateBarWindow;
    private TextView translateStatusPill;
    private TextView translateModeBtn, translateAutoBtn;
    private boolean translateOpen;
    private boolean autoTranslate;
    private boolean translateBusy;
    private int translateMode = ScreenTranslator.MODE_AUTO;
    private int[] lastFrameSample;
    private int[] lastWatchSample;
    private String lastTextSig;
    private final Runnable autoTick = () -> {
        if (translateOpen && autoTranslate && !translateBusy) {
            checkScreenChangeSilently();
        }
    };

    private int fetchStage = STAGE_NONE;
    private int uiMode = STAGE_SEARCH;
    private String currentGame = "";
    private String currentPlatform = "";
    private String selectedGameName = "";
    private String selectedGameFaqsUrl = "";
    private String pendingGuideTitle = "";
    private String pendingGuideUrl = "";
    private float readerFontSp = 12f;
    private float currentReadFraction = 0f;
    private boolean restoringScroll = false;

    private final List<GameHit> lastGames = new ArrayList<>();
    private final List<GuideHit> lastGuides = new ArrayList<>();

    private static final class GameHit {
        final String title, platform, faqsUrl;

        GameHit(String title, String platform, String faqsUrl) {
            this.title = title;
            this.platform = platform;
            this.faqsUrl = faqsUrl;
        }
    }

    private static final class GuideHit {
        final String title, meta, tags, url;

        GuideHit(String title, String meta, String tags, String url) {
            this.title = title;
            this.meta = meta;
            this.tags = tags;
            this.url = url;
        }
    }

    public static void start(Context c) {
        if (!Settings.canDrawOverlays(c)) {
            Ui.toast(c, "Falta permissao de sobrepor apps (Configs > Configurar Permissoes)");
            return;
        }
        autoShown = false;
        c.startForegroundService(new Intent(c, OverlayService.class));
    }

    public static void stop(Context c) {
        autoShown = false;
        c.stopService(new Intent(c, OverlayService.class));
    }

    /** Mostra o companion automaticamente ao abrir um jogo se o toggle de barra flutuante estiver ligado. */
    public static void showForGame(Context c, String gameTitle, String platformName) {
        if (!Prefs.getBool(c, Prefs.OVERLAY, false)) return;
        if (!Settings.canDrawOverlays(c)) return;
        autoShown = true;
        Intent i = new Intent(c, OverlayService.class)
                .setAction(ACTION_SHOW_GAME)
                .putExtra(EXTRA_GAME, gameTitle != null ? gameTitle : "")
                .putExtra(EXTRA_PLATFORM, platformName != null ? platformName : "");
        try {
            c.startForegroundService(i);
        } catch (Throwable ignored) {
        }
    }

    /** Esconde o companion ao voltar pro frontend (ele so deve aparecer sobre jogos). */
    public static void hideIfAuto(Context c) {
        if (!running) return;
        try {
            c.startService(new Intent(c, OverlayService.class).setAction(ACTION_HIDE_AUTO));
        } catch (Throwable ignored) {
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        running = true;
        readerFontSp = Prefs.getInt(this, "guide_font_sp", 12);
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Companion de Jogos",
                NotificationManager.IMPORTANCE_MIN));
        Intent open = new Intent(this, LauncherActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pi = PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle("Orb Companion")
                .setContentText("Companion ativo sobre jogos")
                .setContentIntent(pi)
                .setOngoing(true)
                .build();
        startForeground(1, n);
        initWindow();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null) {
            String act = intent.getAction();
            if (ACTION_HIDE_AUTO.equals(act)) {
                closeTranslationOverlay();
                closeGuidePopup();
                closeDropdown();
                stopSelf();
                return START_NOT_STICKY;
            } else if (ACTION_SHOW_GAME.equals(act)) {
                String g = intent.getStringExtra(EXTRA_GAME);
                String p = intent.getStringExtra(EXTRA_PLATFORM);
                if (g != null) currentGame = g.trim();
                if (p != null) currentPlatform = p.trim();
                closeTranslationOverlay();
                closeGuidePopup();
                closeDropdown();
                if (handleView != null) {
                    handleView.setVisibility(View.VISIBLE);
                    setHandleAlpha(false);
                }
            }
        }
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        running = false;
        closeTranslationOverlay();
        closeGuidePopup();
        closeDropdown();
        if (wm != null && handleView != null) {
            try {
                wm.removeView(handleView);
            } catch (Throwable ignored) {
            }
        }
        super.onDestroy();
    }

    private void setHandleAlpha(boolean active) {
        if (handleView == null) return;
        handleView.animate().cancel();
        handleView.animate().alpha(active ? 1.0f : HANDLE_IDLE_ALPHA).setDuration(140).start();
    }

    private void initWindow() {
        if (!Settings.canDrawOverlays(this)) {
            stopSelf();
            return;
        }
        DisplayManager dm = getSystemService(DisplayManager.class);
        displayId = DisplayUtil.bottomDisplayId(this);
        Display d = displayId >= 0 ? dm.getDisplay(displayId) : null;
        if (d == null) {
            d = dm.getDisplay(Display.DEFAULT_DISPLAY);
            displayId = Display.DEFAULT_DISPLAY;
        }
        Context dc = createDisplayContext(d);
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            wc = dc.createWindowContext(
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null);
        } else {
            wc = dc;
        }
        Ui.init(wc);
        wm = wc.getSystemService(WindowManager.class);

        handleView = new HalfSphereView(wc);
        handleView.setAlpha(HANDLE_IDLE_ALPHA);
        handleView.setOnTouchListener(new EdgeDragListener());

        handleLp = new WindowManager.LayoutParams(
                Ui.dp(wc, 30),
                Ui.dp(wc, 56),
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        handleLp.gravity = Gravity.TOP | Gravity.END;
        handleLp.x = 0;
        int screenH = wc.getResources().getDisplayMetrics().heightPixels;
        int savedY = Prefs.getInt(this, "ov_y", Math.round(screenH * 0.30f));
        handleLp.y = Math.max(Ui.dp(wc, 24), Math.min(Math.max(Ui.dp(wc, 40), screenH - Ui.dp(wc, 80)), savedY));
        try {
            wm.addView(handleView, handleLp);
        } catch (Throwable t) {
            Ui.toast(this, "Erro ao criar o companion: " + t.getMessage());
            stopSelf();
        }
    }

    // ------------------------------------------------------------------ Dropdown (Traducao / Guia)

    private void toggleDropdown() {
        if (dropdownOpen) closeDropdown();
        else openDropdown();
    }

    private void openDropdown() {
        if (dropdownOpen || wm == null) return;
        dropdownOpen = true;
        setHandleAlpha(true);

        LinearLayout menu = Ui.vbox(wc);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xE60C162B);
        bg.setCornerRadius(Ui.dp(wc, 14));
        bg.setStroke(Ui.dp(wc, 1), 0x48FFFFFF);
        menu.setBackground(bg);
        int pad = Ui.dp(wc, 6);
        menu.setPadding(pad, pad, pad, pad);

        if (Prefs.isAdvancedMode(this)) {
            menu.addView(dropdownItem("Traducao", v -> {
                closeDropdown();
                startScreenTranslation(false);
            }), Ui.margins(Ui.lp(Ui.dp(wc, 138), Ui.WRAP), wc, 0, 0, 0, 4));
        }

        menu.addView(dropdownItem("Guia", v -> {
            closeDropdown();
            openGuidePopup();
        }), Ui.lp(Ui.dp(wc, 138), Ui.WRAP));

        dropdownView = menu;
        dropdownLp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
                PixelFormat.TRANSLUCENT);
        dropdownLp.gravity = Gravity.TOP | Gravity.END;
        dropdownLp.x = Ui.dp(wc, 36);
        dropdownLp.y = Math.max(Ui.dp(wc, 8), handleLp.y - Ui.dp(wc, 12));

        dropdownView.setOnTouchListener((v, ev) -> {
            if (ev.getActionMasked() == MotionEvent.ACTION_OUTSIDE) {
                closeDropdown();
                return true;
            }
            return false;
        });

        try {
            wm.addView(dropdownView, dropdownLp);
        } catch (Throwable ignored) {
            dropdownOpen = false;
            setHandleAlpha(false);
        }
    }

    private TextView dropdownItem(String label, View.OnClickListener l) {
        TextView tv = Ui.button(wc, label, l);
        tv.setTextSize(12);
        tv.setPadding(Ui.dp(wc, 14), Ui.dp(wc, 10), Ui.dp(wc, 14), Ui.dp(wc, 10));
        return tv;
    }

    private void closeDropdown() {
        if (!dropdownOpen) return;
        dropdownOpen = false;
        if (wm != null && dropdownView != null) {
            try {
                wm.removeView(dropdownView);
            } catch (Throwable ignored) {
            }
        }
        dropdownView = null;
        setHandleAlpha(false);
    }

    // ------------------------------------------------------------------ Popup Nativo GameFAQs (~90% opacidade)

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    private void openGuidePopup() {
        if (guideOpen || wm == null) return;
        guideOpen = true;
        if (handleView != null) handleView.setVisibility(View.GONE);

        int screenW = wc.getResources().getDisplayMetrics().widthPixels;
        int screenH = wc.getResources().getDisplayMetrics().heightPixels;
        int popW = Math.round(screenW * 0.93f);
        int popH = Math.round(screenH * 0.90f);

        LinearLayout root = Ui.vbox(wc);
        root.setAlpha(0.90f);
        GradientDrawable panelBg = new GradientDrawable();
        panelBg.setColor(0xFF0A1326);
        panelBg.setCornerRadius(Ui.dp(wc, 16));
        panelBg.setStroke(Ui.dp(wc, 1.2f), 0x488CD8FF);
        root.setBackground(panelBg);
        root.setClipToOutline(true);
        int pad = Ui.dp(wc, 10);
        root.setPadding(pad, pad, pad, pad);

        // Barra superior: [ < ] [ campo de busca ] [ Ir ] [ Trocar ] [ A- ] [ A+ ] [ XX% ] [ X ]
        LinearLayout top = Ui.hbox(wc);
        TextView backBtn = smallBtn("<", v -> onPopupBack());
        top.addView(backBtn, Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), wc, 0, 0, 6, 0));

        searchEd = new EditText(wc);
        searchEd.setSingleLine(true);
        searchEd.setHint("Buscar jogo no GameFAQs...");
        searchEd.setText(currentGame);
        searchEd.setTextColor(Ui.C0);
        searchEd.setHintTextColor(Ui.C1);
        searchEd.setTextSize(13);
        searchEd.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        searchEd.setBackground(Ui.box(wc, Ui.C3, Ui.C0, 1));
        int ep = Ui.dp(wc, 8);
        searchEd.setPadding(ep, ep, ep, ep);
        searchEd.setOnEditorActionListener((v, actionId, ev) -> {
            startGameSearch(searchEd.getText().toString().trim());
            return true;
        });
        top.addView(searchEd, Ui.lpw(1));

        TextView goBtn = smallBtn("Ir", v -> startGameSearch(searchEd.getText().toString().trim()));
        top.addView(goBtn, Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), wc, 6, 0, 4, 0));

        switchBtn = smallBtn("Trocar", v -> {
            saveCurrentReaderProgress();
            if (!lastGuides.isEmpty()) showGuidesListUi();
            else startGameSearch(searchEd.getText().toString().trim());
        });
        switchBtn.setVisibility(View.GONE);
        top.addView(switchBtn, Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), wc, 2, 0, 2, 0));

        fontMinusBtn = smallBtn("A-", v -> changeReaderFont(-1f));
        fontMinusBtn.setVisibility(View.GONE);
        top.addView(fontMinusBtn, Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), wc, 2, 0, 2, 0));

        fontPlusBtn = smallBtn("A+", v -> changeReaderFont(1f));
        fontPlusBtn.setVisibility(View.GONE);
        top.addView(fontPlusBtn, Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), wc, 2, 0, 2, 0));

        pctBadge = Ui.text(wc, "0%", 8, 0xFF8CD8FF);
        pctBadge.setTypeface(Ui.fontBold);
        pctBadge.setVisibility(View.GONE);
        top.addView(pctBadge, Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), wc, 4, 0, 4, 0));

        TextView closeBtn = smallBtn("\u2715", v -> closeGuidePopup());
        top.addView(closeBtn, Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), wc, 2, 0, 0, 0));
        root.addView(top, Ui.lp(Ui.MATCH, Ui.WRAP));

        // Status + barra de progresso
        LinearLayout subRow = Ui.hbox(wc);
        statusTxt = Ui.text(wc, "", 7.5f, Ui.C1);
        statusTxt.setSingleLine(true);
        statusTxt.setEllipsize(TextUtils.TruncateAt.END);
        subRow.addView(statusTxt, Ui.lpw(1));

        loadingBar = new ProgressBar(wc, null, android.R.attr.progressBarStyleSmall);
        loadingBar.setVisibility(View.GONE);
        subRow.addView(loadingBar, Ui.margins(new LinearLayout.LayoutParams(Ui.dp(wc, 16), Ui.dp(wc, 16)), wc, 6, 0, 0, 0));
        root.addView(subRow, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), wc, 2, 5, 2, 5));

        // Corpo principal: lista nativa (jogos/guias) OU leitor de texto puro + WebView oculto 1x1
        FrameLayout body = new FrameLayout(wc);

        listScroll = new ScrollView(wc);
        listScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        listContainer = Ui.vbox(wc);
        listScroll.addView(listContainer, new FrameLayout.LayoutParams(Ui.MATCH, Ui.WRAP));
        body.addView(listScroll, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));

        readerScroll = new ScrollView(wc);
        readerScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        readerScroll.setVisibility(View.GONE);
        readerText = new TextView(wc);
        readerText.setTypeface(Typeface.MONOSPACE);
        readerText.setTextColor(0xFFEEF5FF);
        readerText.setTextSize(TypedValue.COMPLEX_UNIT_SP, readerFontSp);
        readerText.setLineSpacing(0f, 1.32f);
        readerText.setTextIsSelectable(false);
        int rp = Ui.dp(wc, 8);
        readerText.setPadding(rp, rp, rp, Ui.dp(wc, 36));
        readerScroll.addView(readerText, new FrameLayout.LayoutParams(Ui.MATCH, Ui.WRAP));
        readerScroll.setOnScrollChangeListener((v, sx, sy, osx, osy) -> {
            if (restoringScroll || uiMode != STAGE_TEXT) return;
            updateScrollProgressFromView();
        });
        body.addView(readerScroll, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));

        // WebView para carregar o GameFAQs (fica oculto normalmente; aparece so se o GameFAQs pedir verificacao de seguranca)
        fetcherWeb = new WebView(wc);
        fetcherWeb.setVisibility(View.GONE);
        WebSettings ws = fetcherWeb.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setLoadsImagesAutomatically(true);
        ws.setBlockNetworkImage(false);
        android.webkit.CookieManager.getInstance().setAcceptCookie(true);
        android.webkit.CookieManager.getInstance().setAcceptThirdPartyCookies(fetcherWeb, true);
        fetcherWeb.addJavascriptInterface(new FetchBridge(), "ThorBridge");
        fetcherWeb.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                if (!guideOpen) return;
                if (fetchStage == STAGE_SEARCH) {
                    extractSearchGames(view);
                } else if (fetchStage == STAGE_GUIDES) {
                    extractGuidesList(view);
                } else if (fetchStage == STAGE_TEXT) {
                    extractPlainTextGuide(view);
                }
            }
        });
        body.addView(fetcherWeb, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));

        root.addView(body, new LinearLayout.LayoutParams(Ui.MATCH, 0, 1f));

        root.setOnKeyListener((v, keyCode, ev) -> {
            if (keyCode == KeyEvent.KEYCODE_BACK && ev.getAction() == KeyEvent.ACTION_UP) {
                onPopupBack();
                return true;
            }
            return false;
        });

        guidePopup = root;
        guideLp = new WindowManager.LayoutParams(
                popW,
                popH,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_DIM_BEHIND,
                PixelFormat.TRANSLUCENT);
        guideLp.dimAmount = 0.35f;
        guideLp.gravity = Gravity.CENTER;
        guideLp.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE;

        try {
            wm.addView(guidePopup, guideLp);
            // Se ja existe guia salvo em cache para este jogo, abre instantaneamente na % salva!
            GuideStore.CachedGuide cached = GuideStore.load(this, currentGame);
            if (cached != null) {
                openReaderWithText(cached.title, cached.text, true);
            } else {
                startGameSearch(currentGame);
            }
        } catch (Throwable t) {
            Ui.toast(wc, "Erro ao abrir guia: " + t.getMessage());
            closeGuidePopup();
        }
    }

    private TextView smallBtn(String label, View.OnClickListener l) {
        TextView b = Ui.button(wc, label, l);
        b.setTextSize(11);
        b.setPadding(Ui.dp(wc, 10), Ui.dp(wc, 7), Ui.dp(wc, 10), Ui.dp(wc, 7));
        return b;
    }

    private void onPopupBack() {
        if (uiMode == STAGE_TEXT) {
            saveCurrentReaderProgress();
            if (!lastGuides.isEmpty()) showGuidesListUi();
            else if (!lastGames.isEmpty()) showGamesListUi();
            else closeGuidePopup();
        } else if (uiMode == STAGE_GUIDES) {
            if (!lastGames.isEmpty()) showGamesListUi();
            else closeGuidePopup();
        } else {
            closeGuidePopup();
        }
    }

    private void setReaderControlsVisible(boolean inReader) {
        if (switchBtn != null) switchBtn.setVisibility(inReader ? View.VISIBLE : View.GONE);
        if (fontMinusBtn != null) fontMinusBtn.setVisibility(inReader ? View.VISIBLE : View.GONE);
        if (fontPlusBtn != null) fontPlusBtn.setVisibility(inReader ? View.VISIBLE : View.GONE);
        if (pctBadge != null) pctBadge.setVisibility(inReader ? View.VISIBLE : View.GONE);
        if (searchEd != null) searchEd.setVisibility(inReader ? View.GONE : View.VISIBLE);
    }

    private void changeReaderFont(float delta) {
        readerFontSp = Math.max(9f, Math.min(20f, readerFontSp + delta));
        Prefs.putInt(this, "guide_font_sp", Math.round(readerFontSp));
        if (readerText != null) {
            float keepFrac = currentReadFraction;
            readerText.setTextSize(TypedValue.COMPLEX_UNIT_SP, readerFontSp);
            readerScroll.post(() -> restoreScrollFraction(keepFrac));
        }
    }

    private void setLoading(boolean on, String msg) {
        if (loadingBar != null) loadingBar.setVisibility(on ? View.VISIBLE : View.GONE);
        if (statusTxt != null && msg != null) statusTxt.setText(msg);
    }

    private boolean isSecurityCheckTitle(String info) {
        if (info == null) return false;
        String low = info.toLowerCase(java.util.Locale.ROOT);
        return low.contains("just a moment") || low.contains("attention required")
                || low.contains("verify") || low.contains("cloudflare");
    }

    private void showWebForUserVerification() {
        if (fetcherWeb == null) return;
        listScroll.setVisibility(View.GONE);
        readerScroll.setVisibility(View.GONE);
        fetcherWeb.setVisibility(View.VISIBLE);
        setLoading(false, "O GameFAQs pediu verificacao de seguranca. Conclua abaixo para continuar.");
    }

    private void hideWebVerification() {
        if (fetcherWeb != null) fetcherWeb.setVisibility(View.GONE);
    }

    // ---------- Etapa 1: Buscar jogos no GameFAQs (lista nativa de hyperlinks) ----------

    private int searchRetries = 0;

    private void startGameSearch(String query) {
        uiMode = STAGE_SEARCH;
        searchRetries = 0;
        hideWebVerification();
        setReaderControlsVisible(false);
        readerScroll.setVisibility(View.GONE);
        listScroll.setVisibility(View.VISIBLE);
        listContainer.removeAllViews();

        String q = query != null ? query.trim() : "";
        if (q.isEmpty()) {
            setLoading(false, "Digite o nome do jogo acima e toque em Ir.");
            return;
        }
        fetchStage = STAGE_SEARCH;
        setLoading(true, "Buscando jogos para \"" + q + "\" no GameFAQs...");
        try {
            String url = "https://gamefaqs.gamespot.com/search?game=" + URLEncoder.encode(q, "UTF-8");
            fetcherWeb.loadUrl(url);
        } catch (Throwable t) {
            setLoading(false, "Erro na busca: " + t.getMessage());
        }
    }

    private void extractSearchGames(WebView view) {
        String js = "(function(){try{"
                + "var out=[], seen={};"
                + "var bad=/^(data|guides|faqs|cheats|reviews|media|board|boards|answers|home|images|videos|more|save|saves|credits|releases|q&a|q & a|news|wiki|games|log in|sign up)$/i;"
                + "function tc(s){return s.replace(/\\b\\w/g,function(c){return c.toUpperCase();});}"
                + "var links=document.querySelectorAll('a[href*=\"/faqs\"]');"
                + "for(var i=0;i<links.length;i++){"
                + "  var a=links[i]; var href=a.href||'';"
                + "  if(!href || href.indexOf('/faqs/')>=0 || seen[href]) continue;"
                + "  var title=''; var plat='';"
                + "  var cur=a.parentElement;"
                + "  for(var up=0;up<6&&cur;up++,cur=cur.parentElement){"
                + "    if(!plat){"
                + "      var pEl=cur.querySelector('.sr_platforms,.sr_platform,.sr_meta_right,.sr_product_name,.platform');"
                + "      if(pEl){"
                + "        var pt=(pEl.innerText||pEl.textContent||'').replace(/\\s+/g,' ').trim();"
                + "        if(pt && pt.length<=60 && !bad.test(pt)) plat=pt;"
                + "      }"
                + "      if(!plat){"
                + "        var leaves=cur.querySelectorAll('span,div,td');"
                + "        for(var s=0;s<leaves.length;s++){"
                + "          if(leaves[s].children.length>0) continue;"
                + "          var st=(leaves[s].innerText||leaves[s].textContent||'').trim();"
                + "          if(/^[A-Z0-9]{2,6}(,\\s*[A-Z0-9]{2,6})+$/.test(st)){ plat=st; break; }"
                + "        }"
                + "      }"
                + "    }"
                + "    if(!title){"
                + "      var tEls=cur.querySelectorAll('.sr_title a,.sr_title,.sr_name a,.sr_name,h2 a,h3 a,h4 a,h2,h3,h4,b,strong,a');"
                + "      for(var c=0;c<tEls.length;c++){"
                + "        var ct=(tEls[c].innerText||tEls[c].textContent||'').replace(/\\s+/g,' ').trim();"
                + "        if(ct.length>1 && ct.length<120 && !bad.test(ct) && ct.indexOf('Data, Guides')<0 && !/^[A-Z0-9]{2,6}(,\\s*[A-Z0-9]{2,6})*$/.test(ct)){"
                + "          title=ct; break;"
                + "        }"
                + "      }"
                + "    }"
                + "    if(title && plat) break;"
                + "  }"
                + "  var clean=href.split('#')[0].split('?')[0];"
                + "  var parts=clean.replace(/^https?:\\/\\/[^\\/]+\\//,'').split('/');"
                + "  if(!title && parts.length>=2){"
                + "    var slug=parts[parts.length-2].replace(/^\\d+-/,'').replace(/-/g,' ');"
                + "    title=tc(decodeURIComponent(slug));"
                + "  }"
                + "  if(!plat && parts.length>=3 && parts[0]!=='games'){ plat=parts[0].toUpperCase(); }"
                + "  if(!title) title=clean;"
                + "  seen[href]=1;"
                + "  out.push({title:title, platform:plat, faqsUrl:clean});"
                + "  if(out.length>=30) break;"
                + "}"
                + "if(out.length===0){"
                + "  var al=document.querySelectorAll('.sr_title a,.sr_name a');"
                + "  for(var j=0;j<al.length;j++){"
                + "    var b=al[j]; var h=(b.href||'').split('#')[0].split('?')[0];"
                + "    if(!h || seen[h]) continue; seen[h]=1;"
                + "    var fu=h.replace(/\\/+$/,'')+'/faqs';"
                + "    out.push({title:(b.innerText||'').trim(), platform:'', faqsUrl:fu});"
                + "    if(out.length>=30) break;"
                + "  }"
                + "}"
                + "var info=(document.title||'')+' | links='+links.length+'/'+document.querySelectorAll('a').length;"
                + "ThorBridge.onGames(JSON.stringify({items:out, info:info}));"
                + "}catch(e){ThorBridge.onGames(JSON.stringify({items:[], info:'ERR:'+e.message}));}})();";
        view.evaluateJavascript(js, null);
    }

    private void showGamesListUi() {
        uiMode = STAGE_SEARCH;
        setReaderControlsVisible(false);
        readerScroll.setVisibility(View.GONE);
        listScroll.setVisibility(View.VISIBLE);
        listContainer.removeAllViews();

        if (lastGames.isEmpty()) {
            setLoading(false, "Nenhum jogo encontrado. Tente encurtar o nome na busca acima.");
            return;
        }
        setLoading(false, lastGames.size() + " jogo(s) encontrado(s) — toque para ver os guias:");
        for (GameHit g : lastGames) {
            listContainer.addView(makeLinkRow(g.title, "", g.platform, v -> loadGuidesForGame(g)),
                    Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), wc, 0, 3, 0, 3));
        }
    }

    // ---------- Etapa 2: Lista nativa de guias do jogo escolhido ----------

    private void loadGuidesForGame(GameHit g) {
        selectedGameName = g.title;
        selectedGameFaqsUrl = g.faqsUrl;
        uiMode = STAGE_GUIDES;
        fetchStage = STAGE_GUIDES;
        setReaderControlsVisible(false);
        readerScroll.setVisibility(View.GONE);
        listScroll.setVisibility(View.VISIBLE);
        listContainer.removeAllViews();
        setLoading(true, "Carregando guias de " + g.title + "...");
        fetcherWeb.loadUrl(g.faqsUrl);
    }

    private void extractGuidesList(WebView view) {
        String js = "(function(){"
                + "var out=[], seen={};"
                + "var links=document.querySelectorAll('a[href*=\"/faqs/\"]');"
                + "for(var i=0;i<links.length;i++){"
                + "  var a=links[i]; var href=a.href||'';"
                + "  if(!/\\/faqs\\/\\d+/.test(href)) continue;"
                + "  var cleanUrl=href.split('#')[0].split('?')[0];"
                + "  if(seen[cleanUrl]) continue;"
                + "  var title=(a.innerText||a.textContent||'').replace(/\\s+/g,' ').trim();"
                + "  if(!title || title.length<2) continue;"
                + "  var row=a.closest('li,tr,.faq_row');"
                + "  var meta=''; var tags=[]; var tagSeen={};"
                + "  if(row){"
                + "    var flairs=row.querySelectorAll('.flair,.faq_plat,.tag,.badge,span.meta_flair,span[class*=\"flair\"]');"
                + "    for(var f=0;f<flairs.length;f++){"
                + "      var ft=(flairs[f].innerText||flairs[f].textContent||'').trim();"
                + "      if(ft && ft.length<=12 && !tagSeen[ft]){ tagSeen[ft]=1; tags.push(ft); }"
                + "    }"
                + "    var raw=(row.innerText||row.textContent||'').replace(/\\s+/g,' ').trim();"
                + "    meta=raw.replace(title,'').trim();"
                + "    for(var tf=0;tf<tags.length;tf++) meta=meta.replace(tags[tf],'').trim();"
                + "    if(meta.length>68) meta=meta.substring(0,68)+'...';"
                + "  }"
                + "  if(tags.length===0){"
                + "    var pm=cleanUrl.match(/^https?:\\/\\/[^\\/]+\\/([a-z0-9-]+)\\//i);"
                + "    if(pm && pm[1] && pm[1]!=='games') tags.push(pm[1].toUpperCase());"
                + "  }"
                + "  seen[cleanUrl]=1;"
                + "  out.push({title:title, meta:meta, tags:tags.join(' | '), url:cleanUrl});"
                + "  if(out.length>=40) break;"
                + "}"
                + "ThorBridge.onGuides(JSON.stringify(out));"
                + "})();";
        view.evaluateJavascript(js, null);
    }

    private void showGuidesListUi() {
        uiMode = STAGE_GUIDES;
        setReaderControlsVisible(false);
        readerScroll.setVisibility(View.GONE);
        listScroll.setVisibility(View.VISIBLE);
        listContainer.removeAllViews();

        if (lastGuides.isEmpty()) {
            setLoading(false, "Nenhum guia encontrado para " + selectedGameName + ".");
            return;
        }
        setLoading(false, selectedGameName + " — " + lastGuides.size() + " guia(s). Toque para abrir em modo texto:");
        for (GuideHit gh : lastGuides) {
            listContainer.addView(makeLinkRow(gh.title, gh.meta, gh.tags, v -> loadGuideText(gh)),
                    Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), wc, 0, 3, 0, 3));
        }
    }

    // ---------- Etapa 3: Abrir guia no modo texto + salvar em cache local ----------

    private void loadGuideText(GuideHit gh) {
        pendingGuideTitle = gh.title;
        pendingGuideUrl = gh.url;
        uiMode = STAGE_TEXT;
        fetchStage = STAGE_TEXT;
        setReaderControlsVisible(false);
        listScroll.setVisibility(View.GONE);
        readerScroll.setVisibility(View.VISIBLE);
        readerText.setText("");
        setLoading(true, "Baixando guia em modo texto (" + gh.title + ")...");
        // ?print=1 abre o guia do GameFAQs diretamente no modo texto/impressao limpo
        String printUrl = gh.url + (gh.url.contains("?") ? "&print=1" : "?print=1");
        fetcherWeb.loadUrl(printUrl);
    }

    private void extractPlainTextGuide(WebView view) {
        String js = "(function(){"
                + "var txt='';"
                + "var pres=document.querySelectorAll('#faqtext pre,.faqtext pre,pre');"
                + "if(pres&&pres.length>0){"
                + "  var parts=[];"
                + "  for(var i=0;i<pres.length;i++){"
                + "    var t=pres[i].innerText||pres[i].textContent||'';"
                + "    if(t.trim().length>30) parts.push(t);"
                + "  }"
                + "  txt=parts.join('\\n\\n');"
                + "}"
                + "if(txt.trim().length<200){"
                + "  var el=document.querySelector('#faqwrap,.faqtext,.ffaq,#content,.body')||document.body;"
                + "  if(el){"
                + "    var clone=el.cloneNode(true);"
                + "    var bad=clone.querySelectorAll('script,style,header,footer,nav,.ad,.ad_unit,.masthead,.sidebar');"
                + "    for(var j=0;j<bad.length;j++) bad[j].remove();"
                + "    txt=clone.innerText||clone.textContent||'';"
                + "  }"
                + "}"
                + "ThorBridge.onGuideText(txt);"
                + "})();";
        view.evaluateJavascript(js, null);
    }

    private void openReaderWithText(String title, String text, boolean restoreSavedProgress) {
        uiMode = STAGE_TEXT;
        fetchStage = STAGE_NONE;
        hideWebVerification();
        setReaderControlsVisible(true);
        listScroll.setVisibility(View.GONE);
        readerScroll.setVisibility(View.VISIBLE);
        readerText.setText(text);
        setLoading(false, (title != null && !title.isEmpty() ? title : currentGame) + "  (em cache)");

        float targetFrac = restoreSavedProgress ? GuideStore.loadProgress(this, currentGame) : 0f;
        currentReadFraction = targetFrac;
        updatePctLabel(targetFrac);
        readerScroll.post(() -> restoreScrollFraction(targetFrac));
    }

    private void restoreScrollFraction(float frac) {
        if (readerScroll == null || readerText == null) return;
        int maxScroll = Math.max(0, readerText.getHeight() - readerScroll.getHeight());
        restoringScroll = true;
        readerScroll.scrollTo(0, Math.round(maxScroll * Math.max(0f, Math.min(1f, frac))));
        readerScroll.postDelayed(() -> restoringScroll = false, 120);
    }

    private void updateScrollProgressFromView() {
        if (readerScroll == null || readerText == null) return;
        int maxScroll = readerText.getHeight() - readerScroll.getHeight();
        float frac = maxScroll <= 0 ? 0f : Math.max(0f, Math.min(1f, readerScroll.getScrollY() / (float) maxScroll));
        currentReadFraction = frac;
        updatePctLabel(frac);
        GuideStore.saveProgress(this, currentGame, frac);
    }

    private void saveCurrentReaderProgress() {
        if (uiMode == STAGE_TEXT) {
            updateScrollProgressFromView();
        }
    }

    private void updatePctLabel(float frac) {
        if (pctBadge != null) pctBadge.setText(Math.round(frac * 100f) + "%");
    }

    /** Linha clicavel de alto contraste com titulo/subtitulo a esquerda e tags de plataforma a direita. */
    private View makeLinkRow(String title, String subtitle, String rightTags, View.OnClickListener l) {
        LinearLayout row = Ui.hbox(wc);
        row.setBackground(Ui.cardBg(wc));
        row.setFocusable(true);
        row.setClickable(true);
        row.setOnClickListener(l);
        int ph = Ui.dp(wc, 12);
        int pv = Ui.dp(wc, 10);
        row.setPadding(ph, pv, ph, pv);

        LinearLayout left = Ui.vbox(wc);
        TextView tv = Ui.text(wc, title, 9.5f, 0xFFF4FAFF);
        tv.setTypeface(Ui.fontBold);
        left.addView(tv, Ui.lp(Ui.MATCH, Ui.WRAP));

        if (subtitle != null && !subtitle.isEmpty()) {
            TextView sub = Ui.text(wc, subtitle, 7.5f, 0xFF96B4D8);
            sub.setSingleLine(true);
            sub.setEllipsize(TextUtils.TruncateAt.END);
            left.addView(sub, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), wc, 0, 3, 0, 0));
        }
        row.addView(left, Ui.lpw(1));

        if (rightTags != null && !rightTags.trim().isEmpty()) {
            LinearLayout pills = Ui.hbox(wc);
            String[] parts = rightTags.contains("|") ? rightTags.split("\\|") : new String[]{rightTags};
            for (String raw : parts) {
                String tag = raw.trim();
                if (tag.isEmpty()) continue;
                TextView pill = Ui.text(wc, tag, 7.5f, 0xFFB8EEFF);
                pill.setTypeface(Ui.fontBold);
                GradientDrawable pbg = new GradientDrawable();
                pbg.setColor(0x382563EB);
                pbg.setCornerRadius(Ui.dp(wc, 7));
                pbg.setStroke(Ui.dp(wc, 1), 0x668CD8FF);
                pill.setBackground(pbg);
                pill.setPadding(Ui.dp(wc, 7), Ui.dp(wc, 3), Ui.dp(wc, 7), Ui.dp(wc, 3));
                pills.addView(pill, Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), wc, 4, 0, 0, 0));
            }
            row.addView(pills, Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), wc, 8, 0, 0, 0));
        }
        return row;
    }

    private void closeGuidePopup() {
        if (!guideOpen) return;
        saveCurrentReaderProgress();
        guideOpen = false;
        fetchStage = STAGE_NONE;
        if (fetcherWeb != null) {
            try {
                fetcherWeb.stopLoading();
                fetcherWeb.destroy();
            } catch (Throwable ignored) {
            }
            fetcherWeb = null;
        }
        if (wm != null && guidePopup != null) {
            try {
                wm.removeView(guidePopup);
            } catch (Throwable ignored) {
            }
        }
        guidePopup = null;
        if (handleView != null) {
            handleView.setVisibility(View.VISIBLE);
            setHandleAlpha(false);
        }
    }

    // ------------------------------------------------------------------ Bridge JS -> Java

    private final class FetchBridge {
        @JavascriptInterface
        public void onGames(String json) {
            main.post(() -> {
                if (!guideOpen || fetchStage != STAGE_SEARCH) return;
                lastGames.clear();
                String debugInfo = "";
                try {
                    JSONObject wrap = new JSONObject(json);
                    debugInfo = wrap.optString("info", "");
                    JSONArray arr = wrap.optJSONArray("items");
                    if (arr != null) {
                        for (int i = 0; i < arr.length(); i++) {
                            JSONObject o = arr.optJSONObject(i);
                            if (o == null) continue;
                            String t = o.optString("title", "").trim();
                            String p = o.optString("platform", "").trim();
                            String u = o.optString("faqsUrl", "").trim();
                            if (!t.isEmpty() && !u.isEmpty()) lastGames.add(new GameHit(t, p, u));
                        }
                    }
                } catch (Throwable ignored) {
                }
                if (lastGames.isEmpty() && isSecurityCheckTitle(debugInfo)) {
                    // Mostra o WebView para o proprio usuario concluir a verificacao do GameFAQs/Cloudflare
                    showWebForUserVerification();
                    return;
                }
                hideWebVerification();
                if (lastGames.isEmpty() && searchRetries < 2 && fetcherWeb != null) {
                    searchRetries++;
                    main.postDelayed(() -> {
                        if (guideOpen && fetchStage == STAGE_SEARCH && fetcherWeb != null) {
                            extractSearchGames(fetcherWeb);
                        }
                    }, 1000);
                    return;
                }
                fetchStage = STAGE_NONE;
                showGamesListUi();
                if (lastGames.isEmpty() && !debugInfo.isEmpty()) {
                    setLoading(false, "Nenhum jogo (" + debugInfo + ")");
                }
            });
        }

        @JavascriptInterface
        public void onGuides(String json) {
            main.post(() -> {
                if (!guideOpen || fetchStage != STAGE_GUIDES) return;
                lastGuides.clear();
                try {
                    JSONArray arr = new JSONArray(json);
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject o = arr.optJSONObject(i);
                        if (o == null) continue;
                        String t = o.optString("title", "").trim();
                        String m = o.optString("meta", "").trim();
                        String tg = o.optString("tags", "").trim();
                        String u = o.optString("url", "").trim();
                        if (!t.isEmpty() && !u.isEmpty()) lastGuides.add(new GuideHit(t, m, tg, u));
                    }
                } catch (Throwable ignored) {
                }
                hideWebVerification();
                fetchStage = STAGE_NONE;
                showGuidesListUi();
            });
        }

        @JavascriptInterface
        public void onGuideText(String text) {
            main.post(() -> {
                if (!guideOpen || fetchStage != STAGE_TEXT) return;
                String clean = text != null ? text.replace("\r\n", "\n").trim() : "";
                if (clean.length() < 40) {
                    setLoading(false, "Nao foi possivel extrair o texto deste guia. Tente outro da lista.");
                    fetchStage = STAGE_NONE;
                    return;
                }
                // Salva no cache local do app (files/guides/) para reabrir instantaneamente
                GuideStore.save(OverlayService.this, currentGame, pendingGuideTitle, pendingGuideUrl, clean);
                GuideStore.saveProgress(OverlayService.this, currentGame, 0f);
                openReaderWithText(pendingGuideTitle, clean, false);
            });
        }
    }

    // ------------------------------------------------------------------ Traducao de tela (ML Kit offline + Auto 1s)

    private String translateModeLabel() {
        if (translateMode == ScreenTranslator.MODE_EN) return "EN";
        if (translateMode == ScreenTranslator.MODE_JA) return "JP";
        return "Auto";
    }

    private void startScreenTranslation(boolean enableAuto) {
        if (wm == null) return;
        autoTranslate = enableAuto;
        lastFrameSample = null;
        lastWatchSample = null;
        lastTextSig = null;
        main.removeCallbacks(autoTick);
        if (handleView != null) handleView.setVisibility(View.INVISIBLE);

        if (!translateOpen) openTranslationShell();
        syncAutoModeUi();
        runTranslationPass(false);
    }

    private void syncAutoModeUi() {
        if (translateAutoBtn != null) {
            translateAutoBtn.setSelected(autoTranslate);
            translateAutoBtn.setText(autoTranslate ? "Auto: ON" : "Auto");
        }
        if (wm != null && translateCanvas != null && translateCanvasLp != null) {
            int wantFlags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                    | (autoTranslate ? WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE : 0);
            if (translateCanvasLp.flags != wantFlags) {
                translateCanvasLp.flags = wantFlags;
                try {
                    wm.updateViewLayout(translateCanvas, translateCanvasLp);
                } catch (Throwable ignored) {
                }
            }
        }
    }

    /** Verifica a cada 1s se a tela mudou SEM esconder os textos (zero piscada enquanto voce le!). */
    private void checkScreenChangeSilently() {
        if (!translateOpen || !autoTranslate || translateBusy) return;
        translateBusy = true;
        ScreenTranslator.captureWatchSample(this, displayId, sample -> {
            translateBusy = false;
            if (!translateOpen || !autoTranslate) return;
            if (sample == null) {
                scheduleNextAutoTick();
                return;
            }
            if (lastWatchSample == null) {
                lastWatchSample = sample;
                scheduleNextAutoTick();
                return;
            }
            if (ScreenTranslator.isFrameSimilar(lastWatchSample, sample)) {
                // Tela igual -> nao mexe nos textos nem pisca!
                scheduleNextAutoTick();
            } else {
                // Tela mudou -> faz 1 captura limpa e atualiza as traducoes
                runTranslationPass(true);
            }
        });
    }

    private void runTranslationPass(boolean silentIfUnchanged) {
        if (!translateOpen || translateBusy) return;
        translateBusy = true;
        main.removeCallbacks(autoTick);

        final int[] prevSample = silentIfUnchanged ? lastFrameSample : null;
        final String prevSig = silentIfUnchanged ? lastTextSig : null;

        // Nunca esconde a barra superior; so esconde as caixas traduzidas brevemente durante o screencap
        if (translateCanvas != null) translateCanvas.setVisibility(View.INVISIBLE);

        main.postDelayed(() -> ScreenTranslator.captureAndTranslate(
                OverlayService.this, displayId, translateMode, prevSample, prevSig, new ScreenTranslator.Callback() {
                    @Override
                    public void onCaptured() {
                        if (!translateOpen) return;
                        if (translateCanvas != null) translateCanvas.setVisibility(View.VISIBLE);
                    }

                    @Override
                    public void onStatus(String msg) {
                        if (!translateOpen || silentIfUnchanged) return;
                        if (translateStatusPill != null) translateStatusPill.setText(msg);
                    }

                    @Override
                    public void onDone(ScreenTranslator.Result res) {
                        translateBusy = false;
                        if (!translateOpen) return;
                        if (translateCanvas != null) translateCanvas.setVisibility(View.VISIBLE);

                        if (res.unchanged) {
                            // Texto identico -> mantem o texto traduzido atual e renova referencia visual
                            refreshWatchSampleThenSchedule();
                            return;
                        }
                        if (res.frameSample != null) lastFrameSample = res.frameSample;
                        lastTextSig = res.textSig;

                        if (res.error != null && !res.error.isEmpty()) {
                            if (translateStatusPill != null) translateStatusPill.setText(res.error);
                            if (!silentIfUnchanged && translateCanvas != null) translateCanvas.setResult(null);
                        } else {
                            if (translateStatusPill != null) {
                                translateStatusPill.setText(autoTranslate
                                        ? ("Auto • " + res.srcLang + "->PT")
                                        : (res.srcLang + " -> PT (" + res.blocks.size() + ")"));
                            }
                            if (translateCanvas != null) translateCanvas.setResult(res);
                        }
                        refreshWatchSampleThenSchedule();
                    }
                }), 40);
    }

    /** Grava a referencia visual ja COM o texto traduzido na tela para detectar mudancas futuras sem piscar. */
    private void refreshWatchSampleThenSchedule() {
        if (!translateOpen || !autoTranslate) return;
        main.postDelayed(() -> {
            if (!translateOpen || !autoTranslate || translateBusy) return;
            ScreenTranslator.captureWatchSample(this, displayId, sample -> {
                if (sample != null) lastWatchSample = sample;
                scheduleNextAutoTick();
            });
        }, 220L);
    }

    private void scheduleNextAutoTick() {
        main.removeCallbacks(autoTick);
        if (translateOpen && autoTranslate) {
            main.postDelayed(autoTick, 1000L);
        }
    }

    private void openTranslationShell() {
        if (translateOpen || wm == null) return;
        translateOpen = true;

        // Janela 1: camada das caixas traduzidas (no modo Auto fica passthrough para voce jogar normalmente)
        translateCanvas = new TranslateCanvasView(wc);
        translateCanvas.setOnClickListener(v -> {
            if (!autoTranslate) closeTranslationOverlay();
        });
        translateCanvasLp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | (autoTranslate ? WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE : 0),
                PixelFormat.TRANSLUCENT);

        // Janela 2: barra compacta flutuante no topo (sempre clicavel)
        LinearLayout bar = Ui.hbox(wc);
        GradientDrawable bbg = new GradientDrawable();
        bbg.setColor(0xE00A1326);
        bbg.setCornerRadius(Ui.dp(wc, 14));
        bbg.setStroke(Ui.dp(wc, 1), 0x558CD8FF);
        bar.setBackground(bbg);
        int bp = Ui.dp(wc, 5);
        bar.setPadding(Ui.dp(wc, 10), bp, bp, bp);

        translateStatusPill = Ui.text(wc, "Traduzindo...", 7.5f, Ui.C0);
        translateStatusPill.setSingleLine(true);
        translateStatusPill.setEllipsize(TextUtils.TruncateAt.END);
        bar.addView(translateStatusPill, Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), wc, 0, 0, 6, 0));

        translateAutoBtn = smallBtn("Auto", v -> {
            autoTranslate = !autoTranslate;
            syncAutoModeUi();
            if (autoTranslate) {
                lastWatchSample = null;
                refreshWatchSampleThenSchedule();
            } else {
                main.removeCallbacks(autoTick);
            }
        });
        translateAutoBtn.setBackground(Ui.toggleBg(wc));
        translateAutoBtn.setTextColor(Ui.toggleText());
        bar.addView(translateAutoBtn, Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), wc, 0, 0, 4, 0));

        translateModeBtn = smallBtn(translateModeLabel(), v -> {
            translateMode = (translateMode + 1) % 3;
            translateModeBtn.setText(translateModeLabel());
            lastFrameSample = null;
            lastTextSig = null;
            runTranslationPass(false);
        });
        bar.addView(translateModeBtn, Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), wc, 0, 0, 4, 0));

        TextView refreshBtn = smallBtn("Atualizar", v -> {
            lastFrameSample = null;
            lastTextSig = null;
            runTranslationPass(false);
        });
        bar.addView(refreshBtn, Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), wc, 0, 0, 4, 0));

        TextView closeBtn = smallBtn("\u2715", v -> closeTranslationOverlay());
        bar.addView(closeBtn, Ui.lp(Ui.WRAP, Ui.WRAP));

        translateBarWindow = bar;
        WindowManager.LayoutParams barLp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT);
        barLp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        barLp.y = Ui.dp(wc, 8);

        try {
            wm.addView(translateCanvas, translateCanvasLp);
            wm.addView(translateBarWindow, barLp);
        } catch (Throwable t) {
            closeTranslationOverlay();
        }
    }

    private void closeTranslationOverlay() {
        main.removeCallbacks(autoTick);
        autoTranslate = false;
        translateBusy = false;
        lastFrameSample = null;
        lastWatchSample = null;
        lastTextSig = null;
        if (!translateOpen) return;
        translateOpen = false;
        if (wm != null && translateBarWindow != null) {
            try {
                wm.removeView(translateBarWindow);
            } catch (Throwable ignored) {
            }
        }
        if (wm != null && translateCanvas != null) {
            try {
                wm.removeView(translateCanvas);
            } catch (Throwable ignored) {
            }
        }
        translateBarWindow = null;
        translateCanvas = null;
        translateStatusPill = null;
        translateAutoBtn = null;
        if (handleView != null && !guideOpen) {
            handleView.setVisibility(View.VISIBLE);
            setHandleAlpha(false);
        }
    }

    /** Desenha as caixas traduzidas em Portugues exatamente sobre os blocos de texto do jogo. */
    private static final class TranslateCanvasView extends View {
        private final Paint boxFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint boxStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final android.text.TextPaint textPaint = new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final RectF dst = new RectF();
        private final float rad;
        private final float pad;
        private ScreenTranslator.Result result;

        TranslateCanvasView(Context c) {
            super(c);
            rad = Ui.dp(c, 8);
            pad = Ui.dp(c, 5);
            boxFill.setStyle(Paint.Style.FILL);
            boxFill.setColor(0xE0081124);
            boxStroke.setStyle(Paint.Style.STROKE);
            boxStroke.setStrokeWidth(Ui.dp(c, 1));
            boxStroke.setColor(0x668CD8FF);
            textPaint.setColor(0xFFF4FAFF);
            textPaint.setTypeface(Ui.font != null ? Ui.font : Typeface.SANS_SERIF);
        }

        void setResult(ScreenTranslator.Result r) {
            this.result = r;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas cv) {
            if (result == null || result.blocks == null || result.blocks.isEmpty()) return;
            float vw = getWidth();
            float vh = getHeight();
            if (vw <= 0 || vh <= 0 || result.imgW <= 0 || result.imgH <= 0) return;

            float sx = vw / (float) result.imgW;
            float sy = vh / (float) result.imgH;

            for (ScreenTranslator.Block b : result.blocks) {
                if (b.box == null || b.translated == null || b.translated.isEmpty()) continue;
                float l = Math.max(4f, b.box.left * sx - pad);
                float t = Math.max(4f, b.box.top * sy - pad);
                float r = Math.min(vw - 4f, b.box.right * sx + pad);
                float bt = Math.min(vh - 4f, b.box.bottom * sy + pad);
                float w = Math.max(Ui.dp(getContext(), 70), r - l);
                if (l + w > vw - 4f) l = Math.max(4f, vw - 4f - w);
                float h = Math.max(Ui.dp(getContext(), 24), bt - t);

                // Ajusta o tamanho da fonte automaticamente para caber bem na caixa original
                float maxTextW = Math.max(24f, w - pad * 2f);
                float ts = Math.max(Ui.dp(getContext(), 11), Math.min(Ui.dp(getContext(), 18), h * 0.42f));
                android.text.StaticLayout layout = null;
                for (int tries = 0; tries < 6; tries++) {
                    textPaint.setTextSize(ts);
                    layout = android.text.StaticLayout.Builder
                            .obtain(b.translated, 0, b.translated.length(), textPaint, (int) maxTextW)
                            .setAlignment(android.text.Layout.Alignment.ALIGN_NORMAL)
                            .setLineSpacing(0f, 1.12f)
                            .setIncludePad(false)
                            .build();
                    if (layout.getHeight() <= h - pad || ts <= Ui.dp(getContext(), 10)) break;
                    ts *= 0.86f;
                }
                if (layout == null) continue;
                float finalH = Math.max(h, layout.getHeight() + pad * 2f);
                if (t + finalH > vh - 4f) t = Math.max(4f, vh - 4f - finalH);

                dst.set(l, t, l + w, t + finalH);
                cv.drawRoundRect(dst, rad, rad, boxFill);
                cv.drawRoundRect(dst, rad, rad, boxStroke);

                cv.save();
                float textTop = t + (finalH - layout.getHeight()) * 0.5f;
                cv.translate(l + pad, textTop);
                layout.draw(cv);
                cv.restore();
            }
        }
    }

    // ------------------------------------------------------------------ Meia-esfera com "M" na borda direita

    private static final class HalfSphereView extends View {
        private final Paint fillP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rimP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path clip = new Path();
        private final RectF oval = new RectF();

        HalfSphereView(Context c) {
            super(c);
            fillP.setStyle(Paint.Style.FILL);
            rimP.setStyle(Paint.Style.STROKE);
            rimP.setStrokeWidth(Ui.dp(c, 1.4f));
            rimP.setColor(0x888CD8FF);

            textP.setColor(0xFFF4FAFF);
            textP.setTypeface(Ui.fontBold != null ? Ui.fontBold : Typeface.DEFAULT_BOLD);
            textP.setTextAlign(Paint.Align.CENTER);
            textP.setShadowLayer(4f, 0f, 1f, 0x88000000);
        }

        @Override
        protected void onDraw(Canvas cv) {
            float w = getWidth();
            float h = getHeight();
            if (w <= 2f || h <= 2f) return;

            float r = Math.min(w * 0.96f, h * 0.48f);
            float cy = h * 0.5f;
            oval.set(w - r, cy - r, w + r, cy + r);

            fillP.setShader(new LinearGradient(w - r, cy - r, w, cy + r,
                    0xD81B2C4A, 0xE60A1326, Shader.TileMode.CLAMP));
            clip.reset();
            clip.addArc(oval, 90f, 180f);
            clip.close();
            cv.drawPath(clip, fillP);
            fillP.setShader(null);

            cv.drawArc(oval, 90f, 180f, false, rimP);

            textP.setTextSize(r * 0.68f);
            Paint.FontMetrics fm = textP.getFontMetrics();
            float tx = w - r * 0.48f;
            float ty = cy - (fm.ascent + fm.descent) * 0.5f;
            cv.drawText("M", tx, ty, textP);
        }
    }

    private class EdgeDragListener implements View.OnTouchListener {
        private float sy;
        private int oy;
        private boolean moved;

        @Override
        public boolean onTouch(View v, MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    sy = e.getRawY();
                    oy = handleLp.y;
                    moved = false;
                    setHandleAlpha(true);
                    return true;
                case MotionEvent.ACTION_MOVE:
                    float dy = e.getRawY() - sy;
                    if (Math.abs(dy) > Ui.dp(v.getContext(), 6)) moved = true;
                    if (moved) {
                        closeDropdown();
                        int maxY = Math.max(0, wc.getResources().getDisplayMetrics().heightPixels - handleLp.height);
                        handleLp.y = Math.max(0, Math.min(maxY, oy + (int) dy));
                        try {
                            wm.updateViewLayout(handleView, handleLp);
                        } catch (Throwable ignored) {
                        }
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    if (moved) {
                        Prefs.putInt(OverlayService.this, "ov_y", handleLp.y);
                        setHandleAlpha(false);
                    } else {
                        toggleDropdown();
                    }
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    if (!dropdownOpen) setHandleAlpha(false);
                    return true;
                default:
                    return false;
            }
        }
    }
}
