package com.thormacro.launcher;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.SoundPool;
import android.os.SystemClock;

import java.io.File;
import java.io.FileOutputStream;

/**
 * Efeitos sonoros da interface (estetica futurista do PS5 + timbre confortavel do Wii U).
 * Sintetizados em PCM 44.1 kHz e reproduzidos via SoundPool com latencia minima.
 */
public final class UiSound {
    private static final int SR = 44100;
    private static SoundPool pool;
    private static int idMove, idSelect, idBack, idTab;
    private static boolean initialized;
    private static volatile boolean enabled = true;
    private static long lastMoveMs;
    private static long lastActionMs;

    private UiSound() {}

    public static void setEnabled(Context c, boolean on) {
        enabled = on;
        if (c != null) Prefs.putBool(c, Prefs.UI_SOUNDS, on);
    }

    public static boolean isEnabled() {
        return enabled;
    }

    public static synchronized void init(Context c) {
        if (c != null) enabled = Prefs.getBool(c, Prefs.UI_SOUNDS, true);
        if (initialized || c == null) return;
        initialized = true;
        final Context app = c.getApplicationContext();
        try {
            // USAGE_GAME roteia pelo canal de midia/jogos do Thor (funciona na tela de baixo mesmo com sons de toque do Android desligados!)
            AudioAttributes aa = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build();
            pool = new SoundPool.Builder()
                    .setMaxStreams(6)
                    .setAudioAttributes(aa)
                    .build();
        } catch (Throwable t) {
            pool = null;
            return;
        }

        // Sintetiza os 4 WAVs em background e carrega no SoundPool
        Sh.bg(() -> {
            try {
                File dir = new File(app.getCacheDir(), "ui_sfx_v2");
                if (!dir.exists()) dir.mkdirs();
                File fMove = new File(dir, "move.wav");
                File fSel = new File(dir, "select.wav");
                File fBack = new File(dir, "back.wav");
                File fTab = new File(dir, "tab.wav");

                if (!fMove.isFile()) writeWav(fMove, synthMove());
                if (!fSel.isFile()) writeWav(fSel, synthSelect());
                if (!fBack.isFile()) writeWav(fBack, synthBack());
                if (!fTab.isFile()) writeWav(fTab, synthTab());

                if (pool != null) {
                    idMove = pool.load(fMove.getAbsolutePath(), 1);
                    idSelect = pool.load(fSel.getAbsolutePath(), 1);
                    idBack = pool.load(fBack.getAbsolutePath(), 1);
                    idTab = pool.load(fTab.getAbsolutePath(), 1);
                }
            } catch (Throwable ignored) {
            }
        });
    }

    public static void move() {
        if (!enabled || pool == null || idMove == 0) return;
        long now = SystemClock.uptimeMillis();
        if (now - lastMoveMs < 38L) return;
        lastMoveMs = now;
        try {
            pool.play(idMove, 0.58f, 0.58f, 1, 0, 1.0f);
        } catch (Throwable ignored) {
        }
    }

    public static void select() {
        if (!enabled || pool == null || idSelect == 0) return;
        long now = SystemClock.uptimeMillis();
        if (now - lastActionMs < 50L) return;
        lastActionMs = now;
        try {
            pool.play(idSelect, 0.78f, 0.78f, 2, 0, 1.0f);
        } catch (Throwable ignored) {
        }
    }

    public static void back() {
        if (!enabled || pool == null || idBack == 0) return;
        long now = SystemClock.uptimeMillis();
        if (now - lastActionMs < 50L) return;
        lastActionMs = now;
        try {
            pool.play(idBack, 0.72f, 0.72f, 2, 0, 1.0f);
        } catch (Throwable ignored) {
        }
    }

    public static void tab() {
        if (!enabled || pool == null || idTab == 0) return;
        long now = SystemClock.uptimeMillis();
        if (now - lastActionMs < 60L) return;
        lastActionMs = now;
        try {
            pool.play(idTab, 0.74f, 0.74f, 2, 0, 1.0f);
        } catch (Throwable ignored) {
        }
    }

    // ---------- Sintetizador acustico (PS5 futurista + Wii U aconchegante) ----------

    /** Gota cristalina curta e suave ao mover o cursor entre opcoes (~48ms). */
    private static short[] synthMove() {
        int n = (int) (SR * 0.050);
        short[] pcm = new short[n];
        double phase = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) SR;
            double u = i / (double) n;
            // Leve subida de tom (gota vitrea estilo Wii U)
            double freq = 860.0 + 260.0 * Math.pow(u, 0.55);
            phase += 2.0 * Math.PI * freq / SR;
            double attack = Math.min(1.0, t / 0.004);
            double decay = Math.exp(-t * 68.0);
            double s = Math.sin(phase) * 0.80 + Math.sin(phase * 2.0) * 0.16 * Math.exp(-t * 110.0);
            pcm[i] = clamp16(s * attack * decay * 0.72);
        }
        return pcm;
    }

    /** Sino harmonico duplo ascendente (quinta justa E5 -> B5) ao confirmar (~165ms). */
    private static short[] synthSelect() {
        int n = (int) (SR * 0.175);
        short[] pcm = new short[n];
        for (int i = 0; i < n; i++) {
            double t = i / (double) SR;
            // Nota 1: E5 (659.25 Hz)
            double env1 = Math.min(1.0, t / 0.005) * Math.exp(-t * 24.0);
            double n1 = (Math.sin(2 * Math.PI * 659.25 * t) * 0.78
                    + Math.sin(2 * Math.PI * 1318.5 * t) * 0.18 * Math.exp(-t * 45.0)) * env1;

            // Nota 2: B5 (987.77 Hz) entrando 34ms depois com brilho futurista
            double t2 = t - 0.034;
            double n2 = 0;
            if (t2 > 0) {
                double env2 = Math.min(1.0, t2 / 0.005) * Math.exp(-t2 * 22.0);
                n2 = (Math.sin(2 * Math.PI * 987.77 * t2) * 0.76
                        + Math.sin(2 * Math.PI * 1975.5 * t2) * 0.18 * Math.exp(-t2 * 52.0)
                        + Math.sin(2 * Math.PI * 2963.3 * t2) * 0.05 * Math.exp(-t2 * 80.0)) * env2;
            }
            pcm[i] = clamp16((n1 * 0.62 + n2 * 0.75) * 0.75);
        }
        return pcm;
    }

    /** Tom aveludado descendente (A5 -> E5) ao voltar (~135ms). */
    private static short[] synthBack() {
        int n = (int) (SR * 0.145);
        short[] pcm = new short[n];
        for (int i = 0; i < n; i++) {
            double t = i / (double) SR;
            double env1 = Math.min(1.0, t / 0.006) * Math.exp(-t * 28.0);
            double n1 = Math.sin(2 * Math.PI * 830.6 * t) * 0.68 * env1;

            double t2 = t - 0.030;
            double n2 = 0;
            if (t2 > 0) {
                double env2 = Math.min(1.0, t2 / 0.006) * Math.exp(-t2 * 26.0);
                n2 = (Math.sin(2 * Math.PI * 622.25 * t2) * 0.80
                        + Math.sin(2 * Math.PI * 1244.5 * t2) * 0.10 * Math.exp(-t2 * 60.0)) * env2;
            }
            pcm[i] = clamp16((n1 * 0.55 + n2 * 0.72) * 0.72);
        }
        return pcm;
    }

    /** Arpejo espacial leve com deslize aereo (D5 -> A5 -> D6) ao trocar aba com L/R (~180ms). */
    private static short[] synthTab() {
        int n = (int) (SR * 0.185);
        short[] pcm = new short[n];
        double[] freqs = {587.33, 880.0, 1174.66};
        double[] starts = {0.0, 0.026, 0.052};
        for (int i = 0; i < n; i++) {
            double t = i / (double) SR;
            double mix = 0;
            for (int k = 0; k < freqs.length; k++) {
                double tk = t - starts[k];
                if (tk > 0) {
                    double env = Math.min(1.0, tk / 0.006) * Math.exp(-tk * (24.0 + k * 4.0));
                    double f = freqs[k];
                    mix += (Math.sin(2 * Math.PI * f * tk) * 0.75
                            + Math.sin(2 * Math.PI * f * 2.0 * tk) * 0.14 * Math.exp(-tk * 55.0))
                            * env * (0.45 + k * 0.12);
                }
            }
            pcm[i] = clamp16(mix * 0.62);
        }
        return pcm;
    }

    private static short clamp16(double v) {
        int s = (int) Math.round(v * 32767.0);
        if (s > 32767) return 32767;
        if (s < -32768) return -32768;
        return (short) s;
    }

    private static void writeWav(File file, short[] pcm) throws Exception {
        int dataBytes = pcm.length * 2;
        byte[] hdr = new byte[44];
        hdr[0] = 'R'; hdr[1] = 'I'; hdr[2] = 'F'; hdr[3] = 'F';
        putIntLE(hdr, 4, 36 + dataBytes);
        hdr[8] = 'W'; hdr[9] = 'A'; hdr[10] = 'V'; hdr[11] = 'E';
        hdr[12] = 'f'; hdr[13] = 'm'; hdr[14] = 't'; hdr[15] = ' ';
        putIntLE(hdr, 16, 16);
        putShortLE(hdr, 20, 1); // PCM
        putShortLE(hdr, 22, 1); // mono
        putIntLE(hdr, 24, SR);
        putIntLE(hdr, 28, SR * 2);
        putShortLE(hdr, 32, 2);
        putShortLE(hdr, 34, 16);
        hdr[36] = 'd'; hdr[37] = 'a'; hdr[38] = 't'; hdr[39] = 'a';
        putIntLE(hdr, 40, dataBytes);

        byte[] body = new byte[dataBytes];
        for (int i = 0; i < pcm.length; i++) {
            body[i * 2] = (byte) (pcm[i] & 0xFF);
            body[i * 2 + 1] = (byte) ((pcm[i] >> 8) & 0xFF);
        }
        try (FileOutputStream fos = new FileOutputStream(file)) {
            fos.write(hdr);
            fos.write(body);
        }
    }

    private static void putIntLE(byte[] b, int off, int v) {
        b[off] = (byte) (v & 0xFF);
        b[off + 1] = (byte) ((v >> 8) & 0xFF);
        b[off + 2] = (byte) ((v >> 16) & 0xFF);
        b[off + 3] = (byte) ((v >> 24) & 0xFF);
    }

    private static void putShortLE(byte[] b, int off, int v) {
        b[off] = (byte) (v & 0xFF);
        b[off + 1] = (byte) ((v >> 8) & 0xFF);
    }
}
