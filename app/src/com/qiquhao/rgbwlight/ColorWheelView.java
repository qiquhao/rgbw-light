package com.qiquhao.rgbwlight;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ComposeShader;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

/**
 * HSV 色盘：角度=色相，半径=饱和度，明度固定 100%。
 */
public class ColorWheelView extends View {

    public interface OnColorChanged {
        void onColor(int r, int g, int b, boolean finished);
    }

    private OnColorChanged listener;
    private final Paint wheelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint markerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint markerRingPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Bitmap wheel;
    private float cx, cy, radius;
    private boolean hasMarker = false;
    private float markerX, markerY;
    private int lastR = 0, lastG = 0, lastB = 0;

    public ColorWheelView(Context c) {
        super(c);
        init();
    }

    public ColorWheelView(Context c, AttributeSet a) {
        super(c, a);
        init();
    }

    private void init() {
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(dp(1));
        borderPaint.setColor(0xFFE0E0E0);
        markerPaint.setStyle(Paint.Style.FILL);
        markerPaint.setColor(0xFFFFFFFF);
        markerRingPaint.setStyle(Paint.Style.STROKE);
        markerRingPaint.setStrokeWidth(dp(2));
        markerRingPaint.setColor(0xFF222222);
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    public void setListener(OnColorChanged l) { this.listener = l; }

    public void setRgb(int r, int g, int b) {
        lastR = r;
        lastG = g;
        lastB = b;
        updateMarker();
        invalidate();
    }

    private void updateMarker() {
        if (lastR == 0 && lastG == 0 && lastB == 0) {
            hasMarker = false;
            return;
        }
        hasMarker = true;
        if (radius <= 0) return;
        float[] hsv = new float[3];
        Color.RGBToHSV(Math.round(lastR * 255f / 100f), Math.round(lastG * 255f / 100f), Math.round(lastB * 255f / 100f), hsv);
        double ang = Math.toRadians(hsv[0]);
        markerX = cx + (float) Math.cos(ang) * hsv[1] * radius;
        markerY = cy + (float) Math.sin(ang) * hsv[1] * radius;
    }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        cx = w / 2f;
        cy = h / 2f;
        radius = Math.min(w, h) / 2f - dp(2);
        buildWheel(Math.max(1, Math.round(radius * 2)));
        updateMarker();
    }

    private void buildWheel(int size) {
        if (size <= 0) return;
        int[] colors = new int[]{
                Color.HSVToColor(new float[]{0, 1, 1}),
                Color.HSVToColor(new float[]{60, 1, 1}),
                Color.HSVToColor(new float[]{120, 1, 1}),
                Color.HSVToColor(new float[]{180, 1, 1}),
                Color.HSVToColor(new float[]{240, 1, 1}),
                Color.HSVToColor(new float[]{300, 1, 1}),
                Color.HSVToColor(new float[]{360, 1, 1})
        };
        SweepGradient sweep = new SweepGradient(size / 2f, size / 2f, colors, null);
        RadialGradient radial = new RadialGradient(size / 2f, size / 2f, size / 2f,
                new int[]{0xFFFFFFFF, 0xFFFFFFFF, 0x00FFFFFF}, new float[]{0f, 0.02f, 1f}, Shader.TileMode.CLAMP);
        wheelPaint.setShader(new ComposeShader(sweep, radial, PorterDuff.Mode.SRC_OVER));
        wheel = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(wheel);
        c.drawCircle(size / 2f, size / 2f, size / 2f, wheelPaint);
    }

    @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = MeasureSpec.getSize(widthMeasureSpec);
        int max = Math.round(dp(300));
        int size = Math.min(w, max);
        if (size <= 0) size = max;
        setMeasuredDimension(size, size);
    }

    @Override protected void onDraw(Canvas canvas) {
        if (wheel != null) {
            canvas.drawBitmap(wheel, cx - radius, cy - radius, null);
        }
        canvas.drawCircle(cx, cy, radius, borderPaint);
        if (hasMarker) {
            float mx = Math.max(cx - radius + dp(6), Math.min(cx + radius - dp(6), markerX));
            float my = Math.max(cy - radius + dp(6), Math.min(cy + radius - dp(6), markerY));
            canvas.drawCircle(mx, my, dp(8), markerPaint);
            canvas.drawCircle(mx, my, dp(8), markerRingPaint);
        }
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (radius <= 0) return false;
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE || action == MotionEvent.ACTION_UP) {
            float dx = event.getX() - cx;
            float dy = event.getY() - cy;
            float dist = (float) Math.sqrt(dx * dx + dy * dy);
            if (action == MotionEvent.ACTION_DOWN && dist > radius + dp(16)) return false;
            float sat = Math.min(1f, dist / radius);
            float hue = (float) ((Math.toDegrees(Math.atan2(dy, dx)) + 360) % 360);
            int color = Color.HSVToColor(new float[]{hue, sat, 1f});
            int r = Math.round(Color.red(color) * 100f / 255f);
            int g = Math.round(Color.green(color) * 100f / 255f);
            int b = Math.round(Color.blue(color) * 100f / 255f);
            double ang = Math.toRadians(hue);
            markerX = cx + (float) Math.cos(ang) * sat * radius;
            markerY = cy + (float) Math.sin(ang) * sat * radius;
            hasMarker = true;
            invalidate();
            if (listener != null) listener.onColor(r, g, b, action == MotionEvent.ACTION_UP);
            return true;
        }
        return super.onTouchEvent(event);
    }
}
