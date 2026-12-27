package com.mohamed.motimer;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

/** Navy circle with a progress ring and the time in the middle. */
final class BubbleView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF ring = new RectF();
    String text = "";
    float left = 1f;
    int color = 0xFF0A84FF;

    BubbleView(Context context) {
        super(context);
    }

    void set(String text, float left, int color) {
        this.text = text;
        this.left = left;
        this.color = color;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float size = Math.min(getWidth(), getHeight());
        float stroke = size * 0.085f;
        float center = size / 2f;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFF07124A);
        canvas.drawCircle(center, center, center - stroke / 2, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(stroke);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor((color & 0x00FFFFFF) | 0x40000000);
        canvas.drawCircle(center, center, center - stroke / 2, paint);
        paint.setColor(color);
        ring.set(stroke / 2, stroke / 2, size - stroke / 2, size - stroke / 2);
        canvas.drawArc(ring, -90, 360 * Math.max(0, Math.min(1, left)), false, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFFFFFFF);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(Typeface.DEFAULT);
        paint.setTextSize(size * (text.length() > 5 ? 0.19f : 0.25f));
        canvas.drawText(text, center, center - (paint.ascent() + paint.descent()) / 2, paint);
    }
}
