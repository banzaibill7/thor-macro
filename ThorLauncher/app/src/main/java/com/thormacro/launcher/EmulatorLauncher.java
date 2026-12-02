package com.thormacro.launcher;

import android.content.ComponentName;
import android.content.Intent;
import android.net.Uri;

import java.io.File;

/** Inicia ROMs diretamente no emulador configurado (usando os intents do NeoStation), na tela de baixo. */
public final class EmulatorLauncher {
    private EmulatorLauncher() {}

    public static void launch(LauncherActivity a, Platforms.Spec spec, RomStore.Game game) {
        Platforms.EmuPreset emu = Platforms.resolveEmulatorForGame(a, spec, game);
        if (emu == null) {
            // Se so existe build do Peanuts e nenhum emulador foi escolhido ainda, abre no Peanuts
            if (game.peanutsUri != null && !game.peanutsUri.isEmpty()) {
                launchPeanutsTitle(a, game.peanutsUri);
                return;
            }
            Ui.toast(a, "Nenhum emulador selecionado para " + spec.name + ". Aperte Select > ESCOLHER EMULADOR.");
            return;
        }
        // Se o emulador escolhido (do jogo ou da plataforma) e Peanuts Native e ha build pronta, abre pelo title_id!
        if ("peanuts".equals(emu.kind) && game.peanutsUri != null && !game.peanutsUri.isEmpty()) {
            OverlayService.showForGame(a, game.cleanName(), spec != null ? spec.name : "");
            launchPeanutsTitle(a, game.peanutsUri);
            return;
        }
        if (game.path != null && game.path.startsWith("peanuts://")) {
            OverlayService.showForGame(a, game.cleanName(), spec != null ? spec.name : "");
            launchPeanutsTitle(a, game.path);
            return;
        }
        File file = new File(game.path);
        if (!file.exists()) {
            Ui.toast(a, "Arquivo nao encontrado: " + game.fileName);
            return;
        }

        Uri contentUri = RomProvider.uriFor(a, file);
        Intent intent = buildIntent(a, emu, file, contentUri);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            a.grantUriPermission(emu.pkg, contentUri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (Throwable ignored) {
        }

        // Ativa o Companion (meia-esfera M) sobre o emulador com o nome do jogo atual
        String cleanTitle = game.cleanName();
        if (cleanTitle.isEmpty()) cleanTitle = game.title != null ? game.title : "";
        OverlayService.showForGame(a, cleanTitle, spec != null ? spec.name : "");

        try {
            a.startOn(intent, a.myDisplayId());
        } catch (Throwable t) {
            // Fallback: ACTION_VIEW generico no pacote do emulador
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

    private static void launchPeanutsTitle(LauncherActivity a, String peanutsUri) {
        String rest = peanutsUri.substring("peanuts://".length());
        int slash = rest.indexOf('/');
        if (slash <= 0) return;
        String pkg = rest.substring(0, slash);
        String titleId = rest.substring(slash + 1);
        ComponentName cn = new ComponentName(pkg, "dev.peanuts.launch.LaunchActivity");
        if (a.getPackageManager().resolveActivity(new Intent().setComponent(cn), 0) == null) {
            cn = new ComponentName(pkg, pkg + ".Launch");
        }
        Intent i = new Intent();
        i.setComponent(cn);
        i.putExtra("title_id", titleId);
        i.putExtra("run", true);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        a.startOn(i, a.myDisplayId());
    }

    private static Intent buildIntent(LauncherActivity a, Platforms.EmuPreset emu, File file, Uri contentUri) {
        String path = file.getAbsolutePath();
        String act = emu.action != null ? emu.action : Intent.ACTION_VIEW;
        Intent i = new Intent(act);
        if (emu.activity != null) {
            i.setComponent(new ComponentName(emu.pkg, emu.activity));
        } else {
            i.setPackage(emu.pkg);
        }

        switch (emu.kind) {
            case "peanuts": {
                // Peanuts Native: usa dev.peanuts.launch.LaunchActivity (ou fallback <pkg>.Launch)
                ComponentName cn = new ComponentName(emu.pkg, "dev.peanuts.launch.LaunchActivity");
                if (a.getPackageManager().resolveActivity(new Intent().setComponent(cn), 0) == null) {
                    cn = new ComponentName(emu.pkg, emu.pkg + ".Launch");
                }
                i.setComponent(cn);
                i.setAction(Intent.ACTION_VIEW);
                i.setData(contentUri);
                i.putExtra("game", path);
                java.util.regex.Matcher tid = java.util.regex.Pattern.compile("(0100[0-9A-Fa-f]{12})").matcher(path);
                if (tid.find()) {
                    i.putExtra("title_id", tid.group(1).toUpperCase(java.util.Locale.US));
                }
                return i;
            }
            case "retroarch": {
                i.setAction(Intent.ACTION_MAIN);
                i.putExtra("ROM", path);
                i.putExtra("LIBRETRO", "/data/data/" + emu.pkg + "/cores/" + emu.core);
                i.putExtra("CONFIGFILE", "/storage/emulated/0/Android/data/" + emu.pkg + "/files/retroarch.cfg");
                i.putExtra("QUITFOCUS", true);
                return i;
            }
            case "duckstation": {
                i.putExtra("bootPath", path);
                i.putExtra("resumeState", false);
                i.setData(contentUri);
                return i;
            }
            case "nethersx2": {
                i.putExtra("bootPath", path);
                i.setData(contentUri);
                return i;
            }
            case "extra_path": {
                if (emu.extraKey != null) i.putExtra(emu.extraKey, path);
                return i;
            }
            case "extra_uri": {
                if (emu.extraKey != null) i.putExtra(emu.extraKey, contentUri.toString());
                i.setData(contentUri);
                return i;
            }
            case "nfc":
            case "view":
            default: {
                i.setData(contentUri);
                return i;
            }
        }
    }
}
