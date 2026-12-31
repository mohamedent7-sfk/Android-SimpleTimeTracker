package com.example.util.simpletimetracker.feature_records.adapter

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import com.example.util.simpletimetracker.feature_base_adapter.createRecyclerBindingAdapterDelegate
import com.example.util.simpletimetracker.feature_views.IconView
import com.example.util.simpletimetracker.feature_views.Neon
import com.example.util.simpletimetracker.feature_views.extension.dpToPx
import com.example.util.simpletimetracker.feature_records.databinding.ItemRecordsDashboardLayoutBinding as Binding
import com.example.util.simpletimetracker.feature_records.adapter.RecordsDashboardViewData as ViewData

// Icon and name, then the last three days, today and the week mean.
private const val TODAY = 3
private const val NAME_WEIGHT = 2.3f
private const val COLUMNS = 5

fun createRecordsDashboardAdapterDelegate(
    onActivityClick: (Long) -> Unit,
) = createRecyclerBindingAdapterDelegate<ViewData, Binding>(
    Binding::inflate,
) { binding, item, _ ->
    item as ViewData
    val root = binding.viewRecordsDashboard
    val context = root.context

    fun text(size: Float) = TextView(context).apply {
        textSize = size
        setTextColor(Color.parseColor("#E8EAF2"))
        gravity = Gravity.CENTER
        maxLines = 1
    }

    fun line(withIcon: Boolean): LinearLayout {
        val line = LinearLayout(context)
        line.gravity = Gravity.CENTER_VERTICAL
        line.setPadding(4.dpToPx(), 9.dpToPx(), 4.dpToPx(), 9.dpToPx())
        val name = LinearLayout(context)
        name.gravity = Gravity.CENTER_VERTICAL
        if (withIcon) {
            name.addView(IconView(context), LinearLayout.LayoutParams(18.dpToPx(), 18.dpToPx()))
        }
        name.addView(
            text(14f).apply {
                gravity = Gravity.START
                setPadding(6.dpToPx(), 0, 0, 0)
                ellipsize = TextUtils.TruncateAt.END
            },
        )
        line.addView(name, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, NAME_WEIGHT))
        repeat(COLUMNS) {
            line.addView(text(13f), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
        return line
    }

    // Views are kept between updates, so a tap is never lost while time ticks.
    if (root.tag != item.items.size) {
        root.removeAllViews()
        root.tag = item.items.size
        root.addView(text(17f).apply { setPadding(0, 2.dpToPx(), 0, 6.dpToPx()) })
        root.addView(line(withIcon = false))
        repeat(item.items.size) { root.addView(line(withIcon = true)) }
        root.addView(line(withIcon = false))
    }

    root.background = GradientDrawable().apply {
        setColor(Color.parseColor("#12131C"))
        cornerRadius = 16.dpToPx().toFloat()
        setStroke(1.dpToPx(), Color.parseColor("#2C6E7A"))
    }
    (root.getChildAt(0) as TextView).text = "Today  ${item.total}"

    fun fill(line: LinearLayout, name: String, values: List<String>, color: Int, bold: Boolean) {
        val first = line.getChildAt(0) as LinearLayout
        (first.getChildAt(first.childCount - 1) as TextView).text = name
        values.forEachIndexed { index, value ->
            val cell = line.getChildAt(index + 1) as TextView
            cell.text = value
            cell.setTextColor(color)
            // Today stands out, the rest stays quiet.
            cell.setTypeface(null, if (index == TODAY || bold) Typeface.BOLD else Typeface.NORMAL)
        }
    }

    val quiet = Color.parseColor("#8A8FA8")
    val light = Color.parseColor("#E8EAF2")
    fill(
        root.getChildAt(1) as LinearLayout,
        "",
        item.dayNames + "Today" + "Mean",
        quiet,
        bold = false,
    )
    item.items.forEachIndexed { index, data ->
        val line = root.getChildAt(index + 2) as LinearLayout
        val name = line.getChildAt(0) as LinearLayout
        (name.getChildAt(0) as IconView).apply {
            itemIcon = data.icon
            itemIconColor = Neon.bright(data.color)
        }
        val title = if (data.running) "● ${data.name}" else data.name
        fill(line, title, data.days + data.today + data.mean, light, bold = false)
        (name.getChildAt(1) as TextView).setTextColor(Neon.bright(data.color))
        line.background = GradientDrawable().apply {
            // Soft stripes guide the eye along a row.
            val stripe = if (index % 2 == 0) "#181A26" else "#12131C"
            setColor(if (data.running) Neon.fill(data.color) else Color.parseColor(stripe))
            cornerRadius = 10.dpToPx().toFloat()
        }
        line.setOnClickListener { onActivityClick(data.id) }
    }
    fill(
        root.getChildAt(item.items.size + 2) as LinearLayout,
        "Total",
        item.dayTotals + item.total + "",
        light,
        bold = true,
    )
}
