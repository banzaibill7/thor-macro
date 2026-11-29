package com.thormacro.launcher;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Lista de apps instalados e cache de nomes/icones. */
public final class Apps {
    private Apps() {}

    public static final class Entry {
        public final String label;
        public final ComponentName cn;
        public final Drawable icon;
        public final String sortKey;
        public final String letter;

        Entry(String label, ComponentName cn, Drawable icon) {
            this.label = label;
            this.cn = cn;
            this.icon = icon;
            this.sortKey = normalize(label);
            char ch = sortKey.isEmpty() ? '#' : sortKey.charAt(0);
            this.letter = (ch >= 'A' && ch <= 'Z') ? String.valueOf(ch) : "#";
        }

        public String pkg() {
            return cn.getPackageName();
        }

        public String key() {
            return cn.flattenToString();
        }
    }

    private static final Map<String, String> LABELS = new HashMap<>();
    private static final Map<String, Drawable> ICONS = new HashMap<>();

    public static List<Entry> loadLaunchables(Context c) {
        PackageManager pm = c.getPackageManager();
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> list = pm.queryIntentActivities(i, 0);
        List<Entry> out = new ArrayList<>();
        String self = c.getPackageName();
        for (ResolveInfo ri : list) {
            ActivityInfo ai = ri.activityInfo;
            if (ai == null || self.equals(ai.packageName)) continue;
            String label = String.valueOf(ri.loadLabel(pm));
            Drawable icon;
            try {
                icon = ri.loadIcon(pm);
            } catch (Throwable t) {
                icon = pm.getDefaultActivityIcon();
            }
            out.add(new Entry(label, new ComponentName(ai.packageName, ai.name), icon));
        }
        Collections.sort(out, (x, y) -> x.sortKey.compareTo(y.sortKey));
        return out;
    }

    static String normalize(String s) {
        String n = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return n.toUpperCase(Locale.ROOT).trim();
    }

    public static synchronized String label(Context c, String pkg) {
        String l = LABELS.get(pkg);
        if (l != null) return l;
        PackageManager pm = c.getPackageManager();
        try {
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            l = String.valueOf(ai.loadLabel(pm));
        } catch (Throwable t) {
            l = pkg;
        }
        LABELS.put(pkg, l);
        return l;
    }

    /** Retorna uma copia do icone (cada View precisa da sua propria instancia). */
    public static synchronized Drawable icon(Context c, String pkg) {
        Drawable d = ICONS.get(pkg);
        if (d == null) {
            PackageManager pm = c.getPackageManager();
            try {
                d = pm.getApplicationIcon(pkg);
            } catch (Throwable t) {
                d = pm.getDefaultActivityIcon();
            }
            ICONS.put(pkg, d);
        }
        Drawable.ConstantState cs = d.getConstantState();
        return cs != null ? cs.newDrawable(c.getResources()) : d;
    }
}
