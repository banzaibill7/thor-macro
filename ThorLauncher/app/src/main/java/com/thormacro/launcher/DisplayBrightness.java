package com.thormacro.launcher;

import android.content.Context;
import android.os.IBinder;
import android.provider.Settings;

import org.lsposed.hiddenapibypass.HiddenApiBypass;

import java.lang.reflect.Method;

import rikka.shizuku.ShizukuBinderWrapper;
import rikka.shizuku.SystemServiceHelper;

/**
 * Controle direto do brilho da tela de baixo (display secundario) via IDisplayManager (Shizuku).
 * Muito mais rapido que disparar shell e funciona no painel secundario do AYN Thor (displayId 4).
 */
public final class DisplayBrightness {
    private static final String SUB_BRIGHT_KEY = "sub_screen_brightness";

    private static boolean bypassDone;
    private static Object dmProxy;
    private static Method mGet;
    private static Method mSet;
    private static Method mSetTemp;

    private DisplayBrightness() {}

    private static synchronized boolean ensureProxy() {
        if (!Sh.ready()) {
            dmProxy = null;
            return false;
        }
        if (dmProxy != null) return true;
        try {
            if (!bypassDone) {
                bypassDone = true;
                try {
                    HiddenApiBypass.addHiddenApiExemptions("Landroid/hardware/display/");
                } catch (Throwable ignored) {
                }
            }
            IBinder raw = SystemServiceHelper.getSystemService("display");
            if (raw == null) return false;
            IBinder wrapped = new ShizukuBinderWrapper(raw);
            Class<?> stub = Class.forName("android.hardware.display.IDisplayManager$Stub");
            Object proxy = stub.getMethod("asInterface", IBinder.class).invoke(null, wrapped);
            if (proxy == null) return false;
            Class<?> iface = proxy.getClass();
            mGet = iface.getMethod("getBrightness", int.class);
            mSet = iface.getMethod("setBrightness", int.class, float.class);
            try {
                mSetTemp = iface.getMethod("setTemporaryBrightness", int.class, float.class);
            } catch (Throwable t) {
                mSetTemp = mSet;
            }
            dmProxy = proxy;
            return true;
        } catch (Throwable t) {
            dmProxy = null;
            return false;
        }
    }

    public static synchronized void reset() {
        dmProxy = null;
    }

    /** Retorna brilho atual em 0..100 (ou -1 se nao conseguiu ler). */
    public static int getPercent(Context c, int displayId) {
        if (displayId == android.view.Display.DEFAULT_DISPLAY) {
            int raw = Settings.System.getInt(c.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, 128);
            return Math.max(0, Math.min(100, Math.round(raw * 100f / 255f)));
        }
        if (ensureProxy()) {
            try {
                Object v = mGet.invoke(dmProxy, displayId);
                if (v instanceof Float) {
                    float f = (Float) v;
                    if (!Float.isNaN(f) && f >= 0f) {
                        return Math.max(0, Math.min(100, Math.round(f * 100f)));
                    }
                }
            } catch (Throwable t) {
                reset();
            }
        }
        int raw = Settings.System.getInt(c.getContentResolver(), SUB_BRIGHT_KEY, -1);
        if (raw >= 0) return Math.max(0, Math.min(100, Math.round(raw * 100f / 255f)));
        raw = Settings.System.getInt(c.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, 128);
        return Math.max(0, Math.min(100, Math.round(raw * 100f / 255f)));
    }

    /** Define o brilho do display em 0..100. temporary=true enquanto arrasta o slider. */
    public static boolean setPercent(Context c, int displayId, int percent, boolean temporary) {
        int p = Math.max(0, Math.min(100, percent));
        int raw255 = Math.max(1, Math.round(p * 255f / 100f));
        if (displayId == android.view.Display.DEFAULT_DISPLAY) {
            try {
                if (Settings.System.canWrite(c)) {
                    Settings.System.putInt(c.getContentResolver(),
                            Settings.System.SCREEN_BRIGHTNESS_MODE,
                            Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
                    Settings.System.putInt(c.getContentResolver(),
                            Settings.System.SCREEN_BRIGHTNESS, raw255);
                    return true;
                }
            } catch (Throwable ignored) {
            }
            if (!temporary && Sh.ready()) {
                Sh.exec("settings put system screen_brightness_mode 0 && settings put system screen_brightness " + raw255, null);
                return true;
            }
        }
        float f = p <= 0 ? 0.0f : Math.max(0.01f, p / 100f);
        boolean ok = false;
        if (ensureProxy()) {
            try {
                Method m = (temporary && mSetTemp != null) ? mSetTemp : mSet;
                m.invoke(dmProxy, displayId, f);
                ok = true;
            } catch (Throwable t) {
                reset();
            }
        }
        if (!temporary && displayId != android.view.Display.DEFAULT_DISPLAY) {
            try {
                if (Settings.System.canWrite(c)) {
                    Settings.System.putInt(c.getContentResolver(), SUB_BRIGHT_KEY, raw255);
                } else if (!ok && Sh.ready()) {
                    Sh.exec("settings --user current put system " + SUB_BRIGHT_KEY + " " + raw255, null);
                }
            } catch (Throwable ignored) {
            }
        }
        return ok;
    }
}
