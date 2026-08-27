// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.kekeqwq.heart;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

/** Collapsed heart or 3-cell bar (back, home, kill). Canvas only, no animation. */
public final class NavView extends View {
    static final int KEYS = 3;
    static final int BALL_DP = 44;
    static final int BAR_H_DP = 48;
    static final int CELL_DP = 56;
    static final int CORNER_DP = 8;
    static final float STROKE_DP = 2.25f;
    static final int LONG_MS = 450;

    interface Host {
        void onGeom(int x, int y, int w, int h);
        void onPersist(float cx, float cy);
        void onKey(int which);
        int screenW();
        int screenH();
    }

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shape = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(0);
    private final RectF box = new RectF();
    private final Path heart = new Path();
    private final Path heartSrc = new Path();
    private final Matrix heartM = new Matrix();
    private final Handler h = new Handler(Looper.getMainLooper());
    private final int slop;
    private final float d;
    final int ball, barH, cell, barW, corner;
    private final float sw;

    Host host;
    float cx, cy;
    boolean expanded;
    private boolean dragging, night, finger;
    private int press = -1;
    private float grabX, grabY;
    private long downAt;
    private boolean moved;

    private final Runnable armDrag = new Runnable() {
        public void run() {
            dragging = true;
            press = -1;
            invalidate();
        }
    };

    NavView(Context c) {
        super(c);
        d = c.getResources().getDisplayMetrics().density;
        ball = Math.round(BALL_DP * d);
        barH = Math.round(BAR_H_DP * d);
        cell = Math.round(CELL_DP * d);
        barW = cell * KEYS;
        corner = Math.round(CORNER_DP * d);
        sw = STROKE_DP * d;
        slop = Math.max(ViewConfiguration.get(c).getScaledTouchSlop(), Math.round(10 * d));
        fill.setStyle(Paint.Style.FILL);
        shape.setStyle(Paint.Style.STROKE);
        shape.setStrokeWidth(sw);
        shape.setStrokeJoin(Paint.Join.ROUND);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(sw);
        line.setStrokeCap(Paint.Cap.SQUARE);
        line.setStrokeJoin(Paint.Join.MITER);
        line.setAntiAlias(false);
        buildHeartSrc();
        setNight(Dark.night(c));
        setWillNotDraw(false);
        setBackgroundColor(Color.TRANSPARENT);
    }

    private void buildHeartSrc() {
        heartSrc.reset();
        heartSrc.moveTo(12f, 21.35f);
        heartSrc.lineTo(10.55f, 20.03f);
        heartSrc.cubicTo(5.4f, 15.36f, 2f, 12.28f, 2f, 8.5f);
        heartSrc.cubicTo(2f, 5.42f, 4.42f, 3f, 7.5f, 3f);
        heartSrc.cubicTo(9.24f, 3f, 10.91f, 3.81f, 12f, 5.09f);
        heartSrc.cubicTo(13.09f, 3.81f, 14.76f, 3f, 16.5f, 3f);
        heartSrc.cubicTo(19.58f, 3f, 22f, 5.42f, 22f, 8.5f);
        heartSrc.cubicTo(22f, 12.28f, 18.6f, 15.36f, 13.45f, 20.03f);
        heartSrc.close();
    }

    private void heartIn(float w, float h) {
        heart.set(heartSrc);
        float s = (Math.min(w, h) - sw) / 24f;
        heartM.reset();
        heartM.setScale(s, s);
        heartM.postTranslate((w - 24f * s) / 2f, (h - 24f * s) / 2f);
        heart.transform(heartM);
    }

    void setNight(boolean n) {
        night = n;
        int ink = n ? Color.WHITE : Color.BLACK;
        int paper = n ? Color.BLACK : Color.WHITE;
        fill.setColor(paper);
        shape.setColor(ink);
        line.setColor(ink);
        invalidate();
    }

    void placeDefault() {
        int pad = Math.round(16 * d);
        cx = host.screenW() - pad - ball / 2f;
        cy = host.screenH() - pad - ball / 2f;
        pushGeom();
    }

    void place(float x, float y) {
        cx = x;
        cy = y;
        clampCenter();
        pushGeom();
    }

    void collapse() {
        if (!expanded) return;
        expanded = false;
        press = -1;
        pushGeom();
        invalidate();
    }

    int[] geom() {
        int w, h, x, y;
        if (!expanded) {
            w = ball;
            h = ball;
            x = Math.round(cx - w / 2f);
            y = Math.round(cy - h / 2f);
        } else {
            w = barW;
            h = barH;
            if (cx >= host.screenW() / 2f) x = Math.round(cx + ball / 2f - w);
            else x = Math.round(cx - ball / 2f);
            y = Math.round(cy - h / 2f);
        }
        int swpx = host.screenW();
        int shpx = host.screenH();
        if (x < 0) x = 0;
        if (y < 0) y = 0;
        if (x + w > swpx) x = swpx - w;
        if (y + h > shpx) y = shpx - h;
        return new int[]{x, y, w, h};
    }

    private void pushGeom() {
        if (host == null) return;
        int[] g = geom();
        host.onGeom(g[0], g[1], g[2], g[3]);
    }

    private void clampCenter() {
        float hw = (expanded ? barW : ball) / 2f;
        float hh = (expanded ? barH : ball) / 2f;
        if (cx < hw) cx = hw;
        if (cx > host.screenW() - hw) cx = host.screenW() - hw;
        if (cy < hh) cy = hh;
        if (cy > host.screenH() - hh) cy = host.screenH() - hh;
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;
        if (!expanded) {
            c.drawColor(Color.TRANSPARENT, android.graphics.PorterDuff.Mode.CLEAR);
            fill.setColor(night ? Color.WHITE : Color.BLACK);
            fill.setAntiAlias(false);
            heartIn(w, h);
            c.drawPath(heart, fill);
            return;
        }
        fill.setColor(night ? Color.BLACK : Color.WHITE);
        box.set(sw / 2f, sw / 2f, w - sw / 2f, h - sw / 2f);
        c.drawRoundRect(box, corner, corner, fill);
        c.drawRoundRect(box, corner, corner, shape);
        for (int i = 1; i < KEYS; i++) {
            float x = i * cell;
            c.drawLine(x, sw, x, h - sw, line);
        }
        int ink = night ? Color.WHITE : Color.BLACK;
        int paper = night ? Color.BLACK : Color.WHITE;
        for (int i = 0; i < KEYS; i++) {
            float l = i * cell;
            if (press == i) {
                box.set(l + sw, sw, l + cell - sw, h - sw);
                fill.setColor(ink);
                c.drawRoundRect(box, corner / 2f, corner / 2f, fill);
                fill.setColor(paper);
                line.setColor(paper);
                glyph(c, i, l, cell, h);
                line.setColor(ink);
            } else {
                glyph(c, i, l, cell, h);
            }
        }
    }

    private void glyph(Canvas c, int which, float l, float cw, float ch) {
        float mx = l + cw / 2f;
        float my = ch / 2f;
        float s = Math.min(cw, ch) * 0.22f;
        if (which == 0) {
            c.drawLine(mx + s * 0.45f, my - s, mx - s * 0.55f, my, line);
            c.drawLine(mx - s * 0.55f, my, mx + s * 0.45f, my + s, line);
        } else if (which == 1) {
            float q = s * 0.95f;
            box.set(mx - q, my - q, mx + q, my + q);
            c.drawRect(box, line);
        } else {
            c.drawLine(mx - s, my - s, mx + s, my + s, line);
            c.drawLine(mx + s, my - s, mx - s, my + s, line);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int a = e.getActionMasked();
        if (a == MotionEvent.ACTION_OUTSIDE) {
            if (!finger) collapse();
            return true;
        }
        switch (a) {
            case MotionEvent.ACTION_DOWN:
                finger = true;
                grabX = e.getX();
                grabY = e.getY();
                downAt = SystemClock.uptimeMillis();
                moved = false;
                dragging = false;
                press = expanded ? cellAt(e.getX()) : -1;
                h.removeCallbacks(armDrag);
                h.postDelayed(armDrag, LONG_MS);
                if (Build.VERSION.SDK_INT >= 26) {
                    try { requestUnbufferedDispatch(e); } catch (Exception ignored) { }
                }
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE: {
                float adx = e.getX() - grabX;
                float ady = e.getY() - grabY;
                if (!moved && (Math.abs(adx) > slop || Math.abs(ady) > slop)) {
                    moved = true;
                    dragging = true;
                    h.removeCallbacks(armDrag);
                    press = -1;
                    invalidate();
                }
                if (dragging) follow(e.getRawX(), e.getRawY());
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                finger = false;
                h.removeCallbacks(armDrag);
                boolean wasDrag = dragging;
                dragging = false;
                if (wasDrag) {
                    press = -1;
                    if (host != null) host.onPersist(cx, cy);
                    invalidate();
                    return true;
                }
                if (!moved && a == MotionEvent.ACTION_UP
                        && SystemClock.uptimeMillis() - downAt < LONG_MS) {
                    if (!expanded) {
                        expanded = true;
                        press = -1;
                        clampCenter();
                        pushGeom();
                    } else {
                        int k = cellAt(e.getX());
                        press = -1;
                        if (k >= 0 && host != null) {
                            host.onKey(k);
                            collapse();
                            return true;
                        }
                    }
                }
                press = -1;
                invalidate();
                return true;
        }
        return super.onTouchEvent(e);
    }

    private void follow(float rawX, float rawY) {
        int[] g = geom();
        float x = rawX - grabX;
        float y = rawY - grabY;
        cx = x + g[2] / 2f;
        cy = y + g[3] / 2f;
        clampCenter();
        pushGeom();
    }

    private int cellAt(float x) {
        if (!expanded) return -1;
        int i = (int) (x / cell);
        if (i < 0) i = 0;
        if (i >= KEYS) i = KEYS - 1;
        return i;
    }
}
