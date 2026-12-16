package com.lightz.core.access

import com.lightz.core.school.SchoolProfile

/**
 * 一次 CAS 登录覆盖的服务。
 *
 * WebVPN 不是第二套账号：同一 kys.zzuli.edu.cn 票据登录后，
 * 访问 webvpn.zzuli.edu.cn/login?cas_login=true 应直接进入门户，
 * 再由门户打开教务，不要求用户再输一次密码。
 */
object CasTicketReuse {

    data class Target(val name: String, val host: String, val entry: String, val route: AccessRoute)

    val targets: List<Target> = listOf(
        Target("教务系统", "jwgl.zzuli.edu.cn", SchoolProfile.SSO_SERVICE, AccessRoute.CAMPUS),
        Target(
            "WebVPN",
            "webvpn.zzuli.edu.cn",
            SchoolProfile.WEBVPN_BASE + SchoolProfile.WEBVPN_LOGIN_PATH,
            AccessRoute.WEBVPN,
        ),
        Target("一网通办", "kys.zzuli.edu.cn", SchoolProfile.SSO_BASE + "/cas/login", AccessRoute.CAMPUS),
    )

    fun entryFor(route: AccessRoute): String = when (route) {
        AccessRoute.CAMPUS -> SchoolProfile.SSO_SERVICE
        AccessRoute.WEBVPN -> SchoolProfile.WEBVPN_BASE + SchoolProfile.WEBVPN_LOGIN_PATH
    }

    fun sharesTicket(session: CasSession?, target: Target): Boolean = session != null
}
