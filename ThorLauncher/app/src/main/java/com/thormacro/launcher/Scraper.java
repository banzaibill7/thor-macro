package com.thormacro.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.CRC32;

/**
 * Scraper em 3 camadas:
 * 1) ScreenScraper API v2 (se conta + devid configurados — sinopse PT/EN, ano, genero + capa 2D).
 * 2) GitHub libretro-thumbnails com busca aproximada (fuzzy) no indice real de capas do console.
 * 3) Wikipedia API (pilicense=any) — cobre Switch (ex.: Xenoblade X, Pokemon Legends ZA) e qualquer jogo restante, com capa + sinopse!
 */
public final class Scraper {
    public static final String PREF_SS_USER = "ss_user";
    public static final String PREF_SS_PASS = "ss_pass";
    public static final String PREF_SS_DEVID = "ss_devid";
    public static final String PREF_SS_DEVPASS = "ss_devpass";

    private static final String UA = "ThorMacroLauncher/1.0 (https://github.com/banzaibill7/thor-macro)";
    private static final Pattern YEAR_PAT = Pattern.compile("\\b(19[789]\\d|20[012]\\d)\\b");
    private static final Map<String, List<String>> INDEX_MEM = new HashMap<>();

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

        // Camada 2: GitHub libretro-thumbnails (fuzzy match no indice real do console)
        try {
            if (scrapeLibretroGitHub(c, spec, game)) {
                return new Outcome(true, "Libretro", ssError);
            }
        } catch (Throwable ignored) {
        }

        // Camada 3: Wikipedia (cobre Switch e jogos recentes com capa + sinopse + ano)
        try {
            if (scrapeWikipedia(c, spec, game)) {
                return new Outcome(true, "Wikipedia", ssError);
            }
        } catch (Throwable ignored) {
        }

        return new Outcome(false, "", ssError);
    }

    // ==================== CAMADA 1: SCREENSCRAPER ====================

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

        String nom = pickRegionText(jeu.optJSONArray("noms"), new String[]{"us", "br", "eu", "wor", "ss"});
        if (nom != null && !nom.isEmpty()) game.title = nom;

        String syn = pickLangText(jeu.optJSONArray("synopsis"), new String[]{"pt", "en", "es"});
        if (syn != null && !syn.isEmpty()) game.desc = syn;

        String date = pickRegionText(jeu.optJSONArray("dates"), new String[]{"us", "wor", "eu", "jp"});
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

        String imgUrl = pickMediaUrl(jeu.optJSONArray("medias"), "box-2D");
        if (imgUrl == null) imgUrl = pickMediaUrl(jeu.optJSONArray("medias"), "ss");
        if (imgUrl != null) {
            byte[] img = httpGet(imgUrl, 15000);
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

    // ==================== CAMADA 2: GITHUB LIBRETRO THUMBNAILS ====================

    private static boolean scrapeLibretroGitHub(Context c, Platforms.Spec spec, RomStore.Game game) throws Exception {
        if (spec.libretroName == null || spec.libretroName.isEmpty()) return false;
        String repo = spec.libretroName.replace(' ', '_');
        List<String> files = loadLibretroIndex(c, spec.id, repo);
        if (files.isEmpty()) return false;

        String best = fuzzyMatch(game.cleanName(), files);
        if (best == null) return false;

        String url = "https://raw.githubusercontent.com/libretro-thumbnails/"
                + encPath(repo) + "/master/Named_Boxarts/" + encPath(best);
        byte[] img = httpGet(url, 15000);
        if (img != null && img.length > 500) {
            File out = saveCover(c, spec.id, game, img);
            if (out != null) {
                game.coverPath = out.getAbsolutePath();
                return true;
            }
        }
        return false;
    }

    private static synchronized List<String> loadLibretroIndex(Context c, String platId, String repo) {
        List<String> mem = INDEX_MEM.get(platId);
        if (mem != null) return mem;

        File dir = new File(c.getFilesDir(), "indexes");
        if (!dir.exists()) dir.mkdirs();
        File cache = new File(dir, platId + ".txt");
        if (cache.isFile() && cache.length() > 10) {
            List<String> list = readLines(cache);
            if (!list.isEmpty()) {
                INDEX_MEM.put(platId, list);
                return list;
            }
        }

        List<String> fetched = new ArrayList<>();
        try {
            byte[] rootBytes = httpGet("https://api.github.com/repos/libretro-thumbnails/"
                    + encPath(repo) + "/git/trees/master", 15000);
            if (rootBytes == null) return fetched;
            JSONArray rootTree = new JSONObject(new String(rootBytes, StandardCharsets.UTF_8)).optJSONArray("tree");
            String boxSha = null;
            if (rootTree != null) {
                for (int i = 0; i < rootTree.length(); i++) {
                    JSONObject o = rootTree.optJSONObject(i);
                    if (o != null && "Named_Boxarts".equals(o.optString("path"))) {
                        boxSha = o.optString("sha", null);
                        break;
                    }
                }
            }
            if (boxSha == null) return fetched;

            byte[] boxBytes = httpGet("https://api.github.com/repos/libretro-thumbnails/"
                    + encPath(repo) + "/git/trees/" + boxSha, 20000);
            if (boxBytes == null) return fetched;
            JSONArray boxTree = new JSONObject(new String(boxBytes, StandardCharsets.UTF_8)).optJSONArray("tree");
            if (boxTree != null) {
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < boxTree.length(); i++) {
                    JSONObject o = boxTree.optJSONObject(i);
                    if (o == null) continue;
                    String p = o.optString("path", "");
                    if (p.endsWith(".png")) {
                        fetched.add(p);
                        sb.append(p).append('\n');
                    }
                }
                if (!fetched.isEmpty()) {
                    try (FileOutputStream fos = new FileOutputStream(cache)) {
                        fos.write(sb.toString().getBytes(StandardCharsets.UTF_8));
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        INDEX_MEM.put(platId, fetched);
        return fetched;
    }

    private static List<String> readLines(File f) {
        List<String> out = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                if (!line.isEmpty()) out.add(line);
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    /** Encontra a capa mais parecida no indice do Libretro usando comparacao de tokens. */
    private static String fuzzyMatch(String query, List<String> candidates) {
        List<String> qTokens = tokens(query);
        if (qTokens.isEmpty()) return null;
        Set<String> qSet = new HashSet<>(qTokens);
        String qJoined = join(qTokens);

        String best = null;
        double bestScore = 0.55; // minimo para evitar capas erradas
        for (String file : candidates) {
            String base = file.endsWith(".png") ? file.substring(0, file.length() - 4) : file;
            int paren = base.indexOf('(');
            String titlePart = paren > 0 ? base.substring(0, paren).trim() : base;
            List<String> cTokens = tokens(titlePart);
            if (cTokens.isEmpty()) continue;

            double score;
            if (join(cTokens).equals(qJoined)) {
                score = 1.0;
            } else {
                int common = 0;
                for (String t : cTokens) {
                    if (qSet.contains(t)) common++;
                }
                if (common == 0) continue;
                score = (2.0 * common) / (qTokens.size() + cTokens.size());
            }
            // Preferencia por regioes USA / World / Europe em caso de empate
            String low = file.toLowerCase(Locale.ROOT);
            if (low.contains("(usa")) score += 0.04;
            else if (low.contains("(world")) score += 0.03;
            else if (low.contains("(europe")) score += 0.02;

            if (score > bestScore) {
                bestScore = score;
                best = file;
            }
        }
        return best;
    }

    // ==================== CAMADA 3: WIKIPEDIA (SWITCH & FALLBACK) ====================

    private static boolean scrapeWikipedia(Context c, Platforms.Spec spec, RomStore.Game game) throws Exception {
        String clean = game.cleanName();
        String q = enc(clean + " video game");
        String url = "https://en.wikipedia.org/w/api.php?action=query&generator=search&gsrsearch=" + q
                + "&gsrlimit=4&prop=pageimages|extracts&piprop=thumbnail&pilicense=any&pithumbsize=400"
                + "&exintro=1&explaintext=1&exsentences=3&format=json";
        byte[] data = httpGet(url, 15000);
        if (data == null || data.length == 0) return false;

        JSONObject root = new JSONObject(new String(data, StandardCharsets.UTF_8));
        JSONObject query = root.optJSONObject("query");
        if (query == null) return false;
        JSONObject pages = query.optJSONObject("pages");
        if (pages == null) return false;

        List<String> qTokens = tokens(clean);
        Set<String> qSet = new HashSet<>(qTokens);
        JSONObject bestPage = null;
        double bestScore = 0.35;

        Iterator<String> it = pages.keys();
        while (it.hasNext()) {
            JSONObject page = pages.optJSONObject(it.next());
            if (page == null) continue;
            JSONObject thumb = page.optJSONObject("thumbnail");
            if (thumb == null || thumb.optString("source", "").isEmpty()) continue;

            String title = page.optString("title", "");
            int pIdx = title.indexOf('(');
            String titleClean = pIdx > 0 ? title.substring(0, pIdx).trim() : title;
            List<String> tTokens = tokens(titleClean);
            if (tTokens.isEmpty()) continue;

            int common = 0;
            for (String t : tTokens) {
                if (qSet.contains(t)) common++;
            }
            if (common == 0) continue;
            double score = (2.0 * common) / (qTokens.size() + tTokens.size());
            if (score > bestScore) {
                bestScore = score;
                bestPage = page;
            }
        }
        if (bestPage == null) return false;

        String imgUrl = bestPage.getJSONObject("thumbnail").optString("source", "");
        if (imgUrl.isEmpty()) return false;
        byte[] img = httpGet(imgUrl, 15000);
        if (img == null || img.length < 500) return false;

        File out = saveCover(c, spec.id, game, img);
        if (out == null) return false;

        game.coverPath = out.getAbsolutePath();
        String extract = bestPage.optString("extract", "").trim();
        if (game.desc.isEmpty() && !extract.isEmpty()) {
            game.desc = extract;
        }
        if (game.year.isEmpty() && !extract.isEmpty()) {
            Matcher ym = YEAR_PAT.matcher(extract);
            if (ym.find()) game.year = ym.group(1);
        }
        return true;
    }

    // ==================== HELPERS ====================

    private static List<String> tokens(String s) {
        String norm = Normalizer.normalize(s, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", " ")
                .trim();
        List<String> out = new ArrayList<>();
        if (norm.isEmpty()) return out;
        for (String w : norm.split(" ")) {
            if (!w.isEmpty() && !w.equals("the") && !w.equals("a")) out.add(w);
        }
        return out;
    }

    private static String join(List<String> list) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) sb.append(' ');
            sb.append(list.get(i));
        }
        return sb.toString();
    }

    private static File saveCover(Context c, String platId, RomStore.Game game, byte[] raw) {
        try {
            Bitmap bmp = BitmapFactory.decodeByteArray(raw, 0, raw.length);
            if (bmp == null) return null;
            int max = 360;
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

    private static String enc(String s) throws Exception {
        return URLEncoder.encode(s, "UTF-8");
    }

    private static String encPath(String s) throws Exception {
        return URLEncoder.encode(s, "UTF-8").replace("+", "%20");
    }

    private static byte[] httpGet(String urlStr, int timeoutMs) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setInstanceFollowRedirects(true);
        conn.setConnectTimeout(timeoutMs);
        conn.setReadTimeout(timeoutMs);
        conn.setRequestProperty("User-Agent", UA);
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
