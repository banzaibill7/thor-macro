package com.thormacro.launcher;

import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import rikka.shizuku.Shizuku;

/** Execucao de comandos de shell (uid 2000) atraves do Shizuku, e utilitarios de thread. */
public final class Sh {
    public static final int REQUEST_CODE = 7301;
    public static final String SHIZUKU_PKG = "moe.shizuku.privileged.api";

    private static final ExecutorService EXEC = Executors.newFixedThreadPool(3);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static Method newProcess;

    private Sh() {}

    public static final class Result {
        public final int code;
        public final String out;
        public final String err;

        Result(int code, String out, String err) {
            this.code = code;
            this.out = out == null ? "" : out;
            this.err = err == null ? "" : err;
        }

        public boolean ok() {
            return code == 0;
        }

        public String all() {
            return (out + (err.isEmpty() ? "" : "\n" + err)).trim();
        }
    }

    public interface Callback {
        void done(Result r);
    }

    public static void bg(Runnable r) {
        EXEC.execute(r);
    }

    public static void main(Runnable r) {
        MAIN.post(r);
    }

    public static void later(Runnable r, long ms) {
        MAIN.postDelayed(r, ms);
    }

    public static boolean binderAlive() {
        try {
            return Shizuku.pingBinder();
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean ready() {
        if (!binderAlive()) return false;
        try {
            if (Shizuku.isPreV11()) return false;
            return Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) {
            return false;
        }
    }

    public static void requestPermission() {
        try {
            if (binderAlive() && !Shizuku.isPreV11()) Shizuku.requestPermission(REQUEST_CODE);
        } catch (Throwable ignored) {
        }
    }

    /** Coloca uma string entre aspas simples para o shell. */
    public static String q(String s) {
        return "'" + s.replace("'", "'\\''") + "'";
    }

    public static void exec(String script, Callback cb) {
        bg(() -> {
            Result r = execSync(script);
            if (cb != null) main(() -> cb.done(r));
        });
    }

    public static Result execSync(String script) {
        if (!ready()) return new Result(-1, "", "Shizuku inativo ou sem autorizacao");
        Process p = null;
        try {
            if (newProcess == null) {
                Method m = Shizuku.class.getDeclaredMethod("newProcess",
                        String[].class, String[].class, String.class);
                m.setAccessible(true);
                newProcess = m;
            }
            p = (Process) newProcess.invoke(null, new String[]{"sh", "-c", script}, null, null);
            try {
                p.getOutputStream().close();
            } catch (Throwable ignored) {
            }
            final InputStream es = p.getErrorStream();
            final StringBuilder err = new StringBuilder();
            Thread t = new Thread(() -> read(es, err));
            t.start();
            StringBuilder out = new StringBuilder();
            read(p.getInputStream(), out);
            int code = p.waitFor();
            t.join(3000);
            String e;
            synchronized (err) {
                e = err.toString();
            }
            return new Result(code, out.toString(), e);
        } catch (InvocationTargetException e) {
            return new Result(-1, "", String.valueOf(e.getTargetException()));
        } catch (Throwable e) {
            return new Result(-1, "", String.valueOf(e));
        } finally {
            if (p != null) {
                try {
                    p.destroy();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static void read(InputStream in, StringBuilder sb) {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                synchronized (sb) {
                    sb.append(line).append('\n');
                }
            }
        } catch (Throwable ignored) {
        }
    }
}
