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
    private final android.widget.FrameLayout container;
    private final ScrollView root;
    private final View connHeader, connGroup;
    private final Ui.SwitchRow wifiRow, btRow, rotRow, airRow;
    private final LinearLayout[] themeBtns = new LinearLayout[Ui.THEME_IDS.length];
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
        container = Ui.fadingEdgesWrap(a, root, 0, 58);

        LinearLayout col = Ui.vbox(a);
        col.setClipChildren(false);
        col.setClipToPadding(false);
        int cp = Ui.dp(a, 4);
        col.setPadding(cp, Ui.dp(a, 2), cp, Ui.dp(a, 58));
        root.addView(col, Ui.lp(Ui.MATCH, Ui.WRAP));

        // ==================== 1. CONECTIVIDADE (depende do Shizuku — somente Modo Avancado) ====================
        connHeader = Ui.settingsHeader(a, "CONECTIVIDADE");
        col.addView(connHeader, Ui.lp(Ui.MATCH, Ui.WRAP));
        LinearLayout cg = Ui.settingsGroup(a);
        connGroup = cg;

        wifiRow = Ui.switchRow(a, "Wi-Fi", "Desligado", this::toggleWifi);
        wifiRow.setOnLongClickListener(v -> {
            a.openSettings(Settings.ACTION_WIFI_SETTINGS);
            return true;
        });
        cg.addView(wifiRow.view, Ui.lp(Ui.MATCH, Ui.WRAP));
        cg.addView(Ui.settingsDivider(a));

        btRow = Ui.switchRow(a, "Bluetooth", null, this::toggleBt);
        btRow.setOnLongClickListener(v -> {
            a.openSettings(Settings.ACTION_BLUETOOTH_SETTINGS);
            return true;
        });
        cg.addView(btRow.view, Ui.lp(Ui.MATCH, Ui.WRAP));
        cg.addView(Ui.settingsDivider(a));

        airRow = Ui.switchRow(a, "Modo Avião", null, this::toggleAirplane);
        airRow.setOnLongClickListener(v -> {
            a.openSettings(Settings.ACTION_AIRPLANE_MODE_SETTINGS);
            return true;
        });
        cg.addView(airRow.view, Ui.lp(Ui.MATCH, Ui.WRAP));
        col.addView(cg, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 2, 0, 2, 6));

        // ==================== APARENCIA (7 cores oficiais do PSP XMB) ====================
        col.addView(Ui.settingsHeader(a, "APARÊNCIA"), Ui.lp(Ui.MATCH, Ui.WRAP));
        LinearLayout appGroup = Ui.settingsGroup(a);
        int agp = Ui.dp(a, 6);
        appGroup.setPadding(agp, agp, agp, agp);
        TextView appSub = Ui.text(a, "Cor do fundo", 8f, Ui.C1);
        appGroup.addView(appSub, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 4, 2, 4, 6));

        LinearLayout tRow = null;
        int tCols = 4;
        for (int i = 0; i < Ui.THEME_IDS.length; i++) {
            if (i % tCols == 0) {
                tRow = Ui.hbox(a);
                tRow.setClipChildren(false);
                appGroup.addView(tRow, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 0, 2, 0, 2));
            }
            final String tid = Ui.THEME_IDS[i];
            LinearLayout chip = Ui.hbox(a);
            chip.setGravity(android.view.Gravity.CENTER_VERTICAL);
            chip.setBackground(Ui.toggleBg(a));
            chip.setFocusable(true);
            chip.setClickable(true);
            chip.setPadding(Ui.dp(a, 8), Ui.dp(a, 7), Ui.dp(a, 8), Ui.dp(a, 7));

            View dot = new View(a);
            android.graphics.drawable.GradientDrawable gd = new android.graphics.drawable.GradientDrawable();
            gd.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            gd.setColor(Ui.THEME_SWATCH[i]);
            gd.setStroke(Ui.dp(a, 1), 0x88FFFFFF);
            dot.setBackground(gd);
            chip.addView(dot, Ui.margins(new LinearLayout.LayoutParams(Ui.dp(a, 14), Ui.dp(a, 14)), a, 0, 0, 6, 0));

            TextView lbl = Ui.text(a, Ui.THEME_NAMES[i], 7.8f, Ui.C0);
            Ui.markToggleText(lbl);
            lbl.setTypeface(Ui.fontBold);
            lbl.setSingleLine(true);
            chip.addView(lbl, Ui.lp(Ui.WRAP, Ui.WRAP));

            chip.setOnClickListener(v -> {
                UiSound.select();
                a.setBgTheme(tid);
                syncThemeChips();
            });
            themeBtns[i] = chip;
            tRow.addView(chip, Ui.margins(Ui.lpw(1f), a, 2, 0, 2, 0));
        }
        int rem = Ui.THEME_IDS.length % tCols;
        if (rem != 0 && tRow != null) {
            for (int k = rem; k < tCols; k++) {
                tRow.addView(new View(a), Ui.margins(Ui.lpw(1f), a, 2, 0, 2, 0));
            }
        }
        col.addView(appGroup, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 2, 0, 2, 6));

        // ==================== 2. TELA E SOM ====================
        col.addView(Ui.settingsHeader(a, "TELA E SOM"), Ui.lp(Ui.MATCH, Ui.WRAP));
        LinearLayout avGroup = Ui.settingsGroup(a);

        // Brilho (tela de baixo no Thor ou tela principal em outros aparelhos)
        boolean dual = a.myDisplayId() != android.view.Display.DEFAULT_DISPLAY;
        LinearLayout bHead = Ui.hbox(a);
        bHead.setPadding(Ui.dp(a, 12), Ui.dp(a, 8), Ui.dp(a, 12), Ui.dp(a, 2));
        TextView bTitle = Ui.text(a, dual ? "Brilho (tela de baixo)" : "Brilho", 9f, Ui.C0);
        bTitle.setTypeface(Ui.fontBold);
        brightVal = Ui.text(a, "50%", 8.5f, 0xFF1472D0);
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
                    Ui.toast(a, dual ? "Ative o Shizuku para controlar o brilho da tela de baixo"
                            : "Permita 'Modificar configurações do sistema' para controlar o brilho");
                }
            }
        });

        avGroup.addView(Ui.settingsDivider(a));

        // Volume (tela de baixo no Thor ou AudioManager.STREAM_MUSIC em outros aparelhos)
        LinearLayout vHead = Ui.hbox(a);
        vHead.setPadding(Ui.dp(a, 12), Ui.dp(a, 8), Ui.dp(a, 12), Ui.dp(a, 2));
        volLabel = Ui.text(a, dual ? "Volume (tela de baixo)" : "Volume", 9f, Ui.C0);
        volLabel.setTypeface(Ui.fontBold);
        int maxVol = maxVolume();
        volVal = Ui.text(a, "8/" + maxVol, 8.5f, 0xFF1472D0);
        volVal.setTypeface(Ui.fontBold);
        vHead.addView(volLabel, Ui.lpw(1f));
        vHead.addView(volVal, Ui.lp(Ui.WRAP, Ui.WRAP));
        avGroup.addView(vHead, Ui.lp(Ui.MATCH, Ui.WRAP));

        volume = seek(maxVol);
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
        s.setProgressTintList(ColorStateList.valueOf(0xFF289EFF));
        s.setProgressBackgroundTintList(ColorStateList.valueOf(0x3A5B7B9C));
        s.setThumbTintList(ColorStateList.valueOf(0xFF1A84EA));
        s.setFocusable(true);
        return s;
    }

    @Override
    public View view() {
        return container;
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

    private int maxVolume() {
        if (a.myDisplayId() == android.view.Display.DEFAULT_DISPLAY && audio != null) {
            return Math.max(1, audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
        }
        return 15;
    }

    private int readBottomVolume(boolean hp) {
        if (a.myDisplayId() == android.view.Display.DEFAULT_DISPLAY && audio != null) {
            return Math.max(0, audio.getStreamVolume(AudioManager.STREAM_MUSIC));
        }
        int v = Settings.System.getInt(a.getContentResolver(), volumeKey(hp), -1);
        if (v < 0 && hp) {
            v = Settings.System.getInt(a.getContentResolver(), KEY_VOL_SPEAKER, -1);
        }
        if (v < 0) v = 8;
        return Math.max(0, Math.min(15, v));
    }

    private void setBottomVolume(int val) {
        int max = maxVolume();
        int clamped = Math.max(0, Math.min(max, val));
        if (a.myDisplayId() == android.view.Display.DEFAULT_DISPLAY && audio != null) {
            try {
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, clamped, 0);
            } catch (Throwable ignored) {
            }
            return;
        }
        boolean hp = headphonesConnected();
        String key = volumeKey(hp);
        a.putSystemInt(key, clamped);
    }

    private void updateVolLabel(int val, boolean hp) {
        boolean dual = a.myDisplayId() != android.view.Display.DEFAULT_DISPLAY;
        volLabel.setText(hp ? "Volume (fone)" : (dual ? "Volume (tela de baixo)" : "Volume"));
        volVal.setText(val + "/" + maxVolume());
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
        int advVis = Prefs.isAdvancedMode(a) ? View.VISIBLE : View.GONE;
        connHeader.setVisibility(advVis);
        connGroup.setVisibility(advVis);
        if (advVis == View.VISIBLE) {
            updateWifiButton();
            btRow.setChecked(btOn());
            airRow.setChecked(airOn());
        }
        rotRow.setChecked(rotOn());
        syncThemeChips();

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

    private void syncThemeChips() {
        String cur = Prefs.getString(a, Prefs.BG_THEME, "blue");
        for (int i = 0; i < Ui.THEME_IDS.length; i++) {
            if (themeBtns[i] != null) themeBtns[i].setSelected(Ui.THEME_IDS[i].equals(cur));
        }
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
