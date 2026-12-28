package com.mohamed.motimer;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.CornerPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

/** The timer itself: a shape with a glowing progress outline and the time inside. */
final class BubbleView extends View {
    static final int WORKING = 0;
    static final int PAUSED = 1;
    static final int BREAK = 2;
    static final int URGENT = 3;

    private static final long PARTY = 2500;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path shapePath = new Path();
    private final Path done = new Path();
    private String text = "";
    private float left = 1f;
    private int mode = WORKING;
    private long partyStart = -PARTY;
    boolean breathing;
    int theme;
    int shape;
    int font;

    BubbleView(Context context) {
        super(context);
        theme = Style.theme(context);
        shape = Style.shape(context);
        font = Style.fontIndex(context);
    }

    void set(String text, float left, int mode) {
        this.text = text;
        this.left = Math.max(0, Math.min(1, left));
        this.mode = mode;
        invalidate();
    }

    /** A burst of confetti. */
    void celebrate() {
        partyStart = SystemClock.uptimeMillis();
        invalidate();
    }

    /** Outline starting at the top and going clockwise. */
    private void build(float c, float r) {
        shapePath.reset();
        if (shape == 1) {
            float s = r * 0.93f;
            float k = s * 0.55f;
            shapePath.moveTo(c, c - s);
            shapePath.lineTo(c + s - k, c - s);
            shapePath.arcTo(new RectF(c + s - 2 * k, c - s, c + s, c - s + 2 * k), -90, 90);
            shapePath.arcTo(new RectF(c + s - 2 * k, c + s - 2 * k, c + s, c + s), 0, 90);
            shapePath.arcTo(new RectF(c - s, c + s - 2 * k, c - s + 2 * k, c + s), 90, 90);
            shapePath.arcTo(new RectF(c - s, c - s, c - s + 2 * k, c - s + 2 * k), 180, 90);
            shapePath.lineTo(c, c - s);
            return;
        }
        int steps = shape == 2 ? 6 : 180;
        for (int i = 0; i <= steps; i++) {
            double angle = 2 * Math.PI * i / steps - Math.PI / 2;
            float radius = shape == 2 ? r * 1.06f
                    : shape == 3 ? r * (1f + 0.065f * (float) Math.cos(8 * (angle + Math.PI / 2))) : r;
            float x = c + radius * (float) Math.cos(angle);
            float y = c + radius * (float) Math.sin(angle);
            if (i == 0) shapePath.moveTo(x, y);
            else shapePath.lineTo(x, y);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int[] c = Style.COLORS[theme];
        int start = mode == BREAK ? 0xFFBBF7D0 : mode == URGENT ? 0xFFFECACA : c[2];
        int end = mode == BREAK ? 0xFF22C55E : mode == URGENT ? 0xFFEF4444 : c[3];
        float size = Math.min(getWidth(), getHeight());
        float center = size / 2f;
        float stroke = size * 0.065f;
        build(center, size * 0.40f);

        // Breathing glow: slow and calm during a break, quicker in the last minute.
        float breath = 1f;
        if (breathing) {
            double period = mode == URGENT ? 900 : mode == BREAK ? 6000 : 3000;
            breath = 0.35f + 0.65f * (float) (0.5 + 0.5 * Math.sin(SystemClock.uptimeMillis() * 2 * Math.PI / period));
        }

        paint.setShader(null);
        paint.setPathEffect(shape == 2 ? new CornerPathEffect(size * 0.09f) : null);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStyle(Paint.Style.STROKE);
        for (int i = 3; i >= 1; i--) {
            paint.setStrokeWidth(stroke + size * 0.035f * i);
            paint.setColor((end & 0xFFFFFF) | ((int) (38 * breath) << 24));
            canvas.drawPath(shapePath, paint);
        }

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFFFFFFF);
        paint.setShader(new LinearGradient(0, 0, size, size, c[0], c[1], Shader.TileMode.CLAMP));
        canvas.drawPath(shapePath, paint);

        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(stroke);
        paint.setColor(0x33FFFFFF);
        canvas.drawPath(shapePath, paint);

        PathMeasure measure = new PathMeasure(shapePath, false);
        done.reset();
        measure.getSegment(0, measure.getLength() * left, done, true);
        paint.setColor(0xFFFFFFFF);
        paint.setShader(new LinearGradient(0, 0, size, size, start, end, Shader.TileMode.CLAMP));
        canvas.drawPath(done, paint);

        paint.setShader(null);
        paint.setPathEffect(null);
        paint.setStyle(Paint.Style.FILL);
        float[] tip = new float[2];
        if (left > 0 && left < 1 && shape != 2 && measure.getPosTan(measure.getLength() * left, tip, null)) {
            paint.setColor(0xFFFFFFFF);
            canvas.drawCircle(tip[0], tip[1], stroke * 0.62f, paint);
        }

        paint.setColor(0xFFFFFFFF);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(Style.font(font));
        paint.setTextSize(size * 0.23f);
        float room = size * 0.62f;
        float width = paint.measureText(text);
        if (width > room) paint.setTextSize(size * 0.23f * room / width);
        canvas.drawText(text, center, center - (paint.ascent() + paint.descent()) / 2, paint);

        if (mode == PAUSED) {
            paint.setColor(0xFFFBBF24);
            float w = size * 0.028f;
            float top = center + size * 0.16f;
            float bottom = top + size * 0.085f;
            canvas.drawRoundRect(center - w * 1.6f, top, center - w * 0.6f, bottom, w, w, paint);
            canvas.drawRoundRect(center + w * 0.6f, top, center + w * 1.6f, bottom, w, w, paint);
        }

        long party = SystemClock.uptimeMillis() - partyStart;
        if (party < PARTY) {
            float t = (party % 1250) / 1250f;
            int[] colours = {0xFFFDE047, 0xFFF472B6, 0xFF34D399, 0xFF60A5FA, 0xFFFFFFFF};
            for (int i = 0; i < 24; i++) {
                double angle = i * 2 * Math.PI / 24 + (i % 3) * 0.2;
                float far = center * t * (0.65f + 0.35f * (i % 4) / 3f);
                paint.setColor((colours[i % colours.length] & 0xFFFFFF) | ((int) (255 * (1 - t)) << 24));
                canvas.drawCircle(center + far * (float) Math.cos(angle),
                        center + far * (float) Math.sin(angle), size * 0.028f, paint);
            }
            postInvalidateOnAnimation();
        } else if (breathing) {
            postInvalidateDelayed(66);
        }
    }
}
