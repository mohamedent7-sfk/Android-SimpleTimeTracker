package com.mohamed.motimer;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.graphics.Typeface;
import android.view.View;

/** Glowing circle with a gradient progress ring and the time in the middle. */
final class BubbleView extends View {
    static final int WORKING = 0;
    static final int PAUSED = 1;
    static final int BREAK = 2;
    static final int URGENT = 3;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF ring = new RectF();
    private String text = "";
    private float left = 1f;
    private int mode = WORKING;
    int theme;

    BubbleView(Context context) {
        super(context);
        theme = Style.theme(context);
    }

    void set(String text, float left, int mode) {
        this.text = text;
        this.left = Math.max(0, Math.min(1, left));
        this.mode = mode;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int[] c = Style.COLORS[theme];
        int start = mode == BREAK ? 0xFFBBF7D0 : mode == URGENT ? 0xFFFECACA : c[2];
        int end = mode == BREAK ? 0xFF22C55E : mode == URGENT ? 0xFFEF4444 : c[3];
        float size = Math.min(getWidth(), getHeight());
        float center = size / 2f;
        float stroke = size * 0.07f;
        float radius = size * 0.42f;

        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new RadialGradient(center, center, center,
                new int[]{(end & 0xFFFFFF) | 0x99000000, end & 0xFFFFFF},
                new float[]{0.82f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(center, center, center, paint);
        paint.setShader(new LinearGradient(0, 0, 0, size, c[0], c[1], Shader.TileMode.CLAMP));
        canvas.drawCircle(center, center, radius, paint);

        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(stroke);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(0x33FFFFFF);
        canvas.drawCircle(center, center, radius, paint);

        SweepGradient sweep = new SweepGradient(center, center, new int[]{start, end, start}, null);
        Matrix turn = new Matrix();
        turn.setRotate(-90, center, center);
        sweep.setLocalMatrix(turn);
        paint.setColor(0xFFFFFFFF);
        paint.setShader(sweep);
        ring.set(center - radius, center - radius, center + radius, center + radius);
        canvas.drawArc(ring, -90, 360 * left, false, paint);

        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        double angle = Math.toRadians(360 * left - 90);
        canvas.drawCircle(center + radius * (float) Math.cos(angle),
                center + radius * (float) Math.sin(angle), stroke * 0.62f, paint);

        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        paint.setTextSize(size * (text.length() > 5 ? 0.16f : 0.22f));
        float baseline = center - (paint.ascent() + paint.descent()) / 2;
        canvas.drawText(text, center, baseline, paint);
        if (mode == PAUSED) {
            paint.setColor(0xFFFBBF24);
            float w = size * 0.03f;
            float top = center + size * 0.17f;
            float bottom = top + size * 0.09f;
            canvas.drawRoundRect(center - w * 1.6f, top, center - w * 0.6f, bottom, w, w, paint);
            canvas.drawRoundRect(center + w * 0.6f, top, center + w * 1.6f, bottom, w, w, paint);
        }
    }
}
