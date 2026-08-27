// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.kekeqwq.heart;

import android.content.Context;
import android.graphics.PixelFormat;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.WindowManager;

import java.io.FileOutputStream;
import java.io.FileWriter;
import java.lang.reflect.Method;

/**
 * Runs as uid 0 via {@code app_process}. Adds the heart with a system window
 * type so we never need "draw over other apps".
 */
public final class RootDaemon implements NavView.Host {
    private WindowManager wm;
    private WindowManager.LayoutParams lp;
    private NavView view;
    private Context ctx;
    private int sw, sh;

    public static void main(String[] args) {
        Root.privileged = true;
        log("main uid=" + android.os.Process.myUid());
        if (!claim()) {
            log("already running");
            return;
        }
        try {
            Looper.prepareMainLooper();
            new RootDaemon().start();
            Looper.loop();
        } catch (Throwable t) {
            log("fatal " + t);
            stack(t);
            System.exit(1);
        }
    }

    private void start() throws Exception {
        Context ctx = systemContext();
        log("ctx=" + ctx);
        try {
            Context pkg = ctx.createPackageContext(Root.PKG,
                    Context.CONTEXT_INCLUDE_CODE | Context.CONTEXT_IGNORE_SECURITY);
            if (pkg != null) ctx = pkg;
            log("pkg-ctx=" + ctx);
        } catch (Throwable t) {
            log("pkg-ctx fail " + t);
        }

        this.ctx = ctx;
        wm = (WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE);
        measure();
        log("display " + sw + "x" + sh);

        view = new NavView(ctx);
        view.host = this;
        view.setNight(Dark.night(ctx));

        lp = new WindowManager.LayoutParams(
                view.ball, view.ball,
                2010,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.setTitle("Heart");

        if (!loadPos()) view.placeDefault();
        applyGeom();

        int[] types = {2010, 2003, 2002, 2009, 2038, 2015};
        int[] fmts = {PixelFormat.TRANSLUCENT, PixelFormat.RGBA_8888};
        Throwable last = null;
        boolean ok = false;
        outer:
        for (int i = 0; i < types.length; i++) {
            for (int j = 0; j < fmts.length; j++) {
                lp.type = types[i];
                lp.format = fmts[j];
                try {
                    wm.addView(view, lp);
                    ok = true;
                    log("addView type=" + types[i] + " fmt=" + fmts[j]);
                    break outer;
                } catch (Throwable t) {
                    last = t;
                    log("addView fail type=" + types[i] + " fmt=" + fmts[j] + " " + t);
                }
            }
        }
        if (!ok) {
            log("all addView failed");
            if (last != null) stack(last);
            System.exit(2);
            return;
        }
        applyGeom();
        markAlive();
        log("running at " + lp.x + "," + lp.y + " " + lp.width + "x" + lp.height);
    }

    private Context systemContext() throws Exception {
        Class<?> at = Class.forName("android.app.ActivityThread");
        Method sys = at.getDeclaredMethod("systemMain");
        sys.setAccessible(true);
        Object thread = sys.invoke(null);
        Method get = at.getMethod("getSystemContext");
        return (Context) get.invoke(thread);
    }

    @Override
    public void onGeom(int x, int y, int w, int h) {
        if (lp == null) return;
        lp.x = x;
        lp.y = y;
        lp.width = w;
        lp.height = h;
        if (view != null && view.getParent() != null) {
            try { wm.updateViewLayout(view, lp); } catch (Exception ignored) { }
        }
    }

    @Override
    public void onPersist(float cx, float cy) {
        try {
            FileWriter w = new FileWriter("/data/local/tmp/heart.pos");
            w.write(cx + " " + cy);
            w.close();
        } catch (Exception ignored) { }
    }

    @Override
    public void onKey(int which) {
        if (which == 0) {
            Root.key(Root.BACK);
            return;
        }
        if (which == 1) {
            Root.key(Root.HOME);
            return;
        }
        new Thread(new Runnable() {
            public void run() {
                final int n = Root.killBg();
                log("killBg " + n);
                Root.hint("已关闭后台应用 " + n + " 个");
            }
        }, "heart-kill").start();
    }

    @Override public int screenW() { return sw; }
    @Override public int screenH() { return sh; }

    private void measure() {
        DisplayMetrics m = new DisplayMetrics();
        try { wm.getDefaultDisplay().getRealMetrics(m); }
        catch (Exception e) {
            try { wm.getDefaultDisplay().getMetrics(m); } catch (Exception ignored) { }
        }
        sw = m.widthPixels;
        sh = m.heightPixels;
        if (sw < 32) sw = 600;
        if (sh < 32) sh = 800;
    }

    private boolean loadPos() {
        try {
            java.io.BufferedReader r = new java.io.BufferedReader(
                    new java.io.FileReader("/data/local/tmp/heart.pos"));
            String line = r.readLine();
            r.close();
            if (line == null) return false;
            String[] p = line.trim().split(" ");
            if (p.length < 2) return false;
            view.place(Float.parseFloat(p[0]), Float.parseFloat(p[1]));
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private void applyGeom() {
        if (view == null || lp == null) return;
        int[] g = view.geom();
        onGeom(g[0], g[1], g[2], g[3]);
    }

    private static FileOutputStream lockOut;

    private static boolean claim() {
        try {
            lockOut = new FileOutputStream("/data/local/tmp/heart.lock");
            return lockOut.getChannel().tryLock() != null;
        } catch (Exception e) {
            log("lock " + e);
            return true;
        }
    }

    private static void markAlive() {
        try {
            FileWriter w = new FileWriter("/data/local/tmp/heart.alive");
            w.write(String.valueOf(android.os.Process.myPid()));
            w.close();
            w = new FileWriter("/data/local/tmp/heart.pid");
            w.write(String.valueOf(android.os.Process.myPid()));
            w.close();
        } catch (Exception ignored) { }
    }

    static void log(String s) {
        try {
            FileWriter w = new FileWriter("/data/local/tmp/heart.log", true);
            w.write(android.os.SystemClock.uptimeMillis() + " " + s + "\n");
            w.close();
        } catch (Exception ignored) { }
        try { System.out.println("Heart: " + s); } catch (Exception ignored) { }
    }

    private static void stack(Throwable t) {
        for (StackTraceElement e : t.getStackTrace()) log("  " + e);
        Throwable c = t.getCause();
        if (c != null && c != t) {
            log("cause " + c);
            for (StackTraceElement e : c.getStackTrace()) log("  " + e);
        }
    }
}
