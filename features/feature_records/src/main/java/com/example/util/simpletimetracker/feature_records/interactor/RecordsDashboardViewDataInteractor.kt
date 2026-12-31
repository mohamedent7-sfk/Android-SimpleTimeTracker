package com.example.util.simpletimetracker.feature_records.interactor

import com.example.util.simpletimetracker.core.mapper.ColorMapper
import com.example.util.simpletimetracker.core.mapper.IconMapper
import com.example.util.simpletimetracker.domain.prefs.interactor.PrefsInteractor
import com.example.util.simpletimetracker.domain.record.interactor.RunningRecordInteractor
import com.example.util.simpletimetracker.domain.record.interactor.WeekStatsInteractor
import com.example.util.simpletimetracker.domain.recordType.interactor.RecordTypeInteractor
import com.example.util.simpletimetracker.feature_records.adapter.RecordsDashboardViewData
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

class RecordsDashboardViewDataInteractor @Inject constructor(
    private val recordTypeInteractor: RecordTypeInteractor,
    private val runningRecordInteractor: RunningRecordInteractor,
    private val weekStatsInteractor: WeekStatsInteractor,
    private val prefsInteractor: PrefsInteractor,
    private val iconMapper: IconMapper,
    private val colorMapper: ColorMapper,
) {

    suspend fun getViewData(): RecordsDashboardViewData? {
        val types = recordTypeInteractor.getAll().filterNot { it.hidden }
        if (types.isEmpty()) return null
        val isDarkTheme = prefsInteractor.getDarkMode()
        val running = runningRecordInteractor.getAll().map { it.id }.toSet()
        val stats = weekStatsInteractor.execute()
        val lastDays = weekStatsInteractor.lastDays()
        val dayName = SimpleDateFormat("EEE", Locale.US)
        // An empty cell is easier on the eye than a row of zeros.
        fun format(millis: Long) = if (millis == 0L) "–" else weekStatsInteractor.format(millis)

        return RecordsDashboardViewData(
            total = format(stats.values.sumOf { it.todayMs }),
            dayNames = lastDays.map { (day, _) -> dayName.format(Date(day)) },
            dayTotals = lastDays.map { (_, times) -> format(times.values.sum()) },
            items = types.map { type ->
                RecordsDashboardViewData.Item(
                    id = type.id,
                    name = type.name,
                    icon = iconMapper.mapIcon(type.icon),
                    color = colorMapper.mapToColorInt(type.color, isDarkTheme),
                    today = format(stats[type.id]?.todayMs ?: 0L),
                    mean = format(stats[type.id]?.averageMs ?: -1L),
                    days = lastDays.map { (_, times) -> format(times[type.id] ?: 0L) },
                    running = type.id in running,
                )
            },
        )
    }
}
