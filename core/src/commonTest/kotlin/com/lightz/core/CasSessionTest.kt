package com.lightz.core

import com.lightz.core.access.*
import kotlin.test.*

class CasSessionTest {

    @Test
    fun casPropagation_canAccess_authenticated() {
        val session = CasSession("20240001", 1_000_000, CasMethod.SMS)
        val service = CasService("教务系统（WebVPN）", "webvpn.zzuli.edu.cn", AccessRoute.WEBVPN)
        assertTrue(CasPropagation.canAccess(session, service))
    }

    @Test
    fun casPropagation_canAccess_loggedOut() {
        val service = CasService("教务系统", "jwgl.zzuli.edu.cn", AccessRoute.CAMPUS)
        assertFalse(CasPropagation.canAccess(null, service))
    }

    @Test
    fun casPropagation_allServicesRequireCas() {
        CasPropagation.CAS_SERVICES.forEach { service ->
            assertTrue(CasPropagation.requiresCas(service), "${service.name} should require CAS")
        }
    }

    @Test
    fun casSession_webVpnSharesCasTicket() {
        // 一次 CAS 登录，WebVPN 和校内教务共享会话
        val session = CasSession("20240001", 1_000_000, CasMethod.QR_CODE)
        val campus = CasService("教务系统", "jwgl.zzuli.edu.cn", AccessRoute.CAMPUS)
        val webvpn = CasService("教务系统（WebVPN）", "webvpn.zzuli.edu.cn", AccessRoute.WEBVPN)
        assertTrue(CasPropagation.canAccess(session, campus))
        assertTrue(CasPropagation.canAccess(session, webvpn))
    }
}
