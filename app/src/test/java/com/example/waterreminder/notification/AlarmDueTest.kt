package com.example.waterreminder.notification

import com.example.waterreminder.notification.AlarmDecision.*
import org.junit.Assert.assertEquals
import org.junit.Test

class AlarmDueTest {
    private val at = 10_000_000L

    @Test fun earlyAlarmRearmsUntilDue() {
        for (earlyBy in listOf(1L, 5L, 5000L, 5001L, 3_600_000L)) {
            assertEquals(REARM, alarmDecision(1, at, 1, at, at - earlyBy))
        }
        assertEquals(DELIVER, alarmDecision(1, at, 1, at, at))
        assertEquals(DELIVER, alarmDecision(1, at, 1, at, at + 100))
    }

    @Test fun earlyBroadcastCannotConsumeEitherQuietHoursBoundary() {
        for (hour in listOf(8, 22)) {
            val due = hour * 3_600_000L
            val early = due - 3_000L
            assertEquals(REARM, alarmDecision(1, due, 1, due, early))
            assertEquals(due, restoreTrigger(due, early, 1))
            assertEquals(DELIVER, alarmDecision(1, due, 1, due, due))
            assertEquals(hour == 22, isQuietHour(hour, 22, 8))
        }
    }

    @Test fun legacyAlarmRequiresDueTime() {
        assertEquals(REARM, alarmDecision(1, at, 1, 0, at - 1))
        assertEquals(DELIVER, alarmDecision(1, at, 1, 0, at + 10))
    }

    @Test fun cancelledChangedOrStaleAlarmsCannotRearmOrDeliver() {
        assertEquals(IGNORE, alarmDecision(0, at, 1, at, at))
        assertEquals(IGNORE, alarmDecision(-1, at, -1, at, at))
        assertEquals(IGNORE, alarmDecision(1, 0, 1, 0, at))
        assertEquals(IGNORE, alarmDecision(1, at, 2, at, at))
        assertEquals(IGNORE, alarmDecision(1, at, 1, at - 1, at))
        assertEquals(IGNORE, alarmDecision(1, at + 3_600_000, 1, at, at))
    }

    @Test fun restoreKeepsFutureAndDueAlarms() {
        assertEquals(at, restoreTrigger(at, at - 1, 1))
        assertEquals(at, restoreTrigger(at, at, 1))
    }

    @Test fun restoreNeverReplaysAnExpiredPlan() {
        for (offset in listOf(1L, 120_000L, 300_000L, 300_001L)) {
            val now = at + offset
            val restored = restoreTrigger(at, now, 2)
            assertEquals(now + 7_200_000L, restored)
            assertEquals(IGNORE, alarmDecision(2, restored, 2, at, now))
        }
        assertEquals(at + 3_600_000, restoreTrigger(0, at, 1))
    }
}
