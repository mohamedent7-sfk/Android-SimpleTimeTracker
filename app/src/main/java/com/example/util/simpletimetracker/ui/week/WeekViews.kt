package com.example.util.simpletimetracker.ui.week

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View

/** One rounded bar per day, built from coloured pieces. */
class DayBarsView(
    context: Context,
    private val labels: List<String>,
    private val days: List<List<Pair<Int, Long>>>,
    private val highlight: Int,
) : View(context) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val rect = RectF()

    override fun onDraw(canvas: Canvas) {
        val d = resources.displayMetrics.density
        val max = days.maxOf { day -> day.sumOf { it.second } }.coerceAtLeast(1)
        val slot = width / days.size.toFloat()
        val bar = slot * 0.56f
        val top = 20 * d
        val bottom = height - 22 * d
        paint.textAlign = Paint.Align.CENTER
        days.forEachIndexed { index, day ->
            val x = slot * index + (slot - bar) / 2
            rect.set(x, top, x + bar, bottom)
            path.reset()
            path.addRoundRect(rect, bar / 2.5f, bar / 2.5f, Path.Direction.CW)
            paint.color = 0x14FFFFFF
            canvas.drawPath(path, paint)
            val total = day.sumOf { it.second }
            canvas.save()
            canvas.clipPath(path)
            var y = bottom
            day.forEach { (color, millis) ->
                val h = (bottom - top) * millis / max
                paint.color = color
                canvas.drawRect(x, y - h, x + bar, y, paint)
                y -= h
            }
            canvas.restore()
            paint.textSize = 11 * d
            paint.color = if (index == highlight) 0xFFFFFFFF.toInt() else 0x99FFFFFF.toInt()
            canvas.drawText(labels[index], x + bar / 2, height - 6 * d, paint)
            if (total >= 60_000) {
                val hours = total / 3_600_000f
                val value = if (hours >= 1) "%.1f".format(hours) else "${total / 60_000}m"
                val h = (bottom - top) * total / max
                paint.textSize = 10 * d
                canvas.drawText(value, x + bar / 2, bottom - h - 5 * d, paint)
            }
        }
    }
}

/** A single horizontal line split by activity colour. */
class StripView(context: Context, private val parts: List<Pair<Int, Long>>) : View(context) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()

    override fun onDraw(canvas: Canvas) {
        path.reset()
        path.addRoundRect(0f, 0f, width.toFloat(), height.toFloat(), height / 2f, height / 2f, Path.Direction.CW)
        canvas.clipPath(path)
        canvas.drawColor(0x22FFFFFF)
        val day = 24 * 60 * 60 * 1000f
        var x = 0f
        parts.forEach { (color, millis) ->
            val w = width * millis / maxOf(day / 2, parts.sumOf { it.second }.toFloat())
            paint.color = color
            canvas.drawRect(x, 0f, x + w, height.toFloat(), paint)
            x += w
        }
    }
}
