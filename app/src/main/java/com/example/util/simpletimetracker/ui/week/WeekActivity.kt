package com.example.util.simpletimetracker.ui.week

import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.util.simpletimetracker.domain.recordType.model.RecordType
import com.example.util.simpletimetracker.feature_views.viewData.RecordTypeIcon
import com.example.util.simpletimetracker.ui.unlock.dp
import com.example.util.simpletimetracker.ui.unlock.rounded
import com.example.util.simpletimetracker.ui.unlock.unlockEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Charts of the week from Friday to Thursday. */
class WeekActivity : Activity() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val deps by lazy { unlockEntryPoint() }
    private var shift = 0
    private lateinit var column: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        shift = savedInstanceState?.getInt("shift") ?: 0
        column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val root = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#0B0E26"))
            addView(column)
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        show()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt("shift", shift)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun show() = scope.launch {
        val wanted = shift
        val week = loadWeek(deps, deps.prefsInteractor().getStartOfDayShift(), wanted)
        val types = deps.recordTypeInteractor().getAll().associateBy { it.id }
        if (wanted != shift) return@launch
        val shown = week.byType.filterKeys { it in types }.toList().sortedByDescending { it.second.sum() }
        val dayNames = listOf("Fri", "Sat", "Sun", "Mon", "Tue", "Wed", "Thu")
        column.removeAllViews()
        column.setPadding(dp(16), dp(16), dp(16), dp(32))

        column.addView(header(week))

        val total = shown.sumOf { it.second.sum() }
        // Compare with the same number of days of the week before.
        val previous = week.before.filterKeys { it in types }.values.sumOf { it.take(week.daysPassed).sum() }
        val hero = card(intArrayOf(Color.parseColor("#5B5FEF"), Color.parseColor("#B14FD8")))
        hero.addView(text(duration(total), 40f))
        val daily = week.averageDays.takeIf { it.isNotEmpty() }?.let { days ->
            shown.sumOf { activity -> days.sumOf { activity.second[it] } } / days.size
        }
        hero.addView(text("recorded this week" + daily?.let { "  •  ${duration(it)} on a full day" }.orEmpty(), 14f))
        if (previous > 0) {
            val percent = ((total - previous) * 100 / previous).toInt()
            val arrow = if (percent >= 0) "▲" else "▼"
            hero.addView(text("$arrow ${kotlin.math.abs(percent)}% compared with last week", 14f))
        }
        add(hero)

        if (shown.isEmpty()) {
            add(text("Nothing recorded in this week yet.", 16f))
            return@launch
        }

        val days = (0..6).map { day -> shown.map { color(types.getValue(it.first)) to it.second[day] } }
        val chart = card(intArrayOf(Color.parseColor("#1A1E45"), Color.parseColor("#141738")))
        chart.addView(text("Hours each day", 16f))
        chart.addView(DayBarsView(this@WeekActivity, dayNames, days, week.todayIndex), LinearLayout.LayoutParams(-1, dp(200)))
        add(chart)

        val best = (0..6).maxByOrNull { day -> days[day].sumOf { it.second } } ?: 0
        add(
            text("🏆 Best day: ${dayNames[best]}  (${duration(days[best].sumOf { it.second })})", 15f).apply {
                setPadding(dp(16), dp(14), dp(16), dp(14))
                background = rounded(Color.parseColor("#2A2463"), 18)
            },
        )

        shown.forEach { (id, times) ->
            add(activityCard(types.getValue(id), times, week, week.before[id]))
        }
    }

    private fun header(week: WeekData): View {
        val format = SimpleDateFormat("d MMM", Locale.US)
        val day = 24 * 60 * 60 * 1000L
        val range = "${format.format(Date(week.start))} – ${format.format(Date(week.start + 6 * day))}"
        return LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(
                arrow("‹") {
                    shift--
                    show()
                },
            )
            addView(
                text("${if (shift == 0) "My week" else "Week"}\n$range", 18f).apply { gravity = Gravity.CENTER },
                LinearLayout.LayoutParams(0, -2, 1f),
            )
            addView(
                arrow("›") {
                    if (shift < 0) {
                        shift++
                        show()
                    }
                }.apply { alpha = if (shift < 0) 1f else 0.3f },
            )
        }
    }

    private fun activityCard(type: RecordType, times: LongArray, week: WeekData, before: LongArray?): View {
        val color = color(type)
        val card = card(intArrayOf(Color.parseColor("#1A1E45"), Color.parseColor("#141738")))
        val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val icon: View = when (val icon = deps.iconMapper().mapIcon(type.icon)) {
            is RecordTypeIcon.Image -> ImageView(this).apply {
                setImageResource(icon.iconId)
                setColorFilter(Color.WHITE)
                setPadding(dp(8), dp(8), dp(8), dp(8))
            }
            is RecordTypeIcon.Text -> text(icon.text, 18f).apply { gravity = Gravity.CENTER }
        }
        icon.background = rounded(color, 21)
        row.addView(icon, LinearLayout.LayoutParams(dp(42), dp(42)))
        val total = times.sum()
        val active = times.count { it >= 60_000 }
        row.addView(
            text("${type.name}\navg ${week.average(times)?.let(::duration) ?: "—"}  •  $active/${week.daysPassed} days", 14f)
                .apply { setPadding(dp(12), 0, dp(8), 0) },
            LinearLayout.LayoutParams(0, -2, 1f),
        )
        val previous = before?.take(week.daysPassed)?.sum() ?: 0
        val arrow = when {
            previous == 0L -> "new"
            total >= previous -> "▲"
            else -> "▼"
        }
        row.addView(text("${duration(total)}\n$arrow", 15f).apply { gravity = Gravity.END })
        card.addView(row)
        val max = times.maxOrNull()?.coerceAtLeast(1) ?: 1
        val dots = LinearLayout(this).apply { gravity = Gravity.BOTTOM }
        times.forEach { time ->
            val bar = View(this).apply { background = rounded(if (time > 0) color else 0x1FFFFFFF, 4) }
            val height = if (time > 0) (dp(4) + dp(28) * time / max).toInt() else dp(4)
            dots.addView(bar, LinearLayout.LayoutParams(0, height, 1f).apply { setMargins(dp(3), 0, dp(3), 0) })
        }
        card.addView(dots, LinearLayout.LayoutParams(-1, dp(32)).apply { topMargin = dp(10) })
        return card
    }

    private fun color(type: RecordType): Int = deps.colorMapper().mapToColorInt(type.color, false)

    private fun card(colors: IntArray) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(16), dp(16), dp(16))
        background = GradientDrawable(GradientDrawable.Orientation.TL_BR, colors).apply {
            cornerRadius = dp(24).toFloat()
        }
    }

    private fun add(view: View) {
        column.addView(view, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
    }

    private fun arrow(value: String, onClick: () -> Unit) = text(value, 30f).apply {
        gravity = Gravity.CENTER
        setPadding(dp(18), 0, dp(18), dp(4))
        background = rounded(0x1FFFFFFF, 22)
        setOnClickListener { onClick() }
    }

    private fun text(value: String, size: Float) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(Color.WHITE)
    }

    private fun duration(millis: Long): String {
        val minutes = millis / 60_000
        return if (minutes < 60) "${minutes}m" else "${minutes / 60}h ${minutes % 60}m"
    }
}
