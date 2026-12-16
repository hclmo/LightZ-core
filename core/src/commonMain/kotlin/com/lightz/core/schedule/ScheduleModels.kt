package com.lightz.core.schedule

import kotlinx.datetime.LocalDate

/** 学期 */
data class Semester(
    val id: Int,
    val nameZh: String,
    val schoolYear: String,
    val startDate: LocalDate?,
    val endDate: LocalDate?,
    val weekStartOnSunday: Boolean,
    val weekIndices: List<Int>,
    val isCurrent: Boolean,
) {
    val weekCount: Int get() = weekIndices.size
    val firstWeek: Int? get() = weekIndices.minOrNull()
    val lastWeek: Int? get() = weekIndices.maxOrNull()

    val displayName: String get() = prettifySemesterName(nameZh, schoolYear)
}

private fun prettifySemesterName(nameZh: String, schoolYear: String): String {
    if (nameZh.contains("学期")) return nameZh
    val m = Regex("^(\\d{4}-\\d{4})-(\\d+)$").find(nameZh.trim())
    if (m != null) {
        val term = when (m.groupValues[2]) {
            "1" -> "第一学期"
            "2" -> "第二学期"
            "3" -> "第三学期"
            else -> "第${m.groupValues[2]}学期"
        }
        return "${m.groupValues[1]} $term"
    }
    return listOf(schoolYear, nameZh).filter { it.isNotBlank() }.joinToString(" ")
}

data class Session(
    val id: String,
    val semesterId: Int,
    val source: String,
    val courseCode: String,
    val courseName: String,
    val weekIndex: Int,
    val weekday: Int,
    val startUnit: Int,
    val endUnit: Int,
    val date: String?,
    val startTime: String?,
    val endTime: String?,
    val teacherName: String?,
    val roomText: String?,
    val campusText: String?,
    val color: String?,
)

data class Course(
    val key: String,
    val semesterId: Int,
    val code: String,
    val nameZh: String,
    val credits: Double,
    val openDepartment: String?,
    val teachers: List<String>,
    val sessions: List<Session>,
) {
    val weeks: List<Int> get() = sessions.map { it.weekIndex }.distinct().sorted()

    val slots: List<Triple<Int, Int, Int>>
        get() = sessions.map { Triple(it.weekday, it.startUnit, it.endUnit) }.distinct()

    val roomTexts: List<String>
        get() = sessions.mapNotNull { it.roomText ?: it.campusText }.distinct()
}

data class SlotLine(
    val weekday: Int,
    val startUnit: Int,
    val endUnit: Int,
    val room: String?,
    val teacher: String?,
    val weeks: List<Int>,
)

fun List<Session>.toSlotLines(): List<SlotLine> {
    if (isEmpty()) return emptyList()
    return groupBy { Triple(it.weekday, it.startUnit, it.endUnit) }
        .flatMap { (slot, sameSlot) ->
            sameSlot.groupBy { (it.roomText ?: "") to (it.teacherName ?: "") }
                .map { (_, sameWho) ->
                    val first = sameWho.first()
                    SlotLine(
                        weekday = slot.first,
                        startUnit = slot.second,
                        endUnit = slot.third,
                        room = first.roomText ?: first.campusText,
                        teacher = first.teacherName,
                        weeks = sameWho.map { it.weekIndex }.distinct().sorted(),
                    )
                }
        }
        .sortedWith(compareBy({ it.weekday }, { it.startUnit }))
}

data class Period(
    val indexNo: Int,
    val nameZh: String,
    val startTime: Int,
    val endTime: Int,
    val dayPart: String,
    val segmentIndex: Int,
) {
    val startText: String get() = formatHhmm(startTime)
    val endText: String get() = formatHhmm(endTime)

    private fun formatHhmm(v: Int): String {
        val s = v.toString().padStart(4, '0')
        return "${s.substring(0, 2)}:${s.substring(2)}"
    }
}
