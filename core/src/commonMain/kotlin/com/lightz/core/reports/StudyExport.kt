package com.lightz.core.reports

import com.lightz.core.classrooms.RoomOccupancyGrid
import com.lightz.core.qingguo.FreeRoomTable

object StudyExport {
    private val termHeading = Regex("""\d{4}\s*[-–]\s*\d{4}\s*学年\s*第?[一二三123]学期""")

    fun grades(rows: List<List<String>>): List<GradeTerm> {
        var header = emptyList<String>()
        var term = "未知学期"
        var termIndex = -1
        val items = mutableListOf<Pair<String, GradeItem>>()
        for (row in rows) {
            if (row.any { "课程" in it } && row.any { "学分" in it || "成绩" in it }) {
                header = row
                termIndex = header.indexOfFirst { it == "学期" || it == "学年学期" }
                continue
            }
            val heading = row.filter { it.isNotBlank() }.singleOrNull()
            if (heading != null && (heading.startsWith("学年学期") || termHeading.containsMatchIn(heading))) {
                term = cleanTermLabel(heading)
                continue
            }
            if (header.isEmpty()) continue
            val course = ReportParser.grades(listOf(header, row)).singleOrNull() ?: continue
            val label = row.getOrNull(termIndex)?.takeIf { it.isNotBlank() } ?: term
            items += cleanTermLabel(label) to course
        }
        return ReportGrouping.groupGradesByTerm(items)
    }

    fun exams(rows: List<List<String>>): List<ExamItem>? {
        val header = rows.indexOfFirst { row ->
            row.any { "课程" in it } && row.any { "时间" in it || "地点" in it }
        }
        if (header < 0) return null
        val exams = ReportParser.exams(rows.drop(header))
        return exams.takeIf { it.isNotEmpty() || rows.size == header + 1 }
    }

    fun rooms(rows: List<List<String>>): List<FreeRoomTable.RoomItem> {
        val header = rows.indexOfFirst { row -> row.any { "教室" in it } && row.any { "容量" in it } }
        if (header < 0) return emptyList()
        return FreeRoomTable.parse(rows.drop(header)).sortedWith(compareBy(RoomOccupancyGrid.byCode) { it.name })
    }
}
