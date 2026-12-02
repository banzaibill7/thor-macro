package com.thormacro.launcher;

import android.content.Context;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Cache local de guias do GameFAQs em files/guides/ + memoria de porcentagem lida por jogo.
 */
final class GuideStore {
    private GuideStore() {}

    static final class CachedGuide {
        final String gameKey;
        final String title;
        final String url;
        final String text;

        CachedGuide(String gameKey, String title, String url, String text) {
            this.gameKey = gameKey;
            this.title = title;
            this.url = url;
            this.text = text;
        }
    }

    static String keyFor(String gameTitle) {
        String norm = (gameTitle == null ? "" : gameTitle)
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "_")
                .replaceAll("^_+|_+$", "");
        if (norm.isEmpty()) norm = "default";
        if (norm.length() > 48) norm = norm.substring(0, 48) + "_" + Integer.toHexString(norm.hashCode());
        return norm;
    }

    private static File dir(Context c) {
        File d = new File(c.getFilesDir(), "guides");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    private static File fileFor(Context c, String gameKey) {
        return new File(dir(c), gameKey + ".json");
    }

    static CachedGuide load(Context c, String gameTitle) {
        String key = keyFor(gameTitle);
        File f = fileFor(c, key);
        if (!f.isFile()) return null;
        try (FileInputStream in = new FileInputStream(f);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            JSONObject o = new JSONObject(new String(out.toByteArray(), StandardCharsets.UTF_8));
            String text = o.optString("text", "");
            if (text.trim().isEmpty()) return null;
            return new CachedGuide(key, o.optString("title", gameTitle), o.optString("url", ""), text);
        } catch (Throwable ignored) {
            return null;
        }
    }

    static void save(Context c, String gameTitle, String guideTitle, String url, String text) {
        if (text == null || text.trim().isEmpty()) return;
        String key = keyFor(gameTitle);
        try {
            JSONObject o = new JSONObject();
            o.put("title", guideTitle != null ? guideTitle : "");
            o.put("url", url != null ? url : "");
            o.put("text", text);
            File f = fileFor(c, key);
            try (FileOutputStream fos = new FileOutputStream(f)) {
                fos.write(o.toString().getBytes(StandardCharsets.UTF_8));
            }
        } catch (Throwable ignored) {
        }
    }

    static void clear(Context c, String gameTitle) {
        String key = keyFor(gameTitle);
        try {
            fileFor(c, key).delete();
        } catch (Throwable ignored) {
        }
        saveProgress(c, gameTitle, 0f);
    }

    static float loadProgress(Context c, String gameTitle) {
        int permille = Prefs.getInt(c, "guide_pct_" + keyFor(gameTitle), 0);
        return Math.max(0f, Math.min(1f, permille / 1000f));
    }

    static void saveProgress(Context c, String gameTitle, float fraction) {
        int permille = Math.max(0, Math.min(1000, Math.round(fraction * 1000f)));
        Prefs.putInt(c, "guide_pct_" + keyFor(gameTitle), permille);
    }
}
