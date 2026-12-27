package com.example.util.simpletimetracker.ui.unlock

import android.content.Context
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.example.util.simpletimetracker.core.mapper.ColorMapper
import com.example.util.simpletimetracker.core.mapper.IconMapper
import com.example.util.simpletimetracker.domain.record.interactor.AddRecordMediator
import com.example.util.simpletimetracker.domain.record.interactor.AddRunningRecordMediator
import com.example.util.simpletimetracker.domain.record.interactor.RecordInteractor
import com.example.util.simpletimetracker.domain.record.interactor.RemoveRunningRecordMediator
import com.example.util.simpletimetracker.domain.record.interactor.RunningRecordInteractor
import com.example.util.simpletimetracker.domain.recordType.interactor.RecordTypeInteractor
import com.example.util.simpletimetracker.domain.record.interactor.WeekStatsInteractor
import com.example.util.simpletimetracker.domain.recordTag.interactor.GetSelectableTagsInteractor
import com.example.util.simpletimetracker.domain.prefs.interactor.PrefsInteractor
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

@EntryPoint
@InstallIn(SingletonComponent::class)
interface UnlockEntryPoint {
    fun recordInteractor(): RecordInteractor
    fun runningRecordInteractor(): RunningRecordInteractor
    fun recordTypeInteractor(): RecordTypeInteractor
    fun addRecordMediator(): AddRecordMediator
    fun addRunningRecordMediator(): AddRunningRecordMediator
    fun removeRunningRecordMediator(): RemoveRunningRecordMediator
    fun iconMapper(): IconMapper
    fun colorMapper(): ColorMapper
    fun weekStatsInteractor(): WeekStatsInteractor
    fun prefsInteractor(): PrefsInteractor
    fun getSelectableTagsInteractor(): GetSelectableTagsInteractor
}

fun Context.unlockEntryPoint(): UnlockEntryPoint =
    EntryPointAccessors.fromApplication(applicationContext, UnlockEntryPoint::class.java)

object UnlockPrefs {
    private fun prefs(context: Context) = context.getSharedPreferences("unlock_screen", Context.MODE_PRIVATE)

    fun isEnabled(context: Context): Boolean = prefs(context).getBoolean("enabled", false)

    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("enabled", enabled).apply()
        val intent = Intent(context, UnlockService::class.java)
        if (enabled) start(context) else context.stopService(intent)
    }

    fun start(context: Context) {
        if (!isEnabled(context) || !Settings.canDrawOverlays(context)) return
        runCatching {
            ContextCompat.startForegroundService(context, Intent(context, UnlockService::class.java))
        }
    }
}

fun Context.dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

fun Context.rounded(color: Int, radius: Int = 22): GradientDrawable = GradientDrawable().apply {
    setColor(color)
    cornerRadius = dp(radius).toFloat()
}
