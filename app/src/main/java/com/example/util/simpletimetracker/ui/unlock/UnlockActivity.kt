package com.example.util.simpletimetracker.ui.unlock

import com.example.util.simpletimetracker.ui.week.WeekActivity
import com.example.util.simpletimetracker.ui.week.StripView
import java.util.Calendar
import android.view.MotionEvent
import android.content.Intent
import com.example.util.simpletimetracker.domain.recordTag.model.RecordTag
import com.example.util.simpletimetracker.domain.record.model.RecordBase
import com.example.util.simpletimetracker.domain.record.interactor.WeekStatsInteractor
import android.widget.SeekBar
import android.view.WindowManager
import android.os.Build
import android.app.AlertDialog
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

    /** Minutes of the past time to give to the next tapped activity, null means all of it. */
    private var portion: Int? = null
    private var gapStart: Long? = null
    private lateinit var split: LinearLayout
    private lateinit var splitText: TextView
    private lateinit var splitBar: SeekBar

    private lateinit var greeting: TextView
    private lateinit var today: LinearLayout
    private lateinit var question: TextView
    private lateinit var hint: TextView
    private lateinit var running: LinearLayout
    private lateinit var grid: GridLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        }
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
        val stats = deps.weekStatsInteractor().execute()
        gapStart = since
        portion = null
        split.visibility = if (since != null) View.VISIBLE else View.GONE
        if (since != null) {
            splitBar.max = TimeUnit.MILLISECONDS.toMinutes(now - since).toInt()
            splitBar.progress = splitBar.max
            showPortion()
        }

        val parts = types.mapNotNull { type ->
            val time = stats[type.id]?.todayMs ?: 0
            if (time > 0) deps.colorMapper().mapToColorInt(type.color, false) to time else null
        }
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val hello = when (hour) {
            in 4..11 -> "Good morning ☀️"
            in 12..16 -> "Good afternoon 🌤"
            else -> "Good evening 🌙"
        }
        greeting.text = "$hello  •  ${duration(parts.sumOf { it.second })} today"
        today.removeAllViews()
        today.addView(StripView(this, parts), LinearLayout.LayoutParams(-1, -1))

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
        hint.text = if (since != null) "Choose how long, then tap   •   Hold: start a timer now" else "Tap to start a timer"

        grid.removeAllViews()
        types.forEach { type -> grid.addView(tile(type, timers, stats[type.id])) }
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
            close()
        }
    }

    private fun onTile(type: RecordType, timers: List<RunningRecord>, startOnly: Boolean) {
        if (timers.any { it.id == type.id }) {
            close()
            return
        }
        if (busy) return
        scope.launch {
            val tags = deps.getSelectableTagsInteractor().execute(type.id).filterNot { it.archived }
            if (tags.isEmpty()) {
                save(type, timers, startOnly, emptyList())
            } else {
                chooseTags(type, tags) { save(type, timers, startOnly, it) }
            }
        }
    }

    private fun chooseTags(type: RecordType, tags: List<RecordTag>, onDone: (List<RecordBase.Tag>) -> Unit) {
        val checked = BooleanArray(tags.size)
        fun chosen() = tags.filterIndexed { index, _ -> checked[index] }.map { RecordBase.Tag(it.id, null) }
        AlertDialog.Builder(this)
            .setTitle("${type.name}: tags")
            .setMultiChoiceItems(tags.map { it.name }.toTypedArray(), checked) { _, index, value ->
                checked[index] = value
            }
            .setPositiveButton("Save") { _, _ -> onDone(chosen()) }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun save(type: RecordType, timers: List<RunningRecord>, startOnly: Boolean, tags: List<RecordBase.Tag>) {
        if (busy) return
        busy = true
        val minutes = portion
        scope.launch {
            val now = System.currentTimeMillis()
            val since = if (timers.isEmpty() && !startOnly) gapStart else null
            var more = false
            if (since != null) {
                val end = minutes?.let { since + TimeUnit.MINUTES.toMillis(it.toLong()) }?.coerceAtMost(now) ?: now
                deps.addRecordMediator().add(
                    Record(typeId = type.id, timeStarted = since, timeEnded = end, comment = "", tags = tags),
                )
                more = now - end >= TimeUnit.MINUTES.toMillis(1)
            } else {
                timers.forEach { deps.removeRunningRecordMediator().removeWithRecordAdd(it) }
                deps.addRunningRecordMediator().startTimer(typeId = type.id, tags = tags, comment = "")
            }
            Toast.makeText(applicationContext, "${type.name} ✓", Toast.LENGTH_SHORT).show()
            // Stay open while part of the past time is still empty.
            if (more) {
                load()
                busy = false
            } else {
                close()
            }
        }
    }

    private fun close() {
        dismissed = true
        finish()
    }

    private fun showPortion() {
        val max = splitBar.max
        val minutes = portion ?: max
        splitText.text = if (minutes >= max) {
            "Give it all: ${duration(TimeUnit.MINUTES.toMillis(max.toLong()))}"
        } else {
            "Give ${duration(TimeUnit.MINUTES.toMillis(minutes.toLong()))} of " +
                duration(TimeUnit.MINUTES.toMillis(max.toLong()))
        }
    }

    private fun buildSplit(): LinearLayout {
        splitText = text("", 15f)
        splitBar = SeekBar(this).apply {
            setOnSeekBarChangeListener(
                object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                        if (!fromUser) return
                        portion = progress.coerceAtLeast(1).takeIf { it < bar.max }
                        showPortion()
                    }

                    override fun onStartTrackingTouch(bar: SeekBar) = Unit
                    override fun onStopTrackingTouch(bar: SeekBar) = Unit
                },
            )
        }
        val chips = LinearLayout(this)
        listOf("All" to 1, "½" to 2, "⅓" to 3, "¼" to 4).forEach { (name, parts) ->
            val chip = text(name, 15f).apply {
                setPadding(0, dp(8), 0, dp(8))
                background = rounded(0x26FFFFFF, 18)
                setOnClickListener {
                    val value = (splitBar.max / parts).coerceAtLeast(1)
                    splitBar.progress = value
                    portion = value.takeIf { parts > 1 }
                    showPortion()
                }
            }
            chips.addView(chip, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(4), 0, dp(4), 0) })
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, dp(8))
            addView(splitText)
            addView(splitBar)
            addView(chips)
        }
    }

    private fun buildLayout(): View {
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(12))
        }
        column.addView(
            TextClock(this).apply {
                format12Hour = "h:mm"
                format24Hour = "HH:mm"
                textSize = 46f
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
        greeting = text("", 14f).apply { setPadding(0, dp(8), 0, dp(6)) }
        column.addView(greeting)
        today = LinearLayout(this)
        column.addView(today, LinearLayout.LayoutParams(-1, dp(8)))
        running = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        column.addView(running)
        question = text("", 17f).apply { setPadding(0, dp(12), 0, dp(2)) }
        column.addView(question)
        hint = text("", 12f).apply {
            setTextColor(0x80FFFFFF.toInt())
            setPadding(0, 0, 0, dp(8))
        }
        column.addView(hint)
        split = buildSplit()
        column.addView(split)

        grid = GridLayout(this).apply { columnCount = COLUMNS }
        column.addView(
            ScrollView(this).apply { addView(grid) },
            LinearLayout.LayoutParams(-1, 0, 1f),
        )
        val bottom = LinearLayout(this)
        listOf(
            "📊 My week" to {
                startActivity(Intent(this, WeekActivity::class.java))
                close()
            },
            "Dismiss" to { close() },
        ).forEach { (name, action) ->
            val button = text(name, 15f).apply {
                setPadding(0, dp(14), 0, dp(14))
                background = rounded(0x1FFFFFFF, 26)
                setOnClickListener { action() }
            }
            bottom.addView(button, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(4), 0, dp(4), 0) })
        }
        column.addView(bottom, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })

        column.background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(Color.parseColor("#0B0E26"), Color.parseColor("#2A2463")),
        )
        ViewCompat.setOnApplyWindowInsetsListener(column) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(dp(16), bars.top + dp(4), dp(16), bars.bottom + dp(10))
            insets
        }
        return column
    }

    private fun tile(type: RecordType, timers: List<RunningRecord>, stat: WeekStatsInteractor.Stat?): View {
        val width = (resources.displayMetrics.widthPixels - dp(32)) / COLUMNS - dp(8)
        val active = timers.any { it.id == type.id }
        val format = deps.weekStatsInteractor()::format
        val today = stat?.todayMs ?: 0
        val average = stat?.averageMs ?: 0
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(10))
            val color = deps.colorMapper().mapToColorInt(type.color, false)
            val darker = Color.rgb(Color.red(color) * 3 / 5, Color.green(color) * 3 / 5, Color.blue(color) * 3 / 5)
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(color, darker)).apply {
                cornerRadius = dp(22).toFloat()
                setStroke(dp(if (active) 3 else 1), if (active) Color.WHITE else 0x66FFFFFF)
            }

            val title = LinearLayout(this@UnlockActivity).apply { gravity = Gravity.CENTER_VERTICAL }
            title.addView(icon(type, 22))
            title.addView(
                text(type.name, 14f).apply {
                    gravity = Gravity.START
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    setPadding(dp(8), 0, 0, 0)
                },
                LinearLayout.LayoutParams(0, -2, 1f),
            )
            addView(title)

            val numbers = LinearLayout(this@UnlockActivity).apply { gravity = Gravity.BOTTOM }
            numbers.addView(
                text(format(today), 30f).apply {
                    typeface = Typeface.DEFAULT_BOLD
                    includeFontPadding = false
                },
            )
            numbers.addView(
                text(" today", 12f).apply { setTextColor(0xCCFFFFFF.toInt()) },
            )
            addView(numbers, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(6) })

            // Today compared with the usual day of this week.
            val track = LinearLayout(this@UnlockActivity).apply {
                background = rounded(0x40000000, 3)
                weightSum = 1f
            }
            val part = if (average > 0) (today.toFloat() / average).coerceAtMost(1f) else 0f
            track.addView(
                View(this@UnlockActivity).apply { background = rounded(Color.WHITE, 3) },
                LinearLayout.LayoutParams(0, -1, part),
            )
            addView(track, LinearLayout.LayoutParams(-1, dp(5)).apply { topMargin = dp(6) })

            addView(
                text("Week ${format(stat?.weekMs ?: 0)}  •  avg ${format(average)}", 12f).apply {
                    gravity = Gravity.CENTER
                    maxLines = 1
                    setPadding(0, dp(3), 0, dp(3))
                    background = rounded(0x40000000, 10)
                },
                LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(7) },
            )

            layoutParams = GridLayout.LayoutParams().apply {
                this.width = width
                height = GridLayout.LayoutParams.WRAP_CONTENT
                setMargins(dp(4), dp(4), dp(4), dp(4))
            }
            setOnTouchListener { view, event ->
                val size = when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> 0.95f
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> 1f
                    else -> null
                }
                if (size != null) view.animate().scaleX(size).scaleY(size).setDuration(80).start()
                false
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

    companion object {
        private const val COLUMNS = 2

        /** Set once the user is done, so unlocking does not show the screen a second time. */
        var dismissed = false
    }
}
