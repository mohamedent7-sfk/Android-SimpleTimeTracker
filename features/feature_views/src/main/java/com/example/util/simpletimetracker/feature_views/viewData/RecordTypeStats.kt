package com.example.util.simpletimetracker.feature_views.viewData

/** Numbers shown on a big activity square. */
data class RecordTypeStats(
    val today: String,
    val mean: String,
    // Day name to time, oldest first.
    val days: List<Pair<String, String>>,
)
