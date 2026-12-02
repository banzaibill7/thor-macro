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
    private final Ui.SwitchRow wifiRow, btRow, rotRow, airRow;
    private final TextView brightVal, volLabel, volVal;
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
        root.setClipToPadding(false);
        root.setClipChildren(false);

        LinearLayout col = Ui.vbox(a);
        col.setClipChildren(false);
        col.setClipToPadding(false);
        int cp = Ui.dp(a, 4);
        col.setPadding(cp, Ui.dp(a, 2), cp, Ui.dp(a, 14));
        root.addView(col, Ui.lp(Ui.MATCH, Ui.WRAP));

        // ==================== 1. CONECTIVIDADE ====================
        col.addView(Ui.settingsHeader(a, "CONECTIVIDADE"), Ui.lp(Ui.MATCH, Ui.WRAP));
        LinearLayout connGroup = Ui.settingsGroup(a);

        wifiRow = Ui.switchRow(a, "Wi-Fi", "Desligado", this::toggleWifi);
        wifiRow.setOnLongClickListener(v -> {
            a.openSettings(Settings.ACTION_WIFI_SETTINGS);
            return true;
        });
        connGroup.addView(wifiRow.view, Ui.lp(Ui.MATCH, Ui.WRAP));
        connGroup.addView(Ui.settingsDivider(a));

        btRow = Ui.switchRow(a, "Bluetooth", null, this::toggleBt);
        btRow.setOnLongClickListener(v -> {
            a.openSettings(Settings.ACTION_BLUETOOTH_SETTINGS);
            return true;
        });
        connGroup.addView(btRow.view, Ui.lp(Ui.MATCH, Ui.WRAP));
        connGroup.addView(Ui.settingsDivider(a));

        airRow = Ui.switchRow(a, "Modo Avião", null, this::toggleAirplane);
        airRow.setOnLongClickListener(v -> {
            a.openSettings(Settings.ACTION_AIRPLANE_MODE_SETTINGS);
            return true;
        });
        connGroup.addView(airRow.view, Ui.lp(Ui.MATCH, Ui.WRAP));
        col.addView(connGroup, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 2, 0, 2, 6));

        // ==================== 2. TELA E SOM ====================
        col.addView(Ui.settingsHeader(a, "TELA E SOM"), Ui.lp(Ui.MATCH, Ui.WRAP));
        LinearLayout avGroup = Ui.settingsGroup(a);

        // Brilho da tela de baixo
        LinearLayout bHead = Ui.hbox(a);
        bHead.setPadding(Ui.dp(a, 12), Ui.dp(a, 8), Ui.dp(a, 12), Ui.dp(a, 2));
        TextView bTitle = Ui.text(a, "Brilho (tela de baixo)", 9f, Ui.C0);
        bTitle.setTypeface(Ui.fontBold);
        brightVal = Ui.text(a, "50%", 8.5f, 0xFF8CD8FF);
        brightVal.setTypeface(Ui.fontBold);
        bHead.addView(bTitle, Ui.lpw(1f));
        bHead.addView(brightVal, Ui.lp(Ui.WRAP, Ui.WRAP));
        avGroup.addView(bHead, Ui.lp(Ui.MATCH, Ui.WRAP));

        bright = seek(100);
        avGroup.addView(bright, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 4, 2, 4, 6));
        bright.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                brightVal.setText(p + "%");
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

        avGroup.addView(Ui.settingsDivider(a));

        // Volume da tela de baixo
        LinearLayout vHead = Ui.hbox(a);
        vHead.setPadding(Ui.dp(a, 12), Ui.dp(a, 8), Ui.dp(a, 12), Ui.dp(a, 2));
        volLabel = Ui.text(a, "Volume (tela de baixo)", 9f, Ui.C0);
        volLabel.setTypeface(Ui.fontBold);
        volVal = Ui.text(a, "8/15", 8.5f, 0xFF8CD8FF);
        volVal.setTypeface(Ui.fontBold);
        vHead.addView(volLabel, Ui.lpw(1f));
        vHead.addView(volVal, Ui.lp(Ui.WRAP, Ui.WRAP));
        avGroup.addView(vHead, Ui.lp(Ui.MATCH, Ui.WRAP));

        volume = seek(15);
        avGroup.addView(volume, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 4, 2, 4, 6));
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

        avGroup.addView(Ui.settingsDivider(a));

        rotRow = Ui.switchRow(a, "Rotação automática", null, this::toggleRotation);
        rotRow.setOnLongClickListener(v -> {
            a.openSettings(Settings.ACTION_DISPLAY_SETTINGS);
            return true;
        });
        avGroup.addView(rotRow.view, Ui.lp(Ui.MATCH, Ui.WRAP));
        col.addView(avGroup, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 2, 0, 2, 6));

        // ==================== 3. LAUNCHER ====================
        systemSection = new SystemTab(a);
        systemSection.buildLauncherGroup(col);

        // ==================== 4. SCRAPER (STEAMGRIDDB) ====================
        scraperSection = new ScraperSection(a, col);

        // ==================== 5. SHIZUKU, ANDROID, ENERGIA E SOBRE ====================
        systemSection.buildSystemGroups(col);
    }

    void scrollToScraper() {
        root.post(() -> root.smoothScrollTo(0, scraperSection.anchor().getTop()));
    }

    void scrollToSystem() {
        root.post(() -> root.smoothScrollTo(0, systemSection.anchor().getTop()));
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
        wifiRow.setChecked(on);
        if (!on) {
            cachedSsid = null;
            wifiRow.setSubtitle("Desligado");
            return;
        }
        if (!wifiConnected()) {
            cachedSsid = null;
            wifiRow.setSubtitle("Sem rede");
            return;
        }
        String ssid = localSsid();
        if (ssid != null) {
            cachedSsid = ssid;
            wifiRow.setSubtitle(ssid);
            return;
        }
        wifiRow.setSubtitle(cachedSsid != null ? cachedSsid : "Conectado");
        if (Sh.ready()) {
            Sh.exec("cmd wifi status", r -> {
                if (!r.ok()) return;
                Matcher m = WIFI_STATUS_SSID.matcher(r.out);
                if (m.find()) {
                    cachedSsid = m.group(1);
                    if (wifiOn() && wifiConnected()) {
                        wifiRow.setSubtitle(cachedSsid);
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
        volLabel.setText(hp ? "Volume (fone)" : "Volume (tela de baixo)");
        volVal.setText(val + "/15");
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
        btRow.setChecked(btOn());
        rotRow.setChecked(rotOn());
        airRow.setChecked(airOn());

        int bPct = DisplayBrightness.getPercent(a, a.myDisplayId());
        bright.setProgress(bPct);
        brightVal.setText(bPct + "%");

        boolean hp = headphonesConnected();
        int v = readBottomVolume(hp);
        volume.setProgress(v);
        updateVolLabel(v, hp);
        scraperSection.refresh();
        systemSection.refresh();
        updating = false;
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
