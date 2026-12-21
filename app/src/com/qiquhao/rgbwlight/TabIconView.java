package com.qiquhao.rgbwlight;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

/**
 * 底部导航图标（纯 Canvas 绘制）。
 */
public class TabIconView extends View {

    public static final int PALETTE = 0;
    public static final int SCENE = 1;
    public static final int SIMPLE_TIMER = 2;
    public static final int TIMER = 3;

    private int type = PALETTE;
    private int color = 0xFF8A8A8A;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

    public TabIconView(Context c) { super(c); }

    public TabIconView(Context c, AttributeSet a) { super(c, a); }

    public void setType(int t) { type = t; invalidate(); }

    public void setIconColor(int c) { color = c; invalidate(); }

    private float dp(float v) { return v * getResources().getDisplayMetrics().density; }

    @Override protected void onDraw(Canvas canvas) {
        float w = getWidth(), h = getHeight();
        float cx = w / 2f, cy = h / 2f;
        float u = Math.min(w, h) / 24f;
        p.setColor(color);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(u * 1.8f);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        if (type == PALETTE) {
            RectF r = new RectF(cx - 9 * u, cy - 9 * u, cx + 9 * u, cy + 9 * u);
            canvas.drawArc(r, 30, 300, false, p);
            p.setStyle(Paint.Style.FILL);
            canvas.drawCircle(cx - 3 * u, cy - 3 * u, 1.6f * u, p);
            canvas.drawCircle(cx + 1 * u, cy - 5 * u, 1.6f * u, p);
            canvas.drawCircle(cx + 4 * u, cy - 1 * u, 1.6f * u, p);
            canvas.drawCircle(cx - 4.5f * u, cy + 2.5f * u, 1.6f * u, p);
        } else if (type == SCENE) {
            p.setStyle(Paint.Style.FILL);
            canvas.drawCircle(cx, cy - 5 * u, 4.2f * u, p);
            canvas.drawCircle(cx - 5 * u, cy + 3 * u, 4.2f * u, p);
            canvas.drawCircle(cx + 5 * u, cy + 3 * u, 4.2f * u, p);
            p.setColor(0xFFFFFFFF);
            canvas.drawCircle(cx, cy + 1.2f * u, 2.6f * u, p);
        } else if (type == SIMPLE_TIMER) {
            RectF r = new RectF(cx - 9 * u, cy - 9 * u, cx + 9 * u, cy + 9 * u);
            canvas.drawOval(r, p);
            canvas.drawLine(cx, cy, cx, cy - 5 * u, p);
            canvas.drawLine(cx, cy, cx + 4 * u, cy + 2 * u, p);
        } else {
            RectF r = new RectF(cx - 8 * u, cy - 6 * u, cx + 8 * u, cy + 8 * u);
            canvas.drawRoundRect(r, 2 * u, 2 * u, p);
            canvas.drawLine(cx - 4 * u, cy - 9 * u, cx - 4 * u, cy - 5 * u, p);
            canvas.drawLine(cx + 4 * u, cy - 9 * u, cx + 4 * u, cy - 5 * u, p);
            canvas.drawLine(cx - 8 * u, cy - 2 * u, cx + 8 * u, cy - 2 * u, p);
            canvas.drawLine(cx - 4 * u, cy + 2 * u, cx + 1 * u, cy + 2 * u, p);
            canvas.drawLine(cx - 4 * u, cy + 5 * u, cx + 3 * u, cy + 5 * u, p);
        }
    }
}
