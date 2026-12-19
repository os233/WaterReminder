package com.example.waterreminder.data

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class BayProgressTest {
    private val today = LocalDate.of(2024, 3, 1)
    private fun progress(vararg offsets: Long) = BayProgress.from(offsets.map {
        DailyTotal(today.plusDays(it).toString(), if (it == 0L) 0 else 8000)
    }, today)

    @Test fun daysNotVolumeOrStreak() {
        assertEquals(0, progress(1).days)
        assertEquals(1, progress(0, 0, 0).days)
        assertEquals(3, progress(-365, -1, 0, 1).days)
        assertEquals(Visitor.FISH, progress(-365, -1, 0).next)
    }

    @Test fun deletionAndRestorationAreReversible() {
        assertNull(progress().selected(Visitor.URCHIN))
        assertEquals(Visitor.RAY, progress(-3, 0).selected(Visitor.SHELL))
        assertEquals(Visitor.SHELL, progress(-3, -1, 0).selected(Visitor.SHELL))
    }

    @Test fun savedSelectionUsesAStableNameAndSurvivesMissingContent() {
        assertEquals(Visitor.SHELL, visitorFromName("SHELL"))
        assertEquals(Visitor.RAY, visitorFromName("unknown"))
        assertEquals(Visitor.RAY, visitorFromName(null))
    }

    @Test fun allThresholds() {
        listOf(1, 3, 7, 14, 30, 60).forEachIndexed { n, day ->
            assertEquals(n, BayProgress(day - 1).found.size)
            assertEquals(n + 1, BayProgress(day).found.size)
        }
        assertNull(BayProgress(600).next)
    }
}
