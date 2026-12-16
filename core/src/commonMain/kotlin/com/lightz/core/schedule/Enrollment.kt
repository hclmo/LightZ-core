package com.lightz.core.schedule

object Enrollment {

    private const val MIN_YEAR = 1980
    private const val MAX_YEAR = 2100

    private val LEADING_YEAR = Regex("^(\\d{4})")
    private val ANY_YEAR = Regex("(\\d{4})")

    fun parseFromStudentId(account: String?): Int? = pick(LEADING_YEAR, account)

    fun semesterStartYear(schoolYear: String?, nameZh: String? = null): Int? =
        pick(LEADING_YEAR, schoolYear)
            ?: pick(LEADING_YEAR, nameZh)
            ?: pick(ANY_YEAR, schoolYear)
            ?: pick(ANY_YEAR, nameZh)

    private fun pick(regex: Regex, text: String?): Int? {
        val value = regex.find(text?.trim().orEmpty())?.groupValues?.get(1)?.toIntOrNull() ?: return null
        return if (value in MIN_YEAR..MAX_YEAR) value else null
    }

    fun filterSince(
        semesters: List<Semester>,
        enrollmentYear: Int?,
        hideUnknown: Boolean = false,
    ): List<Semester> {
        if (enrollmentYear == null) return semesters
        return semesters.filter { s ->
            val y = semesterStartYear(s.schoolYear, s.nameZh)
            if (y == null) !hideUnknown else y >= enrollmentYear
        }
    }
}
