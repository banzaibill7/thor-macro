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
 * Scraper integrado ao ScreenScraper.fr (API v2):
 * - Autenticacao e verificacao de login via ssuserInfos.php
 * - Baixa APENAS: Box 2D, Screenshot e Marquee (logo transparente)
 * - Prioridade de regiao: USA > JP > WORLD > EU
 */
public final class Scraper {
    public static final String PREF_SS_USER = "ss_user";
    public static final String PREF_SS_PASS = "ss_pass";
    public static final String PREF_SS_VERIFIED = "ss_verified";

    private static final String UA = "ThorMacroLauncher/1.0";
    private static final String[] REGION_PRIORITY = {"us", "jp", "wor", "eu", "br", "ss"};

    private Scraper() {}

    public static final class LoginResult {
        public final boolean ok;
        public final String detail;

        LoginResult(boolean ok, String detail) {
            this.ok = ok;
            this.detail = detail;
        }
    }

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

    /** Testa usuario e senha no ScreenScraper.fr (chame fora da thread principal). */
    public static LoginResult testLogin(String user, String pass) {
        if (user == null || user.trim().isEmpty() || pass == null || pass.trim().isEmpty()) {
            return new LoginResult(false, "Preencha usuario e senha");
        }
        try {
            String url = "https://api.screenscraper.fr/api2/ssuserInfos.php?softname=ThorMacro&output=json"
                    + "&ssid=" + enc(user.trim())
                    + "&sspassword=" + enc(pass.trim());
            HttpResp r = httpGetRaw(url, 15000);
            if (r.code == 200 && r.body != null && r.body.length > 0) {
                String txt = new String(r.body, StandardCharsets.UTF_8);
                JSONObject root = new JSONObject(txt);
                JSONObject resp = root.optJSONObject("response");
                JSONObject ssuser = resp != null ? resp.optJSONObject("ssuser") : null;
                if (ssuser != null) {
                    String id = ssuser.optString("id", user.trim());
                    return new LoginResult(true, id);
                }
            }
            String err = r.body != null ? new String(r.body, StandardCharsets.UTF_8).trim() : ("HTTP " + r.code);
            if (err.length() > 90) err = err.substring(0, 90);
            return new LoginResult(false, err.isEmpty() ? ("HTTP " + r.code) : err);
        } catch (Throwable t) {
            return new LoginResult(false, t.getMessage() != null ? t.getMessage() : "Erro de conexao");
        }
    }

    /** Faz o scraping de um jogo no ScreenScraper.fr (Box 2D, Screenshot e Marquee). */
    public static Outcome scrapeOne(Context c, Platforms.Spec spec, RomStore.Game game) {
        String ssUser = Prefs.getString(c, PREF_SS_USER, "").trim();
        String ssPass = Prefs.getString(c, PREF_SS_PASS, "").trim();
        if (ssUser.isEmpty() || ssPass.isEmpty()) {
            return new Outcome(false, "", "Configure sua conta do ScreenScraper em Ajustes");
        }
        try {
            JSONObject jeu = fetchJeuInfos(spec, game, ssUser, ssPass);
            if (jeu == null) {
                jeu = searchJeuByName(spec, game, ssUser, ssPass);
            }
            if (jeu == null) {
                return new Outcome(false, "", "Jogo nao encontrado");
            }

            // Metadados (do mesmo JSON, sem requisicao extra)
            String nom = pickRegionText(jeu.optJSONArray("noms"), REGION_PRIORITY);
            if (nom != null && !nom.isEmpty()) game.title = nom;

            String syn = pickLangText(jeu.optJSONArray("synopsis"), new String[]{"pt", "en", "es"});
            if (syn != null && !syn.isEmpty()) game.desc = syn;

            String date = pickRegionText(jeu.optJSONArray("dates"), REGION_PRIORITY);
            if (date != null && date.length() >= 4) game.year = date.substring(0, 4);

            JSONObject dev = jeu.optJSONObject("developpeur");
            if (dev != null) game.dev = dev.optString("text", "");

            JSONArray genres = jeu.optJSONArray("genres");
            if (genres != null && genres.length() > 0) {
                JSONObject g0 = genres.optJSONObject(0);
                if (g0 != null) {
                    String gt = pickLangText(g0.optJSONArray("noms"), new String[]{"pt", "en"});
                    if (gt != null) game.genre = gt;
                }
            }

            JSONArray medias = jeu.optJSONArray("medias");
            boolean gotAny = false;

            // 1) Box 2D (USA > JP > WORLD > EU)
            String boxUrl = pickMediaUrl(medias, "box-2D");
            if (boxUrl != null) {
                byte[] img = httpGet(boxUrl, 15000);
                if (img != null && img.length > 400) {
                    File out = saveImage(RomStore.coversDir(c, spec.id), game, img, 380, true);
                    if (out != null) {
                        game.coverPath = out.getAbsolutePath();
                        gotAny = true;
                    }
                }
            }

            // 2) Screenshot (USA > JP > WORLD > EU)
            String ssUrl = pickMediaUrl(medias, "ss");
            if (ssUrl == null) ssUrl = pickMediaUrl(medias, "sstitle");
            if (ssUrl != null) {
                byte[] img = httpGet(ssUrl, 15000);
                if (img != null && img.length > 400) {
                    File out = saveImage(RomStore.screenshotsDir(c, spec.id), game, img, 540, false);
                    if (out != null) {
                        game.screenshotPath = out.getAbsolutePath();
                        gotAny = true;
                    }
                }
            }

            // 3) Marquee / Logo transparente (wheel-hd > wheel > screenmarquee)
            String marqUrl = pickMediaUrl(medias, "wheel-hd");
            if (marqUrl == null) marqUrl = pickMediaUrl(medias, "wheel");
            if (marqUrl == null) marqUrl = pickMediaUrl(medias, "screenmarquee");
            if (marqUrl != null) {
                byte[] img = httpGet(marqUrl, 15000);
                if (img != null && img.length > 400) {
                    File out = saveImage(RomStore.marqueesDir(c, spec.id), game, img, 380, true);
                    if (out != null) {
                        game.marqueePath = out.getAbsolutePath();
                        gotAny = true;
                    }
                }
            }

            return new Outcome(gotAny, "ScreenScraper", gotAny ? "" : "Sem midia disponivel");
        } catch (Throwable t) {
            return new Outcome(false, "", t.getMessage() != null ? t.getMessage() : "Erro");
        }
    }

    private static JSONObject fetchJeuInfos(Platforms.Spec spec, RomStore.Game game,
                                            String user, String pass) throws Exception {
        StringBuilder url = new StringBuilder("https://api.screenscraper.fr/api2/jeuInfos.php?");
        url.append("softname=ThorMacro&output=json");
        url.append("&ssid=").append(enc(user));
        url.append("&sspassword=").append(enc(pass));
        url.append("&systemeid=").append(spec.ssId);
        url.append("&romtype=rom");
        url.append("&romnom=").append(enc(game.fileName));

        if (game.path != null && !game.path.startsWith("peanuts://")) {
            File f = new File(game.path);
            if (f.isFile()) {
                url.append("&romtaille=").append(f.length());
                if (f.length() > 0 && f.length() <= 32L * 1024L * 1024L) {
                    String crc = crc32(f);
                    if (crc != null) url.append("&crc=").append(crc);
                }
            }
        }

        byte[] data = httpGet(url.toString(), 18000);
        if (data == null || data.length == 0) return null;
        JSONObject root = new JSONObject(new String(data, StandardCharsets.UTF_8));
        JSONObject resp = root.optJSONObject("response");
        return resp != null ? resp.optJSONObject("jeu") : null;
    }

    /** Fallback de busca por nome limpo quando a ROM foi renomeada ou e build .nup. */
    private static JSONObject searchJeuByName(Platforms.Spec spec, RomStore.Game game,
                                              String user, String pass) throws Exception {
        String query = game.cleanName();
        if (query.isEmpty()) return null;
        String url = "https://api.screenscraper.fr/api2/jeuRecherche.php?softname=ThorMacro&output=json"
                + "&ssid=" + enc(user)
                + "&sspassword=" + enc(pass)
                + "&systemeid=" + spec.ssId
                + "&recherche=" + enc(query);
        byte[] data = httpGet(url, 18000);
        if (data == null || data.length == 0) return null;
        JSONObject root = new JSONObject(new String(data, StandardCharsets.UTF_8));
        JSONObject resp = root.optJSONObject("response");
        JSONArray jeux = resp != null ? resp.optJSONArray("jeux") : null;
        if (jeux == null || jeux.length() == 0) return null;
        return jeux.optJSONObject(0);
    }

    private static File saveImage(File dir, RomStore.Game game, byte[] raw, int maxPx, boolean png) {
        try {
            Bitmap bmp = BitmapFactory.decodeByteArray(raw, 0, raw.length);
            if (bmp == null) return null;
            int w = bmp.getWidth();
            int h = bmp.getHeight();
            if (w > maxPx || h > maxPx) {
                float scale = maxPx / (float) Math.max(w, h);
                Bitmap scaled = Bitmap.createScaledBitmap(bmp, Math.max(1, Math.round(w * scale)),
                        Math.max(1, Math.round(h * scale)), true);
                bmp.recycle();
                bmp = scaled;
            }
            String key = Integer.toHexString((game.path != null ? game.path : game.title).hashCode());
            File out = new File(dir, key + (png ? ".png" : ".jpg"));
            try (FileOutputStream fos = new FileOutputStream(out)) {
                bmp.compress(png ? Bitmap.CompressFormat.PNG : Bitmap.CompressFormat.JPEG, png ? 90 : 85, fos);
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

    /** Seleciona midia pela prioridade USA > JP > WORLD > EU. */
    private static String pickMediaUrl(JSONArray medias, String type) {
        if (medias == null) return null;
        for (String r : REGION_PRIORITY) {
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

    private static String enc(String s) throws Exception {
        return URLEncoder.encode(s, "UTF-8");
    }

    private static final class HttpResp {
        final int code;
        final byte[] body;

        HttpResp(int code, byte[] body) {
            this.code = code;
            this.body = body;
        }
    }

    private static byte[] httpGet(String urlStr, int timeoutMs) throws Exception {
        HttpResp r = httpGetRaw(urlStr, timeoutMs);
        return r.code == 200 ? r.body : null;
    }

    private static HttpResp httpGetRaw(String urlStr, int timeoutMs) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setInstanceFollowRedirects(true);
        conn.setConnectTimeout(timeoutMs);
        conn.setReadTimeout(timeoutMs);
        conn.setRequestProperty("User-Agent", UA);
        try {
            int code = conn.getResponseCode();
            InputStream stream = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
            if (stream == null) return new HttpResp(code, new byte[0]);
            try (InputStream in = stream; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                return new HttpResp(code, out.toByteArray());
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
