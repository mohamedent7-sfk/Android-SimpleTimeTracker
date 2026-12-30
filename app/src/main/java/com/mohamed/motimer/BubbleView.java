package com.mohamed.motimer;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ComposePathEffect;
import android.graphics.CornerPathEffect;
import android.graphics.DashPathEffect;
import android.graphics.PathEffect;
import android.graphics.Typeface;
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
    int look;
    /** Drawn as a small tab on the side of the screen. */
    boolean tab;
    boolean tabRight;
    /** Small labels inside the shape; empty ones are not drawn. */
    String top = "";
    String percent = "";
    String ends = "";

    BubbleView(Context context) {
        super(context);
        theme = Style.theme(context);
        shape = Style.shape(context);
        font = Style.fontIndex(context);
        look = Style.look(context);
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
        if (shape == 6) {
            // Superellipse.
            for (int i = 0; i <= 180; i++) {
                double a = 2 * Math.PI * i / 180 - Math.PI / 2;
                double cos = Math.cos(a);
                double sin = Math.sin(a);
                float x = c + r * (float) (Math.signum(cos) * Math.sqrt(Math.abs(cos)));
                float y = c + r * (float) (Math.signum(sin) * Math.sqrt(Math.abs(sin)));
                if (i == 0) shapePath.moveTo(x, y);
                else shapePath.lineTo(x, y);
            }
            return;
        }
        int steps = shape == 2 ? 6 : shape == 4 ? 8 : 240;
        double turn = shape == 4 ? Math.PI / 8 : 0;
        for (int i = 0; i <= steps; i++) {
            double angle = 2 * Math.PI * i / steps - Math.PI / 2 + turn;
            double wave = angle + Math.PI / 2;
            float radius = shape == 2 ? r * 1.06f
                    : shape == 3 ? r * (1f + 0.065f * (float) Math.cos(8 * wave))
                    : shape == 4 ? r * 1.04f
                    : shape == 5 ? r * (1f + 0.04f * (float) Math.cos(16 * wave))
                    : shape == 7 ? r * (1f + 0.07f * (float) Math.cos(6 * wave))
                    : r;
            float x = c + radius * (float) Math.cos(angle);
            float y = c + radius * (float) Math.sin(angle);
            if (i == 0) shapePath.moveTo(x, y);
            else shapePath.lineTo(x, y);
        }
    }

    /** Water that sinks as the time runs out. */
    private void liquid(Canvas canvas, float size, int start, int end) {
        canvas.save();
        canvas.clipPath(shapePath);
        float level = size * 0.90f - size * 0.80f * left;
        double phase = SystemClock.uptimeMillis() / 450.0;
        for (int layer = 0; layer < 2; layer++) {
            Path water = new Path();
            water.moveTo(0, size);
            for (int i = 0; i <= 40; i++) {
                float x = size * i / 40f;
                float y = level + size * 0.022f * (float) Math.sin(i / 40.0 * 4 * Math.PI
                        + (layer == 0 ? phase : -phase * 0.7 + 2));
                water.lineTo(x, y);
            }
            water.lineTo(size, size);
            water.close();
            paint.setColor(((layer == 0 ? end : start) & 0xFFFFFF) | 0x50000000);
            canvas.drawPath(water, paint);
        }
        canvas.restore();
    }

    private void badge(Canvas canvas, String value, float x, float y, float size, float most, int colour) {
        if (value.isEmpty()) return;
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setTextSize(size * 0.082f);
        float width = paint.measureText(value);
        if (width > size * most) {
            paint.setTextSize(size * 0.082f * size * most / width);
            width = size * most;
        }
        float half = width / 2 + size * 0.03f;
        float tall = size * 0.06f;
        paint.setColor(colour);
        canvas.drawRoundRect(x - half, y - tall, x + half, y + tall, tall, tall, paint);
        paint.setColor(0xFFFFFFFF);
        canvas.drawText(value, x, y - (paint.ascent() + paint.descent()) / 2, paint);
    }

    private void drawTab(Canvas canvas) {
        int[] c = Style.COLORS[theme];
        int colour = mode == BREAK ? 0xFF22C55E : mode == URGENT ? 0xFFEF4444
                : mode == PAUSED ? 0xFFFBBF24 : c[3];
        float w = getWidth();
        float h = getHeight();
        float line = w * 0.07f;
        // The outer corners stay off screen, so only the inner side is round.
        RectF body = tabRight ? new RectF(line, line, w * 1.6f, h - line)
                : new RectF(-w * 0.6f, line, w - line, h - line);
        paint.setPathEffect(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFFFFFFF);
        paint.setShader(new LinearGradient(0, 0, 0, h, c[0], c[1], Shader.TileMode.CLAMP));
        canvas.drawRoundRect(body, w * 0.45f, w * 0.45f, paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(line);
        paint.setColor(colour);
        canvas.drawRoundRect(body, w * 0.45f, w * 0.45f, paint);

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFFFFFFF);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(Style.font(font));
        paint.setTextSize(w * 0.38f);
        // Minutes left, or seconds in the last minute.
        String[] parts = text.split(":");
        String small = parts.length == 2
                ? (parts[0].matches("0+") ? parts[1] + "s" : parts[0] + "m")
                : parts.length == 3 ? parts[0] + "h" : "✓";
        canvas.drawText(small, w / 2f, h * 0.45f, paint);
        paint.setColor(0x44FFFFFF);
        canvas.drawRoundRect(w * 0.22f, h * 0.66f, w * 0.78f, h * 0.73f, line, line, paint);
        paint.setColor(colour);
        canvas.drawRoundRect(w * 0.22f, h * 0.66f, w * (0.22f + 0.56f * left), h * 0.73f, line, line, paint);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (tab) {
            drawTab(canvas);
            return;
        }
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
        boolean corners = shape == 2 || shape == 4;
        paint.setPathEffect(corners ? new CornerPathEffect(size * 0.09f) : null);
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
        if (look == 1) liquid(canvas, size, start, end);
        if (look == 2) {
            PathEffect dashes = new DashPathEffect(new float[]{size * 0.012f, size * 0.085f}, 0);
            paint.setPathEffect(corners
                    ? new ComposePathEffect(dashes, new CornerPathEffect(size * 0.09f)) : dashes);
        }
        if (look == 3) stroke = size * 0.11f;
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
        if (left > 0 && left < 1 && !corners && look != 2 && measure.getPosTan(measure.getLength() * left, tip, null)) {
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

        // The small labels need a circle large enough to read them.
        if (size >= 64 * getResources().getDisplayMetrics().density) {
            badge(canvas, top, center, size * 0.27f, size, 0.34f, 0x66000000);
            badge(canvas, percent, size * 0.15f, size * 0.35f, size, 0.20f, c[3] == 0xFF00E5FF ? 0xFF0E7490 : 0xFF2563EB);
            badge(canvas, ends, center, size * 0.70f, size, 0.52f, mode == PAUSED ? 0xFFB45309 : 0xFFDC2626);
        }
        if (mode == PAUSED && (ends.isEmpty() || size < 64 * getResources().getDisplayMetrics().density)) {
            paint.setColor(0xFFFBBF24);
            float w = size * 0.028f;
            float low = center + size * 0.16f;
            float high = low + size * 0.085f;
            canvas.drawRoundRect(center - w * 1.6f, low, center - w * 0.6f, high, w, w, paint);
            canvas.drawRoundRect(center + w * 0.6f, low, center + w * 1.6f, high, w, w, paint);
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
            // Also keeps the water moving.
            postInvalidateDelayed(66);
        }
    }
}
