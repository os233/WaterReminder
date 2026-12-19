package com.example.waterreminder.notification

import org.junit.Assert.*
import org.junit.Test

class ReminderMessageProviderTest {
    @Test fun localMessagesRotateWithoutImmediateRepetition() {
        for (soft in listOf(false, true)) {
            for (i in 0..7) assertNotEquals(reminderMessage(soft, i), reminderMessage(soft, i+1))
        }
    }
}
