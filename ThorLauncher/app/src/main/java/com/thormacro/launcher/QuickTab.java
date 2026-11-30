package com.thormacro.launcher;

import android.content.res.ColorStateList;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import android.content.Intent;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Aba AJUSTES: Wi-Fi (com nome da rede), Bluetooth, rotacao, modo aviao, brilho e volume da tela de baixo. */
final class QuickTab implements LauncherActivity.Tab {
    private static final String KEY_VOL_SPEAKER = "secondary_screen_volume_level";
    private static final String KEY_VOL_HEADPHONES = "secondary_screen_volume_level_for_headphones";
    private static final Pattern WIFI_STATUS_SSID = Pattern.compile("Wifi is connected to \"([^\"]+)\"");

    private final LauncherActivity a;
    private final ScrollView root;
    private final TextView wifiB, btB, rotB, airB;
    private final TextView brightLabel, volLabel;
    private final SeekBar bright, volume;
    private final AudioManager audio;
    private final ScraperSection scraperSection;
    private final SystemTab systemSection;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private String cachedSsid;
    private boolean updating;

    QuickTab(LauncherActivity a) {
        this.a = a;
        audio = a.getSystemService(AudioManager.class);
        root = new ScrollView(a);
        root.setOverScrollMode(View.OVER_SCROLL_NEVER);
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

        // ---- Brilho da tela de baixo (0..100%) via IDisplayManager
        brightLabel = Ui.section(a, "BRILHO (TELA DE BAIXO)");
        col.addView(brightLabel, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 3, 6, 3, 0));
        bright = seek(100);
        col.addView(bright, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 0, 10, 0, 8));
        bright.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                brightLabel.setText("BRILHO (TELA DE BAIXO): " + p + "%");
                if (!fromUser || updating) return;
                DisplayBrightness.setPercent(a, a.myDisplayId(), p, true);
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar s) {
                if (updating) return;
                int p = s.getProgress();
                boolean ok = DisplayBrightness.setPercent(a, a.myDisplayId(), p, false);
                if (!ok && !Sh.ready()) {
                    Ui.toast(a, "Ative o Shizuku para controlar o brilho da tela de baixo");
                }
            }
        });

        // ---- Volume da tela de baixo (0..15) via secondary_screen_volume_level
        volLabel = Ui.section(a, "VOLUME (TELA DE BAIXO)");
        col.addView(volLabel, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 3, 6, 3, 0));
        volume = seek(15);
        col.addView(volume, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 0, 10, 0, 10));
        volume.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                updateVolLabel(p, headphonesConnected());
                if (!fromUser || updating) return;
                setBottomVolume(p);
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar s) {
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

        // Secao Scraper (ScreenScraper.fr) + Sistema incorporadas no final de AJUSTES
        scraperSection = new ScraperSection(a, col);
        systemSection = new SystemTab(a, col);
    }

    void scrollToScraper() {
        root.post(() -> root.smoothScrollTo(0, scraperSection.anchor().getTop()));
    }

    void scrollToSystem() {
        root.post(() -> root.smoothScrollTo(0, systemSection.anchor().getTop()));
    }

    private TextView toggle(LinearLayout row, View.OnClickListener l, String settingsAction) {
        TextView b = Ui.button(a, "", l);
        b.setBackground(Ui.toggleBg(a));
        b.setTextColor(Ui.toggleText());
        b.setTextSize(8);
        b.setMaxLines(2);
        b.setEllipsize(TextUtils.TruncateAt.END);
        b.setPadding(Ui.dp(a, 10), Ui.dp(a, 14), Ui.dp(a, 10), Ui.dp(a, 14));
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
        s.setProgressTintList(ColorStateList.valueOf(Ui.GLOW_CYAN));
        s.setProgressBackgroundTintList(ColorStateList.valueOf(0x44FFFFFF));
        s.setThumbTintList(ColorStateList.valueOf(0xFFFFFFFF));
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

    private boolean wifiOn() {
        try {
            WifiManager wm = a.getApplicationContext().getSystemService(WifiManager.class);
            return wm != null && wm.isWifiEnabled();
        } catch (Throwable t) {
            return false;
        }
    }

    private boolean wifiConnected() {
        try {
            ConnectivityManager cm = a.getSystemService(ConnectivityManager.class);
            if (cm == null) return false;
            Network n = cm.getActiveNetwork();
            NetworkCapabilities nc = n == null ? null : cm.getNetworkCapabilities(n);
            return nc != null && nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
        } catch (Throwable t) {
            return false;
        }
    }

    private String localSsid() {
        try {
            WifiManager wm = a.getApplicationContext().getSystemService(WifiManager.class);
            if (wm == null) return null;
            WifiInfo info = wm.getConnectionInfo();
            if (info == null) return null;
            String s = info.getSSID();
            if (s == null || s.isEmpty() || "<unknown ssid>".equals(s)) return null;
            if (s.startsWith("\"") && s.endsWith("\"") && s.length() >= 2) {
                s = s.substring(1, s.length() - 1);
            }
            return s.isEmpty() ? null : s;
        } catch (Throwable t) {
            return null;
        }
    }

    private void updateWifiButton() {
        boolean on = wifiOn();
        wifiB.setSelected(on);
        if (!on) {
            cachedSsid = null;
            wifiB.setText("WI-FI\nDESLIGADO");
            return;
        }
        if (!wifiConnected()) {
            cachedSsid = null;
            wifiB.setText("WI-FI\nSEM REDE");
            return;
        }
        String ssid = localSsid();
        if (ssid != null) {
            cachedSsid = ssid;
            wifiB.setText("WI-FI\n" + ssid);
            return;
        }
        wifiB.setText("WI-FI\n" + (cachedSsid != null ? cachedSsid : "CONECTADO"));
        if (Sh.ready()) {
            Sh.exec("cmd wifi status", r -> {
                if (!r.ok()) return;
                Matcher m = WIFI_STATUS_SSID.matcher(r.out);
                if (m.find()) {
                    cachedSsid = m.group(1);
                    if (wifiOn() && wifiConnected()) {
                        wifiB.setText("WI-FI\n" + cachedSsid);
                    }
                }
            });
        }
    }

    private boolean headphonesConnected() {
        if (audio == null) return false;
        try {
            for (AudioDeviceInfo d : audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
                int t = d.getType();
                if (t == AudioDeviceInfo.TYPE_WIRED_HEADSET
                        || t == AudioDeviceInfo.TYPE_WIRED_HEADPHONES
                        || t == AudioDeviceInfo.TYPE_USB_HEADSET
                        || t == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
                        || t == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
                        || t == AudioDeviceInfo.TYPE_BLE_HEADSET
                        || t == AudioDeviceInfo.TYPE_BLE_SPEAKER) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private String volumeKey(boolean hp) {
        return hp ? KEY_VOL_HEADPHONES : KEY_VOL_SPEAKER;
    }

    private int readBottomVolume(boolean hp) {
        int v = Settings.System.getInt(a.getContentResolver(), volumeKey(hp), -1);
        if (v < 0 && hp) {
            v = Settings.System.getInt(a.getContentResolver(), KEY_VOL_SPEAKER, -1);
        }
        if (v < 0) v = 8;
        return Math.max(0, Math.min(15, v));
    }

    private void setBottomVolume(int val) {
        int clamped = Math.max(0, Math.min(15, val));
        boolean hp = headphonesConnected();
        String key = volumeKey(hp);
        a.putSystemInt(key, clamped);
    }

    private void updateVolLabel(int val, boolean hp) {
        volLabel.setText((hp ? "VOLUME (FONE): " : "VOLUME (TELA DE BAIXO): ") + val + "/15");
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
        updateWifiButton();
        setToggle(btB, "BLUETOOTH", btOn());
        setToggle(rotB, "GIRAR TELA", rotOn());
        setToggle(airB, "MODO AVIAO", airOn());

        int bPct = DisplayBrightness.getPercent(a, a.myDisplayId());
        bright.setProgress(bPct);
        brightLabel.setText("BRILHO (TELA DE BAIXO): " + bPct + "%");

        boolean hp = headphonesConnected();
        int v = readBottomVolume(hp);
        volume.setProgress(v);
        updateVolLabel(v, hp);
        scraperSection.refresh();
        systemSection.refresh();
        updating = false;
    }

    private void setToggle(TextView b, String name, boolean on) {
        b.setText(name + "\n" + (on ? "LIGADO" : "DESLIGADO"));
        b.setSelected(on);
    }

    private void refreshLater() {
        handler.postDelayed(this::refresh, 700);
        handler.postDelayed(this::refresh, 2000);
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
}
