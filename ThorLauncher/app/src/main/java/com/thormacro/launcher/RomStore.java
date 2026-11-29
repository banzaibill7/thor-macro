package com.thormacro.launcher;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** Cache e scanner de ROMs + metadados (titulo, sinopse, ano, genero, capa) por plataforma. */
public final class RomStore {
    private static final Pattern TAGS = Pattern.compile("\\s*[\\(\\[][^\\)\\]]*[\\)\\]]");

    private RomStore() {}

    public static final class Game {
        public String path;
        public String fileName;
        public String title;
        public String desc = "";
        public String year = "";
        public String genre = "";
        public String dev = "";
        public String coverPath = "";

        public String cleanName() {
            int dot = fileName.lastIndexOf('.');
            String base = dot > 0 ? fileName.substring(0, dot) : fileName;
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
                g.fileName = o.optString("file", "");
                g.title = o.optString("title", g.fileName);
                g.desc = o.optString("desc", "");
                g.year = o.optString("year", "");
                g.genre = o.optString("genre", "");
                g.dev = o.optString("dev", "");
                g.coverPath = o.optString("cover", "");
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
                o.put("file", g.fileName);
                o.put("title", g.title);
                o.put("desc", g.desc);
                o.put("year", g.year);
                o.put("genre", g.genre);
                o.put("dev", g.dev);
                o.put("cover", g.coverPath);
                arr.put(o);
            }
            File f = cacheFile(c, platId);
            try (FileOutputStream out = new FileOutputStream(f)) {
                out.write(arr.toString().getBytes(StandardCharsets.UTF_8));
            }
        } catch (Throwable ignored) {
        }
    }

    /** Escaneia todas as pastas configuradas da plataforma (interno e/ou microSD). */
    public static List<Game> scan(Context c, Platforms.Spec spec) {
        List<String> dirs = foldersFor(c, spec.id);
        if (dirs.isEmpty()) {
            saveCached(c, spec.id, Collections.emptyList());
            return new ArrayList<>();
        }

        Map<String, Game> prev = new HashMap<>();
        for (Game g : loadCached(c, spec.id)) prev.put(g.path, g);

        List<File> found = new ArrayList<>();
        Map<File, File> fileRootMap = new HashMap<>();
        for (String dirPath : dirs) {
            File root = new File(dirPath);
            if (!root.exists() || !root.isDirectory()) continue;
            int before = found.size();
            collect(root, spec, 0, found);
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
                g.title = g.cleanName();
            }
            if (g.coverPath.isEmpty() || !new File(g.coverPath).exists()) {
                g.coverPath = findLocalCover(fileRootMap.get(f), f);
            }
            result.add(g);
        }
        Collections.sort(result, (x, y) -> x.title.compareToIgnoreCase(y.title));
        saveCached(c, spec.id, result);
        return result;
    }

    private static void collect(File dir, Platforms.Spec spec, int depth, List<File> out) {
        if (depth > 2) return;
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
                collect(f, spec, depth + 1, out);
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
