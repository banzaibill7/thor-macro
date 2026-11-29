package com.thormacro.launcher;

import android.content.Context;
import android.media.MediaScannerConnection;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Captura de tela de um display especifico (tela de baixo) via screencap. */
public final class Screenshot {
    private Screenshot() {}

    public interface Cb {
        void done(String path, String error);
    }

    public static void take(Context c, int displayId, Cb cb) {
        final Context app = c.getApplicationContext();
        Sh.bg(() -> {
            String phys = physicalId(displayId);
            String name = "ThorMacro_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".png";
            String dir = "/storage/emulated/0/Pictures/Screenshots";
            String path = dir + "/" + name;
            String cmd = "mkdir -p " + dir + " && screencap " + (phys != null ? "-d " + phys + " " : "") + "-p " + path;
            Sh.Result r = Sh.execSync(cmd);
            final boolean ok = r.ok();
            if (ok) {
                try {
                    MediaScannerConnection.scanFile(app, new String[]{path}, new String[]{"image/png"}, null);
                } catch (Throwable ignored) {
                }
            }
            Sh.main(() -> cb.done(ok ? path : null, r.all()));
        });
    }

    /** Converte id logico do display -> id fisico usado pelo screencap. */
    static String physicalId(int displayId) {
        Pattern p = Pattern.compile("displayId " + displayId + "\\b.*?uniqueId \"local:(\\d+)\"");
        for (String line : Sh.execSync("dumpsys display").out.split("\n")) {
            Matcher m = p.matcher(line);
            if (m.find()) return m.group(1);
        }
        if (displayId == 0) return null;
        List<String> ids = new ArrayList<>();
        Pattern q = Pattern.compile("^Display (\\d+)");
        for (String line : Sh.execSync("dumpsys SurfaceFlinger --display-id").out.split("\n")) {
            Matcher m = q.matcher(line.trim());
            if (m.find()) ids.add(m.group(1));
        }
        return ids.size() >= 2 ? ids.get(1) : null;
    }
}
