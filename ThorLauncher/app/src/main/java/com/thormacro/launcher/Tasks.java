package com.thormacro.launcher;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Lista as tarefas (apps abertos) e em qual tela cada uma esta, via Shizuku. */
public final class Tasks {
    private Tasks() {}

    public static final class T {
        public int rootId;
        public int taskId;
        public int displayId = -1;
        public String pkg;
        public String type;
    }

    // Formato de "am stack list"
    private static final Pattern ROOT = Pattern.compile("(?:RootTask|Stack) id=(\\d+).*?displayId=(-?\\d+)");
    private static final Pattern TYPE = Pattern.compile("mActivityType=(\\w+)");
    private static final Pattern CHILD = Pattern.compile("taskId=(\\d+): ([A-Za-z0-9_.]+)/");
    // Formato de "dumpsys activity activities" (alternativa)
    private static final Pattern DISP = Pattern.compile("^\\s*Display #(\\d+)");
    private static final Pattern TASK = Pattern.compile("\\* Task\\{[0-9a-f]+ #(\\d+) type=(\\w+)");
    private static final Pattern ACT = Pattern.compile("ActivityRecord\\{[0-9a-f]+ u\\d+ ([A-Za-z0-9_.]+)/");

    /** Executa de forma sincrona: chame fora da thread principal. */
    public static List<T> query() {
        List<T> l = parseStackList(Sh.execSync("am stack list").out);
        if (l.isEmpty()) l = parseDumpsys(Sh.execSync("dumpsys activity activities").out);
        return l;
    }

    static List<T> parseStackList(String s) {
        List<T> out = new ArrayList<>();
        int root = -1;
        int disp = -1;
        String type = null;
        for (String line : s.split("\n")) {
            Matcher m = ROOT.matcher(line);
            if (m.find()) {
                root = Integer.parseInt(m.group(1));
                disp = Integer.parseInt(m.group(2));
                type = null;
                Matcher tm = TYPE.matcher(line);
                if (tm.find()) type = tm.group(1);
                continue;
            }
            if (root < 0) continue;
            if (type == null) {
                Matcher tm = TYPE.matcher(line);
                if (tm.find()) type = tm.group(1);
            }
            Matcher c = CHILD.matcher(line);
            if (c.find()) {
                T t = new T();
                t.rootId = root;
                t.displayId = disp;
                t.taskId = Integer.parseInt(c.group(1));
                t.pkg = c.group(2);
                t.type = type;
                out.add(t);
            }
        }
        return out;
    }

    static List<T> parseDumpsys(String s) {
        List<T> out = new ArrayList<>();
        int disp = -1;
        T pending = null;
        for (String line : s.split("\n")) {
            Matcher d = DISP.matcher(line);
            if (d.find()) {
                disp = Integer.parseInt(d.group(1));
                pending = null;
                continue;
            }
            Matcher t = TASK.matcher(line);
            if (t.find()) {
                pending = new T();
                pending.taskId = Integer.parseInt(t.group(1));
                pending.rootId = pending.taskId;
                pending.type = t.group(2);
                pending.displayId = disp;
                continue;
            }
            if (pending != null) {
                Matcher a = ACT.matcher(line);
                if (a.find()) {
                    pending.pkg = a.group(1);
                    out.add(pending);
                    pending = null;
                }
            }
        }
        return out;
    }
}
