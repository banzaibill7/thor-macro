package com.thormacro.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.zip.CRC32;

/**
 * Scraper de capas e metadados:
 * 1) ScreenScraper API v2 (se conta configurada — traz sinopse, ano, genero, dev + capa 2D).
 * 2) Libretro Thumbnails (automatico, gratis e sem conta — fallback para capa 2D).
 */
public final class Scraper {
    public static final String PREF_SS_USER = "ss_user";
    public static final String PREF_SS_PASS = "ss_pass";
    public static final String PREF_SS_DEVID = "ss_devid";
    public static final String PREF_SS_DEVPASS = "ss_devpass";

    private Scraper() {}

    public static final class Outcome {
        public final boolean ok;
        public final String source;
        public final String note;

        Outcome(boolean ok, String source, String note) {
            this.ok = ok;
            this.source = source;
            this.note = note;
        }
    }

    /** Faz o scraping de um unico jogo (bloqueante: chame em thread de background). */
    public static Outcome scrapeOne(Context c, Platforms.Spec spec, RomStore.Game game) {
        String ssUser = Prefs.getString(c, PREF_SS_USER, "").trim();
        String ssPass = Prefs.getString(c, PREF_SS_PASS, "").trim();
        String devId = Prefs.getString(c, PREF_SS_DEVID, "").trim();
        String devPass = Prefs.getString(c, PREF_SS_DEVPASS, "").trim();

        String ssError = "";
        if (!ssUser.isEmpty() && !ssPass.isEmpty() && !devId.isEmpty() && !devPass.isEmpty()) {
            try {
                if (scrapeScreenScraper(c, spec, game, ssUser, ssPass, devId, devPass)) {
                    return new Outcome(true, "ScreenScraper", "");
                }
            } catch (Throwable t) {
                ssError = t.getMessage() == null ? "erro" : t.getMessage();
            }
        }

        // Fallback automatico (ou modo padrao sem conta): Libretro Thumbnails
        try {
            if (scrapeLibretro(c, spec, game)) {
                return new Outcome(true, "Libretro", ssError);
            }
        } catch (Throwable ignored) {
        }
        return new Outcome(false, "", ssError);
    }

    private static boolean scrapeScreenScraper(Context c, Platforms.Spec spec, RomStore.Game game,
                                               String user, String pass, String devId, String devPass) throws Exception {
        File f = new File(game.path);
        StringBuilder url = new StringBuilder("https://api.screenscraper.fr/api2/jeuInfos.php?");
        url.append("devid=").append(enc(devId));
        url.append("&devpassword=").append(enc(devPass));
        url.append("&softname=ThorMacro");
        url.append("&output=json");
        url.append("&ssid=").append(enc(user));
        url.append("&sspassword=").append(enc(pass));
        url.append("&systemeid=").append(spec.ssId);
        url.append("&romtype=rom");
        url.append("&romnom=").append(enc(game.fileName));
        if (f.exists()) {
            url.append("&romtaille=").append(f.length());
            // Calcula CRC32 para ROMs <= 32 MB (match exato no ScreenScraper!)
            if (f.length() > 0 && f.length() <= 32L * 1024L * 1024L) {
                String crc = crc32(f);
                if (crc != null) url.append("&crc=").append(crc);
            }
        }

        byte[] data = httpGet(url.toString(), 15000);
        if (data == null || data.length == 0) return false;

        JSONObject root = new JSONObject(new String(data, StandardCharsets.UTF_8));
        JSONObject resp = root.optJSONObject("response");
        if (resp == null) return false;
        JSONObject jeu = resp.optJSONObject("jeu");
        if (jeu == null) return false;

        // Nome
        String nom = pickRegionText(jeu.optJSONArray("noms"), new String[]{"us", "br", "eu", "wor", "ss"});
        if (nom != null && !nom.isEmpty()) game.title = nom;

        // Sinopse (prefere PT, depois EN)
        String syn = pickLangText(jeu.optJSONArray("synopsis"), new String[]{"pt", "en", "es"});
        if (syn != null && !syn.isEmpty()) game.desc = syn;

        // Ano
        String date = pickRegionText(jeu.optJSONArray("dates"), new String[]{"us", "wor", "eu", "jp"});
        if (date != null && date.length() >= 4) game.year = date.substring(0, 4);

        // Desenvolvedora
        JSONObject dev = jeu.optJSONObject("developpeur");
        if (dev != null) game.dev = dev.optString("text", "");

        // Genero
        JSONArray genres = jeu.optJSONArray("genres");
        if (genres != null && genres.length() > 0) {
            JSONObject g0 = genres.optJSONObject(0);
            if (g0 != null) {
                String gt = pickLangText(g0.optJSONArray("noms"), new String[]{"pt", "en"});
                if (gt != null) game.genre = gt;
            }
        }

        // Capa 2D (ou screenshot como reserva)
        String imgUrl = pickMediaUrl(jeu.optJSONArray("medias"), "box-2D");
        if (imgUrl == null) imgUrl = pickMediaUrl(jeu.optJSONArray("medias"), "ss");
        if (imgUrl != null) {
            byte[] img = httpGet(imgUrl, 15000);
            if (img != null && img.length > 0) {
                File out = saveCover(c, spec.id, game, img);
                if (out != null) game.coverPath = out.getAbsolutePath();
            }
        }
        return true;
    }

    private static boolean scrapeLibretro(Context c, Platforms.Spec spec, RomStore.Game game) throws Exception {
        if (spec.libretroName == null || spec.libretroName.isEmpty()) return false;
        String baseName = game.fileName;
        int dot = baseName.lastIndexOf('.');
        if (dot > 0) baseName = baseName.substring(0, dot);

        // Sanitiza caracteres proibidos pelo Libretro Thumbnails (&*/:`<>?\|")
        String[] candidates = {
                sanitizeLibretro(baseName),
                sanitizeLibretro(game.cleanName() + " (USA)"),
                sanitizeLibretro(game.cleanName() + " (World)"),
                sanitizeLibretro(game.cleanName() + " (Europe)"),
                sanitizeLibretro(game.cleanName())
        };
        String sysEnc = encPath(spec.libretroName);
        for (String cand : candidates) {
            if (cand.isEmpty()) continue;
            String url = "https://thumbnails.libretro.com/" + sysEnc + "/Named_Boxarts/" + encPath(cand + ".png");
            byte[] img = httpGet(url, 10000);
            if (img != null && img.length > 500) {
                File out = saveCover(c, spec.id, game, img);
                if (out != null) {
                    game.coverPath = out.getAbsolutePath();
                    return true;
                }
            }
        }
        return false;
    }

    private static File saveCover(Context c, String platId, RomStore.Game game, byte[] raw) {
        try {
            Bitmap bmp = BitmapFactory.decodeByteArray(raw, 0, raw.length);
            if (bmp == null) return null;
            int max = 340;
            int w = bmp.getWidth();
            int h = bmp.getHeight();
            if (w > max || h > max) {
                float scale = max / (float) Math.max(w, h);
                Bitmap scaled = Bitmap.createScaledBitmap(bmp, Math.max(1, Math.round(w * scale)),
                        Math.max(1, Math.round(h * scale)), true);
                bmp.recycle();
                bmp = scaled;
            }
            File out = new File(RomStore.coversDir(c, platId), Integer.toHexString(game.path.hashCode()) + ".png");
            try (FileOutputStream fos = new FileOutputStream(out)) {
                bmp.compress(Bitmap.CompressFormat.PNG, 90, fos);
            }
            bmp.recycle();
            return out;
        } catch (Throwable t) {
            return null;
        }
    }

    private static String pickRegionText(JSONArray arr, String[] prefs) {
        if (arr == null || arr.length() == 0) return null;
        for (String reg : prefs) {
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o != null && reg.equalsIgnoreCase(o.optString("region"))) {
                    String t = o.optString("text", "").trim();
                    if (!t.isEmpty()) return t;
                }
            }
        }
        JSONObject first = arr.optJSONObject(0);
        return first != null ? first.optString("text", "").trim() : null;
    }

    private static String pickLangText(JSONArray arr, String[] langs) {
        if (arr == null || arr.length() == 0) return null;
        for (String lang : langs) {
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o != null && lang.equalsIgnoreCase(o.optString("langue"))) {
                    String t = o.optString("text", "").trim();
                    if (!t.isEmpty()) return t;
                }
            }
        }
        JSONObject first = arr.optJSONObject(0);
        return first != null ? first.optString("text", "").trim() : null;
    }

    private static String pickMediaUrl(JSONArray medias, String type) {
        if (medias == null) return null;
        String[] regs = {"us", "wor", "eu", "br", "jp", "ss"};
        for (String r : regs) {
            for (int i = 0; i < medias.length(); i++) {
                JSONObject m = medias.optJSONObject(i);
                if (m != null && type.equals(m.optString("type")) && r.equalsIgnoreCase(m.optString("region"))) {
                    String u = m.optString("url", "");
                    if (!u.isEmpty()) return u;
                }
            }
        }
        for (int i = 0; i < medias.length(); i++) {
            JSONObject m = medias.optJSONObject(i);
            if (m != null && type.equals(m.optString("type"))) {
                String u = m.optString("url", "");
                if (!u.isEmpty()) return u;
            }
        }
        return null;
    }

    private static String sanitizeLibretro(String s) {
        return s.replaceAll("[&*/:`<>?\\\\|\"]", "_").trim();
    }

    private static String enc(String s) throws Exception {
        return URLEncoder.encode(s, "UTF-8");
    }

    private static String encPath(String s) throws Exception {
        return URLEncoder.encode(s, "UTF-8").replace("+", "%20");
    }

    private static byte[] httpGet(String urlStr, int timeoutMs) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setConnectTimeout(timeoutMs);
        conn.setReadTimeout(timeoutMs);
        conn.setRequestProperty("User-Agent", "ThorMacroLauncher/1.0");
        try {
            int code = conn.getResponseCode();
            if (code != 200) return null;
            try (InputStream in = conn.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                return out.toByteArray();
            }
        } finally {
            conn.disconnect();
        }
    }

    private static String crc32(File f) {
        try (FileInputStream in = new FileInputStream(f)) {
            CRC32 crc = new CRC32();
            byte[] buf = new byte[32768];
            int n;
            while ((n = in.read(buf)) > 0) crc.update(buf, 0, n);
            return String.format(Locale.US, "%08X", crc.getValue());
        } catch (Throwable t) {
            return null;
        }
    }
}
