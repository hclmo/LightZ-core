package com.lightz.core.qingguo

import com.lightz.core.schedule.Semester
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

/** 青果学年 + 学期。id = 学年起始年 * 10 + 学期（1/2）。 */
data class QingguoTerm(val year: Int, val term: Int) {
    val id: Int get() = year * 10 + term
    val schoolYear: String get() = "$year-${year + 1}"
    val displayName: String get() = "$schoolYear ${if (term == 1) "第一学期" else "第二学期"}"

    companion object {
        fun fromId(id: Int): QingguoTerm = QingguoTerm(id / 10, id % 10)
    }
}

object QingguoTerms {

    fun current(today: LocalDate): QingguoTerm = when {
        today.monthNumber >= 9 -> QingguoTerm(today.year, 1)
        today.monthNumber == 1 -> QingguoTerm(today.year - 1, 1)
        else -> QingguoTerm(today.year - 1, 2)
    }

    fun recent(count: Int, today: LocalDate): List<QingguoTerm> {
        val current = current(today)
        return (0 until count).map { back ->
            val index = current.year * 2 + (current.term - 1) - back
            QingguoTerm(index / 2, index % 2 + 1)
        }.distinctBy { it.id }
    }

    fun forAccount(account: String?, count: Int = 8, today: LocalDate): List<QingguoTerm> {
        val all = recent(count, today)
        val enrollment = com.lightz.core.school.SchoolProfile.enrollmentYearOf(account) ?: return all
        return all.filter { it.year >= enrollment }
    }

    fun semesters(
        terms: List<QingguoTerm>,
        today: LocalDate,
        weekOneStart: LocalDate? = null,
        totalWeeks: Int = 18,
    ): List<Semester> {
        val current = current(today)
        return terms.map { term ->
            val start = weekOneStart?.takeIf { term.id == current.id }
            Semester(
                id = term.id,
                nameZh = term.displayName,
                schoolYear = term.schoolYear,
                startDate = start,
                endDate = start?.plus(DatePeriod(days = (totalWeeks - 1) * 7)),
                weekStartOnSunday = false,
                weekIndices = (1..totalWeeks).toList(),
                isCurrent = term.id == current.id,
            )
        }
    }
}
