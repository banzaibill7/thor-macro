package com.thormacro.launcher;

import android.app.ActivityOptions;
import android.content.Context;
import android.hardware.display.DisplayManager;
import android.os.Bundle;
import android.view.Display;

/** Descobre qual e a tela de baixo (display secundario) do Thor. */
public final class DisplayUtil {
    private DisplayUtil() {}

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
