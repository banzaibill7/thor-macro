package com.thormacro.launcher;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.os.Bundle;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.text.TextUtils;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Aba AVISOS: central de notificacoes propria. */
final class NotifTab implements LauncherActivity.Tab, NotifListener.Listener {
    private final LauncherActivity a;
    private final LinearLayout root;
    private final LinearLayout list;
    private final TextView status;
    private final ComponentName cn;

    NotifTab(LauncherActivity a) {
        this.a = a;
        cn = new ComponentName(a, NotifListener.class);
        root = Ui.vbox(a);
        root.addView(Ui.button(a, "LIMPAR TUDO", v -> {
            NotifListener.cancelAll();
            Sh.later(this::refresh, 400);
        }), Ui.lp(Ui.MATCH, Ui.WRAP));
        status = Ui.text(a, "", 8, Ui.C0);
        root.addView(status, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 2, 10, 2, 4));
        ScrollView sv = new ScrollView(a);
        list = Ui.vbox(a);
        sv.addView(list);
        root.addView(sv, new LinearLayout.LayoutParams(Ui.MATCH, 0, 1f));
    }

    @Override
    public View view() {
        return root;
    }

    @Override
    public void onShow() {
        NotifListener.listener = this;
        refresh();
    }

    @Override
    public void onHide() {
        if (NotifListener.listener == this) NotifListener.listener = null;
    }

    @Override
    public void onChanged() {
        refresh();
    }

    private boolean granted() {
        NotificationManager nm = a.getSystemService(NotificationManager.class);
        return nm != null && nm.isNotificationListenerAccessGranted(cn);
    }

    void refresh() {
        list.removeAllViews();
        if (!granted()) {
            status.setText("O launcher ainda nao tem acesso as notificacoes.");
            list.addView(Ui.button(a, "PERMITIR ACESSO", v -> grant()), Ui.lp(Ui.MATCH, Ui.WRAP));
            return;
        }
        StatusBarNotification[] arr = NotifListener.list();
        if (arr == null) {
            status.setText("Conectando ao servico de notificacoes...");
            try {
                NotificationListenerService.requestRebind(cn);
            } catch (Throwable ignored) {
            }
            return;
        }
        List<StatusBarNotification> l = new ArrayList<>();
        for (StatusBarNotification sbn : arr) {
            Notification n = sbn.getNotification();
            if (n == null || (n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) continue;
            Bundle ex = n.extras;
            CharSequence title = ex == null ? null : ex.getCharSequence(Notification.EXTRA_TITLE);
            CharSequence text = ex == null ? null : ex.getCharSequence(Notification.EXTRA_TEXT);
            if (TextUtils.isEmpty(title) && TextUtils.isEmpty(text)) continue;
            l.add(sbn);
        }
        l.sort((x, y) -> Long.compare(y.getPostTime(), x.getPostTime()));
        status.setText(l.isEmpty() ? "Nenhuma notificacao." : l.size() + " notificacao(oes)");
        for (StatusBarNotification sbn : l) {
            list.addView(row(sbn), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 0, 0, 0, 6));
        }
    }

    private View row(StatusBarNotification sbn) {
        Notification n = sbn.getNotification();
        Bundle ex = n.extras;
        CharSequence title = ex.getCharSequence(Notification.EXTRA_TITLE);
        CharSequence text = ex.getCharSequence(Notification.EXTRA_TEXT);

        LinearLayout r = Ui.hbox(a);
        r.setBackground(Ui.cardBg(a));
        r.setFocusable(true);
        r.setClickable(true);
        int p = Ui.dp(a, 8);
        r.setPadding(p, p, p, p);
        r.setOnClickListener(v -> open(sbn));

        ImageView iv = new ImageView(a);
        iv.setImageBitmap(Apps.iconBitmap(a, sbn.getPackageName()));
        r.addView(iv, new LinearLayout.LayoutParams(Ui.dp(a, 32), Ui.dp(a, 32)));

        LinearLayout info = Ui.vbox(a);
        String time = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date(sbn.getPostTime()));
        info.addView(Ui.text(a, Apps.label(a, sbn.getPackageName()) + "  " + time, 7, Ui.C1));
        if (!TextUtils.isEmpty(title)) {
            TextView t = Ui.text(a, title, 9, Ui.C0);
            t.setMaxLines(2);
            t.setEllipsize(TextUtils.TruncateAt.END);
            info.addView(t, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 0, 5, 0, 0));
        }
        if (!TextUtils.isEmpty(text)) {
            TextView t = Ui.text(a, text, 8, Ui.C0);
            t.setMaxLines(3);
            t.setEllipsize(TextUtils.TruncateAt.END);
            info.addView(t, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 0, 5, 0, 0));
        }
        r.addView(info, Ui.margins(Ui.lpw(1), a, 8, 0, 6, 0));

        if (sbn.isClearable()) {
            TextView x = Ui.button(a, "X", v -> {
                NotifListener.cancel(sbn.getKey());
                Sh.later(this::refresh, 300);
            });
            x.setPadding(Ui.dp(a, 12), Ui.dp(a, 10), Ui.dp(a, 12), Ui.dp(a, 10));
            r.addView(x);
        }
        return r;
    }

    private void open(StatusBarNotification sbn) {
        Notification n = sbn.getNotification();
        PendingIntent pi = n.contentIntent;
        boolean sent = false;
        if (pi != null) {
            try {
                pi.send(a, 0, null, null, null, null, DisplayUtil.optionsFor(a.myDisplayId()));
                sent = true;
            } catch (Throwable ignored) {
            }
        }
        if (!sent) a.launchPackage(sbn.getPackageName());
        if ((n.flags & Notification.FLAG_AUTO_CANCEL) != 0) NotifListener.cancel(sbn.getKey());
    }

    private void grant() {
        if (Sh.ready()) {
            Sh.exec("cmd notification allow_listener " + Sh.q(cn.flattenToString()), r -> {
                if (!r.ok()) Ui.toast(a, r.all());
                Sh.later(this::refresh, 800);
            });
        } else {
            a.openSettings(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS);
        }
    }
}
