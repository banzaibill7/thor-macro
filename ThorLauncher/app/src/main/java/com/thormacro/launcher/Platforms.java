package com.thormacro.launcher;

import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Catalogo completo de plataformas de emulacao, extensoes, IDs do ScreenScraper/Libretro e emuladores. */
public final class Platforms {
    private Platforms() {}

    public static final class EmuPreset {
        public final String id;
        public final String name;
        public final String pkg;
        public final String activity;
        public final String core;   // apenas para RetroArch (ex.: "mgba_libretro_android.so")
        public final String kind;   // "retroarch", "view", "dolphin", "duckstation", "nethersx2", "citra", "melonds", "drastic", "m64plus"

        EmuPreset(String id, String name, String pkg, String activity, String core, String kind) {
            this.id = id;
            this.name = name;
            this.pkg = pkg;
            this.activity = activity;
            this.core = core;
            this.kind = kind;
        }
    }

    public static final class Spec {
        public final String id;
        public final String name;
        public final String badge;        // texto curto pixelado (ex.: "GBA", "PS2", "SNES")
        public final int ssId;            // ScreenScraper systemeid
        public final String libretroName; // nome da pasta em thumbnails.libretro.com
        public final String[] exts;
        public final String[] folderHints;
        public final EmuPreset[] emulators;

        Spec(String id, String name, String badge, int ssId, String libretroName,
             String[] exts, String[] folderHints, EmuPreset[] emulators) {
            this.id = id;
            this.name = name;
            this.badge = badge;
            this.ssId = ssId;
            this.libretroName = libretroName;
            this.exts = exts;
            this.folderHints = folderHints;
            this.emulators = emulators;
        }

        public boolean matchesExt(String fileName) {
            String low = fileName.toLowerCase(Locale.ROOT);
            for (String e : exts) {
                if (low.endsWith("." + e)) return true;
            }
            return false;
        }
    }

    private static EmuPreset ra64(String id, String label, String core) {
        return new EmuPreset(id, "RetroArch 64 (" + label + ")", "com.retroarch.aarch64",
                "com.retroarch.browser.retroactivity.RetroActivityFuture", core, "retroarch");
    }

    private static EmuPreset ra(String id, String label, String core) {
        return new EmuPreset(id, "RetroArch (" + label + ")", "com.retroarch",
                "com.retroarch.browser.retroactivity.RetroActivityFuture", core, "retroarch");
    }

    private static EmuPreset view(String id, String name, String pkg, String act) {
        return new EmuPreset(id, name, pkg, act, null, "view");
    }

    public static final List<Spec> ALL = Arrays.asList(
            new Spec("gb", "Game Boy", "GB", 9, "Nintendo - Game Boy",
                    new String[]{"gb", "zip", "7z"}, new String[]{"gb", "gameboy"},
                    new EmuPreset[]{
                            ra64("ra64_gambatte", "Gambatte", "gambatte_libretro_android.so"),
                            ra("ra_gambatte", "Gambatte", "gambatte_libretro_android.so"),
                            ra64("ra64_mgba_gb", "mGBA", "mgba_libretro_android.so"),
                            view("pizzaboy_gb", "Pizza Boy C", "it.dbtecno.pizzaboy", null),
                            view("pizzaboy_gb_pro", "Pizza Boy C Pro", "it.dbtecno.pizzaboypro", null),
                            view("myoldboy", "My OldBoy!", "com.fastemulator.gbc", null)
                    }),
            new Spec("gbc", "Game Boy Color", "GBC", 10, "Nintendo - Game Boy Color",
                    new String[]{"gbc", "gb", "zip", "7z"}, new String[]{"gbc", "gameboycolor"},
                    new EmuPreset[]{
                            ra64("ra64_gambatte_gbc", "Gambatte", "gambatte_libretro_android.so"),
                            ra("ra_gambatte_gbc", "Gambatte", "gambatte_libretro_android.so"),
                            ra64("ra64_mgba_gbc", "mGBA", "mgba_libretro_android.so"),
                            view("pizzaboy_gbc", "Pizza Boy C", "it.dbtecno.pizzaboy", null),
                            view("pizzaboy_gbc_pro", "Pizza Boy C Pro", "it.dbtecno.pizzaboypro", null),
                            view("myoldboy_gbc", "My OldBoy!", "com.fastemulator.gbc", null)
                    }),
            new Spec("gba", "Game Boy Advance", "GBA", 12, "Nintendo - Game Boy Advance",
                    new String[]{"gba", "zip", "7z"}, new String[]{"gba", "gameboyadvance"},
                    new EmuPreset[]{
                            ra64("ra64_mgba", "mGBA", "mgba_libretro_android.so"),
                            ra("ra_mgba", "mGBA", "mgba_libretro_android.so"),
                            view("pizzaboy_gba", "Pizza Boy A", "it.dbtecno.pizzaboygba", null),
                            view("pizzaboy_gba_pro", "Pizza Boy A Pro", "it.dbtecno.pizzaboygbapro", null),
                            view("myboy", "My Boy!", "com.fastemulator.gba", null)
                    }),
            new Spec("nes", "NES / Famicom", "NES", 3, "Nintendo - Nintendo Entertainment System",
                    new String[]{"nes", "unf", "fds", "zip", "7z"}, new String[]{"nes", "famicom", "fc"},
                    new EmuPreset[]{
                            ra64("ra64_fceumm", "FCEUmm", "fceumm_libretro_android.so"),
                            ra("ra_fceumm", "FCEUmm", "fceumm_libretro_android.so"),
                            ra64("ra64_nestopia", "Nestopia", "nestopia_libretro_android.so"),
                            view("nesemu", "NES.emu", "com.explusalpha.NesEmu", null)
                    }),
            new Spec("snes", "Super Nintendo", "SNES", 4, "Nintendo - Super Nintendo Entertainment System",
                    new String[]{"sfc", "smc", "fig", "swc", "zip", "7z"}, new String[]{"snes", "sfc", "supernintendo"},
                    new EmuPreset[]{
                            ra64("ra64_snes9x", "Snes9x", "snes9x_libretro_android.so"),
                            ra("ra_snes9x", "Snes9x", "snes9x_libretro_android.so"),
                            ra64("ra64_bsnes", "bsnes", "bsnes_libretro_android.so"),
                            view("snes9xex", "Snes9x EX+", "com.explusalpha.Snes9xPlus", null)
                    }),
            new Spec("n64", "Nintendo 64", "N64", 14, "Nintendo - Nintendo 64",
                    new String[]{"z64", "n64", "v64", "zip", "7z"}, new String[]{"n64", "nintendo64"},
                    new EmuPreset[]{
                            new EmuPreset("m64plus_pro", "M64Plus FZ Pro", "org.mupen64plusae.v3.fzurita.pro",
                                    "paulscode.android.mupen64plusae.SplashActivity", null, "m64plus"),
                            new EmuPreset("m64plus", "M64Plus FZ", "org.mupen64plusae.v3.fzurita",
                                    "paulscode.android.mupen64plusae.SplashActivity", null, "m64plus"),
                            ra64("ra64_mupen", "Mupen64Plus-Next", "mupen64plus_next_gles3_libretro_android.so"),
                            ra("ra_mupen", "Mupen64Plus-Next", "mupen64plus_next_gles3_libretro_android.so")
                    }),
            new Spec("nds", "Nintendo DS", "NDS", 15, "Nintendo - Nintendo DS",
                    new String[]{"nds", "dsi", "zip", "7z"}, new String[]{"nds", "ds", "nintendods"},
                    new EmuPreset[]{
                            new EmuPreset("melonds", "melonDS", "me.magnum.melonds",
                                    "me.magnum.melonds.ui.emulator.EmulatorActivity", null, "melonds"),
                            new EmuPreset("melonds_nightly", "melonDS Nightly", "me.magnum.melonds.nightly",
                                    "me.magnum.melonds.ui.emulator.EmulatorActivity", null, "melonds"),
                            new EmuPreset("drastic", "DraStic", "com.dsemu.drastic",
                                    "com.dsemu.drastic.DraSticActivity", null, "drastic"),
                            ra64("ra64_melonds", "melonDS DS", "melondsds_libretro_android.so")
                    }),
            new Spec("3ds", "Nintendo 3DS", "3DS", 17, "Nintendo - Nintendo 3DS",
                    new String[]{"3ds", "cci", "cxi", "cia", "app"}, new String[]{"3ds", "n3ds", "nintendo3ds"},
                    new EmuPreset[]{
                            new EmuPreset("azahar", "Azahar", "io.github.lime3ds.android",
                                    "org.citra.citra_emu.activities.EmulationActivity", null, "citra"),
                            new EmuPreset("azahar_plus", "AzaharPlus", "org.azahar.azahar_emu",
                                    "org.citra.citra_emu.activities.EmulationActivity", null, "citra"),
                            new EmuPreset("citra", "Citra", "org.citra.citra_emu",
                                    "org.citra.citra_emu.activities.EmulationActivity", null, "citra"),
                            new EmuPreset("citra_mmj", "Citra MMJ", "org.citra.emu",
                                    "org.citra.emu.ui.EmulationActivity", null, "citra")
                    }),
            new Spec("gc", "GameCube", "GC", 13, "Nintendo - GameCube",
                    new String[]{"iso", "gcm", "rvz", "ciso", "gcz", "wia", "chd"}, new String[]{"gc", "gamecube", "ngc"},
                    new EmuPreset[]{
                            new EmuPreset("dolphin", "Dolphin", "org.dolphinemu.dolphinemu",
                                    "org.dolphinemu.dolphinemu.ui.main.MainActivity", null, "dolphin"),
                            new EmuPreset("dolphin_mmjr", "Dolphin MMJR", "org.dolphinemu.mmjr",
                                    "org.dolphinemu.dolphinemu.ui.main.MainActivity", null, "dolphin")
                    }),
            new Spec("wii", "Nintendo Wii", "WII", 16, "Nintendo - Wii",
                    new String[]{"iso", "wbfs", "rvz", "ciso", "gcz", "wia"}, new String[]{"wii"},
                    new EmuPreset[]{
                            new EmuPreset("dolphin_wii", "Dolphin", "org.dolphinemu.dolphinemu",
                                    "org.dolphinemu.dolphinemu.ui.main.MainActivity", null, "dolphin"),
                            new EmuPreset("dolphin_mmjr_wii", "Dolphin MMJR", "org.dolphinemu.mmjr",
                                    "org.dolphinemu.dolphinemu.ui.main.MainActivity", null, "dolphin")
                    }),
            new Spec("switch", "Nintendo Switch", "NSW", 225, "Nintendo - Nintendo Switch",
                    new String[]{"nsp", "xci", "nca"}, new String[]{"switch", "nsw"},
                    new EmuPreset[]{
                            view("eden", "Eden", "dev.eden.eden_emulator", "org.yuzu.yuzu_emu.activities.EmulationActivity"),
                            view("citron", "Citron", "org.citron.citron_emu", "org.citron.citron_emu.activities.EmulationActivity"),
                            view("sudachi", "Sudachi", "org.sudachi.sudachi_emu.ea", "org.sudachi.sudachi_emu.activities.EmulationActivity"),
                            view("sudachi2", "Sudachi", "org.sudachi.sudachi_emu", "org.sudachi.sudachi_emu.activities.EmulationActivity"),
                            view("yuzu", "Yuzu", "org.yuzu.yuzu_emu", "org.yuzu.yuzu_emu.activities.EmulationActivity")
                    }),
            new Spec("psx", "PlayStation 1", "PS1", 57, "Sony - PlayStation",
                    new String[]{"chd", "cue", "bin", "pbp", "m3u", "iso", "img"}, new String[]{"psx", "ps1", "ps", "playstation"},
                    new EmuPreset[]{
                            new EmuPreset("duckstation", "DuckStation", "com.github.stenzek.duckstation",
                                    "com.github.stenzek.duckstation.EmulationActivity", null, "duckstation"),
                            ra64("ra64_swanstation", "SwanStation", "swanstation_libretro_android.so"),
                            ra("ra_swanstation", "SwanStation", "swanstation_libretro_android.so"),
                            ra64("ra64_pcsx", "PCSX ReARMed", "pcsx_rearmed_libretro_android.so")
                    }),
            new Spec("ps2", "PlayStation 2", "PS2", 58, "Sony - PlayStation 2",
                    new String[]{"chd", "iso", "cso", "gz", "bin"}, new String[]{"ps2", "playstation2"},
                    new EmuPreset[]{
                            new EmuPreset("nethersx2", "NetherSX2 / AetherSX2", "xyz.aethersx2.android",
                                    "xyz.aethersx2.android.EmulationActivity", null, "nethersx2")
                    }),
            new Spec("psp", "PlayStation Portable", "PSP", 61, "Sony - PlayStation Portable",
                    new String[]{"iso", "cso", "chd", "pbp"}, new String[]{"psp"},
                    new EmuPreset[]{
                            view("ppsspp_gold", "PPSSPP Gold", "org.ppsspp.ppssppgold", "org.ppsspp.ppsspp.PpssppActivity"),
                            view("ppsspp", "PPSSPP", "org.ppsspp.ppsspp", "org.ppsspp.ppsspp.PpssppActivity"),
                            ra64("ra64_ppsspp", "PPSSPP", "ppsspp_libretro_android.so")
                    }),
            new Spec("md", "Mega Drive / Genesis", "MD", 1, "Sega - Mega Drive - Genesis",
                    new String[]{"md", "gen", "bin", "smd", "zip", "7z"}, new String[]{"megadrive", "md", "genesis"},
                    new EmuPreset[]{
                            ra64("ra64_genplus", "Genesis Plus GX", "genesis_plus_gx_libretro_android.so"),
                            ra("ra_genplus", "Genesis Plus GX", "genesis_plus_gx_libretro_android.so"),
                            view("mdemu", "MD.emu", "com.explusalpha.MdEmu", null)
                    }),
            new Spec("sms", "Master System", "SMS", 2, "Sega - Master System - Mark III",
                    new String[]{"sms", "zip", "7z"}, new String[]{"mastersystem", "sms"},
                    new EmuPreset[]{
                            ra64("ra64_sms", "Genesis Plus GX", "genesis_plus_gx_libretro_android.so"),
                            ra("ra_sms", "Genesis Plus GX", "genesis_plus_gx_libretro_android.so")
                    }),
            new Spec("gg", "Game Gear", "GG", 21, "Sega - Game Gear",
                    new String[]{"gg", "zip", "7z"}, new String[]{"gamegear", "gg"},
                    new EmuPreset[]{
                            ra64("ra64_gg", "Genesis Plus GX", "genesis_plus_gx_libretro_android.so"),
                            ra("ra_gg", "Genesis Plus GX", "genesis_plus_gx_libretro_android.so")
                    }),
            new Spec("saturn", "Sega Saturn", "SAT", 22, "Sega - Saturn",
                    new String[]{"chd", "cue", "iso", "mds", "m3u"}, new String[]{"saturn"},
                    new EmuPreset[]{
                            view("yabasanshiro_pro", "Yaba Sanshiro 2 Pro", "org.devmiyax.yabasanshioro2.pro", null),
                            view("yabasanshiro", "Yaba Sanshiro 2", "org.devmiyax.yabasanshioro2", null),
                            ra64("ra64_saturn", "YabaSanshiro", "yabasanshiro_libretro_android.so")
                    }),
            new Spec("dc", "Dreamcast", "DC", 23, "Sega - Dreamcast",
                    new String[]{"chd", "cdi", "gdi", "m3u"}, new String[]{"dreamcast", "dc"},
                    new EmuPreset[]{
                            view("flycast", "Flycast", "com.flycast.emulator", "com.flycast.emulator.MainActivity"),
                            view("redream", "Redream", "io.recompiled.redream", "io.recompiled.redream.MainActivity"),
                            ra64("ra64_flycast", "Flycast", "flycast_libretro_android.so")
                    }),
            new Spec("pce", "PC Engine / TurboGrafx", "PCE", 31, "NEC - PC Engine - TurboGrafx 16",
                    new String[]{"pce", "chd", "cue", "zip", "7z"}, new String[]{"pcengine", "pce", "tg16"},
                    new EmuPreset[]{
                            ra64("ra64_pce", "Beetle PCE", "mednafen_pce_fast_libretro_android.so"),
                            ra("ra_pce", "Beetle PCE", "mednafen_pce_fast_libretro_android.so")
                    }),
            new Spec("neogeo", "Neo Geo", "NEO", 142, "SNK - Neo Geo",
                    new String[]{"zip", "7z"}, new String[]{"neogeo"},
                    new EmuPreset[]{
                            ra64("ra64_fbneo_ng", "FBNeo", "fbneo_libretro_android.so"),
                            ra("ra_fbneo_ng", "FBNeo", "fbneo_libretro_android.so")
                    }),
            new Spec("arcade", "Arcade (FBNeo / MAME)", "ARC", 75, "MAME",
                    new String[]{"zip", "7z"}, new String[]{"arcade", "fbneo", "fba", "mame"},
                    new EmuPreset[]{
                            ra64("ra64_fbneo", "FBNeo", "fbneo_libretro_android.so"),
                            ra64("ra64_mame", "MAME Current", "mamearcade_libretro_android.so"),
                            ra("ra_fbneo", "FBNeo", "fbneo_libretro_android.so")
                    })
    );

    private static final Map<String, Spec> BY_ID = new HashMap<>();
    private static final Map<String, Bitmap> BADGE_CACHE = new HashMap<>();

    static {
        for (Spec s : ALL) BY_ID.put(s.id, s);
    }

    public static Spec byId(String id) {
        return BY_ID.get(id);
    }

    public static boolean isInstalled(Context c, String pkg) {
        try {
            c.getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    /** Retorna os emuladores instalados para esta plataforma (ou todos se nenhum estiver instalado). */
    public static List<EmuPreset> availableEmulators(Context c, Spec spec) {
        List<EmuPreset> installed = new ArrayList<>();
        for (EmuPreset e : spec.emulators) {
            if (isInstalled(c, e.pkg)) installed.add(e);
        }
        return installed;
    }

    public static EmuPreset resolveEmulator(Context c, Spec spec) {
        String saved = Prefs.getString(c, "plat_emu_" + spec.id, null);
        if (saved != null) {
            for (EmuPreset e : spec.emulators) {
                if (saved.equals(e.id) && isInstalled(c, e.pkg)) return e;
            }
        }
        List<EmuPreset> avail = availableEmulators(c, spec);
        return avail.isEmpty() ? null : avail.get(0);
    }

    /** Gera um emblema pixelado estilo cartucho Game Boy para o carrossel de plataformas. */
    public static synchronized Bitmap badgeBitmap(Context c, Spec spec) {
        Bitmap cached = BADGE_CACHE.get(spec.id);
        if (cached != null && !cached.isRecycled()) return cached;

        int w = 160;
        int h = 160;
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bmp);
        Paint p = new Paint();
        p.setAntiAlias(false);

        // Corpo de cartucho Game Boy pixelado
        p.setColor(Ui.C0);
        cv.drawRect(18, 10, 142, 150, p);
        cv.drawRect(10, 18, 150, 142, p);

        p.setColor(Ui.C1);
        cv.drawRect(22, 14, 138, 146, p);
        cv.drawRect(14, 22, 146, 138, p);

        // Ranhuras superiores do cartucho
        p.setColor(Ui.C0);
        cv.drawRect(28, 22, 132, 28, p);
        cv.drawRect(28, 34, 132, 40, p);

        // Etiqueta clara no centro
        p.setColor(Ui.C3);
        cv.drawRect(24, 48, 136, 126, p);
        p.setColor(Ui.C0);
        cv.drawRect(24, 48, 136, 52, p);
        cv.drawRect(24, 122, 136, 126, p);

        // Seta pixelada embaixo
        cv.drawRect(72, 132, 88, 136, p);
        cv.drawRect(76, 136, 84, 140, p);

        // Sigla da plataforma em fonte pixel
        Paint tp = new Paint();
        tp.setAntiAlias(false);
        tp.setColor(Ui.C0);
        tp.setTypeface(Ui.font != null ? Ui.font : Typeface.MONOSPACE);
        tp.setTextAlign(Paint.Align.CENTER);
        tp.setTextSize(spec.badge.length() <= 3 ? 28f : 22f);
        Paint.FontMetrics fm = tp.getFontMetrics();
        float cy = 88f - (fm.ascent + fm.descent) * 0.5f;
        cv.drawText(spec.badge, 80f, cy, tp);

        BADGE_CACHE.put(spec.id, bmp);
        return bmp;
    }
}
