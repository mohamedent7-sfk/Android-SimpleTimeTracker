package com.example.util.simpletimetracker.feature_records.adapter

import androidx.annotation.ColorInt
import com.example.util.simpletimetracker.feature_base_adapter.ViewHolderType
import com.example.util.simpletimetracker.feature_views.viewData.RecordTypeIcon

/** Calm summary table above today's records. */
data class RecordsDashboardViewData(
    val total: String,
    val dayNames: List<String>,
    val dayTotals: List<String>,
    val items: List<Item>,
) : ViewHolderType {

    data class Item(
        val id: Long,
        val name: String,
        val icon: RecordTypeIcon,
        @ColorInt val color: Int,
        val today: String,
        val mean: String,
        val days: List<String>,
        val running: Boolean,
    )

    override fun getUniqueId(): Long = 1

    override fun isValidType(other: ViewHolderType): Boolean = other is RecordsDashboardViewData
}
