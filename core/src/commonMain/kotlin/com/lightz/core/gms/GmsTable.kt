package com.lightz.core.gms

/**
 * 研究生课表网格展开。
 *
 * 移植自 ZZULIpocket 083df79 `GmsClient.rowsToSession` / `expandWeeks` /
 * `encodeRoute`（MIT，Copyright (c) 2026 3beuml）。
 * 网络请求、CookieJar 与 OkHttp 客户端留在宿主，不进 commonMain。
 */
object GmsTable {

    /** jcid=99 是「无节次」占位行；实测节次 1..11。 */
    const val PERIOD_MAX = 12

    const val ROUTE_APP_KEY = "MyHeartWillGoOn"

    fun rowsToLessons(rows: List<GmsRow>): List<GmsLesson> {
        val out = ArrayList<GmsLesson>(rows.size)
        for (row in rows) {
            val period = row.jcid.toIntOrNull() ?: continue
            if (period <= 0 || period >= PERIOD_MAX) continue
            val cells = listOf(row.z1, row.z2, row.z3, row.z4, row.z5, row.z6, row.z7)
            cells.forEachIndexed { index, cell ->
                val entry = GmsScheduleParser.parseCell(cell) ?: return@forEachIndexed
                out += GmsLesson(
                    period = period,
                    periodName = row.mc,
                    weekday = index + 1,
                    weeks = GmsScheduleParser.parseWeeks(entry.weekText),
                    courseName = entry.courseName,
                    courseCode = entry.courseCode,
                    className = entry.className,
                    teacher = entry.teacher,
                    room = entry.room,
                    selective = entry.selective,
                )
            }
        }
        return out
    }

    /**
     * 研究生课表是周区间，网格按单周消费。周次缺失的课不进入网格。
     */
    fun expandWeeks(lessons: List<GmsLesson>): List<GmsWeekEntry> {
        val out = ArrayList<GmsWeekEntry>()
        for (lesson in lessons) {
            val ranges = lesson.weeks ?: continue
            for (range in ranges) {
                for (week in range) {
                    out += GmsWeekEntry(
                        weekIndex = week,
                        weekday = lesson.weekday,
                        period = lesson.period,
                        courseName = lesson.courseName,
                        courseCode = lesson.courseCode,
                        className = lesson.className,
                        teacher = lesson.teacher,
                        room = lesson.room,
                    )
                }
            }
        }
        return out
    }

    /**
     * 路由段：标准 Base64 后把 `=` 换成 `_`。
     * 这些模块路径（固定 AppKey + ASCII）的编码结果不会出现 `+`/`/`。
     */
    fun encodeRoute(modulePath: String, guid: String): String {
        val plain = "$ROUTE_APP_KEY$modulePath#$guid"
        return encodeBase64(plain.encodeToByteArray()).replace('=', '_')
    }

    private const val B64 = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

    private fun encodeBase64(data: ByteArray): String {
        val out = StringBuilder(((data.size + 2) / 3) * 4)
        var index = 0
        while (index < data.size) {
            val b0 = data[index].toInt() and 0xFF
            val b1 = if (index + 1 < data.size) data[index + 1].toInt() and 0xFF else 0
            val b2 = if (index + 2 < data.size) data[index + 2].toInt() and 0xFF else 0
            out.append(B64[b0 shr 2])
            out.append(B64[((b0 and 0x03) shl 4) or (b1 shr 4)])
            if (index + 1 < data.size) out.append(B64[((b1 and 0x0F) shl 2) or (b2 shr 6)]) else out.append('=')
            if (index + 2 < data.size) out.append(B64[b2 and 0x3F]) else out.append('=')
            index += 3
        }
        return out.toString()
    }
}
