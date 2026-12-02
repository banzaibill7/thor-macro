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
    public static final int TAB_APPS = 0, TAB_TASKS = 1, TAB_QUICK = 2;

    public interface Tab {
        View view();

        void onShow();

        void onHide();
    }

    private static final int[] DOCK_ICONS = {Ui.ICON_HOME, Ui.ICON_TASKS, Ui.ICON_GEAR};
    private static final String[] TAB_TITLES = {"Home", "Tasks", "Configs"};

    private Tab[] tabs;
    private AppsTab appsTab;
    private QuickTab quickTab;
    private NotifTab notifTab;
    private FrameLayout dockWrap;
    private android.graphics.drawable.Drawable ambientBg;
    private ImageView[] tabButtons;
    private FrameLayout content;
    private int current = -1;
    private boolean notifOpen;
    private TextView screenTitle, clock;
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

        // Fundo animado em View dedicada separada do conteudo para evitar invalidar a arvore inteira a cada frame
        FrameLayout outerRoot = new FrameLayout(this);
        View bgView = new View(this);
        ambientBg = Ui.ambientBg();
        bgView.setBackground(ambientBg);
        outerRoot.addView(bgView, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));

        LinearLayout root = Ui.vbox(this);
        root.setBackground(null);
        int pad = Ui.dp(this, 8);
        root.setPadding(pad, Ui.dp(this, 6), pad, Ui.dp(this, 6));
        outerRoot.addView(root, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));

        // Barra de status minimalista translucida (toque no titulo abre/fecha notificacoes)
        LinearLayout bar = Ui.hbox(this);
        bar.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        bar.setBackground(null);
        bar.setPadding(Ui.dp(this, 6), Ui.dp(this, 3), Ui.dp(this, 6), Ui.dp(this, 4));
        screenTitle = Ui.text(this, "Home", 10.5f, Ui.C0);
        screenTitle.setTypeface(Ui.fontBold);
        screenTitle.setOnClickListener(v -> toggleNotif());
        screenTitle.setFocusable(false);
        screenTitle.setFocusableInTouchMode(false);
        bar.addView(screenTitle, Ui.lpw(1));

        shizukuIcon = new ShizukuStatusView(this);
        bar.addView(shizukuIcon, Ui.margins(new LinearLayout.LayoutParams(Ui.dp(this, 18), Ui.dp(this, 18)), this, 8, 0, 0, 0));

        wifiIcon = new WifiStatusView(this);
        bar.addView(wifiIcon, Ui.margins(new LinearLayout.LayoutParams(Ui.dp(this, 20), Ui.dp(this, 18)), this, 8, 0, 0, 0));

        batteryIcon = new BatteryStatusView(this);
        bar.addView(batteryIcon, Ui.margins(new LinearLayout.LayoutParams(Ui.dp(this, 36), Ui.dp(this, 18)), this, 8, 0, 0, 0));

        clock = statusText(bar);
        root.addView(bar, Ui.lp(Ui.MATCH, Ui.WRAP));

        // Area principal em FrameLayout para o conteudo passar suavemente por tras do dock inferior
        FrameLayout bodyFrame = new FrameLayout(this);
        bodyFrame.setClipChildren(false);
        LinearLayout.LayoutParams bflp = new LinearLayout.LayoutParams(Ui.MATCH, 0, 1f);
        bflp.topMargin = Ui.dp(this, 2);
        root.addView(bodyFrame, bflp);

        content = new FrameLayout(this);
        content.setClipChildren(false);
        bodyFrame.addView(content, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));

        notifTab = new NotifTab(this);
        notifTab.view().setVisibility(View.GONE);
        bodyFrame.addView(notifTab.view(), new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));

        // Mini Dock inferior flutuando limpo sobre o conteudo com botoes L / R nas extremidades
        dockWrap = new FrameLayout(this);
        dockWrap.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        dockWrap.setElevation(Ui.dp(this, 18));
        dockWrap.setPadding(Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 2));
        dockWrap.setBackground(null);

        View btnL = Ui.shoulderButton(this, "L", false, v -> selectTab(current - 1));
        dockWrap.addView(btnL, new FrameLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 22), Gravity.START | Gravity.CENTER_VERTICAL));

        LinearLayout dockIcons = Ui.hbox(this);
        dockIcons.setGravity(Gravity.CENTER);
        tabButtons = new ImageView[DOCK_ICONS.length];
        for (int i = 0; i < DOCK_ICONS.length; i++) {
            final int idx = i;
            ImageView btn = Ui.dockButton(this, DOCK_ICONS[i], v -> selectTab(idx));
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(Ui.dp(this, 44), Ui.dp(this, 30));
            blp.setMargins(Ui.dp(this, 10), 0, Ui.dp(this, 10), 0);
            dockIcons.addView(btn, blp);
            tabButtons[i] = btn;
        }
        dockWrap.addView(dockIcons, new FrameLayout.LayoutParams(Ui.WRAP, Ui.WRAP, Gravity.CENTER));

        View btnR = Ui.shoulderButton(this, "R", true, v -> selectTab(current + 1));
        dockWrap.addView(btnR, new FrameLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 22), Gravity.END | Gravity.CENTER_VERTICAL));

        bodyFrame.addView(dockWrap, new FrameLayout.LayoutParams(Ui.MATCH, Ui.WRAP, Gravity.BOTTOM));

        setContentView(outerRoot);
        root.getViewTreeObserver().addOnGlobalFocusChangeListener((oldF, newF) -> {
            if (oldF != null && newF != null && newF != oldF) UiSound.move();
        });

        appsTab = new AppsTab(this);
        TasksTab tasksTab = new TasksTab(this);
        tasksTab.view().setPadding(0, 0, 0, Ui.dp(this, 44));
        quickTab = new QuickTab(this);
        quickTab.view().setPadding(0, 0, 0, Ui.dp(this, 44));
        tabs = new Tab[]{appsTab, tasksTab, quickTab};
        for (Tab t : tabs) {
            t.view().setVisibility(View.GONE);
            content.addView(t.view(), new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
        }
        selectTab(getIntent() != null ? getIntent().getIntExtra(EXTRA_TAB, TAB_APPS) : TAB_APPS);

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

        if (Prefs.getBool(this, Prefs.OVERLAY, false) && !OverlayService.running) OverlayService.start(this);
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
        Display d = getDisplay();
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
            if (notifOpen) setNotifOpen(false);
            selectTab(intent.getIntExtra(EXTRA_TAB, TAB_APPS));
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!created) return;
        DisplayUtil.remember(this, myDisplayId());
        OverlayService.hideIfAuto(this);
        updateStatus();
        if (notifOpen) notifTab.onShow();
        else if (current >= 0) tabs[current].onShow();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (!created) return;
        if (notifOpen) notifTab.onHide();
        else if (current >= 0) tabs[current].onHide();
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
        if (notifOpen) {
            UiSound.back();
            setNotifOpen(false);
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
        if (created && e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) {
            int k = e.getKeyCode();
            if (k == KeyEvent.KEYCODE_BUTTON_X) {
                toggleNotif();
                return true;
            }
            if (notifOpen) {
                return super.dispatchKeyEvent(e);
            }
            if (k == KeyEvent.KEYCODE_BUTTON_L1) {
                selectTab(current - 1);
                return true;
            }
            if (k == KeyEvent.KEYCODE_BUTTON_R1) {
                selectTab(current + 1);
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
        if (created && !notifOpen && current == TAB_APPS && appsTab != null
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

    public void toggleNotif() {
        setNotifOpen(!notifOpen);
    }

    private void updateHeaderTitle() {
        if (screenTitle == null) return;
        if (notifOpen) {
            screenTitle.setText("Avisos");
        } else if (current >= 0 && current < TAB_TITLES.length) {
            screenTitle.setText(TAB_TITLES[current]);
        }
    }

    public void setNotifOpen(boolean open) {
        if (!created || notifOpen == open) return;
        notifOpen = open;
        updateHeaderTitle();
        if (open) {
            if (current >= 0) tabs[current].onHide();
            dockWrap.setVisibility(View.GONE);
            content.setVisibility(View.GONE);
            notifTab.view().setVisibility(View.VISIBLE);
            notifTab.onShow();
        } else {
            notifTab.onHide();
            notifTab.view().setVisibility(View.GONE);
            dockWrap.setVisibility(View.VISIBLE);
            content.setVisibility(View.VISIBLE);
            if (current >= 0) tabs[current].onShow();
        }
        syncBackgroundWaves();
    }

    /** Desliga as ondas animadas do fundo durante a visualizacao do mosaico ou quando animacoes estao desativadas. */
    public void syncBackgroundWaves() {
        boolean staticBg = !Ui.animationsEnabled
                || (!notifOpen && current == TAB_APPS && appsTab != null && appsTab.isInsidePlatform());
        Ui.setAmbientWavesEnabled(ambientBg, !staticBg);
    }

    /** Reaplica imediatamente o estado de animacoes da interface. */
    public void onAnimationsChanged() {
        syncBackgroundWaves();
        if (appsTab != null) appsTab.syncAnimations();
    }

    public void openScraperSection() {
        if (notifOpen) setNotifOpen(false);
        selectTab(TAB_QUICK);
        if (quickTab != null) quickTab.scrollToScraper();
    }

    public void openSystemSection() {
        if (notifOpen) setNotifOpen(false);
        selectTab(TAB_QUICK);
        if (quickTab != null) quickTab.scrollToSystem();
    }

    public void selectTab(int idx) {
        if (tabs == null) return;
        if (notifOpen) setNotifOpen(false);
        if (idx < 0) idx = tabs.length - 1;
        if (idx >= tabs.length) idx = 0;
        if (idx == current) {
            tabs[idx].onShow();
            return;
        }
        if (current >= 0) {
            UiSound.tab();
            tabs[current].onHide();
            tabs[current].view().setVisibility(View.GONE);
            tabButtons[current].setSelected(false);
        }
        current = idx;
        updateHeaderTitle();
        tabButtons[idx].setSelected(true);
        tabs[idx].view().setVisibility(View.VISIBLE);
        tabs[idx].onShow();
        syncBackgroundWaves();
    }

    private void onShizukuChanged() {
        DisplayBrightness.reset();
        runOnUiThread(() -> {
            if (!created) return;
            updateStatus();
            if (notifOpen) notifTab.onShow();
            else if (current >= 0) tabs[current].onShow();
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
        Display d = getDisplay();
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
            int color = granted ? 0xFFF2FAFF : 0x5596B4D8;
            ringPaint.setStrokeWidth(sw);
            ringPaint.setColor(color);
            cv.drawCircle(cx, cy, r, ringPaint);

            markPaint.setStrokeWidth(sw * 1.05f);
            markPaint.setColor(granted ? 0xFF7CEEFF : 0x6696B4D8);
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
            int color = connected ? 0xFFF4FAFF : 0x448CA8CC;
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

            bodyRect.set(sw * 0.5f, sw * 0.5f + h * 0.08f, w - nubW - sw, h - sw * 0.5f - h * 0.08f);
            borderPaint.setStrokeWidth(sw);
            borderPaint.setColor(charging ? 0xEE5BF5A8 : 0xCCE2F0FF);
            cv.drawRoundRect(bodyRect, bodyR, bodyR, borderPaint);

            // Terminal positivo (ponta da pilha)
            fillPaint.setColor(charging ? 0xEE5BF5A8 : 0xCCE2F0FF);
            nubRect.set(bodyRect.right + sw * 0.5f, h * 0.5f - nubH * 0.5f, w, h * 0.5f + nubH * 0.5f);
            cv.drawRoundRect(nubRect, nubW * 0.45f, nubW * 0.45f, fillPaint);

            // Area interna da barra de energia
            float pad = sw * 1.15f;
            innerRect.set(bodyRect.left + pad, bodyRect.top + pad, bodyRect.right - pad, bodyRect.bottom - pad);
            float fillRight = innerRect.left + innerRect.width() * (pct / 100f);
            innerClip.reset();
            innerClip.addRoundRect(innerRect, Math.max(1.5f, bodyR - pad), Math.max(1.5f, bodyR - pad),
                    android.graphics.Path.Direction.CW);

            int barColor = charging ? 0xFF22C55E : (pct <= 15 ? 0xFFEF4444 : 0xFF8BE2FF);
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
