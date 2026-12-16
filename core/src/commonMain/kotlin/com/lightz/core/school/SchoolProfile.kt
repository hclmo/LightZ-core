package com.lightz.core.school

import com.lightz.core.schedule.Period

/**
 * 郑州轻工业大学档案：Core 里唯一允许出现学校专属常量的地方。
 *
 * 路径与学号规则对齐 ZZULIpocket 083df79 的 SchoolProfile（MIT，见
 * THIRD_PARTY_LICENSES/ZZULIpocket-MIT.txt）。业务页面编号因校而异，
 * 联调只改这里，不把域名散落到各数据源。
 */
object SchoolProfile {

    const val SCHOOL_NAME = "郑州轻工业大学"
    const val SCHOOL_SHORT = "轻工大"
    const val SCHOOL_CODE = "10462"
    /** 完美校园云缴费里的学校编号（轻工大为 836）。 */
    const val PERFECT_CAMPUS_SCHOOL_CODE = "836"

    const val JWGL_BASE = "https://jwgl.zzuli.edu.cn"
    const val SSO_BASE = "https://kys.zzuli.edu.cn"
    const val WEBVPN_BASE = "https://webvpn.zzuli.edu.cn"
    const val LIBRARY_HOST = "lib.zzuli.edu.cn"
    const val CAMPUS_CARD_BASE = "https://ecard.zzuli.edu.cn"
    const val GRAD_BASE = "http://yjsxxglxt.zzuli.edu.cn"

    const val LOGIN_PAGE = "/cas/login.action"
    const val LOGON_ACTION = "/cas/logon.action"
    const val SSO_LOGIN_PATH = "/caslogin"
    const val SSO_SERVICE = "$JWGL_BASE$SSO_LOGIN_PATH"
    const val TEMP_DESKEY = "/frame/homepage?method=getTempDeskey"
    const val TEMP_NOWTIME = "/frame/homepage?method=getTempNowtime"
    const val HOME_ACTION = "/frame/homes.action"

    const val TIMETABLE_PATH = "/student/wsxk.xskcb10319.jsp"
    const val HOME_PATH = "/student/index.jsp"
    const val GRADE_PATH = "/student/xscj.stuckcj.jsp"
    const val GRADE_DATA_PATH = "/student/xscj.stuckcj_data.jsp"
    const val EXAM_PATH = "/student/ksap.ksapb.html"
    const val EXAM_DATA_PATH = "/student/ksap.ksapb_date.jsp"
    const val PROFILE_PATH = "/student/stu.xsxj.xjda.jbxx.html"
    const val EMPTY_ROOM_PATH = "/public/dykb.kxjsinmain.html"
    const val MENU_PATH = "/taglib/PopMenuServlet.jsp"
    const val FREE_ROOM_DATA_PATH = "/kbbp/dykb.fzcjcckkxjsi_data.jsp"

    const val WEBVPN_LOGIN_PATH = "/login?cas_login=true"
    const val WEBVPN_PORTAL_KEYWORD = "homes.action"

    /**
     * 从学号推断入学年。
     * 轻工大常见形如 54 + 两位年级 + 其余；也兼容以 20xx 开头的学号。
     */
    fun enrollmentYearOf(account: String?): Int? {
        val text = account?.trim().orEmpty()
        if (text.length < 4) return null
        if (text.startsWith("20")) {
            val year = text.substring(0, 4).toIntOrNull() ?: return null
            if (year in 2000..2100) return year
        }
        if (text.startsWith("54") && text.length >= 4) {
            val yy = text.substring(2, 4).toIntOrNull() ?: return null
            if (yy in 0..99) return 2000 + yy
        }
        return null
    }

    val PERIODS: List<Period> = listOf(
        period(1, 800, 845, "MORNING", 1),
        period(2, 855, 940, "MORNING", 1),
        period(3, 1000, 1045, "MORNING", 2),
        period(4, 1055, 1140, "MORNING", 2),
        period(5, 1430, 1515, "AFTERNOON", 3),
        period(6, 1525, 1610, "AFTERNOON", 3),
        period(7, 1630, 1715, "AFTERNOON", 4),
        period(8, 1725, 1810, "AFTERNOON", 4),
        period(9, 1930, 2015, "EVENING", 5),
        period(10, 2025, 2110, "EVENING", 5),
    )

    private fun period(index: Int, start: Int, end: Int, part: String, segment: Int) = Period(
        indexNo = index,
        nameZh = "第${index}节",
        startTime = start,
        endTime = end,
        dayPart = part,
        segmentIndex = segment,
    )
}
