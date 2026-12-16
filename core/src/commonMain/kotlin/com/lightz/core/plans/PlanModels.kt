package com.lightz.core.plans

data class Plan(
    val code: String,
    val semesterId: Int,
    val name: String,
    val weekday: Int,
    val startUnit: Int,
    val endUnit: Int,
    val weeks: List<Int>,
    val roomText: String?,
    val colorKey: String?,
) {
    val weekCount: Int get() = weeks.size
}

data class PlanSpec(
    val code: String? = null,
    val semesterId: Int,
    val name: String,
    val weekday: Int,
    val startUnit: Int,
    val endUnit: Int,
    val weeks: List<Int>,
    val roomText: String? = null,
    val colorKey: String? = null,
)

enum class PlanColor(val label: String, val argb: Long) {
    RED("红", 0xFFE57373),
    ORANGE("橙", 0xFFFFB74D),
    YELLOW("黄", 0xFFFFD54F),
    GREEN("绿", 0xFF81C784),
    TEAL("青", 0xFF4DB6AC),
    BLUE("蓝", 0xFF64B5F6),
    PURPLE("紫", 0xFFBA68C8),
    GRAY("灰", 0xFF90A4AE),
    ;

    companion object {
        val DEFAULT = BLUE
        fun of(name: String?): PlanColor? = entries.firstOrNull { it.name == name }
    }
}

enum class WeekMode(val label: String) {
    ALL("每周"),
    ODD("单周"),
    EVEN("双周"),
    ;

    fun filter(weeks: List<Int>): List<Int> = when (this) {
        ALL -> weeks
        ODD -> weeks.filter { it % 2 == 1 }
        EVEN -> weeks.filter { it % 2 == 0 }
    }
}

data class PlanConflict(
    val sessionId: String,
    val courseName: String,
    val weekday: Int,
    val startUnit: Int,
    val endUnit: Int,
    val weeks: List<Int>,
)

object PlanRules {
    fun overlaps(aStart: Int, aEnd: Int, bStart: Int, bEnd: Int): Boolean =
        aStart <= bEnd && bStart <= aEnd

    fun conflictingWeeks(aWeeks: List<Int>, bWeeks: List<Int>): List<Int> =
        aWeeks.intersect(bWeeks.toSet()).sorted()

    fun conflicts(
        spec: PlanSpec,
        existing: List<com.lightz.core.schedule.Session>,
        ignoreSessionId: String? = null,
    ): List<PlanConflict> = existing
        .asSequence()
        .filter { it.semesterId == spec.semesterId }
        .filter { it.id != ignoreSessionId }
        .filter { it.weekday == spec.weekday }
        .filter { overlaps(spec.startUnit, spec.endUnit, it.startUnit, it.endUnit) }
        .mapNotNull { s ->
            val weeks = conflictingWeeks(spec.weeks, listOf(s.weekIndex))
            if (weeks.isEmpty()) null else PlanConflict(
                sessionId = s.id,
                courseName = s.courseName,
                weekday = s.weekday,
                startUnit = s.startUnit,
                endUnit = s.endUnit,
                weeks = weeks,
            )
        }
        .toList()
}
