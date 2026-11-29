package com.thormacro.launcher;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Display;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Home "principal" (fica na tela de cima, que esta sem imagem).
 * Sempre que o sistema chama a Home, abre o launcher na tela de baixo.
 */
public class HomeActivity extends Activity {

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.init(this);
        LinearLayout root = Ui.vbox(this);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(Color.BLACK);
        TextView t = Ui.text(this, "THOR MACRO\n\nO launcher esta na tela de baixo.", 10, Ui.C2);
        t.setGravity(Gravity.CENTER);
        root.addView(t);
        TextView here = Ui.button(this, "ABRIR AQUI", v -> openLauncher(myDisplay(), true));
        root.addView(here, Ui.margins(Ui.lp(Ui.WRAP, Ui.WRAP), this, 0, 24, 0, 0));
        setContentView(root);
        route();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        route();
    }

    @Override
    public void onBackPressed() {
        // Home nao fecha.
    }

    private int myDisplay() {
        Display d = getDisplay();
        return d == null ? Display.DEFAULT_DISPLAY : d.getDisplayId();
    }

    private void route() {
        int my = myDisplay();
        int target = my;
        if (my == Display.DEFAULT_DISPLAY) {
            int bottom = DisplayUtil.bottomDisplayId(this);
            if (bottom >= 0) target = bottom;
        }
        openLauncher(target, target == my);
    }

    private void openLauncher(int display, boolean here) {
        Intent i = new Intent(this, LauncherActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(LauncherActivity.EXTRA_HERE, here);
        try {
            startActivity(i, DisplayUtil.optionsFor(display));
        } catch (Throwable ignored) {
        }
    }
}
