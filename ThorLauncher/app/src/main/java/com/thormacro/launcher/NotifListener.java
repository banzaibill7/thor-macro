package com.thormacro.launcher;

import android.os.Handler;
import android.os.Looper;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

/** Recebe as notificacoes do sistema para mostrar na aba AVISOS. */
public class NotifListener extends NotificationListenerService {
    public interface Listener {
        void onChanged();
    }

    private static volatile NotifListener instance;
    public static volatile Listener listener;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Runnable FIRE = () -> {
        Listener l = listener;
        if (l != null) l.onChanged();
    };

    private static void fire() {
        MAIN.removeCallbacks(FIRE);
        MAIN.postDelayed(FIRE, 300);
    }

    @Override
    public void onListenerConnected() {
        instance = this;
        fire();
    }

    @Override
    public void onListenerDisconnected() {
        instance = null;
        fire();
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        fire();
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        fire();
    }

    /** null = servico nao conectado. */
    public static StatusBarNotification[] list() {
        NotifListener i = instance;
        if (i == null) return null;
        try {
            StatusBarNotification[] a = i.getActiveNotifications();
            return a == null ? new StatusBarNotification[0] : a;
        } catch (Throwable t) {
            return null;
        }
    }

    public static void cancel(String key) {
        NotifListener i = instance;
        if (i == null) return;
        try {
            i.cancelNotification(key);
        } catch (Throwable ignored) {
        }
    }

    public static void cancelAll() {
        NotifListener i = instance;
        if (i == null) return;
        try {
            i.cancelAllNotifications();
        } catch (Throwable ignored) {
        }
    }
}
