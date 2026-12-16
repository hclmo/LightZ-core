package com.lightz.core.qingguo

import com.lightz.core.schedule.Period
import com.lightz.core.schedule.Semester
import com.lightz.core.schedule.Session
import com.lightz.core.school.SchoolProfile
import com.lightz.core.service.TimetableSource
import kotlinx.datetime.LocalDate

class QingguoTimetableSource(
    private val session: QingguoSession,
    private val today: () -> LocalDate,
    private val weekOneStart: LocalDate? = null,
) : TimetableSource {
    override val sourceKey: String = QingguoSession.SOURCE

    override suspend fun fetchSemesters(): List<Semester> =
        QingguoTerms.semesters(QingguoTerms.forAccount(session.account, today = today()), today(), weekOneStart)

    override suspend fun fetchTimetable(semesterId: Int): Pair<List<Session>, List<Period>> =
        session.fetchTimetable(semesterId) to SchoolProfile.PERIODS
}
