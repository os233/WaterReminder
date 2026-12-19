package com.example.waterreminder.data

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class WeeklyReportTest {
    private val today = LocalDate.of(2024, 3, 1)
    private val days = listOf(DailyTotal("2024-03-02", 3000), DailyTotal("2024-03-01", 0),
        DailyTotal("2024-02-29", 2000), DailyTotal("2024-02-23", 1500))

    @Test fun actualZeroIsNotAMissingRecord() {
        val report = WeeklyReport.from(days, today, 2000)
        assertEquals(2000, report.total)
        assertEquals(1, report.summary.reachedDays)
        assertEquals(2, report.summary.loggedDays)
        assertEquals(1000, report.summary.average)
        assertEquals(500, report.change)
        assertEquals(0, WeeklyReport.from(days, today, 2100).summary.reachedDays)
        assertNull(WeeklyReport.from(emptyList(), today, 2000).change)
    }

    @Test fun fourDayStates() {
        assertEquals(DayState.FUTURE, dayState(today.plusDays(1), today, 3000, 2000))
        assertEquals(DayState.EMPTY, dayState(today, today, null, 2000))
        assertEquals(DayState.LOGGED, dayState(today, today, 0, 2000))
        assertEquals(DayState.REACHED, dayState(today, today, 2000, 2000))
    }
}
