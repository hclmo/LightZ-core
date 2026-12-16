package com.lightz.core

import com.lightz.core.overview.*
import kotlinx.datetime.*
import kotlin.test.*

class OverviewTest {

    @Test
    fun monthGrid_coversMonth() {
        val grid = Overview.monthGrid(YearMonth(2026, Month.SEPTEMBER), LocalDate(2026, 9, 30))
        assertEquals(5, grid.size)
        val allDays = grid.flatten()
        assertEquals(LocalDate(2026, 8, 31), allDays.first().date)
        assertEquals(LocalDate(2026, 10, 4), allDays.last().date)
        assertEquals(30, allDays.count { it.date.month == Month.SEPTEMBER })
    }

    @Test
    fun monthGrid_todayMarked() {
        val today = LocalDate(2026, 9, 30)
        val grid = Overview.monthGrid(YearMonth(2026, Month.SEPTEMBER), today)
        assertEquals(1, grid.flatten().count { it.isToday })
    }

    @Test
    fun threeWeekGrid() {
        val today = LocalDate(2026, 9, 30)
        val grid = Overview.threeWeekGrid(today)
        assertEquals(3, grid.size)
        assertEquals(7, grid[0].size)
        assertEquals(today, grid[1][2].date)
    }

    @Test
    fun nextHoliday() {
        val today = LocalDate(2026, 9, 30)
        val holidays = mapOf(
            LocalDate(2026, 10, 1) to "国庆节",
            LocalDate(2026, 10, 8) to "中秋节",
        )
        assertEquals("国庆节", Overview.nextHoliday(holidays, today)?.second)
        assertEquals(null, Overview.nextHoliday(emptyMap(), today))
    }
}
