package com.thormacro.launcher;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.HashSet;
import java.util.Set;

public final class Prefs {
    public static final String OVERLAY = "overlay";
    public static final String AUTOMOVE = "automove";
    public static final String BRIGHT_KEY = "bright_key";
    public static final String BOTTOM_DISPLAY = "bottom_display";

    private Prefs() {}

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences("thor", Context.MODE_PRIVATE);
    }

    public static Set<String> favorites(Context c) {
        return new HashSet<>(sp(c).getStringSet("favs", new HashSet<>()));
    }

    public static boolean isFavorite(Context c, String key) {
        return favorites(c).contains(key);
    }

    public static void toggleFavorite(Context c, String key) {
        Set<String> s = favorites(c);
        if (!s.remove(key)) s.add(key);
        sp(c).edit().putStringSet("favs", s).apply();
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
