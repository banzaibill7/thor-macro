package com.thormacro.launcher;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.HashSet;
import java.util.Set;

public final class Prefs {
    public static final String OVERLAY = "overlay";
    public static final String AUTOMOVE = "automove";
    public static final String UI_SOUNDS = "ui_sounds";
    public static final String UI_ANIMATIONS = "ui_animations";
    public static final String PINNED_PLAT = "pinned_plat";
    public static final String PINNED_ROM = "pinned_rom";
    public static final String PINNED_TITLE = "pinned_title";
    public static final String PINNED_COVER = "pinned_cover";
    public static final String RA_USER = "ra_user";
    public static final String RA_KEY = "ra_key";
    public static final String ADVANCED_MODE = "advanced_mode";
    public static final String BG_THEME = "bg_theme";
    public static final String BRIGHT_KEY = "bright_key";
    public static final String BOTTOM_DISPLAY = "bottom_display";

    private Prefs() {}

    /** Modo avancado (recursos dependentes do Shizuku): ligado por padrao em tela dupla (Thor), desligado em tela unica. */
    public static boolean isAdvancedMode(Context c) {
        SharedPreferences p = sp(c);
        if (p.contains(ADVANCED_MODE)) return p.getBoolean(ADVANCED_MODE, false);
        return DisplayUtil.isDualScreen(c);
    }

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences("thor", Context.MODE_PRIVATE);
    }

    public static Set<String> emulators(Context c) {
        return new HashSet<>(sp(c).getStringSet("emulators", new HashSet<>()));
    }

    public static boolean isEmulator(Context c, String key) {
        return emulators(c).contains(key);
    }

    public static void toggleEmulator(Context c, String key) {
        Set<String> s = emulators(c);
        if (!s.remove(key)) s.add(key);
        sp(c).edit().putStringSet("emulators", s).apply();
    }

    public static void setEmulators(Context c, Set<String> keys) {
        sp(c).edit().putStringSet("emulators", new HashSet<>(keys)).apply();
    }

    public static Set<String> androidGames(Context c) {
        return new HashSet<>(sp(c).getStringSet("android_games", new HashSet<>()));
    }

    public static boolean isAndroidGame(Context c, String key) {
        return androidGames(c).contains(key);
    }

    public static void toggleAndroidGame(Context c, String key) {
        Set<String> s = androidGames(c);
        if (!s.remove(key)) s.add(key);
        sp(c).edit().putStringSet("android_games", s).apply();
    }

    public static void setAndroidGames(Context c, Set<String> keys) {
        sp(c).edit().putStringSet("android_games", new HashSet<>(keys)).apply();
    }

    public static boolean getBool(Context c, String k, boolean def) {
        return sp(c).getBoolean(k, def);
    }

    public static void putBool(Context c, String k, boolean v) {
        sp(c).edit().putBoolean(k, v).apply();
    }

    public static int getInt(Context c, String k, int def) {
        return sp(c).getInt(k, def);
    }

    public static void putInt(Context c, String k, int v) {
        sp(c).edit().putInt(k, v).apply();
    }

    public static String getString(Context c, String k, String def) {
        return sp(c).getString(k, def);
    }

    public static void putString(Context c, String k, String v) {
        sp(c).edit().putString(k, v).apply();
    }
}
