package com.thormacro.launcher;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

/**
 * Cliente da Web API oficial do RetroAchievements (API_GetUserSummary.php).
 */
public final class RetroAchievements {
    private static final String API_BASE = "https://retroachievements.org/API/";
    private static final String MEDIA_BASE = "https://media.retroachievements.org";
    private static final String UA = "ThorMacroLauncher/1.1";

    private RetroAchievements() {}

    public static final class RecentGame {
        public final int gameId;
        public final String title;
        public final String consoleName;
        public final String iconUrl;
        public final int achieved;
        public final int possible;

        RecentGame(int gameId, String title, String consoleName, String iconUrl, int achieved, int possible) {
            this.gameId = gameId;
            this.title = title;
            this.consoleName = consoleName;
            this.iconUrl = iconUrl;
            this.achieved = achieved;
            this.possible = possible;
        }
    }

    public static final class RecentAch {
        public final String title;
        public final String description;
        public final String gameTitle;
        public final String badgeUrl;
        public final int points;
        public final boolean hardcore;
        public final String dateAwarded;

        RecentAch(String title, String description, String gameTitle, String badgeUrl,
                  int points, boolean hardcore, String dateAwarded) {
            this.title = title;
            this.description = description;
            this.gameTitle = gameTitle;
            this.badgeUrl = badgeUrl;
            this.points = points;
            this.hardcore = hardcore;
            this.dateAwarded = dateAwarded;
        }
    }

    public static final class UserSummary {
        public final boolean ok;
        public final String error;
        public final String user;
        public final String avatarUrl;
        public final String memberSince;
        public final String motto;
        public final String status;
        public final String richPresence;
        public final int totalPoints;
        public final int totalSoftcorePoints;
        public final int totalTruePoints;
        public final int rank;
        public final int totalRanked;
        public final int recentlyPlayedCount;
        public final List<RecentGame> recentGames;
        public final List<RecentAch> recentAchievements;

        UserSummary(boolean ok, String error, String user, String avatarUrl, String memberSince,
                    String motto, String status, String richPresence,
                    int totalPoints, int totalSoftcorePoints, int totalTruePoints,
                    int rank, int totalRanked, int recentlyPlayedCount,
                    List<RecentGame> recentGames, List<RecentAch> recentAchievements) {
            this.ok = ok;
            this.error = error;
            this.user = user;
            this.avatarUrl = avatarUrl;
            this.memberSince = memberSince;
            this.motto = motto;
            this.status = status;
            this.richPresence = richPresence;
            this.totalPoints = totalPoints;
            this.totalSoftcorePoints = totalSoftcorePoints;
            this.totalTruePoints = totalTruePoints;
            this.rank = rank;
            this.totalRanked = totalRanked;
            this.recentlyPlayedCount = recentlyPlayedCount;
            this.recentGames = recentGames;
            this.recentAchievements = recentAchievements;
        }

        static UserSummary fail(String err) {
            return new UserSummary(false, err, "", "", "", "", "", "", 0, 0, 0, 0, 0, 0,
                    Collections.emptyList(), Collections.emptyList());
        }
    }

    public static UserSummary fetchSummary(String user, String apiKey) {
        if (user == null || user.trim().isEmpty() || apiKey == null || apiKey.trim().isEmpty()) {
            return UserSummary.fail("Preencha usuário e chave de API");
        }
        String u = user.trim();
        String k = apiKey.trim();
        try {
            String url = API_BASE + "API_GetUserSummary.php?z=" + enc(u) + "&y=" + enc(k)
                    + "&u=" + enc(u) + "&g=8&a=12";
            HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setRequestProperty("User-Agent", UA);
            conn.setConnectTimeout(12000);
            conn.setReadTimeout(15000);
            int code = conn.getResponseCode();
            InputStream is = (code >= 200 && code < 300) ? conn.getInputStream() : conn.getErrorStream();
            byte[] body = readAll(is);
            conn.disconnect();
            if (code == 401 || code == 403) return UserSummary.fail("Usuário ou API Key inválidos");
            if (code == 404) return UserSummary.fail("Usuário não encontrado");
            if (code != 200 || body == null) return UserSummary.fail("Erro HTTP " + code);

            String text = new String(body, StandardCharsets.UTF_8).trim();
            if (!text.startsWith("{")) return UserSummary.fail("Resposta inesperada da API");
            JSONObject root = new JSONObject(text);
            String resUser = root.optString("User", "");
            if (resUser.isEmpty() && !root.has("ID") && !root.has("TotalPoints")) {
                return UserSummary.fail("Usuário não encontrado");
            }
            if (resUser.isEmpty()) resUser = u;

            String pic = root.optString("UserPic", "");
            String avatarUrl = pic.isEmpty() ? "" : (pic.startsWith("http") ? pic : (MEDIA_BASE + pic));
            String memberSince = root.optString("MemberSince", "");
            if (memberSince.length() >= 10) memberSince = memberSince.substring(0, 10);
            String motto = root.optString("Motto", "").trim();
            String status = root.optString("Status", "").trim();
            String rp = root.optString("RichPresenceMsg", "").trim();
            int totalPts = root.optInt("TotalPoints", 0);
            int softPts = root.optInt("TotalSoftcorePoints", 0);
            int truePts = root.optInt("TotalTruePoints", 0);
            int rank = root.optInt("Rank", 0);
            int totalRanked = root.optInt("TotalRanked", 0);
            int recentCount = root.optInt("RecentlyPlayedCount", 0);

            JSONObject awarded = root.optJSONObject("Awarded");
            List<RecentGame> games = new ArrayList<>();
            JSONArray rpArr = root.optJSONArray("RecentlyPlayed");
            if (rpArr != null) {
                for (int i = 0; i < rpArr.length(); i++) {
                    JSONObject g = rpArr.optJSONObject(i);
                    if (g == null) continue;
                    int gid = g.optInt("GameID", 0);
                    String title = g.optString("Title", "").trim();
                    String con = g.optString("ConsoleName", "").trim();
                    String icon = g.optString("ImageIcon", "");
                    String iconUrl = icon.isEmpty() ? "" : (icon.startsWith("http") ? icon : (MEDIA_BASE + icon));
                    int ach = 0, poss = 0;
                    if (awarded != null && gid > 0) {
                        JSONObject aw = awarded.optJSONObject(String.valueOf(gid));
                        if (aw != null) {
                            poss = aw.optInt("NumPossibleAchievements", 0);
                            int hc = aw.optInt("NumAchievedHardcore", 0);
                            int sc = aw.optInt("NumAchieved", 0);
                            ach = Math.max(hc, sc);
                        }
                    }
                    games.add(new RecentGame(gid, title, con, iconUrl, ach, poss));
                }
            }

            List<RecentAch> achs = new ArrayList<>();
            JSONObject raObj = root.optJSONObject("RecentAchievements");
            if (raObj != null) {
                Iterator<String> gameKeys = raObj.keys();
                while (gameKeys.hasNext()) {
                    String gk = gameKeys.next();
                    JSONObject perGame = raObj.optJSONObject(gk);
                    if (perGame == null) continue;
                    Iterator<String> achKeys = perGame.keys();
                    while (achKeys.hasNext()) {
                        String ak = achKeys.next();
                        JSONObject a = perGame.optJSONObject(ak);
                        if (a == null) continue;
                        String title = a.optString("Title", "").trim();
                        String desc = a.optString("Description", "").trim();
                        String gTitle = a.optString("GameTitle", "").trim();
                        String badge = a.optString("BadgeName", "").trim();
                        String badgeUrl = badge.isEmpty() ? "" : (MEDIA_BASE + "/Badge/" + badge + ".png");
                        int pts = a.optInt("Points", 0);
                        boolean hc = a.optInt("HardcoreAchieved", 0) == 1;
                        String date = a.optString("DateAwarded", "").trim();
                        if (!title.isEmpty()) {
                            achs.add(new RecentAch(title, desc, gTitle, badgeUrl, pts, hc, date));
                        }
                    }
                }
            }
            achs.sort((a1, a2) -> a2.dateAwarded.compareTo(a1.dateAwarded));
            if (achs.size() > 10) achs = new ArrayList<>(achs.subList(0, 10));

            return new UserSummary(true, "", resUser, avatarUrl, memberSince, motto, status, rp,
                    totalPts, softPts, truePts, rank, totalRanked, recentCount, games, achs);
        } catch (Throwable t) {
            return UserSummary.fail(t.getMessage() != null ? t.getMessage() : "Erro de conexão");
        }
    }

    public static Bitmap downloadBitmap(String url) {
        if (url == null || url.isEmpty()) return null;
        try {
            HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setRequestProperty("User-Agent", UA);
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(12000);
            if (conn.getResponseCode() != 200) {
                conn.disconnect();
                return null;
            }
            byte[] raw = readAll(conn.getInputStream());
            conn.disconnect();
            if (raw == null || raw.length < 100) return null;
            return BitmapFactory.decodeByteArray(raw, 0, raw.length);
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** Transforma o avatar do usuario em um orbe de cristal Frutiger Aero. */
    public static Bitmap userOrbBitmap(Bitmap avatar, String username) {
        int w = 320, h = 320;
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bmp);
        float cx = w * 0.5f;
        float cy = h * 0.5f;
        float r = w * 0.5f - 6f;

        Paint baseP = new Paint(Paint.ANTI_ALIAS_FLAG);
        baseP.setShader(new RadialGradient(cx - r * 0.25f, cy - r * 0.28f, r * 1.25f,
                new int[]{0xFFB8ECFF, 0xFF4BB6F5, 0xFF1B7AD8},
                new float[]{0f, 0.56f, 1f}, Shader.TileMode.CLAMP));
        cv.drawCircle(cx, cy, r, baseP);

        Path clip = new Path();
        clip.addCircle(cx, cy, r - 2f, Path.Direction.CW);
        int save = cv.save();
        cv.clipPath(clip);

        if (avatar != null && !avatar.isRecycled() && avatar.getWidth() > 0 && avatar.getHeight() > 0) {
            int rw = avatar.getWidth();
            int rh = avatar.getHeight();
            int side = Math.min(rw, rh);
            int sx = (rw - side) / 2;
            int sy = (rh - side) / 2;
            Rect src = new Rect(sx, sy, sx + side, sy + side);
            RectF dst = new RectF(cx - r, cy - r, cx + r, cy + r);
            Paint imgP = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            cv.drawBitmap(avatar, src, dst, imgP);
        } else {
            Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
            tp.setColor(0xFFFFFFFF);
            tp.setTextAlign(Paint.Align.CENTER);
            tp.setTextSize(112f);
            tp.setTypeface(Ui.fontBold != null ? Ui.fontBold : Typeface.DEFAULT_BOLD);
            tp.setShadowLayer(8f, 0f, 4f, 0x440D4A9E);
            String initial = (username != null && !username.isEmpty())
                    ? username.substring(0, 1).toUpperCase() : "R";
            cv.drawText(initial, cx, cy + 38f, tp);
        }

        // Borda interna cristalina suave
        Paint vig = new Paint(Paint.ANTI_ALIAS_FLAG);
        vig.setShader(new RadialGradient(cx, cy, r,
                new int[]{0x00000000, 0x16205080, 0x44FFFFFF},
                new float[]{0.64f, 0.88f, 1f}, Shader.TileMode.CLAMP));
        cv.drawCircle(cx, cy, r, vig);

        // Domo de brilho especular Frutiger Aero no topo
        Paint gloss = new Paint(Paint.ANTI_ALIAS_FLAG);
        gloss.setShader(new LinearGradient(0, cy - r, 0, cy - r * 0.02f,
                0x88FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        cv.drawOval(new RectF(cx - r * 0.78f, cy - r * 0.94f, cx + r * 0.78f, cy + r * 0.06f), gloss);

        // Ponto de brilho especular superior-esquerdo + luz de rebatimento inferior
        gloss.setShader(new RadialGradient(cx - r * 0.36f, cy - r * 0.38f, r * 0.28f,
                new int[]{0xCCFFFFFF, 0x00FFFFFF}, new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        cv.drawCircle(cx - r * 0.36f, cy - r * 0.38f, r * 0.28f, gloss);

        gloss.setShader(new RadialGradient(cx + r * 0.22f, cy + r * 0.56f, r * 0.48f,
                new int[]{0x66D8F4FF, 0x00D8F4FF}, new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        cv.drawCircle(cx + r * 0.22f, cy + r * 0.56f, r * 0.48f, gloss);
        cv.restoreToCount(save);

        // Anel perolado sutil
        Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(4f);
        rim.setColor(0xD8FFFFFF);
        cv.drawCircle(cx, cy, r - 2f, rim);

        return bmp;
    }

    private static String enc(String s) throws Exception {
        return URLEncoder.encode(s, "UTF-8");
    }

    private static byte[] readAll(InputStream is) {
        if (is == null) return null;
        try (InputStream in = is; ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) != -1) bos.write(buf, 0, n);
            return bos.toByteArray();
        } catch (Throwable ignored) {
            return null;
        }
    }
}
