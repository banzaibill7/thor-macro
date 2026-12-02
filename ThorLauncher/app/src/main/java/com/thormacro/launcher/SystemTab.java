package com.thormacro.launcher;

import android.Manifest;
import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.provider.Settings;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Secoes de sistema (Shizuku, Launcher, Energia, Sobre) incorporadas no final da aba AJUSTES. */
final class SystemTab {
    private final LauncherActivity a;
    private View anchor;
    private TextView szStatus, about;
    private Ui.SwitchRow overlayRow, automoveRow, soundsRow, animsRow;

    SystemTab(LauncherActivity a) {
        this.a = a;
    }

    /** Grupo LAUNCHER com chaves deslizantes estilo Android/iOS. */
    void buildLauncherGroup(LinearLayout col) {
        col.addView(Ui.settingsHeader(a, "LAUNCHER"), Ui.lp(Ui.MATCH, Ui.WRAP));
        LinearLayout group = Ui.settingsGroup(a);

        overlayRow = Ui.switchRow(a, "Barra flutuante", "Game Companion (Guia e Tradução)", this::toggleOverlay);
        group.addView(overlayRow.view, Ui.lp(Ui.MATCH, Ui.WRAP));
        group.addView(Ui.settingsDivider(a));

        automoveRow = Ui.switchRow(a, "Trazer apps para baixo", "Move automaticamente para a tela inferior", () -> {
            Prefs.putBool(a, Prefs.AUTOMOVE, !Prefs.getBool(a, Prefs.AUTOMOVE, true));
            refresh();
        });
        group.addView(automoveRow.view, Ui.lp(Ui.MATCH, Ui.WRAP));
        group.addView(Ui.settingsDivider(a));

        soundsRow = Ui.switchRow(a, "Sons da interface", "Toques ao navegar e selecionar", () -> {
            boolean next = !Prefs.getBool(a, Prefs.UI_SOUNDS, true);
            UiSound.setEnabled(a, next);
            if (next) UiSound.select();
            refresh();
        });
        group.addView(soundsRow.view, Ui.lp(Ui.MATCH, Ui.WRAP));
        group.addView(Ui.settingsDivider(a));

        animsRow = Ui.switchRow(a, "Animações da interface", "Desative em aparelhos mais fracos", () -> {
            boolean next = !Prefs.getBool(a, Prefs.UI_ANIMATIONS, true);
            Ui.setAnimationsEnabled(a, next);
            a.onAnimationsChanged();
            refresh();
        });
        group.addView(animsRow.view, Ui.lp(Ui.MATCH, Ui.WRAP));
        group.addView(Ui.settingsDivider(a));

        group.addView(Ui.actionRow(a, "Definir launcher padrão", null,
                v -> a.openSettings(Settings.ACTION_HOME_SETTINGS)), Ui.lp(Ui.MATCH, Ui.WRAP));

        col.addView(group, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 2, 0, 2, 6));
    }

    /** Grupos SHIZUKU, ATALHOS DO ANDROID, ENERGIA e SOBRE. */
    void buildSystemGroups(LinearLayout col) {
        // ---- Shizuku e Permissoes
        TextView shizukuHeader = Ui.settingsHeader(a, "SHIZUKU E PERMISSÕES");
        anchor = shizukuHeader;
        col.addView(shizukuHeader, Ui.lp(Ui.MATCH, Ui.WRAP));

        LinearLayout szGroup = Ui.settingsGroup(a);
        szStatus = Ui.text(a, "", 7.8f, Ui.C1);
        szGroup.addView(szStatus, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 10, 6, 10, 6));

        LinearLayout r1 = Ui.hbox(a);
        r1.addView(Ui.button(a, "AUTORIZAR", v -> {
            if (!Sh.binderAlive()) Ui.toast(a, "Inicie o Shizuku primeiro");
            else Sh.requestPermission();
        }), Ui.margins(Ui.lpw(1), a, 4, 2, 4, 6));
        r1.addView(Ui.button(a, "ABRIR SHIZUKU", v -> a.launchPackage(Sh.SHIZUKU_PKG)),
                Ui.margins(Ui.lpw(1), a, 4, 2, 4, 6));
        szGroup.addView(r1, Ui.lp(Ui.MATCH, Ui.WRAP));

        szGroup.addView(Ui.settingsDivider(a));
        szGroup.addView(Ui.actionRow(a, "Ligar depuração sem fio", "Ativa ADB Wi-Fi para iniciar o Shizuku",
                v -> enableWirelessAdb()), Ui.lp(Ui.MATCH, Ui.WRAP));
        szGroup.addView(Ui.settingsDivider(a));
        szGroup.addView(Ui.actionRow(a, "Configurar permissões", "Concede todas as permissões via Shizuku",
                v -> setupPermissions()), Ui.lp(Ui.MATCH, Ui.WRAP));
        col.addView(szGroup, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 2, 0, 2, 6));

        // ---- Atalhos do Android
        col.addView(Ui.settingsHeader(a, "ANDROID"), Ui.lp(Ui.MATCH, Ui.WRAP));
        LinearLayout androidGroup = Ui.settingsGroup(a);
        int ap = Ui.dp(a, 6);
        androidGroup.setPadding(ap, ap, ap, ap);
        String[][] links = {
                {"WI-FI", Settings.ACTION_WIFI_SETTINGS},
                {"BLUETOOTH", Settings.ACTION_BLUETOOTH_SETTINGS},
                {"TELA", Settings.ACTION_DISPLAY_SETTINGS},
                {"SOM", Settings.ACTION_SOUND_SETTINGS},
                {"BATERIA", Intent.ACTION_POWER_USAGE_SUMMARY},
                {"ARMAZENAM.", Settings.ACTION_INTERNAL_STORAGE_SETTINGS},
                {"APPS", Settings.ACTION_APPLICATION_SETTINGS},
                {"TODAS AS CONFIGS", Settings.ACTION_SETTINGS},
        };
        LinearLayout row = null;
        for (int i = 0; i < links.length; i++) {
            if (i % 2 == 0) {
                row = Ui.hbox(a);
                androidGroup.addView(row, Ui.lp(Ui.MATCH, Ui.WRAP));
            }
            final String action = links[i][1];
            TextView b = Ui.button(a, links[i][0], v -> a.openSettings(action));
            b.setTextSize(8);
            row.addView(b, Ui.margins(Ui.lpw(1), a, 3));
        }
        col.addView(androidGroup, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 2, 0, 2, 6));

        // ---- Energia
        col.addView(Ui.settingsHeader(a, "ENERGIA"), Ui.lp(Ui.MATCH, Ui.WRAP));
        LinearLayout powerGroup = Ui.settingsGroup(a);
        powerGroup.setPadding(ap, ap, ap, ap);
        LinearLayout r2 = Ui.hbox(a);
        r2.addView(Ui.button(a, "TELA\nOFF", v -> {
            if (a.requireShizuku()) Sh.exec("input keyevent 223", null);
        }), Ui.margins(Ui.lpw(1), a, 3));
        r2.addView(Ui.button(a, "REINI-\nCIAR", v -> power("Reiniciar o aparelho?", "svc power reboot")),
                Ui.margins(Ui.lpw(1), a, 3));
        r2.addView(Ui.button(a, "DESLI-\nGAR", v -> power("Desligar o aparelho?", "svc power shutdown")),
                Ui.margins(Ui.lpw(1), a, 3));
        powerGroup.addView(r2, Ui.lp(Ui.MATCH, Ui.WRAP));
        col.addView(powerGroup, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 2, 0, 2, 6));

        // ---- Sobre
        col.addView(Ui.settingsHeader(a, "SOBRE"), Ui.lp(Ui.MATCH, Ui.WRAP));
        about = Ui.text(a, "", 7.2f, Ui.C1);
        col.addView(about, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 10, 2, 10, 20));
    }

    View anchor() {
        return anchor;
    }

    void refresh() {
        if (szStatus != null) {
            if (Sh.ready()) {
                szStatus.setText("Status: Ativo e autorizado");
            } else if (Sh.binderAlive()) {
                szStatus.setText("Status: Ativo, mas sem autorização.\nToque em AUTORIZAR ou autorize dentro do app Shizuku.");
            } else {
                szStatus.setText("Status: Desligado.\n1) Ligue a depuração sem fio  2) Abra o Shizuku e toque em Iniciar.");
            }
        }
        if (overlayRow != null) overlayRow.setChecked(OverlayService.running);
        if (automoveRow != null) automoveRow.setChecked(Prefs.getBool(a, Prefs.AUTOMOVE, true));
        if (soundsRow != null) soundsRow.setChecked(Prefs.getBool(a, Prefs.UI_SOUNDS, true));
        if (animsRow != null) animsRow.setChecked(Prefs.getBool(a, Prefs.UI_ANIMATIONS, true));
        if (about != null) {
            String ver = "?";
            try {
                ver = a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionName;
            } catch (Throwable ignored) {
            }
            about.setText("Thor Macro Launcher v" + ver + "  •  Display " + a.myDisplayId()
                    + "\nB: ok | A: voltar | X: avisos | Y: menu | L1/R1: dock | LT/RT: sub-abas | Sel.: editar");
        }
    }

    private void power(String question, String cmd) {
        if (!a.requireShizuku()) return;
        Ui.confirm(a, question, () -> Sh.exec(cmd, r -> {
            if (!r.ok()) Ui.toast(a, r.all());
        }));
    }

    private void enableWirelessAdb() {
        if (a.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED) {
            try {
                ContentResolver cr = a.getContentResolver();
                Settings.Global.putInt(cr, "adb_enabled", 1);
                Settings.Global.putInt(cr, "adb_wifi_enabled", 1);
                Ui.toast(a, "Depuracao sem fio ligada. Agora abra o Shizuku e toque em Iniciar.");
                return;
            } catch (Throwable t) {
                Ui.toast(a, "Falhou: " + t.getMessage());
            }
        } else {
            Ui.toast(a, "Use CONFIGURAR PERMISSOES uma vez (com o Shizuku ativo) para liberar este botao.");
        }
        Intent i = new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
                .putExtra(":settings:fragment_args_key", "toggle_adb_wireless");
        a.openNewTask(i);
    }

    private void setupPermissions() {
        if (!a.requireShizuku()) return;
        String p = a.getPackageName();
        String listener = new ComponentName(a, NotifListener.class).flattenToString();
        String s = "echo '> Configuracoes seguras (botao de depuracao sem fio)'; pm grant " + p + " android.permission.WRITE_SECURE_SETTINGS 2>&1\n"
                + "echo '> Modificar configuracoes (brilho/rotacao/volume)'; appops set " + p + " WRITE_SETTINGS allow 2>&1\n"
                + "echo '> Sobrepor apps (barra flutuante)'; appops set " + p + " SYSTEM_ALERT_WINDOW allow 2>&1\n"
                + "echo '> Acesso a arquivos (ROMs interno/microSD)'; appops set " + p + " MANAGE_EXTERNAL_STORAGE allow 2>&1\n"
                + "echo '> Mostrar notificacoes'; pm grant " + p + " android.permission.POST_NOTIFICATIONS 2>&1\n"
                + "echo '> Nome da rede Wi-Fi'; pm grant " + p + " android.permission.ACCESS_FINE_LOCATION 2>&1\n"
                + "echo '> Ler notificacoes (botao X)'; cmd notification allow_listener " + Sh.q(listener) + " 2>&1\n"
                + "echo '> Sem restricao de bateria'; cmd deviceidle whitelist +" + p + " 2>&1\n"
                + "echo '> Shizuku: permite iniciar no boot'; pm grant " + Sh.SHIZUKU_PKG + " android.permission.WRITE_SECURE_SETTINGS 2>&1\n"
                + "echo; echo 'Pronto.'";
        Sh.exec(s, r -> {
            Ui.info(a, "PERMISSOES", r.all());
            refresh();
        });
    }

    private void toggleOverlay() {
        if (OverlayService.running) {
            OverlayService.stop(a);
            Prefs.putBool(a, Prefs.OVERLAY, false);
            Sh.later(this::refresh, 300);
            return;
        }
        if (!Settings.canDrawOverlays(a)) {
            if (Sh.ready()) {
                Sh.exec("appops set " + a.getPackageName() + " SYSTEM_ALERT_WINDOW allow", r -> Sh.later(() -> {
                    if (Settings.canDrawOverlays(a)) startOverlay();
                    else Ui.toast(a, "Nao foi possivel liberar a sobreposicao");
                }, 300));
            } else {
                a.openNewTask(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + a.getPackageName())));
            }
            return;
        }
        startOverlay();
    }

    private void startOverlay() {
        Prefs.putBool(a, Prefs.OVERLAY, true);
        OverlayService.start(a);
        Sh.later(this::refresh, 500);
    }
}
