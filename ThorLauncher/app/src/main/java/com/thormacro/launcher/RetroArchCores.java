package com.thormacro.launcher;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Descobre os nucleos (cores .so) instalados no RetroArch (64-bit, padrao e 32-bit).
 * Usa 3 metodos em ordem:
 * 1) Broadcast oficial do RetroArch (com.retroarch.QUERY_INSTALLED_CORES)
 * 2) Leitura direta / Shizuku nas pastas de cores
 * 3) Fallback com o catalogo completo de nucleos por console (para RetroArch <= 1.22)
 */
public final class RetroArchCores {
    private static final String QUERY = "com.retroarch.QUERY_INSTALLED_CORES";
    private static final String RESULT = "com.retroarch.INSTALLED_CORES_RESULT";
    private static final String EXTRA_CORES = "CORES";
    private static final String ACTIVITY = "com.retroarch.browser.retroactivity.RetroActivityFuture";

    private static final String[][] RA_PKGS = {
            {"com.retroarch.aarch64", "RetroArch 64"},
            {"com.retroarch", "RetroArch"},
            {"com.retroarch.ra32", "RetroArch 32"}
    };

    private static final Map<String, String[]> PLATFORM_CORES = new HashMap<>();
    private static final Map<String, String> CORE_LABELS = new HashMap<>();

    static {
        put("gb", "gambatte", "sameboy", "mgba", "gearboy", "tgbdual", "mesen");
        put("gbc", "gambatte", "sameboy", "mgba", "gearboy", "tgbdual", "mesen");
        put("gba", "mgba", "gpsp", "vbam", "vba_next", "meteor");
        put("nds", "melondsds", "melonds", "desmume", "desmume2015");
        put("3ds", "citra", "citra2018", "citra_canary");
        put("nes", "fceumm", "nestopia", "mesen", "quicknes");
        put("snes", "snes9x", "snes9x2010", "snes9x2005", "bsnes", "bsnes_hd_beta", "mesen-s", "mednafen_snes");
        put("n64", "mupen64plus_next_gles3", "mupen64plus_next_gles2", "mupen64plus_next", "parallel_n64");
        put("gc", "dolphin");
        put("wii", "dolphin");
        put("psp", "ppsspp");
        put("psx", "swanstation", "pcsx_rearmed", "mednafen_psx_hw", "mednafen_psx");
        put("ps2", "play", "pcsx2", "lrps2");
        put("gg", "genesis_plus_gx", "genesis_plus_gx_wide", "gearsystem", "picodrive", "smsplus");
        put("sms", "genesis_plus_gx", "gearsystem", "picodrive", "smsplus");
        put("md", "genesis_plus_gx", "genesis_plus_gx_wide", "picodrive", "blastem");
        put("saturn", "yabasanshiro", "mednafen_saturn", "kronos", "yabause");
        put("dc", "flycast");
        put("pce", "mednafen_pce_fast", "mednafen_pce", "mednafen_supergrafx");
        put("neogeo", "fbneo", "fbalpha2012_neogeo", "fbalpha2012", "mame");
        put("arcade", "fbneo", "mame", "mame2003_plus", "mame2003", "mame2010", "fbalpha2012");

        CORE_LABELS.put("gambatte", "Gambatte");
        CORE_LABELS.put("sameboy", "SameBoy");
        CORE_LABELS.put("mgba", "mGBA");
        CORE_LABELS.put("gearboy", "Gearboy");
        CORE_LABELS.put("tgbdual", "TGB Dual");
        CORE_LABELS.put("gpsp", "gpSP");
        CORE_LABELS.put("vbam", "VBA-M");
        CORE_LABELS.put("vba_next", "VBA Next");
        CORE_LABELS.put("melondsds", "melonDS DS");
        CORE_LABELS.put("melonds", "melonDS");
        CORE_LABELS.put("desmume", "DeSmuME");
        CORE_LABELS.put("desmume2015", "DeSmuME 2015");
        CORE_LABELS.put("citra", "Citra");
        CORE_LABELS.put("fceumm", "FCEUmm");
        CORE_LABELS.put("nestopia", "Nestopia");
        CORE_LABELS.put("mesen", "Mesen");
        CORE_LABELS.put("quicknes", "QuickNES");
        CORE_LABELS.put("snes9x", "Snes9x");
        CORE_LABELS.put("snes9x2010", "Snes9x 2010");
        CORE_LABELS.put("snes9x2005", "Snes9x 2005");
        CORE_LABELS.put("bsnes", "bsnes");
        CORE_LABELS.put("bsnes_hd_beta", "bsnes HD");
        CORE_LABELS.put("mesen-s", "Mesen-S");
        CORE_LABELS.put("mupen64plus_next_gles3", "Mupen64Plus-Next GLES3");
        CORE_LABELS.put("mupen64plus_next_gles2", "Mupen64Plus-Next GLES2");
        CORE_LABELS.put("mupen64plus_next", "Mupen64Plus-Next");
        CORE_LABELS.put("parallel_n64", "ParaLLEl N64");
        CORE_LABELS.put("dolphin", "Dolphin");
        CORE_LABELS.put("ppsspp", "PPSSPP");
        CORE_LABELS.put("swanstation", "SwanStation");
        CORE_LABELS.put("pcsx_rearmed", "PCSX ReARMed");
        CORE_LABELS.put("mednafen_psx_hw", "Beetle PSX HW");
        CORE_LABELS.put("mednafen_psx", "Beetle PSX");
        CORE_LABELS.put("play", "Play!");
        CORE_LABELS.put("pcsx2", "PCSX2");
        CORE_LABELS.put("lrps2", "LRPS2");
        CORE_LABELS.put("genesis_plus_gx", "Genesis Plus GX");
        CORE_LABELS.put("genesis_plus_gx_wide", "Genesis Plus GX Wide");
        CORE_LABELS.put("gearsystem", "Gearsystem");
        CORE_LABELS.put("picodrive", "PicoDrive");
        CORE_LABELS.put("blastem", "BlastEm");
        CORE_LABELS.put("yabasanshiro", "YabaSanshiro");
        CORE_LABELS.put("mednafen_saturn", "Beetle Saturn");
        CORE_LABELS.put("kronos", "Kronos");
        CORE_LABELS.put("flycast", "Flycast");
        CORE_LABELS.put("mednafen_pce_fast", "Beetle PCE Fast");
        CORE_LABELS.put("mednafen_pce", "Beetle PCE");
        CORE_LABELS.put("mednafen_supergrafx", "Beetle SuperGrafx");
        CORE_LABELS.put("fbneo", "FBNeo");
        CORE_LABELS.put("mame", "MAME Current");
        CORE_LABELS.put("mame2003_plus", "MAME 2003-Plus");
        CORE_LABELS.put("mame2003", "MAME 2003");
        CORE_LABELS.put("mame2010", "MAME 2010");
        CORE_LABELS.put("fbalpha2012", "FB Alpha 2012");
        CORE_LABELS.put("fbalpha2012_neogeo", "FB Alpha NeoGeo");
    }

    private static void put(String platId, String... cores) {
        PLATFORM_CORES.put(platId, cores);
    }

    private RetroArchCores() {}

    public static String coreLabel(String filenameOrBase) {
        String base = normalizeBase(filenameOrBase);
        String nice = CORE_LABELS.get(base);
        return nice != null ? nice : base;
    }

    public static String normalizeBase(String name) {
        if (name == null) return "";
        String s = name.trim();
        int slash = s.lastIndexOf('/');
        if (slash >= 0) s = s.substring(slash + 1);
        if (s.endsWith(".so")) s = s.substring(0, s.length() - 3);
        if (s.endsWith("_libretro_android")) s = s.substring(0, s.length() - "_libretro_android".length());
        else if (s.endsWith("_libretro")) s = s.substring(0, s.length() - "_libretro".length());
        return s.toLowerCase(Locale.ROOT);
    }

    public static Platforms.EmuPreset makePreset(String pkg, String raLabel, String coreFile) {
        String id = "ra:" + pkg + ":" + coreFile;
        return new Platforms.EmuPreset(id, raLabel + " (" + coreLabel(coreFile) + ")",
                pkg, ACTIVITY, null, null, coreFile, "retroarch");
    }

    public static Platforms.EmuPreset fromSavedId(Context c, String savedId) {
        if (savedId == null || !savedId.startsWith("ra:")) return null;
        String rest = savedId.substring(3);
        int colon = rest.indexOf(':');
        if (colon <= 0) return null;
        String pkg = rest.substring(0, colon);
        String core = rest.substring(colon + 1);
        if (!Platforms.isInstalled(c, pkg)) return null;
        String raLabel = "RetroArch";
        for (String[] row : RA_PKGS) {
            if (row[0].equals(pkg)) raLabel = row[1];
        }
        return makePreset(pkg, raLabel, core);
    }

    /**
     * Retorna os presets de RetroArch para uma plataforma (chame fora da thread principal!).
     * Se conseguir ler os nucleos instalados no RetroArch, mostra os instalados para o console;
     * caso contrario, mostra todos os nucleos conhecidos para aquele console.
     */
    public static List<Platforms.EmuPreset> presetsFor(Context c, Platforms.Spec spec) {
        String[] wantedBases = PLATFORM_CORES.get(spec.id);
        if (wantedBases == null || wantedBases.length == 0) return Collections.emptyList();

        List<Platforms.EmuPreset> out = new ArrayList<>();
        Set<String> seenIds = new LinkedHashSet<>();

        for (String[] ra : RA_PKGS) {
            String pkg = ra[0];
            String raLabel = ra[1];
            if (!Platforms.isInstalled(c, pkg)) continue;

            Set<String> installed = queryInstalledCores(c, pkg);
            if (installed != null && !installed.isEmpty()) {
                // Mapeia base -> arquivo real instalado (.so)
                Map<String, String> byBase = new LinkedHashMap<>();
                for (String so : installed) {
                    String b = normalizeBase(so);
                    if (!b.isEmpty()) byBase.put(b, so);
                }
                // Primeiro adiciona os nucleos instalados que pertencem a este console
                for (String w : wantedBases) {
                    String match = byBase.get(w);
                    if (match == null) {
                        for (Map.Entry<String, String> e : byBase.entrySet()) {
                            if (e.getKey().startsWith(w)) {
                                match = e.getValue();
                                break;
                            }
                        }
                    }
                    if (match != null) {
                        Platforms.EmuPreset p = makePreset(pkg, raLabel, match);
                        if (seenIds.add(p.id)) out.add(p);
                    }
                }
            } else {
                // RetroArch sem broadcast/leitura direta: mostra todos os nucleos conhecidos pro console
                for (String w : wantedBases) {
                    String coreFile = w + "_libretro_android.so";
                    Platforms.EmuPreset p = makePreset(pkg, raLabel, coreFile);
                    if (seenIds.add(p.id)) out.add(p);
                }
            }
        }
        return out;
    }

    /** Retorna TODOS os nucleos instalados encontrados no RetroArch (qualquer console). */
    public static List<Platforms.EmuPreset> allInstalledCores(Context c) {
        List<Platforms.EmuPreset> out = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (String[] ra : RA_PKGS) {
            String pkg = ra[0];
            String raLabel = ra[1];
            if (!Platforms.isInstalled(c, pkg)) continue;
            Set<String> installed = queryInstalledCores(c, pkg);
            if (installed == null) continue;
            List<String> sorted = new ArrayList<>(installed);
            Collections.sort(sorted, String::compareToIgnoreCase);
            for (String so : sorted) {
                Platforms.EmuPreset p = makePreset(pkg, raLabel, so);
                if (seen.add(p.id)) out.add(p);
            }
        }
        return out;
    }

    /** Tenta descobrir os arquivos *_libretro*.so instalados para um pacote RetroArch. */
    private static Set<String> queryInstalledCores(Context c, String pkg) {
        Set<String> found = new LinkedHashSet<>();

        // 1) Pastas acessiveis diretamente
        try {
            String dataDir = c.getPackageManager().getApplicationInfo(pkg, 0).dataDir;
            scanDir(new File(dataDir, "cores"), found);
        } catch (Throwable ignored) {
        }
        scanDir(new File("/storage/emulated/0/Android/data/" + pkg + "/files/cores"), found);
        scanDir(new File("/storage/emulated/0/RetroArch/cores"), found);

        // 2) Broadcast oficial do RetroArch (com.retroarch.QUERY_INSTALLED_CORES)
        if (found.isEmpty() && hasReceiver(c, pkg)) {
            Set<String> fromBroadcast = queryViaBroadcast(c, pkg);
            if (fromBroadcast != null) found.addAll(fromBroadcast);
        }

        // 3) Via Shizuku (se disponivel, tenta listar cores/downloads)
        if (found.isEmpty() && Sh.ready()) {
            Sh.Result r = Sh.execSync("ls -1 /data/data/" + pkg + "/cores /storage/emulated/0/Android/data/"
                    + pkg + "/files/cores /storage/emulated/0/RetroArch/cores 2>/dev/null");
            if (r.ok() && !r.out.isEmpty()) {
                for (String line : r.out.split("\n")) {
                    String s = line.trim();
                    if (s.endsWith(".so") && s.contains("libretro")) found.add(s);
                }
            }
        }

        return found.isEmpty() ? null : found;
    }

    private static void scanDir(File dir, Set<String> out) {
        if (dir == null || !dir.isDirectory() || !dir.canRead()) return;
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File f : files) {
            String n = f.getName();
            if (f.isFile() && n.endsWith(".so") && n.contains("libretro")) out.add(n);
        }
    }

    private static boolean hasReceiver(Context c, String pkg) {
        try {
            Intent i = new Intent(QUERY).setPackage(pkg);
            PackageManager pm = c.getPackageManager();
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                return !pm.queryBroadcastReceivers(i, PackageManager.ResolveInfoFlags.of(0L)).isEmpty();
            }
            return !pm.queryBroadcastReceivers(i, 0).isEmpty();
        } catch (Throwable t) {
            return false;
        }
    }

    private static Set<String> queryViaBroadcast(Context c, String pkg) {
        final CountDownLatch latch = new CountDownLatch(1);
        final Set<String> answer = new LinkedHashSet<>();
        final boolean[] gotReply = {false};
        HandlerThread ht = new HandlerThread("ra-core-query");
        ht.start();
        Handler h = new Handler(ht.getLooper());

        BroadcastReceiver rx = new BroadcastReceiver() {
            @Override
            public void onReceive(Context ctx, Intent intent) {
                String[] cores = intent.getStringArrayExtra(EXTRA_CORES);
                if (cores != null) {
                    for (String s : cores) {
                        if (s != null && s.endsWith(".so")) answer.add(s);
                    }
                    gotReply[0] = true;
                    latch.countDown();
                }
            }
        };

        try {
            IntentFilter f = new IntentFilter(RESULT);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                c.registerReceiver(rx, f, null, h, Context.RECEIVER_EXPORTED);
            } else {
                c.registerReceiver(rx, f, null, h);
            }
            Intent q = new Intent(QUERY)
                    .setPackage(pkg)
                    .addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES | Intent.FLAG_RECEIVER_FOREGROUND);
            c.sendBroadcast(q);
            latch.await(700, TimeUnit.MILLISECONDS);
        } catch (Throwable ignored) {
        } finally {
            try {
                c.unregisterReceiver(rx);
            } catch (Throwable ignored) {
            }
            ht.quitSafely();
        }
        return gotReply[0] ? answer : null;
    }
}
