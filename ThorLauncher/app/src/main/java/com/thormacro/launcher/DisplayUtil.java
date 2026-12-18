package com.thormacro.launcher;

import android.app.Activity;
import android.app.ActivityOptions;
import android.content.Context;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.os.Bundle;
import android.view.Display;

/** Descobre qual e a tela de baixo (display secundario) do Thor e abstrai displays em qualquer Android. */
public final class DisplayUtil {
    private DisplayUtil() {}

    /** Display atual da Activity (compativel com Android 8..15). */
    @SuppressWarnings("deprecation")
    public static Display currentDisplay(Activity a) {
        if (a == null) return null;
        if (Build.VERSION.SDK_INT >= 30) {
            return a.getDisplay();
        }
        return a.getWindowManager() != null ? a.getWindowManager().getDefaultDisplay() : null;
    }

    /** True se o aparelho possui tela secundaria ativa (ex: AYN Thor). */
    public static boolean isDualScreen(Context c) {
        return bottomDisplayId(c) > 0;
    }

    /** Retorna o id do display da tela de baixo, ou -1 se nao houver. */
    public static int bottomDisplayId(Context c) {
        DisplayManager dm = c.getSystemService(DisplayManager.class);
        if (dm == null) return -1;
        int saved = Prefs.getInt(c, Prefs.BOTTOM_DISPLAY, -1);
        if (saved > 0 && dm.getDisplay(saved) != null) return saved;
        int best = -1;
        for (Display d : dm.getDisplays()) {
            int id = d.getDisplayId();
            if (id == Display.DEFAULT_DISPLAY) continue;
            if ((d.getFlags() & Display.FLAG_PRIVATE) != 0) continue;
            if (best < 0 || id < best) best = id;
        }
        return best;
    }

    public static void remember(Context c, int id) {
        if (id > 0) Prefs.putInt(c, Prefs.BOTTOM_DISPLAY, id);
    }

    public static Bundle optionsFor(int displayId) {
        ActivityOptions o = ActivityOptions.makeBasic();
        if (displayId >= 0) o.setLaunchDisplayId(displayId);
        return o.toBundle();
    }
}
