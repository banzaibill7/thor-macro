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
import android.widget.ScrollView;
import android.widget.TextView;

/** Aba SISTEMA: Shizuku, permissoes, barra flutuante, launcher padrao e energia. */
final class SystemTab implements LauncherActivity.Tab {
    private final LauncherActivity a;
    private final ScrollView root;
    private final TextView szStatus, overlayB, automoveB, about;

    SystemTab(LauncherActivity a) {
        this.a = a;
        root = new ScrollView(a);
        LinearLayout col = Ui.vbox(a);
        root.addView(col);

        // ---- Shizuku
        col.addView(Ui.section(a, "SHIZUKU"), full(0));
        szStatus = Ui.text(a, "", 8, Ui.C0);
        col.addView(szStatus, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 4, 10, 4, 6));
        LinearLayout r1 = Ui.hbox(a);
        r1.addView(Ui.button(a, "AUTORIZAR", v -> {
            if (!Sh.binderAlive()) Ui.toast(a, "Inicie o Shizuku primeiro");
            else Sh.requestPermission();
        }), Ui.margins(Ui.lpw(1), a, 3));
        r1.addView(Ui.button(a, "ABRIR SHIZUKU", v -> a.launchPackage(Sh.SHIZUKU_PKG)), Ui.margins(Ui.lpw(1), a, 3));
        col.addView(r1, Ui.lp(Ui.MATCH, Ui.WRAP));
        col.addView(Ui.button(a, "LIGAR DEPURACAO SEM FIO", v -> enableWirelessAdb()), full(3));
        col.addView(Ui.button(a, "CONFIGURAR PERMISSOES", v -> setupPermissions()), full(3));

        // ---- Launcher
        col.addView(Ui.section(a, "LAUNCHER"), full(10));
        overlayB = Ui.button(a, "", v -> toggleOverlay());
        col.addView(overlayB, full(3));
        automoveB = Ui.button(a, "", v -> {
            Prefs.putBool(a, Prefs.AUTOMOVE, !Prefs.getBool(a, Prefs.AUTOMOVE, true));
            refresh();
        });
        col.addView(automoveB, full(3));
        col.addView(Ui.button(a, "DEFINIR LAUNCHER PADRAO", v -> a.openSettings(Settings.ACTION_HOME_SETTINGS)), full(3));
        col.addView(Ui.button(a, "CONFIGURACOES DO ANDROID", v -> a.openSettings(Settings.ACTION_SETTINGS)), full(3));

        // ---- Energia
        col.addView(Ui.section(a, "ENERGIA"), full(10));
        LinearLayout r2 = Ui.hbox(a);
        r2.addView(Ui.button(a, "TELA\nOFF", v -> {
            if (a.requireShizuku()) Sh.exec("input keyevent 223", null);
        }), Ui.margins(Ui.lpw(1), a, 3));
        r2.addView(Ui.button(a, "REINI-\nCIAR", v -> power("Reiniciar o aparelho?", "svc power reboot")),
                Ui.margins(Ui.lpw(1), a, 3));
        r2.addView(Ui.button(a, "DESLI-\nGAR", v -> power("Desligar o aparelho?", "svc power shutdown")),
                Ui.margins(Ui.lpw(1), a, 3));
        col.addView(r2, Ui.lp(Ui.MATCH, Ui.WRAP));

        // ---- Sobre
        col.addView(Ui.section(a, "SOBRE"), full(10));
        about = Ui.text(a, "", 7, Ui.C1);
        col.addView(about, Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 4, 10, 4, 20));
    }

    private LinearLayout.LayoutParams full(int topDp) {
        return Ui.margins(Ui.lp(Ui.MATCH, Ui.WRAP), a, 3, topDp, 3, 3);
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

    void refresh() {
        if (Sh.ready()) {
            szStatus.setText("ATIVO E AUTORIZADO.");
        } else if (Sh.binderAlive()) {
            szStatus.setText("ATIVO, MAS SEM AUTORIZACAO.\nToque em AUTORIZAR. Se a janela nao aparecer, "
                    + "autorize o Thor Macro dentro do app Shizuku.");
        } else {
            szStatus.setText("DESLIGADO.\nDepois de reiniciar o aparelho:\n1) LIGAR DEPURACAO SEM FIO\n"
                    + "2) ABRIR SHIZUKU e tocar em Iniciar.");
        }
        overlayB.setText("BARRA FLUTUANTE: " + (OverlayService.running ? "LIGADA" : "DESLIGADA"));
        overlayB.setSelected(OverlayService.running);
        boolean am = Prefs.getBool(a, Prefs.AUTOMOVE, true);
        automoveB.setText("TRAZER APPS PARA BAIXO AO ABRIR: " + (am ? "SIM" : "NAO"));
        automoveB.setSelected(am);
        String ver = "?";
        try {
            ver = a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionName;
        } catch (Throwable ignored) {
        }
        about.setText("Thor Macro Launcher v" + ver + "\nTela deste launcher: display " + a.myDisplayId()
                + "\nL1/R1: abas | LT/RT: sub-abas | Select: editar | X/Y: menu do app.");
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
                + "echo '> Modificar configuracoes (brilho/rotacao)'; appops set " + p + " WRITE_SETTINGS allow 2>&1\n"
                + "echo '> Sobrepor apps (barra flutuante)'; appops set " + p + " SYSTEM_ALERT_WINDOW allow 2>&1\n"
                + "echo '> Mostrar notificacoes'; pm grant " + p + " android.permission.POST_NOTIFICATIONS 2>&1\n"
                + "echo '> Nome da rede Wi-Fi'; pm grant " + p + " android.permission.ACCESS_FINE_LOCATION 2>&1\n"
                + "echo '> Ler notificacoes (aba AVISOS)'; cmd notification allow_listener " + Sh.q(listener) + " 2>&1\n"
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
