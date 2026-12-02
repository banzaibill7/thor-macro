package com.thormacro.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TimeZone;

/**
 * Scraper integrado ao SteamGridDB (API v2):
 * - Validacao instantanea da API Key gratuita
 * - Baixa APENAS: Box/Capa (Grid), Fundo/Screenshot (Hero) e Marquee (Logo transparente)
 */
public final class Scraper {
    public static final String PREF_SGDB_KEY = "sgdb_key";
    public static final String PREF_SGDB_VERIFIED = "sgdb_verified";

    private static final String BASE = "https://www.steamgriddb.com/api/v2";
    private static final String UA = "ThorMacroLauncher/1.0";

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

    /** Testa a API Key do SteamGridDB (chame fora da thread principal). */
    public static LoginResult testApiKey(String apiKey) {
        if (apiKey == null || apiKey.trim().isEmpty()) {
            return new LoginResult(false, "Cole sua API Key primeiro");
        }
        try {
            HttpResp r = apiGet(BASE + "/search/autocomplete/mario", apiKey.trim(), 12000);
            if (r.code == 200 && r.body != null) {
                JSONObject j = new JSONObject(new String(r.body, StandardCharsets.UTF_8));
                if (j.optBoolean("success", false)) {
                    return new LoginResult(true, "API Key valida");
                }
            }
            if (r.code == 401 || r.code == 403) {
                return new LoginResult(false, "API Key invalida");
            }
            return new LoginResult(false, "HTTP " + r.code);
        } catch (Throwable t) {
            return new LoginResult(false, t.getMessage() != null ? t.getMessage() : "Erro de conexao");
        }
    }

    /** Faz o scraping de um jogo no SteamGridDB (Box/Grid, Hero/Screenshot e Logo/Marquee). */
    public static Outcome scrapeOne(Context c, Platforms.Spec spec, RomStore.Game game) {
        String key = Prefs.getString(c, PREF_SGDB_KEY, "").trim();
        if (key.isEmpty()) {
            return new Outcome(false, "", "Configure sua API Key do SteamGridDB em Ajustes");
        }
        try {
            String query = game.cleanName();
            if (query.isEmpty()) return new Outcome(false, "", "Nome vazio");

            JSONObject match = searchGame(query, key);
            if (match == null) {
                return new Outcome(false, "", "Jogo nao encontrado");
            }

            int gameId = match.optInt("id", -1);
            if (gameId <= 0) return new Outcome(false, "", "ID invalido");

            // Ano de lancamento (unix timestamp em segundos)
            long rel = match.optLong("release_date", 0L);
            if (rel > 0 && game.year.isEmpty()) {
                Calendar cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
                cal.setTimeInMillis(rel * 1000L);
                int y = cal.get(Calendar.YEAR);
                if (y >= 1970 && y <= 2035) game.year = String.valueOf(y);
            }

            boolean gotAny = false;

            // 1) Box 2D (Grid vertical 600x900 / 342x482 / 512x512)
            String gridUrl = fetchBestMediaUrl(BASE + "/grids/game/" + gameId
                    + "?dimensions=600x900,342x482,660x930,512x512&types=static", key);
            if (gridUrl == null) {
                gridUrl = fetchBestMediaUrl(BASE + "/grids/game/" + gameId + "?types=static", key);
            }
            if (gridUrl != null) {
                byte[] img = downloadBytes(gridUrl, 15000);
                if (img != null && img.length > 400) {
                    File out = saveImage(RomStore.coversDir(c, spec.id), game, img, 380, true);
                    if (out != null) {
                        game.coverPath = out.getAbsolutePath();
                        gotAny = true;
                    }
                }
            }

            // 2) Screenshot / Fundo (Hero)
            String heroUrl = fetchBestMediaUrl(BASE + "/heroes/game/" + gameId + "?types=static", key);
            if (heroUrl != null) {
                byte[] img = downloadBytes(heroUrl, 15000);
                if (img != null && img.length > 400) {
                    File out = saveImage(RomStore.screenshotsDir(c, spec.id), game, img, 600, false);
                    if (out != null) {
                        game.screenshotPath = out.getAbsolutePath();
                        gotAny = true;
                    }
                }
            }

            // 3) Marquee (Logo transparente em PNG)
            String logoUrl = fetchBestMediaUrl(BASE + "/logos/game/" + gameId + "?types=static", key);
            if (logoUrl != null) {
                byte[] img = downloadBytes(logoUrl, 15000);
                if (img != null && img.length > 400) {
                    File out = saveImage(RomStore.marqueesDir(c, spec.id), game, img, 380, true);
                    if (out != null) {
                        game.marqueePath = out.getAbsolutePath();
                        gotAny = true;
                    }
                }
            }

            return new Outcome(gotAny, "SteamGridDB", gotAny ? "" : "Sem midia disponivel");
        } catch (Throwable t) {
            return new Outcome(false, "", t.getMessage() != null ? t.getMessage() : "Erro");
        }
    }

    // ------------------------------------------------------------------ escolha manual de capa

    /** Uma opcao de capa (Grid) do SteamGridDB. */
    public static final class GridOption {
        public final String thumb;
        public final String url;
        public final int width, height;

        GridOption(String thumb, String url, int width, int height) {
            this.thumb = thumb;
            this.url = url;
            this.width = width;
            this.height = height;
        }
    }

    /** Resultado da busca de capas: nome do jogo encontrado + lista de opcoes. */
    public static final class GridChoices {
        public final String gameName;
        public final int gameId;
        public final List<GridOption> options;
        public final String error;

        GridChoices(String gameName, int gameId, List<GridOption> options, String error) {
            this.gameName = gameName;
            this.gameId = gameId;
            this.options = options;
            this.error = error;
        }
    }

    /** Um jogo retornado pela busca manual no SteamGridDB. */
    public static final class GameMatch {
        public final int id;
        public final String name;
        public final String year;

        GameMatch(int id, String name, String year) {
            this.id = id;
            this.name = name;
            this.year = year;
        }
    }

    /** Busca jogos no SteamGridDB pelo nome digitado pelo usuario. */
    public static List<GameMatch> searchGames(Context c, String query) {
        List<GameMatch> out = new ArrayList<>();
        String key = Prefs.getString(c, PREF_SGDB_KEY, "").trim();
        if (key.isEmpty() || query == null || query.trim().isEmpty()) return out;
        try {
            String url = BASE + "/search/autocomplete/" + encPath(query.trim());
            HttpResp r = apiGet(url, key, 12000);
            if (r.code != 200 || r.body == null) return out;
            JSONObject root = new JSONObject(new String(r.body, StandardCharsets.UTF_8));
            if (!root.optBoolean("success", false)) return out;
            JSONArray data = root.optJSONArray("data");
            if (data == null) return out;
            int limit = Math.min(25, data.length());
            for (int i = 0; i < limit; i++) {
                JSONObject item = data.optJSONObject(i);
                if (item == null) continue;
                int id = item.optInt("id", -1);
                String name = item.optString("name", "").trim();
                if (id <= 0 || name.isEmpty()) continue;
                String yr = "";
                long rel = item.optLong("release_date", 0L);
                if (rel > 0) {
                    Calendar cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
                    cal.setTimeInMillis(rel * 1000L);
                    int y = cal.get(Calendar.YEAR);
                    if (y >= 1970 && y <= 2035) yr = String.valueOf(y);
                }
                out.add(new GameMatch(id, name, yr));
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    /** Lista as capas disponiveis (verticais primeiro) de um gameId especifico no SteamGridDB. */
    public static GridChoices listGridOptionsById(Context c, int gameId, String gameName) {
        List<GridOption> out = new ArrayList<>();
        String key = Prefs.getString(c, PREF_SGDB_KEY, "").trim();
        if (key.isEmpty()) return new GridChoices("", -1, out, "Configure sua API Key do SteamGridDB em Ajustes");
        String name = gameName != null ? gameName : "";
        if (gameId <= 0) return new GridChoices(name, -1, out, "ID invalido");
        try {
            HttpResp r = apiGet(BASE + "/grids/game/" + gameId + "?types=static&nsfw=false&humor=any", key, 15000);
            if (r.code != 200 || r.body == null) return new GridChoices(name, gameId, out, "HTTP " + r.code);
            JSONObject root = new JSONObject(new String(r.body, StandardCharsets.UTF_8));
            JSONArray data = root.optJSONArray("data");
            if (data == null) return new GridChoices(name, gameId, out, "Sem capas");

            List<GridOption> vertical = new ArrayList<>();
            List<GridOption> other = new ArrayList<>();
            for (int i = 0; i < data.length(); i++) {
                JSONObject m = data.optJSONObject(i);
                if (m == null || m.optBoolean("nsfw", false)) continue;
                String url = m.optString("url", "");
                if (url.isEmpty()) continue;
                String thumb = m.optString("thumb", url);
                int w = m.optInt("width", 0);
                int h = m.optInt("height", 0);
                GridOption opt = new GridOption(thumb, url, w, h);
                if (h > w) vertical.add(opt);
                else other.add(opt);
            }
            out.addAll(vertical);
            out.addAll(other);
            if (out.size() > 48) out = new ArrayList<>(out.subList(0, 48));
            return new GridChoices(name, gameId, out, out.isEmpty() ? "Sem capas" : "");
        } catch (Throwable t) {
            return new GridChoices(name, gameId, out, t.getMessage() != null ? t.getMessage() : "Erro");
        }
    }

    /** Lista as capas disponiveis (verticais primeiro) do jogo no SteamGridDB. */
    public static GridChoices listGridOptions(Context c, RomStore.Game game) {
        List<GridOption> out = new ArrayList<>();
        String key = Prefs.getString(c, PREF_SGDB_KEY, "").trim();
        if (key.isEmpty()) return new GridChoices("", -1, out, "Configure sua API Key do SteamGridDB em Ajustes");
        try {
            String query = game.cleanName();
            if (query.isEmpty()) return new GridChoices("", -1, out, "Nome vazio");
            JSONObject match = searchGame(query, key);
            if (match == null) return new GridChoices("", -1, out, "Jogo nao encontrado");
            int gameId = match.optInt("id", -1);
            String name = match.optString("name", query);
            return listGridOptionsById(c, gameId, name);
        } catch (Throwable t) {
            return new GridChoices("", -1, out, t.getMessage() != null ? t.getMessage() : "Erro");
        }
    }

    /** Baixa uma miniatura para exibir no popup de selecao. */
    public static Bitmap downloadThumb(String url) {
        try {
            byte[] raw = downloadBytes(url, 15000);
            if (raw == null || raw.length < 200) return null;
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(raw, 0, raw.length, o);
            int sample = 1;
            while (o.outWidth / (sample * 2) >= 220 && o.outHeight / (sample * 2) >= 220) sample *= 2;
            BitmapFactory.Options o2 = new BitmapFactory.Options();
            o2.inSampleSize = sample;
            return BitmapFactory.decodeByteArray(raw, 0, raw.length, o2);
        } catch (Throwable t) {
            return null;
        }
    }

    /** Aplica a capa escolhida no jogo (e completa fundo/logo se ainda nao existirem). */
    public static boolean applyGridOption(Context c, Platforms.Spec spec, RomStore.Game game, GridChoices ch, GridOption opt) {
        try {
            byte[] img = downloadBytes(opt.url, 20000);
            if ((img == null || img.length < 400) && opt.thumb != null) img = downloadBytes(opt.thumb, 15000);
            if (img == null || img.length < 400) return false;
            File out = saveImage(RomStore.coversDir(c, spec.id), game, img, 420, true);
            if (out == null) return false;
            game.coverPath = out.getAbsolutePath();

            String key = Prefs.getString(c, PREF_SGDB_KEY, "").trim();
            if (ch != null && ch.gameId > 0 && !key.isEmpty()) {
                if (game.screenshotPath == null || game.screenshotPath.isEmpty()
                        || !new File(game.screenshotPath).isFile()) {
                    String heroUrl = fetchBestMediaUrl(BASE + "/heroes/game/" + ch.gameId + "?types=static", key);
                    if (heroUrl != null) {
                        byte[] h = downloadBytes(heroUrl, 15000);
                        if (h != null && h.length > 400) {
                            File hf = saveImage(RomStore.screenshotsDir(c, spec.id), game, h, 600, false);
                            if (hf != null) game.screenshotPath = hf.getAbsolutePath();
                        }
                    }
                }
                if (game.marqueePath == null || game.marqueePath.isEmpty()
                        || !new File(game.marqueePath).isFile()) {
                    String logoUrl = fetchBestMediaUrl(BASE + "/logos/game/" + ch.gameId + "?types=static", key);
                    if (logoUrl != null) {
                        byte[] l = downloadBytes(logoUrl, 15000);
                        if (l != null && l.length > 400) {
                            File lf = saveImage(RomStore.marqueesDir(c, spec.id), game, l, 380, true);
                            if (lf != null) game.marqueePath = lf.getAbsolutePath();
                        }
                    }
                }
            }
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private static JSONObject searchGame(String query, String key) throws Exception {
        String url = BASE + "/search/autocomplete/" + encPath(query);
        HttpResp r = apiGet(url, key, 12000);
        if (r.code != 200 || r.body == null) return null;
        JSONObject root = new JSONObject(new String(r.body, StandardCharsets.UTF_8));
        if (!root.optBoolean("success", false)) return null;
        JSONArray data = root.optJSONArray("data");
        if (data == null || data.length() == 0) return null;

        List<String> qTokens = tokens(query);
        Set<String> qSet = new HashSet<>(qTokens);
        JSONObject best = data.optJSONObject(0);
        double bestScore = -1;

        for (int i = 0; i < data.length(); i++) {
            JSONObject item = data.optJSONObject(i);
            if (item == null) continue;
            String name = item.optString("name", "");
            List<String> tTokens = tokens(name);
            if (tTokens.isEmpty()) continue;
            int common = 0;
            for (String t : tTokens) {
                if (qSet.contains(t)) common++;
            }
            double score = (2.0 * common) / (qTokens.size() + tTokens.size());
            if (item.optBoolean("verified", false)) score += 0.05;
            if (score > bestScore) {
                bestScore = score;
                best = item;
            }
        }
        return best;
    }

    private static String fetchBestMediaUrl(String url, String key) throws Exception {
        HttpResp r = apiGet(url, key, 12000);
        if (r.code != 200 || r.body == null) return null;
        JSONObject root = new JSONObject(new String(r.body, StandardCharsets.UTF_8));
        if (!root.optBoolean("success", false)) return null;
        JSONArray data = root.optJSONArray("data");
        if (data == null || data.length() == 0) return null;

        JSONObject best = null;
        int bestScore = Integer.MIN_VALUE;
        for (int i = 0; i < data.length(); i++) {
            JSONObject m = data.optJSONObject(i);
            if (m == null) continue;
            if (m.optBoolean("nsfw", false) || m.optBoolean("humor", false)) continue;
            int sc = m.optInt("score", 0);
            if (best == null || sc > bestScore) {
                best = m;
                bestScore = sc;
            }
        }
        if (best == null) best = data.optJSONObject(0);
        if (best == null) return null;
        // Prefere thumb (mais leve e rapido no download) ou url original
        String thumb = best.optString("thumb", "");
        if (!thumb.isEmpty()) return thumb;
        String orig = best.optString("url", "");
        return orig.isEmpty() ? null : orig;
    }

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

    private static String encPath(String s) throws Exception {
        return URLEncoder.encode(s, "UTF-8").replace("+", "%20");
    }

    private static final class HttpResp {
        final int code;
        final byte[] body;

        HttpResp(int code, byte[] body) {
            this.code = code;
            this.body = body;
        }
    }

    private static HttpResp apiGet(String urlStr, String apiKey, int timeoutMs) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setInstanceFollowRedirects(true);
        conn.setConnectTimeout(timeoutMs);
        conn.setReadTimeout(timeoutMs);
        conn.setRequestProperty("User-Agent", UA);
        conn.setRequestProperty("Authorization", "Bearer " + apiKey);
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

    private static byte[] downloadBytes(String urlStr, int timeoutMs) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setInstanceFollowRedirects(true);
        conn.setConnectTimeout(timeoutMs);
        conn.setReadTimeout(timeoutMs);
        conn.setRequestProperty("User-Agent", UA);
        try {
            if (conn.getResponseCode() != 200) return null;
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
}
