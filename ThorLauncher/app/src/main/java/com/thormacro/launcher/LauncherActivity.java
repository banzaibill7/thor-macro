package com.thormacro.launcher;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.os.BatteryManager;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Display;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

import rikka.shizuku.Shizuku;

/** Launcher da tela de baixo, com abas: APPS, ABERTOS, AJUSTES (e notificacoes no botao X). */
public class LauncherActivity extends Activity {
    public static final String EXTRA_TAB = "tab";
    public static final String EXTRA_HERE = "here";
    public static final int TAB_APPS = 0, TAB_RA = 1, TAB_ANDROID = 2, TAB_TASKS = 3, TAB_QUICK = 4;

    public interface Tab {
        View view();

        void onShow();

        void onHide();
    }

    // Dock inferior: apenas os icones (Configs sai da dock e abre via botao START / canto inferior direito)
    private static final int[] DOCK_ICONS = {Ui.ICON_HOME, Ui.ICON_TROPHY, Ui.ICON_ANDROID, Ui.ICON_TASKS};
    private static final String[] TAB_TITLES = {"Home", "RetroAchievements", "Apps", "Tasks", "Configs"};

    private Tab[] tabs;
    private AppsTab appsTab;
    private RetroAchievementsTab raTab;
    private QuickTab quickTab;
    private FrameLayout barFrame;
    private FrameLayout dockWrap;
    private LinearLayout root;
    private int safeInL, safeInT, safeInR, safeInB;
    private android.graphics.drawable.Drawable ambientBg;
    private ImageView[] tabButtons;
    private FrameLayout content;
    private int current = -1;
    private int lastNonConfigTab = TAB_APPS;
    private View miniOrbIcon;
    private View dockSelectorPill;
    private TextView screenTitle, clock;
    private LinearLayout mosaicHeader;
    private TextView mosaicGameTitle, mosaicGameEmu;
    private PlatformsView.ChipIconView mosaicChipIcon;
    private boolean mosaicHeaderVisible;
    private ShizukuStatusView shizukuIcon;
    private WifiStatusView wifiIcon;
    private BatteryStatusView batteryIcon;
    private boolean created;
    private boolean ltDown, rtDown;
    private long lastLtMs, lastRtMs;

    private final Shizuku.OnBinderReceivedListener binderListener = this::onShizukuChanged;
    private final Shizuku.OnBinderDeadListener deadListener = this::onShizukuChanged;
    private final Shizuku.OnRequestPermissionResultListener permListener =
            (requestCode, grantResult) -> onShizukuChanged();

    private final BroadcastReceiver statusReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            if (Intent.ACTION_BATTERY_CHANGED.equals(i.getAction())) updateBattery(i);
            else updateStatus();
        }
    };

    private final BroadcastReceiver packageReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            if (appsTab != null) appsTab.reload();
        }
    };

    // ------------------------------------------------------------------ ciclo de vida

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (redirectToBottom()) return;
        created = true;
        Ui.init(this);

        // Edge-to-edge + suporte a notch / punch-hole em telas 16:9, 20:9, 21:9, 1:1, 4:3, 3:2, 5:3
        android.view.Window win = getWindow();
        if (win != null) {
            win.setStatusBarColor(android.graphics.Color.TRANSPARENT);
            win.setNavigationBarColor(android.graphics.Color.TRANSPARENT);
            if (android.os.Build.VERSION.SDK_INT >= 28) {
                android.view.WindowManager.LayoutParams wlp = win.getAttributes();
                wlp.layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
                win.setAttributes(wlp);
            }
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                win.setDecorFitsSystemWindows(false);
            } else {
                win.getDecorView().setSystemUiVisibility(
                        View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
            }
        }

        // Fundo animado em View dedicada separada do conteudo para evitar invalidar a arvore inteira a cada frame
        FrameLayout outerRoot = new FrameLayout(this);
        View bgView = new View(this);
        ambientBg = Ui.ambientBg();
        Ui.setAmbientTheme(ambientBg, Prefs.getString(this, Prefs.BG_THEME, "blue"));
        bgView.setBackground(ambientBg);
        outerRoot.addView(bgView, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));

        root = Ui.vbox(this);
        root.setBackground(null);
        applyRootPadding();
        outerRoot.addView(root, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));

        // Em modo tela cheia imersivo, aplicamos apenas os recortes fisicos (notch/punch-hole)
        outerRoot.setOnApplyWindowInsetsListener((v, insets) -> {
            int inL = 0, inT = 0, inR = 0, inB = 0;
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets cut = insets.getInsets(android.view.WindowInsets.Type.displayCutout());
                inL = cut.left;
                inT = cut.top;
                inR = cut.right;
                inB = cut.bottom;
            } else if (android.os.Build.VERSION.SDK_INT >= 28 && insets.getDisplayCutout() != null) {
                android.view.DisplayCutout dc = insets.getDisplayCutout();
                inL = dc.getSafeInsetLeft();
                inT = dc.getSafeInsetTop();
                inR = dc.getSafeInsetRight();
                inB = dc.getSafeInsetBottom();
            }
            safeInL = inL;
            safeInT = inT;
            safeInR = inR;
            safeInB = inB;
            applyRootPadding();
            return insets;
        });

        // Barra de status superior maior, mais clara que o resto da interface mas ainda semi-transparente (Mockup 1)
        barFrame = new FrameLayout(this);
        barFrame.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        applyStatusBarBg();
        LinearLayout bar = Ui.hbox(this);
        bar.setBackground(null);
        bar.setPadding(Ui.dp(this, 14), Ui.dp(this, 9), Ui.dp(this, 14), Ui.dp(this, 9));

        miniOrbIcon = Ui.miniOrbView(this);
        bar.addView(miniOrbIcon, Ui.margins(new LinearLayout.LayoutParams(Ui.dp(this, 22), Ui.dp(this, 22)), this, 0, 0, 8, 0));

        screenTitle = Ui.text(this, "Home", 11.2f, Ui.C0);
        screenTitle.setTypeface(Ui.font);
        screenTitle.setFocusable(false);
        screenTitle.setFocusableInTouchMode(false);
        bar.addView(screenTitle, Ui.lpw(1));

        // Cabecalho do mosaico de jogos: substitui "Home" na mesma altura com (< Nome do Jogo  [CPU] Emulador)
        mosaicHeader = Ui.hbox(this);
        mosaicHeader.setVisibility(View.GONE);
        mosaicHeader.setGravity(Gravity.CENTER_VERTICAL);
        mosaicHeader.setFocusable(false);

        LinearLayout mosaicBackTap = Ui.hbox(this);
        mosaicBackTap.setGravity(Gravity.CENTER_VERTICAL);
        mosaicBackTap.setClickable(true);
        mosaicBackTap.setFocusable(false);
        mosaicBackTap.setOnClickListener(v -> {
            if (appsTab != null && appsTab.onBack()) UiSound.back();
        });
        TextView backArrow = Ui.text(this, "< ", 10f, Ui.C0);
        backArrow.setTypeface(Ui.fontBold);
        mosaicGameTitle = Ui.text(this, "", 9.8f, Ui.C0);
        mosaicGameTitle.setTypeface(Ui.fontBold);
        mosaicGameTitle.setSingleLine(true);
        mosaicGameTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        mosaicBackTap.addView(backArrow, Ui.lp(Ui.WRAP, Ui.WRAP));
        mosaicBackTap.addView(mosaicGameTitle, new LinearLayout.LayoutParams(0, Ui.WRAP, 1f));
        mosaicHeader.addView(mosaicBackTap, new LinearLayout.LayoutParams(0, Ui.WRAP, 1f));

        mosaicChipIcon = new PlatformsView.ChipIconView(this);
        mosaicHeader.addView(mosaicChipIcon, Ui.margins(
                new LinearLayout.LayoutParams(Ui.dp(this, 15), Ui.dp(this, 15)), this, 10, 0, 4, 0));

        mosaicGameEmu = Ui.text(this, "", 8.0f, 0xFF8CD8FF);
        mosaicGameEmu.setTypeface(Ui.fontBold);
        mosaicGameEmu.setSingleLine(true);
        mosaicGameEmu.setEllipsize(android.text.TextUtils.TruncateAt.END);
        mosaicGameEmu.setMaxWidth(Ui.dp(this, 150));
        mosaicHeader.addView(mosaicGameEmu, Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), this, 0, 0, 6, 0));

        bar.addView(mosaicHeader, Ui.lpw(1));

        shizukuIcon = new ShizukuStatusView(this);
        bar.addView(shizukuIcon, Ui.margins(new LinearLayout.LayoutParams(Ui.dp(this, 18), Ui.dp(this, 18)), this, 8, 0, 0, 0));

        wifiIcon = new WifiStatusView(this);
        bar.addView(wifiIcon, Ui.margins(new LinearLayout.LayoutParams(Ui.dp(this, 20), Ui.dp(this, 18)), this, 8, 0, 0, 0));

        batteryIcon = new BatteryStatusView(this);
        bar.addView(batteryIcon, Ui.margins(new LinearLayout.LayoutParams(Ui.dp(this, 36), Ui.dp(this, 18)), this, 8, 0, 0, 0));

        clock = statusText(bar);
        barFrame.addView(bar, new FrameLayout.LayoutParams(Ui.MATCH, Ui.WRAP));
        root.addView(barFrame, Ui.lp(Ui.MATCH, Ui.WRAP));

        // Area principal em FrameLayout para o conteudo passar suavemente por tras do dock inferior
        FrameLayout bodyFrame = new FrameLayout(this);
        bodyFrame.setClipChildren(false);
        LinearLayout.LayoutParams bflp = new LinearLayout.LayoutParams(Ui.MATCH, 0, 1f);
        bflp.topMargin = Ui.dp(this, 2);
        root.addView(bodyFrame, bflp);

        content = new FrameLayout(this);
        content.setClipChildren(false);
        bodyFrame.addView(content, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));

        // Dock inferior mais grossa em pilula branca fosca semi-transparente + cursor de selecao deslizante suave (Mockup 1)
        dockWrap = new FrameLayout(this);
        dockWrap.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        dockWrap.setElevation(Ui.dp(this, 18));
        dockWrap.setPadding(Ui.dp(this, 12), Ui.dp(this, 4), Ui.dp(this, 12), Ui.dp(this, 8));
        dockWrap.setBackground(null);

        FrameLayout dockPill = new FrameLayout(this);
        dockPill.setBackground(Ui.frostedPillBg(this));
        dockPill.setPadding(Ui.dp(this, 8), Ui.dp(this, 6), Ui.dp(this, 8), Ui.dp(this, 6));
        dockPill.setElevation(Ui.dp(this, 4));
        dockPill.setClipChildren(false);
        dockPill.setClipToPadding(false);

        dockSelectorPill = new View(this);
        dockSelectorPill.setBackground(Ui.dockSelectionPillBg(this));
        dockPill.addView(dockSelectorPill, new FrameLayout.LayoutParams(Ui.dp(this, 64), Ui.dp(this, 40), Gravity.START | Gravity.CENTER_VERTICAL));

        LinearLayout dockIcons = Ui.hbox(this);
        dockIcons.setGravity(Gravity.CENTER);
        dockIcons.setBackground(null);
        tabButtons = new ImageView[DOCK_ICONS.length];
        for (int i = 0; i < DOCK_ICONS.length; i++) {
            final int idx = i;
            ImageView btn = Ui.dockButton(this, DOCK_ICONS[i], v -> selectTab(idx));
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(Ui.dp(this, 64), Ui.dp(this, 40));
            blp.setMargins(Ui.dp(this, 4), 0, Ui.dp(this, 4), 0);
            dockIcons.addView(btn, blp);
            tabButtons[i] = btn;
        }
        dockPill.addView(dockIcons, new FrameLayout.LayoutParams(Ui.WRAP, Ui.WRAP, Gravity.CENTER));
        dockWrap.addView(dockPill, new FrameLayout.LayoutParams(Ui.WRAP, Ui.WRAP, Gravity.CENTER));

        LinearLayout startCfg = Ui.startConfigsButton(this, v -> toggleConfigs());
        startCfg.setElevation(Ui.dp(this, 4));
        dockWrap.addView(startCfg, new FrameLayout.LayoutParams(Ui.WRAP, Ui.WRAP, Gravity.END | Gravity.CENTER_VERTICAL));

        bodyFrame.addView(dockWrap, new FrameLayout.LayoutParams(Ui.MATCH, Ui.WRAP, Gravity.BOTTOM));

        setContentView(outerRoot);
        applyImmersiveMode();
        root.getViewTreeObserver().addOnGlobalFocusChangeListener((oldF, newF) -> {
            if (oldF != null && newF != null && newF != oldF) UiSound.move();
        });

        appsTab = new AppsTab(this);
        barFrame.addView(appsTab.topDotsView(), new FrameLayout.LayoutParams(Ui.WRAP, Ui.WRAP, Gravity.CENTER));
        raTab = new RetroAchievementsTab(this);
        Tab androidAppsTab = appsTab.androidAppsTab();
        TasksTab tasksTab = new TasksTab(this);
        quickTab = new QuickTab(this);
        tabs = new Tab[]{appsTab, raTab, androidAppsTab, tasksTab, quickTab};
        for (Tab t : tabs) {
            t.view().setVisibility(View.GONE);
            content.addView(t.view(), new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
        }
        selectTab(getIntent() != null ? getIntent().getIntExtra(EXTRA_TAB, TAB_APPS) : TAB_APPS);
        onAdvancedModeChanged();
        Ui.applyThemeContrast(root);

        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_TIME_TICK);
        f.addAction(Intent.ACTION_TIME_CHANGED);
        f.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        f.addAction(Intent.ACTION_BATTERY_CHANGED);
        f.addAction(WifiManager.WIFI_STATE_CHANGED_ACTION);
        f.addAction(ConnectivityManager.CONNECTIVITY_ACTION);
        registerReceiver(statusReceiver, f);

        IntentFilter pf = new IntentFilter();
        pf.addAction(Intent.ACTION_PACKAGE_ADDED);
        pf.addAction(Intent.ACTION_PACKAGE_REMOVED);
        pf.addAction(Intent.ACTION_PACKAGE_CHANGED);
        pf.addAction(Intent.ACTION_PACKAGE_REPLACED);
        pf.addDataScheme("package");
        registerReceiver(packageReceiver, pf);

        try {
            Shizuku.addBinderReceivedListenerSticky(binderListener);
            Shizuku.addBinderDeadListener(deadListener);
            Shizuku.addRequestPermissionResultListener(permListener);
        } catch (Throwable ignored) {
        }

        Intent bi = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (bi != null) updateBattery(bi);
        updateStatus();
    }

    private TextView statusText(LinearLayout bar) {
        TextView t = Ui.text(this, "", 8.5f, Ui.C1);
        bar.addView(t, Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), this, 10, 0, 0, 0));
        return t;
    }

    /** Se abriu na tela de cima (invisivel), reabre na tela de baixo. */
    private boolean redirectToBottom() {
        Display d = DisplayUtil.currentDisplay(this);
        if (d == null || d.getDisplayId() != Display.DEFAULT_DISPLAY) return false;
        Intent in = getIntent();
        if (in != null && in.getBooleanExtra(EXTRA_HERE, false)) return false;
        int bottom = DisplayUtil.bottomDisplayId(this);
        if (bottom < 0) return false;
        Intent i = new Intent(this, LauncherActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_MULTIPLE_TASK);
        if (in != null) i.putExtra(EXTRA_TAB, in.getIntExtra(EXTRA_TAB, TAB_APPS));
        try {
            startActivity(i, DisplayUtil.optionsFor(bottom));
        } catch (Throwable t) {
            return false;
        }
        finishAndRemoveTask();
        return true;
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (created && intent != null && intent.hasExtra(EXTRA_TAB)) {
            selectTab(intent.getIntExtra(EXTRA_TAB, TAB_APPS));
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!created) return;
        applyImmersiveMode();
        DisplayUtil.remember(this, myDisplayId());
        OverlayService.hideIfAuto(this);
        updateStatus();
        if (current >= 0) tabs[current].onShow();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && created) applyImmersiveMode();
    }

    /** Oculta a barra de status e a barra de navegacao do Android dentro do Orb. */
    @SuppressWarnings("deprecation")
    private void applyImmersiveMode() {
        try {
            android.view.Window win = getWindow();
            if (win == null || win.peekDecorView() == null) return;
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                android.view.WindowInsetsController ctrl = win.getInsetsController();
                if (ctrl != null) {
                    ctrl.hide(android.view.WindowInsets.Type.statusBars()
                            | android.view.WindowInsets.Type.navigationBars());
                    ctrl.setSystemBarsBehavior(
                            android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                }
            } else {
                win.getDecorView().setSystemUiVisibility(
                        View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                                | View.SYSTEM_UI_FLAG_FULLSCREEN
                                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
            }
        } catch (Throwable ignored) {
        }
    }

    private void applyRootPadding() {
        if (root == null) return;
        // Faixa superior encostada no topo como no Mockup 1 (mantendo safe insets de notch)
        root.setPadding(safeInL, safeInT, safeInR, safeInB);
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (!created) return;
        if (current >= 0) tabs[current].onHide();
    }

    @Override
    protected void onDestroy() {
        if (created) {
            try {
                unregisterReceiver(statusReceiver);
                unregisterReceiver(packageReceiver);
            } catch (Throwable ignored) {
            }
            try {
                Shizuku.removeBinderReceivedListener(binderListener);
                Shizuku.removeBinderDeadListener(deadListener);
                Shizuku.removeRequestPermissionResultListener(permListener);
            } catch (Throwable ignored) {
            }
        }
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (!created) {
            super.onBackPressed();
            return;
        }
        if (current != TAB_APPS) {
            UiSound.back();
            selectTab(TAB_APPS);
            if (appsTab != null) appsTab.showDefault();
        } else if (appsTab != null) {
            if (appsTab.onBack()) UiSound.back();
        }
        // Na aba EMULADORES o Voltar nao faz nada (e a tela principal).
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (created) {
            int k = e.getKeyCode();
            // Botao START abre/fecha Configs e nao age mais como botao de selecao
            if (k == KeyEvent.KEYCODE_BUTTON_START) {
                if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) {
                    toggleConfigs();
                }
                return true;
            }
        }
        if (created && e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) {
            int k = e.getKeyCode();
            if (k == KeyEvent.KEYCODE_BUTTON_L1) {
                stepTab(-1);
                return true;
            }
            if (k == KeyEvent.KEYCODE_BUTTON_R1) {
                stepTab(1);
                return true;
            }
            if (current == TAB_APPS && appsTab != null) {
                if (k == KeyEvent.KEYCODE_BUTTON_L2) {
                    long now = SystemClock.uptimeMillis();
                    if (now - lastLtMs > 220) {
                        lastLtMs = now;
                        if (appsTab.isInsidePlatform()) appsTab.jumpPlatformLetter(-1);
                        else appsTab.stepMode(-1);
                    }
                    return true;
                }
                if (k == KeyEvent.KEYCODE_BUTTON_R2) {
                    long now = SystemClock.uptimeMillis();
                    if (now - lastRtMs > 220) {
                        lastRtMs = now;
                        if (appsTab.isInsidePlatform()) appsTab.jumpPlatformLetter(1);
                        else appsTab.stepMode(1);
                    }
                    return true;
                }
                if (k == KeyEvent.KEYCODE_BUTTON_SELECT) {
                    if (appsTab.openCurrentPicker()) return true;
                }
            }
        }
        return super.dispatchKeyEvent(e);
    }

    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent ev) {
        if (created && current == TAB_APPS && appsTab != null
                && (ev.getSource() & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
                && ev.getAction() == MotionEvent.ACTION_MOVE) {
            float lt = Math.max(ev.getAxisValue(MotionEvent.AXIS_LTRIGGER), ev.getAxisValue(MotionEvent.AXIS_BRAKE));
            float rt = Math.max(ev.getAxisValue(MotionEvent.AXIS_RTRIGGER), ev.getAxisValue(MotionEvent.AXIS_GAS));
            long now = SystemClock.uptimeMillis();
            if (lt > 0.55f && !ltDown) {
                ltDown = true;
                if (now - lastLtMs > 220) {
                    lastLtMs = now;
                    if (appsTab.isInsidePlatform()) appsTab.jumpPlatformLetter(-1);
                    else appsTab.stepMode(-1);
                }
            } else if (lt < 0.25f) {
                ltDown = false;
            }
            if (rt > 0.55f && !rtDown) {
                rtDown = true;
                if (now - lastRtMs > 220) {
                    lastRtMs = now;
                    if (appsTab.isInsidePlatform()) appsTab.jumpPlatformLetter(1);
                    else appsTab.stepMode(1);
                }
            } else if (rt < 0.25f) {
                rtDown = false;
            }
        }
        return super.dispatchGenericMotionEvent(ev);
    }

    // ------------------------------------------------------------------ abas e status

    private void updateHeaderTitle() {
        if (screenTitle == null) return;
        if (current >= 0 && current < TAB_TITLES.length) {
            screenTitle.setText(TAB_TITLES[current]);
        }
    }

    /** Atualiza o cabecalho da barra de status quando estamos dentro do mosaico de jogos. */
    public void setMosaicHeader(boolean inside, String title, String emu) {
        mosaicHeaderVisible = inside;
        if (mosaicGameTitle != null) mosaicGameTitle.setText(title != null ? title : "");
        if (mosaicGameEmu != null) {
            String e = emu != null ? emu : "";
            mosaicGameEmu.setText(e);
            int emuVis = e.isEmpty() ? View.GONE : View.VISIBLE;
            mosaicGameEmu.setVisibility(emuVis);
            if (mosaicChipIcon != null) mosaicChipIcon.setVisibility(emuVis);
        }
        syncBackgroundWaves();
    }

    /** Mantem as ondas animadas somente na aba Home -> sub-aba Plataformas e sincroniza dock, titulo e bolinhas do topo. */
    public void syncBackgroundWaves() {
        boolean showWaves = Ui.animationsEnabled
                && current == TAB_APPS
                && appsTab != null
                && appsTab.isOnPlatformsCarousel();
        Ui.setAmbientWavesEnabled(ambientBg, showWaves);
        boolean insidePlat = current == TAB_APPS && appsTab != null && appsTab.isInsidePlatform();
        if (dockWrap != null) dockWrap.setVisibility(insidePlat ? View.GONE : View.VISIBLE);
        if (miniOrbIcon != null) miniOrbIcon.setVisibility(insidePlat ? View.GONE : View.VISIBLE);
        if (screenTitle != null) screenTitle.setVisibility(insidePlat ? View.GONE : View.VISIBLE);
        if (mosaicHeader != null) mosaicHeader.setVisibility((insidePlat && mosaicHeaderVisible) ? View.VISIBLE : View.GONE);
        applyStatusBarBg();
        if (appsTab != null) {
            boolean showDots = current == TAB_APPS && !insidePlat;
            appsTab.topDotsView().setVisibility(showDots ? View.VISIBLE : View.GONE);
        }
        applyRootPadding();
    }

    /** Expoe o fundo animado para a refracao/difusao Liquid Glass dos orbes no carrossel. */
    public android.graphics.drawable.Drawable ambientDrawable() {
        return ambientBg;
    }

    private void applyStatusBarBg() {
        if (barFrame == null) return;
        int[] cols = Ui.isLightTheme()
                ? new int[]{0xCCFFFFFF, 0xA8F6FBFF}
                : new int[]{0xC00D182C, 0x8C0A1324};
        barFrame.setBackground(new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, cols));
    }

    /** Move suavemente o cursor azul-gelo da dock inferior ate o icone da aba selecionada. */
    private void animateDockSelector(int idx, boolean animate) {
        if (dockSelectorPill == null || tabButtons == null) return;
        if (idx < 0 || idx >= tabButtons.length || tabButtons[idx].getVisibility() != View.VISIBLE) {
            dockSelectorPill.animate().alpha(0f).setDuration(140).start();
            return;
        }
        final View target = tabButtons[idx];
        target.post(() -> {
            float tx = target.getLeft();
            int tw = target.getWidth();
            int th = target.getHeight();
            if (tw > 0 && th > 0) {
                ViewGroup.LayoutParams lp = dockSelectorPill.getLayoutParams();
                if (lp.width != tw || lp.height != th) {
                    lp.width = tw;
                    lp.height = th;
                    dockSelectorPill.setLayoutParams(lp);
                }
            }
            dockSelectorPill.animate().cancel();
            if (animate && Ui.animationsEnabled && dockSelectorPill.getAlpha() > 0.1f) {
                dockSelectorPill.animate()
                        .translationX(tx)
                        .alpha(1f)
                        .setDuration(220L)
                        .setInterpolator(new android.view.animation.DecelerateInterpolator(2.2f))
                        .start();
            } else {
                dockSelectorPill.setTranslationX(tx);
                dockSelectorPill.setAlpha(1f);
            }
        });
    }

    /** Altera a cor de fundo Frutiger Aero, persiste a escolha e adapta o contraste de todas as fontes/icones. */
    public void setBgTheme(String themeId) {
        Prefs.putString(this, Prefs.BG_THEME, themeId);
        Ui.setAmbientTheme(ambientBg, themeId);
        applyStatusBarBg();
        Ui.applyThemeContrast(root);
    }

    /** Abre ou fecha a aba Configs (chamado pelo botao START ou engrenagem no canto inferior direito). */
    public void toggleConfigs() {
        if (current == TAB_QUICK) {
            int back = (lastNonConfigTab >= 0 && lastNonConfigTab != TAB_QUICK) ? lastNonConfigTab : TAB_APPS;
            selectTab(back);
        } else {
            if (current >= 0) lastNonConfigTab = current;
            selectTab(TAB_QUICK);
        }
    }

    /** Aplica um tint radial suave no fundo com a cor do orbe selecionado (0 = cor padrao). */
    public void setAmbientTint(int color) {
        Ui.setAmbientTint(ambientBg, color);
    }

    /** Reaplica imediatamente o estado de animacoes da interface. */
    public void onAnimationsChanged() {
        syncBackgroundWaves();
        if (appsTab != null) appsTab.syncAnimations();
        if (raTab != null) raTab.syncAnimations();
    }

    /** Mostra ou oculta opcoes dependentes do Shizuku conforme o Modo Avancado. */
    public void onAdvancedModeChanged() {
        boolean adv = Prefs.isAdvancedMode(this);
        if (shizukuIcon != null) shizukuIcon.setVisibility(adv ? View.VISIBLE : View.GONE);
        if (tabButtons != null && TAB_TASKS < tabButtons.length) {
            tabButtons[TAB_TASKS].setVisibility(adv ? View.VISIBLE : View.GONE);
        }
        if (!adv && current == TAB_TASKS) selectTab(TAB_APPS);
        if (quickTab != null) quickTab.refresh();
    }

    public void stepTab(int delta) {
        if (tabs == null || tabs.length == 0) return;
        boolean adv = Prefs.isAdvancedMode(this);
        int dockCount = DOCK_ICONS.length;
        int cur = (current >= 0 && current < dockCount) ? current : 0;
        int next = cur;
        for (int i = 0; i < dockCount; i++) {
            next = (next + delta + dockCount) % dockCount;
            if (adv || next != TAB_TASKS) break;
        }
        selectTab(next);
    }

    public void openScraperSection() {
        selectTab(TAB_QUICK);
        if (quickTab != null) quickTab.scrollToScraper();
    }

    public void openSystemSection() {
        selectTab(TAB_QUICK);
        if (quickTab != null) quickTab.scrollToSystem();
    }

    public void selectTab(int idx) {
        if (tabs == null) return;
        if (idx < 0) idx = tabs.length - 1;
        if (idx >= tabs.length) idx = 0;
        if (!Prefs.isAdvancedMode(this) && idx == TAB_TASKS) idx = TAB_APPS;
        if (idx == current) {
            tabs[idx].onShow();
            return;
        }
        if (current >= 0) {
            UiSound.tab();
            if (current == TAB_APPS && idx != TAB_APPS) setAmbientTint(0);
            tabs[current].onHide();
            tabs[current].view().setVisibility(View.GONE);
            if (current < tabButtons.length) tabButtons[current].setSelected(false);
        }
        current = idx;
        if (idx != TAB_QUICK) lastNonConfigTab = idx;
        updateHeaderTitle();
        if (idx < tabButtons.length) tabButtons[idx].setSelected(true);
        animateDockSelector(idx, current >= 0);
        tabs[idx].view().setVisibility(View.VISIBLE);
        tabs[idx].onShow();
        syncBackgroundWaves();
    }

    private void onShizukuChanged() {
        DisplayBrightness.reset();
        runOnUiThread(() -> {
            if (!created) return;
            updateStatus();
            if (current >= 0) tabs[current].onShow();
        });
    }

    public void updateStatus() {
        if (!created) return;
        clock.setText(new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date()));
        boolean on = false;
        boolean connected = false;
        try {
            WifiManager wm = getApplicationContext().getSystemService(WifiManager.class);
            on = wm != null && wm.isWifiEnabled();
            ConnectivityManager cm = getSystemService(ConnectivityManager.class);
            if (cm != null) {
                Network n = cm.getActiveNetwork();
                NetworkCapabilities nc = n == null ? null : cm.getNetworkCapabilities(n);
                connected = nc != null && nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
            }
        } catch (Throwable ignored) {
        }
        if (wifiIcon != null) wifiIcon.setConnected(connected);
        if (shizukuIcon != null) shizukuIcon.setGranted(Sh.ready());
    }

    private void updateBattery(Intent i) {
        if (!created) return;
        int level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        int plugged = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
        int status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        int pct = scale > 0 ? Math.max(0, Math.min(100, level * 100 / scale)) : Math.max(0, level);
        boolean charging = plugged != 0 || status == BatteryManager.BATTERY_STATUS_CHARGING;
        if (batteryIcon != null) batteryIcon.setBattery(pct, charging);
    }

    // ------------------------------------------------------------------ acoes compartilhadas

    public int myDisplayId() {
        Display d = DisplayUtil.currentDisplay(this);
        return d == null ? Display.DEFAULT_DISPLAY : d.getDisplayId();
    }

    public boolean requireShizuku() {
        if (Sh.ready()) return true;
        Ui.toast(this, "Ative e autorize o Shizuku (aba AJUSTES)");
        return false;
    }

    public void startOn(Intent i, int display) {
        try {
            startActivity(i, DisplayUtil.optionsFor(display));
        } catch (Throwable t) {
            Ui.toast(this, "Nao foi possivel abrir: " + t.getMessage());
        }
    }

    /** Abre uma tela do sistema (Configuracoes etc.) em uma tarefa nova nesta tela. */
    public void openNewTask(Intent i) {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_MULTIPLE_TASK);
        startOn(i, myDisplayId());
    }

    public void openSettings(String action) {
        openNewTask(new Intent(action));
    }

    public void openAppInfo(String pkg) {
        openNewTask(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", pkg, null)));
    }

    public void launchApp(ComponentName cn) {
        Intent i = new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(cn)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        launchWithMove(i, cn.getPackageName());
    }

    public void launchPackage(String pkg) {
        Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
        if (i == null) {
            Ui.toast(this, "Este app nao pode ser aberto");
            return;
        }
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        launchWithMove(i, pkg);
    }

    /** Se o app ja estiver aberto na tela de cima, traz ele para baixo antes de abrir. */
    private void launchWithMove(Intent i, String pkg) {
        final int my = myDisplayId();
        if (my != Display.DEFAULT_DISPLAY && Sh.ready() && Prefs.getBool(this, Prefs.AUTOMOVE, true)) {
            Sh.bg(() -> {
                for (Tasks.T t : Tasks.query()) {
                    if (pkg.equals(t.pkg) && t.displayId >= 0 && t.displayId != my) {
                        Sh.execSync("am display move-stack " + t.rootId + " " + my);
                    }
                }
                Sh.main(() -> startOn(i, my));
            });
        } else {
            startOn(i, my);
        }
    }

    public void bringTask(int taskId, String pkg) {
        try {
            ActivityManager am = getSystemService(ActivityManager.class);
            am.moveTaskToFront(taskId, 0, DisplayUtil.optionsFor(myDisplayId()));
        } catch (Throwable t) {
            launchPackage(pkg);
        }
    }

    public void forceStop(String pkg) {
        if (Sh.ready()) {
            Sh.exec("am force-stop " + Sh.q(pkg), r -> Ui.toast(this, "Fechado: " + Apps.label(this, pkg)));
        } else {
            try {
                getSystemService(ActivityManager.class).killBackgroundProcesses(pkg);
            } catch (Throwable ignored) {
            }
            Ui.toast(this, "Sem Shizuku: so os processos em segundo plano foram encerrados");
        }
    }

    public void uninstall(String pkg) {
        String label = Apps.label(this, pkg);
        if (Sh.ready()) {
            Ui.confirm(this, "Desinstalar " + label + "?", () ->
                    Sh.exec("pm uninstall " + Sh.q(pkg), r -> Ui.toast(this, r.all())));
        } else {
            Intent i = new Intent(Intent.ACTION_DELETE, Uri.fromParts("package", pkg, null));
            openNewTask(i);
        }
    }

    /** Apps que nunca devem ser fechados pelo "FECHAR TODOS". */
    public Set<String> keepPackages() {
        Set<String> s = new HashSet<>();
        s.add(getPackageName());
        s.add(Sh.SHIZUKU_PKG);
        s.add("com.android.systemui");
        // Servicos da AYN (controlam volume da tela de baixo, mapeamento e dual-screen)
        s.add("com.odin.gameassistant");
        s.add("com.odin.dualscreen.assistant");
        s.add("com.odin.mapping");
        s.add("com.odin.settings");
        try {
            String ime = Settings.Secure.getString(getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD);
            if (ime != null && ime.contains("/")) s.add(ime.substring(0, ime.indexOf('/')));
            Intent h = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
            ResolveInfo ri = getPackageManager().resolveActivity(h, PackageManager.MATCH_DEFAULT_ONLY);
            if (ri != null && ri.activityInfo != null && !"android".equals(ri.activityInfo.packageName)) {
                s.add(ri.activityInfo.packageName);
            }
        } catch (Throwable ignored) {
        }
        return s;
    }

    /** Escreve em Settings.System direto (se permitido) ou via Shizuku. */
    public boolean putSystemInt(String key, int value) {
        try {
            if (Settings.System.canWrite(this) && Settings.System.putInt(getContentResolver(), key, value)) {
                return true;
            }
        } catch (Throwable ignored) {
        }
        if (Sh.ready()) {
            Sh.exec("settings put system " + Sh.q(key) + " " + value, null);
            return true;
        }
        Ui.toast(this, "Precisa do Shizuku (ou de CONFIGURAR PERMISSOES)");
        return false;
    }

    // ------------------------------------------------------------------ icones do cabecalho

    /** Icone de acesso Shizuku: certinho dentro de circulo quando permitido, X dentro de circulo caso contrario. */
    private static final class ShizukuStatusView extends View {
        private final android.graphics.Paint ringPaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Paint markPaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private boolean granted;

        ShizukuStatusView(Context c) {
            super(c);
            ringPaint.setStyle(android.graphics.Paint.Style.STROKE);
            markPaint.setStyle(android.graphics.Paint.Style.STROKE);
            markPaint.setStrokeCap(android.graphics.Paint.Cap.ROUND);
            markPaint.setStrokeJoin(android.graphics.Paint.Join.ROUND);
        }

        void setGranted(boolean ok) {
            if (granted != ok) {
                granted = ok;
                invalidate();
            }
        }

        @Override
        protected void onDraw(android.graphics.Canvas cv) {
            float size = Math.min(getWidth(), getHeight());
            if (size <= 2f) return;
            float cx = getWidth() * 0.5f;
            float cy = getHeight() * 0.5f;
            float r = size * 0.42f;
            float sw = Math.max(1.6f, size * 0.11f);
            boolean light = Ui.isLightTheme();
            int color = granted ? (light ? 0xFF141B29 : 0xFFF2FAFF) : (light ? 0x55334155 : 0x5596B4D8);
            ringPaint.setStrokeWidth(sw);
            ringPaint.setColor(color);
            cv.drawCircle(cx, cy, r, ringPaint);

            markPaint.setStrokeWidth(sw * 1.05f);
            markPaint.setColor(granted ? (light ? 0xFF0D4A9E : 0xFF7CEEFF) : (light ? 0x66334155 : 0x6696B4D8));
            if (granted) {
                android.graphics.Path p = new android.graphics.Path();
                p.moveTo(cx - r * 0.42f, cy + r * 0.02f);
                p.lineTo(cx - r * 0.10f, cy + r * 0.36f);
                p.lineTo(cx + r * 0.46f, cy - r * 0.32f);
                cv.drawPath(p, markPaint);
            } else {
                float d = r * 0.36f;
                cv.drawLine(cx - d, cy - d, cx + d, cy + d, markPaint);
                cv.drawLine(cx + d, cy - d, cx - d, cy + d, markPaint);
            }
        }
    }

    /** Icone de Wi-Fi: aceso quando conectado, escuro quando desconectado. */
    private static final class WifiStatusView extends View {
        private final android.graphics.Paint arcPaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Paint dotPaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.RectF oval = new android.graphics.RectF();
        private boolean connected;

        WifiStatusView(Context c) {
            super(c);
            arcPaint.setStyle(android.graphics.Paint.Style.STROKE);
            arcPaint.setStrokeCap(android.graphics.Paint.Cap.ROUND);
            dotPaint.setStyle(android.graphics.Paint.Style.FILL);
        }

        void setConnected(boolean on) {
            if (connected != on) {
                connected = on;
                invalidate();
            }
        }

        @Override
        protected void onDraw(android.graphics.Canvas cv) {
            float w = getWidth();
            float h = getHeight();
            if (w <= 2f || h <= 2f) return;
            float cx = w * 0.5f;
            float baseY = h * 0.80f;
            float maxR = Math.min(w * 0.52f, h * 0.68f);
            boolean light = Ui.isLightTheme();
            int color = connected ? (light ? 0xFF141B29 : 0xFFF4FAFF) : (light ? 0x44334155 : 0x448CA8CC);
            arcPaint.setColor(color);
            arcPaint.setStrokeWidth(Math.max(1.6f, h * 0.10f));
            dotPaint.setColor(color);

            float[] radii = {maxR, maxR * 0.66f, maxR * 0.34f};
            for (float r : radii) {
                oval.set(cx - r, baseY - r, cx + r, baseY + r);
                cv.drawArc(oval, -135f, 90f, false, arcPaint);
            }
            cv.drawCircle(cx, baseY, Math.max(1.6f, h * 0.08f), dotPaint);
        }
    }

    /** Icone de bateria com barra de energia interna (verde ao carregar) e porcentagem numerica dentro (sem %). */
    private static final class BatteryStatusView extends View {
        private final android.graphics.Paint borderPaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Paint fillPaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Paint textDark = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Paint textLight = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.RectF bodyRect = new android.graphics.RectF();
        private final android.graphics.RectF innerRect = new android.graphics.RectF();
        private final android.graphics.RectF nubRect = new android.graphics.RectF();
        private final android.graphics.Path innerClip = new android.graphics.Path();
        private int pct = 100;
        private boolean charging;

        BatteryStatusView(Context c) {
            super(c);
            borderPaint.setStyle(android.graphics.Paint.Style.STROKE);
            borderPaint.setColor(0xD8E8F4FF);
            fillPaint.setStyle(android.graphics.Paint.Style.FILL);

            android.graphics.Typeface tf = Ui.fontBold != null ? Ui.fontBold : android.graphics.Typeface.DEFAULT_BOLD;
            textDark.setTypeface(tf);
            textDark.setTextAlign(android.graphics.Paint.Align.CENTER);
            textDark.setColor(0xFF071122);

            textLight.setTypeface(tf);
            textLight.setTextAlign(android.graphics.Paint.Align.CENTER);
            textLight.setColor(0xFFF4FAFF);
        }

        void setBattery(int percent, boolean isCharging) {
            int p = Math.max(0, Math.min(100, percent));
            if (pct != p || charging != isCharging) {
                pct = p;
                charging = isCharging;
                invalidate();
            }
        }

        @Override
        protected void onDraw(android.graphics.Canvas cv) {
            float w = getWidth();
            float h = getHeight();
            if (w <= 6f || h <= 6f) return;

            float sw = Math.max(1.4f, h * 0.09f);
            float nubW = Math.max(2.5f, w * 0.08f);
            float nubH = h * 0.44f;
            float bodyR = Math.max(3f, h * 0.22f);

            boolean light = Ui.isLightTheme();
            int normalBorder = light ? 0xCC1E293B : 0xCCE2F0FF;
            bodyRect.set(sw * 0.5f, sw * 0.5f + h * 0.08f, w - nubW - sw, h - sw * 0.5f - h * 0.08f);
            borderPaint.setStrokeWidth(sw);
            borderPaint.setColor(charging ? (light ? 0xEE15803D : 0xEE5BF5A8) : normalBorder);
            cv.drawRoundRect(bodyRect, bodyR, bodyR, borderPaint);

            // Terminal positivo (ponta da pilha)
            fillPaint.setColor(charging ? (light ? 0xEE15803D : 0xEE5BF5A8) : normalBorder);
            nubRect.set(bodyRect.right + sw * 0.5f, h * 0.5f - nubH * 0.5f, w, h * 0.5f + nubH * 0.5f);
            cv.drawRoundRect(nubRect, nubW * 0.45f, nubW * 0.45f, fillPaint);

            // Area interna da barra de energia
            float pad = sw * 1.15f;
            innerRect.set(bodyRect.left + pad, bodyRect.top + pad, bodyRect.right - pad, bodyRect.bottom - pad);
            float fillRight = innerRect.left + innerRect.width() * (pct / 100f);
            innerClip.reset();
            innerClip.addRoundRect(innerRect, Math.max(1.5f, bodyR - pad), Math.max(1.5f, bodyR - pad),
                    android.graphics.Path.Direction.CW);

            int barColor = charging ? 0xFF22C55E : (pct <= 15 ? 0xFFEF4444 : (light ? 0xFF344962 : 0xFF8BE2FF));
            textDark.setColor(light && !charging && pct > 15 ? 0xFFFFFFFF : 0xFF071122);
            textLight.setColor(light ? 0xFF233245 : 0xFFF4FAFF);
            fillPaint.setColor(barColor);
            if (fillRight > innerRect.left) {
                cv.save();
                cv.clipPath(innerClip);
                cv.drawRect(innerRect.left, innerRect.top, fillRight, innerRect.bottom, fillPaint);
                cv.restore();
            }

            // Numero sem simbolo de porcentagem centralizado dentro da bateria
            String num = String.valueOf(pct);
            float ts = bodyRect.height() * 0.72f;
            textDark.setTextSize(ts);
            textLight.setTextSize(ts);
            android.graphics.Paint.FontMetrics fm = textDark.getFontMetrics();
            float tx = bodyRect.centerX();
            float ty = bodyRect.centerY() - (fm.ascent + fm.descent) * 0.5f;

            if (fillRight > innerRect.left) {
                cv.save();
                cv.clipRect(innerRect.left, bodyRect.top, fillRight, bodyRect.bottom);
                cv.drawText(num, tx, ty, textDark);
                cv.restore();
            }
            if (fillRight < innerRect.right) {
                cv.save();
                cv.clipRect(fillRight, bodyRect.top, bodyRect.right, bodyRect.bottom);
                cv.drawText(num, tx, ty, textLight);
                cv.restore();
            }
        }
    }
}
