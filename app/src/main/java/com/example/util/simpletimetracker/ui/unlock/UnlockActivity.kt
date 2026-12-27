package com.example.util.simpletimetracker.ui.unlock

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.SystemClock
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.Chronometer
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.util.simpletimetracker.domain.record.model.Record
import com.example.util.simpletimetracker.domain.record.model.RunningRecord
import com.example.util.simpletimetracker.domain.recordType.model.RecordType
import com.example.util.simpletimetracker.feature_views.viewData.RecordTypeIcon
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

/** Big clock and a grid of activities, shown right after unlocking. */
class UnlockActivity : Activity() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val deps by lazy { unlockEntryPoint() }
    private var busy = false

    private lateinit var question: TextView
    private lateinit var hint: TextView
    private lateinit var running: LinearLayout
    private lateinit var grid: GridLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(buildLayout())
    }

    override fun onResume() {
        super.onResume()
        busy = false
        scope.launch { load() }
    }

    private suspend fun load() {
        val types = deps.recordTypeInteractor().getAll().filterNot { it.hidden }
        val timers = deps.runningRecordInteractor().getAll()
        val now = System.currentTimeMillis()
        val since = if (timers.isEmpty()) pastStart(now) else null

        running.removeAllViews()
        timers.forEach { timer ->
            val type = types.firstOrNull { it.id == timer.id } ?: deps.recordTypeInteractor().get(timer.id)
            if (type != null) running.addView(runningCard(type, timer))
        }
        running.visibility = if (timers.isEmpty()) View.GONE else View.VISIBLE

        question.text = when {
            types.isEmpty() -> "Add activities in the app first"
            timers.isNotEmpty() -> "Switching to something else?"
            since != null -> "What have you been doing for the past ${duration(now - since)}?"
            else -> "What are you doing now?"
        }
        hint.text = if (since != null) "Tap: fill that time   •   Hold: start a timer from now" else "Tap to start a timer"

        grid.removeAllViews()
        types.forEach { type -> grid.addView(tile(type, timers)) }
    }

    /** End of the last record, if it is recent enough to fill the gap from it. */
    private suspend fun pastStart(now: Long): Long? {
        val end = deps.recordInteractor().getPrev(now)?.timeEnded ?: return null
        return end.takeIf { now - it in TimeUnit.MINUTES.toMillis(1)..TimeUnit.HOURS.toMillis(24) }
    }

    private fun act(message: String, block: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            block()
            Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    private fun onTile(type: RecordType, timers: List<RunningRecord>, startOnly: Boolean) {
        if (timers.any { it.id == type.id }) {
            finish()
            return
        }
        act("${type.name} ✓") {
            val now = System.currentTimeMillis()
            val since = if (timers.isEmpty() && !startOnly) pastStart(now) else null
            if (since != null) {
                deps.addRecordMediator().add(
                    Record(typeId = type.id, timeStarted = since, timeEnded = now, comment = "", tags = emptyList()),
                )
            } else {
                timers.forEach { deps.removeRunningRecordMediator().removeWithRecordAdd(it) }
                deps.addRunningRecordMediator().startTimer(typeId = type.id, tags = emptyList(), comment = "")
            }
        }
    }

    private fun buildLayout(): View {
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(20), dp(16), dp(12))
        }
        column.addView(
            TextClock(this).apply {
                format12Hour = "h:mm"
                format24Hour = "HH:mm"
                textSize = 64f
                typeface = Typeface.create("sans-serif-thin", Typeface.NORMAL)
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
            },
        )
        column.addView(
            TextClock(this).apply {
                format12Hour = "EEEE, d MMMM"
                format24Hour = "EEEE, d MMMM"
                textSize = 15f
                setTextColor(0xB3FFFFFF.toInt())
                gravity = Gravity.CENTER
            },
        )
        running = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        column.addView(running)
        question = text("", 19f).apply { setPadding(0, dp(20), 0, dp(4)) }
        column.addView(question)
        hint = text("", 12f).apply {
            setTextColor(0x80FFFFFF.toInt())
            setPadding(0, 0, 0, dp(8))
        }
        column.addView(hint)

        grid = GridLayout(this).apply { columnCount = COLUMNS }
        column.addView(
            ScrollView(this).apply { addView(grid) },
            LinearLayout.LayoutParams(-1, 0, 1f),
        )
        column.addView(
            text("Dismiss", 15f).apply {
                setPadding(0, dp(14), 0, dp(14))
                background = rounded(0x1FFFFFFF, 26)
                setOnClickListener { finish() }
            },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) },
        )

        column.background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(Color.parseColor("#0B0E26"), Color.parseColor("#2A2463")),
        )
        ViewCompat.setOnApplyWindowInsetsListener(column) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(dp(16), bars.top + dp(20), dp(16), bars.bottom + dp(12))
            insets
        }
        return column
    }

    private fun tile(type: RecordType, timers: List<RunningRecord>): View {
        val width = (resources.displayMetrics.widthPixels - dp(32)) / COLUMNS - dp(8)
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(6), dp(8), dp(6), dp(8))
            background = rounded(deps.colorMapper().mapToColorInt(type.color, false)).apply {
                if (timers.any { it.id == type.id }) setStroke(dp(3), Color.WHITE)
            }
            addView(icon(type, 34))
            addView(
                text(type.name, 13f).apply {
                    maxLines = 2
                    ellipsize = TextUtils.TruncateAt.END
                    setPadding(0, dp(6), 0, 0)
                },
            )
            layoutParams = GridLayout.LayoutParams().apply {
                this.width = width
                height = dp(100)
                setMargins(dp(4), dp(4), dp(4), dp(4))
            }
            setOnClickListener { onTile(type, timers, startOnly = false) }
            setOnLongClickListener {
                onTile(type, timers, startOnly = true)
                true
            }
        }
    }

    private fun runningCard(type: RecordType, timer: RunningRecord): View {
        return LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(12), dp(12), dp(12))
            background = rounded(deps.colorMapper().mapToColorInt(type.color, false))
            addView(icon(type, 30))
            addView(
                text(type.name, 16f).apply {
                    gravity = Gravity.START
                    setPadding(dp(12), 0, dp(8), 0)
                },
                LinearLayout.LayoutParams(0, -2, 1f),
            )
            addView(
                Chronometer(this@UnlockActivity).apply {
                    base = SystemClock.elapsedRealtime() - (System.currentTimeMillis() - timer.timeStarted)
                    textSize = 18f
                    setTextColor(Color.WHITE)
                    start()
                },
            )
            addView(
                text("Stop", 14f).apply {
                    setPadding(dp(16), dp(8), dp(16), dp(8))
                    background = rounded(0x40000000, 20)
                    setOnClickListener {
                        act("${type.name} stopped") { deps.removeRunningRecordMediator().removeWithRecordAdd(timer) }
                    }
                },
                LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(12) },
            )
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) }
        }
    }

    private fun icon(type: RecordType, size: Int): View {
        val view = when (val icon = deps.iconMapper().mapIcon(type.icon)) {
            is RecordTypeIcon.Image -> ImageView(this).apply {
                setImageResource(icon.iconId)
                setColorFilter(Color.WHITE)
            }
            is RecordTypeIcon.Text -> text(icon.text, size * 0.7f)
        }
        view.layoutParams = LinearLayout.LayoutParams(dp(size), dp(size))
        return view
    }

    private fun text(value: String, size: Float) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
    }

    private fun duration(millis: Long): String {
        val minutes = TimeUnit.MILLISECONDS.toMinutes(millis)
        return if (minutes < 60) "$minutes min" else "${minutes / 60} h ${minutes % 60} min"
    }

    private companion object {
        const val COLUMNS = 3
    }
}
