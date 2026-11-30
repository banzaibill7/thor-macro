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

    private Tab[] tabs;
    private AppsTab appsTab;
    private QuickTab quickTab;
    private NotifTab notifTab;
    private LinearLayout dockWrap;
    private ImageView[] tabButtons;
    private FrameLayout content;
    private int current = -1;
    private boolean notifOpen;
    private TextView clock, battery, wifi, shizuku;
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

        LinearLayout root = Ui.vbox(this);
        root.setBackground(Ui.ambientBg());
        int pad = Ui.dp(this, 8);
        root.setPadding(pad, Ui.dp(this, 6), pad, Ui.dp(this, 6));

        // Barra de status minimalista translucida (bloqueada para D-pad: toque em THOR MACRO abre/fecha notificacoes)
        LinearLayout bar = Ui.hbox(this);
        bar.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        bar.setBackground(null);
        bar.setPadding(Ui.dp(this, 6), Ui.dp(this, 3), Ui.dp(this, 6), Ui.dp(this, 4));
        TextView brand = Ui.text(this, "THOR MACRO", 9.5f, Ui.C0);
        brand.setTypeface(Ui.fontBold);
        brand.setLetterSpacing(0.08f);
        brand.setOnClickListener(v -> toggleNotif());
        brand.setFocusable(false);
        brand.setFocusableInTouchMode(false);
        bar.addView(brand, Ui.lpw(1));
        shizuku = statusText(bar);
        wifi = statusText(bar);
        battery = statusText(bar);
        clock = statusText(bar);
        root.addView(bar, Ui.lp(Ui.MATCH, Ui.WRAP));

        content = new FrameLayout(this);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(Ui.MATCH, 0, 1f);
        clp.topMargin = Ui.dp(this, 2);
        root.addView(content, clp);

        notifTab = new NotifTab(this);
        notifTab.view().setVisibility(View.GONE);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(Ui.MATCH, 0, 1f);
        nlp.topMargin = Ui.dp(this, 2);
        root.addView(notifTab.view(), nlp);

        // Mini Dock inferior compacto e moderno (sem caixa em volta, apenas os 3 icones Y2K/Aero com Outer Glow no ativo)
        dockWrap = Ui.hbox(this);
        dockWrap.setGravity(Gravity.CENTER);
        dockWrap.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        tabButtons = new ImageView[DOCK_ICONS.length];
        for (int i = 0; i < DOCK_ICONS.length; i++) {
            final int idx = i;
            ImageView btn = Ui.dockButton(this, DOCK_ICONS[i], v -> selectTab(idx));
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(Ui.dp(this, 44), Ui.dp(this, 30));
            blp.setMargins(Ui.dp(this, 10), 0, Ui.dp(this, 10), 0);
            dockWrap.addView(btn, blp);
            tabButtons[i] = btn;
        }
        root.addView(dockWrap, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), this, 0, 4, 0, 0));

        setContentView(root);

        appsTab = new AppsTab(this);
        quickTab = new QuickTab(this);
        tabs = new Tab[]{appsTab, new TasksTab(this), quickTab};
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
            setNotifOpen(false);
            return;
        }
        if (current != TAB_APPS) {
            selectTab(TAB_APPS);
            if (appsTab != null) appsTab.showDefault();
        } else if (appsTab != null) {
            appsTab.onBack();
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

    public void setNotifOpen(boolean open) {
        if (!created || notifOpen == open) return;
        notifOpen = open;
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
            tabs[current].onHide();
            tabs[current].view().setVisibility(View.GONE);
            tabButtons[current].setSelected(false);
        }
        current = idx;
        tabButtons[idx].setSelected(true);
        tabs[idx].view().setVisibility(View.VISIBLE);
        tabs[idx].onShow();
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
        wifi.setText(connected ? "WIFI:OK" : on ? "WIFI:ON" : "WIFI:--");
        shizuku.setText(Sh.ready() ? "SZK:OK" : Sh.binderAlive() ? "SZK:??" : "SZK:--");
    }

    private void updateBattery(Intent i) {
        if (!created) return;
        int level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        int plugged = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
        int pct = scale > 0 ? level * 100 / scale : level;
        battery.setText((plugged != 0 ? "+" : "") + pct + "%");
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
}
