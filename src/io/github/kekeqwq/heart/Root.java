// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.kekeqwq.heart;

import java.io.InputStream;
import java.io.OutputStream;

/** su: grant ops, Magisk/KSU autostart, spawn uid-0 RootDaemon. */
final class Root {
    static final String PKG = "io.github.kekeqwq.heart";
    static final String SVC = "io.github.kekeqwq.heart/.OverlayService";
    static final int BACK = 4;
    static final int HOME = 3;

    /** True when running inside RootDaemon (already uid 0). */
    static boolean privileged;

    private static final String[] SU = {
            "su",
            "/sbin/su",
            "/system/bin/su",
            "/system/xbin/su",
            "/debug_ramdisk/su",
            "/system/xbin/ksu",
    };

    private static Process proc;
    private static OutputStream in;

    private Root() {}

    static String injectSh() {
        return "#!/system/bin/sh\n"
                + "exec >>/data/local/tmp/heart.log 2>&1\n"
                + "echo === HEART_INJECT $(date) uid=$(id -u) ===\n"
                + "setenforce 0 2>/dev/null\n"
                + "appops set " + PKG + " SYSTEM_ALERT_WINDOW allow\n"
                + "cmd appops set " + PKG + " SYSTEM_ALERT_WINDOW allow\n"
                + "appops set " + PKG + " RUN_IN_BACKGROUND allow\n"
                + "appops set " + PKG + " RUN_ANY_IN_BACKGROUND allow\n"
                + "dumpsys deviceidle whitelist +" + PKG + "\n"
                + "APK=\"$1\"\n"
                + "if [ -z \"$APK\" ] || [ ! -f \"$APK\" ]; then\n"
                + "  APK=$(pm path " + PKG + " 2>/dev/null | head -1 | cut -d: -f2)\n"
                + "fi\n"
                + "echo APK=$APK\n"
                + "if [ -z \"$APK\" ] || [ ! -f \"$APK\" ]; then echo NO_APK; exit 1; fi\n"
                + "cp -f \"$APK\" /data/local/tmp/heart.apk\n"
                + "chmod 644 /data/local/tmp/heart.apk\n"
                + "if [ -f /data/local/tmp/heart.pid ]; then kill $(cat /data/local/tmp/heart.pid) 2>/dev/null; fi\n"
                + "for p in /proc/[0-9]*; do\n"
                + "  c=$(tr '\\0' ' ' <\"$p/cmdline\" 2>/dev/null)\n"
                + "  case \"$c\" in *io.github.kekeqwq.heart.RootDaemon*) kill ${p#/proc/} 2>/dev/null;; esac\n"
                + "done\n"
                + "sleep 0.4\n"
                + "rm -f /data/local/tmp/heart.alive /data/local/tmp/heart.lock\n"
                + "if [ -x /system/bin/app_process64 ]; then AP=/system/bin/app_process64\n"
                + "elif [ -x /system/bin/app_process32 ]; then AP=/system/bin/app_process32\n"
                + "else AP=/system/bin/app_process; fi\n"
                + "echo AP=$AP\n"
                + "export CLASSPATH=/data/local/tmp/heart.apk\n"
                + "export ANDROID_DATA=/data\n"
                + "export ANDROID_ROOT=/system\n"
                + "cd /system/bin || cd /data/local/tmp\n"
                + "$AP -Djava.class.path=/data/local/tmp/heart.apk /system/bin io.github.kekeqwq.heart.RootDaemon &\n"
                + "echo $! >/data/local/tmp/heart.pid\n"
                + "i=0\n"
                + "while [ $i -lt 16 ]; do\n"
                + "  if [ -f /data/local/tmp/heart.alive ]; then echo DAEMON_OK; exit 0; fi\n"
                + "  sleep 0.5\n"
                + "  i=$((i+1))\n"
                + "done\n"
                + "echo DAEMON_FAIL\n";
    }

    static String bootSh() {
        return "#!/system/bin/sh\n"
                + "until [ \"$(getprop sys.boot_completed)\" = 1 ]; do sleep 2; done\n"
                + "sleep 8\n"
                + "n=0\n"
                + "until pm path " + PKG + " >/dev/null 2>&1; do n=$((n+1)); [ $n -gt 30 ] && break; sleep 2; done\n"
                + "sh /data/local/tmp/heart-inject.sh\n";
    }

    static synchronized boolean inject(String apk) {
        if (!open()) {
            RootDaemon.log("su open failed");
            return false;
        }
        exec("mkdir -p /data/local/tmp /data/adb/service.d /data/adb/ksu/service.d /data/adb/modules/heart");
        put("/data/local/tmp/heart-inject.sh", injectSh());
        put("/data/adb/service.d/99heart.sh", bootSh());
        put("/data/adb/ksu/service.d/99heart.sh", bootSh());
        put("/data/adb/modules/heart/module.prop",
                "id=heart\nname=Heart\nversion=1.4\nversionCode=14\n"
                        + "author=kekeqwq\ndescription=uid0 e-ink floating navbar\n");
        put("/data/adb/modules/heart/service.sh", bootSh());
        exec("chmod 755 /data/local/tmp/heart-inject.sh /data/adb/service.d/99heart.sh /data/adb/ksu/service.d/99heart.sh /data/adb/modules/heart/service.sh");
        String a = apk == null ? "" : apk.replace("'", "");
        exec("sh /data/local/tmp/heart-inject.sh '" + a + "'");
        return true;
    }

    static synchronized boolean ensure() {
        return inject(null);
    }

    static void key(int code) {
        if (privileged) {
            direct("input", "keyevent", String.valueOf(code));
            return;
        }
        shell("input keyevent " + code);
    }

    /** Force-stop everything except Heart and HOME, then go home. */
    static int killBg() {
        java.util.LinkedHashSet<String> pkgs = new java.util.LinkedHashSet<String>();
        grab(pkgs, run("dumpsys", "activity", "recents"));
        grab(pkgs, run("dumpsys", "activity", "lru"));
        String home = homePkg();
        String fg = fgPkg();
        if (fg != null) pkgs.add(fg);
        int n = 0;
        for (String p : pkgs) {
            if (p.equals(PKG) || p.equals(home) || skip(p)) continue;
            if (privileged) direct("am", "force-stop", p);
            else shell("am force-stop " + p);
            n++;
        }
        key(HOME);
        return n;
    }

    /** Official Toast via the app's foreground service (SystemUI text toast). */
    static void hint(String msg) {
        if (msg == null || msg.length() == 0) return;
        try {
            ProcessBuilder pb = new ProcessBuilder(
                    "am", "start-foreground-service",
                    "-n", SVC, "--es", "hint", msg);
            pb.start();
        } catch (Exception e) {
            try {
                new ProcessBuilder("am", "startservice", "-n", SVC, "--es", "hint", msg).start();
            } catch (Exception ignored) { }
        }
    }

    private static boolean skip(String p) {
        return p.equals("android")
                || p.startsWith("com.android.systemui")
                || p.startsWith("com.android.permission")
                || p.startsWith("com.android.inputmethod")
                || p.startsWith("com.android.providers")
                || p.startsWith("com.android.phone")
                || p.startsWith("com.android.server")
                || p.indexOf("magisk") >= 0
                || p.indexOf("kernelsu") >= 0
                || p.indexOf('.') < 1;
    }

    private static void grab(java.util.Set<String> s, String d) {
        int i = 0, len = d.length();
        while (i < len) {
            int a = d.indexOf("A=", i);
            int r = d.indexOf("realActivity=", i);
            int c = d.indexOf("cmp=", i);
            int pr = d.indexOf("ProcessRecord{", i);
            int p = min4(a, r, c, pr);
            if (p < 0) break;
            if (p == a) {
                int col = d.indexOf(':', a + 2);
                int sp = col < 0 ? -1 : d.indexOf(' ', col + 1);
                if (col > 0 && sp > col) addPkg(s, d.substring(col + 1, sp));
                i = a + 2;
            } else if (p == pr) {
                int col = d.indexOf(':', pr);
                int sl = col < 0 ? -1 : d.indexOf('/', col + 1);
                if (col > 0 && sl > col) addPkg(s, d.substring(col + 1, sl));
                i = pr + 14;
            } else {
                int eq = d.indexOf('=', p);
                int sl = eq < 0 ? -1 : d.indexOf('/', eq + 1);
                if (eq > 0 && sl > eq) addPkg(s, d.substring(eq + 1, sl).trim());
                i = p + 4;
            }
        }
    }

    private static int min4(int a, int b, int c, int d) {
        int m = -1;
        if (a >= 0) m = a;
        if (b >= 0 && (m < 0 || b < m)) m = b;
        if (c >= 0 && (m < 0 || c < m)) m = c;
        if (d >= 0 && (m < 0 || d < m)) m = d;
        return m;
    }

    private static void addPkg(java.util.Set<String> s, String p) {
        if (p == null) return;
        p = p.trim();
        if (p.length() < 3 || p.indexOf('.') < 1) return;
        if (p.charAt(0) < 'a' || p.charAt(0) > 'z') return;
        s.add(p);
    }

    private static String homePkg() {
        String d = run("cmd", "package", "resolve-activity", "--brief",
                "-a", "android.intent.action.MAIN", "-c", "android.intent.category.HOME");
        String last = null;
        int i = 0;
        while (i < d.length()) {
            int n = d.indexOf('\n', i);
            if (n < 0) n = d.length();
            String line = d.substring(i, n).trim();
            int sl = line.indexOf('/');
            if (sl > 0) last = line.substring(0, sl);
            i = n + 1;
        }
        return last;
    }

    private static String fgPkg() {
        String p = pkgBeforeSlash(run("dumpsys", "window"), "mCurrentFocus");
        if (p == null) p = pkgBeforeSlash(run("dumpsys", "window"), "mFocusedApp");
        if (p == null) p = pkgBeforeSlash(run("dumpsys", "activity", "activities"), "mResumedActivity");
        if (p == null) p = pkgBeforeSlash(run("dumpsys", "activity", "activities"), "topResumedActivity");
        return p;
    }

    private static String pkgBeforeSlash(String d, String key) {
        int i = d.indexOf(key);
        if (i < 0) return null;
        int sl = d.indexOf('/', i);
        if (sl < 0) return null;
        int sp = sl;
        while (sp > i && d.charAt(sp - 1) != ' ' && d.charAt(sp - 1) != '{' && d.charAt(sp - 1) != '=') sp--;
        String p = d.substring(sp, sl).trim();
        return p.length() > 2 ? p : null;
    }

    private static String run(String... cmd) {
        try {
            Process p;
            if (privileged) {
                p = Runtime.getRuntime().exec(cmd);
            } else {
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < cmd.length; i++) {
                    if (i > 0) sb.append(' ');
                    sb.append(cmd[i]);
                }
                p = Runtime.getRuntime().exec(new String[]{"su", "-c", sb.toString()});
            }
            InputStream is = p.getInputStream();
            byte[] b = new byte[4096];
            StringBuilder o = new StringBuilder();
            int n;
            while ((n = is.read(b)) > 0 && o.length() < 180000) {
                o.append(new String(b, 0, n, "UTF-8"));
            }
            try { p.destroy(); } catch (Exception ignored) { }
            return o.toString();
        } catch (Exception e) {
            return "";
        }
    }

    private static void direct(String... cmd) {
        try { Runtime.getRuntime().exec(cmd); } catch (Exception ignored) { }
    }

    private static synchronized boolean open() {
        if (privileged) return true;
        if (alive()) return true;
        in = null;
        proc = null;
        for (int i = 0; i < SU.length; i++) {
            if (trySu(new String[]{SU[i]})) return true;
            if (trySu(new String[]{SU[i], "0"})) return true;
        }
        return false;
    }

    private static boolean trySu(String[] cmd) {
        try {
            proc = Runtime.getRuntime().exec(cmd);
            in = proc.getOutputStream();
            drain(proc.getInputStream());
            drain(proc.getErrorStream());
            exec("id");
            if (alive()) return true;
        } catch (Exception e) {
            in = null;
            proc = null;
        }
        return false;
    }

    private static boolean alive() {
        if (proc == null || in == null) return false;
        try {
            proc.exitValue();
            proc = null;
            in = null;
            return false;
        } catch (IllegalThreadStateException e) {
            return true;
        }
    }

    private static synchronized void exec(String cmd) {
        if (privileged) {
            try { Runtime.getRuntime().exec(new String[]{"sh", "-c", cmd}); } catch (Exception ignored) { }
            return;
        }
        if (!open()) return;
        try {
            in.write((cmd + "\n").getBytes("UTF-8"));
            in.flush();
        } catch (Exception e) {
            in = null;
            proc = null;
        }
    }

    private static void shell(String cmd) {
        if (privileged) {
            try { Runtime.getRuntime().exec(new String[]{"sh", "-c", cmd}); } catch (Exception ignored) { }
            return;
        }
        if (alive()) {
            exec(cmd);
            return;
        }
        for (int i = 0; i < SU.length; i++) {
            try {
                Runtime.getRuntime().exec(new String[]{SU[i], "-c", cmd});
                return;
            } catch (Exception ignored) { }
        }
    }

    private static void put(String path, String body) {
        try {
            if (!open()) return;
            in.write(("cat > " + path + " << 'END_HEART'\n").getBytes("UTF-8"));
            in.write(body.getBytes("UTF-8"));
            in.write("END_HEART\n".getBytes("UTF-8"));
            in.flush();
        } catch (Exception e) {
            in = null;
            proc = null;
        }
    }

    private static void drain(final InputStream s) {
        Thread t = new Thread(new Runnable() {
            public void run() {
                byte[] b = new byte[256];
                try {
                    while (s.read(b) >= 0) { /* discard */ }
                } catch (Exception ignored) { }
            }
        }, "su-drain");
        t.setDaemon(true);
        t.start();
    }
}
