package com.thormacro.launcher;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Cache e scanner de ROMs + metadados (titulo, sinopse, ano, genero, capa) por plataforma. */
public final class RomStore {
    private static final Pattern TAGS = Pattern.compile("\\s*[\\(\\[][^\\)\\]]*[\\)\\]]");

    private RomStore() {}

    public static final class Game {
        public String path;
        public String peanutsUri = ""; // se tambem houver build pronta no Peanuts Native
        public String fileName;
        public String title;
        public String desc = "";
        public String year = "";
        public String genre = "";
        public String dev = "";
        public String coverPath = "";
        public String screenshotPath = "";
        public String marqueePath = "";

        public String cleanName() {
            String src = (title != null && !title.isEmpty() && path != null && path.startsWith("peanuts://"))
                    ? title : fileName;
            int dot = src.lastIndexOf('.');
            String base = (dot > 0 && !src.contains(" ")) ? src.substring(0, dot)
                    : (src.toLowerCase(Locale.ROOT).endsWith(".nup") || src.toLowerCase(Locale.ROOT).endsWith(".nsp")
                    || src.toLowerCase(Locale.ROOT).endsWith(".xci") || src.toLowerCase(Locale.ROOT).endsWith(".iso")
                    || src.toLowerCase(Locale.ROOT).endsWith(".chd") || src.toLowerCase(Locale.ROOT).endsWith(".zip")
                    || src.toLowerCase(Locale.ROOT).endsWith(".7z") || dot > src.length() - 6 && dot > 0)
                    ? src.substring(0, dot) : src;
            String clean = TAGS.matcher(base).replaceAll("").trim();
            return clean.isEmpty() ? base : clean;
        }
    }

    public static Set<String> enabledPlatformIds(Context c) {
        return new HashSet<>(c.getApplicationContext()
                .getSharedPreferences("thor", Context.MODE_PRIVATE)
                .getStringSet("plat_enabled", new HashSet<>()));
    }

    public static void setEnabledPlatformIds(Context c, Set<String> ids) {
        c.getApplicationContext()
                .getSharedPreferences("thor", Context.MODE_PRIVATE)
                .edit().putStringSet("plat_enabled", new HashSet<>(ids)).apply();
    }

    public static List<String> foldersFor(Context c, String platId) {
        Set<String> set = new HashSet<>(c.getApplicationContext()
                .getSharedPreferences("thor", Context.MODE_PRIVATE)
                .getStringSet("plat_dirs_" + platId, new HashSet<>()));
        // Migra configuracao antiga (pasta unica) se existir
        String legacy = Prefs.getString(c, "plat_dir_" + platId, "");
        if (!legacy.isEmpty()) set.add(legacy);
        List<String> out = new ArrayList<>(set);
        Collections.sort(out);
        return out;
    }

    public static void addFolderFor(Context c, String platId, String path) {
        if (path == null || path.isEmpty()) return;
        Set<String> set = new HashSet<>(foldersFor(c, platId));
        set.add(path);
        c.getApplicationContext()
                .getSharedPreferences("thor", Context.MODE_PRIVATE)
                .edit()
                .putStringSet("plat_dirs_" + platId, set)
                .remove("plat_dir_" + platId)
                .apply();
    }

    public static void removeFolderFor(Context c, String platId, String path) {
        Set<String> set = new HashSet<>(foldersFor(c, platId));
        set.remove(path);
        c.getApplicationContext()
                .getSharedPreferences("thor", Context.MODE_PRIVATE)
                .edit()
                .putStringSet("plat_dirs_" + platId, set)
                .remove("plat_dir_" + platId)
                .apply();
    }

    public static File coversDir(Context c, String platId) {
        File d = new File(new File(c.getFilesDir(), "covers"), platId);
        if (!d.exists()) d.mkdirs();
        return d;
    }

    public static File screenshotsDir(Context c, String platId) {
        File d = new File(new File(c.getFilesDir(), "screenshots"), platId);
        if (!d.exists()) d.mkdirs();
        return d;
    }

    public static File marqueesDir(Context c, String platId) {
        File d = new File(new File(c.getFilesDir(), "marquees"), platId);
        if (!d.exists()) d.mkdirs();
        return d;
    }

    /** Deleta todas as capas, screenshots e marquees baixadas e limpa as referencias do cache. */
    public static void deleteAllMedia(Context c) {
        deleteTree(new File(c.getFilesDir(), "covers"));
        deleteTree(new File(c.getFilesDir(), "screenshots"));
        deleteTree(new File(c.getFilesDir(), "marquees"));
        for (Platforms.Spec s : Platforms.ALL) {
            List<Game> list = loadCached(c, s.id);
            if (list.isEmpty()) continue;
            for (Game g : list) {
                g.coverPath = "";
                g.screenshotPath = "";
                g.marqueePath = "";
            }
            saveCached(c, s.id, list);
        }
    }

    private static void deleteTree(File f) {
        if (f == null || !f.exists()) return;
        if (f.isDirectory()) {
            File[] kids = f.listFiles();
            if (kids != null) {
                for (File k : kids) deleteTree(k);
            }
        }
        f.delete();
    }

    private static File cacheFile(Context c, String platId) {
        File d = new File(c.getFilesDir(), "frontend");
        if (!d.exists()) d.mkdirs();
        return new File(d, platId + ".json");
    }

    public static List<Game> loadCached(Context c, String platId) {
        List<Game> out = new ArrayList<>();
        File f = cacheFile(c, platId);
        if (!f.exists()) return out;
        try (FileInputStream in = new FileInputStream(f)) {
            byte[] buf = new byte[(int) f.length()];
            int n = in.read(buf);
            if (n <= 0) return out;
            JSONArray arr = new JSONArray(new String(buf, 0, n, StandardCharsets.UTF_8));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Game g = new Game();
                g.path = o.optString("path", "");
                g.peanutsUri = o.optString("peanuts", "");
                g.fileName = o.optString("file", "");
                g.title = o.optString("title", g.fileName);
                g.desc = o.optString("desc", "");
                g.year = o.optString("year", "");
                g.genre = o.optString("genre", "");
                g.dev = o.optString("dev", "");
                g.coverPath = o.optString("cover", "");
                g.screenshotPath = o.optString("ss", "");
                g.marqueePath = o.optString("marquee", "");
                if (!g.path.isEmpty()) out.add(g);
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    public static void saveCached(Context c, String platId, List<Game> games) {
        try {
            JSONArray arr = new JSONArray();
            for (Game g : games) {
                JSONObject o = new JSONObject();
                o.put("path", g.path);
                if (g.peanutsUri != null && !g.peanutsUri.isEmpty()) o.put("peanuts", g.peanutsUri);
                o.put("file", g.fileName);
                o.put("title", g.title);
                o.put("desc", g.desc);
                o.put("year", g.year);
                o.put("genre", g.genre);
                o.put("dev", g.dev);
                o.put("cover", g.coverPath);
                if (g.screenshotPath != null && !g.screenshotPath.isEmpty()) o.put("ss", g.screenshotPath);
                if (g.marqueePath != null && !g.marqueePath.isEmpty()) o.put("marquee", g.marqueePath);
                arr.put(o);
            }
            File f = cacheFile(c, platId);
            try (FileOutputStream out = new FileOutputStream(f)) {
                out.write(arr.toString().getBytes(StandardCharsets.UTF_8));
            }
        } catch (Throwable ignored) {
        }
    }

    /** Escaneia todas as pastas configuradas da plataforma (interno e/ou microSD) + jogos buildados no Peanuts Native. */
    public static List<Game> scan(Context c, Platforms.Spec spec) {
        List<String> dirs = foldersFor(c, spec.id);
        boolean isSwitch = "switch".equals(spec.id);
        if (dirs.isEmpty() && !isSwitch) {
            saveCached(c, spec.id, Collections.emptyList());
            return new ArrayList<>();
        }

        Map<String, Game> prev = new HashMap<>();
        for (Game g : loadCached(c, spec.id)) prev.put(g.path, g);

        List<File> found = new ArrayList<>();
        Map<File, File> fileRootMap = new HashMap<>();
        int maxDepth = isSwitch ? 3 : 2;
        for (String dirPath : dirs) {
            File root = new File(dirPath);
            if (!root.exists() || !root.isDirectory()) continue;
            int before = found.size();
            collect(root, spec, 0, maxDepth, found);
            for (int i = before; i < found.size(); i++) {
                fileRootMap.put(found.get(i), root);
            }
        }

        // Se houver .cue ou .m3u na mesma pasta, oculta os .bin/.img para nao duplicar faixas
        Set<File> dirsWithCue = new HashSet<>();
        for (File f : found) {
            String low = f.getName().toLowerCase(Locale.ROOT);
            if (low.endsWith(".cue") || low.endsWith(".m3u")) dirsWithCue.add(f.getParentFile());
        }

        Set<String> seenPaths = new HashSet<>();
        List<Game> result = new ArrayList<>();
        for (File f : found) {
            String abs = f.getAbsolutePath();
            if (!seenPaths.add(abs)) continue;
            String low = f.getName().toLowerCase(Locale.ROOT);
            if ((low.endsWith(".bin") || low.endsWith(".img")) && dirsWithCue.contains(f.getParentFile())) {
                continue;
            }
            Game g = prev.get(abs);
            if (g == null) {
                g = new Game();
                g.path = abs;
                g.fileName = f.getName();
                g.title = smartTitle(f, g);
            }
            if (g.coverPath.isEmpty() || !new File(g.coverPath).exists()) {
                g.coverPath = findLocalCover(fileRootMap.get(f), f);
            }
            result.add(g);
        }

        if (isSwitch) {
            scanPeanutsBuilt(c, dirs, prev, seenPaths, result);
        }

        // Remove duplicados (ex.: ROM original + build do Peanuts, ou mesma ROM em SD e Interno)
        result = deduplicate(result, isSwitch);

        Collections.sort(result, (x, y) -> x.title.compareToIgnoreCase(y.title));
        saveCached(c, spec.id, result);
        return result;
    }

    private static final Pattern TID_PAT = Pattern.compile("(0[14]00[0-9A-Fa-f]{12})");

    private static String extractTitleId(Game g) {
        if (g.peanutsUri != null && !g.peanutsUri.isEmpty()) {
            Matcher m = TID_PAT.matcher(g.peanutsUri);
            if (m.find()) return m.group(1).toUpperCase(Locale.ROOT);
        }
        if (g.path != null) {
            Matcher m = TID_PAT.matcher(g.path);
            if (m.find()) return m.group(1).toUpperCase(Locale.ROOT);
        }
        if (g.fileName != null) {
            Matcher m = TID_PAT.matcher(g.fileName);
            if (m.find()) return m.group(1).toUpperCase(Locale.ROOT);
        }
        return null;
    }

    private static String normTitle(String s) {
        if (s == null) return "";
        String t = TAGS.matcher(s).replaceAll(" ");
        t = Normalizer.normalize(t, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", " ")
                .trim();
        return t;
    }

    /** Mescla entradas duplicadas preservando capa/sinopse e o link peanuts:// quando existir. */
    private static List<Game> deduplicate(List<Game> list, boolean isSwitch) {
        List<Game> out = new ArrayList<>();
        for (Game g : list) {
            // Limpa sufixo antigo [Peanuts] se veio do cache anterior
            if (g.title != null && g.title.endsWith(" [Peanuts]")) {
                g.title = g.title.substring(0, g.title.length() - " [Peanuts]".length()).trim();
            }
            if (g.path != null && g.path.startsWith("peanuts://") && (g.peanutsUri == null || g.peanutsUri.isEmpty())) {
                g.peanutsUri = g.path;
            }
            // Ignora arquivos de Update/DLC de Switch na lista principal
            if (isSwitch && g.path != null && !g.path.startsWith("peanuts://")) {
                String low = g.fileName.toLowerCase(Locale.ROOT);
                if (low.contains("[upd]") || low.contains("[dlc]") || low.contains("update")) {
                    String tid = extractTitleId(g);
                    if (tid == null || !tid.endsWith("000")) continue;
                }
            }

            String gTid = isSwitch ? extractTitleId(g) : null;
            String gNorm = normTitle(g.title);

            Game match = null;
            for (Game existing : out) {
                String eTid = isSwitch ? extractTitleId(existing) : null;
                if (gTid != null && gTid.equals(eTid)) {
                    match = existing;
                    break;
                }
                String eNorm = normTitle(existing.title);
                if (!gNorm.isEmpty() && gNorm.equals(eNorm)) {
                    match = existing;
                    break;
                }
                // Switch: se um for Peanuts e o outro ROM com nome curto/longo (ex.: "Xenoblade Chronicles X" vs "... Definitive Edition")
                if (isSwitch && !gNorm.isEmpty() && !eNorm.isEmpty()
                        && (gNorm.startsWith(eNorm + " ") || eNorm.startsWith(gNorm + " "))) {
                    boolean onePeanuts = (g.peanutsUri != null && !g.peanutsUri.isEmpty())
                            != (existing.peanutsUri != null && !existing.peanutsUri.isEmpty());
                    if (onePeanuts) {
                        match = existing;
                        break;
                    }
                }
            }

            if (match == null) {
                out.add(g);
            } else {
                // Mescla: preserva caminho real da ROM + peanutsUri + capa/metadados
                if ((match.peanutsUri == null || match.peanutsUri.isEmpty())
                        && g.peanutsUri != null && !g.peanutsUri.isEmpty()) {
                    match.peanutsUri = g.peanutsUri;
                }
                if (match.path != null && match.path.startsWith("peanuts://")
                        && g.path != null && !g.path.startsWith("peanuts://")) {
                    match.path = g.path;
                    match.fileName = g.fileName;
                }
                if (match.coverPath.isEmpty() && !g.coverPath.isEmpty()) match.coverPath = g.coverPath;
                if (match.screenshotPath.isEmpty() && !g.screenshotPath.isEmpty()) match.screenshotPath = g.screenshotPath;
                if (match.marqueePath.isEmpty() && !g.marqueePath.isEmpty()) match.marqueePath = g.marqueePath;
                if (match.desc.isEmpty() && !g.desc.isEmpty()) match.desc = g.desc;
                if (match.year.isEmpty() && !g.year.isEmpty()) match.year = g.year;
                if (match.genre.isEmpty() && !g.genre.isEmpty()) match.genre = g.genre;
                if (match.dev.isEmpty() && !g.dev.isEmpty()) match.dev = g.dev;
                // Prefere o titulo mais bonito (ex.: oficial do Peanuts sobre nome cru do arquivo)
                if (g.title != null && g.title.length() > match.title.length()
                        && !g.title.matches("[0-9A-Fa-f]{16}")) {
                    match.title = g.title;
                }
            }
        }
        return out;
    }

    private static String smartTitle(File f, Game g) {
        String clean = g.cleanName();
        String low = clean.toLowerCase(Locale.ROOT);
        if (f.getName().toLowerCase(Locale.ROOT).endsWith(".nup")
                && (low.equals("base") || low.equals("game") || clean.matches("[0-9A-Fa-f]{16}"))) {
            File parent = f.getParentFile();
            if (parent != null) {
                String pn = parent.getName();
                String plow = pn.toLowerCase(Locale.ROOT);
                if (!plow.equals("switch") && !plow.equals("nsw") && !plow.equals("peanuts")
                        && !plow.equals("peanutsnative") && !plow.equals("games") && !plow.equals("roms")) {
                    return TAGS.matcher(pn).replaceAll("").trim();
                }
            }
            if (clean.matches("[0-9A-Fa-f]{16}")) {
                String resolved = resolvePeanutsTitle(clean.toUpperCase(Locale.ROOT));
                if (resolved != null) return resolved;
            }
        }
        return clean;
    }

    /** Detecta jogos ja buildados no Peanuts Native (Android/data/<pkg>/files/packs/<TITLE_ID>/pack.tsv). */
    private static void scanPeanutsBuilt(Context c, List<String> switchDirs, Map<String, Game> prev,
                                         Set<String> seenPaths, List<Game> result) {
        String[] pkgs = {"dev.nxnative.android.peanuts", "dev.bananative.android", "dev.nxnative.android"};
        String activePkg = null;
        for (String p : pkgs) {
            if (Platforms.isInstalled(c, p)) {
                activePkg = p;
                break;
            }
        }
        if (activePkg == null) return;

        Set<String> builtIds = new HashSet<>();
        // 1) Le packs/<TITLE_ID>/pack.tsv na pasta interna do Peanuts via Shizuku
        if (Sh.ready()) {
            String base = "/storage/emulated/0/Android/data/" + activePkg + "/files/packs";
            Sh.Result r = Sh.execSync("ls -1 " + base + " 2>/dev/null");
            if (r.ok() && !r.out.isEmpty()) {
                for (String line : r.out.split("\n")) {
                    String id = line.trim().toUpperCase(Locale.ROOT);
                    if (id.matches("0[14]00[0-9A-F]{12}")) builtIds.add(id);
                }
            }
        }
        // 2) Tambem verifica pastas customizadas de build (<dir>/<TITLE_ID>/pack/pack.tsv ou <TITLE_ID>-work)
        for (String dirPath : switchDirs) {
            File root = new File(dirPath);
            File[] sub = root.listFiles();
            if (sub == null) continue;
            for (File f : sub) {
                if (!f.isDirectory()) continue;
                String name = f.getName().toUpperCase(Locale.ROOT);
                if (name.matches("0[14]00[0-9A-F]{12}") && new File(f, "pack/pack.tsv").isFile()) {
                    builtIds.add(name);
                } else if (name.endsWith("-WORK") && name.length() == 21) {
                    String id = name.substring(0, 16);
                    if (id.matches("0[14]00[0-9A-F]{12}")) builtIds.add(id);
                }
            }
        }

        for (String tid : builtIds) {
            String key = "peanuts://" + activePkg + "/" + tid;
            if (!seenPaths.add(key)) continue;
            Game g = prev.get(key);
            if (g == null) {
                g = new Game();
                g.path = key;
                g.peanutsUri = key;
                g.fileName = tid + ".nup";
                String name = resolvePeanutsTitle(tid);
                g.title = name != null ? name : tid;
            } else {
                g.peanutsUri = key;
                if (g.title.startsWith(tid)) {
                    String name = resolvePeanutsTitle(tid);
                    if (name != null) g.title = name;
                }
            }
            result.add(g);
        }
    }

    /** Busca o nome oficial do jogo pelo Title ID no repositorio do Peanuts Native. */
    private static String resolvePeanutsTitle(String titleId) {
        try {
            java.net.HttpURLConnection conn = (java.net.HttpURLConnection) new java.net.URL(
                    "https://raw.githubusercontent.com/igawa6/peanuts-native/main/dm/games/" + titleId + "/README.md")
                    .openConnection();
            conn.setConnectTimeout(6000);
            conn.setReadTimeout(6000);
            conn.setRequestProperty("User-Agent", "ThorMacroLauncher/1.0");
            if (conn.getResponseCode() != 200) {
                conn.disconnect();
                return null;
            }
            try (java.io.BufferedReader br = new java.io.BufferedReader(
                    new java.io.InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) {
                    line = line.trim();
                    if (line.startsWith("# ")) {
                        String t = line.substring(2).trim();
                        int paren = t.indexOf("(`");
                        if (paren > 0) t = t.substring(0, paren).trim();
                        if (!t.isEmpty()) return t;
                    }
                }
            } finally {
                conn.disconnect();
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static void collect(File dir, Platforms.Spec spec, int depth, int maxDepth, List<File> out) {
        if (depth > maxDepth) return;
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File f : files) {
            String name = f.getName();
            if (name.startsWith(".")) continue;
            if (f.isDirectory()) {
                String low = name.toLowerCase(Locale.ROOT);
                if (low.equals("media") || low.equals("images") || low.equals("boxart") || low.equals("covers")) {
                    continue;
                }
                collect(f, spec, depth + 1, maxDepth, out);
            } else if (f.isFile() && spec.matchesExt(name)) {
                out.add(f);
            }
        }
    }

    private static String findLocalCover(File platRoot, File rom) {
        String name = rom.getName();
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        File[] dirs = {
                rom.getParentFile(),
                new File(platRoot, "images"),
                new File(platRoot, "boxart"),
                new File(platRoot, "covers"),
                new File(new File(platRoot, "media"), "covers"),
                new File(new File(platRoot, "media"), "box2d")
        };
        String[] exts = {".png", ".jpg", ".jpeg", ".webp"};
        for (File d : dirs) {
            if (d == null || !d.isDirectory()) continue;
            for (String e : exts) {
                File cand = new File(d, base + e);
                if (cand.isFile()) return cand.getAbsolutePath();
            }
        }
        return "";
    }

    /** Auto-detecta subpastas de ROMs dentro de uma pasta raiz (ex.: /storage/.../ROMs). */
    public static int autoDetectFromRoot(Context c, File rootDir) {
        File[] sub = rootDir.listFiles();
        if (sub == null) return 0;
        Set<String> enabled = enabledPlatformIds(c);
        int matched = 0;
        for (File d : sub) {
            if (!d.isDirectory()) continue;
            String low = d.getName().toLowerCase(Locale.ROOT).trim();
            for (Platforms.Spec spec : Platforms.ALL) {
                for (String hint : spec.folderHints) {
                    if (low.equals(hint)) {
                        addFolderFor(c, spec.id, d.getAbsolutePath());
                        enabled.add(spec.id);
                        matched++;
                        break;
                    }
                }
            }
        }
        setEnabledPlatformIds(c, enabled);
        return matched;
    }
}
