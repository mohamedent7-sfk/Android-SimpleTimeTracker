package com.example.util.simpletimetracker.domain.record.interactor

import com.example.util.simpletimetracker.domain.prefs.interactor.PrefsInteractor
import com.example.util.simpletimetracker.domain.record.model.Range
import com.example.util.simpletimetracker.domain.record.model.RecordBase
import java.util.Calendar
import java.util.Locale
import javax.inject.Inject

/** Time of today and the daily average of the week that starts on Friday, for each activity. */
class WeekStatsInteractor @Inject constructor(
    private val recordInteractor: RecordInteractor,
    private val runningRecordInteractor: RunningRecordInteractor,
    private val prefsInteractor: PrefsInteractor,
) {

    private companion object {
        const val DAY = 24 * 60 * 60 * 1000L
    }

    data class Stat(val todayMs: Long, val averageMs: Long, val weekMs: Long)

    suspend fun execute(): Map<Long, Stat> {
        val now = System.currentTimeMillis()
        val shift = prefsInteractor.getStartOfDayShift()
        val today = Calendar.getInstance().apply {
            timeInMillis = now - shift
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val days = (today.get(Calendar.DAY_OF_WEEK) - Calendar.FRIDAY + 7) % 7 + 1
        val todayStart = today.timeInMillis + shift
        val weekStart = (today.clone() as Calendar).apply { add(Calendar.DATE, 1 - days) }.timeInMillis + shift

        val records: List<RecordBase> = recordInteractor.getWithParams(
            RecordInteractor.GetParam.FromRange(Range(weekStart, now)),
        ) + runningRecordInteractor.getAll()

        fun time(list: List<RecordBase>, from: Long, until: Long = now): Long = list.sumOf {
            (minOf(it.timeEnded, until) - maxOf(it.timeStarted, from)).coerceAtLeast(0)
        }

        // The average is of the finished days since Friday that have anything recorded.
        val finishedDays = (0 until days - 1).count { index ->
            val from = weekStart + index * DAY
            time(records, from, from + DAY) > 0
        }

        return records
            .groupBy { it.typeIds.first() }
            .mapValues { (_, list) ->
                val average = if (finishedDays > 0) time(list, weekStart, todayStart) / finishedDays else -1L
                Stat(time(list, todayStart), average, time(list, weekStart))
            }
            .filterValues { it.weekMs > 0 }
    }

    /** The three days before today, oldest first: day start and time of each activity. */
    suspend fun lastDays(): List<Pair<Long, Map<Long, Long>>> {
        val shift = prefsInteractor.getStartOfDayShift()
        val today = Calendar.getInstance().apply {
            timeInMillis = System.currentTimeMillis() - shift
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        fun start(back: Int): Long =
            (today.clone() as Calendar).apply { add(Calendar.DATE, -back) }.timeInMillis + shift

        val records: List<RecordBase> = recordInteractor.getWithParams(
            RecordInteractor.GetParam.FromRange(Range(start(3), start(0))),
        ) + runningRecordInteractor.getAll()

        return (3 downTo 1).map { back ->
            val from = start(back)
            val until = start(back - 1)
            from - shift to records
                .groupBy { it.typeIds.first() }
                .mapValues { (_, list) ->
                    list.sumOf {
                        (minOf(it.timeEnded, until) - maxOf(it.timeStarted, from)).coerceAtLeast(0)
                    }
                }
        }
    }

    fun format(millis: Long): String {
        if (millis < 0) return "—"
        val minutes = millis / 60_000
        return if (minutes >= 60) String.format(Locale.US, "%.1fh", minutes / 60.0) else "${minutes}m"
    }
}
