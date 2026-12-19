package com.example.waterreminder.data

import java.time.LocalDate

internal data class WeeklyReport(
    val days: List<Pair<LocalDate, Int>>,
    val total: Int,
    val summary: WaterStats.WeeklySummary,
    val change: Int?
) {
    companion object {
        fun from(totals: List<DailyTotal>, today: LocalDate, goal: Int): WeeklyReport {
            val week = WaterStats.last7Days(totals, today)
            val dates = totals.mapTo(hashSetOf()) { it.recordDate }
            val recorded = week.filter { it.first.toString() in dates }
            val previous = WaterStats.last7Days(totals, today.minusDays(7)).filter { it.first.toString() in dates }
            val total = recorded.sumOf { it.second }
            return WeeklyReport(
                week, total,
                WaterStats.recordedSummary(recorded, goal),
                if (previous.isEmpty() || recorded.isEmpty()) null else total - previous.sumOf { it.second }
            )
        }
    }
}

internal enum class DayState(val label: String) {
    FUTURE("未来"), EMPTY("无记录"), LOGGED("有记录"), REACHED("达标")
}

internal fun dayState(date: LocalDate, today: LocalDate, total: Int?, goal: Int) = when {
    date > today -> DayState.FUTURE
    total == null -> DayState.EMPTY
    total >= goal -> DayState.REACHED
    else -> DayState.LOGGED
}
