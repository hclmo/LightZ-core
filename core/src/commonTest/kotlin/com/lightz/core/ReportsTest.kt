package com.lightz.core

import com.lightz.core.reports.*
import kotlin.test.*

class ReportsTest {

    @Test
    fun cleanTermLabel() {
        assertEquals("2025-2026 第一学期", cleanTermLabel("学年学期：2025-2026学年第一学期"))
        assertEquals("2025-2026 第二学期", cleanTermLabel("学年学期:2025-2026学年第二学期"))
        assertEquals("未知学期", cleanTermLabel(""))
    }

    @Test
    fun grades_parsesByHeader() {
        val rows = listOf(
            listOf("课程", "学分", "类别", "平时", "期中", "期末", "综合", "备注"),
            listOf("高等数学", "4.0", "必修", "90", "85", "88", "87", ""),
            listOf("大学英语", "3.0", "必修", "92", "", "90", "91", ""),
        )
        val items = ReportParser.grades(rows)
        assertEquals(2, items.size)
        assertEquals("高等数学", items[0].course)
        assertEquals("87", items[0].total)
    }

    @Test
    fun grades_skipsHeaderLikeRows() {
        val rows = listOf(
            listOf("课程", "学分", "综合"),
            listOf("成绩明细", "", ""),
            listOf("1234", "", ""),
            listOf("高等数学", "4.0", "87"),
        )
        val items = ReportParser.grades(rows)
        assertEquals(1, items.size)
    }

    @Test
    fun grades_noHeader() {
        assertTrue(ReportParser.grades(listOf(listOf("a", "b"))).isEmpty())
    }

    @Test
    fun exams_parses() {
        val rows = listOf(
            listOf("课程", "时间", "地点", "座位"),
            listOf("高等数学", "2026-01-10 08:00", "南2 206", "15"),
        )
        val items = ReportParser.exams(rows)
        assertEquals(1, items.size)
        assertEquals("高等数学", items[0].course)
        assertEquals("15", items[0].seat)
    }

    @Test
    fun groupGradesByTerm() {
        val items = listOf(
            "2025-2026学年第一学期" to GradeItem("高数", "4", "必修", "90", "85", "88", "87", ""),
            "2025-2026学年第一学期" to GradeItem("英语", "3", "必修", "92", "", "90", "91", ""),
            "2025-2026学年第二学期" to GradeItem("物理", "3", "必修", "80", "", "85", "83", ""),
        )
        val terms = ReportGrouping.groupGradesByTerm(items)
        assertEquals(2, terms.size)
        assertEquals("2025-2026 第一学期", terms[0].term)
        assertEquals(2, terms[0].items.size)
    }
}
