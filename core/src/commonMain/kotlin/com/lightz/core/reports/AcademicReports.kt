package com.lightz.core.reports

import com.lightz.core.profile.StudentProfile
import com.lightz.core.qingguo.HtmlTables
import com.lightz.core.qingguo.FreeRoomTable
import com.lightz.core.qingguo.ProfileCells
import com.lightz.core.qingguo.QingguoLoginCodec
import com.lightz.core.qingguo.QingguoTerm
import com.lightz.core.school.SchoolProfile
import com.lightz.core.storage.AuthenticatedPage
import com.lightz.core.sync.CoreError
import kotlinx.coroutines.CancellationException

/**
 * Read-only protocol candidates for a user-authenticated Qingguo session. The page port owns
 * the active route and session. Synthetic tests cover the response contract and error handling.
 */
class AcademicReports(private val page: AuthenticatedPage) {
    suspend fun profile(): StudentProfile {
        val rows = read { page.fetch(SchoolProfile.PROFILE_PATH) }
        return ProfileCells.parse(rows.flatten()).also { profile ->
            if (!studentId.matches(profile.studentId) || profile.name.isBlank()) throw CoreError.Parse()
        }
    }

    suspend fun grades(): List<GradeTerm> {
        val enrollment = SchoolProfile.enrollmentYearOf(profile().studentId) ?: throw CoreError.Parse()
        val rows = read {
            page.post(
                SchoolProfile.GRADE_DATA_PATH,
                mapOf(
                    "rxnj" to enrollment.toString(),
                    "nj" to enrollment.toString(),
                    "zx" to "1",
                    "fx" to "1",
                    "wz" to "0",
                    "btnQry" to "检索",
                ),
            )
        }
        val header = rows.indexOfFirst(::isGradeHeader)
        if (header < 0) throw CoreError.Parse()
        if (rows.isExplicitlyEmptyAfter(header, gradeEmptyLabels)) return emptyList()
        val normalized = rows.map { row ->
            if (isGradeHeader(row)) row.map { if (it == "成绩") "综合成绩" else it } else row
        }
        val groups = StudyExport.grades(normalized)
        if (groups.isEmpty() || groups.any { group -> group.items.any { !it.hasGradeDetails() } }) {
            throw CoreError.Parse()
        }
        return groups
    }

    suspend fun exams(term: QingguoTerm): List<ExamItem> {
        require(term.year in 2000..2100 && term.term in 1..2)
        val rows = read {
            page.post(
                SchoolProfile.EXAM_DATA_PATH,
                mapOf("xn" to term.year.toString(), "xq" to (term.term - 1).toString(), "btnQry" to "检索"),
            )
        }
        val header = rows.indexOfFirst { row ->
            row.any { it in courseHeaders } && row.any { "时间" in it } &&
                row.any { "地点" in it || "教室" in it }
        }
        if (header < 0) throw CoreError.Parse()
        if (rows.isExplicitlyEmptyAfter(header, examEmptyLabels)) return emptyList()
        val exams = StudyExport.exams(rows.drop(header)) ?: throw CoreError.Parse()
        if (exams.isEmpty() || exams.any { it.time.isBlank() && it.place.isBlank() }) throw CoreError.Parse()
        return exams
    }

    suspend fun freeRooms(form: Map<String, String>): List<FreeRoomTable.RoomItem> {
        val rows = read { page.post(SchoolProfile.FREE_ROOM_DATA_PATH, form) }
        return FreeRoomTable.parse(rows)
    }

    private suspend fun read(request: suspend () -> String?): List<List<String>> {
        val html = try {
            request()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: CoreError.ReLoginRequired) {
            throw CoreError.ReLoginRequired()
        } catch (_: CoreError.Parse) {
            throw CoreError.Parse()
        } catch (_: Exception) {
            throw CoreError.Network()
        } ?: throw CoreError.Network()
        if (html.length > MAX_REPORT_LENGTH) throw CoreError.Parse()
        if (QingguoLoginCodec.looksLikeLogin(html) || passwordField.containsMatchIn(html)) {
            throw CoreError.ReLoginRequired()
        }
        return HtmlTables.rows(html)
    }

    private fun isGradeHeader(row: List<String>) =
        row.any { it in courseHeaders } && row.any { it in gradeHeaders }

    private fun GradeItem.hasGradeDetails() =
        listOf(credits, usual, mid, final, total).any { it.isNotBlank() }

    private fun List<List<String>>.isExplicitlyEmptyAfter(header: Int, labels: Set<String>): Boolean {
        val payload = drop(header + 1)
        val emptyRows = payload.filter { row -> row.filter { it.isNotBlank() }.singleOrNull() in labels }
        if (emptyRows.isEmpty()) return false
        if (payload.size != 1) throw CoreError.Parse()
        return true
    }

    private companion object {
        const val MAX_REPORT_LENGTH = 512 * 1024
        val studentId = Regex("[0-9]{10,14}")
        val passwordField = Regex("""(?i)<input\b[^>]*\btype\s*=\s*["']?password\b""")
        val courseHeaders = setOf("课程", "课程名称", "课程/环节")
        val gradeHeaders = setOf("学分", "成绩", "综合成绩")
        val gradeEmptyLabels = setOf("暂无成绩", "没有成绩记录")
        val examEmptyLabels = setOf("暂无考试", "暂无考试安排", "没有考试安排")
    }
}
