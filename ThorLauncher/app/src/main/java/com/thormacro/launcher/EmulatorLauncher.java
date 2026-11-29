package com.thormacro.launcher;

import android.content.ComponentName;
import android.content.Intent;
import android.net.Uri;

import java.io.File;

/** Inicia ROMs diretamente no emulador configurado, na tela de baixo do Thor. */
public final class EmulatorLauncher {
    private EmulatorLauncher() {}

    public static void launch(LauncherActivity a, Platforms.Spec spec, RomStore.Game game) {
        Platforms.EmuPreset emu = Platforms.resolveEmulator(a, spec);
        if (emu == null) {
            Ui.toast(a, "Nenhum emulador instalado para " + spec.name + ". Instale um ou escolha em Select.");
            return;
        }
        File file = new File(game.path);
        if (!file.exists()) {
            Ui.toast(a, "Arquivo nao encontrado: " + game.fileName);
            return;
        }

        Uri contentUri = RomProvider.uriFor(a, file);
        Intent intent = buildIntent(a, emu, file, contentUri);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            a.grantUriPermission(emu.pkg, contentUri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (Throwable ignored) {
        }

        try {
            a.startOn(intent, a.myDisplayId());
        } catch (Throwable t) {
            // Fallback: abre via ACTION_VIEW generico no pacote do emulador
            try {
                Intent fb = new Intent(Intent.ACTION_VIEW)
                        .setDataAndType(contentUri, "application/octet-stream")
                        .setPackage(emu.pkg)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
                a.startOn(fb, a.myDisplayId());
            } catch (Throwable t2) {
                Ui.toast(a, "Erro ao abrir no " + emu.name + ": " + t2.getMessage());
            }
        }
    }

    private static Intent buildIntent(LauncherActivity a, Platforms.EmuPreset emu, File file, Uri contentUri) {
        Intent i;
        String path = file.getAbsolutePath();
        switch (emu.kind) {
            case "retroarch": {
                i = new Intent(Intent.ACTION_MAIN);
                i.setComponent(new ComponentName(emu.pkg, emu.activity));
                i.putExtra("ROM", path);
                i.putExtra("LIBRETRO", "/data/data/" + emu.pkg + "/cores/" + emu.core);
                i.putExtra("CONFIGFILE", "/storage/emulated/0/Android/data/" + emu.pkg + "/files/retroarch.cfg");
                i.putExtra("QUITFOCUS", true);
                return i;
            }
            case "dolphin": {
                i = new Intent(Intent.ACTION_MAIN);
                i.setComponent(new ComponentName(emu.pkg, emu.activity));
                i.putExtra("AutoStartFile", contentUri.toString());
                return i;
            }
            case "duckstation":
            case "nethersx2": {
                i = new Intent(Intent.ACTION_MAIN);
                i.setComponent(new ComponentName(emu.pkg, emu.activity));
                i.putExtra("bootPath", path);
                i.setData(contentUri);
                return i;
            }
            case "citra": {
                i = new Intent(Intent.ACTION_VIEW);
                i.setComponent(new ComponentName(emu.pkg, emu.activity));
                i.setData(contentUri);
                i.putExtra("GamePath", path);
                return i;
            }
            case "melonds": {
                i = new Intent(Intent.ACTION_VIEW);
                i.setComponent(new ComponentName(emu.pkg, emu.activity));
                i.putExtra("PATH", path);
                i.setData(contentUri);
                return i;
            }
            case "drastic": {
                i = new Intent(Intent.ACTION_MAIN);
                i.setComponent(new ComponentName(emu.pkg, emu.activity));
                i.putExtra("GAMEPATH", path);
                return i;
            }
            case "m64plus": {
                i = new Intent(Intent.ACTION_VIEW);
                i.setComponent(new ComponentName(emu.pkg, emu.activity));
                i.setData(contentUri);
                i.putExtra("romPath", path);
                return i;
            }
            default: {
                i = new Intent(Intent.ACTION_VIEW);
                if (emu.activity != null) {
                    i.setComponent(new ComponentName(emu.pkg, emu.activity));
                } else {
                    i.setPackage(emu.pkg);
                }
                i.setDataAndType(contentUri, "application/octet-stream");
                return i;
            }
        }
    }
}
