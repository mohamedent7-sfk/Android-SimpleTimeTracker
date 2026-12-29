package com.mohamed.motrack;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;
import java.util.ArrayList;
import java.util.List;

/** A 24 hour clock face: every record is a coloured arc, midnight at the top. */
final class DialView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF ring = new RectF();
    private final List<float[]> arcs = new ArrayList<>();
    private final List<Integer> colors = new ArrayList<>();
    private String top = "";
    private String middle = "";
    private String bottom = "";
    private float grown = 1f;
    private float nowAngle = -1;

    DialView(Context c) {
        super(c);
    }

    void clear() {
        arcs.clear();
        colors.clear();
    }

    void arc(long dayStart, long start, long end, int color) {
        float a = Math.max(0, start - dayStart) * 360f / Time.DAY;
        float b = Math.min(Time.DAY, end - dayStart) * 360f / Time.DAY;
        if (b <= a) return;
        arcs.add(new float[]{a, b - a});
        colors.add(color);
    }

    void now(long dayStart) {
        long passed = System.currentTimeMillis() - dayStart;
        nowAngle = passed < Time.DAY ? passed * 360f / Time.DAY : -1;
    }

    void words(String top, String middle, String bottom) {
        this.top = top;
        this.middle = middle;
        this.bottom = bottom;
        invalidate();
    }

    void grow() {
        ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
        a.setDuration(700);
        a.addUpdateListener(v -> {
            grown = (float) v.getAnimatedValue();
            invalidate();
        });
        a.start();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float size = Math.min(getWidth(), getHeight());
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float stroke = size * 0.09f;
        float r = size / 2f - stroke;
        ring.set(cx - r, cy - r, cx + r, cy + r);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(stroke);
        paint.setColor(0x1FFFFFFF);
        canvas.drawCircle(cx, cy, r, paint);
        for (int i = 0; i < arcs.size(); i++) {
            paint.setColor(colors.get(i));
            canvas.drawArc(ring, -90 + arcs.get(i)[0] * grown, arcs.get(i)[1] * grown, false, paint);
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setColor(0x80FFFFFF);
        paint.setTextSize(size * 0.038f);
        float in = r - stroke;
        canvas.drawText("0", cx, cy - in + size * 0.02f, paint);
        canvas.drawText("12", cx, cy + in, paint);
        canvas.drawText("6", cx + in - size * 0.01f, cy + size * 0.013f, paint);
        canvas.drawText("18", cx - in + size * 0.015f, cy + size * 0.013f, paint);
        if (nowAngle >= 0) {
            double a = Math.toRadians(nowAngle - 90);
            paint.setColor(0xFFFFFFFF);
            canvas.drawCircle(cx + r * (float) Math.cos(a), cy + r * (float) Math.sin(a), stroke * 0.28f, paint);
        }
        paint.setColor(0xCCFFFFFF);
        paint.setTextSize(size * 0.06f);
        canvas.drawText(top, cx, cy - size * 0.11f, paint);
        canvas.drawText(bottom, cx, cy + size * 0.15f, paint);
        paint.setColor(0xFFFFFFFF);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setTextSize(size * 0.13f);
        canvas.drawText(middle, cx, cy + size * 0.045f, paint);
        paint.setTypeface(Typeface.DEFAULT);
    }
}
