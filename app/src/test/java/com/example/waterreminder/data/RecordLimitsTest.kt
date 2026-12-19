package com.example.waterreminder.data

import org.junit.Assert.*
import org.junit.Test

class RecordLimitsTest {
    @Test fun homeAndWidgetUseExactWholePercentsEvenAtFloatBoundaries() {
        for (percent in 0..100) assertEquals(percent, WaterStats.percent(percent * 20, 2000))
        assertEquals(52, WaterStats.percent(1059, 2000))
        assertEquals(100, WaterStats.percent(Int.MAX_VALUE, 2000))
    }

    @Test fun onlyShowUpperLimitIfActuallyExceeded() {
        val raw = GoalCalculator.calculateRawGoal(Gender.OTHER, null, ActivityLevel.SEDENTARY)
        assertEquals(2250, raw)
        assertFalse(GoalCalculator.exceedsRecommendationLimit(raw))
        assertFalse(GoalCalculator.exceedsRecommendationLimit(5000))
        assertTrue(GoalCalculator.exceedsRecommendationLimit(5001))
    }

    @Test fun invalidQuickAmountsMustNotTurnIntoRealDrinks() {
        assertFalse(validAmount(0))
        assertFalse(validAmount(-1))
        assertFalse(validAmount(5001))
        assertTrue(validAmount(1))
        assertTrue(validAmount(5000))
    }
}
