package com.lightz.core

import com.lightz.core.qingguo.HtmlTables
import com.lightz.core.reports.ReportGrouping
import com.lightz.core.reports.StudyExport
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StudyExportTest {
    @Test
    fun repeatedHeadersAndTermColumns() {
        val terms = StudyExport.grades(listOf(
            listOf("学年学期：示例甲"), listOf("课程", "综合成绩"), listOf("合成一", "合格"),
            listOf("课程", "综合成绩", "学期"), listOf("合成二", "优秀", "示例乙"),
            listOf("合成三", "", "示例甲"),
        ))
        assertEquals(listOf("示例乙", "示例甲"), ReportGrouping.sortGrades(terms, false).map { it.term })
        assertEquals(listOf("合格", ""), terms.first().items.map { it.total })
    }

    @Test
    fun unknownAndEmptyExamTablesDiffer() {
        assertNull(StudyExport.exams(listOf(listOf("未知", "格式"))))
        val rows = HtmlTables.rows("<table><tr><th>课程</th><th>考试时间</th></tr></table>")
        assertEquals(emptyList(), StudyExport.exams(rows))
        assertNull(StudyExport.exams(rows + listOf(listOf(""))))
    }

    @Test
    fun naturalRoomOrderAndMismatchedData() {
        val rows = listOf(listOf("教室", "容量"), listOf("示例10", "60", "示例2", "80"))
        assertEquals(listOf("示例2", "示例10"), StudyExport.rooms(rows).map { it.name })
        assertTrue(StudyExport.rooms(listOf(listOf("考试", "座位"), listOf("示例", "1"))).isEmpty())
    }
}
