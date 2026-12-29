package com.example.util.simpletimetracker.feature_views

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Build
import androidx.cardview.widget.CardView
import androidx.core.graphics.ColorUtils as AndroidColorUtils

/** Neon look: dark tinted card with a glowing edge in the activity color. */
object Neon {

    private val BASE = Color.parseColor("#07070D")

    /** Vivid version of a color. Black and grey get their own glow, they would be invisible. */
    fun bright(color: Int): Int {
        val hsv = FloatArray(3)
        Color.colorToHSV(color, hsv)
        if (hsv[2] < 0.2f) return Color.parseColor("#00E5FF")
        if (hsv[1] < 0.2f) return Color.parseColor("#8FA8FF")
        hsv[1] = (hsv[1] * 1.15f).coerceAtMost(0.95f)
        hsv[2] = 1f
        return Color.HSVToColor(hsv)
    }

    fun fill(color: Int): Int = AndroidColorUtils.blendARGB(BASE, bright(color), 0.20f)

    fun apply(card: CardView, color: Int) {
        val neon = bright(color)
        card.setCardBackgroundColor(fill(color))
        val density = card.resources.displayMetrics.density
        fun stroke(width: Float, strokeColor: Int) = GradientDrawable().apply {
            setColor(Color.TRANSPARENT)
            cornerRadius = card.radius
            setStroke((width * density).toInt(), strokeColor)
        }
        val layers = LayerDrawable(
            arrayOf(
                stroke(5f, AndroidColorUtils.setAlphaComponent(neon, 45)),
                stroke(1.5f, neon),
            ),
        )
        // Compat padding holds the shadow, the border must stay inside it.
        card.foreground = InsetDrawable(
            layers,
            card.paddingLeft,
            card.paddingTop,
            card.paddingRight,
            card.paddingBottom,
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            card.outlineAmbientShadowColor = neon
            card.outlineSpotShadowColor = neon
        }
    }
}
