package com.example.util.simpletimetracker.ui.week

import com.example.util.simpletimetracker.domain.record.interactor.RecordInteractor
import com.example.util.simpletimetracker.domain.record.model.Range
import com.example.util.simpletimetracker.domain.record.model.RecordBase
import com.example.util.simpletimetracker.ui.unlock.UnlockEntryPoint
import java.util.Calendar

/** Time of each activity on each day of a week that starts on Friday. */
class WeekData(
    /** Activity id to the milliseconds of its seven days. */
    val byType: Map<Long, LongArray>,
    /** The same for the week before. */
    val before: Map<Long, LongArray>,
    /** 0 is Friday, -1 if the shown week is not the current one. */
    val todayIndex: Int,
    val daysPassed: Int,
    val start: Long,
) {
    /** Finished days that have something recorded: today is left out of averages. */
    val averageDays: List<Int> = (0 until if (todayIndex >= 0) todayIndex else 7)
        .filter { day -> byType.values.any { it[day] > 0 } }

    fun average(times: LongArray): Long? =
        if (averageDays.isEmpty()) null else averageDays.sumOf { times[it] } / averageDays.size
}

/** [shift] is 0 for this week, -1 for the last one. */
suspend fun loadWeek(deps: UnlockEntryPoint, startOfDayShift: Long, shift: Int): WeekData {
    val now = System.currentTimeMillis()
    val today = Calendar.getInstance().apply {
        timeInMillis = now - startOfDayShift
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val back = (today.get(Calendar.DAY_OF_WEEK) - Calendar.FRIDAY + 7) % 7
    val friday = (today.clone() as Calendar).apply { add(Calendar.DATE, shift * 7 - back) }
    fun dayStart(index: Int) = (friday.clone() as Calendar).apply { add(Calendar.DATE, index) }.timeInMillis +
        startOfDayShift

    val records: List<RecordBase> = deps.recordInteractor().getWithParams(
        RecordInteractor.GetParam.FromRange(Range(dayStart(-7), dayStart(7))),
    ) + deps.runningRecordInteractor().getAll()

    fun week(first: Int): Map<Long, LongArray> {
        val result = mutableMapOf<Long, LongArray>()
        for (day in 0..6) {
            val from = dayStart(first + day)
            val to = minOf(dayStart(first + day + 1), now)
            records.forEach {
                val time = minOf(it.timeEnded, to) - maxOf(it.timeStarted, from)
                if (time > 0) result.getOrPut(it.typeIds.first()) { LongArray(7) }[day] += time
            }
        }
        return result
    }

    return WeekData(
        byType = week(0),
        before = week(-7),
        todayIndex = if (shift == 0) back else -1,
        daysPassed = if (shift == 0) back + 1 else 7,
        start = dayStart(0),
    )
}
