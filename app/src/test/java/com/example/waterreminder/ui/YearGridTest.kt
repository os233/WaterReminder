package com.example.waterreminder.ui

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class YearGridTest {
    @Test fun coversLeapAndYearBoundaries() {
        for (year in listOf(2000, 2023, 2024, 2025)) {
            val first = LocalDate.of(year,1,1)
            val cells = (0..53).flatMap { x -> (0..6).mapNotNull { y -> yearGridDate(year, x, y) } }
            assertEquals(first.lengthOfYear(), cells.size)
            assertEquals(first, cells.first())
            assertEquals(LocalDate.of(year,12,31), cells.last())
        }
    }
}
