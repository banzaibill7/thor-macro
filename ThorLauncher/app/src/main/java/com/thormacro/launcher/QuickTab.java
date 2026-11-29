package com.thormacro.launcher;

import android.content.ContentResolver;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.media.AudioManager;
import android.net.wifi.WifiManager;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** Aba AJUSTES: Wi-Fi, Bluetooth, rotacao, modo aviao, brilho, volume e atalhos. */
final class QuickTab implements LauncherActivity.Tab {
    private static final String DEFAULT_BRIGHT_KEY = "screen_brightness";

    private final LauncherActivity a;
    private final ScrollView root;
    private final TextView wifiB, btB, rotB, airB, brightKeyB;
    private final SeekBar bright, volume;
    private final AudioManager audio;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private int pendingBright = -1;
    private boolean updating;

    private final Runnable applyBright = new Runnable() {
        @Override
        public void run() {
            if (pendingBright < 0) return;
            String key = brightKey();
            if (DEFAULT_BRIGHT_KEY.equals(key)) {
                a.putSystemInt(Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
            }
            a.putSystemInt(key, pendingBright);
            pendingBright = -1;
        }
    };

    QuickTab(LauncherActivity a) {
        this.a = a;
        audio = a.getSystemService(AudioManager.class);
        root = new ScrollView(a);
        LinearLayout col = Ui.vbox(a);
        root.addView(col);

        LinearLayout row1 = Ui.hbox(a);
        wifiB = toggle(row1, v -> toggleWifi(), Settings.ACTION_WIFI_SETTINGS);
        btB = toggle(row1, v -> toggleBt(), Settings.ACTION_BLUETOOTH_SETTINGS);
        col.addView(row1, Ui.lp(Ui.MATCH, Ui.WRAP));
        LinearLayout row2 = Ui.hbox(a);
        rotB = toggle(row2, v -> toggleRotation(), Settings.ACTION_DISPLAY_SETTINGS);
        airB = toggle(row2, v -> toggleAirplane(), Settings.ACTION_AIRPLANE_MODE_SETTINGS);
        col.addView(row2, Ui.lp(Ui.MATCH, Ui.WRAP));
        col.addView(Ui.text(a, "Segure um botao para abrir a configuracao dele.", 7, Ui.C1),
                Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 4, 4, 4, 8));

        col.addView(Ui.section(a, "BRILHO"), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 3, 6, 3, 0));
        bright = seek(255);
        col.addView(bright, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 0, 10, 0, 6));
        bright.setOnSeekBarChangeListener(new SimpleSeek() {
            @Override
            public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                if (!fromUser || updating) return;
                pendingBright = p;
                handler.removeCallbacks(applyBright);
                handler.postDelayed(applyBright, 150);
            }
        });
        brightKeyB = Ui.button(a, "", v -> chooseBrightKey());
        brightKeyB.setTextSize(7);
        col.addView(brightKeyB, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 3, 0, 3, 6));

        col.addView(Ui.section(a, "VOLUME (MIDIA)"), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 3, 6, 3, 0));
        volume = seek(audio != null ? audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC) : 15);
        col.addView(volume, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 0, 10, 0, 10));
        volume.setOnSeekBarChangeListener(new SimpleSeek() {
            @Override
            public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                if (!fromUser || updating || audio == null) return;
                try {
                    audio.setStreamVolume(AudioManager.STREAM_MUSIC, p, 0);
                } catch (Throwable t) {
                    Ui.toast(a, "Nao foi possivel mudar o volume (Nao Perturbe?)");
                }
            }
        });

        col.addView(Ui.section(a, "CONFIGURACOES"), Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 3, 6, 3, 6));
        String[][] links = {
                {"WI-FI", Settings.ACTION_WIFI_SETTINGS},
                {"BLUETOOTH", Settings.ACTION_BLUETOOTH_SETTINGS},
                {"TELA", Settings.ACTION_DISPLAY_SETTINGS},
                {"SOM", Settings.ACTION_SOUND_SETTINGS},
                {"BATERIA", Intent.ACTION_POWER_USAGE_SUMMARY},
                {"ARMAZENAM.", Settings.ACTION_INTERNAL_STORAGE_SETTINGS},
                {"APPS", Settings.ACTION_APPLICATION_SETTINGS},
                {"TUDO", Settings.ACTION_SETTINGS},
        };
        LinearLayout row = null;
        for (int i = 0; i < links.length; i++) {
            if (i % 2 == 0) {
                row = Ui.hbox(a);
                col.addView(row, Ui.lp(Ui.MATCH, Ui.WRAP));
            }
            final String action = links[i][1];
            TextView b = Ui.button(a, links[i][0], v -> a.openSettings(action));
            b.setTextSize(8);
            row.addView(b, Ui.margins(Ui.lpw(1), a, 3));
        }
    }

    private TextView toggle(LinearLayout row, View.OnClickListener l, String settingsAction) {
        TextView b = Ui.button(a, "", l);
        b.setTextSize(8);
        b.setPadding(Ui.dp(a, 6), Ui.dp(a, 16), Ui.dp(a, 6), Ui.dp(a, 16));
        b.setOnLongClickListener(v -> {
            a.openSettings(settingsAction);
            return true;
        });
        row.addView(b, Ui.margins(Ui.lpw(1), a, 3));
        return b;
    }

    private SeekBar seek(int max) {
        SeekBar s = new SeekBar(a);
        s.setMax(max);
        s.setProgressTintList(ColorStateList.valueOf(Ui.C0));
        s.setProgressBackgroundTintList(ColorStateList.valueOf(Ui.C1));
        s.setThumbTintList(ColorStateList.valueOf(Ui.C0));
        s.setFocusable(true);
        return s;
    }

    @Override
    public View view() {
        return root;
    }

    @Override
    public void onShow() {
        refresh();
    }

    @Override
    public void onHide() {
    }

    private String brightKey() {
        return Prefs.getString(a, Prefs.BRIGHT_KEY, DEFAULT_BRIGHT_KEY);
    }

    private boolean wifiOn() {
        try {
            WifiManager wm = a.getApplicationContext().getSystemService(WifiManager.class);
            return wm != null && wm.isWifiEnabled();
        } catch (Throwable t) {
            return false;
        }
    }

    private boolean btOn() {
        return Settings.Global.getInt(a.getContentResolver(), "bluetooth_on", 0) == 1;
    }

    private boolean rotOn() {
        return Settings.System.getInt(a.getContentResolver(), Settings.System.ACCELEROMETER_ROTATION, 0) == 1;
    }

    private boolean airOn() {
        return Settings.Global.getInt(a.getContentResolver(), Settings.Global.AIRPLANE_MODE_ON, 0) == 1;
    }

    void refresh() {
        updating = true;
        setToggle(wifiB, "WI-FI", wifiOn());
        setToggle(btB, "BLUETOOTH", btOn());
        setToggle(rotB, "GIRAR TELA", rotOn());
        setToggle(airB, "MODO AVIAO", airOn());
        ContentResolver cr = a.getContentResolver();
        int b = Settings.System.getInt(cr, brightKey(), 128);
        bright.setMax(Math.max(255, b));
        bright.setProgress(b);
        if (audio != null) volume.setProgress(audio.getStreamVolume(AudioManager.STREAM_MUSIC));
        brightKeyB.setText("CHAVE DO BRILHO: " + brightKey());
        updating = false;
    }

    private void setToggle(TextView b, String name, boolean on) {
        b.setText(name + "\n" + (on ? "LIGADO" : "DESLIGADO"));
        b.setSelected(on);
    }

    private void refreshLater() {
        handler.postDelayed(this::refresh, 1200);
    }

    private void toggleWifi() {
        if (!a.requireShizuku()) return;
        Sh.exec("svc wifi " + (wifiOn() ? "disable" : "enable"), r -> refreshLater());
    }

    private void toggleBt() {
        if (!a.requireShizuku()) return;
        String op = btOn() ? "disable" : "enable";
        Sh.exec("cmd bluetooth_manager " + op + " || svc bluetooth " + op, r -> refreshLater());
    }

    private void toggleAirplane() {
        if (!a.requireShizuku()) return;
        Sh.exec("cmd connectivity airplane-mode " + (airOn() ? "disable" : "enable"), r -> {
            if (!r.ok()) Ui.toast(a, r.all());
            refreshLater();
        });
    }

    private void toggleRotation() {
        if (a.putSystemInt(Settings.System.ACCELEROMETER_ROTATION, rotOn() ? 0 : 1)) refreshLater();
    }

    /** Lista as chaves de brilho do sistema (o Thor pode ter uma separada para a tela de baixo). */
    private void chooseBrightKey() {
        if (!a.requireShizuku()) return;
        Sh.exec("settings list system | grep -i bright", r -> {
            List<String> keys = new ArrayList<>();
            List<String> labels = new ArrayList<>();
            for (String line : r.out.split("\n")) {
                int eq = line.indexOf('=');
                if (eq <= 0) continue;
                keys.add(line.substring(0, eq).trim());
                labels.add(line.trim());
            }
            if (keys.isEmpty()) {
                Ui.toast(a, "Nenhuma chave de brilho encontrada");
                return;
            }
            Ui.menu(a, "QUAL CHAVE O SLIDER CONTROLA?", labels.toArray(new String[0]), i -> {
                Prefs.putString(a, Prefs.BRIGHT_KEY, keys.get(i));
                refresh();
            });
        });
    }

    private abstract static class SimpleSeek implements SeekBar.OnSeekBarChangeListener {
        @Override
        public void onStartTrackingTouch(SeekBar s) {
        }

        @Override
        public void onStopTrackingTouch(SeekBar s) {
        }
    }
}
