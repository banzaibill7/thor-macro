package com.thormacro.launcher;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.hardware.display.DisplayManager;
import android.os.IBinder;
import android.provider.Settings;
import android.view.Display;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Barra flutuante na tela de baixo: Voltar, Home, Abertos e Captura. */
public class OverlayService extends Service {
    private static final String CHANNEL = "overlay";
    public static volatile boolean running;

    private WindowManager wm;
    private Context wc;
    private LinearLayout bar;
    private LinearLayout buttons;
    private WindowManager.LayoutParams lp;
    private int displayId;

    public static void start(Context c) {
        if (!Settings.canDrawOverlays(c)) {
            Ui.toast(c, "Falta permissao de sobrepor apps (SISTEMA > CONFIGURAR PERMISSOES)");
            return;
        }
        c.startForegroundService(new Intent(c, OverlayService.class));
    }

    public static void stop(Context c) {
        c.stopService(new Intent(c, OverlayService.class));
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        running = true;
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Barra flutuante",
                NotificationManager.IMPORTANCE_MIN));
        Intent open = new Intent(this, LauncherActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pi = PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle("Thor Macro")
                .setContentText("Barra flutuante ativa")
                .setContentIntent(pi)
                .setOngoing(true)
                .build();
        startForeground(1, n);
        show();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        running = false;
        if (wm != null && bar != null) {
            try {
                wm.removeView(bar);
            } catch (Throwable ignored) {
            }
        }
        super.onDestroy();
    }

    private void show() {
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
        wc = createDisplayContext(d).createWindowContext(
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null);
        Ui.init(wc);
        wm = wc.getSystemService(WindowManager.class);
        bar = build(wc);
        lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = Prefs.getInt(this, "ov_x", 0);
        lp.y = Prefs.getInt(this, "ov_y", Ui.dp(wc, 160));
        try {
            wm.addView(bar, lp);
        } catch (Throwable t) {
            Ui.toast(this, "Erro ao criar a barra: " + t.getMessage());
            stopSelf();
        }
    }

    private LinearLayout build(Context c) {
        LinearLayout root = Ui.hbox(c);
        root.setBackground(Ui.box(c, Ui.C2, Ui.C0, 2));
        int p = Ui.dp(c, 3);
        root.setPadding(p, p, p, p);

        TextView handle = key(c, "::", null);
        handle.setTypeface(Ui.font);
        handle.setTextSize(9);
        handle.setOnTouchListener(new DragListener());
        root.addView(handle);

        buttons = Ui.hbox(c);
        buttons.addView(key(c, "\u25C0", v -> back()));
        buttons.addView(key(c, "\u2302", v -> openLauncher(LauncherActivity.TAB_APPS)));
        buttons.addView(key(c, "\u2630", v -> openLauncher(LauncherActivity.TAB_TASKS)));
        buttons.addView(key(c, "\u25A3", v -> shot()));
        buttons.setVisibility(Prefs.getBool(this, "ov_collapsed", false) ? View.GONE : View.VISIBLE);
        root.addView(buttons);
        return root;
    }

    private TextView key(Context c, String s, View.OnClickListener l) {
        TextView t = Ui.button(c, s, l);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextSize(16);
        t.setPadding(0, 0, 0, 0);
        t.setFocusable(false);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(Ui.dp(c, 42), Ui.dp(c, 42));
        p.setMargins(Ui.dp(c, 2), 0, Ui.dp(c, 2), 0);
        t.setLayoutParams(p);
        return t;
    }

    private void back() {
        if (!Sh.ready()) {
            Ui.toast(wc, "O botao Voltar precisa do Shizuku ativo");
            return;
        }
        Sh.exec("input -d " + displayId + " keyevent 4", null);
    }

    private void openLauncher(int tab) {
        Intent i = new Intent(this, LauncherActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(LauncherActivity.EXTRA_TAB, tab);
        try {
            startActivity(i, DisplayUtil.optionsFor(displayId));
        } catch (Throwable t) {
            Ui.toast(wc, "Nao foi possivel abrir o launcher");
        }
    }

    private void shot() {
        if (!Sh.ready()) {
            Ui.toast(wc, "A captura precisa do Shizuku ativo");
            return;
        }
        bar.setVisibility(View.INVISIBLE);
        bar.postDelayed(() -> Screenshot.take(this, displayId, (path, err) -> {
            bar.setVisibility(View.VISIBLE);
            Ui.toast(wc, path != null ? "Captura salva em Pictures/Screenshots" : "Falha na captura: " + err);
        }), 300);
    }

    private class DragListener implements View.OnTouchListener {
        private float sx, sy;
        private int ox, oy;
        private boolean moved;

        @Override
        public boolean onTouch(View v, MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: {
                    sx = e.getRawX();
                    sy = e.getRawY();
                    ox = lp.x;
                    oy = lp.y;
                    moved = false;
                    v.setPressed(true);
                    return true;
                }
                case MotionEvent.ACTION_MOVE: {
                    float dx = e.getRawX() - sx;
                    float dy = e.getRawY() - sy;
                    if (Math.abs(dx) + Math.abs(dy) > Ui.dp(v.getContext(), 6)) moved = true;
                    if (moved) {
                        lp.x = ox + (int) dx;
                        lp.y = oy + (int) dy;
                        try {
                            wm.updateViewLayout(bar, lp);
                        } catch (Throwable ignored) {
                        }
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP: {
                    v.setPressed(false);
                    if (moved) {
                        Prefs.putInt(OverlayService.this, "ov_x", lp.x);
                        Prefs.putInt(OverlayService.this, "ov_y", lp.y);
                    } else {
                        boolean collapse = buttons.getVisibility() == View.VISIBLE;
                        buttons.setVisibility(collapse ? View.GONE : View.VISIBLE);
                        Prefs.putBool(OverlayService.this, "ov_collapsed", collapse);
                    }
                    return true;
                }
                case MotionEvent.ACTION_CANCEL: {
                    v.setPressed(false);
                    return true;
                }
                default:
                    return false;
            }
        }
    }
}
