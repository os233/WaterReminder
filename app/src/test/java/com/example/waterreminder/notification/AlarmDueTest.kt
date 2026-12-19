package com.example.waterreminder.notification

import org.junit.Assert.*
import org.junit.Test

class AlarmDueTest {
    @Test fun oldIntentsAndRescheduledAlarms() {
        assertTrue(alarmIsDue(1, 10, 1, 10, 10))
        assertTrue(alarmIsDue(1, 10, 1, 0, 20))
        assertFalse(alarmIsDue(0, 10, 1, 10, 10))
        assertFalse(alarmIsDue(1, 10, 2, 10, 10))
        assertFalse(alarmIsDue(1, 20, 1, 10, 25))
        assertFalse(alarmIsDue(1, 20, 1, 20, 15))
    }
}
