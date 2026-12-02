package com.thormacro.launcher;

import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Catalogo de 24 plataformas + emuladores Android (referenciado no NeoStation). */
public final class Platforms {
    private Platforms() {}

    public static final class EmuPreset {
        public final String id;
        public final String name;
        public final String pkg;
        public final String activity;
        public final String action;   // null = ACTION_VIEW ou padrao do kind
        public final String extraKey; // chave extra (ex.: "bootPath", "rom_uri", "GamePath", "path")
        public final String core;     // apenas RetroArch (ex.: "mgba_libretro_android.so")
        public final String kind;     // "retroarch", "view", "extra_path", "extra_uri", "nfc", "dolphin", "duckstation", "nethersx2"

        EmuPreset(String id, String name, String pkg, String activity,
                  String action, String extraKey, String core, String kind) {
            this.id = id;
            this.name = name;
            this.pkg = pkg;
            this.activity = activity;
            this.action = action;
            this.extraKey = extraKey;
            this.core = core;
            this.kind = kind;
        }
    }

    public static final class Spec {
        public final String id;
        public final String name;
        public final String badge;
        public final int ssId;
        public final String libretroName;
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
                "com.retroarch.browser.retroactivity.RetroActivityFuture", null, null, core, "retroarch");
    }

    private static EmuPreset ra(String id, String label, String core) {
        return new EmuPreset(id, "RetroArch (" + label + ")", "com.retroarch",
                "com.retroarch.browser.retroactivity.RetroActivityFuture", null, null, core, "retroarch");
    }

    private static EmuPreset view(String id, String name, String pkg, String act) {
        return new EmuPreset(id, name, pkg, act, "android.intent.action.VIEW", null, null, "view");
    }

    private static EmuPreset viewAct(String id, String name, String pkg, String act, String action) {
        return new EmuPreset(id, name, pkg, act, action, null, null, "view");
    }

    private static EmuPreset nfc(String id, String name, String pkg, String act) {
        return new EmuPreset(id, name, pkg, act, "android.nfc.action.TECH_DISCOVERED", null, null, "nfc");
    }

    private static EmuPreset extraPath(String id, String name, String pkg, String act, String action, String key) {
        return new EmuPreset(id, name, pkg, act, action, key, null, "extra_path");
    }

    private static EmuPreset extraUri(String id, String name, String pkg, String act, String action, String key) {
        return new EmuPreset(id, name, pkg, act, action, key, null, "extra_uri");
    }

    // Ordenado por Empresa -> Portateis (por ano) -> Mesa (por ano)
    public static final List<Spec> ALL = Arrays.asList(
            // ===== NINTENDO — PORTATEIS (1989 -> 2017) =====
            new Spec("gb", "Game Boy", "GB", 9, "Nintendo - Game Boy",
                    new String[]{"gb", "zip", "7z"}, new String[]{"gb", "gameboy"},
                    new EmuPreset[]{
                            ra64("ra64_gambatte", "Gambatte", "gambatte_libretro_android.so"),
                            ra("ra_gambatte", "Gambatte", "gambatte_libretro_android.so"),
                            ra64("ra64_mgba_gb", "mGBA", "mgba_libretro_android.so"),
                            extraUri("pizzaboy_gb_pro", "Pizza Boy C Pro", "it.dbtecno.pizzaboypro", "it.dbtecno.pizzaboypro.MainActivity", null, "rom_uri"),
                            extraUri("pizzaboy_gb", "Pizza Boy C", "it.dbtecno.pizzaboy", "it.dbtecno.pizzaboy.MainActivity", null, "rom_uri"),
                            view("myoldboy", "My OldBoy!", "com.fastemulator.gbc", null),
                            view("skyemu_gb", "SkyEmu", "com.sky.SkyEmu", "com.sky.SkyEmu.EnhancedNativeActivity"),
                            view("gbcemu", "GBC.emu", "com.explusalpha.GbcEmu", "com.imagine.BaseActivity"),
                            view("pokedaisy_gb", "PokeDaisy", "com.pokedaisy.app", "com.pokedaisy.app.LaunchActivity")
                    }),
            new Spec("gbc", "Game Boy Color", "GBC", 10, "Nintendo - Game Boy Color",
                    new String[]{"gbc", "gb", "zip", "7z"}, new String[]{"gbc", "gameboycolor"},
                    new EmuPreset[]{
                            ra64("ra64_gambatte_gbc", "Gambatte", "gambatte_libretro_android.so"),
                            ra("ra_gambatte_gbc", "Gambatte", "gambatte_libretro_android.so"),
                            ra64("ra64_mgba_gbc", "mGBA", "mgba_libretro_android.so"),
                            extraUri("pizzaboy_gbc_pro", "Pizza Boy C Pro", "it.dbtecno.pizzaboypro", "it.dbtecno.pizzaboypro.MainActivity", null, "rom_uri"),
                            extraUri("pizzaboy_gbc", "Pizza Boy C", "it.dbtecno.pizzaboy", "it.dbtecno.pizzaboy.MainActivity", null, "rom_uri"),
                            view("myoldboy_gbc", "My OldBoy!", "com.fastemulator.gbc", null),
                            view("skyemu_gbc", "SkyEmu", "com.sky.SkyEmu", "com.sky.SkyEmu.EnhancedNativeActivity"),
                            view("gbcemu_gbc", "GBC.emu", "com.explusalpha.GbcEmu", "com.imagine.BaseActivity"),
                            view("pokedaisy_gbc", "PokeDaisy", "com.pokedaisy.app", "com.pokedaisy.app.LaunchActivity")
                    }),
            new Spec("gba", "Game Boy Advance", "GBA", 12, "Nintendo - Game Boy Advance",
                    new String[]{"gba", "zip", "7z"}, new String[]{"gba", "gameboyadvance"},
                    new EmuPreset[]{
                            ra64("ra64_mgba", "mGBA", "mgba_libretro_android.so"),
                            ra("ra_mgba", "mGBA", "mgba_libretro_android.so"),
                            extraUri("pizzaboy_gba_pro", "Pizza Boy A Pro", "it.dbtecno.pizzaboygbapro", "it.dbtecno.pizzaboygbapro.MainActivity", null, "rom_uri"),
                            extraUri("pizzaboy_gba", "Pizza Boy A", "it.dbtecno.pizzaboygba", "it.dbtecno.pizzaboygba.MainActivity", null, "rom_uri"),
                            view("linkboy", "Linkboy", "com.pixelrespawn.linkboy", "com.pixelrespawn.linkboy.EmulatorActivity"),
                            view("myboy", "My Boy!", "com.fastemulator.gba", "com.fastemulator.gba.EmulatorActivity"),
                            view("myboy_free", "My Boy! Free", "com.fastemulator.gbafree", "com.fastemulator.gba.EmulatorActivity"),
                            view("skyemu_gba", "SkyEmu", "com.sky.SkyEmu", "com.sky.SkyEmu.EnhancedNativeActivity"),
                            view("gbaemu", "GBA.emu", "com.explusalpha.GbaEmu", "com.imagine.BaseActivity"),
                            view("pokedaisy_gba", "PokeDaisy", "com.pokedaisy.app", "com.pokedaisy.app.LaunchActivity")
                    }),
            new Spec("nds", "Nintendo DS", "NDS", 15, "Nintendo - Nintendo DS",
                    new String[]{"nds", "dsi", "zip", "7z"}, new String[]{"nds", "ds", "nintendods"},
                    new EmuPreset[]{
                            viewAct("melonds", "melonDS", "me.magnum.melonds", "me.magnum.melonds.ui.emulator.EmulatorActivity", "me.magnum.melonds.LAUNCH_ROM"),
                            viewAct("melonds_nightly", "melonDS Nightly", "me.magnum.melonds.nightly", "me.magnum.melonds.ui.emulator.EmulatorActivity", "me.magnum.melonds.nightly.LAUNCH_ROM"),
                            viewAct("melonds_dev", "melonDS Dev", "me.magnum.melonds.dev", "me.magnum.melonds.ui.emulator.EmulatorActivity", "me.magnum.melonds.dev.LAUNCH_ROM"),
                            viewAct("watermelon", "WatermelonDS", "me.magnum.melondualds", "me.magnum.melonds.ui.emulator.EmulatorActivity", "me.magnum.melonds.dev.LAUNCH_ROM"),
                            extraPath("drastic", "DraStic", "com.dsemu.drastic", "com.dsemu.drastic.DraSticActivity", "android.intent.action.MAIN", "GAMEPATH"),
                            extraPath("seedless", "Seedless DS", "com.seedlessds.app", "com.seedlessds.app.LaunchGame", null, "rom_path"),
                            extraPath("noods", "NooDS", "com.hydra.noods", "com.hydra.noods.FileBrowser", null, "LaunchPath"),
                            view("pokedaisy_ds", "PokeDaisy", "com.pokedaisy.app", "com.pokedaisy.app.LaunchActivity"),
                            ra64("ra64_melonds", "melonDS DS", "melondsds_libretro_android.so")
                    }),
            new Spec("3ds", "Nintendo 3DS", "3DS", 17, "Nintendo - Nintendo 3DS",
                    new String[]{"3ds", "cci", "cxi", "cia", "app"}, new String[]{"3ds", "n3ds", "nintendo3ds"},
                    new EmuPreset[]{
                            view("azahar", "Azahar", "org.azahar_emu.azahar", "org.citra.citra_emu.activities.EmulationActivity"),
                            view("azahar_plus", "Azahar Plus", "io.github.azaharplus.android", "org.citra.citra_emu.activities.EmulationActivity"),
                            view("azahar_gp", "Azahar / Lime3DS", "io.github.lime3ds.android", "org.citra.citra_emu.activities.EmulationActivity"),
                            view("borked3ds", "Borked3DS", "io.github.borked3ds.android", "io.github.borked3ds.android.activities.EmulationActivity"),
                            view("mandarine", "Mandarine", "io.github.mandarine3ds.mandarine", "io.github.mandarine3ds.mandarine.activities.EmulationActivity"),
                            view("citra", "Citra", "org.citra.citra_emu", "org.citra.citra_emu.activities.EmulationActivity"),
                            view("citra_canary", "Citra Canary", "org.citra.citra_emu.canary", "org.citra.citra_emu.activities.EmulationActivity"),
                            extraPath("citra_mmj", "Citra MMJ", "org.citra.emu", "org.citra.emu.ui.EmulationActivity", "android.intent.action.VIEW", "GamePath")
                    }),
            new Spec("switch", "Nintendo Switch", "NSW", 225, "",
                    new String[]{"nsp", "xci", "nca", "nup", "nsz", "xcz", "nro", "nso"},
                    new String[]{"switch", "nsw", "peanutsnative", "peanuts"},
                    new EmuPreset[]{
                            new EmuPreset("peanuts", "Peanuts Native", "dev.nxnative.android.peanuts",
                                    "dev.peanuts.launch.LaunchActivity", "android.intent.action.VIEW", "game", null, "peanuts"),
                            new EmuPreset("bananative", "Peanuts Native (Release)", "dev.bananative.android",
                                    "dev.peanuts.launch.LaunchActivity", "android.intent.action.VIEW", "game", null, "peanuts"),
                            new EmuPreset("nxnative", "Peanuts Native (Test)", "dev.nxnative.android",
                                    "dev.peanuts.launch.LaunchActivity", "android.intent.action.VIEW", "game", null, "peanuts"),
                            nfc("eden", "Eden", "dev.eden.eden_emulator", "org.yuzu.yuzu_emu.activities.EmulationActivity"),
                            nfc("eden_nightly", "Eden Nightly", "dev.eden.eden_emulator.nightly", "org.yuzu.yuzu_emu.activities.EmulationActivity"),
                            nfc("eden_duo", "Eden Duo", "dev.igawa6.edenduo", "org.yuzu.yuzu_emu.activities.EmulationActivity"),
                            nfc("eden_legacy", "Eden Legacy", "dev.legacy.eden_emulator", "org.yuzu.yuzu_emu.activities.EmulationActivity"),
                            nfc("citron", "Citron", "org.citron.citron_emu", "org.citron.citron_emu.activities.EmulationActivity"),
                            nfc("sudachi", "Sudachi", "org.sudachi.sudachi_emu", "org.sudachi.sudachi_emu.activities.EmulationActivity"),
                            nfc("sudachi_ea", "Sudachi EA", "org.sudachi.sudachi_emu.ea", "org.sudachi.sudachi_emu.activities.EmulationActivity"),
                            view("suyu", "Suyu", "dev.suyu.suyu_emu.relWithDebInfo", "dev.suyu.suyu_emu.activities.EmulationActivity"),
                            nfc("yuzu", "Yuzu", "org.yuzu.yuzu_emu", "org.yuzu.yuzu_emu.activities.EmulationActivity"),
                            extraPath("kenjinx", "Kenji-NX", "org.kenjinx.android", "org.kenjinx.android.MainActivity", "org.kenjinx.android.LAUNCH_GAME", "bootPath"),
                            extraPath("benjisc", "Benji-SC", "org.benjisc.android", "org.kenjinx.android.MainActivity", "org.kenjinx.android.LAUNCH_GAME", "bootPath"),
                            nfc("lemon", "Lemon", "dev.lemon.lemon_emulator", "dev.lemon.lemon_emu.activities.EmulationActivity"),
                            nfc("lemon_lite", "Lemon Lite", "dev.lemon.lemon_emulator.lite", "dev.lemon.lemon_emu.activities.EmulationActivity"),
                            view("skyline", "Skyline", "skyline.emu", "emu.skyline.EmulationActivity")
                    }),
            // ===== NINTENDO — MESA (1983 -> 2012) =====
            new Spec("nes", "NES / Famicom", "NES", 3, "Nintendo - Nintendo Entertainment System",
                    new String[]{"nes", "unf", "fds", "zip", "7z"}, new String[]{"nes", "famicom", "fc"},
                    new EmuPreset[]{
                            ra64("ra64_fceumm", "FCEUmm", "fceumm_libretro_android.so"),
                            ra("ra_fceumm", "FCEUmm", "fceumm_libretro_android.so"),
                            ra64("ra64_nestopia", "Nestopia", "nestopia_libretro_android.so"),
                            view("nesemu", "NES.emu", "com.explusalpha.NesEmu", "com.imagine.BaseActivity")
                    }),
            new Spec("snes", "Super Nintendo", "SNES", 4, "Nintendo - Super Nintendo Entertainment System",
                    new String[]{"sfc", "smc", "fig", "swc", "zip", "7z"}, new String[]{"snes", "sfc", "supernintendo"},
                    new EmuPreset[]{
                            ra64("ra64_snes9x", "Snes9x", "snes9x_libretro_android.so"),
                            ra("ra_snes9x", "Snes9x", "snes9x_libretro_android.so"),
                            ra64("ra64_bsnes", "bsnes", "bsnes_libretro_android.so"),
                            view("snes9xex", "Snes9x EX+", "com.explusalpha.Snes9xPlus", "com.imagine.BaseActivity")
                    }),
            new Spec("n64", "Nintendo 64", "N64", 14, "Nintendo - Nintendo 64",
                    new String[]{"z64", "n64", "v64", "ndd", "d64", "zip", "7z"}, new String[]{"n64", "nintendo64"},
                    new EmuPreset[]{
                            view("joey64", "Joey64", "com.joeysretro.joey64", "com.joeysretro.joey64.MainActivity"),
                            view("m64plus_pro", "M64Plus FZ Pro", "org.mupen64plusae.v3.fzurita.pro", "paulscode.android.mupen64plusae.SplashActivity"),
                            view("m64plus", "M64Plus FZ", "org.mupen64plusae.v3.fzurita", "paulscode.android.mupen64plusae.SplashActivity"),
                            view("m64plus_alpha", "M64Plus AE", "org.mupen64plusae.v3.alpha", "paulscode.android.mupen64plusae.SplashActivity"),
                            ra64("ra64_mupen", "Mupen64Plus-Next", "mupen64plus_next_gles3_libretro_android.so"),
                            ra("ra_mupen", "Mupen64Plus-Next", "mupen64plus_next_gles3_libretro_android.so")
                    }),
            new Spec("gc", "GameCube", "GC", 13, "Nintendo - GameCube",
                    new String[]{"iso", "gcm", "rvz", "ciso", "gcz", "wia", "chd"}, new String[]{"gc", "gamecube", "ngc"},
                    new EmuPreset[]{
                            view("dolphin", "Dolphin", "org.dolphinemu.dolphinemu", "org.dolphinemu.dolphinemu.ui.main.MainActivity"),
                            view("dolphin_hh", "Dolphin Handheld", "org.dolphinemu.handheld", "org.dolphinemu.dolphinemu.ui.main.MainActivity"),
                            view("dolphin_mmjr", "Dolphin MMJR", "org.mm.jr", "org.dolphinemu.dolphinemu.ui.main.MainActivity"),
                            view("dolphin_mmjr2", "Dolphin MMJR2", "org.dolphinemu.mmjr", "org.dolphinemu.dolphinemu.ui.main.MainActivity"),
                            view("dolphin_mmj", "Dolphin MMJ", "org.mm.j", "org.dolphinemu.dolphinemu.ui.main.MainActivity"),
                            view("primehack", "PrimeHack", "org.shiiion.primehack", "org.dolphinemu.dolphinemu.ui.main.MainActivity")
                    }),
            new Spec("wii", "Nintendo Wii", "WII", 16, "Nintendo - Wii",
                    new String[]{"iso", "wbfs", "rvz", "ciso", "gcz", "wia"}, new String[]{"wii"},
                    new EmuPreset[]{
                            view("dolphin_wii", "Dolphin", "org.dolphinemu.dolphinemu", "org.dolphinemu.dolphinemu.ui.main.MainActivity"),
                            view("dolphin_hh_wii", "Dolphin Handheld", "org.dolphinemu.handheld", "org.dolphinemu.dolphinemu.ui.main.MainActivity"),
                            view("dolphin_mmjr_wii", "Dolphin MMJR", "org.mm.jr", "org.dolphinemu.dolphinemu.ui.main.MainActivity"),
                            view("dolphin_mmjr2_wii", "Dolphin MMJR2", "org.dolphinemu.mmjr", "org.dolphinemu.dolphinemu.ui.main.MainActivity"),
                            view("primehack_wii", "PrimeHack", "org.shiiion.primehack", "org.dolphinemu.dolphinemu.ui.main.MainActivity")
                    }),
            new Spec("wiiu", "Nintendo Wii U", "WIIU", 18, "Nintendo - Wii U",
                    new String[]{"wua", "wux", "wud", "rpx"}, new String[]{"wiiu"},
                    new EmuPreset[]{
                            view("cemu", "Cemu", "info.cemu.cemu", "info.cemu.cemu.emulation.EmulationActivity")
                    }),
            // ===== SONY — PORTATEIS (2004) =====
            new Spec("psp", "PlayStation Portable", "PSP", 61, "Sony - PlayStation Portable",
                    new String[]{"iso", "cso", "chd", "pbp"}, new String[]{"psp"},
                    new EmuPreset[]{
                            view("ppsspp_gold", "PPSSPP Gold", "org.ppsspp.ppssppgold", "org.ppsspp.ppsspp.PpssppActivity"),
                            view("ppsspp", "PPSSPP", "org.ppsspp.ppsspp", "org.ppsspp.ppsspp.PpssppActivity"),
                            view("ppsspp_duo", "PPSSPP Duo", "org.ppsspp.ppssppduo", "org.ppsspp.ppsspp.PpssppActivity"),
                            view("ppsspp_legacy", "PPSSPP Legacy", "org.ppsspp.ppsspplegacy", "org.ppsspp.ppsspp.PpssppActivity"),
                            ra64("ra64_ppsspp", "PPSSPP", "ppsspp_libretro_android.so")
                    }),
            // ===== SONY — MESA (1994 -> 2006) =====
            new Spec("psx", "PlayStation 1", "PS1", 57, "Sony - PlayStation",
                    new String[]{"chd", "cue", "bin", "pbp", "m3u", "iso", "img"}, new String[]{"psx", "ps1", "ps", "playstation"},
                    new EmuPreset[]{
                            new EmuPreset("duckstation", "DuckStation", "com.github.stenzek.duckstation",
                                    "com.github.stenzek.duckstation.EmulationActivity", "android.intent.action.VIEW", "bootPath", null, "duckstation"),
                            view("armsx1", "ARMSX1", "com.nanodata.armsx", "com.armsx2.Main"),
                            extraUri("epsxe", "ePSXe", "com.epsxe.ePSXe", "com.epsxe.ePSXe.ePSXe", "android.intent.action.MAIN", "com.epsxe.ePSXe.isoName"),
                            view("fpse64", "FPse64", "com.emulator.fpse64", "com.emulator.fpse64.Main"),
                            view("fpse", "FPse", "com.emulator.fpse", "com.emulator.fpse.Main"),
                            ra64("ra64_swanstation", "SwanStation", "swanstation_libretro_android.so"),
                            ra("ra_swanstation", "SwanStation", "swanstation_libretro_android.so"),
                            ra64("ra64_pcsx", "PCSX ReARMed", "pcsx_rearmed_libretro_android.so")
                    }),
            new Spec("ps2", "PlayStation 2", "PS2", 58, "Sony - PlayStation 2",
                    new String[]{"chd", "iso", "cso", "gz", "bin", "m3u", "mdf", "img"}, new String[]{"ps2", "playstation2"},
                    new EmuPreset[]{
                            view("armsx2_refresh", "ARMSX2", "com.armsx2", "com.armsx2.Main"),
                            view("armsx2_play", "ARMSX2 (Play)", "come.nanodata.armsx2", "com.armsx2.MainActivity"),
                            view("armsx2_legacy", "ARMSX2 (Legacy)", "come.nanodata.armsx2", "kr.co.iefriends.pcsx2.MainActivity"),
                            view("armsx2_debug", "ARMSX2 (Nightly)", "come.nanodata.armsx2.debug", "kr.co.iefriends.pcsx2.activities.MainActivity"),
                            new EmuPreset("nethersx2", "NetherSX2 / AetherSX2", "xyz.aethersx2.android",
                                    "xyz.aethersx2.android.EmulationActivity", "android.intent.action.MAIN", "bootPath", null, "nethersx2"),
                            new EmuPreset("nethersx2_custom", "NetherSX2 Custom", "xyz.aethersx2.custom",
                                    "xyz.aethersx2.custom.EmulationActivity", "android.intent.action.MAIN", "bootPath", null, "nethersx2"),
                            new EmuPreset("nethersx2_turnip", "NetherSX2 Turnip", "xyz.aethersx2.tturnip",
                                    "xyz.aethersx2.android.EmulationActivity", "android.intent.action.MAIN", "bootPath", null, "nethersx2"),
                            new EmuPreset("nethersx2_cturnip", "NetherSX2 Classic Turnip", "xyz.aethersx2.cturnip",
                                    "xyz.aethersx2.android.EmulationActivity", "android.intent.action.MAIN", "bootPath", null, "nethersx2"),
                            extraUri("emucorex", "EmuCoreX", "com.sbro.emucorex", "com.sbro.emucorex.MainActivity",
                                    "com.sbro.emucorex.action.LAUNCH_GAME", "com.sbro.emucorex.extra.GAME_PATH"),
                            ra64("ra64_play", "Play!", "play_libretro_android.so")
                    }),
            new Spec("ps3", "PlayStation 3", "PS3", 59, "Sony - PlayStation 3",
                    new String[]{"iso", "pkg", "ps3"}, new String[]{"ps3", "playstation3"},
                    new EmuPreset[]{
                            extraUri("aps3e", "aPS3e", "aenu.aps3e", "aenu.aps3e.EmulatorActivity", "aenu.intent.action.APS3E", "iso_uri"),
                            extraPath("armsx3", "ARMSX3", "com.armsx3", "com.armsx2.Main", "android.intent.action.VIEW", "path"),
                            extraPath("armsx3_play", "ARMSX3 (Play)", "com.armsx3.play", "com.armsx2.Main", "android.intent.action.VIEW", "path"),
                            extraPath("emucorec", "EmuCoreC", "com.sbro.emucorec", "com.sbro.emucorec.core.ps3.Emulator", null, "gamePath")
                    }),
            // ===== SEGA — PORTATEIS (1990) =====
            new Spec("gg", "Game Gear", "GG", 21, "Sega - Game Gear",
                    new String[]{"gg", "zip", "7z"}, new String[]{"gamegear", "gg"},
                    new EmuPreset[]{
                            ra64("ra64_gg", "Genesis Plus GX", "genesis_plus_gx_libretro_android.so"),
                            ra("ra_gg", "Genesis Plus GX", "genesis_plus_gx_libretro_android.so")
                    }),
            // ===== SEGA — MESA (1985 -> 1998) =====
            new Spec("sms", "Master System", "SMS", 2, "Sega - Master System - Mark III",
                    new String[]{"sms", "zip", "7z"}, new String[]{"mastersystem", "sms"},
                    new EmuPreset[]{
                            ra64("ra64_sms", "Genesis Plus GX", "genesis_plus_gx_libretro_android.so"),
                            ra("ra_sms", "Genesis Plus GX", "genesis_plus_gx_libretro_android.so")
                    }),
            new Spec("md", "Mega Drive / Genesis", "MD", 1, "Sega - Mega Drive - Genesis",
                    new String[]{"md", "gen", "bin", "smd", "zip", "7z"}, new String[]{"megadrive", "md", "genesis"},
                    new EmuPreset[]{
                            ra64("ra64_genplus", "Genesis Plus GX", "genesis_plus_gx_libretro_android.so"),
                            ra("ra_genplus", "Genesis Plus GX", "genesis_plus_gx_libretro_android.so"),
                            view("mdemu", "MD.emu", "com.explusalpha.MdEmu", "com.imagine.BaseActivity")
                    }),
            new Spec("saturn", "Sega Saturn", "SAT", 22, "Sega - Saturn",
                    new String[]{"chd", "cue", "iso", "mds", "m3u"}, new String[]{"saturn", "sat"},
                    new EmuPreset[]{
                            extraUri("yabasanshiro_pro", "Yaba Sanshiro 2 Pro", "org.devmiyax.yabasanshioro2.pro", "org.uoyabause.android.Yabause", "android.intent.action.MAIN", "org.uoyabause.android.FileNameUri"),
                            extraUri("yabasanshiro", "Yaba Sanshiro 2", "org.devmiyax.yabasanshioro2", "org.uoyabause.android.Yabause", "android.intent.action.VIEW", "org.uoyabause.android.FileNameUri"),
                            view("saturnemu", "Saturn.emu", "com.explusalpha.SaturnEmu", "com.imagine.BaseActivity"),
                            ra64("ra64_saturn", "YabaSanshiro", "yabasanshiro_libretro_android.so")
                    }),
            new Spec("dc", "Dreamcast", "DC", 23, "Sega - Dreamcast",
                    new String[]{"chd", "cdi", "gdi", "m3u"}, new String[]{"dreamcast", "dc"},
                    new EmuPreset[]{
                            view("flycast", "Flycast", "com.flycast.emulator", "com.flycast.emulator.MainActivity"),
                            view("redream", "Redream", "io.recompiled.redream", "io.recompiled.redream.MainActivity"),
                            ra64("ra64_flycast", "Flycast", "flycast_libretro_android.so")
                    }),
            // ===== NEC / SNK / ARCADE (1987 -> 1990+) =====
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
                    new String[]{"zip", "7z"}, new String[]{"arcade", "fbneo", "fba", "mame", "arc"},
                    new EmuPreset[]{
                            ra64("ra64_fbneo", "FBNeo", "fbneo_libretro_android.so"),
                            ra64("ra64_mame", "MAME Current", "mamearcade_libretro_android.so"),
                            ra("ra_fbneo", "FBNeo", "fbneo_libretro_android.so")
                    })
    );

    private static final Map<String, Spec> BY_ID = new HashMap<>();
    private static final Map<String, Bitmap> BADGE_CACHE = new HashMap<>();
    private static Bitmap blankCartridge;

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

    public static List<EmuPreset> availableEmulators(Context c, Spec spec) {
        List<EmuPreset> installed = new ArrayList<>();
        for (EmuPreset e : spec.emulators) {
            if (isInstalled(c, e.pkg)) installed.add(e);
        }
        return installed;
    }

    public static EmuPreset resolveById(Context c, Spec spec, String saved) {
        if (saved == null || saved.isEmpty()) return null;
        if (saved.startsWith("ra:")) {
            EmuPreset ra = RetroArchCores.fromSavedId(c, saved);
            if (ra != null) return ra;
        }
        if (saved.startsWith("custom:")) {
            String pkg = saved.substring("custom:".length());
            if (isInstalled(c, pkg)) {
                return view(saved, Apps.label(c, pkg), pkg, null);
            }
        }
        for (EmuPreset e : spec.emulators) {
            if (saved.equals(e.id) && isInstalled(c, e.pkg)) return e;
        }
        return null;
    }

    public static EmuPreset resolveEmulator(Context c, Spec spec) {
        String saved = Prefs.getString(c, "plat_emu_" + spec.id, null);
        EmuPreset p = resolveById(c, spec, saved);
        if (p != null) return p;
        List<EmuPreset> avail = availableEmulators(c, spec);
        return avail.isEmpty() ? null : avail.get(0);
    }

    public static String gameEmuPrefKey(RomStore.Game game) {
        String id = game.path != null ? game.path : game.title;
        return "game_emu_" + Integer.toHexString(id.hashCode());
    }

    public static boolean hasGameEmulator(Context c, RomStore.Game game) {
        String saved = Prefs.getString(c, gameEmuPrefKey(game), "");
        return !saved.isEmpty();
    }

    public static void setGameEmulator(Context c, RomStore.Game game, String emuId) {
        Prefs.putString(c, gameEmuPrefKey(game), emuId == null ? "" : emuId);
    }

    /** Resolve o emulador especifico do jogo; se nao houver, usa o padrao da plataforma. */
    public static EmuPreset resolveEmulatorForGame(Context c, Spec spec, RomStore.Game game) {
        if (game != null) {
            String saved = Prefs.getString(c, gameEmuPrefKey(game), "");
            EmuPreset custom = resolveById(c, spec, saved);
            if (custom != null) return custom;
        }
        return resolveEmulator(c, spec);
    }

    /** Cores caracteristicas por console para os emblemas Y2K / Frutiger Aero. */
    private static int[] aeroColors(String id) {
        if (id == null) return new int[]{0xFF38BDF8, 0xFF1D4ED8};
        switch (id) {
            case "gb":     return new int[]{0xFF6EE7B7, 0xFF047857};
            case "gbc":    return new int[]{0xFFA78BFA, 0xFF4F46E5};
            case "gba":    return new int[]{0xFF818CF8, 0xFF3730A3};
            case "nds":    return new int[]{0xFF93C5FD, 0xFF1D4ED8};
            case "3ds":    return new int[]{0xFFF87171, 0xFFB91C1C};
            case "switch": return new int[]{0xFFFB7185, 0xFFE11D48};
            case "nes":    return new int[]{0xFFEF4444, 0xFF991B1B};
            case "snes":   return new int[]{0xFFC084FC, 0xFF6D28D9};
            case "n64":    return new int[]{0xFF34D399, 0xFF1D4ED8};
            case "gc":     return new int[]{0xFF8B5CF6, 0xFF4338CA};
            case "wii":    return new int[]{0xFF7DD3FC, 0xFF0284C7};
            case "wiiu":   return new int[]{0xFF38BDF8, 0xFF0369A1};
            case "psp":    return new int[]{0xFF60A5FA, 0xFF1E3A8A};
            case "ps1":    return new int[]{0xFF94A3B8, 0xFF334155};
            case "ps2":    return new int[]{0xFF3B82F6, 0xFF1E3A8A};
            case "ps3":    return new int[]{0xFF475569, 0xFF0F172A};
            case "gg":     return new int[]{0xFF38BDF8, 0xFF2563EB};
            case "sms":    return new int[]{0xFF60A5FA, 0xFF1D4ED8};
            case "md":     return new int[]{0xFF818CF8, 0xFF1E1B4B};
            case "saturn": return new int[]{0xFF64748B, 0xFF1E293B};
            case "dc":     return new int[]{0xFFFB923C, 0xFFEA580C};
            case "pce":    return new int[]{0xFFFBBF24, 0xFFD97706};
            case "neogeo": return new int[]{0xFFFACC15, 0xFFB45309};
            case "arcade": return new int[]{0xFFF472B6, 0xFFBE185D};
            default:       return new int[]{0xFF38BDF8, 0xFF1D4ED8};
        }
    }

    /** Gera um orbe circular Y2K / Frutiger Aero com o logo autentico de cada console. */
    public static synchronized Bitmap badgeBitmap(Context c, Spec spec) {
        Bitmap cached = BADGE_CACHE.get(spec.id);
        if (cached != null && !cached.isRecycled()) return cached;

        int w = 360, h = 360;
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bmp);
        int[] cols = aeroColors(spec.id);

        float cx = w * 0.5f;
        float cy = h * 0.5f;
        float r = w * 0.5f - 3f;

        // Orbe circular Aero minimalista estilo PS5 com cores mais vivas e saturadas por console
        int c0 = boostSaturation(cols[0], 1.24f);
        int c1 = boostSaturation(cols[1], 1.20f);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        int tintedTop = blendColor(0xFF1A253C, c0, 0.48f);
        int tintedMid = blendColor(0xFF0E172A, c1, 0.40f);
        int tintedBot = blendColor(0xFF080E1C, c1, 0.28f);
        p.setShader(new android.graphics.LinearGradient(cx - r * 0.4f, cy - r, cx + r * 0.4f, cy + r,
                new int[]{tintedTop, tintedMid, tintedBot},
                new float[]{0f, 0.55f, 1f}, android.graphics.Shader.TileMode.CLAMP));
        cv.drawCircle(cx, cy, r, p);

        // Brilho radial interno suave da cor do console (realca a identidade cromatica do orbe)
        Paint innerGlow = new Paint(Paint.ANTI_ALIAS_FLAG);
        innerGlow.setShader(new android.graphics.RadialGradient(cx, cy - r * 0.28f, r * 0.92f,
                new int[]{(0x42 << 24) | (c0 & 0x00FFFFFF), 0x00000000},
                new float[]{0f, 1f}, android.graphics.Shader.TileMode.CLAMP));
        cv.drawCircle(cx, cy, r, innerGlow);

        // Desenha o logo oficial redesenhado (assets/logos/<id>.png) ou fallback vetorial
        android.graphics.Path clip = new android.graphics.Path();
        clip.addCircle(cx, cy, r - 2f, android.graphics.Path.Direction.CW);
        int save = cv.save();
        cv.clipPath(clip);

        Bitmap logo = loadAssetLogo(c, spec.id);
        if (logo != null) {
            float maxW = w * 0.80f;
            float maxH = h * 0.58f;
            float scale = Math.min(maxW / Math.max(1f, logo.getWidth()), maxH / Math.max(1f, logo.getHeight()));
            float dw = logo.getWidth() * scale;
            float dh = logo.getHeight() * scale;
            android.graphics.RectF dst = new android.graphics.RectF(
                    cx - dw * 0.5f, cy - dh * 0.5f, cx + dw * 0.5f, cy + dh * 0.5f);
            Paint imgP = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            int subtleTint = blendColor(0xFFFFFFFF, c0, 0.24f);
            imgP.setColorFilter(new android.graphics.PorterDuffColorFilter(subtleTint, android.graphics.PorterDuff.Mode.SRC_ATOP));
            cv.drawBitmap(logo, null, dst, imgP);
            logo.recycle();
        } else {
            drawConsoleLogo(cv, spec, cx, cy, r);
        }

        // Luz ambiente superior bem discreta (estetica PS5 minimalista, sem bolha exagerada)
        Paint gloss = new Paint(Paint.ANTI_ALIAS_FLAG);
        gloss.setShader(new android.graphics.LinearGradient(0, cy - r, 0, cy - r * 0.15f,
                0x1AFFFFFF, 0x00FFFFFF, android.graphics.Shader.TileMode.CLAMP));
        cv.drawCircle(cx, cy, r, gloss);
        cv.restoreToCount(save);

        // Aro fino acetinado discreto
        Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(2.6f);
        rim.setColor(0x3CFFFFFF);
        cv.drawCircle(cx, cy, r - 1.2f, rim);

        BADGE_CACHE.put(spec.id, bmp);
        return bmp;
    }

    private static Bitmap loadAssetLogo(Context c, String id) {
        if (c == null || id == null || id.isEmpty()) return null;
        try (java.io.InputStream in = c.getAssets().open("logos/" + id + ".png")) {
            return android.graphics.BitmapFactory.decodeStream(in);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static int boostSaturation(int color, float factor) {
        float[] hsv = new float[3];
        android.graphics.Color.colorToHSV(color, hsv);
        hsv[1] = Math.min(1f, hsv[1] * factor);
        hsv[2] = Math.min(1f, Math.max(hsv[2], 0.58f));
        return android.graphics.Color.HSVToColor(android.graphics.Color.alpha(color), hsv);
    }

    private static int blendColor(int base, int tint, float ratio) {
        int r1 = (base >> 16) & 0xFF, g1 = (base >> 8) & 0xFF, b1 = base & 0xFF;
        int r2 = (tint >> 16) & 0xFF, g2 = (tint >> 8) & 0xFF, b2 = tint & 0xFF;
        int r = Math.round(r1 + (r2 - r1) * ratio);
        int g = Math.round(g1 + (g2 - g1) * ratio);
        int b = Math.round(b1 + (b2 - b1) * ratio);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    /** Desenha o logo vetorial autentico de cada console respeitando as cores oficiais na estetica Aero. */
    private static void drawConsoleLogo(Canvas cv, Spec spec, float cx, float cy, float r) {
        Paint f = new Paint(Paint.ANTI_ALIAS_FLAG);
        f.setStyle(Paint.Style.FILL);
        Paint s = new Paint(Paint.ANTI_ALIAS_FLAG);
        s.setStyle(Paint.Style.STROKE);
        s.setStrokeCap(Paint.Cap.ROUND);
        s.setStrokeJoin(Paint.Join.ROUND);
        Paint t = new Paint(Paint.ANTI_ALIAS_FLAG);
        t.setTextAlign(Paint.Align.CENTER);
        t.setTypeface(Ui.fontBold != null ? Ui.fontBold : Typeface.DEFAULT_BOLD);
        t.setShadowLayer(8f, 0f, 3f, 0x88000000);

        String id = spec.id != null ? spec.id : "";
        switch (id) {
            case "switch": {
                // Joy-Con iconico Nintendo Switch (vermelho vibrante #E60012 + branco)
                float h = r * 0.88f, w = r * 0.40f, gap = r * 0.09f;
                float top = cy - h * 0.5f, bot = cy + h * 0.5f;
                float rad = w * 0.56f;
                // Joy-Con esquerdo (contorno branco/vermelho)
                s.setColor(0xFFFFFFFF);
                s.setStrokeWidth(9f);
                android.graphics.Path leftP = new android.graphics.Path();
                leftP.addRoundRect(new android.graphics.RectF(cx - gap * 0.5f - w, top, cx - gap * 0.5f, bot),
                        new float[]{rad, rad, 6f, 6f, 6f, 6f, rad, rad}, android.graphics.Path.Direction.CW);
                f.setColor(0xFF00C3E3);
                cv.drawPath(leftP, f);
                cv.drawPath(leftP, s);
                f.setColor(0xFFFFFFFF);
                cv.drawCircle(cx - gap * 0.5f - w * 0.5f, top + h * 0.30f, w * 0.22f, f);

                // Joy-Con direito (vermelho solido #FF3B30)
                android.graphics.Path rightP = new android.graphics.Path();
                rightP.addRoundRect(new android.graphics.RectF(cx + gap * 0.5f, top, cx + gap * 0.5f + w, bot),
                        new float[]{6f, 6f, rad, rad, rad, rad, 6f, 6f}, android.graphics.Path.Direction.CW);
                f.setColor(0xFFFF3846);
                cv.drawPath(rightP, f);
                s.setColor(0xCCFFFFFF);
                s.setStrokeWidth(4f);
                cv.drawPath(rightP, s);
                f.setColor(0xFFFFFFFF);
                cv.drawCircle(cx + gap * 0.5f + w * 0.5f, top + h * 0.64f, w * 0.22f, f);
                break;
            }
            case "n64": {
                // Logo N 3D geometrico classico com as 4 cores oficiais (Azul, Verde, Amarelo, Vermelho)
                float u = r * 0.54f;
                // Coluna esquerda (Azul #0066CC)
                f.setColor(0xFF0066CC);
                cv.drawRect(cx - u, cy - u * 0.85f, cx - u * 0.48f, cy + u * 0.85f, f);
                // Coluna direita (Verde #00A651)
                f.setColor(0xFF00A651);
                cv.drawRect(cx + u * 0.48f, cy - u * 0.85f, cx + u, cy + u * 0.85f, f);
                // Diagonal principal (Vermelho #E60012)
                android.graphics.Path diag = new android.graphics.Path();
                diag.moveTo(cx - u, cy - u * 0.85f);
                diag.lineTo(cx - u * 0.44f, cy - u * 0.85f);
                diag.lineTo(cx + u, cy + u * 0.85f);
                diag.lineTo(cx + u * 0.44f, cy + u * 0.85f);
                diag.close();
                f.setColor(0xFFE60012);
                cv.drawPath(diag, f);
                // Topos amarelos 3D (#FFD100)
                f.setColor(0xFFFFD100);
                android.graphics.Path topL = new android.graphics.Path();
                topL.moveTo(cx - u, cy - u * 0.85f);
                topL.lineTo(cx - u * 0.72f, cy - u * 1.12f);
                topL.lineTo(cx - u * 0.20f, cy - u * 1.12f);
                topL.lineTo(cx - u * 0.44f, cy - u * 0.85f);
                topL.close();
                cv.drawPath(topL, f);
                android.graphics.Path topR = new android.graphics.Path();
                topR.moveTo(cx + u * 0.48f, cy - u * 0.85f);
                topR.lineTo(cx + u * 0.74f, cy - u * 1.12f);
                topR.lineTo(cx + u * 1.18f, cy - u * 1.12f);
                topR.lineTo(cx + u, cy - u * 0.85f);
                topR.close();
                cv.drawPath(topR, f);
                break;
            }
            case "gc": {
                // Cubo isometrico G do GameCube (roxo/indigo #7B61FF + cubo interno)
                float R = r * 0.62f;
                float dx = R * 0.866f, dy = R * 0.5f;
                // Hexagono externo (roxo)
                s.setColor(0xFF8B72FF);
                s.setStrokeWidth(16f);
                android.graphics.Path gPath = new android.graphics.Path();
                gPath.moveTo(cx + dx * 0.85f, cy - dy * 0.45f);
                gPath.lineTo(cx, cy - R);
                gPath.lineTo(cx - dx, cy - dy);
                gPath.lineTo(cx - dx, cy + dy);
                gPath.lineTo(cx, cy + R);
                gPath.lineTo(cx + dx, cy + dy);
                gPath.lineTo(cx + dx, cy);
                gPath.lineTo(cx + dx * 0.22f, cy + dy * 0.15f);
                cv.drawPath(gPath, s);
                // Cubo interno brilhante
                float ir = R * 0.36f;
                float idx = ir * 0.866f, idy = ir * 0.5f;
                android.graphics.Path topFace = new android.graphics.Path();
                topFace.moveTo(cx, cy - ir);
                topFace.lineTo(cx + idx, cy - idy);
                topFace.lineTo(cx, cy);
                topFace.lineTo(cx - idx, cy - idy);
                topFace.close();
                f.setColor(0xFFD6CCFF);
                cv.drawPath(topFace, f);
                android.graphics.Path leftFace = new android.graphics.Path();
                leftFace.moveTo(cx - idx, cy - idy);
                leftFace.lineTo(cx, cy);
                leftFace.lineTo(cx, cy + ir);
                leftFace.lineTo(cx - idx, cy + idy);
                leftFace.close();
                f.setColor(0xFF6B4EFF);
                cv.drawPath(leftFace, f);
                android.graphics.Path rightFace = new android.graphics.Path();
                rightFace.moveTo(cx + idx, cy - idy);
                rightFace.lineTo(cx, cy);
                rightFace.lineTo(cx, cy + ir);
                rightFace.lineTo(cx + idx, cy + idy);
                rightFace.close();
                f.setColor(0xFF4730B8);
                cv.drawPath(rightFace, f);
                break;
            }
            case "snes": {
                // 4 botoes coloridos inclinados do Super Famicom / SNES (vermelho, amarelo, verde, azul)
                cv.save();
                cv.rotate(-26f, cx, cy - 10f);
                int[] snesCols = {0xFFE60012, 0xFFFFD100, 0xFF00A651, 0xFF0066CC};
                float[][] pts = {
                        {cx - 26f, cy - 30f}, {cx + 18f, cy - 30f},
                        {cx - 18f, cy + 8f},  {cx + 26f, cy + 8f}
                };
                for (int i = 0; i < 4; i++) {
                    f.setColor(snesCols[i]);
                    cv.drawOval(new android.graphics.RectF(pts[i][0] - 20f, pts[i][1] - 14f,
                            pts[i][0] + 20f, pts[i][1] + 14f), f);
                }
                cv.restore();
                t.setColor(0xFFEAE6FF);
                t.setTextSize(28f);
                cv.drawText("SNES", cx, cy + r * 0.56f, t);
                break;
            }
            case "nes": {
                // Emblema classico vermelho/prata NES
                s.setColor(0xFFE60012);
                s.setStrokeWidth(7f);
                android.graphics.RectF pill = new android.graphics.RectF(cx - r * 0.68f, cy - r * 0.30f, cx + r * 0.68f, cy + r * 0.30f);
                f.setColor(0x33E60012);
                cv.drawRoundRect(pill, 28f, 28f, f);
                cv.drawRoundRect(pill, 28f, 28f, s);
                t.setColor(0xFFFF3B30);
                t.setTextSize(54f);
                Paint.FontMetrics fm = t.getFontMetrics();
                cv.drawText("NES", cx, cy - (fm.ascent + fm.descent) * 0.5f, t);
                break;
            }
            case "gb": {
                // Game Boy DMG classico: mini tela verde-oliva + botoes magenta + texto italico azul-indigo
                f.setColor(0xFF9BBC0F);
                android.graphics.RectF scr = new android.graphics.RectF(cx - 46f, cy - 58f, cx + 46f, cy + 4f);
                cv.drawRoundRect(scr, 10f, 10f, f);
                s.setColor(0xFF306230);
                s.setStrokeWidth(5f);
                cv.drawRoundRect(scr, 10f, 10f, s);
                // Botoes A/B magenta
                f.setColor(0xFFC2185B);
                cv.drawCircle(cx + 22f, cy + 28f, 11f, f);
                cv.drawCircle(cx + 46f, cy + 18f, 11f, f);
                // D-pad escuro
                f.setColor(0xFFCBD5E1);
                cv.drawRect(cx - 46f, cy + 20f, cx - 18f, cy + 30f, f);
                cv.drawRect(cx - 37f, cy + 11f, cx - 27f, cy + 39f, f);
                t.setColor(0xFF818CF8);
                t.setTextSize(24f);
                t.setTextSkewX(-0.22f);
                cv.drawText("GAME BOY", cx, cy + r * 0.60f, t);
                t.setTextSkewX(0f);
                break;
            }
            case "gbc": {
                // GAME BOY + COLOR colorido oficial (C=vermelho, O=roxo, L=verde, O=amarelo, R=ciano)
                t.setColor(0xFFE2E8F0);
                t.setTextSize(24f);
                t.setTextSkewX(-0.18f);
                cv.drawText("GAME BOY", cx, cy - 16f, t);
                t.setTextSkewX(0f);
                String word = "COLOR";
                int[] colArr = {0xFFFF2E63, 0xFFA855F7, 0xFF22C55E, 0xFFFACC15, 0xFF38BDF8};
                t.setTextSize(42f);
                float startX = cx - 64f;
                float step = 32f;
                for (int i = 0; i < word.length(); i++) {
                    t.setColor(colArr[i]);
                    cv.drawText(String.valueOf(word.charAt(i)), startX + i * step, cy + 34f, t);
                }
                break;
            }
            case "gba": {
                // GAME BOY ADVANCE: faixa indigo/violeta inclinada
                t.setColor(0xFFC7D2FE);
                t.setTextSize(23f);
                t.setTextSkewX(-0.20f);
                cv.drawText("GAME BOY", cx, cy - 14f, t);
                t.setColor(0xFF818CF8);
                t.setTextSize(34f);
                cv.drawText("ADVANCE", cx, cy + 28f, t);
                t.setTextSkewX(0f);
                s.setColor(0xFF6366F1);
                s.setStrokeWidth(5f);
                cv.drawLine(cx - 64f, cy + 40f, cx + 64f, cy + 40f, s);
                break;
            }
            case "nds": {
                // Nintendo DS: duas telas sobrepostas + DS prata/azul
                s.setColor(0xFFE2E8F0);
                s.setStrokeWidth(6f);
                cv.drawRoundRect(new android.graphics.RectF(cx - 56f, cy - 52f, cx - 4f, cy - 6f), 8f, 8f, s);
                s.setColor(0xFF60A5FA);
                cv.drawRoundRect(new android.graphics.RectF(cx + 4f, cy - 32f, cx + 56f, cy + 14f), 8f, 8f, s);
                t.setColor(0xFFFFFFFF);
                t.setTextSize(42f);
                cv.drawText("DS", cx, cy + 62f, t);
                break;
            }
            case "3ds": {
                // Nintendo 3DS: '3' vermelho vibrante + 'DS' branco + barra
                t.setTextSize(56f);
                t.setTextAlign(Paint.Align.LEFT);
                float totalW = t.measureText("3DS");
                float sx = cx - totalW * 0.5f;
                float y = cy + 16f;
                t.setColor(0xFFFF2E3B);
                cv.drawText("3", sx, y, t);
                t.setColor(0xFFFFFFFF);
                cv.drawText("DS", sx + t.measureText("3"), y, t);
                t.setTextAlign(Paint.Align.CENTER);
                f.setColor(0xFFFF2E3B);
                cv.drawRoundRect(new android.graphics.RectF(cx - 58f, cy + 28f, cx + 58f, cy + 36f), 4f, 4f, f);
                break;
            }
            case "wii": {
                // Wii limpo com os dois pontos ciano brilhantes
                t.setColor(0xFFF1F5F9);
                t.setTextSize(68f);
                Paint.FontMetrics fm = t.getFontMetrics();
                float wy = cy - (fm.ascent + fm.descent) * 0.5f + 4f;
                cv.drawText("Wii", cx, wy, t);
                f.setColor(0xFF38BDF8);
                cv.drawCircle(cx + 22f, cy - 34f, 6.5f, f);
                cv.drawCircle(cx + 44f, cy - 34f, 6.5f, f);
                break;
            }
            case "wiiu": {
                // Wii + quadrado arredondado ciano #009AC7 com U branco
                t.setColor(0xFFF1F5F9);
                t.setTextSize(44f);
                cv.drawText("Wii", cx - 28f, cy + 16f, t);
                f.setColor(0xFF00A8E8);
                android.graphics.RectF uBox = new android.graphics.RectF(cx + 16f, cy - 30f, cx + 76f, cy + 30f);
                cv.drawRoundRect(uBox, 16f, 16f, f);
                t.setColor(0xFFFFFFFF);
                t.setTextSize(42f);
                cv.drawText("U", uBox.centerX(), uBox.centerY() + 15f, t);
                break;
            }
            case "ps1": {
                // PlayStation classico: P vermelho de pe + S colorido deitado (amarelo, verde, azul)
                // Fita S deitada na base
                s.setStrokeWidth(14f);
                s.setColor(0xFFFACC15);
                cv.drawArc(new android.graphics.RectF(cx - 64f, cy + 4f, cx + 4f, cy + 50f), 110f, 150f, false, s);
                s.setColor(0xFF00C2A8);
                cv.drawLine(cx - 28f, cy + 36f, cx + 24f, cy + 16f, s);
                s.setColor(0xFF2E7DFF);
                cv.drawArc(new android.graphics.RectF(cx - 2f, cy + 2f, cx + 66f, cy + 48f), -70f, 160f, false, s);
                // P vermelho vertical
                f.setColor(0xFFE60023);
                cv.drawRect(cx - 12f, cy - 62f, cx + 8f, cy + 48f, f);
                s.setColor(0xFFE60023);
                s.setStrokeWidth(16f);
                cv.drawArc(new android.graphics.RectF(cx - 4f, cy - 56f, cx + 52f, cy + 2f), -90f, 180f, false, s);
                break;
            }
            case "ps2": {
                // PS2 azul eletrico geometrico
                t.setTextSize(62f);
                t.setShader(new android.graphics.LinearGradient(cx, cy - 36f, cx, cy + 36f,
                        0xFF5CE1FF, 0xFF2563EB, android.graphics.Shader.TileMode.CLAMP));
                t.setLetterSpacing(0.06f);
                Paint.FontMetrics fm = t.getFontMetrics();
                cv.drawText("PS2", cx, cy - (fm.ascent + fm.descent) * 0.5f, t);
                t.setShader(null);
                t.setLetterSpacing(0f);
                break;
            }
            case "ps3": {
                // PS3 prata-branco futurista com brilho azul
                t.setTextSize(60f);
                t.setColor(0xFFF8FAFC);
                t.setShadowLayer(14f, 0f, 0f, 0xCC3B82F6);
                t.setLetterSpacing(0.08f);
                Paint.FontMetrics fm = t.getFontMetrics();
                cv.drawText("PS3", cx, cy - (fm.ascent + fm.descent) * 0.5f, t);
                t.setLetterSpacing(0f);
                break;
            }
            case "psp": {
                // PSP fino geometrico prata-ciano
                s.setColor(0xFFE2F1FF);
                s.setStrokeWidth(7f);
                // Contorno capsula sutil
                cv.drawRoundRect(new android.graphics.RectF(cx - 72f, cy - 32f, cx + 72f, cy + 32f), 32f, 32f, s);
                t.setColor(0xFFFFFFFF);
                t.setTextSize(42f);
                t.setLetterSpacing(0.14f);
                Paint.FontMetrics fm = t.getFontMetrics();
                cv.drawText("PSP", cx, cy - (fm.ascent + fm.descent) * 0.5f, t);
                t.setLetterSpacing(0f);
                break;
            }
            case "dc": {
                // Espiral laranja classica do Dreamcast (#FF6B00)
                s.setColor(0xFFFF6B00);
                s.setStrokeWidth(11f);
                android.graphics.Path sp = new android.graphics.Path();
                boolean first = true;
                for (int deg = 0; deg <= 760; deg += 10) {
                    double aRad = Math.toRadians(deg);
                    float rr = (deg / 760f) * (r * 0.58f);
                    float px = cx + (float) Math.cos(aRad) * rr;
                    float py = cy + (float) Math.sin(aRad) * rr;
                    if (first) {
                        sp.moveTo(px, py);
                        first = false;
                    } else {
                        sp.lineTo(px, py);
                    }
                }
                cv.drawPath(sp, s);
                break;
            }
            case "saturn": {
                // Planeta Saturno azul com anel dourado inclinado
                f.setShader(new android.graphics.RadialGradient(cx - 12f, cy - 12f, 44f,
                        0xFF60A5FA, 0xFF1E3A8A, android.graphics.Shader.TileMode.CLAMP));
                cv.drawCircle(cx, cy, 38f, f);
                f.setShader(null);
                cv.save();
                cv.rotate(-24f, cx, cy);
                s.setColor(0xFFFACC15);
                s.setStrokeWidth(9f);
                cv.drawOval(new android.graphics.RectF(cx - 72f, cy - 20f, cx + 72f, cy + 20f), s);
                cv.restore();
                break;
            }
            case "gg": {
                // 3 ovais inclinados RGB do Game Gear (Vermelho, Verde, Azul)
                cv.save();
                cv.rotate(-20f, cx, cy);
                int[] ggCols = {0xFFEF4444, 0xFF22C55E, 0xFF3B82F6};
                for (int i = 0; i < 3; i++) {
                    f.setColor(ggCols[i]);
                    float ox = cx + (i - 1) * 34f;
                    cv.drawOval(new android.graphics.RectF(ox - 16f, cy - 34f, ox + 16f, cy + 34f), f);
                }
                cv.restore();
                break;
            }
            case "md": {
                // Mega Drive / Genesis: MD azul/dourado + 16-BIT
                t.setTextSize(54f);
                t.setShader(new android.graphics.LinearGradient(cx, cy - 30f, cx, cy + 20f,
                        0xFF93C5FD, 0xFF2563EB, android.graphics.Shader.TileMode.CLAMP));
                t.setTextSkewX(-0.18f);
                cv.drawText("MD", cx, cy + 12f, t);
                t.setShader(null);
                t.setTextSkewX(0f);
                t.setColor(0xFFFACC15);
                t.setTextSize(22f);
                cv.drawText("16-BIT", cx, cy + 46f, t);
                break;
            }
            case "sms": {
                // Master System: faixa vermelha e azul + SMS
                f.setColor(0xFFDC2626);
                cv.drawRect(cx - 64f, cy - 30f, cx + 64f, cy - 22f, f);
                f.setColor(0xFF2563EB);
                cv.drawRect(cx - 64f, cy + 24f, cx + 64f, cy + 32f, f);
                t.setColor(0xFFFFFFFF);
                t.setTextSize(46f);
                cv.drawText("SMS", cx, cy + 14f, t);
                break;
            }
            case "neogeo": {
                // NEO•GEO dourado SNK
                t.setShader(new android.graphics.LinearGradient(cx, cy - 40f, cx, cy + 40f,
                        0xFFFEF08A, 0xFFD97706, android.graphics.Shader.TileMode.CLAMP));
                t.setTextSize(38f);
                cv.drawText("NEO", cx, cy - 6f, t);
                cv.drawText("GEO", cx, cy + 36f, t);
                t.setShader(null);
                break;
            }
            case "pce": {
                // PC Engine vermelho e ouro
                t.setColor(0xFFFF3B30);
                t.setTextSize(46f);
                cv.drawText("PC", cx, cy - 4f, t);
                t.setColor(0xFFFBBF24);
                t.setTextSize(26f);
                cv.drawText("ENGINE", cx, cy + 32f, t);
                break;
            }
            case "arcade": {
                // Manche arcade neon magenta + botoes ciano/amarelo
                f.setColor(0xFF334155);
                cv.drawRoundRect(new android.graphics.RectF(cx - 56f, cy + 12f, cx + 56f, cy + 46f), 14f, 14f, f);
                s.setColor(0xFFE2E8F0);
                s.setStrokeWidth(9f);
                cv.drawLine(cx - 22f, cy + 16f, cx - 22f, cy - 28f, s);
                f.setColor(0xFFEC4899);
                cv.drawCircle(cx - 22f, cy - 36f, 20f, f);
                f.setColor(0xFF38BDF8);
                cv.drawCircle(cx + 14f, cy + 28f, 10f, f);
                f.setColor(0xFFFACC15);
                cv.drawCircle(cx + 38f, cy + 20f, 10f, f);
                break;
            }
            default: {
                t.setColor(0xFFFFFFFF);
                t.setTextSize(spec.badge.length() <= 3 ? 60f : 42f);
                Paint.FontMetrics fm = t.getFontMetrics();
                cv.drawText(spec.badge, cx, cy - (fm.ascent + fm.descent) * 0.5f, t);
                break;
            }
        }
    }

    private static int darken(int color, float f) {
        int r = Math.round(((color >> 16) & 0xFF) * f);
        int g = Math.round(((color >> 8) & 0xFF) * f);
        int b = Math.round((color & 0xFF) * f);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    /** Proporcao (altura/largura) da capa, limitada para o mosaico estilo Nintendo Switch Online. */
    public static float clampCoverRatio(float ratio) {
        if (ratio <= 0f || Float.isNaN(ratio)) return 1.30f;
        return Math.max(0.95f, Math.min(1.55f, ratio));
    }

    /** Le apenas o cabecalho da imagem e devolve a proporcao altura/largura (limitada). */
    public static float coverRatioOf(String path) {
        if (path == null || path.isEmpty()) return 1.30f;
        try {
            android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            android.graphics.BitmapFactory.decodeFile(path, o);
            if (o.outWidth > 0 && o.outHeight > 0) return clampCoverRatio(o.outHeight / (float) o.outWidth);
        } catch (Throwable ignored) {
        }
        return 1.30f;
    }

    /** Capa no formato natural (mosaico NSO): cantos levemente arredondados, sem recorte quadrado fixo. */
    public static Bitmap mosaicCoverBitmap(Bitmap cover) {
        if (cover == null || cover.isRecycled()) return null;
        int cw = cover.getWidth();
        int ch = cover.getHeight();
        float ratio = clampCoverRatio(ch / (float) Math.max(1, cw));
        int w = 260;
        int h = Math.round(w * ratio);
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(out);
        android.graphics.Path clip = new android.graphics.Path();
        clip.addRoundRect(new android.graphics.RectF(0, 0, w, h), 10f, 10f, android.graphics.Path.Direction.CW);
        cv.clipPath(clip);
        Rect src;
        if (cw * h > w * ch) {
            int nw = Math.max(1, ch * w / h);
            int x0 = (cw - nw) / 2;
            src = new Rect(x0, 0, x0 + nw, ch);
        } else {
            int nh = Math.max(1, cw * h / w);
            int y0 = Math.max(0, (ch - nh) / 2);
            src = new Rect(0, y0, cw, Math.min(ch, y0 + nh));
        }
        Paint imgPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        cv.drawBitmap(cover, src, new Rect(0, 0, w, h), imgPaint);
        return out;
    }

    /** Placeholder moderno de vidro com gradiente da plataforma quando o jogo nao tem capa do scraper. */
    public static Bitmap placeholderCoverBitmap(Spec spec, String title) {
        int w = 220, h = 280;
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bmp);
        int[] cols = aeroColors(spec != null ? spec.id : null);
        android.graphics.RectF rect = new android.graphics.RectF(0, 0, w, h);
        float rad = 18f;

        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new android.graphics.LinearGradient(0, 0, w, h,
                (cols[0] & 0x00FFFFFF) | 0x55000000,
                (cols[1] & 0x00FFFFFF) | 0xAA000000,
                android.graphics.Shader.TileMode.CLAMP));
        cv.drawRoundRect(rect, rad, rad, p);

        // Reflexo Aero no topo
        Paint gloss = new Paint(Paint.ANTI_ALIAS_FLAG);
        gloss.setShader(new android.graphics.LinearGradient(0, 0, 0, h * 0.45f,
                0x36FFFFFF, 0x00FFFFFF, android.graphics.Shader.TileMode.CLAMP));
        cv.drawRoundRect(new android.graphics.RectF(0, 0, w, h * 0.45f), rad, rad, gloss);

        Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(2f);
        rim.setColor(0x40FFFFFF);
        cv.drawRoundRect(new android.graphics.RectF(1, 1, w - 1, h - 1), rad, rad, rim);

        // Sigla pequena no topo
        if (spec != null) {
            Paint bp = new Paint(Paint.ANTI_ALIAS_FLAG);
            bp.setColor(0x99FFFFFF);
            bp.setTypeface(Ui.fontBold != null ? Ui.fontBold : Typeface.DEFAULT_BOLD);
            bp.setTextAlign(Paint.Align.CENTER);
            bp.setTextSize(18f);
            cv.drawText(spec.badge, w * 0.5f, 36f, bp);
        }

        // Titulo do jogo em ate 4 linhas
        if (title != null && !title.isEmpty()) {
            Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
            tp.setColor(0xF0FFFFFF);
            tp.setTypeface(Ui.font != null ? Ui.font : Typeface.SANS_SERIF);
            tp.setTextAlign(Paint.Align.CENTER);
            tp.setTextSize(20f);
            String[] words = title.split("\\s+");
            java.util.List<String> lines = new java.util.ArrayList<>();
            StringBuilder cur = new StringBuilder();
            for (String word : words) {
                String cand = cur.length() == 0 ? word : cur + " " + word;
                if (tp.measureText(cand) <= w - 28f) {
                    cur = new StringBuilder(cand);
                } else {
                    if (cur.length() > 0) lines.add(cur.toString());
                    cur = new StringBuilder(word);
                    if (lines.size() == 3) break;
                }
            }
            if (cur.length() > 0 && lines.size() < 4) lines.add(cur.toString());
            float lh = 26f;
            float startY = h * 0.54f - (lines.size() - 1) * lh * 0.5f;
            for (int i = 0; i < lines.size(); i++) {
                cv.drawText(lines.get(i), w * 0.5f, startY + i * lh, tp);
            }
        }
        return bmp;
    }

    /** Recorta e arredonda a capa 2D para encaixar limpa no grid estilo Nintendo Switch Online. */
    public static Bitmap roundedCoverBitmap(Bitmap cover) {
        if (cover == null || cover.isRecycled()) return null;
        int w = 220, h = 280;
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(out);
        android.graphics.Path clip = new android.graphics.Path();
        clip.addRoundRect(new android.graphics.RectF(0, 0, w, h), 16f, 16f, android.graphics.Path.Direction.CW);
        cv.clipPath(clip);

        int cw = cover.getWidth();
        int ch = cover.getHeight();
        Rect src;
        if (cw * h > w * ch) {
            int nw = Math.max(1, ch * w / h);
            int x0 = (cw - nw) / 2;
            src = new Rect(x0, 0, x0 + nw, ch);
        } else {
            int nh = Math.max(1, cw * h / w);
            int y0 = Math.max(0, (ch - nh) / 3);
            src = new Rect(0, y0, cw, Math.min(ch, y0 + nh));
        }
        Paint imgPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        cv.drawBitmap(cover, src, new Rect(0, 0, w, h), imgPaint);

        // Sutil reflexo de vidro superior
        Paint gloss = new Paint(Paint.ANTI_ALIAS_FLAG);
        gloss.setShader(new android.graphics.LinearGradient(0, 0, 0, h * 0.28f,
                0x24FFFFFF, 0x00FFFFFF, android.graphics.Shader.TileMode.CLAMP));
        cv.drawRect(0, 0, w, h * 0.28f, gloss);
        return out;
    }

    /** Mantido para compatibilidade. */
    public static synchronized Bitmap blankCartridgeBitmap() {
        if (blankCartridge != null && !blankCartridge.isRecycled()) return blankCartridge;
        blankCartridge = placeholderCoverBitmap(null, "");
        return blankCartridge;
    }

    /** Mantido para compatibilidade: redireciona para capa arredondada moderna. */
    public static Bitmap cartridgeWithCover(Bitmap cover) {
        return roundedCoverBitmap(cover);
    }
}
