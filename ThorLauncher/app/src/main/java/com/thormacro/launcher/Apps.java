package com.thormacro.launcher;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Lista de apps instalados com icones pre-rasterizados em Bitmap (rolagem leve e sem engasgos). */
public final class Apps {
    private static final int ICON_PX = 128;

    private Apps() {}

    public static final class Entry {
        public final String label;
        public final ComponentName cn;
        public final Bitmap icon;
        public final String sortKey;

        Entry(String label, ComponentName cn, Bitmap icon) {
            this.label = label;
            this.cn = cn;
            this.icon = icon;
            this.sortKey = normalize(label);
        }

        public String pkg() {
            return cn.getPackageName();
        }

        public String key() {
            return cn.flattenToString();
        }
    }

    private static final Map<String, String> LABELS = new HashMap<>();
    private static final Map<String, Bitmap> ICONS = new HashMap<>();

    public static List<Entry> loadLaunchables(Context c) {
        PackageManager pm = c.getPackageManager();
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> list = pm.queryIntentActivities(i, 0);
        List<Entry> out = new ArrayList<>(list.size());
        String self = c.getPackageName();
        for (ResolveInfo ri : list) {
            ActivityInfo ai = ri.activityInfo;
            if (ai == null || self.equals(ai.packageName)) continue;
            String label = String.valueOf(ri.loadLabel(pm));
            Bitmap bmp;
            try {
                bmp = toBitmap(ri.loadIcon(pm), ICON_PX);
            } catch (Throwable t) {
                bmp = toBitmap(pm.getDefaultActivityIcon(), ICON_PX);
            }
            synchronized (Apps.class) {
                LABELS.put(ai.packageName, label);
                ICONS.put(ai.packageName, bmp);
            }
            out.add(new Entry(label, new ComponentName(ai.packageName, ai.name), bmp));
        }
        Collections.sort(out, (x, y) -> x.sortKey.compareTo(y.sortKey));
        return out;
    }

    static Bitmap toBitmap(Drawable d, int size) {
        if (d instanceof BitmapDrawable) {
            Bitmap b = ((BitmapDrawable) d).getBitmap();
            if (b != null && !b.isRecycled()) {
                if (b.getWidth() <= size && b.getHeight() <= size) return b;
                return Bitmap.createScaledBitmap(b, size, size, true);
            }
        }
        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        d.setBounds(0, 0, size, size);
        d.draw(canvas);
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

    public static synchronized Bitmap iconBitmap(Context c, String pkg) {
        Bitmap b = ICONS.get(pkg);
        if (b != null && !b.isRecycled()) return b;
        PackageManager pm = c.getPackageManager();
        try {
            b = toBitmap(pm.getApplicationIcon(pkg), 96);
        } catch (Throwable t) {
            b = toBitmap(pm.getDefaultActivityIcon(), 96);
        }
        ICONS.put(pkg, b);
        return b;
    }
}
