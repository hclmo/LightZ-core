package com.lightz.core

import com.lightz.core.schedule.*
import kotlinx.datetime.LocalDate
import kotlin.test.*

class ScheduleTest {

    private val startDate = LocalDate(2026, 9, 7)

    @Test
    fun compressWeeks_contiguousRange() {
        assertEquals("1-4, 6-16周", ScheduleText.compressWeeks((1..4).toList() + (6..16).toList()))
    }

    @Test
    fun compressWeeks_oddWeeks() {
        assertEquals("1-15周（单周）", ScheduleText.compressWeeks(listOf(1, 3, 5, 7, 9, 11, 13, 15)))
    }

    @Test
    fun compressWeeks_evenWeeks() {
        assertEquals("2-8周（双周）", ScheduleText.compressWeeks(listOf(2, 4, 6, 8)))
    }

    @Test
    fun compressWeeks_oddWithExtra() {
        assertEquals("1-15周（单周） + 第16周", ScheduleText.compressWeeks((1..15 step 2).toList() + 16))
    }

    @Test
    fun compressWeeks_singleWeeks() {
        assertEquals("1, 4, 7周", ScheduleText.compressWeeks(listOf(1, 4, 7)))
    }

    @Test
    fun compressWeeks_empty() {
        assertEquals("—", ScheduleText.compressWeeks(emptyList()))
    }

    @Test
    fun weekdayName_valid() {
        assertEquals("周一", ScheduleText.weekdayName(1))
        assertEquals("周日", ScheduleText.weekdayName(7))
    }

    @Test
    fun weekdayName_outOfRange() {
        assertEquals("第8天", ScheduleText.weekdayName(8))
    }

    @Test
    fun mondayOf_fromMidweekStart() {
        val midweekStart = LocalDate(2026, 9, 9)
        assertEquals(LocalDate(2026, 9, 7), ScheduleText.mondayOf(midweekStart, 1))
        assertEquals(LocalDate(2026, 9, 14), ScheduleText.mondayOf(midweekStart, 2))
    }

    @Test
    fun dayLabel_zeroPadded() {
        assertEquals("10-01", ScheduleText.dayLabel(LocalDate(2026, 10, 1)))
        assertEquals("09-07", ScheduleText.dayLabel(LocalDate(2026, 9, 7)))
    }

    @Test
    fun tidyPlace_mergesDuplicateBuilding() {
        assertEquals("南2 206", ScheduleText.tidyPlace("南2_206"))
        assertEquals("南2 206", ScheduleText.tidyPlace("南2 南2_206"))
        assertEquals("南2 206", ScheduleText.tidyPlace("南2 206"))
    }

    @Test
    fun tidyPlace_blank() {
        assertNull(ScheduleText.tidyPlace("  "))
        assertNull(ScheduleText.tidyPlace(null))
    }

    @Test
    fun timeSlots_single() {
        assertEquals("周二 3节", ScheduleText.timeSlots(listOf(Triple(2, 3, 3))))
    }

    @Test
    fun timeSlots_multiple() {
        assertEquals(
            "周二 3-4节 · 周四 5-6节",
            ScheduleText.timeSlots(listOf(Triple(2, 3, 4), Triple(4, 5, 6))),
        )
    }

    @Test
    fun toSlotLines_groupsSameSlot() {
        val sessions = (1..16).map { week ->
            Session(
                id = "s$week",
                semesterId = 1,
                source = "eas",
                courseCode = "CS101",
                courseName = "高等数学",
                weekIndex = week,
                weekday = 1,
                startUnit = 1,
                endUnit = 2,
                date = null,
                startTime = "08:00",
                endTime = "09:40",
                teacherName = "张三",
                roomText = "南2 206",
                campusText = null,
                color = null,
            )
        }
        val lines = sessions.toSlotLines()
        assertEquals(1, lines.size)
        assertEquals((1..16).toList(), lines[0].weeks)
    }

    @Test
    fun toSlotLines_splitsDifferentRoom() {
        val sessions = listOf(
            Session("s1", 1, "eas", "CS101", "高等数学", 1, 1, 1, 2, null, "08:00", "09:40", "张三", "南2 206", null, null),
            Session("s2", 1, "eas", "CS101", "高等数学", 2, 1, 1, 2, null, "08:00", "09:40", "张三", "南3 301", null, null),
        )
        val lines = sessions.toSlotLines()
        assertEquals(2, lines.size)
    }

    @Test
    fun weekMath_startOfWeek() {
        assertEquals(LocalDate(2026, 9, 7), WeekMath.startOfWeek(LocalDate(2026, 9, 9), WeekStartDay.MONDAY))
        assertEquals(LocalDate(2026, 9, 6), WeekMath.startOfWeek(LocalDate(2026, 9, 9), WeekStartDay.SUNDAY))
    }

    @Test
    fun weekMath_weekIndexAt() {
        assertEquals(1, WeekMath.weekIndexAt(startDate, LocalDate(2026, 9, 7)))
        assertEquals(2, WeekMath.weekIndexAt(startDate, LocalDate(2026, 9, 14)))
        assertEquals(0, WeekMath.weekIndexAt(startDate, LocalDate(2026, 9, 6)))
    }

    @Test
    fun weekMath_dateOf() {
        assertEquals(LocalDate(2026, 9, 7), WeekMath.dateOf(startDate, 1, 1, WeekStartDay.MONDAY))
        assertEquals(LocalDate(2026, 9, 13), WeekMath.dateOf(startDate, 1, 7, WeekStartDay.MONDAY))
        assertEquals(LocalDate(2026, 9, 21), WeekMath.dateOf(startDate, 3, 1, WeekStartDay.MONDAY))
    }

    @Test
    fun weekAlignment_indexOf() {
        val weeks = (1..18).toList()
        assertEquals(1, WeekAlignment.indexOf(startDate, false, weeks, LocalDate(2026, 9, 7)))
        assertEquals(2, WeekAlignment.indexOf(startDate, false, weeks, LocalDate(2026, 9, 14)))
        assertNull(WeekAlignment.indexOf(startDate, false, weeks, LocalDate(2027, 2, 1)))
        assertNull(WeekAlignment.indexOf(null, false, weeks, LocalDate(2026, 9, 7)))
    }

    @Test
    fun weekAlignment_needsRealign() {
        assertTrue(WeekAlignment.needsRealign(LocalDate(2026, 9, 7), LocalDate(2026, 9, 8)))
        assertFalse(WeekAlignment.needsRealign(LocalDate(2026, 9, 7), LocalDate(2026, 9, 7)))
        assertTrue(WeekAlignment.needsRealign(null, LocalDate(2026, 9, 7)))
    }

    @Test
    fun semester_displayName() {
        val s = Semester(1, "2026-2027-1", "2026-2027", null, null, false, (1..18).toList(), true)
        assertEquals("2026-2027 第一学期", s.displayName)
        val s2 = Semester(2, "2026-2027 第一学期", "2026-2027", null, null, false, (1..18).toList(), false)
        assertEquals("2026-2027 第一学期", s2.displayName)
    }
}
